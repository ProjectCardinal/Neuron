package org.projectcardinal.neuron

import com.google.gson.JsonObject
import java.util.UUID

internal val sockets = setOf("head","back","chest","waist","left","right")
internal val styles = setOf("sword","claymore","axe","thrust")
internal val templates = setOf("shop","quest","dialogue","party")
private val bones = sockets - setOf("waist","back") + setOf("left_leg","right_leg")
internal fun JsonObject.key(name:String): String {
    val value = get(name)
    require(value.isJsonPrimitive && value.asJsonPrimitive.isString && value.asString.matches(Regex("[a-z0-9_-]{1,64}")))
    return value.asString
}
internal fun JsonObject.bounded(name:String, range:IntRange):Int {
    val n = get(name)
    require(n.isJsonPrimitive && n.asJsonPrimitive.isNumber && n.asDouble in range.first.toDouble()..range.last.toDouble() && n.asDouble == n.asInt.toDouble())
    return n.asInt
}
internal data class PoseKey(val tick:Int,val angles:DoubleArray)
internal data class AvatarLook(val slots:Map<String,String>,val weapon:String?,val tracks:Map<String,List<PoseKey>>,
    val anchors:Map<String,DoubleArray> = emptyMap(),val backAccessory:Boolean=false) {
    fun sample(bone:String,time:Float):DoubleArray? {
        val frames = tracks[bone] ?: return null
        if(time<frames.first().tick || time>frames.last().tick) return null
        val end = frames.indexOfFirst { it.tick>=time }
        if(end<=0) return frames.first().angles
        val a=frames[end-1]; val b=frames[end]
        val u=(time-a.tick)/(b.tick-a.tick)
        val t=u*u*(3-2*u)
        return DoubleArray(3) { a.angles[it]+(b.angles[it]-a.angles[it])*t }
    }
    companion object {
        fun read(root:JsonObject): Map<UUID,AvatarLook> = buildMap {
            for (a in root.rows("avatars",32)) {
                val uuid=UUID.fromString(a.get("uuid").asString)
                require(uuid.toString()==a.get("uuid").asString && !containsKey(uuid))
                val slots = a.getAsJsonObject("slots") ?: JsonObject()
                val equip=slots.keySet().associateWith { require(it in sockets); slots.key(it) }
                val weapon=if(a.has("weapon")) a.key("weapon").also { require(it in styles) } else null
                val clips=a.getAsJsonObject("pose") ?: JsonObject()
                val tracks=clips.keySet().associateWith { bone ->
                    require(bone in bones)
                    var previous = -1
                    clips.rows(bone,32).map { f ->
                        val t=f.bounded("tick",0..2400)
                        require(t>previous)
                        previous=t
                        val angles=f.xyz("rotate")
                        require(f.getAsJsonArray("rotate").all { it.isJsonPrimitive && it.asJsonPrimitive.isNumber } &&
                            angles.all { it in -180.0..180.0 })
                        PoseKey(t,angles)
                    }.also { require(it.size>=2) }
                }
                val anchors=a.getAsJsonObject("anchors") ?: JsonObject()
                val offsets=anchors.keySet().associateWith { key ->
                    require(key in equip)
                    anchors.xyz(key).also { v -> require(v.all { it in -4.0..4.0 }) }
                }
                val accessory=a.get("backAccessory")?.let {
                    require(it.isJsonPrimitive && it.asJsonPrimitive.isBoolean && (!it.asBoolean || "back" in equip))
                    it.asBoolean
                }?:false
                put(uuid,AvatarLook(equip,weapon,tracks,offsets,accessory))
            }
        }
    }
}
internal fun validateTemplate(panel:JsonObject) {
    if(!panel.has("template")) return
    val kind=panel.key("template")
    require(kind in templates)
    for (r in panel.rows("rows",48)) {
        if (r.has("model")) r.key("model")
        when(kind) {
            "shop" -> r.bounded("price",0..999999999)
            "quest","party" -> r.bounded("percent",0..100)
        }
    }
}
internal data class InstallState(val total:Int,val loaded:Int,val canon:Boolean) {
    val locked get()=loaded<total
    companion object {
        fun parse(bytes:ByteArray):InstallState {
            require(bytes.size==4 && bytes[0].toInt()==1)
            val total=bytes[1].toInt()
            val loaded=bytes[2].toInt()
            require(total in 0..16 && loaded in 0..total && bytes[3].toInt() in 0..1)
            return InstallState(total,loaded,bytes[3].toInt()==1)
        }
    }
}
