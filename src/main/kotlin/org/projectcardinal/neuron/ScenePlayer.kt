package org.projectcardinal.neuron

import com.mojang.math.Transformation
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.multiplayer.ClientPacketListener
import net.minecraft.core.component.DataComponents
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier
import net.minecraft.util.Brightness
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import org.joml.Quaternionf
import org.joml.Vector3f
import org.projectcardinal.neuron.mixin.ServerAccess

object ScenePlayer {
    @JvmRecord
    private data class Packet(val channel: CustomPacketPayload.Type<Packet>, val bytes: ByteArray) : CustomPacketPayload {
        override fun type() = channel

        companion object {
            @JvmField val LEGACY: CustomPacketPayload.Type<Packet> = CustomPacketPayload.Type<Packet>(asset("scene"))
            @JvmField val V2: CustomPacketPayload.Type<Packet> = CustomPacketPayload.Type<Packet>(asset("scene_v2"))

            @JvmStatic
            fun codec(type: CustomPacketPayload.Type<Packet>): StreamCodec<FriendlyByteBuf, Packet> = StreamCodec.of(
                { buf, packet -> buf.writeBytes(packet.bytes) },
                { buf ->
                    if (buf.readableBytes() > 8192) throw IllegalArgumentException("Scene too large")
                    val data = ByteArray(buf.readableBytes())
                    buf.readBytes(data)
                    Packet(type, data)
                }
            )
        }
    }

    @JvmRecord
    private data class Model(
        val id: String?,
        val asset: String,
        val point: Scene.Point,
        val scale: Float,
        val rotation: DungeonScene.Rotation?
    )

    private val displays = mutableMapOf<Model, Display.ItemDisplay>()
    internal val count get()=displays.size
    @JvmStatic fun localDisplay(e:Display)=e.id<0 && (displays.containsValue(e) || Projections.contains(e))
    private var stream: SceneStream = SceneStream()
    private var fade: SceneFade = SceneFade()
    private var usingV2 = false
    private var scene: Scene = Scene.EMPTY
    private var level: ClientLevel? = null
    private var age = 0L
    private var effect: Identifier? = null

    @JvmStatic
    fun register() {
        for (type in listOf(Packet.LEGACY, Packet.V2)) {
            PayloadTypeRegistry.clientboundPlay().register(type, Packet.codec(type))
            ClientPlayNetworking.registerGlobalReceiver(
                type,
                { packet, context ->
                    val client = context.client()
                    val activeLevel = client.level ?: return@registerGlobalReceiver
                    if (client.player !== context.player() || !verified(client.connection)) return@registerGlobalReceiver
                    if (level !== client.level) reset()
                    if (type === Packet.V2) {
                        level = client.level
                        if (stream.receive(packet.bytes, activeLevel.dimension().identifier().toString(), age)) {
                            usingV2 = true
                            scene = Scene.EMPTY
                            if (stream.current() == null) clearVisuals()
                        }
                    } else if (!usingV2) {
                        reset()
                        try {
                            scene = Scene.decode(packet.bytes)
                            level = client.level
                        } catch (_: IllegalArgumentException) {
                            return@registerGlobalReceiver
                        } catch (_: java.nio.BufferUnderflowException) {
                            return@registerGlobalReceiver
                        }
                    }
                }
            )
        }
        HudElementRegistry.addFirst(
            asset("scene_transition"),
            { g ->
                val opacity = fade.opacity()
                if (opacity > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), (opacity shl 24))
            }
        )
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ -> reset() }
        ClientTickEvents.END_CLIENT_TICK.register(ScenePlayer::tick)
    }

    internal fun verified(listener: ClientPacketListener?): Boolean =
        ((listener as? ServerAccess)?.neuronServer() as? Gateway)?.verified() == true

    @JvmStatic
    fun activeEffect(): Identifier? = effect

    private fun clearVisuals() {
        fade = SceneFade()
        effect = null
        displays.values.forEach(ScenePlayer::remove)
        displays.clear()
    }

    @JvmStatic
    fun reset() {
        clearVisuals()
        stream = SceneStream()
        usingV2 = false
        level = null
        scene = Scene.EMPTY
        age = 0L
    }

    private fun remove(display: Display.ItemDisplay) {
        val level = level ?: return
        if (level.getEntity(display.id) === display) {
            level.removeEntity(display.id, Entity.RemovalReason.DISCARDED)
        }
    }

    private fun tick(client: Minecraft) {
        val level = level ?: return
        val player = client.player
        if (level !== client.level || player == null || !verified(client.connection)) {
            reset()
            return
        }
        val world = level.dimension().identifier().toString()
        val x = player.x
        val y = player.y
        val z = player.z
        stream.expire(age)
        val dungeon = stream.current()
        if (dungeon == null && scene.entries.isEmpty()) {
            age++
            return
        }
        val wanted = HashSet<Model>()
        if (dungeon != null) {
            val tick = stream.age(age)
            val ambience = dungeon.ambience(tick, x, y, z, { name -> exists(client, "post_effect", name) })
            val selected = fade.step(ambience, client.options.screenEffectScale().get() == 0.0)
            effect = selected?.let(::asset)
            for (e in dungeon.visible(tick, x, y, z, { name -> exists(client, "items", name) })) {
                wanted.add(Model(e.id, e.asset, e.origin, e.scale, e.rotation))
            }
        } else {
            val selected = scene.effect(world, age, x, y, z)
            effect = selected?.takeIf { exists(client, "post_effect", it) }?.let(::asset)
            for (entry in scene.entries) {
                val p = entry.origin
                if (entry.max == null && entry.active(world, age) && player.distanceToSqr(p.x, p.y, p.z) <= 128 * 128 && exists(client, "items", entry.asset)) {
                    wanted.add(Model(null, entry.asset, p, entry.scale, null))
                }
            }
        }
        displays.entries.removeIf { (model, display) ->
            val discard = model !in wanted || display.isRemoved
            if (discard) remove(display)
            discard
        }
        for (model in wanted) displays.computeIfAbsent(model, ScenePlayer::spawn)
        age++
    }

    private fun spawn(entry: Model): Display.ItemDisplay {
        val level = checkNotNull(level)
        val point = entry.point
        val model = ItemStack(Items.PAPER)
        model.set(DataComponents.ITEM_MODEL, asset(entry.asset))
        val display = Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level)
        var id = -1
        while (level.getEntity(id) != null) id--
        display.setId(id)
        display.snapTo(point.x, point.y, point.z)
        display.setItemStack(model)
        display.setBrightnessOverride(Brightness.FULL_BRIGHT)
        display.setViewRange(2f)
        SceneStats.shadow(display,entry.scale)
        val rotation = entry.rotation?.let { r ->
            val radians = (Math.PI / 180).toFloat()
            Quaternionf().rotationXYZ(r.x * radians, r.y * radians, r.z * radians)
        }
        display.setTransformation(Transformation(null, rotation, Vector3f(entry.scale), null))
        level.addEntity(display)
        return display
    }

    private fun asset(path: String): Identifier = Identifier.fromNamespaceAndPath("projectcardinal", path)

    private fun exists(client: Minecraft, folder: String, name: String): Boolean = client.resourceManager.getResource(asset("$folder/$name.json")).isPresent
}
