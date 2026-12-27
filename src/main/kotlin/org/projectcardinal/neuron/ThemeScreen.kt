package org.projectcardinal.neuron

import java.io.IOException
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

class ThemeScreen(private val parent: Screen?) : DeckScreen("Choose your theme") {
    private var selected: Theme = ThemePreference.theme()
    private var saveFailed = false
    private var top = 0
    private var cardHeight = 0

    override fun palette(): Theme = selected

    protected override fun init() {
        val themes = Theme.entries
        val gap = (width / 54).coerceIn(5, 12)
        val w = Math.min(126, (width - 20 - gap * (themes.size - 1)) / themes.size)
        var x = (width - themes.size * (w + gap) + gap) / 2
        cardHeight = Math.min(height - 116, Math.min(172, w + 56))
        top = (height - cardHeight) / 2
        for (option in themes) {
            addRenderableWidget(card(option, x, w))
            x += w + gap
        }
        val y = top + cardHeight + 23
        if (parent == null) {
            button(if (saveFailed) "Use for session" else "Continue", width / 2 - 67, y, 134, true, this::apply)
        } else {
            button("Cancel", width / 2 - 119, y, 106, false, this::onClose)
            button(if (saveFailed) "Use for session" else "Apply", width / 2 - 7, y, 126, true, this::apply)
        }
    }

    private fun apply() {
        if (saveFailed) {
            ThemePreference.CLIENT.useForSession(selected)
        } else {
            try {
                ThemePreference.CLIENT.save(selected)
            } catch (e: IOException) {
                saveFailed = true
                rebuildWidgets()
                return
            }
        }
        minecraft.gui.setScreen((if (parent == null) LinkScreen() else parent))
    }

    override fun shouldCloseOnEsc(): Boolean = parent != null

    override fun onClose() {
        if (parent != null) minecraft.gui.setScreen(parent)
    }

    override fun extractBackground(g: GuiGraphicsExtractor) {
        val cx = width / 2
        g.fillGradient(0, 0, width, height, selected.top, selected.bottom)
        for (i in 0 until 96) {
            val x = (i * 197 + 23) % width
            val y = (i * i * 31 + i * 17) % height
            g.fill(x, y, x + 1, y + 1, Theme.alpha(selected.accent, 54))
        }
        val y = top - 48
        g.fill(cx - 70, y + 3, cx - 37, y + 4, selected.border)
        g.fill(cx + 37, y + 3, cx + 70, y + 4, selected.border)
        g.centeredText(font, "N E U R O N", cx, y, selected.accent)
        g.pose().pushMatrix().translate(cx.toFloat(), (top - 30).toFloat()).scale(1.5f)
        g.centeredText(font, title, 0, 0, selected.text)
        g.pose().popMatrix()
        val note = (if (saveFailed) "Could not save. Use this theme for this session?" else (if (parent == null) "You can change this later in Settings." else "Previewing " + selected.label))
        g.centeredText(font, note, cx, top + cardHeight + 9, if (saveFailed) ERROR else selected.muted)
    }

    private fun card(option: Theme, x: Int, w: Int): Button = object : Button(
        x,
        top,
        w,
        cardHeight,
        Component.literal(option.label + " / " + option.description),
        { b -> selected = option },
        { text -> text.get() }
    ) {
        protected override fun extractContents(g: GuiGraphicsExtractor) {
            val chosen = option === selected
            val hot = isHovered || (isFocused && minecraft.lastInputType.isKeyboard)
            val bottom = top + cardHeight
            val cx = x + w / 2
            g.fill(x, top, x + w, bottom, if (hot) option.hover else option.panel)
            ThemeArt.draw(g, option, x + 3, top + 3, w - 6, cardHeight - 48)
            g.outline(x, top, w, cardHeight, (if (chosen) option.accent else (if (hot) option.text else option.border)))
            if (chosen) {
                g.outline(x + 1, top + 1, w - 2, cardHeight - 2, option.accent)
                val bx = x + w - 18
                val by = top + 6
                g.fill(bx, by, bx + 12, by + 12, option.accent)
                for (i in 0 until 8) {
                    val yy = by + 7 - Math.abs(i - 2)
                    g.fill(bx + i + 2, yy, bx + i + 3, yy + 2, option.top)
                }
            }
            if (hot) g.outline(x - 2, top - 2, w + 4, cardHeight + 4, option.text)
            val scale = minOf(1f, (w - 4f) / maxOf(font.width(option.label), font.width(option.description)))
            g.pose().pushMatrix().translate(cx.toFloat(), (bottom - 38).toFloat()).scale(scale)
            g.centeredText(font, option.label, 0, 0, option.text)
            g.centeredText(font, option.description, 0, 13, option.muted)
            g.pose().popMatrix()
            g.fill(cx - 17, bottom - 10, cx - 7, bottom - 7, option.secondary)
            g.fill(cx - 5, bottom - 10, cx + 5, bottom - 7, option.accent)
            g.fill(cx + 7, bottom - 10, cx + 17, bottom - 7, option.light)
        }
    }
}
