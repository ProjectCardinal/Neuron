package org.projectcardinal.neuron

import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.minecraft.network.chat.Component
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import org.projectcardinal.protocol.FloorRules

object FloorPolicy {
    data class Message(val bytes:ByteArray):CustomPacketPayload { override fun type()=TYPE }
    val TYPE=CustomPacketPayload.Type<Message>(asset("floor_policy"))
    var current=FloorRules.OPEN
        private set
    fun reset() { current=FloorRules.OPEN }
    fun register() {
        ClientSendMessageEvents.ALLOW_CHAT.register { current.chat }
        ClientReceiveMessageEvents.ALLOW_CHAT.register { _,_,_,_,_ -> current.chat }
        PayloadTypeRegistry.clientboundPlay().register(TYPE,StreamCodec.of(
            { b,s -> b.writeBytes(s.bytes) }, { b -> Message(Stage.read(b,512)) }))
        ClientPlayNetworking.registerGlobalReceiver(TYPE) { packet,ctx ->
            val mc=ctx.client()
            if(ctx.player()!==mc.player || !ScenePlayer.verified(mc.connection)) return@registerGlobalReceiver
            val next=runCatching { FloorRules.read(readObject(packet.bytes,512)) }.getOrElse {
                mc.connection?.connection?.disconnect(Component.literal("Invalid floor rules."))
                return@registerGlobalReceiver
            }
            current=next
            FieldJournal.restrict(next)
            val close=when(mc.gui.screen()) {
                is AtlasScreen,is SurveyScreen -> !next.atlas || !next.publishing
                is JournalScreen,is InboxScreen -> !next.social
                is FieldMenu,is FieldPalette -> !next.social || !next.atlas
                else -> false
            }
            if(close) mc.gui.setScreen(null)
        }
    }
}
