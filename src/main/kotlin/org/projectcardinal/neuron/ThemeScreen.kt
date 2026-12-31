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
        val gap = (width / 52).coerceIn(5, 12)
        val w = Math.min(126, (width - 26 - gap * (themes.size - 1)) / themes.size)
        var x = (width - themes.size * (w + gap) + gap) / 2
        cardHeight = Math.min(height - 116, Math.min(172, w + 64))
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
        super.extractBackground(g)
        val note=when {
            saveFailed -> "Could not save. Use this theme for this session?"
            parent==null -> "You can change this later in Settings."
            else -> "Select a landscape to preview its colors."
        }
        g.text(font,note,13,top-18,if(saveFailed) ERROR else selected.muted,false)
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
            val c=palette()
            ThemeArt.draw(g,option,x,top,w,cardHeight-25)
            val ink=when {
                chosen -> c.accent
                hot -> c.text
                else -> c.muted
            }
            val scale=minOf(1f,(w-3f)/maxOf(1,font.width(option.label)))
            g.pose().pushMatrix().translate(x+w/2f,bottom-16f).scale(scale)
            g.text(font,option.label,-font.width(option.label)/2,0,ink,false)
            g.pose().popMatrix()
            if(chosen) {
                g.fill(x,top+cardHeight-27,x+w,top+cardHeight-25,ink)
                val bx=x+w-17
                g.fill(bx,top+4,bx+13,top+17,ink)
                for(i in 0..8) {
                    val y=top+12-kotlin.math.abs(i-3)
                    g.fill(bx+i+2,y,bx+i+3,y+2,c.top)
                }
            }
            if(hot) g.outline(x-2,top-2,w+4,cardHeight-21,c.text)
        }
    }
}
