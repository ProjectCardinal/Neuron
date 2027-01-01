package org.projectcardinal.neuron

import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.ConnectScreen
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier
import org.projectcardinal.neuron.mixin.ServerAccess

class Neuron : ClientModInitializer {
    @JvmRecord
    data class Frame(val body: ByteArray) : CustomPacketPayload {
        override fun type(): CustomPacketPayload.Type<Frame> = TYPE

        companion object {
            @JvmField val TYPE = CustomPacketPayload.Type<Frame>(
                Identifier.fromNamespaceAndPath("projectcardinal", "link")
            )
            @JvmField val CODEC: StreamCodec<FriendlyByteBuf, Frame> = StreamCodec.of(
                { buf, frame -> buf.writeBytes(frame.body) },
                { buf ->
                    require(buf.readableBytes() in 1..65) { "Invalid Neuron link frame" }
                    val body = ByteArray(buf.readableBytes())
                    buf.readBytes(body)
                    Frame(body)
                }
            )
        }
    }

    override fun onInitializeClient() {
        ThemePreference.CLIENT.load(FabricLoader.getInstance().getConfigDir())
        MixDesk.load()
        SceneStats.register()
        CartridgeProfile.register()
        ScenePlayer.register()
        Play.register()
        ReplayScreen.register()
        FieldJournal.register()
        PayloadTypeRegistry.clientboundConfiguration().register(Frame.TYPE, Frame.CODEC)
        PayloadTypeRegistry.serverboundConfiguration().register(Frame.TYPE, Frame.CODEC)
        PayloadTypeRegistry.serverboundConfiguration().register(ModReport.TYPE, ModReport.CODEC)
        ClientConfigurationConnectionEvents.INIT.register { listener, client ->
            PackTransfer.reset()
            client.execute { ScenePlayer.reset(); Stage.disconnect() }
            val server = (listener as ServerAccess).neuronServer() as? Gateway ?: return@register
            ConnectionState.last = "Authenticating"
            server.link = Link(server.entry, client.user.profileId, DeckScreen.FILE)
        }
        ClientConfigurationNetworking.registerGlobalReceiver(Frame.TYPE) { frame, context ->
            context.client().execute { handle(frame.body, context) }
        }
    }

    companion object {
        private fun handle(packet: ByteArray, context: ClientConfigurationNetworking.Context) {
            val access = (context.packetListener() as ServerAccess)
            val connection = access.neuronConnection()
            if (!connection.isConnected || connection.packetListener !== context.packetListener()) return
            val sender = context.responseSender()
            val server = access.neuronServer() as? Gateway
            val link = server?.link
            if (link == null) {
                sender.disconnect(Component.literal("No ProjectCardinal cartridge selected."))
                return
            }
            try {
                if (packet.size == Link.HELLO_SIZE) {
                    val first = link.offer(packet)
                    if (!first) {
                        sender.sendPacket(Frame(link.challengeFrame()))
                        return
                    }
                    val gui = context.client().gui
                    val previous = gui.screen()
                    val message = "${link.entry().address()}\nNetwork ID ${link.fingerprint().take(16)}\n\n" +
                        "This shares installed mod names, IDs and versions and automatically applies server packs. " +
                        "This network can display effects and models. Trust only a host you recognize."
                    val prompt = object : ConfirmScreen(
                        confirm@{ yes ->
                            if (server.link !== link || connection.packetListener !== context.packetListener() || !connection.isConnected) return@confirm
                            gui.setScreen(previous)
                            if (!yes || link.expired(System.nanoTime())) {
                                sender.disconnect(Component.literal("Network trust was not granted."))
                                return@confirm
                            }
                            try {
                                sender.sendPacket(Frame(link.challengeFrame()))
                            } catch (expired: IllegalStateException) {
                                sender.disconnect(Component.literal("Network approval expired. Reconnect to try again."))
                            }
                        },
                        Component.literal("Trust this network?"),
                        Component.literal(message),
                        Component.literal("Trust network"),
                        Component.literal("Cancel")
                    ) {
                        override fun tick() {
                            super.tick()
                            // ConnectScreen normally ticks the pending connection and handles disconnects.
                            if (previous is ConnectScreen) previous.tick()
                        }
                    }
                    gui.setScreen(prompt)
                    prompt.setDelay(10)
                    return
                }
                if (packet[0].toInt() != Link.VERSION) {
                    sender.disconnect(Component.literal("Incompatible ProjectCardinal server. Requires link v2."))
                    return
                }
                if (link.accept(packet)) {
                    ConnectionState.last = "Checking mods"
                    server.entry = link.entry()
                    for (report in ModReport.collect()) sender.sendPacket(report)
                    return
                }
            } catch (error: java.io.IOException) {
                sender.disconnect(Component.literal(error.message ?: "Network verification failed."))
                return
            } catch (error: Exception) {
                // Only expected verification failures share the generic disconnect message.
                if (error !is java.security.GeneralSecurityException &&
                    error !is IllegalArgumentException && error !is IllegalStateException
                ) throw error
            }
            sender.disconnect(Component.literal("ProjectCardinal link verification failed."))
        }
    }
}
