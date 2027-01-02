package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.projectcardinal.neuron.FieldArt.GOLD
import org.projectcardinal.neuron.FieldArt.INK
import org.projectcardinal.neuron.FieldArt.SLATE
import org.projectcardinal.neuron.FieldArt.WHITE
import org.projectcardinal.neuron.PlayerRig.Target
import kotlin.math.roundToInt

/** The GUI owns mouse capture. No player angles, bindings or blur preferences are written. */
class FieldMenu(private val primer: Screen? = null) : Screen(Component.literal("Field menu")) {
    private enum class Tab(val label: String, val icon: Seal, val hint: String) {
        PROFILE("Profile",Seal.PERSON,"View your character and worn equipment."),
        BAG("Inventory",Seal.BAG,"Open your inventory and crafting slots."),
        SKILLS("Skills",Seal.TREE,"Browse your skill trees and abilities."),
        WORLD("World",Seal.WORLD,"Open server panels or check your link."),
        SETTINGS("Settings",Seal.GEAR,"Adjust how the world looks and sounds.")
    }

    private var restore: String?=null
    private var guide="Choose a category to explore the field menu."
    private val opened = System.nanoTime()
    private var switched = opened
    private var selected: Tab? = Tab.SETTINGS
    private lateinit var layout: FieldLayout
    private val tabs = mutableListOf<Entry>()
    private val actions = mutableListOf<Entry>()
    private var pointer = false
    private var mastery: Mastery? = null
    private var revision = 0
    private var detailScale = 1f

    private fun seconds(from: Long) = (System.nanoTime() - from) / 1e9
    fun eyeMotion() = EyeMotion.sample(seconds(opened),minecraft.options.screenEffectScale().get())
    override fun isPauseScreen() = false
    override fun tick() {
        if (primer!=null) return
        if (minecraft.player?.isAlive != true || !ScenePlayer.verified(minecraft.connection) || Stage.filming) {
            onClose()
        } else if (mastery !== Stage.mastery || revision != (Stage.data?.revision ?: 0)) {
            rebuildWidgets()
        }
    }

    private fun panel(id: String) = minecraft.gui.setScreen(SystemPanel(id,this))
    private fun inventory() {
        val p = minecraft.player ?: return
        if (minecraft.gameMode?.isServerControlledInventory == true) {
            onClose()
            p.sendOpenInventory()
            return
        }
        minecraft.tutorial.onOpenInventory()
        minecraft.gui.setScreen(if (p.hasInfiniteMaterials())
            CreativeModeInventoryScreen(p,p.connection.enabledFeatures(),minecraft.options.operatorItemsTab().get())
        else InventoryScreen(p))
    }

    private fun choose(tab: Tab?) {
        if (tab == Tab.BAG) {
            if (primer==null) return inventory()
            guide=tab.hint
            return
        }
        restore=null
        val old = selected
        selected = tab
        switched = System.nanoTime()
        rebuildWidgets()
        focused = tabs[(tab ?: old ?: Tab.PROFILE).ordinal]
    }

    override fun init() {
        layout = FieldLayout(width,height)
        // Keep glyphs on whole physical pixels with the automatic GUI scale.
        val pixels = minecraft.window.guiScale.coerceAtLeast(1)
        detailScale = if (layout.main >= 86) 1f else (pixels * .8f).roundToInt().toFloat() / pixels
        tabs.clear()
        actions.clear()
        mastery = Stage.mastery
        revision = (Stage.data?.revision ?: 0)
        Tab.entries.forEach { tab ->
            tabs += addRenderableWidget(Entry(tab.label,tab.icon,tab.hint,tab,{ choose(tab) }))
        }
        val tab = selected ?: return
        val gui = minecraft.gui
        fun item(label: String, icon: Seal, hint: String, id:String=label, action: () -> Unit) {
            actions += addRenderableWidget(Entry(label,icon,hint,null,{
                restore=id
                if (primer!=null && icon!=Seal.BACK) guide=hint else action()
            },id))
        }
        if (tab==Tab.SETTINGS && primer==null) {
            FieldPalette.actions(this).filter { it.key in PlayOptions.pins }.forEach {
                item(it.title,Seal.BOOK,"Pinned shortcut",it.key,it.open)
            }
        }
        when (tab) {
            Tab.PROFILE -> {
                item("Character",Seal.PERSON,"Check your health, level and current floor.") { panel("character") }
                item("Equipment",Seal.ARMOUR,"Inspect armour and held items.") { panel("equipment") }
                item("Items",Seal.BAG,"Inspect item counts and durability.") { panel("inventory") }
                item("Journal",Seal.BOOK,"Inspect gear, recipes, party and inbox.") { gui.setScreen(JournalScreen(this)) }
                item("Skin",Seal.SKIN,"Preview your skin layers and cape.") { gui.setScreen(SkinPanel(this)) }
            }
            Tab.SKILLS -> {
                if (!mastery?.trees.isNullOrEmpty()) {
                    item("Skill trees",Seal.TREE,"Spend points and view weapon mastery.") { gui.setScreen(SkillMap(this)) }
                    mastery?.trees?.take(3)?.forEach { tree ->
                        val icon = when (tree.id) {
                            "archery" -> Seal.BOW
                            "claymore" -> Seal.GREAT_SWORD
                            else -> Seal.SWORD
                        }
                        item(tree.name,icon,"Mastery level " + tree.level + ". View this skill tree.","skill."+tree.id) {
                            gui.setScreen(SkillMap(this,tree.id))
                        }
                    }
                }
                if (Stage.root.has("skills")) item("Abilities",Seal.BOOK,"Use a learned ability.") { panel("skills") }
                if (actions.isEmpty()) item("Character",Seal.PERSON,"No skills are available on this floor.") { panel("character") }
            }
            Tab.WORLD -> {
                if (Atlas.available()) item("Maps",Seal.WORLD,"Survey this floor and trade charts.") { gui.setScreen(AtlasScreen(this)) }
                Stage.data?.panels?.take(if (Atlas.available()) 1 else 2)?.forEach { page ->
                    item(page.str("title"),Seal.BOOK,"Open this floor’s server panel.","panel."+page.id("id")) { panel(page.id("id")) }
                }
                item("System",Seal.WORLD,"Browse all server panels and actions.") { panel("system") }
                item("Connection",Seal.LINK,"Check your link and active effects.") { panel("diagnostics") }
                item("Log out",Seal.EXIT,"Leave this server after confirmation.") { panel("logout") }
            }
            Tab.SETTINGS -> {
                item("Display",Seal.DISPLAY,"Adjust graphics, lighting and view distance.") { openVideo(this) }
                item("Sound",Seal.SOUND,"Adjust music, voices and sound effects.") { gui.setScreen(InputPanel(this,Target.EAR)) }
                item("Controls",Seal.KEYS,"Change your keyboard and mouse bindings.") { gui.setScreen(ControlsPanel(this)) }
                item("Accessibility",Seal.ACCESS,"Adjust motion, text and visual effects.") { gui.setScreen(AccessibilityPanel(this)) }
                item("All settings",Seal.MORE,"Themes, mouse, HUD, controller and more.") { gui.setScreen(SettingsScreen(this)) }
            }
            Tab.BAG -> return
        }
        if(tab==Tab.SETTINGS && PlayOptions.pins.isNotEmpty()) {
            // Keep every shortcut in the palette, bound the compact rail on small screens.
            while(actions.size>5) removeWidget(actions.removeAt(actions.lastIndex-1))
        }
        item("Back",Seal.BACK,"Return to the main menu.") { choose(null) }
        actions.firstOrNull { it.id==restore }?.let { focused=it; pointer=false }
        val top = layout.subY(tab.ordinal,actions.size)
        actions.forEachIndexed { i, button ->
            button.y = top + i * layout.row + if (i == actions.lastIndex) 5 else 0
        }
    }

    override fun onClose() { minecraft.gui.setScreen(primer) }
    private fun palette() {
        if(primer==null) minecraft.gui.setScreen(FieldPalette(this))
        else guide="Search settings, maps and server actions. Pin favorites to Settings."
    }

    override fun mouseMoved(x: Double, y: Double) { pointer = true }
    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (minecraft.options.keyInventory.matchesMouse(event)) { onClose(); return true }
        if (event.y() in 3.0..21.0 && event.x() in (width/2-70.0)..(width/2+70.0)) { palette(); return true }
        pointer = true
        return super.mouseClicked(event,doubleClick)
    }
    override fun keyPressed(event: KeyEvent): Boolean {
        if (minecraft.options.keyInventory.matches(event)) {
            if (!event.repeat()) onClose()
            return true
        }
        pointer = false
        when (event.key()) {
            InputConstants.KEY_SLASH -> palette()
            InputConstants.KEY_LEFT -> {
                val tab = (focused as? Entry)?.tab
                if (tab != null && tab != Tab.BAG && tab != selected) choose(tab)
                actions.firstOrNull()?.let { focused = it }
            }
            InputConstants.KEY_RIGHT -> focused = tabs[selected?.ordinal ?: 0]
            InputConstants.KEY_UP, InputConstants.KEY_DOWN -> {
                val group = if (actions.contains(focused)) actions else tabs
                val step = if (event.key() == InputConstants.KEY_DOWN) 1 else -1
                focused = group[Math.floorMod(group.indexOf(focused).coerceAtLeast(0) + step,group.size)]
            }
            else -> return super.keyPressed(event)
        }
        return true
    }

    override fun extractBackground(g: GuiGraphicsExtractor) {
        extractBlurredBackground(g)
        g.fillGradient(0,0,width,height,0x30122537,0x60091623)
    }

    private fun slide(from: Long, delay: Double): Int {
        if (Stage.reduced(minecraft)) return 0
        val remaining = 1.0 - ((seconds(from) - delay)/.19).coerceIn(0.0,1.0)
        return (remaining*remaining*remaining*14).toInt()
    }

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        FieldArt.panel(g,width/2-70,3,140,18,false,false)
        g.centeredText(font,if(primer==null) "/  Search and pin" else "Practice   /   Read only",width/2,8,INK)
        if(primer!=null) g.centeredText(font,font.plainSubstrByWidth(guide,width-16),width/2,height-16,WHITE)
        val tab = selected
        if (tab != null) {
            val entry = if (pointer) (tabs + actions).find { it.isMouseOver(g.mouseX().toDouble(),g.mouseY().toDouble()) }
                else focused as? Entry
            val anchor = actions.first().y + (layout.row * actions.size + 5) / 2
            val x = layout.left + slide(switched,.05)
            val h = 32 + (48 * detailScale).roundToInt()
            val y = anchor - h/2
            val w = layout.card
            FieldArt.panel(g,x,y,w,h,false,false)
            g.fill(x+1,y,x+w-1,y+2,GOLD)
            val title = entry?.message?.string ?: tab.label
            g.pose().pushMatrix().translate(x+8f,y+8f).scale(minOf(1f,(w-16f)/maxOf(1,font.width(title))))
            g.text(font,title,0,0,INK,false)
            g.pose().popMatrix()
            g.fill(x+8,y+21,x+w-8,y+22,0x4250687e)
            val textWidth = ((w-16)/detailScale).toInt()
            g.pose().pushMatrix().translate(x+8f,y+27f).scale(detailScale)
            val lines = font.split(Component.literal(entry?.hint ?: tab.hint),textWidth)
            lines.take(3).forEachIndexed { i, line -> g.text(font,line,0,i*10,SLATE,false) }
            val close = minecraft.options.keyInventory.translatedKeyMessage.string + "  /  Close"
            g.text(font,font.plainSubstrByWidth(close,textWidth),0,37,SLATE,false)
            g.pose().popMatrix()
        }
        super.extractRenderState(g)
    }

    private inner class Entry(label: String, val seal: Seal, val hint: String, val tab: Tab?, click: () -> Unit, val id:String=label) :
        Button(if (tab == null) layout.middle else layout.right, if (tab == null) 0 else layout.mainY(tab.ordinal),
            if (tab == null) layout.sub else layout.main,layout.row,Component.literal(label),{ click() },{ it.get() }) {

        override fun extractContents(g: GuiGraphicsExtractor) {
            val primary = tab != null
            val current = primary && selected == tab
            val hot = if (pointer) isHovered else isFocused
            val dx = if (primary) slide(opened,tab.ordinal*.019) else slide(switched,.025)
            val x = getX() + dx
            val y = getY()
            val mid = y + height/2
            FieldArt.panel(g,x,y,width,height,current,hot)
            if (current) {
                for (i in 0..4) g.fill(x-layout.gap+i,mid-4+i,x-layout.gap+1+i,mid+5-i,WHITE)
            }
            val inset = 5 + (8 * detailScale).roundToInt()
            g.pose().pushMatrix().translate((x+inset).toFloat(),mid.toFloat()).scale(detailScale)
            seal.draw(g,0,0,if (current) WHITE else SLATE,if (current) GOLD else WHITE)
            g.pose().popMatrix()
            val labelX = inset*2
            val scale = minOf(detailScale,(width-labelX-4f)/maxOf(1,font.width(message)))
            g.pose().pushMatrix().translate((x+labelX).toFloat(),mid.toFloat()).scale(scale)
            g.text(font,message,0,-4,if (current) 0xff42290a.toInt() else INK,false)
            g.pose().popMatrix()
        }
    }
}
