package org.projectcardinal.neuron;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.projectcardinal.neuron.PlayerRig.Target.*;

class SkinRotationTest {
    private final SkinRotation preview = new SkinRotation();
    private static final long TURN = 380_000_000L;

    @Test void capeTurnsToBackAndStaysVisibleWhenLeavingRow() {
        assertEquals(PlayerRig.YAW, preview.sample(BACK, 0, false));
        assertEquals((PlayerRig.YAW + 180) / 2, preview.sample(BACK, TURN / 2, false), .001);
        assertEquals(180, preview.sample(BACK, TURN, false));
        assertEquals(180, preview.sample(null, 2 * TURN, false));
    }

    @Test void turnsAcrossSeamByTheShortArcAndRetargetsWithoutJumping() {
        preview.set(170);
        preview.sample(LEFT_ARM, 0, false);
        float halfway = preview.sample(LEFT_ARM, TURN / 2, false);
        assertEquals(237.5, halfway, .001);
        assertEquals(halfway, preview.sample(BACK, TURN / 2, false));
        assertEquals(180, preview.sample(BACK, 2 * TURN, false));
    }

    @Test void manualTurningAndFrontOverrideAutomaticMovement() {
        preview.sample(BACK, 0, false);
        float during = preview.sample(BACK, TURN / 2, false);
        preview.turn(45);
        assertEquals(during + 45, preview.sample(null, TURN, false));
        preview.set(0);
        assertEquals(0, preview.sample(null, 2 * TURN, false));
        preview.sample(BACK, 3 * TURN, false);
        assertEquals(180, preview.sample(BACK, 4 * TURN, false));
    }

    @Test void reducedMotionShowsSelectedLayerInstantly() {
        assertEquals(180, preview.sample(BACK, 0, true));
        assertEquals(0, preview.sample(CHEST, 1, true));
        assertEquals(-55, preview.sample(LEFT_ARM, 2, true));
        assertEquals(55, preview.sample(ARM, 3, true));
        assertEquals(-35, preview.sample(LEG, 4, true));
        assertEquals(35, preview.sample(RIGHT_LEG, 5, true));
        assertEquals(0, preview.sample(HEAD, 6, true));
    }
}
