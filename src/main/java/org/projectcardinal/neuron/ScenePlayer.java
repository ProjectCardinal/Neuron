package org.projectcardinal.neuron;

import com.mojang.math.Transformation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.projectcardinal.neuron.mixin.ServerAccess;

public final class ScenePlayer {
    private record Packet(Type<Packet> type, byte[] bytes) implements CustomPacketPayload {
        static final Type<Packet> LEGACY = new Type<>(asset("scene"));
        static final Type<Packet> V2 = new Type<>(asset("scene_v2"));
        static StreamCodec<FriendlyByteBuf, Packet> codec(Type<Packet> type) {
            return StreamCodec.of((buf, packet) -> buf.writeBytes(packet.bytes), buf -> {
                if (buf.readableBytes() > 8192) throw new IllegalArgumentException("Scene too large");
                byte[] data = new byte[buf.readableBytes()];
                buf.readBytes(data);
                return new Packet(type, data);
            });
        }
    }

    private record Model(String id, String asset, Scene.Point point, float scale, DungeonScene.Rotation rotation) {}
    private static final Map<Model, Display.ItemDisplay> displays = new HashMap<>();
    private static SceneStream stream = new SceneStream();
    private static SceneFade fade = new SceneFade();
    private static boolean usingV2;
    private static Scene scene = Scene.EMPTY;
    private static ClientLevel level;
    private static long age;
    private static Identifier effect;

    static void register() {
        for (var type : List.of(Packet.LEGACY, Packet.V2)) {
            PayloadTypeRegistry.clientboundPlay().register(type, Packet.codec(type));
            ClientPlayNetworking.registerGlobalReceiver(type, (packet, context) -> {
                var client = context.client();
                if (client.player != context.player() || client.level == null || !verified(client.getConnection())) return;
                if (level != client.level) reset();
                if (type == Packet.V2) {
                    level = client.level;
                    if (stream.receive(packet.bytes, level.dimension().identifier().toString(), age)) {
                        usingV2 = true;
                        scene = Scene.EMPTY;
                        if (stream.current() == null) clearVisuals();
                    }
                } else if (!usingV2) {
                    reset();
                    try {
                        scene = Scene.decode(packet.bytes);
                        level = client.level;
                    } catch (IllegalArgumentException | java.nio.BufferUnderflowException invalid) {
                        // A malformed legacy replacement clears its old visuals.
                    }
                }
            });
        }
        HudElementRegistry.addFirst(asset("scene_transition"), g -> {
            int opacity = fade.opacity();
            if (opacity > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), opacity << 24);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> reset());
        ClientTickEvents.END_CLIENT_TICK.register(ScenePlayer::tick);
    }

    private static boolean verified(ClientPacketListener listener) {
        return listener != null && ((ServerAccess) listener).neuron$server() instanceof Gateway gateway && gateway.verified();
    }

    public static Identifier activeEffect() { return effect; }

    private static void clearVisuals() {
        fade = new SceneFade();
        effect = null;
        displays.values().forEach(ScenePlayer::remove);
        displays.clear();
    }

    static void reset() {
        clearVisuals();
        stream = new SceneStream();
        usingV2 = false;
        level = null;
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
        double x = player.getX(), y = player.getY(), z = player.getZ();
        stream.expire(age);
        var dungeon = stream.current();
        if (dungeon == null && scene.entries().isEmpty()) {
            age++;
            return;
        }
        Set<Model> wanted = new HashSet<>();
        if (dungeon != null) {
            long tick = stream.age(age);
            var ambience = dungeon.ambience(tick, x, y, z, name -> exists(client, "post_effect", name));
            String selected = fade.step(ambience, client.options.screenEffectScale().get() == 0);
            effect = selected == null ? null : asset(selected);
            for (var e : dungeon.visible(tick, x, y, z, name -> exists(client, "items", name))) {
                wanted.add(new Model(e.id(), e.asset(), e.origin(), e.scale(), e.rotation()));
            }
        } else {
            String selected = scene.effect(world, age, x, y, z);
            effect = selected != null && exists(client, "post_effect", selected) ? asset(selected) : null;
            for (var entry : scene.entries()) {
                var p = entry.origin();
                if (entry.max() == null && entry.active(world, age)
                        && player.distanceToSqr(p.x(), p.y(), p.z()) <= 128 * 128
                        && exists(client, "items", entry.asset())) {
                    wanted.add(new Model(null, entry.asset(), p, entry.scale(), null));
                }
            }
        }
        displays.entrySet().removeIf(pair -> {
            if (wanted.contains(pair.getKey()) && !pair.getValue().isRemoved()) return false;
            remove(pair.getValue());
            return true;
        });
        for (var model : wanted) displays.computeIfAbsent(model, ScenePlayer::spawn);
        age++;
    }

    private static Display.ItemDisplay spawn(Model entry) {
        var point = entry.point();
        var model = new ItemStack(Items.PAPER);
        model.set(DataComponents.ITEM_MODEL, asset(entry.asset()));
        var display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
        int id = -1;
        while (level.getEntity(id) != null) id--;
        display.setId(id);
        display.snapTo(point.x(), point.y(), point.z());
        display.setItemStack(model);
        display.setBrightnessOverride(Brightness.FULL_BRIGHT);
        display.setViewRange(2);
        var r = entry.rotation();
        float radians = (float) (Math.PI / 180);
        var rotation = r == null ? null : new Quaternionf().rotationXYZ(
                r.x() * radians, r.y() * radians, r.z() * radians);
        display.setTransformation(new Transformation(null, rotation, new Vector3f(entry.scale()), null));
        level.addEntity(display);
        return display;
    }

    private static Identifier asset(String path) { return Identifier.fromNamespaceAndPath("projectcardinal", path); }
    private static boolean exists(Minecraft client, String folder, String name) {
        return client.getResourceManager().getResource(asset(folder + "/" + name + ".json")).isPresent();
    }
}
