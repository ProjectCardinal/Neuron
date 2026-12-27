package org.projectcardinal.neuron;

import java.util.Objects;

/** Ease through a brief dim at the shader swap. Never obscure the HUD or hide gameplay completely. */
final class SceneFade {
    private String current, target;
    private int length, elapsed, previous;
    private double startDim, dim;

    String step(DungeonScene.Ambience next, boolean reducedMotion) {
        if (!Objects.equals(next.asset(), target)) {
            target = next.asset();
            length = next.transition() == 0 && target == null ? previous : next.transition();
            elapsed = 0;
            startDim = dim;
        }
        previous = next.transition();
        if (reducedMotion || length < 2 || ++elapsed >= length) {
            current = target;
            length = 0;
            dim = 0;
        } else {
            double progress = (double) elapsed / length;
            if (progress >= .5) current = target;
            double wave = Math.sin(Math.PI * progress);
            dim = wave * wave;
            if (progress < .5) dim += (1 - dim) * startDim;
        }
        return current;
    }

    int opacity() { return (int) Math.round(160 * dim); }
}
