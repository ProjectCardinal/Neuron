package org.projectcardinal.neuron

import com.mojang.authlib.GameProfile
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext
import net.minecraft.client.Minecraft
import net.minecraft.client.model.HumanoidModel
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.RemotePlayer
import net.minecraft.client.renderer.entity.state.AvatarRenderState
import net.minecraft.client.renderer.entity.state.FallingBlockRenderState
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Pose
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.SwingAnimation
import net.minecraft.world.phys.Vec3
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

/** Private rendering stand-ins. They never enter ClientLevel, run a game tick, or receive packets. */
internal class ReplayProjection(
    val level: ClientLevel,
    val tape: ReplayTrack,
    private val anchor: Vec3
) {
    private val actors = tape.players.indices.map { i ->
        RemotePlayer(level,GameProfile(UUID.nameUUIDFromBytes("Neuron replay $i".toByteArray()),"Replay_P${i+1}")).apply {
            // 26.4 requires an initialized ID even for item model selection in a render-only actor.
            setId(-26000-i)
        }
    }
    private val items = arrayOfNulls<String>(actors.size)
    private val swing = LivingEntity.SwingDescription(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT,6)
    val localModels=mutableMapOf<Int,String>()
    fun head(index:Int,time:Int):Vec3 =
        project(location(tape.players[index][time].pos)).add(0.0,2.3,0.0)
    private var cursor = 0
    private val blocks = linkedMapOf<ReplayTrack.Position,String>()
    private var center = Vec3.ZERO
    var angle = 0
        private set

    fun centerOn(player: Int,tick: Int) {
        center = location(tape.players[player][tick].pos)
    }

    fun rotate() { angle = (angle + 90) % 360 }

    private fun location(p: ReplayTrack.Position) = Vec3(p.x/1000.0,p.y/1000.0,p.z/1000.0)
    private fun project(v: Vec3): Vec3 {
        val d = v.subtract(center)
        return anchor.add(when (angle) {
            90 -> Vec3(-d.z,d.y,d.x)
            180 -> Vec3(-d.x,d.y,-d.z)
            270 -> Vec3(d.z,d.y,-d.x)
            else -> d
        })
    }

    private fun updateBlocks(end: Int) {
        if (cursor > end) { blocks.clear(); cursor = 0 }
        while (cursor < end) {
            val action = tape.events[cursor++]
            val pos = action.at ?: continue
            when (action.kind) {
                "place" -> blocks[pos] = action.detail
                "break" -> blocks.remove(pos)
            }
        }
    }

    fun draw(ctx: LevelExtractionContext, time: Double) {
        if (ctx.level() !== level) return
        val mc = Minecraft.getInstance()
        val dispatcher = mc.entityRenderDispatcher
        val states = ctx.levelState().entityRenderStates
        val tick = time.toInt()
        val partial = (time-tick).toFloat()
        val viewer = mc.player?.position() ?: return
        updateBlocks(tape.through(tick))
        var count = 0
        for ((pos, id) in blocks) {
            val base = project(location(pos).add(.5,0.0,.5))
            if (base.distanceToSqr(viewer) > 32*32) continue
            val key = Identifier.tryParse(id) ?: continue
            val block = BuiltInRegistries.BLOCK.getOptional(key).orElse(null) ?: continue
            val state = FallingBlockRenderState()
            state.entityType = EntityTypes.FALLING_BLOCK
            state.x = base.x
            state.y = base.y
            state.z = base.z
            state.distanceToCameraSq = base.distanceToSqr(viewer)
            state.movingBlockRenderState.apply {
                blockState = block.defaultBlockState()
                blockPos = BlockPos.containing(base)
                randomSeedPos = blockPos
                biome = level.getBiome(blockPos)
                lightEngine = level.lightEngine
                cardinalLighting = level.cardinalLighting()
            }
            states.add(state)
            if (++count >= 128) break
        }

        for ((i, actor) in actors.withIndex()) {
            val track = tape.players[i]
            val f = track[tick]
            if (f.hp == 0 && tick-f.died >= 20) continue
            val next = track.getOrNull(tick+1)?.takeUnless { it.cut } ?: f
            val base = project(location(f.pos).lerp(location(next.pos),partial.toDouble()))
            if (base.distanceToSqr(viewer) > 64*64) continue
            val override=localModels[i]
            val selected=override?.let { "local:$it" } ?: f.item
            if (items[i] != selected) {
                items[i] = selected
                val key = Identifier.tryParse(f.item)
                val item = key?.let { BuiltInRegistries.ITEM.getOptional(it).orElse(null) }
                actor.setItemSlot(EquipmentSlot.MAINHAND,
                    override?.let(Wardrobe::model) ?: if (item == null || f.item == "air") ItemStack.EMPTY else ItemStack(item))
            }
            val turn = (next.yaw-f.yaw+5400)%3600-1800
            val yaw = angle + (f.yaw+turn*partial)/10f
            actor.setPos(base)
            actor.yRot = yaw
            actor.xRot = (f.pitch+(next.pitch-f.pitch)*partial)/10f
            actor.yHeadRot = yaw
            actor.yBodyRot = yaw
            actor.pose = if (f.flags and 1 != 0) Pose.CROUCHING else Pose.STANDING
            actor.setOldPosAndRot()
            // Build only the state needed by the native renderer. Live entity extraction expects
            // dispatcher and player-list context which are unavailable to a local projection.
            val state = AvatarRenderState()
            state.entityType = EntityTypes.PLAYER
            state.id = actor.id
            state.skin = actor.skin
            state.x = base.x
            state.y = base.y
            state.z = base.z
            state.distanceToCameraSq = base.distanceToSqr(viewer)
            state.lightCoords = when ((mc.gui.screen() as? ReplayScreen)?.lighting) {
                1 -> 0x00f000f0
                2 -> 0x00600080
                3 -> 0x00400040
                else -> dispatcher.getPackedLightCoords(actor,1f)
            }
            state.boundingBoxWidth = actor.bbWidth
            state.boundingBoxHeight = actor.bbHeight
            state.eyeHeight = actor.eyeHeight
            state.pose = actor.pose
            state.mainArm = HumanoidArm.RIGHT
            state.leftArmPose = HumanoidModel.ArmPose.EMPTY
            state.rightHandItemStack = actor.mainHandItem
            state.rightArmPose = if (actor.mainHandItem.isEmpty) HumanoidModel.ArmPose.EMPTY else HumanoidModel.ArmPose.ITEM
            state.currentSwing = swing
            mc.itemModelResolver.updateForLiving(state.rightHandItemState,actor.mainHandItem,
                ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,actor)
            state.bodyRot = yaw
            state.yRot = 0f
            state.xRot = actor.xRot
            state.ageInTicks = time.toFloat()
            state.walkAnimationPos = f.walk+(next.walk-f.walk)*partial
            state.walkAnimationSpeed = f.speed+(next.speed-f.speed)*partial
            state.hasRedOverlay = tick-f.hurt < 6
            state.isCrouching = f.flags and 1 != 0
            if (f.flags and 4 != 0) state.rightArmPose = HumanoidModel.ArmPose.BLOCK
            if (tick-f.swing in 0..5) {
                state.swingAnimation = (time-f.swing).toFloat()/6f
            }
            if (f.hp == 0) state.deathTime = (time-f.died).toFloat()+1
            states.add(state)
        }
    }

    companion object {
        fun anchor(mc: Minecraft): Vec3 {
            val player = requireNotNull(mc.player)
            val yaw = Math.toRadians(player.yRot.toDouble())
            return player.position().add(-sin(yaw)*6,0.0,cos(yaw)*6)
        }
    }
}
