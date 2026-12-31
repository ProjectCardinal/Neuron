package org.projectcardinal.neuron;

import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.projectcardinal.neuron.PreviewMotion.Frame;

class PreviewTest {
    private static final Frame EYES = new Frame(1, 2.22f, 1, 26);
    private static final Frame LEGS = new Frame(1, 2, 2, 7);

    @Test void enterFocusRetargetAndExitAreContinuous() {
        var m = new PreviewMotion(0);
        assertEquals(Frame.PLAYER, m.sample(0, EYES, false));
        assertEquals(.5f, m.sample(300_000_000L, EYES, false).bones());
        assertEquals(Frame.SKELETON, m.sample(600_000_000L, EYES, false));
        var halfway = m.sample(780_000_000L, EYES, false);
        assertEquals(21, halfway.y(), .0001);
        assertEquals(halfway, m.sample(780_000_000L, LEGS, false));
        assertEquals(LEGS, m.sample(1_140_000_000L, LEGS, false));
        m.exit(1_140_000_000L);
        assertEquals(LEGS, m.sample(1_140_000_000L, EYES, false));
        assertEquals(.5f, m.sample(1_370_000_000L, EYES, false).bones());
        assertFalse(m.done(1_370_000_000L));
        assertTrue(m.done(1_600_000_000L));
        assertEquals(Frame.PLAYER, m.sample(1_600_000_000L, LEGS, false));
    }

    @Test void earlyExitAndReducedMotion() {
        var m = new PreviewMotion(0);
        var halfway = m.sample(300_000_000L, EYES, false);
        m.exit(300_000_000L);
        assertEquals(halfway, m.sample(300_000_000L, EYES, false));
        assertEquals(Frame.PLAYER, m.sample(300_000_000L, EYES, true));
        var reduced = new PreviewMotion(0);
        assertEquals(Frame.SKELETON, reduced.sample(1, EYES, true));
        assertEquals(Frame.SKELETON, reduced.sample(1_000_000_000L, LEGS, true));
    }

    @Test void realWideAndSlimMeshesUpdateAllOverlaysWithoutHidingTheBase() {
        for (boolean slim : new boolean[]{false, true}) {
            var root = LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, slim), 64, 64).bakeRoot();
            PreviewModel.layers(root, part -> part == PlayerModelPart.RIGHT_SLEEVE);
            assertTrue(root.getChild("right_arm").getChild("right_sleeve").visible);
            assertFalse(root.getChild("left_arm").getChild("left_sleeve").visible);
            assertFalse(root.getChild("left_leg").getChild("left_pants").visible);
            assertFalse(root.getChild("right_leg").getChild("right_pants").visible);
            assertFalse(root.getChild("head").getChild("hat").visible);
            assertFalse(root.getChild("body").getChild("jacket").visible);
            assertTrue(root.getChild("body").visible);
            PreviewModel.layers(root, part -> true);
            assertTrue(root.getChild("body").getChild("jacket").visible);
            assertTrue(root.getChild("head").getChild("hat").visible);
        }
        assertNotNull(PlayerCapeModel.createCapeLayer().bakeRoot().getChild("body").getChild("cape"));
    }

    @Test void vanillaSkeletonHasTheAccessibilityTargets() {
        var model = net.minecraft.client.model.geom.EntityModelSet.vanilla()
                .bakeLayer(net.minecraft.client.model.geom.ModelLayers.SKELETON);
        for (var name : new String[]{"head","body","left_arm","right_arm","left_leg","right_leg"}) {
            assertFalse(model.getChild(name).isEmpty());
        }
    }
}
