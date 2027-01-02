package org.projectcardinal.neuron

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.item.BowItem
import net.minecraft.world.phys.BlockHitResult
import kotlin.math.*

internal object Combat {
    private var interrupted:Screen?=null
    private var owner:LocalPlayer?=null
    private var lastHit=-100
    private var side=0.0
    private var vertical=0.0
    private var drawing=false
    private var released=-100
    private var aimReady=false
    private var attack=-100
    private var rhythm=""
    private var bright=false
    private var hp=0f

    fun reset() {
        owner=null
        interrupted=null
        lastHit=-100
        drawing=false
        released=-100
        attack=-100
        rhythm=""
        bright=false
        aimReady=false
    }
    fun resume(mc:Minecraft)=interrupted?.takeIf { owner===mc.player }?.also { interrupted=null }

    fun tick(mc:Minecraft) {
        val p=mc.player ?: return
        if (p!==owner) { reset(); owner=p; hp=p.health }
        if (!ScenePlayer.verified(mc.connection) || mc.isPaused) return
        val now=p.tickCount
        if (p.health<hp && p.isAlive) {
            val screen=mc.gui.screen()
            if (PlayOptions.collapse && (screen is SystemPanel || screen is FieldMenu || screen is SkillMap || screen is FieldPalette)) {
                interrupted=screen
                mc.gui.setScreen(null)
            }
            // Never retain the attacker. Freeze the bearing at impact.
            val pos=p.lastDamageSource?.sourcePosition
            if (pos!=null) {
                val diff=pos.subtract(p.position())
                val angle=atan2(-diff.x,diff.z)-Math.toRadians(p.yRot.toDouble())
                side=sin(angle)
                vertical=-cos(angle)
                lastHit=now
                if (PlayOptions.hud && !Play.clean && !Stage.filming) DualSense.pulse(145,1,side)
            }
        }
        hp=p.health
        val bow=p.isUsingItem && p.useItem.item is BowItem
        if (drawing && !bow) released=now
        drawing=bow
        val held=mc.options.keyAttack.isDown
        if (held && !aimReady && mc.gui.screen()==null && !Stage.filming) {
            val delta=now-attack
            rhythm=if(delta in 1..60)"Interval $delta t   /   Recovery ${ceil(p.currentItemAttackStrengthDelay).toInt()} t" else ""
            attack=now
        }
        aimReady=held
        val pos=(mc.hitResult as? BlockHitResult)?.blockPos ?: p.blockPosition()
        bright=p.level().getMaxLocalRawBrightness(pos)>=11 || p.level().getBlockState(pos).lightEmission>8 ||
            Stage.env.int("brightness")>70
    }

    fun draw(g:GuiGraphicsExtractor,p:LocalPlayer) {
        val f=Minecraft.getInstance().font
        val x=g.guiWidth()/2
        val y=g.guiHeight()/2
        val now=p.tickCount
        val c=ThemePreference.theme()
        val lost=TargetLock.loss
        val power=p.getAttackStrengthScale(0f)
        if (now-lastHit in 0..18) {
            val scale=min((x-8)/max(.01,abs(side)),(y-8)/max(.01,abs(vertical)))
            val u=x+(side*scale).toInt()
            val v=y+(vertical*scale).toInt()
            g.pose().pushMatrix().translate(u.toFloat(),v.toFloat()).rotate(atan2(side,-vertical).toFloat())
            for(i in 0..4) g.fill(-i*2,i,i*2+1,i+1,0xffff6a55.toInt())
            g.pose().popMatrix()
        }
        if (StatusOverlay.danger) return
        if (lost!=null || power<1f) {
            val count=if(lost==null)(power*56).toInt() else 56
            for(i in 0 until count) {
                if(lost!=null && i%14<5) continue
                val a=i*PI/28
                val u=x+(sin(a)*10).roundToInt()
                val v=y-(cos(a)*10).roundToInt()
                g.fill(u,v,u+1,v+1,if(lost==null)c.accent else 0xffff9260.toInt())
            }
            if(lost!=null) g.centeredText(f,lost,x,y+26,c.text)
        }
        val distance=when {
            drawing -> if(p.ticksUsingItem>=20)4 else 8
            now-released in 0..4 -> 12
            else -> 6
        }
        val ink=if(bright)0xff0a1014.toInt() else 0xffecffff.toInt()
        for(sign in listOf(-1,1)) {
            val u=x+distance*sign
            g.fill(u-1,y-2,u+1,y+3,ink)
        }
        if (now-attack in 18..55 && rhythm.isNotBlank()) g.centeredText(f,rhythm,x,y+46,c.muted)
        val receipt=Stage.root.getAsJsonObject("receipt")
        if (receipt!=null && Stage.age<100) {
            val slot=Stage.root.rows("skills",8).take(3).indexOfFirst { it.str("id")==receipt.str("action") }
            if(slot>=0) {
                val (u,v)=PlayOptions.box("Skills",g.guiWidth(),g.guiHeight())
                val px=(u+(slot*60+28)*PlayOptions.factor("Skills")).toInt().coerceIn(70,g.guiWidth()-70)
                g.centeredText(f,f.plainSubstrByWidth(receipt.str("reason",96),134),px,if(v>14)v-12 else v+26,c.light)
            }
        }
    }
}
