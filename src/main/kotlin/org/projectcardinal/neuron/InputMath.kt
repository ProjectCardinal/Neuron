package org.projectcardinal.neuron

import kotlin.math.abs
import kotlin.math.sign

object InputMath {
    fun axis(raw: Int, deadZone: Int): Double {
        val unit = (raw / 32767.0).coerceIn(-1.0, 1.0)
        val dead = deadZone.coerceIn(5, 45) / 100.0
        return sign(unit) * ((abs(unit) - dead) / (1 - dead)).coerceAtLeast(0.0)
    }

    // SDL's PS5 effects payload. Change only the two trigger blocks, never the motors or lights.
    fun resistance(left: Int, right: Int): ByteArray {
        val report = ByteArray(47)
        report[0] = 0x0c
        fun trigger(offset: Int, force: Int) {
            if (force <= 0) {
                report[offset] = 0x05
                return
            }
            report[offset] = 0x01
            report[offset + 1] = 64
            report[offset + 2] = force.coerceIn(0, 170).toByte()
        }
        trigger(10, right)
        trigger(21, left)
        return report
    }

    fun yawStep(desired: Float, current: Float): Float {
        val delta = Math.IEEEremainder((desired - current).toDouble(), 360.0).toFloat()
        return (delta * .45f).coerceIn(-14f, 14f)
    }
}
