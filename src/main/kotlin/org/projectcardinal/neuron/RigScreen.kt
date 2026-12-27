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
                val ink = (if (!active) theme().muted else (if (hot) theme().top else theme().text))
                val body = (if (hot) theme().accent else theme().panel)
                val trim = (if (hot) theme().text else theme().border)
                g.fill(x, y, x + w - 5, y + h, body)
                for (j in 0 until 5) g.fill(x + w - 5 + j, y + j + 1, x + w - 4 + j, y + h, body)
                g.fill(x, y, x + w - 5, y + 1, trim)
                g.fill(x, y + h - 1, x + w, y + h, trim)
                g.fill(x, y + 4, x + 2, y + h - 4, (if (hot) theme().text else theme().accent))
                val mid = y + h / 2
                icon(g, part, x + 15, mid, (if (hot) ink else theme().accent))
                g.fill(x + 28, y + 4, x + 29, y + h - 4, (if (hot) Theme.alpha(theme().top, 0x44) else theme().border))
                g.text(font, getMessage(), x + 37, mid - 4, ink, false)
                g.text(font, ">", x + w - 13, mid - 4, (if (hot) ink else theme().muted), false)
            }
        }),
        part
    )

    override fun onClose() {
        minecraft.gui.setScreen(parent)
    }

    override fun extractBackground(g: GuiGraphicsExtractor) {
        super.extractBackground(g)
        g.text(font, "PROJECTCARDINAL", width - 16 - font.width("PROJECTCARDINAL"), 12, theme().muted, false)
        val floor = height / 2 + span / 4
        g.enableScissor(0, floor, left - 4, height)
        for (i in -16..16) {
            g.pose().pushMatrix().translate((cx + i * 14).toFloat(), floor.toFloat()).rotate((Math.atan2((height - floor).toDouble(), (i * 15).toDouble())).toFloat())
            g.fill(0, 0, height, 1, Theme.alpha(theme().glow, 0x16))
            g.pose().popMatrix()
        }
        var i = 0
        while (floor + i * i < height) {
            g.fill(0, floor + i * i, left, floor + i * i + 1, Theme.alpha(theme().glow, 0x19))
            i++
        }
        g.disableScissor()
        val mid = height / 2
        for (side in intArrayOf(-1, 1)) {
            val x = cx + side * span * 2 / 5
            for (i in -8..8) {
                val y = mid + i * span / 18
                val len = if (i % 4 == 0) 6 else 2
                g.fill(x - len / 2, y, x + len / 2, y + 1, (if (i == 0) theme().accent else theme().border))
            }
        }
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
        g.centeredText(font, minecraft.gameProfile.name(), cx, height - 17, theme().text)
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
