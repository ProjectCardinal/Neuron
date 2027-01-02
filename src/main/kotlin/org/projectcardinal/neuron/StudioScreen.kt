package org.projectcardinal.neuron

import com.google.gson.JsonObject
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** All editing is local until Save. Only the server can issue an item. */
internal class StudioScreen(private val parent: Screen) : DeckScreen("Development studio") {
    private var original = StudioKind.ITEM.blank()
    private var draft = original
    private var page = 0
    private var waiting = false
    private var feedback = ""
    private var error = false
    private var rows = 0
    private var library = emptyList<StudioEntry>()
    private val boxes = mutableMapOf<StudioField, EditBox>()
    private val labels = mutableListOf<Label>()
    private var preview = ItemStack.EMPTY
    private var give: Button? = null
    private var save: Button? = null
    private data class Label(val text: String, val x: Int, val y: Int)
    private val dirty get() = draft != original
    private val editing get() = draft.revision > 0
    private val kind get() = draft.kind
    private val span get() = minOf(width - 24, 610)
    private val left get() = (width - span) / 2
    private val right get() = left + span
    private val rail get() = (span / 3).coerceAtMost(180)
    private val formX get() = left + rail + 12
    private val fieldSize get() = (right - formX - 6) / 2
    private val bottom get() = height - 29
    private val stride get() = ((bottom - 100) / 3).coerceIn(34, 44)

    override fun isPauseScreen() = false

    override fun tick() {
        if (!Studio.available(minecraft) || minecraft.player?.isAlive != true || Stage.filming) {
            minecraft.gui.setScreen(null)
        } else if (Studio.timedOut()) {
            failed("No reply. Refresh to check if the request completed.")
        }
    }

    private fun choose(entry: StudioEntry) {
        original = entry
        draft = entry
        feedback = ""
        error = false
        val index = Studio.entries.filter { it.kind == kind }.indexOf(entry)
        page = maxOf(0, index) / maxOf(1, rows)
        rebuildWidgets()
    }

    private fun change(action: () -> Unit) {
        if (waiting) return
        if (!dirty) return action()
        minecraft.gui.setScreen(ConfirmScreen({ discard ->
            minecraft.gui.setScreen(this)
            if (discard && Studio.available(minecraft)) action()
        }, Component.literal("Discard this draft?"), Component.literal("Your changes have not been saved to Brain."),
            Component.literal("Discard"), Component.literal("Keep editing")))
    }

    override fun onClose() {
        if (waiting) minecraft.gui.setScreen(parent)
        else change { minecraft.gui.setScreen(parent) }
    }

    private fun request(body: JsonObject) {
        val problem = Studio.send(minecraft, body)
        if (problem != null) return failed(problem)
        waiting = true
        error = false
        feedback = "Waiting for Brain…"
        rebuildWidgets()
    }

    internal fun failed(message: String) {
        waiting = false
        feedback = message
        error = true
        rebuildWidgets()
    }

    internal fun received(op: String) {
        val current = waiting
        waiting = false
        error = false
        when (op) {
            "save" -> if (current) {
                val saved = Studio.entries.find { it.key == draft.key && it.revision > draft.revision }
                    ?: return failed("Save not confirmed. Refresh to check the catalog.")
                choose(saved)
                feedback = "Saved  /  revision ${saved.revision}"
            }
            "give" -> feedback = "Sample requested. Check your inventory."
            "list" -> {
                val latest = Studio.entries.find { it.key == draft.key }
                when {
                    !dirty && editing && latest != null -> choose(latest)
                    latest != null && latest.revision != draft.revision ->
                        return failed("Newer version available. Select the saved entry to reload.")
                }
                feedback = "Catalog refreshed."
            }
        }
        rebuildWidgets()
    }

    private fun item(id: String) = Identifier.tryParse("minecraft:$id")?.let {
        BuiltInRegistries.ITEM.getOptional(it).orElse(null)
    }?.takeUnless { it == Items.AIR }

    private fun saveEntry() {
        val normalized = draft.copy(fields = draft.fields.mapValues { it.value.trim() })
        val body = try { normalized.save(Studio.entries) } catch (e: IllegalArgumentException) {
            return failed(e.message ?: "Invalid fields.")
        }
        val material = normalized.fields["material"] ?: normalized.fields["icon"]
        if (material != null && item(material) == null) return failed("Unknown item. Use a vanilla ID such as iron_sword.")
        val species = normalized.fields["species"]
        if (species != null && BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse("minecraft:$species")).isEmpty)
            return failed("Unknown species. Use a vanilla ID such as skeleton.")
        draft = normalized
        request(body)
    }

    private fun changed() {
        give?.active = editing && !dirty && !waiting && Studio.entries.contains(draft)
        save?.active = !waiting && dirty
        val icon = draft.fields["material"] ?: draft.fields["icon"]
            ?: draft.fields["species"]?.plus("_spawn_egg") ?: "map"
        preview = ItemStack(item(icon) ?: if (kind == StudioKind.MOB) Items.SPAWNER else Items.BARRIER)
    }

    private fun input(field: StudioField, x: Int, y: Int, w: Int) {
        labels += Label(font.plainSubstrByWidth(field.label, w), x, y)
        val value = draft.fields.getValue(field.key)
        val choices = if (field.key == "boss") Studio.entries.filter { it.kind == StudioKind.MOB }.map { it.id }
            else field.choices
        if (field.key == "boss" || choices.isNotEmpty()) {
            button(value.ifEmpty { if (choices.isEmpty()) "Save a mob first" else "Choose boss" },x,y+10,w,false) {
                val next = choices[(choices.indexOf(value) + 1) % choices.size]
                draft = draft.copy(fields = draft.fields + (field.key to next))
                feedback = ""
                rebuildWidgets()
            }.active = !waiting && choices.isNotEmpty()
            return
        }
        val box = EditBox(font,x+4,y+16,w-8,13,Component.literal(field.label))
        box.setBordered(false)
        box.setTextColor(palette().text)
        box.setMaxLength(when(field.key) { "name" -> 48; "id" -> 32; else -> if (field.range == null) 64 else 7 })
        box.setValue(value)
        box.setEditable(!waiting && !(field.key == "id" && editing))
        box.setResponder { text ->
            draft = draft.copy(fields = draft.fields + (field.key to text))
            feedback = ""
            changed()
        }
        boxes[field] = addRenderableWidget(box)
    }

    override fun init() {
        boxes.clear()
        labels.clear()
        val tabs = StudioKind.entries
        for ((i, type) in tabs.withIndex()) {
            val x = left + span * i / tabs.size
            val end = left + span * (i+1) / tabs.size
            button(type.label,x,33,end-x-2,kind == type) {
                if (kind != type) change { choose(type.blank()) }
            }.active = !waiting
        }
        rows = ((bottom - 96) / 22).coerceAtLeast(1)
        library = Studio.entries.filter { it.kind == kind }
        page = page.coerceIn(0, maxOf(0,library.size-1) / rows)
        library.drop(page*rows).take(rows).forEachIndexed { i, entry ->
            listRow(entry.name,left,72+i*22,rail) { change { choose(entry) } }.active = !waiting
        }
        button("<",left,bottom-24,22,false) { page--; rebuildWidgets() }.active = !waiting && page > 0
        button("New",left+25,bottom-24,rail-50,false) { change { choose(kind.blank()) } }.active = !waiting
        button(">",left+rail-22,bottom-24,22,false) { page++; rebuildWidgets() }
            .active = !waiting && (page+1)*rows < library.size
        val half = (rail-3)/2
        button("Back",left,bottom,half,false,::onClose)
        button("Refresh",left+half+3,bottom,rail-half-3,false) { request(StudioWire.request("list")) }
            .active = !waiting
        kind.form.forEachIndexed { i, field ->
            val x = formX + i%2 * (fieldSize + 6)
            input(field, x, 84 + i/2 * stride, if (i == 4) right - formX else fieldSize)
        }
        val actionWidth = (right-formX-8)/3
        button("Duplicate", formX, bottom, actionWidth, false) {
            val copy = draft.copy(revision=0,fields=draft.fields + ("id" to ""))
            choose(kind.blank())
            draft = copy
            rebuildWidgets()
        }.active = editing && !dirty && !waiting
        give = if (kind.sampleAllowed) button("Give sample", formX+actionWidth+4, bottom, actionWidth, false) {
            request(draft.give())
        } else null
        val saveX = formX + (if (kind.sampleAllowed) 2 else 1) * (actionWidth+4)
        save = button(if (editing) "Save" else "Create",saveX,bottom,right-saveX,true,::saveEntry)
        changed()
    }

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        val c = palette()
        val total = "${Studio.entries.size} / ${StudioWire.MAX_ENTRIES} saved"
        g.text(font,total,right-font.width(total),11,c.muted,false)
        g.text(font,"Library  ·  ${library.size}",left,60,c.muted,false)
        g.fill(formX-7,60,formX-6,bottom+20,c.border)
        if (library.isEmpty()) g.text(font,"No entries yet",left,81,c.muted,false)
        val active = library.indexOfFirst { it.key == draft.key } - page * rows
        if (editing && active in 0 until rows) {
            val y = 72 + active*22
            g.fill(left,y,left+2,y+20,c.accent)
        }
        g.item(preview,formX,61)
        val title = draft.name.ifBlank { "New ${kind.wire}" }
        val rev = (if (editing) "v${draft.revision}" else "Draft") + if (dirty) " *" else ""
        g.text(font,font.plainSubstrByWidth(title,right-formX-29-font.width(rev)),formX+22,65,c.text,false)
        g.text(font,rev,right-font.width(rev),65,c.accent,false)
        for (label in labels) g.text(font,label.text,label.x,label.y,c.muted,false)
        for (box in boxes.values) {
            val x = box.x - 4
            val y = box.y - 6
            surface(g,x,y,box.width+8,20,c.panel)
            g.fill(x+1,y+19,x+box.width+7,y+20,if (box.isFocused) c.accent else c.border)
        }
        val focus = boxes.entries.find { it.value.isFocused }?.key
        val text = feedback.ifBlank {
            when {
                focus?.key == "id" -> if (editing) "ID locked. Duplicate to use a new ID." else "Use lowercase letters, numbers and _."
                focus?.range != null -> "${focus.label}    ${focus.range.first}–${focus.range.last}"
                focus?.key in listOf("material","icon","species") -> "Vanilla ID without minecraft: prefix"
                kind == StudioKind.DUNGEON -> "Select a boss from saved mobs."
                else -> "Development catalog only"
            }
        }
        val scale = minOf(1f,(right-formX).toFloat()/maxOf(1,font.width(text)))
        g.pose().pushMatrix().translate(formX.toFloat(),bottom-12f).scale(scale)
        g.text(font,text,0,0,if (feedback.isNotEmpty() && error) ERROR else c.muted,false)
        g.pose().popMatrix()
        super.extractRenderState(g)
    }
}
