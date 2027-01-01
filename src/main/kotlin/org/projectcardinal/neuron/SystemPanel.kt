package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.client.input.MouseButtonEvent
import org.projectcardinal.neuron.ThemePreference.Companion.theme

/** Network panels contain only bounded text, inventory references and opaque action IDs. */
class SystemPanel @JvmOverloads constructor(private var page: String, private val parent: FieldMenu? = null) : DeckScreen("SYSTEM") {
    private var start = 0
    private var left = 0
    private var span = 0
    private var top = 0
    private var limit = 0
    private var feedback = ""
    private var progress: Mastery? = null
    private var version = 0
    private var yaw = PlayerRig.YAW
    private lateinit var rig: PlayerRig
    private val icons = mutableListOf<Pair<Int,Int>>()
    private var details = ""
    private val models = mutableListOf<Pair<net.minecraft.world.item.ItemStack,Int>>()
    private val meters = mutableListOf<Pair<Int,Int>>()
    private data class Row(val label: String, val enabled: Boolean = true, val slot: Int = -1,
        val model:String?=null, val percent:Int?=null, val click: () -> Unit)

    private var query: org.projectcardinal.protocol.LinkWire.PanelRequest? = null
    private var requestedAt = 0L
    private var serverRows = emptyList<String>()

    private fun inspect(id: String) {
        val q = org.projectcardinal.protocol.LinkWire.PanelRequest(id,java.util.UUID.randomUUID().toString())
        if (!Stage.panel(q)) { feedback = "Panel unavailable"; return }
        query = q
        requestedAt = System.nanoTime()
        feedback = "Loading..."
    }

    internal fun receivePanel(result: com.google.gson.JsonObject) {
        val q = query ?: return
        if (page != "character" || result.int("protocolVersion") != 1 ||
            result.str("requestId") != q.requestId || result.str("actionId") != q.actionId) return
        val data = result.getAsJsonObject("data")
        serverRows = if (q.actionId == "player.profile.open")
            listOf(data.str("displayname",24),"Floor  "+data.int("floor"),"Col  "+data.str("currency",17),
                "Slots  "+data.int("usedSlots")+" / "+data.int("maxSlots"), "Skills  "+data.int("skillCount"))
        else listOf(data.str("state",24),"Floor  "+data.int("floor"),"Struggle  "+data.int("paralysisRemaining"),
            "Resistance  "+data.int("antiParalysisLevel"))
        change("cardinal")
    }

    private fun change(next: String) {
        query = null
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
        progress = Stage.mastery
        version = stage?.revision ?: 0
        icons.clear()
        models.clear()
        meters.clear()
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
                if (Studio.available(minecraft)) rows.add(Row("Development studio") {
                    minecraft.gui.setScreen(StudioScreen(this))
                })
                if (progress?.trees?.isNotEmpty()==true) rows.add(Row("Skill trees") { minecraft.gui.setScreen(SkillMap(this)) })
                if (Stage.root.has("skills")) rows.add(Row("Skills") { change("skills") })
                stage?.panels?.forEach { panel -> rows.add(Row(panel.str("title")) { change(panel.id("id")) }) }
                rows.add(Row("Settings") { minecraft.gui.setScreen(SettingsScreen(this)) })
                rows.add(Row("Link diagnostics") { change("diagnostics") })
                rows.add(Row("Log out") { change("logout") })
            }
            "logout" -> rows.add(Row("Confirm log out") { minecraft.disconnectWithSavingScreen() })
            "cardinal" -> serverRows.forEach { rows.add(Row(it,false) {}) }
            "character" -> {
                if (progress?.panel==true) {
                    rows.add(Row("Cardinal profile") { inspect("player.profile.open") })
                    rows.add(Row("Cardinal status") { inspect("player.status.read") })
                }
                val lines = listOf(p.name.string, Stage.root.str("title"),
                    Stage.root.str("floor"), "Level  " + (StatusOverlay.serverLevel ?: p.experienceLevel),
                    "Health  " + StatusOverlay.hpLabel(p),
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
            else -> stage?.panels?.find { it.id("id")==page }?.let { panel ->
                val template=panel.str("template")
                details=panel.str("title")
                for(row in panel.rows("rows",48)) {
                    val label=row.str("label")
                    val text=when(template) {
                        "shop" -> row.int("price").toString()+" Col   "+label
                        "quest","party" -> row.int("percent").toString()+"%   "+label
                        "dialogue" -> if(row.has("action")) ">  "+label else label
                        else -> label
                    }
                    rows.add(Row(text,row.has("action"),row.int("slot",-1),
                        if(template.isNotBlank() && row.has("model")) row.key("model") else null,
                        if(template=="quest" || template=="party") row.int("percent") else null) { send(row.id("action")) })
                }
            }
        }
        if (rows.isEmpty()) rows.add(Row("No entries",false) {})
        if (start >= rows.size) start = 0
        rows.drop(start).take(limit).forEachIndexed { i,row ->
            val y = top+i*23
            val model=row.model?.let(Wardrobe::model)
            val offset = if (model!=null || row.slot in 0 until p.inventory.containerSize) 24 else 0
            if(model!=null) models.add(model to y) else if (offset>0) icons.add(row.slot to y)
            row.percent?.let { meters.add(it to y) }
            listRow(row.label,left+offset,y,span-offset,row.click).active=row.enabled
        }
        val bottom = height-33
        val side = (span-8)/4
        button("<",left,bottom,side,false) { start-=limit; rebuildWidgets() }.active = start>0
        button("Back",left+side+4,bottom,span-side*2-8,true,this::onClose)
        button(">",left+span-side,bottom,side,false) { start+=limit; rebuildWidgets() }.active = start+limit<rows.size
    }

    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        if (event.isLeftMouse() && event.x() < left) {
            yaw = (yaw + dx.toFloat()*2) % 360
            return true
        }
        return super.mouseDragged(event,dx,dy)
    }

    override fun isPauseScreen() = false
    override fun tick() {
        if (query != null && System.nanoTime()-requestedAt > 6_000_000_000L) {
            query = null
            feedback = "Request timed out"
        }
        if (minecraft.player == null || !ScenePlayer.verified(minecraft.connection)) minecraft.gui.setScreen(null)
        else if ((Stage.data?.revision ?: 0) != version) {
            Play.pending = false
            change("system")
        } else if (progress !== Stage.mastery) {
            rebuildWidgets()
        }
    }
    override fun onClose() {
        if (page == "cardinal" && parent != null) change("character")
        else if (parent != null || page == "system") minecraft.gui.setScreen(parent)
        else change("system")
    }
    override fun extractBackground(g:GuiGraphicsExtractor) {
        super.extractBackground(g)
        if(left>0) portrait(g,palette(),left-6,height)
    }
    override fun extractRenderState(g: GuiGraphicsExtractor) {
        if (!::rig.isInitialized) return
        rig.draw(g,if (Stage.reduced(minecraft)) 0.0 else System.nanoTime()/1e9,PreviewMotion.Frame.PLAYER,yaw)
        g.nextStratum()
        super.extractRenderState(g)
        val p = minecraft.player ?: return
        models.forEach { (item,y) -> g.item(item,left+2,y+2) }
        meters.forEach { (pct,y) -> g.fill(left+24,y+19,left+24+(span-24)*pct/100,y+21,theme().accent) }
        icons.forEach { (slot,y) ->
            val item = p.inventory.getItem(slot)
            g.item(item,left+2,y+2)
            g.itemDecorations(font,item,left+2,y+2)
            if (g.mouseX() in left..left+20 && g.mouseY() in y..y+20)
                g.setTooltipForNextFrame(font,item,g.mouseX(),g.mouseY())
        }
        if(page!="system") g.text(font,font.plainSubstrByWidth(page.replaceFirstChar { it.uppercase() },span),left,34,theme().accent,false)
        g.centeredText(font,font.plainSubstrByWidth(details.ifBlank { p.name.string },left-10),left/2,height-36,theme().text)
        g.centeredText(font,font.plainSubstrByWidth(feedback,left-10),left/2,height-20,theme().accent)
    }
}
