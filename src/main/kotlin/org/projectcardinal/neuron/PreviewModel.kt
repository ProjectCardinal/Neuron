package org.projectcardinal.neuron

import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Options
import net.minecraft.client.model.Model
import net.minecraft.client.model.geom.EntityModelSet
import net.minecraft.client.model.geom.ModelLayers
import net.minecraft.client.model.geom.ModelPart
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.resources.Identifier
import net.minecraft.util.Unit
import net.minecraft.world.entity.player.PlayerModelPart
import net.minecraft.world.entity.player.PlayerSkin

/** Only Neuron's preview model uses the extra passes. The world player is never mutated. */
class PreviewModel(private val models: EntityModelSet, slim: Boolean) : Model.Simple(
    models.bakeLayer(if (slim) ModelLayers.PLAYER_SLIM else ModelLayers.PLAYER),
    RenderTypes::entityTranslucent
) {
    private val cape: Model.Simple
    private var skeleton: Model.Simple? = null
    private var cloak: Identifier? = null
    private var frame: PreviewMotion.Frame = PreviewMotion.Frame.PLAYER

    init {
        cape = Model.Simple(models.bakeLayer(ModelLayers.PLAYER_CAPE), RenderTypes::entityTranslucent)
        cape.root().getChild("body").getChild("cape").xRot = -0.18f
    }

    fun update(options: Options, profile: PlayerSkin, camera: PreviewMotion.Frame) {
        frame = camera
        layers(root(), options::isModelPartEnabled)
        cloak = profile.cape()?.takeIf { options.isModelPartEnabled(PlayerModelPart.CAPE) }?.texturePath()
        if (camera.bones > 0 && skeleton == null) {
            skeleton = Model.Simple(models.bakeLayer(ModelLayers.SKELETON), RenderTypes::entityTranslucent)
        }
    }

    fun submit(pose: PoseStack, collector: SubmitNodeCollector, skin: Identifier) {
        val camera = frame
        pose.pushPose()
        pose.translate(0f, 0.5f, 0f)
        pose.scale(camera.zoom, camera.zoom, camera.zoom)
        pose.translate(-camera.x / 16, (camera.y - 24) / 16, 0f)
        val alpha = Math.round(camera.bones * 255)
        if (alpha < 255) {
            val tint = (((255 - alpha) shl 24) or 0xffffff)
            draw(collector, pose, this, skin, tint)
            cloak?.let { draw(collector, pose, cape, it, tint) }
        }
        if (alpha > 0) {
            draw(collector, pose, checkNotNull(skeleton), BONES, (alpha shl 24) or 0xffffff)
        }
        pose.popPose()
    }

    companion object {
        private val BONES = Identifier.withDefaultNamespace("textures/entity/skeleton/skeleton.png")

        @JvmStatic
        fun layers(root: ModelPart, enabled: java.util.function.Predicate<PlayerModelPart>) {
            root.getChild("head").getChild("hat").visible = enabled.test(PlayerModelPart.HAT)
            root.getChild("body").getChild("jacket").visible = enabled.test(PlayerModelPart.JACKET)
            root.getChild("left_arm").getChild("left_sleeve").visible = enabled.test(PlayerModelPart.LEFT_SLEEVE)
            root.getChild("right_arm").getChild("right_sleeve").visible = enabled.test(PlayerModelPart.RIGHT_SLEEVE)
            root.getChild("left_leg").getChild("left_pants").visible = enabled.test(PlayerModelPart.LEFT_PANTS_LEG)
            root.getChild("right_leg").getChild("right_pants").visible = enabled.test(PlayerModelPart.RIGHT_PANTS_LEG)
        }

        private fun draw(
            collector: SubmitNodeCollector,
            pose: PoseStack,
            model: Model.Simple,
            texture: Identifier,
            argb: Int
        ) {
            collector.submitModel(
                model,
                Unit.INSTANCE,
                pose,
                model.renderType(texture),
                0xf000f0,
                OverlayTexture.NO_OVERLAY,
                argb,
                null,
                0
            )
        }

    }
}
