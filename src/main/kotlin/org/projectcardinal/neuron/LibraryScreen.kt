package org.projectcardinal.neuron

import java.io.IOException
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component

/** Search and edit local tags without pinging every matching server. */
internal class LibraryScreen(
    private val parent: ServersScreen,
    private val all: List<Directory>,
    private val library: CartridgeLibrary?,
    private val current: Directory
) : DeckScreen("Search cartridges") {
    private val rows = mutableListOf<Button>()
    private var results = all
    private var page = 0
    private var query = ""
    private var tags = library?.get(current)?.tags.orEmpty()
    private var notice = ""
    private lateinit var search: EditBox
    private lateinit var tagField: EditBox
    private lateinit var previous: Button
    private lateinit var next: Button
    private val left get() = width / 2 - 138

    override fun init() {
        rows.clear()
        search = field("Name, tag or floor",left,48,query) {
            query = it
            page = 0
            refresh()
        }
        val count = ((height-157)/22).coerceIn(2,10)
        for (i in 0 until count) rows += listRow("",left,69+i*22,249) {
            val entry = results.getOrNull(page*rows.size+i) ?: return@listRow
            parent.saved(entry)
        }
        previous = button("<",left+254,69,22,false) { page--; refresh() }
        next = button(">",left+254,92,22,false) { page++; refresh() }
        tagField = field("Local tags",left,height-62,tags) { tags = it; notice = "" }
        tagField.setEditable(library != null)
        button("Back",left,height-32,70,false,::onClose)
        button("Details",left+74,height-32,74,false) { minecraft.gui.setScreen(ProfileScreen(this,current)) }
        button("Save tags",left+193,height-32,83,true) {
            val notes = library ?: return@button
            try {
                notes.save(current,notes[current].copy(tags=tags.trim()))
                notice = "Tags saved"
                refresh()
            } catch (_: IOException) { notice = "Save failed" }
        }.active = library != null
        refresh()
    }

    private fun field(label: String,x: Int,y: Int,initial: String,changed: (String)->Unit): EditBox {
        val box = EditBox(font,x,y,276,18,Component.literal(label))
        box.setMaxLength(64)
        box.setValue(initial)
        box.setResponder(changed)
        return addRenderableWidget(box)
    }

    private fun refresh() {
        results = library?.filter(all, query) ?: all.filter { it.label.contains(query.trim(),true) }
        page = page.coerceIn(0,maxOf(0,results.lastIndex) / rows.size)
        rows.forEachIndexed { i,button ->
            val entry = results.getOrNull(page*rows.size+i)
            button.isVisible = entry != null
            button.active = entry != null
            if (entry != null) {
                val pinned = library?.get(entry)?.favorite == true
                button.message = Component.literal((if (pinned) "* " else "") + entry.label + "  /  " + entry.address())
            }
        }
        previous.active = page > 0
        next.active = (page+1)*rows.size < results.size
    }

    override fun setInitialFocus() { setInitialFocus(search) }
    override fun onClose() { parent.saved(current) }
    override fun keyPressed(event: KeyEvent): Boolean {
        if (search.isFocused && event.isConfirmation()) {
            results.getOrNull(page*rows.size)?.let { parent.saved(it) }
            return true
        }
        return super.keyPressed(event)
    }

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        val c = palette()
        g.text(font,"Name, local tag or floor",left,36,c.text,false)
        val total = "${results.size} / ${all.size}"
        g.text(font,total,left+276-font.width(total),36,c.muted,false)
        if (results.isEmpty()) g.text(font,"No matching cartridges",left,79,c.muted,false)
        g.text(font,"Local tags for  ${current.label}",left,height-74,c.text,false)
        g.text(font,notice,left+149,height-26,c.accent,false)
        super.extractRenderState(g)
    }
}
