package org.projectcardinal.neuron

import java.io.IOException
import java.security.GeneralSecurityException
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component
import org.projectcardinal.neuron.ThemePreference.Companion.theme

/** Trust is established by the configuration exchange, never by typing a key. */
class ServerEditor(private val parent: ServersScreen, private val original: Directory?) :
    DeckScreen(if (original == null) "ADD SERVER" else "EDIT SERVER") {
    private var name: EditBox? = null
    private var address: EditBox? = null
    private var error: String? = null

    private fun left(): Int = width / 2 - 129

    private fun top(): Int = height / 2 - 52

    protected override fun init() {
        name = field(name, "Server name", if (original == null) "" else original.label, 0, 24)
        address = field(address, "Server address", (if (original == null) "" else original.address()), 38, 259)
        if (original != null && original.pinned()) {
            button("Forget trust", left() + 161, top() + 65, 97, false, this::forget)
        }
        val x = left()
        val y = top() + 110
        button("Cancel", x, y, 72, false, this::onClose)
        if (original != null) button("Remove", x + 77, y, 73, false, this::confirmRemove)
        button(if (original==null) "Save & install" else "Save", x + 155, y, 103, true, this::save)
    }

    protected override fun setInitialFocus() {
        name?.let { setInitialFocus(it) }
    }

    private fun field(previous: EditBox?, label: String, initial: String, offset: Int, length: Int): EditBox {
        val box = EditBox(font, left() + 6, top() + offset + 6, 246, 13, Component.literal(label))
        box.setBordered(false)
        box.setTextColor(theme().text)
        box.setMaxLength(length)
        box.setValue(if (previous == null) initial else previous.value)
        box.setResponder({ value -> error = null })
        return addRenderableWidget(box)
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        if (event.isConfirmation() && getFocused() is EditBox) {
            save()
            return true
        }
        return super.keyPressed(event)
    }

    private fun save() {
        val name = name ?: return
        val address = address ?: return
        try {
            write((if (original == null) Directory.fromForm(name.value, address.value) else original.edited(name.value, address.value)))
        } catch (invalid: GeneralSecurityException) {
            error = "Invalid server entry."
        } catch (invalid: IllegalArgumentException) {
            error = "Invalid server entry."
        } catch (invalid: IOException) {
            error = invalid.message
        }
    }

    private fun forget() {
        val original = original ?: return
        minecraft.gui.setScreen(ConfirmScreen(
            { yes ->
                if (!yes || !write(original.withIdentity(null))) minecraft.gui.setScreen(this)
            },
            Component.literal("Forget trust for " + original.label + "?"),
            Component.literal("Confirm the change with your host first. The next connection will ask for approval again. Unsaved edits will be discarded.")
        ))
    }

    private fun confirmRemove() {
        val original = original ?: return
        minecraft.gui.setScreen(ConfirmScreen(
            { yes ->
                if (!yes || !write(null)) minecraft.gui.setScreen(this)
            },
            Component.literal("Remove " + original.label + "?"),
            Component.literal("This removes the saved address and network trust from this profile.")
        ))
    }

    private fun write(entry: Directory?): Boolean {
        try {
            Directory.update(FILE, original, entry)
            if (original != null && original.address()!=entry?.address()) CartridgeLibrary.forget(original)
            parent.saved(entry, original==null && entry!=null)
            return true
        } catch (duplicate: Directory.Duplicate) {
            val found = duplicate.existing
            minecraft.gui.setScreen(ConfirmScreen(
                { open -> if (open) parent.saved(found) else minecraft.gui.setScreen(this) },
                Component.literal("Already in Cartridges"),
                Component.literal("This address matches ${found.label}. Open its cartridge?"),
                Component.literal("Open cartridge"), Component.literal("Keep editing")
            ))
        } catch (invalid: GeneralSecurityException) {
            error = "Check config/neuron-servers.txt"
        } catch (invalid: IllegalArgumentException) {
            error = "Check config/neuron-servers.txt"
        } catch (failure: IOException) {
            error = failure.message
        }
        return false
    }

    override fun onClose() {
        minecraft.gui.setScreen(parent)
    }

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        val x = left()
        val y = top()
        for (box in listOfNotNull(name, address)) {
            val top = box.y - 6
            surface(g, x, top, 258, 20, theme().panel)
            g.fill(x + 1, top + 19, x + 257, top + 20, if (box.isFocused) theme().accent else theme().border)
        }
        address?.takeIf { it.value.isEmpty() && !it.isFocused }?.let {
            g.text(font, "play.example.org", it.x, it.y, theme().muted, false)
        }
        g.text(font, "Server name", x, y - 11, theme().text, false)
        g.text(font, "Server address", x, y + 27, theme().text, false)
        g.text(
            font,
            (if (original==null) "Assets install automatically after trust." else if (original.pinned()) "Network remembered" else "Confirm trust on first connection."),
            x,
            y + 71,
            theme().muted,
            false
        )
        if(original==null) g.text(font,"Play stays locked until all packs load.",x,y+82,theme().accent,false)
        error?.let { g.text(font, font.plainSubstrByWidth(it, 258), x, y + 94, ERROR, false) }
        super.extractRenderState(g)
    }
}
