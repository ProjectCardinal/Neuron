package org.projectcardinal.neuron

import com.google.gson.JsonObject
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier
import net.minecraft.world.phys.Vec3

internal fun asset(id: String) = Identifier.fromNamespaceAndPath("projectcardinal", id)

object Stage {
    data class Message(val bytes: ByteArray) : CustomPacketPayload {
        override fun type() = STAGE
    }
    data class Action(val bytes: ByteArray) : CustomPacketPayload {
        override fun type() = ACTION
    }
    data class Progress(val bytes: ByteArray) : CustomPacketPayload {
        override fun type() = MASTERY
    }
    data class Status(val bytes: ByteArray) : CustomPacketPayload {
        override fun type() = VITALS
    }
    data class PanelResult(val bytes: ByteArray) : CustomPacketPayload {
        override fun type() = PANEL
    }
    data class Install(val bytes:ByteArray):CustomPacketPayload {
        override fun type()=INSTALL
    }
    val INSTALL=CustomPacketPayload.Type<Install>(asset("install"))
    internal var installation=InstallState(0,0,false)
        private set
    val installing get()=installation.locked
    val PANEL = CustomPacketPayload.Type<PanelResult>(asset("panel"))
    val VITALS = CustomPacketPayload.Type<Status>(asset("vitals"))
    val MASTERY = CustomPacketPayload.Type<Progress>(asset("mastery"))
    var mastery: Mastery? = null
        private set
    fun disconnect() {
        ArrivalOverlay.reset()
        FloorPolicy.reset()
        Atmosphere.reset()
        CartridgeLibrary.flush()
        Studio.disconnect()
        FieldJournal.clear()
        installation=InstallState(0,0,false)
        StatusOverlay.reset()
        DualSense.endLink()
        mastery = null
        reset()
    }
    val STAGE = CustomPacketPayload.Type<Message>(asset("stage"))
    val ACTION = CustomPacketPayload.Type<Action>(asset("action"))
    internal var data: StageData? = null
        private set
    internal var env = StageData.EMPTY
        private set
    private var owner: ClientLevel? = null
    var age = 0
        private set
    private var skipped = false
    private var lastAction = -10
    internal fun rejectedPacket() { errors++ }
    var errors = 0
        private set
    var status = "Waiting for a floor"
        private set
    val lockAllowed get() = data?.root?.int("lock") == 1 && env.int("lock",1)==1
    private var lead = 0
    val filming get() = !skipped && lead == 0 && age <= (data?.camera?.lastOrNull()?.int("tick") ?: -1)
    val canSkip get() = filming && data?.skippable == true
    val root get() = data?.root ?: StageData.EMPTY
    var subtitle = ""
        private set
    var fade = 0
        private set

    internal fun read(buf: FriendlyByteBuf, limit: Int): ByteArray {
        require(buf.readableBytes() in 1..limit)
        return ByteArray(buf.readableBytes()).also { buf.readBytes(it) }
    }

    fun register() {
        ArrivalOverlay.register()
        FloorPolicy.register()
        Atlas.register()
        Studio.register()
        PayloadTypeRegistry.clientboundPlay().register(INSTALL,StreamCodec.of(
            { b,s -> b.writeBytes(s.bytes) }, { b -> Install(read(b,4)) }
        ))
        ClientPlayNetworking.registerGlobalReceiver(INSTALL) { packet,context ->
            val mc=context.client()
            if(context.player() !== mc.player || !ScenePlayer.verified(mc.connection)) return@registerGlobalReceiver
            try {
                installation=InstallState.parse(packet.bytes)
                if(!installing && mc.gui.screen() is InstallScreen) mc.gui.setScreen(null)
            } catch (_:IllegalArgumentException) {
                mc.connection?.connection?.disconnect(net.minecraft.network.chat.Component.literal("Invalid cartridge state."))
            }
        }
        PayloadTypeRegistry.clientboundPlay().register(PANEL, StreamCodec.of(
            { b, s -> b.writeBytes(s.bytes) }, { b -> PanelResult(read(b,4096)) }
        ))
        ClientPlayNetworking.registerGlobalReceiver(PANEL) { packet, context ->
            val mc = context.client()
            if (context.player() !== mc.player || !ScenePlayer.verified(mc.connection)) return@registerGlobalReceiver
            val screen = mc.gui.screen() as? SystemPanel ?: return@registerGlobalReceiver
            try { screen.receivePanel(readObject(packet.bytes,4096)) }
            catch (_: Exception) { errors++ }
        }
        PayloadTypeRegistry.clientboundPlay().register(VITALS, StreamCodec.of(
            { b, s -> b.writeBytes(s.bytes) }, { b -> Status(read(b,VitalState.MAX)) }
        ))
        ClientPlayNetworking.registerGlobalReceiver(VITALS) { packet, context ->
            val mc=context.client()
            val level=mc.level ?: return@registerGlobalReceiver
            if (context.player() !== mc.player || !ScenePlayer.verified(mc.connection)) return@registerGlobalReceiver
            val data=try { VitalState.decode(packet.bytes) } catch (_: Exception) {
                errors++
                return@registerGlobalReceiver
            }
            StatusOverlay.apply(level,data)
            data.level?.let(ArrivalOverlay::level)
            data.party?.let(FieldJournal::party)
            data.feedback?.let { DualSense.cue(it,mc) }
        }
        PayloadTypeRegistry.clientboundPlay().register(MASTERY, StreamCodec.of(
            { b, s -> b.writeBytes(s.bytes) }, { b -> Progress(read(b, Mastery.MAX)) }
        ))
        ClientPlayNetworking.registerGlobalReceiver(MASTERY) { packet, context ->
            val mc = context.client()
            if (context.player() !== mc.player || !ScenePlayer.verified(mc.connection)) return@registerGlobalReceiver
            val next = try { Mastery.decode(packet.bytes) } catch (_: Exception) {
                errors++
                return@registerGlobalReceiver
            }
            val last = mastery
            if (next.sequence > (last?.sequence ?: -1L)) {
                if (last != null && next.trees.any { t ->
                    val old = last.trees.find { it.id == t.id }
                    old != null && t.level*100+t.xp > old.level*100+old.xp
                }) StatusOverlay.masteryGain()
                mastery = next
            }
        }
        PayloadTypeRegistry.clientboundPlay().register(STAGE, StreamCodec.of(
            { b, s -> b.writeBytes(s.bytes) }, { b -> Message(read(b, StageData.MAX)) }
        ))
        PayloadTypeRegistry.serverboundPlay().register(ACTION, StreamCodec.of(
            { b, s -> b.writeBytes(s.bytes) }, { b -> Action(read(b, 256)) }
        ))
        ClientPlayNetworking.registerGlobalReceiver(STAGE) { packet, context ->
            val mc = context.client()
            val level = mc.level ?: return@registerGlobalReceiver
            if (context.player() !== mc.player || !ScenePlayer.verified(mc.connection)) return@registerGlobalReceiver
            val update = try { StageData.decode(packet.bytes) } catch (_: Exception) {
                errors++
                status = "Rejected invalid scene"
                return@registerGlobalReceiver
            }
            if (update.world != level.dimension().identifier().toString() ||
                (owner === level && update.revision <= (data?.revision ?: 0))) return@registerGlobalReceiver
            val offset = update.startGameTick?.let { level.gameTime - it } ?: 0L
            if (offset < -100) { errors++; return@registerGlobalReceiver }
            val lostLock=TargetLock.target!=null && update.root.int("lock")!=1
            reset()
            if(lostLock) TargetLock.lost("Lock disabled")
            owner = level
            data = update
            ArrivalOverlay.notice(update.root.str("notice"))
            val gateway = (mc.connection as? org.projectcardinal.neuron.mixin.ServerAccess)?.neuronServer() as? Gateway
            if (gateway != null) CartridgeLibrary.record(gateway.entry, update.root.str("floor"))
            age = offset.coerceIn(0L,Int.MAX_VALUE.toLong()).toInt()
            lead = (-offset).coerceAtLeast(0L).toInt()
            status = "Revision " + update.revision
            skipped = update.skippable && (!PlayOptions.movies || reduced(mc))
            if (update.panels.any { it.id("id") == root.str("open") }) Play.pending = true
        }
    }

    fun reduced(mc: Minecraft) = mc.options.screenEffectScale().get() == 0.0

    fun upgrade(track: String, node: Int): Boolean {
        val mc = Minecraft.getInstance()
        val snapshot = mastery ?: return false
        if (snapshot.general?.canBuy(track, node) != true ||
            !ScenePlayer.verified(mc.connection) || !ClientPlayNetworking.canSend(ACTION)) return false
        val purchase = JsonObject()
        purchase.addProperty("sequence", snapshot.sequence)
        purchase.addProperty("id", track)
        purchase.addProperty("node", node)
        val out = JsonObject()
        out.add("upgrade", purchase)
        ClientPlayNetworking.send(Action(out.toString().toByteArray()))
        return true
    }

    fun panel(request: org.projectcardinal.protocol.LinkWire.PanelRequest): Boolean {
        if (mastery?.panel != true || !ScenePlayer.verified(Minecraft.getInstance().connection) ||
            !ClientPlayNetworking.canSend(ACTION)) return false
        val packet = JsonObject()
        packet.addProperty("panel",request.actionId)
        packet.addProperty("requestId",request.requestId)
        ClientPlayNetworking.send(Action(packet.toString().toByteArray()))
        return true
    }

    fun send(name: String): Boolean {
        val stage = data ?: return false
        val mc = Minecraft.getInstance()
        if (owner !== mc.level || !ScenePlayer.verified(mc.connection) || !ClientPlayNetworking.canSend(ACTION) ||
            age - lastAction < 4 || !name.matches(Regex("[a-z0-9_-]{1,64}"))) return false
        val out = JsonObject()
        out.addProperty("revision",stage.revision)
        out.addProperty("action",name)
        ClientPlayNetworking.send(Action(out.toString().toByteArray()))
        lastAction = age
        return true
    }

    fun reset() {
        Projections.clear(owner)
        Soundscape.clear()
        owner = null
        data = null
        env = StageData.EMPTY
        age = 0
        lead = 0
        lastAction = -10
        subtitle = ""
        fade = 0
        status = "Waiting for a floor"
        TargetLock.clear()
        Play.pending = false
    }

    fun skip(): Boolean {
        if (!canSkip) return false
        endPlayback()
        return true
    }

    private fun endPlayback() {
        skipped = true
        subtitle = ""
        fade = 0
    }

    fun tick(mc: Minecraft) {
        val stage = data ?: return
        if (mc.isPaused) return
        val p = mc.player
        if (p == null || mc.level !== owner || !ScenePlayer.verified(mc.connection)) return reset()
        val area = stage.environment(p.x,p.y,p.z)
        if (area !== env) {
            env = area
            Soundscape.start(area)
        }
        if (!p.isAlive) endPlayback()
        if (lead > 0 && !skipped) {
            lead--
            return
        }
        else if (reduced(mc) || !PlayOptions.movies) skip()
        if (filming) {
            val frames = stage.camera
            val current = frames.lastOrNull { it.int("tick") <= age }
            subtitle = current?.str("line", 144).orEmpty()
            if (current?.int("tick") == age) Soundscape.cue(current.str("sound"))
            fade = if (reduced(mc)) 0 else ((10 - minOf(age,frames.last().int("tick")-age)).coerceAtLeast(0) * 22)
        } else { subtitle = ""; fade = 0 }
        Projections.tick(mc,stage,age)
        Soundscape.tick(mc,age)
        if (age < Int.MAX_VALUE) age++
    }

    @JvmStatic fun camera(partial: Float): DoubleArray? {
        val mc = Minecraft.getInstance()
        val p = mc.player ?: return null
        if (!filming || p.level() !== owner || !p.isAlive) return null
        val stage = data ?: return null
        val frames = stage.camera
        val t = if (reduced(mc)) {
            if (stage.skippable) return null
            0f // Hold a single view for the same duration without a moving camera.
        } else age + partial
        val a = frames.lastOrNull { it.int("tick") <= t } ?: return null
        val b = frames.firstOrNull { it.int("tick") > t } ?: a
        val u = ((t - a.int("tick")) / maxOf(1,b.int("tick")-a.int("tick"))).coerceIn(0f,1f)
        val start = a.xyz("at")
        val end = b.xyz("at")
        val position = Vec3(start[0],start[1],start[2]).lerp(Vec3(end[0],end[1],end[2]),u.toDouble())
        // The server controls range. Never point into a chunk the client hasn't received.
        if (!p.level().hasChunkAt(net.minecraft.core.BlockPos.containing(position))) {
            endPlayback()
            status = "Camera path outside loaded terrain"
            return null
        }
        return doubleArrayOf(position.x, position.y, position.z,
            Math.IEEEremainder(a.number("yaw"),360.0) + Math.IEEEremainder(b.number("yaw")%360-a.number("yaw")%360,360.0)*u,
            (a.number("pitch")*(1-u)+b.number("pitch")*u).coerceIn(-90.0,90.0))
    }
}
