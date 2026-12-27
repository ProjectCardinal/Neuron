package org.projectcardinal.neuron;

import com.mojang.math.Transformation;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;
import org.projectcardinal.neuron.mixin.ServerAccess;

public final class ScenePlayer {
    private record Packet(byte[] bytes) implements CustomPacketPayload {
        static final Type<Packet> TYPE = new Type<>(Identifier.fromNamespaceAndPath("projectcardinal", "scene"));
        static final StreamCodec<FriendlyByteBuf, Packet> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeBytes(packet.bytes), buf -> {
                    if (buf.readableBytes() > 8192) throw new IllegalArgumentException("Scene too large");
                    byte[] data = new byte[buf.readableBytes()];
                    buf.readBytes(data);
                    return new Packet(data);
                });
        @Override public Type<Packet> type() { return TYPE; }
    }

    private static final Map<Scene.Entry, Display.ItemDisplay> displays = new HashMap<>();
    private static Scene scene = Scene.EMPTY;
    private static ClientLevel level;
    private static long age;
    private static Identifier effect;

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Packet.TYPE, Packet.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(Packet.TYPE, (packet, context) -> {
            var client = context.client();
            if (client.player != context.player() || !verified(client.getConnection())) return;
            reset();
            try {
                scene = Scene.decode(packet.bytes);
                level = client.level;
            } catch (IllegalArgumentException | java.nio.BufferUnderflowException invalid) {
                // Ignore malformed visuals without leaving the previous effect active.
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> reset());
        ClientTickEvents.END_CLIENT_TICK.register(ScenePlayer::tick);
    }

    private static boolean verified(ClientPacketListener listener) {
        return listener != null && ((ServerAccess) listener).neuron$server() instanceof Gateway gateway && gateway.verified();
    }

    public static Identifier activeEffect() { return effect; }

    static void reset() {
        displays.values().forEach(ScenePlayer::remove);
        displays.clear();
        level = null;
        effect = null;
        scene = Scene.EMPTY;
        age = 0;
    }

    private static void remove(Display.ItemDisplay display) {
        if (level != null && level.getEntity(display.getId()) == display) {
            level.removeEntity(display.getId(), Entity.RemovalReason.DISCARDED);
        }
    }

    private static void tick(Minecraft client) {
        if (level == null) return;
        var player = client.player;
        if (level != client.level || player == null || !verified(client.getConnection())) {
            reset();
            return;
        }
        String world = level.dimension().identifier().toString();
        String selected = scene.effect(world, age, player.getX(), player.getY(), player.getZ());
        effect = selected != null && exists(client, "post_effect", selected) ? asset(selected) : null;
        for (Scene.Entry entry : scene.entries()) {
            if (entry.max() != null) continue;
            var point = entry.origin();
            var display = displays.get(entry);
            boolean visible = entry.active(world, age)
                    && player.distanceToSqr(point.x(), point.y(), point.z()) <= 128 * 128
                    && exists(client, "items", entry.asset());
            if (display != null && (!visible || display.isRemoved())) {
                remove(display);
                displays.remove(entry);
            } else if (visible && display == null) {
                var model = new ItemStack(Items.PAPER);
                model.set(DataComponents.ITEM_MODEL, asset(entry.asset()));
                display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
                int id = -1;
                while (level.getEntity(id) != null) id--;
                display.setId(id);
                display.snapTo(point.x(), point.y(), point.z());
                display.setItemStack(model);
                display.setBrightnessOverride(Brightness.FULL_BRIGHT);
                display.setViewRange(2);
                display.setTransformation(new Transformation(null, null, new Vector3f(entry.scale()), null));
                level.addEntity(display);
                displays.put(entry, display);
            }
        }
        age++;
    }

    private static Identifier asset(String path) { return Identifier.fromNamespaceAndPath("projectcardinal", path); }
    private static boolean exists(Minecraft client, String folder, String name) {
        return client.getResourceManager().getResource(asset(folder + "/" + name + ".json")).isPresent();
    }
}
