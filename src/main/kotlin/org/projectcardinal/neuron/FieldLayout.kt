package org.projectcardinal.neuron

import kotlin.math.cos
import kotlin.math.sin

/** Separate world rotation from input and panel geometry. Angles are absolute offsets in degrees. */
data class EyeMotion(val yaw: Float, val pitch: Float) {
    companion object {
        private val STILL = EyeMotion(0f, 0f)

        fun sample(t: Double, effects: Double): EyeMotion {
            if (effects <= 0 || t <= 0) return STILL
            val gain = effects.coerceAtMost(1.0) * (t / .35).coerceAtMost(1.0)
            return EyeMotion(
                ((sin(t * 1.7) * .115 + sin(t * 5.1) * .026) * gain).toFloat(),
                ((cos(t * 2.4) * .078 + sin(t * 4.4) * .018) * gain).toFloat()
            )
        }
    }
}

internal class FieldLayout(width: Int, private val height: Int) {
    val row = (height / 12).coerceIn(18, 24)
    val gap = 10
    val main = (width / 5).coerceIn(72, 94)
    val sub = main + 12
    val card = (width * 3 / 10).coerceIn(96, 140)
    val left = (width - main - sub - card - gap * 2) / 2
    val middle = left + card + gap
    val right = middle + sub + gap
    val top = (height - (row + 3) * 5 + 3) / 2
    fun mainY(index: Int) = top + index * (row + 3)
    fun subY(index: Int, count: Int): Int {
        val h = count * row + 5
        val minimum = maxOf(4, 42 - h / 2)
        val maximum = minOf(height - h - 4, height - 42 - h / 2)
        // Keep the first and last shortcuts aligned with the selected end of the rail.
        return (mainY(index) - (h - row) * index / 4).coerceIn(minimum, maxOf(minimum, maximum))
    }
}
