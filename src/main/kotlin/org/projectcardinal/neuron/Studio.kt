package org.projectcardinal.neuron

import com.google.gson.JsonObject
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientPacketListener
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/** An offer controls visibility only. Brain must authorize every operation on the server. */
internal object Studio {
    private data class Request(val bytes: ByteArray) : CustomPacketPayload { override fun type() = REQUEST }
    private data class Response(val bytes: ByteArray) : CustomPacketPayload { override fun type() = RESPONSE }
    private val REQUEST = CustomPacketPayload.Type<Request>(asset("studio_request"))
    private val RESPONSE = CustomPacketPayload.Type<Response>(asset("studio"))
    private var owner: ClientPacketListener? = null
    private var sentAt: Long? = null
    private var pending: String? = null
    private var stale = false
    var entries = emptyList<StudioEntry>()
        private set

    fun disconnect() {
        owner = null
        sentAt = null
        pending = null
        stale = false
        entries = emptyList()
    }

    fun available(mc: Minecraft): Boolean = owner != null && owner === mc.connection &&
        ScenePlayer.verified(mc.connection) && ClientPlayNetworking.canSend(REQUEST)

    fun register() {
        PayloadTypeRegistry.serverboundPlay().register(REQUEST, StreamCodec.of(
            { b,s -> b.writeBytes(s.bytes) }, { b -> Request(Stage.read(b, StudioWire.MAX_REQUEST)) }))
        PayloadTypeRegistry.clientboundPlay().register(RESPONSE, StreamCodec.of(
            { b,s -> b.writeBytes(s.bytes) }, { b -> Response(Stage.read(b, StudioWire.MAX_RESPONSE)) }))
        ClientPlayNetworking.registerGlobalReceiver(RESPONSE) { packet, context ->
            val mc = context.client()
            if (context.player() !== mc.player || !ScenePlayer.verified(mc.connection)) return@registerGlobalReceiver
            val screen = mc.gui.screen() as? StudioScreen
            val reply = try { StudioWire.decode(packet.bytes) } catch (_: Exception) {
                if (pending != null) {
                    stale = true
                    pending = null
                    screen?.failed("Invalid reply. Refresh before retrying.")
                }
                return@registerGlobalReceiver
            }
            if (reply.op == "open") {
                if (owner === mc.connection) return@registerGlobalReceiver
                disconnect()
                owner = mc.connection
                entries = reply.entries
                return@registerGlobalReceiver
            }
            if (owner !== mc.connection || pending == null ||
                (reply.op != pending && reply.op != "error")) return@registerGlobalReceiver
            pending = null
            if (reply.error.isNotEmpty()) {
                screen?.failed(reply.error)
                return@registerGlobalReceiver
            }
            stale = false
            entries = reply.entries
            screen?.received(reply.op)
        }
    }

    fun timedOut(): Boolean {
        val sent = sentAt ?: return false
        if (pending == null || System.nanoTime() - sent < 10_000_000_000L) return false
        stale = true
        pending = null
        return true
    }

    fun send(mc: Minecraft, body: JsonObject): String? {
        if (!available(mc)) return "Studio unavailable on this server."
        if (pending != null) return "Waiting for Brain."
        if (sentAt?.let { System.nanoTime() - it < 350_000_000L } == true) return "Please wait a moment."
        val op = body["op"].asString
        if (stale && op != "list") return "Refresh first. The last request may have finished."
        val bytes = body.toString().encodeToByteArray()
        if (bytes.size > StudioWire.MAX_REQUEST) return "Request too large."
        pending = op
        sentAt = System.nanoTime()
        return try {
            ClientPlayNetworking.send(Request(bytes))
            null
        } catch (_: IllegalStateException) {
            pending = null
            stale = true
            "Connection changed. Refresh before retrying."
        }
    }
}
