package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.projectcardinal.neuron.PlayerRig.Target
import org.projectcardinal.neuron.ThemePreference.Companion.theme

abstract class RigScreen(val parent: Screen, title: String) : DeckScreen(title) {
    private val links: MutableMap<AbstractWidget, Target> = LinkedHashMap<AbstractWidget, Target>()
    lateinit var rig: PlayerRig
    var cx = 0
    var span = 0
    var left = 0
    var panelWidth = 0
    var top = 0
    var step = 0

    protected override fun init() {
        links.clear()
        step = ((height - 54) / 8).coerceIn(23, 32)
        top = (height - step * 8) / 2 + 9
        panelWidth = (width * 43 / 100).coerceIn(148, 240)
        left = width / 2 + (width / 2 - panelWidth) / 2
        cx = width - left - panelWidth / 2
        span = previewHeight()
        rig = PlayerRig(minecraft, cx, previewTop(), span)
        controls()
    }

    abstract fun controls()

    open fun previewHeight(): Int = Math.min(left * 4 / 5, step * 7)

    open fun previewTop(): Int = (height - span) / 2 + 2

    open fun camera(target: Target?): PreviewMotion.Frame = PreviewMotion.Frame.PLAYER

    open fun rotation(target: Target?, reducedMotion: Boolean): Float = PlayerRig.YAW

    fun row(i: Int): Int = top + step * i

    fun drawLabel(g: GuiGraphicsExtractor, label: String, x: Int, y: Int, w: Int, color: Int) {
        val size = Math.min(1f, (w - 8f) / Math.max(1, font.width(label)))
        g.pose().pushMatrix().translate(x + w / 2f, (y + 4).toFloat()).scale(size)
        g.text(font, label, -font.width(label) / 2, -4, color, false)
        g.pose().popMatrix()
    }

    fun <T: AbstractWidget> link(widget: T, part: Target): T {
        links[widget] = part
        return widget
    }

    fun nav(i: Int, label: String, part: Target, action: () -> Unit): Button = link(
        addRenderableWidget(object : Button(
            left,
            row(i),
            panelWidth,
            step - 3,
            Component.literal(label),
            { action() },
            { text -> text.get() }
        ) {
            protected override fun extractContents(g: GuiGraphicsExtractor) {
                val hot = active && (isHovered || (isFocused && minecraft.lastInputType.isKeyboard))
                val x = getX()
                val y = getY()
                val w = getWidth()
                val h = getHeight()
                val c=theme()
                val ink=when { !active -> c.muted; hot -> c.top; else -> c.text }
                val mid=y+h/2
                if(hot) surface(g,x,y,w,h,c.accent)
                else g.fill(x+6,y+h,x+w-6,y+h+1,Theme.alpha(c.border,108))
                icon(g,part,x+13,mid,if(hot) ink else c.muted)
                val name=message.string.substringBefore("   ")
                val value=message.string.substringAfter("   ","")
                val room=w-43-if(value.isBlank()) 7 else font.width(value)
                val size=minOf(1f,room.toFloat()/maxOf(1,font.width(name)))
                g.pose().pushMatrix().translate(x+28f,mid.toFloat()).scale(size)
                g.text(font,name,0,-4,ink,false)
                g.pose().popMatrix()
                if(value.isNotBlank()) g.text(font,value,x+w-8-font.width(value),mid-4,if(hot) ink else c.accent,false)
                else arrow(g,x+w-11,mid,true,if(hot) ink else c.muted)
            }
        }),
        part
    )

    override fun onClose() {
        minecraft.gui.setScreen(parent)
    }

    override fun extractBackground(g: GuiGraphicsExtractor) {
        super.extractBackground(g)
        val c=theme()
        val tag=c.label
        g.text(font,tag,width-13-font.width(tag),11,c.muted,false)
        portrait(g,c,left-6,height)
    }

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        val reducedMotion = minecraft.options.screenEffectScale().get() == 0.0
        val time = (if (reducedMotion) 0.0 else System.nanoTime() / 1e9)
        var selected: AbstractWidget? = null
        for (widget in links.keys) {
            if (widget.active && ((if (minecraft.lastInputType.isKeyboard) widget.isFocused else widget.isMouseOver(g.mouseX().toDouble(), g.mouseY().toDouble())))) {
                selected = widget
                break
            }
        }
        val target = links[selected]
        rig.draw(g, time, camera(target), rotation(target, reducedMotion))
        g.nextStratum()
        val name=font.plainSubstrByWidth(minecraft.gameProfile.name(),left-12)
        g.text(font,name,cx-font.width(name)/2,height-17,theme().muted,false)
        super.extractRenderState(g)
        if (selected != null) {
            rig.link(g, checkNotNull(target), selected.getX(), selected.getY() + selected.getHeight() / 2, time)
        }
    }

    companion object {
        private fun icon(g: GuiGraphicsExtractor, part: Target, x: Int, y: Int, color: Int) {
            when (part) {
                Target.EYE -> {
                    g.outline(x - 6, y - 5, 12, 8, color)
                    g.fill(x - 1, y + 3, x + 1, y + 5, color)
                    g.fill(x - 4, y + 5, x + 4, y + 6, color)
                }
                Target.EAR -> {
                    for (j in -2..2) {
                        val h = (if (j == 0) 6 else (if (Math.abs(j) == 1) 4 else 2))
                        g.fill(x + j * 3, y - h, x + j * 3 + 1, y + h, color)
                    }
                }
                Target.ARM -> {
                    g.outline(x - 4, y - 5, 8, 11, color)
                    g.fill(x - 2, y - 6, x + 2, y - 5, color)
                    g.fill(x, y - 3, x + 1, y, color)
                    g.fill(x - 3, y, x + 3, y + 1, color)
                }
                Target.HAND -> {
                    g.outline(x - 7, y - 4, 14, 9, color)
                    for (j in -4..4 step 2) g.fill(x + j, y - 2, x + j + 1, y, color)
                    g.fill(x - 3, y + 2, x + 4, y + 3, color)
                }
                Target.CHEST -> {
                    g.outline(x - 5, y - 5, 10, 10, color)
                    g.fill(x - 3, y - 1, x - 1, y + 1, color)
                    g.fill(x + 1, y - 1, x + 3, y + 1, color)
                }
                Target.LEG -> {
                    g.fill(x - 1, y - 6, x + 2, y - 3, color)
                    g.fill(x - 5, y - 2, x + 6, y - 1, color)
                    g.fill(x, y - 2, x + 1, y + 2, color)
                    for (k in 1..4) {
                        g.fill(x - k, y + k, x - k + 1, y + k + 2, color)
                        g.fill(x + k, y + k, x + k + 1, y + k + 2, color)
                    }
                }
                else -> {
                    for (k in -4..4 step 4) g.fill(x + k - 1, y - 1, x + k + 1, y + 1, color)
                }
            }
        }
    }
}
