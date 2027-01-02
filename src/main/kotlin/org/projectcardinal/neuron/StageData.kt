package org.projectcardinal.neuron

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import java.io.StringReader

internal fun JsonObject.str(key: String, max: Int = 64): String =
    get(key)?.asString?.take(max)?.filter { it >= ' ' && it != '§' }.orEmpty()
internal fun JsonObject.number(key: String, default: Double = 0.0): Double =
    get(key)?.asDouble?.also { require(it.isFinite()) } ?: default
internal fun JsonObject.int(key: String, default: Int = 0) = number(key, default.toDouble()).toInt()
internal fun JsonObject.rows(key: String, max: Int): List<JsonObject> =
    getAsJsonArray(key)?.also { require(it.size() <= max) }?.map { it.asJsonObject }.orEmpty()
internal fun JsonObject.id(key: String): String = str(key).also { require(ASSET.matches(it)) }
private val ASSET = Regex("[a-z0-9_-]{1,64}")
internal fun JsonObject.xyz(key: String): DoubleArray {
    val a = getAsJsonArray(key)
    require(a.size() == 3)
    return DoubleArray(3) { i -> a[i].asDouble.also { require(it in -30_000_000.0..30_000_000.0) } }
}

internal fun readObject(bytes: ByteArray, limit: Int): JsonObject {
    require(bytes.size in 2..limit)
    val reader = JsonReader(StringReader(bytes.decodeToString(throwOnInvalidSequence = true)))
    reader.strictness = Strictness.STRICT
    reader.nestingLimit = 12
    val root = JsonParser.parseReader(reader).asJsonObject
    require(reader.peek() == com.google.gson.stream.JsonToken.END_DOCUMENT)
    return root
}

internal data class StageData(
    val root: JsonObject, val revision: Int, val world: String,
    val zones: List<Zone>, val objects: List<JsonObject>, val camera: List<JsonObject>,
    val panels: List<JsonObject>, val avatars: Map<java.util.UUID,AvatarLook> = emptyMap(),
    val ultimate: Boolean = false, val skippable: Boolean = !ultimate, val startGameTick: Long? = null
) {
    data class Zone(val settings: JsonObject, val from: DoubleArray, val to: DoubleArray) {
        fun contains(x: Double, y: Double, z: Double) =
            x >= from[0] && x < to[0] && y >= from[1] && y < to[1] && z >= from[2] && z < to[2]
    }

    fun environment(x: Double, y: Double, z: Double) =
        zones.firstOrNull { it.contains(x,y,z) }?.settings ?: root.getAsJsonObject("environment") ?: EMPTY

    companion object {
        val EMPTY = JsonObject()
        const val MAX = 30_000
        fun decode(bytes: ByteArray): StageData {
            val root = readObject(bytes, MAX)
            // A presentation can never replace the authenticated player's identity.
            listOf("characters","choose","character").forEach { root.remove(it) }
            require(root.number("v") == 1.0 && root.int("revision") > 0)
            val world = root.str("world", 130)
            require(Scene.DIMENSION.matcher(world).matches())
            val base = root.getAsJsonObject("environment") ?: EMPTY
            fun validate(e: JsonObject) {
                for (field in listOf("music","ambience","shader","underwater","particles","sky","weather","sound","bloom","distortion"))
                    if (e.has(field)) e.id(field)
                for (field in listOf("fog","water","skyColor","light"))
                    if (e.has(field)) require(e.str(field).matches(Regex("#[0-9a-fA-F]{6}")))
                if (e.has("lock")) require(e.number("lock")==0.0 || e.number("lock")==1.0)
                for (field in listOf("fogEnd","time","volume","brightness","transition","intensity")) e.number(field)
            }
            validate(base)
            val zones = root.rows("zones", 64).map { z ->
                z.id("id"); z.number("priority")
                val settings = base.deepCopy()
                z.entrySet().forEach { settings.add(it.key,it.value) }
                validate(settings)
                val zone = Zone(settings,z.xyz("from"),z.xyz("to"))
                require((0..2).all { zone.from[it] < zone.to[it] })
                zone
            }.sortedWith(compareByDescending<Zone> { it.settings.int("priority") }.thenBy { it.settings.id("id") })
            val objects = root.rows("objects", 128)
            val ids = mutableSetOf<String>()
            for (o in objects) {
                require(ids.add(o.id("id")))
                o.xyz("at")
                if (o.has("end")) o.xyz("end")
                if (o.has("model")) o.id("model") else require(o.str("text").isNotBlank())
                for (key in listOf("fallback","material")) if(o.has(key)) o.id(key)
                if(o.has("cloth")) o.int("cloth")
                for (key in listOf("action","particle","sound","lod")) if (o.has(key)) o.id(key)
                for (key in listOf("scale","spin","radius","opacity","follow","period","start","duration","bob","billboard")) o.number(key)
                o.rows("frames",16).forEach { it.id("model") }
            }
            val camera = root.rows("camera",64)
            val ultimate = root.get("ultimate")?.let {
                require(it.isJsonPrimitive && it.asJsonPrimitive.isBoolean)
                it.asBoolean
            } ?: false
            var t = -1
            camera.forEach {
                it.xyz("at")
                it.number("yaw"); it.number("pitch"); it.str("line")
                if (it.has("sound")) it.id("sound")
                t = it.bounded("tick",t+1..Int.MAX_VALUE-1)
            }
            val policy = root.getAsJsonObject("cinematic")
            if (ultimate || policy!=null) require(camera.size >= 2 && camera.first().int("tick") == 0)
            val skippable = policy?.let {
                it.id("id")
                val skip = it.getAsJsonPrimitive("skippable")
                val protect = it.getAsJsonPrimitive("protect")
                require(skip != null && skip.isBoolean && protect != null && protect.isBoolean)
                require(!skip.asBoolean || (!ultimate && !protect.asBoolean))
                skip.asBoolean
            } ?: !ultimate
            val start = root.get("startGameTick")?.let {
                require(camera.isNotEmpty() && it.isJsonPrimitive && it.asJsonPrimitive.isNumber)
                it.asBigDecimal.longValueExact().also { n -> require(n >= 0) }
            }
            val panels = root.rows("panels",16)
            panels.forEach { panel ->
                validateTemplate(panel)
                panel.id("id"); panel.str("title")
                panel.rows("rows",48).forEach {
                    it.str("label"); it.str("type"); it.number("slot",-1.0)
                    it.rows("rewards",32).forEach { reward ->
                        reward.id("item")
                        reward.bounded("count",1..4096)
                    }
                    if (it.has("action")) it.id("action")
                }
            }
            root.rows("party",8).forEach { it.str("name"); it.number("hp"); it.number("maxHp",1.0) }
            root.rows("skills",8).forEach {
                it.id("id"); it.str("name"); it.number("cooldown")
                if (it.has("cooldownGroup")) it.id("cooldownGroup")
            }
            root.getAsJsonObject("receipt")?.let { receipt ->
                val action=receipt.id("action")
                require(receipt.str("reason",97).let { it.isNotBlank() && it.length<=96 })
                require(root.rows("skills",8).any { it.id("id")==action } ||
                    panels.any { p -> p.rows("rows",48).any { it.str("action")==action } } ||
                    objects.any { it.str("action")==action })
            }
            for (key in listOf("lock","combat","stamina","safe","shake")) root.number(key)
            for (key in listOf("title","floor","quest","open","notice","trail","impact")) root.str(key)
            return StageData(root,root.int("revision"), world,zones,objects,camera,panels,AvatarLook.read(root),ultimate,skippable,start)
        }
    }
}
