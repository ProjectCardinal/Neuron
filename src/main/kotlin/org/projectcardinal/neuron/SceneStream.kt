package org.projectcardinal.neuron

import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.util.regex.Pattern
import org.projectcardinal.neuron.DungeonScene.Ambience
import org.projectcardinal.neuron.DungeonScene.Entry
import org.projectcardinal.neuron.DungeonScene.Rotation
import org.projectcardinal.neuron.Scene.Companion.DIMENSION
import org.projectcardinal.neuron.Scene.Companion.ID

/** Ordered v2 commands for a single play connection. Partial snapshots never reach the renderer. */
class SceneStream {
    private var live: DungeonScene? = null
    private var staging: DungeonScene? = null
    private var revision = 0
    private var pendingRevision = 0
    private var nextPage = 0
    private var pages = 0
    private var started = 0L
    private var deadline = 0L

    fun current(): DungeonScene? = live

    fun age(clock: Long): Long = clock - started

    fun expire(clock: Long) {
        if (staging != null && clock >= deadline) staging = null
    }

    fun receive(bytes: ByteArray, world: String, clock: Long): Boolean {
        expire(clock)
        try {
            val b = ByteBuffer.wrap(bytes)
            require(bytes.size <= 8192 && b.get().toInt() == 2)
            val op = b.get().toInt()
            val seq = b.getInt()
            val instance = Scene.text(b, ID)
            if (seq <= revision || seq < pendingRevision) return false
            if (op == 0) return page(b, seq, instance, world, clock)
            if (op == 5) {
                require(!b.hasRemaining() && (live?.instance == instance || staging?.instance == instance))
                staging = null
                live = null
                pendingRevision = 0
                revision = seq
                return true
            }
            val scene = live ?: return false
            require(staging == null && scene.instance == instance && scene.dimension == world && seq == revision + 1)
            // Validate the entire command before mutating any live index.
            when (op) {
                1 -> {
                    val global = ambience(b)
                    require(!b.hasRemaining())
                    scene.global = global
                }
                2 -> {
                    val entry = entry(b, age(clock))
                    require(!b.hasRemaining())
                    scene.put(entry, false)
                }
                3 -> {
                    val id = Scene.text(b, ID)
                    require(!b.hasRemaining())
                    scene.remove(id)
                }
                4 -> {
                    val zone = Scene.text(b, ID)
                    val asset = Scene.text(b, ID)
                    val transition = transition(b)
                    require(!b.hasRemaining())
                    scene.change(zone, asset, transition)
                }
                else -> throw IllegalArgumentException("Unknown scene operation")
            }
            revision = seq
            return true
        } catch (invalid: IllegalArgumentException) {
            return false
        } catch (invalid: BufferUnderflowException) {
            return false
        }
    }

    private fun page(b: ByteBuffer, seq: Int, instance: String, world: String, clock: Long): Boolean {
        val index = (b.getShort().toInt() and 65535)
        val total = (b.getShort().toInt() and 65535)
        val dimension = Scene.text(b, DIMENSION)
        val global = ambience(b)
        val count = (b.get().toInt() and 255)
        require((dimension == world) && total >= 1 && total <= 128 && index < total && count <= 32 && (index == total - 1 || count == 32) && (total == 1 || count > 0))
        if (index == 0) {
            require(seq > pendingRevision)
            staging = DungeonScene(instance, dimension, global)
            pendingRevision = seq
            pages = total
            nextPage = 0
            deadline = clock + 600
        }
        val pending = staging ?: return false
        require(seq == pendingRevision && index == nextPage && total == pages &&
            pending.instance == instance && pending.dimension == dimension && pending.global == global)
        try {
            for (i in 0 until count) pending.put(entry(b, 0L), true)
            require(!b.hasRemaining())
        } catch (invalid: IllegalArgumentException) {
            staging = null
            throw invalid
        } catch (invalid: BufferUnderflowException) {
            staging = null
            throw invalid
        }
        if (++nextPage != pages) return false
        live = pending
        staging = null
        revision = seq
        pendingRevision = 0
        started = clock
        return true
    }

    companion object {
        private val OPTIONAL_ID: Pattern = Pattern.compile("[a-z0-9_-]{0,64}")

        private fun require(valid: Boolean) {
            if (!valid) throw IllegalArgumentException("Invalid scene frame")
        }

        private fun transition(b: ByteBuffer): Int {
            val ticks = (b.getShort().toInt() and 65535)
            require(ticks <= 200)
            return ticks
        }

        private fun ambience(b: ByteBuffer): Ambience {
            val asset = Scene.text(b, OPTIONAL_ID)
            return Ambience(asset.ifEmpty { null }, transition(b))
        }

        private fun entry(b: ByteBuffer, age: Long): Entry {
            val type = b.get().toInt()
            val id = Scene.text(b, ID)
            val asset = Scene.text(b, ID)
            val delay = b.getInt()
            val duration = b.getInt()
            require(delay in 0..1_728_000 && duration in 0..1_728_000)
            val from = Scene.Point.read(b)
            if (type == 1) {
                val to = Scene.Point.read(b)
                require(from.x < to.x && from.y < to.y && from.z < to.z)
                return Entry(id, asset, age + delay, duration, from, to, b.getShort().toInt(), transition(b), 0f, null)
            }
            require(type == 2)
            val scale = b.getFloat()
            val x = b.getFloat()
            val y = b.getFloat()
            val z = b.getFloat()
            require(scale >= 0.125f && scale <= 32 && Math.abs(x) <= 360 && Math.abs(y) <= 360 && Math.abs(z) <= 360)
            return Entry(id, asset, age + delay, duration, from, null, 0, 0, scale, Rotation(x, y, z))
        }
    }
}
