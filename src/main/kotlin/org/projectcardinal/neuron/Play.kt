package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.world.entity.LivingEntity
import org.projectcardinal.neuron.ThemePreference.Companion.theme

object Play {
    var pending = false
    private lateinit var menu: KeyMapping
    private lateinit var lock: KeyMapping
    private lateinit var use: KeyMapping
    private lateinit var next: KeyMapping
    private var hit = 0f
    private var previous = 0f
    private var last: LivingEntity? = null
    private var damageAt = -100
    private fun bind(id: String, code: Int) = KeyMappingHelper.registerKeyMapping(
        KeyMapping("key.neuron."+id,code,KeyMapping.Category.GAMEPLAY)
    )

    fun register() {
        Stage.register()
        menu = bind("system",InputConstants.KEY_M)
        lock = bind("lock",InputConstants.KEY_R)
        use = bind("interact",InputConstants.KEY_G)
        next = bind("next",InputConstants.KEY_V)
        ClientTickEvents.END_CLIENT_TICK.register(::tick)
        ClientLifecycleEvents.CLIENT_STOPPING.register { DualSense.close() }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            Stage.reset()
            last = null
            damageAt = -100
        }
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,asset("status")) { graphics -> draw(graphics) }
    }

    fun open(mc: Minecraft) {
        if (mc.player == null || !ScenePlayer.verified(mc.connection)) return
        if (Stage.skip()) return
        val requested = Stage.root.str("open")
        val page = when {
            Stage.root.int("choose")==1 -> "characters"
            Stage.data?.panels?.any { it.id("id") == requested } == true -> requested
            else -> "system"
        }
        mc.gui.setScreen(SystemPanel(page))
        pending = false
    }

    private fun tick(mc: Minecraft) {
        Stage.tick(mc)
        DualSense.tick(mc)
        val p = mc.player ?: return
        if (mc.gui.screen() != null || !ScenePlayer.verified(mc.connection)) return
        if (menu.consumeClick() || pending && !Stage.filming) return open(mc)
        if (use.consumeClick() && !Stage.skip()) Projections.interaction?.let(Stage::send)
        if (lock.consumeClick()) TargetLock.toggle(mc)
        if (next.consumeClick()) TargetLock.toggle(mc,true)
        TargetLock.tick(mc)
        val enemy = TargetLock.target ?: (mc.crosshairPickEntity as? LivingEntity)
        if (enemy != null && last === enemy && enemy.health < previous) {
            damageAt = p.tickCount
            hit = previous - enemy.health
        }
        last = enemy
        previous = enemy?.health ?: 0f
    }

    private fun draw(g: GuiGraphicsExtractor) {
        val mc = Minecraft.getInstance()
        val p = mc.player ?: return
        if (!ScenePlayer.verified(mc.connection) || mc.gui.screen() is SystemPanel) return
        val w = g.guiWidth()
        val h = g.guiHeight()
        val f = mc.font
        val c = theme()
        val r = Stage.root
        val light = Stage.env.str("light").removePrefix("#").toIntOrNull(16)
        if (light != null) g.fill(0,0,w,h,Theme.alpha(light,Stage.env.int("brightness",30).coerceIn(0,95)))
        if (Stage.filming) {
            g.fill(0,0,w,20,0xff000000.toInt())
            g.fill(0,h-30,w,h,0xff000000.toInt())
            g.centeredText(f,f.plainSubstrByWidth(Stage.subtitle,w-16),w/2,h-24,c.text)
            g.centeredText(f,menu.translatedKeyMessage.string + "   Skip",w/2,h-12,c.muted)
            g.fill(0,0,w,h,Stage.fade shl 24)
            return
        }
        if (!PlayOptions.hud) return
        fun bar(x:Int,y:Int,size:Int,part:Float,tint:Int) {
            g.fill(x,y,x+size,y+3,c.border)
            g.fill(x,y,x+(size*part.coerceIn(0f,1f)).toInt(),y+3,tint)
        }
        val scale = minOf(PlayOptions.scale / 100f,w/340f)
        val compact = PlayOptions.compact
        if ("Vitals" !in PlayOptions.hidden) {
            val pos=PlayOptions.box("Vitals",w,h)
            g.pose().pushMatrix().translate(pos[0].toFloat(),pos[1].toFloat()).scale(scale)
            val height = if (compact) 30 else 64
            g.fillGradient(0,0,132,height,Theme.alpha(c.top,235),Theme.alpha(c.panel,205))
            g.fill(0,0,2,height,c.accent)
            g.text(f,f.plainSubstrByWidth(r.str("character").ifBlank { p.name.string },76),7,5,c.text,false)
            g.text(f,"Lv "+p.experienceLevel,94,5,c.accent,false)
            bar(7,17,118,p.health/p.maxHealth,c.accent)
            bar(7,23,118,r.number("stamina",p.foodData.foodLevel/20.0).toFloat(),c.secondary)
            if (!compact) {
                bar(7,29,118,p.experienceProgress,c.light)
                val location = r.str("floor").ifBlank { "ProjectCardinal" }
                g.text(f,f.plainSubstrByWidth(location,118),7,38,c.text,false)
                val state = when {
                    r.int("safe")==1 -> "Safe zone"
                    r.int("combat")==1 || p.hurtTime>0 -> "Combat"
                    else -> r.str("title").ifBlank { "System" }
                }
                g.text(f,f.plainSubstrByWidth(state,86),7,51,c.muted,false)
                g.text(f,"[ "+menu.translatedKeyMessage.string+" ]",100,51,c.accent,false)
                r.rows("party",8).take(4).forEachIndexed { i,row ->
                    val y = 68+i*15
                    g.text(f,f.plainSubstrByWidth(row.str("name"),108),6,y,c.text)
                    bar(6,y+10,108,row.number("hp").toFloat(),c.accent)
                }
            }
            g.pose().popMatrix()
        }
        val mob = TargetLock.target
        if (mob != null && "Target" !in PlayOptions.hidden) {
            val (x,y) = PlayOptions.box("Target",w,h)
            g.centeredText(f,"< "+f.plainSubstrByWidth(mob.name.string,78)+" >",x+48,y,c.accent)
            bar(x,y+12,96,mob.health/mob.maxHealth,c.accent)
            g.outline(w/2-7,h/2-7,14,14,c.accent)
        }
        val elapsed = p.tickCount-damageAt
        if (elapsed in 0..16) g.centeredText(f,"-"+(hit*10).toInt()/10f,w/2+25,h/2-10-elapsed,c.light)
        if (!compact) {
            val quest = r.str("quest")
            if (quest.isNotBlank() && "Objective" !in PlayOptions.hidden && (mob == null || w>=400)) {
                val (x,y) = PlayOptions.box("Objective",w,h)
                g.text(f,"OBJECTIVE",x,y,c.accent)
                g.text(f,f.plainSubstrByWidth(quest,124),x,y+12,c.text)
            }
            if ("Skills" !in PlayOptions.hidden) r.rows("skills",8).take(3).forEachIndexed { i,skill ->
                val cd = (skill.int("cooldown") - Stage.age).coerceAtLeast(0)
                val (start,y) = PlayOptions.box("Skills",w,h)
                val x = start+60*i
                g.fill(x,y,x+57,y+14,Theme.alpha(c.panel,214))
                g.text(f,f.plainSubstrByWidth(if (cd==0) skill.str("name") else ((cd+19)/20).toString()+"s",53),x+3,y+3,c.accent)
            }
        }
        if (Projections.interaction != null) g.centeredText(f,"[ "+use.translatedKeyMessage.string+" ] Interact",w/2,h/2+14,c.light)
        if (Stage.age < 100) g.centeredText(f,f.plainSubstrByWidth(r.str("notice"),w-20),w/2,h-80,c.light)
    }
}
