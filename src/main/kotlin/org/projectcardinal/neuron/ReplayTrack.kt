package org.projectcardinal.neuron

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlin.math.hypot

/** Only expanded Rust output is accepted. Sparse Paper input belongs in the offline compiler. */
internal class ReplayTrack private constructor(
    val synthetic: Boolean,
    val duration: Int,
    val players: List<List<Frame>>,
    val events: List<Action>
) {
    data class Position(val x: Int, val y: Int, val z: Int)
    class Frame(
        val pos: Position, val yaw: Int, val pitch: Int, val hp: Int, val max: Int,
        val item: String, val flags: Int, val cut: Boolean
    ) {
        var walk = 0f
        var speed = 0f
        var swing = -100
        var hurt = -100
        var died = -100
    }
    data class Action(
        val tick: Int, val actor: Int, val kind: String, val target: Int?,
        val at: Position?, val detail: String, val amount: Int
    )

    // Initialize animation phase once. Backward seeks and skipped frames produce the same poses.
    init {
        var cursor = 0
        for (tick in 0..duration) {
            for (track in players) {
                if (tick == 0) continue
                val f = track[tick]
                val prev = track[tick-1]
                if (!f.cut) {
                    val dx = (f.pos.x-prev.pos.x).toDouble()
                    val dz = (f.pos.z-prev.pos.z).toDouble()
                    f.speed = (hypot(dx,dz)*.004).coerceAtMost(1.0).toFloat()
                    f.walk = prev.walk + f.speed
                    f.swing = prev.swing
                    f.hurt = prev.hurt
                }
                if (f.hp == 0) f.died = if (prev.hp == 0) prev.died else tick
                if (f.hp < prev.hp) f.hurt = tick
            }
            while (cursor < events.size && events[cursor].tick == tick) {
                val e = events[cursor++]
                val actor = players[e.actor][tick]
                when (e.kind) {
                    "swing", "hit", "strike", "interact", "place", "break" ->
                        if (tick-actor.swing >= 3) actor.swing = tick
                    "damage" -> actor.hurt = tick
                }
                if (e.kind == "hit" && e.target != null) players[e.target][tick].hurt = tick
            }
        }
    }

    fun through(tick: Int): Int {
        var a = 0
        var b = events.size
        while (a < b) {
            val mid = (a+b) ushr 1
            if (events[mid].tick <= tick) a = mid+1 else b = mid
        }
        return a
    }

    companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
        private val label = Regex("[a-z0-9_:.\\-]{0,64}")
        private val actions = setOf("swing","hit","strike","damage","heal","use","interact","place",
            "break","drop","pickup","hand_off","defeat","respawn","teleport","ability","selection","map_claim")

        fun open(file: Path): ReplayTrack = Files.newInputStream(file,NOFOLLOW_LINKS).use(::read)

        fun read(stream: InputStream): ReplayTrack {
            val bytes = stream.readNBytes(MAX_BYTES+1)
            require(bytes.size <= MAX_BYTES)
            val input = JsonReader(ByteArrayInputStream(bytes).reader(Charsets.UTF_8))
            input.strictness = Strictness.STRICT
            val tracks = mutableListOf<List<Frame>>()
            val events = mutableListOf<Action>()
            var version = 0
            var hz = 0
            var duration = -1
            var synthetic = false
            input.fields { name -> when (name) {
                "version" -> version = input.number()
                "hz" -> hz = input.number()
                "duration" -> duration = input.number()
                "synthetic" -> synthetic = input.nextBoolean()
                "tracks" -> input.array(8) {
                    val frames = mutableListOf<Frame>()
                    input.array(3601) { frames.add(input.frame(frames.size)) }
                    tracks.add(frames)
                }
                "actions" -> input.array(8192) { events.add(input.action()) }
                else -> error("Unsupported track field")
            } }
            require(input.peek() == JsonToken.END_DOCUMENT)
            require(version == 1 && hz == 20 && duration in 0..3600)
            require(tracks.size in 1..8 && tracks.all { it.size == duration+1 })
            var prev = 0
            for (e in events) {
                require(e.tick in prev..duration && e.actor in tracks.indices)
                require(e.target == null || e.target in tracks.indices)
                prev = e.tick
            }
            return ReplayTrack(synthetic,duration,tracks,events)
        }

        private inline fun JsonReader.fields(block: (String)->Unit) {
            beginObject()
            val names = hashSetOf<String>()
            while (hasNext()) {
                val name = nextName()
                require(names.add(name))
                block(name)
            }
            endObject()
        }

        private inline fun JsonReader.array(limit: Int, block: ()->Unit) {
            beginArray()
            var count = 0
            while (hasNext()) {
                require(++count <= limit)
                block()
            }
            endArray()
        }

        private fun JsonReader.number(): Int {
            require(peek() == JsonToken.NUMBER)
            return nextInt()
        }

        private fun JsonReader.label(): String {
            require(peek() == JsonToken.STRING)
            return nextString().also { require(label.matches(it)) }
        }

        private fun JsonReader.position(): Position {
            beginArray()
            fun axis() = number().also { require(it in -100000000..100000000) }
            val result = Position(axis(),axis(),axis())
            endArray()
            return result
        }

        private fun JsonReader.frame(index: Int): Frame {
            var tick = -1
            var pos: Position? = null
            var yaw = -1801
            var pitch = -901
            var hp = -1
            var max = 0
            var item = ""
            var flags = -1
            var cut = false
            fields { key -> when (key) {
                "t" -> tick = number()
                "pos" -> pos = position()
                "yaw" -> yaw = number()
                "pitch" -> pitch = number()
                "hp" -> hp = number()
                "max" -> max = number()
                "item" -> item = label()
                "flags" -> flags = number()
                "cut" -> cut = nextBoolean()
                else -> error("Invalid frame")
            } }
            require(tick == index && yaw in -1800..1800 && pitch in -900..900)
            require(hp in 0..max && max in 1..100000000 && item.isNotEmpty() && flags in 0..7)
            return Frame(requireNotNull(pos),yaw,pitch,hp,max,item,flags,cut)
        }

        private fun JsonReader.action(): Action {
            var tick = -1
            var actor = -1
            var kind = ""
            var target: Int? = null
            var at: Position? = null
            var detail = ""
            var amount = 0
            fields { key -> when (key) {
                "t" -> tick = number()
                "actor" -> actor = number()
                "kind" -> kind = label()
                "target" -> target = number()
                "at" -> at = position()
                "detail" -> detail = label()
                "amount" -> amount = number()
                else -> error("Invalid action")
            } }
            require(kind in actions && amount in 0..100000000)
            if (kind == "hit" || kind == "hand_off") require(target != null)
            if (kind == "strike" || kind == "damage" || kind == "place" || kind == "break") require(at != null)
            return Action(tick,actor,kind,target,at,detail,amount)
        }
    }
}
