package org.projectcardinal.neuron;

import static org.projectcardinal.neuron.ThemePreference.theme;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Options;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerSkin;

/** Only Neuron's preview model uses the extra passes. The world player is never mutated. */
public final class PreviewModel extends Model.Simple {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("neuron", "textures/gui/halo.png");
    private final Model.Simple cape;
    private Model.Simple skeleton, joints;
    private Identifier cloak;
    private PreviewMotion.Frame frame = PreviewMotion.Frame.PLAYER;

    PreviewModel(EntityModelSet models, boolean slim) {
        super(models.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), RenderTypes::entityTranslucent);
        cape = new Model.Simple(models.bakeLayer(ModelLayers.PLAYER_CAPE), RenderTypes::entityTranslucent);
        cape.root().getChild("body").getChild("cape").xRot = -.18f;
    }

    void update(Options options, PlayerSkin profile, PreviewMotion.Frame camera) {
        frame = camera;
        layers(root(), options::isModelPartEnabled);
        cloak = profile.cape() != null && options.isModelPartEnabled(PlayerModelPart.CAPE)
                ? profile.cape().texturePath() : null;
        if (camera.bones() > 0 && skeleton == null) {
            skeleton = anatomy(false);
            joints = anatomy(true);
        }
    }

    static void layers(ModelPart root, java.util.function.Predicate<PlayerModelPart> enabled) {
        root.getChild("head").getChild("hat").visible = enabled.test(PlayerModelPart.HAT);
        root.getChild("body").getChild("jacket").visible = enabled.test(PlayerModelPart.JACKET);
        root.getChild("left_arm").getChild("left_sleeve").visible = enabled.test(PlayerModelPart.LEFT_SLEEVE);
        root.getChild("right_arm").getChild("right_sleeve").visible = enabled.test(PlayerModelPart.RIGHT_SLEEVE);
        root.getChild("left_leg").getChild("left_pants").visible = enabled.test(PlayerModelPart.LEFT_PANTS_LEG);
        root.getChild("right_leg").getChild("right_pants").visible = enabled.test(PlayerModelPart.RIGHT_PANTS_LEG);
    }

    public void submit(PoseStack pose, SubmitNodeCollector collector, Identifier skin) {
        var camera = frame;
        pose.pushPose();
        pose.translate(0, .5f, 0);
        pose.scale(camera.zoom(), camera.zoom(), camera.zoom());
        pose.translate(-camera.x() / 16, (camera.y() - 24) / 16, 0);
        int alpha = Math.round(camera.bones() * 255);
        if (alpha < 255) {
            int tint = (255 - alpha) << 24 | 0xffffff;
            draw(collector, pose, this, skin, tint);
            if (cloak != null) draw(collector, pose, cape, cloak, tint);
        }
        if (alpha > 0) {
            draw(collector, pose, skeleton, WHITE, Theme.alpha(theme().light, alpha));
            draw(collector, pose, joints, WHITE, Theme.alpha(theme().glow, alpha));
        }
        pose.popPose();
    }

    private static void draw(SubmitNodeCollector collector, PoseStack pose, Model.Simple model, Identifier texture, int argb) {
        collector.submitModel(model, Unit.INSTANCE, pose, model.renderType(texture),
                0xf000f0, OverlayTexture.NO_OVERLAY, argb, null, 0);
    }

    // A separate bone mesh with open eye sockets, vertebrae, ribs and articulated joints.
    // UVs sample the white center of the existing halo. Positions share the player model's axes.
    static Model.Simple anatomy(boolean accents) {
        var mesh = new MeshDefinition();
        var cubes = CubeListBuilder.create().texOffs(1010, 1010);
        if (!accents) {
            cubes.addBox(-3.7f, -8, -3.4f, 7.4f, 2.9f, 6.8f)
                    .addBox(-3.5f, -5.1f, -2, 7, 3.7f, 5)
                    .addBox(-.55f, -5.1f, -3.4f, 1.1f, 2, 1.5f)
                    .addBox(-3.5f, -3.2f, -3.4f, 7, .9f, 1.5f)
                    .addBox(-2.6f, -1.8f, -3.1f, 5.2f, 1, 3)
                    .addBox(-.6f, -1, .4f, 1.2f, 12, 1.3f)
                    .addBox(-5.4f, 1, -.65f, 10.8f, 1, 1.3f)
                    .addBox(-.45f, 2, -2, .9f, 5, .65f)
                    .addBox(-3.4f, 10.3f, -1.3f, 6.8f, 1.6f, 2.6f);
            for (int i = 0; i < 4; i++) {
                float half = 3.7f - .22f * i;
                cubes.addBox(-half, 2.5f + i * 1.45f, -1.8f, half * 2, .6f, .6f);
                for (int s : new int[]{-1, 1}) {
                    cubes.addBox(s * (half - .3f) - .3f, 2.5f + i * 1.45f, -1.2f, .6f, .6f, 2.7f);
                }
            }
        } else {
            for (int i = 0; i < 8; i++) cubes.addBox(-.9f, i * 1.3f, .25f, 1.8f, .52f, 1.7f);
        }
        for (int side : new int[]{-1, 1}) {
            float arm = side * 5.8f, leg = side * 2;
            if (accents) {
                cubes.addBox(side * 1.8f - .6f, -4.65f, -2.2f, 1.2f, .7f, .25f);
                for (int y : new int[]{1, 6, 10}) cubes.addBox(arm - 1, y, -1, 2, 1.3f, 2);
                for (int y : new int[]{12, 17, 22}) cubes.addBox(leg - 1, y, -1, 2, 1.3f, 2);
            } else {
                cubes.addBox(side * 3.1f - .4f, -5.1f, -3.4f, .8f, 2, 1.5f)
                        .addBox(arm - .65f, 2, -.65f, 1.3f, 4.2f, 1.3f)
                        .addBox(arm - .95f, 11, -.8f, 1.9f, 1.6f, 1.6f)
                        .addBox(leg - .75f, 13, -.75f, 1.5f, 4.2f, 1.5f)
                        .addBox(leg - 1.1f, 23, -2.5f, 2.2f, 1, 3.6f);
                for (float d : new float[]{-.65f, .15f}) {
                    cubes.addBox(arm + d, 7, -.42f, .55f, 3.3f, .84f)
                            .addBox(leg + d, 18, -.5f, .55f, 4.3f, 1);
                }
            }
        }
        mesh.getRoot().addOrReplaceChild("scan", cubes, PartPose.ZERO);
        return new Model.Simple(LayerDefinition.create(mesh, 2048, 2048).bakeRoot(), RenderTypes::entityTranslucent);
    }
}
