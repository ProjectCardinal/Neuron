package org.projectcardinal.neuron

import java.util.PriorityQueue
import java.util.function.Predicate

/** One dimension and instance. Entry times are relative to the atomic snapshot commit. */
class DungeonScene(val instance: String, val dimension: String, var global: Ambience) {
    @JvmRecord
    data class Ambience(val asset: String?, val transition: Int)

    @JvmRecord
    data class Rotation(val x: Float, val y: Float, val z: Float)

    @JvmRecord
    data class Entry(
        val id: String,
        val asset: String,
        val start: Long,
        val duration: Int,
        val origin: Scene.Point,
        val max: Scene.Point?,
        val priority: Int,
        val transition: Int,
        val scale: Float,
        val rotation: Rotation?
    ) {
        fun model(): Boolean = max == null

        fun active(tick: Long): Boolean = tick >= start && (duration == 0 || tick - start < duration)

        fun contains(x: Double, y: Double, z: Double): Boolean = max != null && origin.x <= x && x < max.x && origin.y <= y && y < max.y && origin.z <= z && z < max.z

        fun distance(x: Double, y: Double, z: Double): Double {
            val dx = x - origin.x
            val dy = y - origin.y
            val dz = z - origin.z
            return dx * dx + dy * dy + dz * dz
        }
    }

    private val entries = HashMap<String, Entry>()
    private val zones = HashMap<Long, MutableList<Entry>>()
    private val models = HashMap<Long, MutableList<Entry>>()
    private val wide = mutableListOf<Entry>()

    // Bound index expansion even for world-sized boxes. Models occupy just their origin chunk.
    private fun index(e: Entry, add: Boolean) {
        val x0 = chunk(e.origin.x)
        val z0 = chunk(e.origin.z)
        val x1 = e.max?.let { chunk(it.x) } ?: x0
        val z1 = e.max?.let { chunk(it.z) } ?: z0
        if ((x1 - x0 + 1).toLong() * (z1 - z0 + 1) > 16) {
            if (add) wide.add(e) else wide.remove(e)
            return
        }
        val buckets = if (e.model()) models else zones
        for (x in x0..x1) for (z in z0..z1) {
            val k = key(x, z)
            if (add) {
                buckets.getOrPut(k) { mutableListOf() }.add(e)
            } else {
                val bucket = buckets.getValue(k)
                bucket.remove(e)
                if (bucket.isEmpty()) buckets.remove(k)
            }
        }
    }

    fun put(entry: Entry, snapshot: Boolean) {
        val old = entries[entry.id]
        if (old == null && entries.size >= 4096 || old != null && (snapshot || old.model() != entry.model())) throw IllegalArgumentException("Invalid scene ID")
        if (old != null) index(old, false)
        entries[entry.id] = entry
        index(entry, true)
    }

    fun remove(id: String) {
        val old = entries.remove(id)
        if (old == null) throw IllegalArgumentException("Unknown scene ID")
        index(old, false)
    }

    fun change(id: String, asset: String, transition: Int) {
        val e = entries[id]
        if (e == null || e.model()) throw IllegalArgumentException("Unknown zone")
        put(e.copy(asset = asset, transition = transition), snapshot = false)
    }

    fun ambience(tick: Long, x: Double, y: Double, z: Double, available: Predicate<String>): Ambience {
        var best: Entry? = null
        for (bucket in listOf(wide, zones[key(chunk(x), chunk(z))].orEmpty())) {
            for (e in bucket) {
                if (!e.active(tick) || !e.contains(x, y, z)) continue
                val preferred = best == null || e.priority > best.priority ||
                    (e.priority == best.priority && e.id < best.id)
                if (preferred && available.test(e.asset)) best = e
            }
        }
        if (best != null) return Ambience(best.asset, best.transition)
        val fallback = global
        return if (fallback.asset == null || available.test(fallback.asset)) fallback else fallback.copy(asset = null)
    }

    // Bound client entities in dense scenes. The ID tie break avoids churn at equal distances.
    fun visible(tick: Long, x: Double, y: Double, z: Double, available: Predicate<String>): Iterable<Entry> {
        if (models.isEmpty()) return listOf()
        val order = compareBy<Entry> { it.distance(x, y, z) }.thenBy { it.id }
        val nearest = PriorityQueue<DungeonScene.Entry>(order.reversed())
        for (cx in chunk(x) - 8..chunk(x) + 8) {
            for (cz in chunk(z) - 8..chunk(z) + 8) {
                val bucket = models[key(cx, cz)] ?: continue
                for (e in bucket) {
                    if (!e.active(tick) || e.distance(x, y, z) > 128 * 128) continue
                    if (nearest.size == 128 && order.compare(e, nearest.peek()) >= 0) continue
                    if (!available.test(e.asset)) continue
                    if (nearest.size == 128) nearest.poll()
                    nearest.add(e)
                }
            }
        }
        return nearest
    }

    companion object {
        private fun chunk(value: Double): Int = (Math.floor(value / 16)).toInt()

        private fun key(x: Int, z: Int): Long = ((x.toLong() shl 32) or ((z.toLong() and 0xffffffffL)))
    }
}
