package org.projectcardinal.neuron

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern

/** A bounded, per-player snapshot. Durations are relative to the first tick after receipt. */
@JvmRecord
data class Scene(val entries: List<Entry>) {
    @JvmRecord
    data class Point(val x: Double, val y: Double, val z: Double) {
        companion object {
            @JvmStatic
            fun read(b: ByteBuffer): Point {
                val p = Point(b.getDouble(), b.getDouble(), b.getDouble())
                if (!(Math.abs(p.x) <= 30_000_000 && Math.abs(p.z) <= 30_000_000 && Math.abs(p.y) <= 4096)) {
                    throw IllegalArgumentException("Invalid position")
                }
                return p
            }
        }
    }

    @JvmRecord
    data class Entry(
        val dimension: String,
        val asset: String,
        val delay: Int,
        val duration: Int,
        val origin: Point,
        val max: Point?,
        val scale: Float
    ) {
        fun active(world: String, tick: Long): Boolean = (dimension == world) && tick >= delay && tick - delay < duration

        fun contains(x: Double, y: Double, z: Double): Boolean = max != null && x >= origin.x && x < max.x && y >= origin.y && y < max.y && z >= origin.z && z < max.z
    }

    fun effect(world: String, tick: Long, x: Double, y: Double, z: Double): String? {
        for (e in entries) if (e.active(world, tick) && e.contains(x, y, z)) return e.asset
        return null
    }

    companion object {
        @JvmField val EMPTY: Scene = Scene(listOf())

        @JvmStatic
        fun text(buf: ByteBuffer, pattern: Pattern): String {
            val n = (buf.get().toInt() and 255)
            val bytes = ByteArray(n)
            buf.get(bytes)
            val value = String(bytes, StandardCharsets.US_ASCII)
            if (!pattern.matcher(value).matches()) throw IllegalArgumentException("Invalid identifier")
            return value
        }

        @JvmField val DIMENSION: Pattern = Pattern.compile("[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,96}")
        @JvmField val ID: Pattern = Pattern.compile("[a-z0-9_-]{1,64}")

        @JvmStatic
        fun decode(bytes: ByteArray): Scene {
            val buf = ByteBuffer.wrap(bytes)
            if (buf.get().toInt() != 1) throw IllegalArgumentException("Unknown scene version")
            val count = (buf.get().toInt() and 255)
            if (count > 32) throw IllegalArgumentException("Too many scene entries")
            val entries = ArrayList<Entry>()
            for (i in 0 until count) {
                val type = buf.get().toInt()
                val dimension = text(buf, DIMENSION)
                val asset = text(buf, ID)
                val delay = buf.getInt()
                val duration = buf.getInt()
                if (delay < 0 || delay > 1_728_000 || duration < 1 || duration > 1_728_000) {
                    throw IllegalArgumentException("Invalid scene times")
                }
                val p = Point.read(buf)
                if (type == 1) {
                    val max = Point.read(buf)
                    if (p.x >= max.x || p.y >= max.y || p.z >= max.z) throw IllegalArgumentException("Empty zone")
                    entries.add(Entry(dimension, asset, delay, duration, p, max, 0f))
                } else if (type == 2) {
                    val scale = buf.getFloat()
                    if (!(scale >= 0.125f && scale <= 32)) throw IllegalArgumentException("Invalid scale")
                    entries.add(Entry(dimension, asset, delay, duration, p, null, scale))
                } else throw IllegalArgumentException("Unknown scene entry")
            }
            if (buf.hasRemaining()) throw IllegalArgumentException("Trailing scene bytes")
            return Scene(entries.toList())
        }
    }
}
