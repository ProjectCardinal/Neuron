package org.projectcardinal.neuron;

import org.projectcardinal.neuron.mixin.ServerAccess;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public final class Neuron implements ClientModInitializer {
    record Frame(byte[] body) implements CustomPacketPayload {
        static final Type<Frame> TYPE = new Type<>(Identifier.fromNamespaceAndPath("projectcardinal", "link"));
        static final StreamCodec<FriendlyByteBuf, Frame> CODEC = StreamCodec.of(
                (buf, frame) -> buf.writeBytes(frame.body), buf -> {
                    if (buf.readableBytes() < 1 || buf.readableBytes() > 65) {
                        throw new IllegalArgumentException("Invalid Neuron link frame");
                    }
                    byte[] body = new byte[buf.readableBytes()];
                    buf.readBytes(body);
                    return new Frame(body);
                });

        @Override public Type<Frame> type() { return TYPE; }
    }

    @Override
    public void onInitializeClient() {
        ThemePreference.CLIENT.load(FabricLoader.getInstance().getConfigDir());
        ScenePlayer.register();
        PayloadTypeRegistry.clientboundConfiguration().register(Frame.TYPE, Frame.CODEC);
        PayloadTypeRegistry.serverboundConfiguration().register(Frame.TYPE, Frame.CODEC);
        PayloadTypeRegistry.serverboundConfiguration().register(ModReport.TYPE, ModReport.CODEC);
        ClientConfigurationConnectionEvents.INIT.register((listener, client) -> {
            client.execute(ScenePlayer::reset);
            if (((ServerAccess) listener).neuron$server() instanceof Gateway server) {
                server.link = new Link(server.entry, client.getUser().getProfileId(), DeckScreen.FILE);
            }
        });
        ClientConfigurationNetworking.registerGlobalReceiver(Frame.TYPE, (frame, context) ->
                context.client().execute(() -> handle(frame.body, context)));
    }

    private static void handle(byte[] packet, ClientConfigurationNetworking.Context context) {
        var access = (ServerAccess) context.packetListener();
        var connection = access.neuron$connection();
        if (!connection.isConnected() || connection.getPacketListener() != context.packetListener()) return;
        var sender = context.responseSender();
        if (!(access.neuron$server() instanceof Gateway server) || server.link == null) {
            sender.disconnect(Component.literal("No ProjectCardinal cartridge selected."));
            return;
        }
        Link link = server.link;
        try {
            if (packet.length == Link.HELLO_SIZE) {
                boolean first = link.offer(packet);
                if (!first) {
                    sender.sendPacket(new Frame(link.challengeFrame()));
                    return;
                }
                var gui = context.client().gui;
                var previous = gui.screen();
                String id = link.fingerprint();
                String message = link.entry().address() + "\nNetwork ID " + id.substring(0, 16)
                        + "\n\nThis shares installed mod names, IDs and versions and automatically applies server packs."
                        + " This network can display effects and models. Trust only a host you recognize.";
                var prompt = new ConfirmScreen(yes -> {
                    if (server.link != link || connection.getPacketListener() != context.packetListener()
                            || !connection.isConnected()) return;
                    gui.setScreen(previous);
                    if (!yes || link.expired(System.nanoTime())) {
                        sender.disconnect(Component.literal("Network trust was not granted."));
                        return;
                    }
                    try {
                        sender.sendPacket(new Frame(link.challengeFrame()));
                    } catch (IllegalStateException expired) {
                        sender.disconnect(Component.literal("Network approval expired. Reconnect to try again."));
                    }
                }, Component.literal("Trust this network?"), Component.literal(message),
                        Component.literal("Trust network"), Component.literal("Cancel")) {
                    @Override public void tick() {
                        super.tick();
                        // ConnectScreen normally ticks the pending connection and handles disconnects.
                        if (previous instanceof ConnectScreen) previous.tick();
                    }
                };
                gui.setScreen(prompt);
                prompt.setDelay(10);
                return;
            }
            if (packet[0] != Link.VERSION) {
                sender.disconnect(Component.literal("Incompatible ProjectCardinal server. Requires link v2."));
                return;
            }
            if (link.accept(packet)) {
                server.entry = link.entry();
                for (ModReport report : ModReport.collect()) sender.sendPacket(report);
                return;
            }
        } catch (java.io.IOException error) {
            sender.disconnect(Component.literal(error.getMessage()));
            return;
        } catch (java.security.GeneralSecurityException | IllegalArgumentException | IllegalStateException error) {
            // Reject malformed credentials, unexpected state or invalid metadata.
        }
        sender.disconnect(Component.literal("ProjectCardinal link verification failed."));
    }
}
