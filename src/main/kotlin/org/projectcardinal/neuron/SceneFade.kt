package org.projectcardinal.neuron

/** Ease through a brief dim at the shader swap. Never obscure the HUD or hide gameplay completely. */
class SceneFade {
    private var current: String? = null
    private var target: String? = null
    private var length = 0
    private var elapsed = 0
    private var previous = 0
    private var startDim = 0.0
    private var dim = 0.0

    fun step(next: DungeonScene.Ambience, reducedMotion: Boolean): String? {
        if (next.asset != target) {
            target = next.asset
            length = if (next.transition == 0 && target == null) previous else next.transition
            elapsed = 0
            startDim = dim
        }
        previous = next.transition
        if (reducedMotion || length < 2 || ++elapsed >= length) {
            current = target
            length = 0
            dim = 0.0
        } else {
            val progress = elapsed.toDouble() / length
            if (progress >= 0.5) current = target
            val wave = Math.sin(Math.PI * progress)
            dim = wave * wave
            if (progress < 0.5) dim += (1 - dim) * startDim
        }
        return current
    }

    fun opacity(): Int = (Math.round(160 * dim)).toInt()
}
