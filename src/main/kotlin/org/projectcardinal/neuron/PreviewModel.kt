package org.projectcardinal.neuron

import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Options
import net.minecraft.client.model.Model
import net.minecraft.client.model.geom.EntityModelSet
import net.minecraft.client.model.geom.ModelLayers
import net.minecraft.client.model.geom.ModelPart
import net.minecraft.client.model.geom.PartPose
import net.minecraft.client.model.geom.builders.CubeListBuilder
import net.minecraft.client.model.geom.builders.LayerDefinition
import net.minecraft.client.model.geom.builders.MeshDefinition
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.resources.Identifier
import net.minecraft.util.Unit
import net.minecraft.world.entity.player.PlayerModelPart
import net.minecraft.world.entity.player.PlayerSkin
import org.projectcardinal.neuron.ThemePreference.Companion.theme

/** Only Neuron's preview model uses the extra passes. The world player is never mutated. */
class PreviewModel(models: EntityModelSet, slim: Boolean) : Model.Simple(
    models.bakeLayer(if (slim) ModelLayers.PLAYER_SLIM else ModelLayers.PLAYER),
    RenderTypes::entityTranslucent
) {
    private val cape: Model.Simple
    private var skeleton: Model.Simple? = null
    private var joints: Model.Simple? = null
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
            skeleton = anatomy(false)
            joints = anatomy(true)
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
            draw(collector, pose, checkNotNull(skeleton), WHITE, Theme.alpha(theme().light, alpha))
            draw(collector, pose, checkNotNull(joints), WHITE, Theme.alpha(theme().glow, alpha))
        }
        pose.popPose()
    }

    companion object {
        private val WHITE: Identifier = Identifier.fromNamespaceAndPath("neuron", "textures/gui/halo.png")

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

        // A separate bone mesh with open eye sockets, vertebrae, ribs and articulated joints.
        // UVs sample the white center of the existing halo. Positions share the player model's axes.
        @JvmStatic
        fun anatomy(accents: Boolean): Model.Simple {
            val mesh = MeshDefinition()
            val cubes = CubeListBuilder.create().texOffs(1010, 1010)
            if (!accents) {
                cubes
                    .addBox(-3.7f, -8f, -3.4f, 7.4f, 2.9f, 6.8f)
                    .addBox(-3.5f, -5.1f, -2f, 7f, 3.7f, 5f)
                    .addBox(-0.55f, -5.1f, -3.4f, 1.1f, 2f, 1.5f)
                    .addBox(-3.5f, -3.2f, -3.4f, 7f, 0.9f, 1.5f)
                    .addBox(-2.6f, -1.8f, -3.1f, 5.2f, 1f, 3f)
                    .addBox(-0.6f, -1f, 0.4f, 1.2f, 12f, 1.3f)
                    .addBox(-5.4f, 1f, -0.65f, 10.8f, 1f, 1.3f)
                    .addBox(-0.45f, 2f, -2f, 0.9f, 5f, 0.65f)
                    .addBox(-3.4f, 10.3f, -1.3f, 6.8f, 1.6f, 2.6f)
                for (i in 0 until 4) {
                    val half = 3.7f - 0.22f * i
                    cubes.addBox(-half, 2.5f + i * 1.45f, -1.8f, half * 2, 0.6f, 0.6f)
                    for (s in intArrayOf(-1, 1)) {
                        cubes.addBox(s * (half - 0.3f) - 0.3f, 2.5f + i * 1.45f, -1.2f, 0.6f, 0.6f, 2.7f)
                    }
                }
            } else {
                for (i in 0 until 8) cubes.addBox(-0.9f, i * 1.3f, 0.25f, 1.8f, 0.52f, 1.7f)
            }
            for (side in intArrayOf(-1, 1)) {
                val arm = side * 5.8f
                val leg = (side * 2).toFloat()
                if (accents) {
                    cubes.addBox(side * 1.8f - 0.6f, -4.65f, -2.2f, 1.2f, 0.7f, 0.25f)
                    for (y in intArrayOf(1, 6, 10)) cubes.addBox(arm - 1, y.toFloat(), -1f, 2f, 1.3f, 2f)
                    for (y in intArrayOf(12, 17, 22)) cubes.addBox(leg - 1, y.toFloat(), -1f, 2f, 1.3f, 2f)
                } else {
                    cubes
                        .addBox(side * 3.1f - 0.4f, -5.1f, -3.4f, 0.8f, 2f, 1.5f)
                        .addBox(arm - 0.65f, 2f, -0.65f, 1.3f, 4.2f, 1.3f)
                        .addBox(arm - 0.95f, 11f, -0.8f, 1.9f, 1.6f, 1.6f)
                        .addBox(leg - 0.75f, 13f, -0.75f, 1.5f, 4.2f, 1.5f)
                        .addBox(leg - 1.1f, 23f, -2.5f, 2.2f, 1f, 3.6f)
                    for (d in floatArrayOf(-0.65f, 0.15f)) {
                        cubes
                            .addBox(arm + d, 7f, -0.42f, 0.55f, 3.3f, 0.84f)
                            .addBox(leg + d, 18f, -0.5f, 0.55f, 4.3f, 1f)
                    }
                }
            }
            mesh.root.addOrReplaceChild("scan", cubes, PartPose.ZERO)
            return Model.Simple(LayerDefinition.create(mesh, 2048, 2048).bakeRoot(), RenderTypes::entityTranslucent)
        }
    }
}
