package org.projectcardinal.neuron

import org.projectcardinal.neuron.PlayerRig.Target

/** Keep the last inspection angle until a new layer or a manual turn takes over. */
class SkinRotation {
    private var focused: Target? = null
    private var yaw: Float = PlayerRig.YAW
    private var start = 0f
    private var delta = 0f
    private var started = 0L

    fun sample(target: Target?, now: Long, reducedMotion: Boolean): Float {
        if (delta != 0f) {
            val t = (if (reducedMotion) 1f else Math.clamp((now - started) / TURN_NANOS.toFloat(), 0f, 1f))
            yaw = start + delta * t * t * (3 - 2 * t)
            if (t == 1f) delta = 0f
        }
        if (target !== focused) {
            focused = target
            if (target != null) {
                start = yaw
                started = now
                // Take the short arc when crossing the 180-degree boundary.
                delta = (Math.IEEEremainder((angle(target) - yaw).toDouble(), 360.0)).toFloat()
                if (reducedMotion) set(angle(target))
            }
        }
        return yaw
    }

    fun stop() {
        delta = 0f
    }

    fun turn(degrees: Float) {
        set(yaw + degrees)
    }

    fun set(degrees: Float) {
        yaw = degrees % 360
        stop()
    }

    companion object {
        private val TURN_NANOS: Long = 380_000_000L

        private fun angle(target: Target?): Float = when (target) {
            Target.BACK -> 180f
            Target.LEFT_ARM -> -55f
            Target.ARM, Target.HAND -> 55f
            Target.LEG -> -35f
            Target.RIGHT_LEG -> 35f
            else -> 0f
        }
    }
}
