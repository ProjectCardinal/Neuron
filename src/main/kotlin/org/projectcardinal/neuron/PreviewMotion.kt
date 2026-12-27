package org.projectcardinal.neuron

/** Frame-independent camera in skin pixels. The neutral pivot is halfway from boots to crown. */
class PreviewMotion(now: Long) {
    @JvmRecord
    data class Frame(val bones: Float, val zoom: Float, val x: Float, val y: Float) {
        fun toward(end: Frame, progress: Double): Frame {
            var t = progress.coerceIn(0.0, 1.0).toFloat()
            t = t * t * (3 - 2 * t)
            return Frame(
                bones + (end.bones - bones) * t,
                zoom + (end.zoom - zoom) * t,
                x + (end.x - x) * t,
                y + (end.y - y) * t
            )
        }

        companion object {
            @JvmField val PLAYER: Frame = Frame(0f, 1f, 0f, 16f)
            @JvmField val SKELETON: Frame = Frame(1f, 1f, 0f, 16f)
        }
    }

    private val opened = now
    private var changed = now
    private var from: Frame = Frame.PLAYER
    private var goal: Frame = Frame.SKELETON
    private var leaving = false

    fun leaving(): Boolean = leaving

    fun done(now: Long): Boolean = leaving && now - changed >= EXIT

    fun sample(now: Long, focus: Frame, reducedMotion: Boolean): Frame {
        if (reducedMotion) return if (leaving) Frame.PLAYER else Frame.SKELETON
        if (leaving) return from.toward(Frame.PLAYER, (now - changed) / EXIT.toDouble())
        if (now - opened < ENTER) return Frame.PLAYER.toward(Frame.SKELETON, (now - opened) / ENTER.toDouble())
        val current = from.toward(goal, (now - changed) / FOCUS.toDouble())
        if (focus != goal) {
            from = current
            goal = focus
            changed = now
        }
        return current
    }

    fun exit(now: Long) {
        if (leaving) return
        from = sample(now, goal, false)
        leaving = true
        changed = now
    }

    companion object {
        private val ENTER: Long = 600_000_000L
        private val FOCUS: Long = 360_000_000L
        private val EXIT: Long = 460_000_000L
    }
}
