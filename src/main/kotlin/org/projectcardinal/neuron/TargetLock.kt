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

    private var lostAt=0L
    private var reason=""
    val loss get()=reason.takeIf { target==null && System.nanoTime()-lostAt in 0..1_100_000_000L }
    fun lost(message:String) {
        reason=message
        lostAt=System.nanoTime()
        target=null
    }
    fun flick(mc:Minecraft,dx:Double,dy:Double) {
        val player=mc.player ?: return
        val current=target ?: return
        if(!Stage.lockAllowed || Play.freeLook || !eligible(player,current)) return
        val center=mc.gameRenderer.projectPointToScreen(current.eyePosition)
        val next=mc.level?.entitiesForRendering()?.asSequence()?.filterIsInstance<Mob>()
            ?.filter { it!==current && it.eyePosition.subtract(player.eyePosition).dot(player.lookAngle)>0 && eligible(player,it) }
            ?.map { mob ->
                val pos=mc.gameRenderer.projectPointToScreen(mob.eyePosition)
                mob to if(pos.x in -1.0..1.0 && pos.y in -1.0..1.0)
                    InputMath.alignment(pos.x-center.x,center.y-pos.y,dx,dy) else Double.NEGATIVE_INFINITY
            }?.filter { it.second.isFinite() }?.maxByOrNull { it.second }?.first ?: return
        target=next
        DualSense.pulse(55)
    }

    private fun eligible(player: Player, mob: Mob): Boolean =
        mob is Enemy && mob.level() === player.level() && mob.isAlive && !mob.isRemoved &&
            !mob.isInvisibleTo(player) && !player.isAlliedTo(mob) &&
            player.distanceToSqr(mob) <= 24 * 24 && player.hasLineOfSight(mob)

    fun clear() { target = null; reason="" }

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
        if (!p.isAlive || p.isSpectator || !mc.isWindowActive) return clear()
        if (!Stage.lockAllowed) return lost("Lock disabled")
        if (mob.isDeadOrDying) return lost("Defeated")
        if (p.distanceToSqr(mob)>24*24) return lost("Out of range")
        if (!eligible(p,mob)) return lost("Lost sight")
        if (Play.freeLook) return
        if (mc.gui.screen() != null || Stage.filming) return clear()
        val d = mob.eyePosition.subtract(p.eyePosition)
        val yaw = Math.toDegrees(atan2(-d.x, d.z)).toFloat()
        val pitch = -Math.toDegrees(atan2(d.y, hypot(d.x, d.z))).toFloat()
        p.yRot += InputMath.yawStep(yaw, p.yRot)
        p.xRot = (p.xRot + InputMath.yawStep(pitch, p.xRot)).coerceIn(-90f, 90f)
    }
}
