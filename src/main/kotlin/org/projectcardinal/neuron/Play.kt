package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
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
        // Consume the player's binding before vanilla handles it, never container opens.
        ClientTickEvents.START_CLIENT_TICK.register { mc ->
            if (Stage.installing && mc.player?.isAlive==true && mc.gui.screen()==null && ScenePlayer.verified(mc.connection)) {
                mc.gui.setScreen(InstallScreen())
                return@register
            }
            if (mc.gui.screen() == null && mc.gui.overlay() == null && mc.player?.isAlive == true &&
                mc.gameMode?.isServerControlledInventory == false && !Stage.filming && !pending &&
                ScenePlayer.verified(mc.connection) && mc.options.keyInventory.consumeClick()) {
                mc.gui.setScreen(FieldMenu())
            }
        }
        ClientTickEvents.END_CLIENT_TICK.register(::tick)
        ClientLifecycleEvents.CLIENT_STOPPING.register { CartridgeLibrary.flush(); DualSense.close() }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            Stage.disconnect()
            last = null
            damageAt = -100
        }
        for (id in listOf(VanillaHudElements.CROSSHAIR,VanillaHudElements.HELD_ITEM_TOOLTIP)) {
            HudElementRegistry.replaceElement(id) { vanilla -> HudElement { graphics ->
                if (!Stage.filming) vanilla.extractRenderState(graphics)
            } }
        }
        // Preserve survival information without duplicating the Neuron health and level labels.
        for (id in listOf(VanillaHudElements.HEALTH_BAR, VanillaHudElements.EXPERIENCE_LEVEL)) {
            HudElementRegistry.replaceElement(id) { vanilla -> HudElement { graphics ->
                val mc = Minecraft.getInstance()
                if (!PlayOptions.hud || !ScenePlayer.verified(mc.connection) ||
                    ("Vitals" in PlayOptions.hidden && !StatusOverlay.danger)) vanilla.extractRenderState(graphics)
            } }
        }
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,asset("status")) { graphics -> draw(graphics) }
    }

    fun open(mc: Minecraft) {
        if (mc.player == null || !ScenePlayer.verified(mc.connection)) return
        if (Stage.filming) {
            Stage.skip()
            return
        }
        val requested = Stage.root.str("open")
        val page = when {
            Stage.data?.panels?.any { it.id("id") == requested } == true -> requested
            else -> "system"
        }
        mc.gui.setScreen(SystemPanel(page))
        pending = false
    }

    private fun tick(mc: Minecraft) {
        Stage.tick(mc)
        StatusOverlay.tick()
        DualSense.tick(mc)
        val p = mc.player ?: return
        if (Stage.installing || mc.gui.screen() != null || !ScenePlayer.verified(mc.connection)) return
        if (Stage.filming) {
            // Drain repeated presses so a denied skip cannot open a panel or send an action.
            for (binding in listOf(menu,use,lock,next)) {
                while (binding.consumeClick()) if (binding === menu || binding === use) Stage.skip()
            }
            return
        }
        if (menu.consumeClick() || pending) return open(mc)
        if (use.consumeClick()) Projections.interaction?.let(Stage::send)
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
        if (!ScenePlayer.verified(mc.connection) || mc.gui.screen() is SystemPanel ||
            mc.gui.screen() is FieldMenu || mc.gui.screen() is SkillMap) return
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
            if (Stage.canSkip) g.centeredText(f,menu.translatedKeyMessage.string + "   Skip",w/2,h-12,c.muted)
            g.fill(0,0,w,h,Stage.fade shl 24)
            return
        }
        if (!PlayOptions.hud) return
        fun bar(x:Int,y:Int,size:Int,part:Float,tint:Int) {
            g.fill(x,y,x+size,y+3,c.border)
            g.fill(x,y,x+(size*part.coerceIn(0f,1f)).toInt(),y+3,tint)
        }
        val compact = PlayOptions.compact
        StatusOverlay.draw(g,p)
        val mob = TargetLock.target
        if (mob != null && "Target" !in PlayOptions.hidden) {
            val (x,y) = PlayOptions.box("Target",w,h)
            DeckScreen.surface(g,x,y,96,18,Theme.alpha(c.top,216))
            val label = f.plainSubstrByWidth(mob.name.string,88)
            g.text(f,label,x+48-f.width(label)/2,y+3,c.text,false)
            bar(x+2,y+13,92,mob.health/mob.maxHealth,c.accent)
            for (dx in -1..1 step 2) for (dy in -1..1 step 2) {
                val u = w/2+dx*8
                val v = h/2+dy*8
                g.fill(u,v,u-4*dx,v-dy,c.accent)
                g.fill(u,v,u-dx,v-4*dy,c.accent)
            }
        }
        if (StatusOverlay.danger) return
        val elapsed = p.tickCount-damageAt
        if (elapsed in 0..16) g.centeredText(f,"-"+(hit*10).toInt()/10f,w/2+25,h/2-10-elapsed,c.light)
        if (!compact) {
            val quest = r.str("quest")
            if (quest.isNotBlank() && "Objective" !in PlayOptions.hidden && (mob == null || w>=400)) {
                val (x,y) = PlayOptions.box("Objective",w,h)
                DeckScreen.surface(g,x,y,124,24,Theme.alpha(c.top,205))
                g.fill(x,y+2,x+1,y+22,c.accent)
                g.text(f,"Objective",x+5,y+3,c.accent,false)
                g.text(f,f.plainSubstrByWidth(quest,115),x+5,y+13,c.text,false)
            }
            if ("Skills" !in PlayOptions.hidden) r.rows("skills",8).take(3).forEachIndexed { i,skill ->
                val cd = (skill.int("cooldown") - Stage.age).coerceAtLeast(0)
                val (start,y) = PlayOptions.box("Skills",w,h)
                val x = start+60*i
                DeckScreen.surface(g,x,y,57,16,Theme.alpha(c.top,210))
                val name = f.plainSubstrByWidth(if (cd==0) skill.str("name") else ((cd+19)/20).toString()+"s",53)
                g.text(f,name,x+28-f.width(name)/2,y+3,if (cd==0) c.text else c.muted,false)
                val ready = 1f - cd.toFloat()/maxOf(1,skill.int("cooldown"))
                g.fill(x+2,y+14,x+2+(53*ready).toInt(),y+15,c.accent)
            }
        }
        if (Projections.interaction != null) g.centeredText(f,"[ "+use.translatedKeyMessage.string+" ] Interact",w/2,h/2+14,c.light)
        if (Stage.age < 100) g.centeredText(f,f.plainSubstrByWidth(r.str("notice"),w-20),w/2,h-80,c.light)
    }
}
