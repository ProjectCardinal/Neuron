package org.projectcardinal.neuron

import com.google.gson.JsonObject
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

internal val scopes=listOf("floor","labyrinth","boss")
internal val tactics=listOf("Rally","Defend","Flank","Retreat","Shortcut")
internal data class Mark(val at:Int,val type:String,val name:String,val detail:String)
internal data class Edition(val id:Int,val author:String,val required:Int)
internal data class Chart(val floor:Int,val scope:String,val at:Int,val level:Int,val cells:Set<Int>,
    val marks:List<Mark>,val fresh:Boolean,val notice:String,val elapsed:Int,val page:Int,
    val older:Boolean,val edition:Edition?, val borrowed:Set<Int>?=null,val changes:Set<Int>?=null,
    val width:Int?=null,val depth:Int?=null) {
    fun quadrant(index:Int):Int {
        val xs=if(index%2==0) 0..12 else 13..24
        val zs=if(index<2) 0..12 else 13..24
        return cells.count { it%25 in xs && it/25 in zs }*100/(xs.count()*zs.count())
    }
    fun distance(from:Int,to:Int):Double? {
        if(from !in cells || to !in cells || width==null || depth==null) return null
        return kotlin.math.hypot((from%25-to%25)*(width/25.0),(from/25-to/25)*(depth/25.0))
    }
    companion object {
        fun decode(bytes:ByteArray):Chart {
            val j=readObject(bytes,30000)
            j.bounded("v",1..1)
            val cells=j.getAsJsonArray("cells").also { require(it.size()<=625) }.map {
                require(it.isJsonPrimitive && it.asJsonPrimitive.isNumber && it.asInt in 0..624 && it.asInt.toDouble()==it.asDouble)
                it.asInt
            }.toSet()
            val marks=j.rows("marks",80).map {
                val type=it.key("type")
                require(type in setOf("town","quest","labyrinth","enemy","boss","spawn","pin"))
                Mark(it.bounded("at",0..624).also { c->require(c in cells) },type,it.str("name",48),it.str("detail",80))
            }
            val edition=j.getAsJsonObject("edition")?.let {
                Edition(it.bounded("id",1..Int.MAX_VALUE),it.str("author",24),
                    it.bounded("required",30..50).also { n->require(n==30 || n==50) })
            }
            fun subset(key:String)=j.getAsJsonArray(key)?.also { require(it.size()<=625) }?.map {
                require(it.isJsonPrimitive && it.asJsonPrimitive.isNumber && it.asInt in cells && it.asInt.toDouble()==it.asDouble)
                it.asInt
            }?.toSet()
            return Chart(j.bounded("floor",1..100),j.key("scope").also { require(it in scopes) },
                j.bounded("at",-1..624),j.bounded("level",1..100),cells,marks,j["fresh"].asBoolean,
                j.str("notice"),j.bounded("elapsed",0..30000),j.bounded("page",0..1000000),j["older"].asBoolean,edition,
                subset("borrowed"),subset("changes"),if(j.has("width")) j.bounded("width",1..Int.MAX_VALUE) else null,
                if(j.has("depth")) j.bounded("depth",1..Int.MAX_VALUE) else null)
        }
    }
}

object Atlas {
    data class Request(val bytes:ByteArray):CustomPacketPayload { override fun type()=REQUEST }
    data class Result(val bytes:ByteArray):CustomPacketPayload { override fun type()=MAP }
    val REQUEST=CustomPacketPayload.Type<Request>(asset("map_request"))
    val MAP=CustomPacketPayload.Type<Result>(asset("map"))

    fun available()=FloorPolicy.current.atlas && ClientPlayNetworking.canSend(REQUEST)
    fun register() {
        PayloadTypeRegistry.serverboundPlay().register(REQUEST,StreamCodec.of(
            { b,s -> b.writeBytes(s.bytes) }, { b -> Request(Stage.read(b,256)) }))
        PayloadTypeRegistry.clientboundPlay().register(MAP,StreamCodec.of(
            { b,s -> b.writeBytes(s.bytes) }, { b -> Result(Stage.read(b,30000)) }))
        ClientPlayNetworking.registerGlobalReceiver(MAP) { packet,ctx ->
            val mc=ctx.client()
            if(!FloorPolicy.current.atlas || ctx.player()!==mc.player || !ScenePlayer.verified(mc.connection)) return@registerGlobalReceiver
            val screen=mc.gui.screen() as? AtlasScreen ?: return@registerGlobalReceiver
            runCatching { Chart.decode(packet.bytes) }.onSuccess(screen::receive)
                .onFailure { screen.error="Invalid chart" }
        }
    }
    internal fun send(r:JsonObject) {
        if(available()) ClientPlayNetworking.send(Request(r.toString().encodeToByteArray()))
    }
}
