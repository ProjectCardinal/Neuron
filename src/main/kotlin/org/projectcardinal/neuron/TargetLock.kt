package org.projectcardinal.neuron

import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.entity.player.Player
import kotlin.math.atan2
import kotlin.math.hypot

/** Camera assistance for visible hostile mobs only. All attacks still require a player input. */
object TargetLock {
    var target: Mob? = null
        private set

    private fun eligible(player: Player, mob: Mob): Boolean =
        mob is Enemy && mob.level() === player.level() && mob.isAlive && !mob.isRemoved &&
            !mob.isInvisibleTo(player) && !player.isAlliedTo(mob) &&
            player.distanceToSqr(mob) <= 24 * 24 && player.hasLineOfSight(mob)

    fun clear() { target = null }

    fun toggle(client: Minecraft, cycle: Boolean = false) {
        if (target != null && !cycle) return clear()
        val player = client.player ?: return clear()
        val level = client.level ?: return clear()
        if (!Stage.lockAllowed || player.isSpectator) return clear()
        val eye = player.eyePosition
        val look = player.lookAngle
        val candidates = level.entitiesForRendering().asSequence().filterIsInstance<Mob>()
            .filter { it !== target && eligible(player, it) }
            .map { mob -> mob to mob.eyePosition.subtract(eye).normalize().dot(look) }
            .filter { it.second > .5 }
        target = candidates.maxByOrNull { (mob, alignment) -> alignment - player.distanceTo(mob) / 80.0 }?.first
        if (target != null) DualSense.pulse(70)
    }

    fun tick(mc: Minecraft) {
        val mob = target ?: return
        val p = mc.player ?: return clear()
        if (!Stage.lockAllowed || !p.isAlive || p.isSpectator || !eligible(p, mob) || !mc.isWindowActive) return clear()
        if (mc.gui.screen() != null || Stage.filming) return clear()
        val d = mob.eyePosition.subtract(p.eyePosition)
        val yaw = Math.toDegrees(atan2(-d.x, d.z)).toFloat()
        val pitch = -Math.toDegrees(atan2(d.y, hypot(d.x, d.z))).toFloat()
        p.yRot += InputMath.yawStep(yaw, p.yRot)
        p.xRot = (p.xRot + InputMath.yawStep(pitch, p.xRot)).coerceIn(-90f, 90f)
    }
}
