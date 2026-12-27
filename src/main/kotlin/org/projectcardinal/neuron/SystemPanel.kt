package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.client.input.MouseButtonEvent
import org.projectcardinal.neuron.ThemePreference.Companion.theme

/** Network panels contain only bounded text, inventory references and opaque action IDs. */
class SystemPanel(private var page: String) : DeckScreen("SYSTEM") {
    private var start = 0
    private var left = 0
    private var span = 0
    private var top = 0
    private var limit = 0
    private var feedback = ""
    private var version = 0
    private var yaw = PlayerRig.YAW
    private lateinit var rig: PlayerRig
    private val icons = mutableListOf<Pair<Int,Int>>()
    private var details = ""
    private data class Row(val label: String, val enabled: Boolean = true, val slot: Int = -1, val click: () -> Unit)

    private fun change(next: String) {
        start = 0
        feedback = ""
        details = ""
        page = next
        rebuildWidgets()
    }

    private fun send(action: String) {
        feedback = if (Stage.send(action)) "Request sent" else "Action unavailable"
    }

    override fun init() {
        val p = minecraft.player ?: return
        val stage = Stage.data
        version = stage?.revision ?: 0
        icons.clear()
        span = minOf(222,width/2-18)
        left = width - span - 14
        limit = ((height-100)/23).coerceIn(4,10)
        top = 49
        rig = PlayerRig(minecraft,left/2,42,minOf(height-94,left))
        val rows = mutableListOf<Row>()
        when (page) {
            "system" -> {
                rows.add(Row("Character") { change("character") })
                rows.add(Row("Equipment") { change("equipment") })
                rows.add(Row("Inventory") { change("inventory") })
                if (Stage.root.rows("characters",12).isNotEmpty()) rows.add(Row("Switch character") { change("characters") })
                if (Stage.root.has("skills")) rows.add(Row("Skills") { change("skills") })
                stage?.panels?.forEach { panel -> rows.add(Row(panel.str("title")) { change(panel.id("id")) }) }
                rows.add(Row("Settings") { minecraft.gui.setScreen(SettingsScreen(this)) })
                rows.add(Row("Link diagnostics") { change("diagnostics") })
                rows.add(Row("Log out") { change("logout") })
            }
            "logout" -> rows.add(Row("Confirm log out") { minecraft.disconnectWithSavingScreen() })
            "characters" -> Stage.root.rows("characters",12).forEach { c ->
                rows.add(Row(c.str("name")) {
                    details = c.str("details")
                    feedback = "Select again to confirm"
                    if (selection == c.id("id")) { send(selection); selection = "" }
                    else selection = c.id("id")
                })
            }
            "character" -> {
                val lines = listOf(Stage.root.str("character").ifBlank { p.name.string }, Stage.root.str("title"),
                    Stage.root.str("floor"), "Level  " + p.experienceLevel,
                    "Health  " + p.health.toInt() + " / " + p.maxHealth.toInt(),
                    "Armour  " + p.armorValue, Stage.root.str("quest"))
                lines.filter(String::isNotBlank).forEach { rows.add(Row(it,false) {}) }
            }
            "diagnostics" -> listOf(Stage.status,"Scene errors  " + Stage.errors,"Holograms  " + Projections.count,
                "Controller  " + DualSense.status, "Effect  " + (ScenePlayer.activeEffect()?.path ?: "None"),
                "Link v2   Verified", ConnectionState.last).forEach { rows.add(Row(it,false) {}) }
            "skills" -> Stage.root.rows("skills",8).forEach { s -> rows.add(Row(s.str("name")) { send(s.id("id")) }) }
            "inventory", "equipment" -> {
                rows.add(Row("Manage slots") { minecraft.gui.setScreen(InventoryScreen(p)) })
                if (page=="inventory") {
                    for (i in 0 until p.inventory.containerSize) {
                        val item = p.inventory.getItem(i)
                        if (!item.isEmpty) rows.add(Row(item.hoverName.string,true,i) {
                            details = "Count  " + item.count + "   Wear  " + item.damageValue + " / " + item.maxDamage
                        })
                    }
                } else {
                    for (slot in listOf(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND)) {
                        val item = p.getItemBySlot(slot)
                        rows.add(Row(slot.name.lowercase()+"   "+if (item.isEmpty) "-" else item.hoverName.string,false) {})
                    }
                }
            }
            else -> stage?.panels?.find { it.id("id")==page }?.rows("rows",48)?.forEach { row ->
                rows.add(Row(row.str("label"),row.has("action"),row.int("slot",-1)) { send(row.id("action")) })
            }
        }
        if (rows.isEmpty()) rows.add(Row("No entries",false) {})
        if (start >= rows.size) start = 0
        rows.drop(start).take(limit).forEachIndexed { i,row ->
            val y = top+i*23
            val offset = if (row.slot in 0 until p.inventory.containerSize) 24 else 0
            if (offset>0) icons.add(row.slot to y)
            button(font.plainSubstrByWidth(row.label,span-8-offset),left+offset,y,span-offset,false,row.click).active=row.enabled
        }
        val bottom = height-33
        val side = (span-8)/4
        button("<",left,bottom,side,false) { start-=limit; rebuildWidgets() }.active = start>0
        button("Back",left+side+4,bottom,span-side*2-8,true,this::onClose)
        button(">",left+span-side,bottom,side,false) { start+=limit; rebuildWidgets() }.active = start+limit<rows.size
    }

    private var selection = ""
    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        if (event.isLeftMouse() && event.x() < left) {
            yaw = (yaw + dx.toFloat()*2) % 360
            return true
        }
        return super.mouseDragged(event,dx,dy)
    }

    override fun isPauseScreen() = false
    override fun tick() {
        if (minecraft.player == null || !ScenePlayer.verified(minecraft.connection)) minecraft.gui.setScreen(null)
        else if ((Stage.data?.revision ?: 0) != version) {
            selection = ""
            Play.pending = false
            change("system")
        }
    }
    override fun onClose() {
        if (page == "system") minecraft.gui.setScreen(null) else change("system")
    }
    override fun extractRenderState(g: GuiGraphicsExtractor) {
        if (!::rig.isInitialized) return
        rig.draw(g,if (Stage.reduced(minecraft)) 0.0 else System.nanoTime()/1e9,PreviewMotion.Frame.PLAYER,yaw)
        g.nextStratum()
        super.extractRenderState(g)
        val p = minecraft.player ?: return
        icons.forEach { (slot,y) ->
            val item = p.inventory.getItem(slot)
            g.item(item,left+2,y+2)
            g.itemDecorations(font,item,left+2,y+2)
            if (g.mouseX() in left..left+20 && g.mouseY() in y..y+20)
                g.setTooltipForNextFrame(font,item,g.mouseX(),g.mouseY())
        }
        g.text(font,font.plainSubstrByWidth(page.uppercase(),span),left,34,theme().accent,false)
        g.centeredText(font,font.plainSubstrByWidth(details.ifBlank { p.name.string },left-10),left/2,height-36,theme().text)
        g.centeredText(font,feedback,left/2,height-20,theme().accent)
    }
}
