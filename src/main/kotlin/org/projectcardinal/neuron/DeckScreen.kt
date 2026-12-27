package org.projectcardinal.neuron

import java.nio.file.Path
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

abstract class DeckScreen(title: String) : Screen(Component.literal(title)) {
    open fun palette(): Theme = ThemePreference.theme()

    fun button(label: String, x: Int, y: Int, w: Int, primary: Boolean, action: () -> Unit): Button =
        control(label, x, y, w, primary, false, action)

    protected fun listRow(label: String, x: Int, y: Int, w: Int, action: () -> Unit): Button =
        control(label, x, y, w, false, true, action)

    private fun control(label: String, x: Int, y: Int, w: Int, primary: Boolean, row: Boolean, action: () -> Unit): Button =
        addRenderableWidget(object : Button(x, y, w, 20, Component.literal(label), { action() }, { it.get() }) {
            protected override fun extractContents(g: GuiGraphicsExtractor) {
                val colors = palette()
                val hot = active && (isHovered || (isFocused && minecraft.lastInputType.isKeyboard))
                val bg = when {
                    !active -> Theme.alpha(colors.panel,115)
                    primary -> if(hot) colors.light else colors.accent
                    hot -> colors.hover
                    else -> colors.panel
                }
                val ink = when {
                    !active -> colors.muted
                    primary -> colors.top
                    hot -> colors.accent
                    else -> colors.text
                }
                val x=getX()
                val y=getY()
                val w=getWidth()
                if (row) {
                    if (hot) surface(g, x, y, w, 20, bg)
                    g.fill(x, y + 20, x + w, y + 21, Theme.alpha(colors.border, 116))
                    val text = font.plainSubstrByWidth(message.string, w - if (active) 23 else 10)
                    g.text(font, text, x + 5, y + 6, ink, false)
                    if (active) arrow(g, x + w - 9, y + 10, true, if (hot) ink else colors.muted)
                    return
                }
                surface(g,x,y,w,20,bg)
                if(hot) g.fill(x+3,y+18,x+w-3,y+20,if(primary) colors.secondary else colors.accent)
                val label=message.string
                if(label=="<" || label==">") {
                    arrow(g,x+w/2,y+10,label==">",ink)
                } else {
                    val scale=minOf(1f,(w-6f)/maxOf(1,font.width(message)))
                    g.pose().pushMatrix().translate(x+w*.5f,y+10f).scale(scale)
                    g.text(font,message,-font.width(message)/2,-4,ink,false)
                    g.pose().popMatrix()
                }
            }
        })

    /** Keep the original option widgets responsible for input, narration and tooltips. */
    fun drawOption(g: GuiGraphicsExtractor, widget: AbstractWidget, value: Double) {
        val c = palette()
        val x = widget.x
        val y = widget.y
        val w = widget.width
        val h = widget.height
        val hot = widget.active && (widget.isHovered || (widget.isFocused && minecraft.lastInputType.isKeyboard))
        val ink = if (!widget.active) c.muted else if (hot) c.light else c.text
        val accent = if (widget.active) c.accent else c.muted
        surface(g, x, y, w, h, if (hot) c.hover else c.panel)
        val text = widget.message.string
        val split = text.lastIndexOf(": ").takeIf { it > 0 }
        val label = split?.let { text.substring(0, it) } ?: text
        val state = split?.let { text.substring(it + 2) }.orEmpty()
        val scale = minOf(1f, (w - 12f) / maxOf(1, font.width(label) + font.width(state) + if (split == null) 0 else 8))
        g.pose().pushMatrix().translate(x + 6f, y + h / 2f - if (value < 0) 0f else 1.5f).scale(scale)
        g.text(font, label, 0, -4, ink, false)
        g.text(font, state, ((w - 12) / scale).toInt() - font.width(state), -4, accent, false)
        g.pose().popMatrix()
        if (value >= 0) {
            val end = x + 4 + ((w - 8) * value).toInt()
            g.fill(x + 4, y + h - 4, x + w - 4, y + h - 2, c.border)
            g.fill(x + 4, y + h - 4, end, y + h - 2, accent)
            g.fill(end - 1, y + h - 5, end + 2, y + h - 1, ink)
        } else if (hot) {
            g.fill(x, y + 3, x + 2, y + h - 3, accent)
        }
    }

    override fun extractBackground(g: GuiGraphicsExtractor) {
        val colors = palette()
        g.fillGradient(0, 0, width, height, colors.top, colors.bottom)
        val label=title.string.lowercase().replaceFirstChar { it.uppercase() }
        mark(g,12,10,colors.accent)
        g.pose().pushMatrix().translate(30f,10f).scale(1.22f)
        g.text(font,label,0,0,colors.text,false)
        g.pose().popMatrix()
        g.fill(12,27,width-12,28,Theme.alpha(colors.border,130))
    }

    companion object {
        fun portrait(g:GuiGraphicsExtractor,c:Theme,right:Int,h:Int) {
            ThemeArt.draw(g,c,0,28,right,h-28)
            g.fill(0,28,right,h,Theme.alpha(c.top,161))
            g.fillGradient(0,28,right,h/3,c.top,Theme.alpha(c.top,0))
            g.fillGradient(0,h*2/3,right,h,Theme.alpha(c.bottom,0),c.bottom)
            for(i in 0 until 32) {
                val x=right/2+(right-right/2)*i/32
                val end=right/2+(right-right/2)*(i+1)/32
                g.fillGradient(x,28,end,h,Theme.alpha(c.top,i*8),Theme.alpha(c.bottom,i*8))
            }
        }

        fun surface(g:GuiGraphicsExtractor,x:Int,y:Int,w:Int,h:Int,ink:Int) {
            g.fill(x+1,y,x+w-1,y+h,ink)
            g.fill(x,y+1,x+1,y+h-1,ink)
            g.fill(x+w-1,y+1,x+w,y+h-1,ink)
        }

        fun arrow(g:GuiGraphicsExtractor,x:Int,y:Int,right:Boolean,ink:Int) {
            for(i in -3..3) {
                val dx=(if(right) 1 else -1)*(1-kotlin.math.abs(i))
                g.fill(x+dx,y+i,x+dx+2,y+i+1,ink)
            }
        }

        fun mark(g:GuiGraphicsExtractor,x:Int,y:Int,ink:Int) {
            g.fill(x,y,x+2,y+9,ink)
            g.fill(x+8,y,x+10,y+9,ink)
            for(i in 0..7) g.fill(x+i+1,y+i,x+i+3,y+i+2,ink)
        }

        @JvmField val FILE: Path = FabricLoader.getInstance().getConfigDir().resolve("neuron-servers.txt")
        @JvmField val ERROR: Int = 0xffffb194.toInt()
    }
}
