package org.projectcardinal.neuron;

import org.projectcardinal.neuron.PlayerRig.Target;

/** Keep the last inspection angle until a new layer or a manual turn takes over. */
final class SkinRotation {
    private Target focused;
    private float yaw = PlayerRig.YAW;
    private float start, delta;
    private long started;
    private static final long TURN_NANOS = 380_000_000L;

    private static float angle(Target target) {
        return switch (target) {
            case BACK -> 180;
            case LEFT_ARM -> -55;
            case ARM, HAND -> 55;
            case LEG -> -35;
            case RIGHT_LEG -> 35;
            default -> 0;
        };
    }

    float sample(Target target, long now, boolean reducedMotion) {
        if (delta != 0) {
            float t = reducedMotion ? 1 : Math.clamp((now - started) / (float) TURN_NANOS, 0f, 1f);
            yaw = start + delta * t * t * (3 - 2 * t);
            if (t == 1) delta = 0;
        }
        if (target != focused) {
            focused = target;
            if (target != null) {
                start = yaw;
                started = now;
                // Use the short arc even when the previous turn ended across the ±180° seam.
                delta = (float) Math.IEEEremainder(angle(target) - yaw, 360);
                if (reducedMotion) set(angle(target));
            }
        }
        return yaw;
    }

    void stop() { delta = 0; }
    void turn(float degrees) { set(yaw + degrees); }

    void set(float degrees) {
        yaw = degrees % 360;
        stop();
    }
}
