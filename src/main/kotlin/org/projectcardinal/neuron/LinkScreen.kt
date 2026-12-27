package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component
import org.projectcardinal.neuron.ThemePreference.Companion.theme

class LinkScreen : Screen(Component.literal("Neuron")) {
    private var start = 0L

    protected override fun init() {
        if (minecraft.options.screenEffectScale().get() == 0.0) linked = true
        if (!linked || ThemePreference.CLIENT.needsChoice()) return
        val y = height / 2 + 24
        addRenderableWidget(action(y, "Cartridges", { button -> minecraft.gui.setScreen(ServersScreen()) })).active = minecraft.allowsMultiplayer()
        addRenderableWidget(action(y + 28, "Settings", { button -> minecraft.gui.setScreen(SettingsScreen(this)) }))
    }

    private fun action(y: Int, label: String, press: Button.OnPress): Button = object : Button(width / 2 - 84, y, 168, 22, Component.literal(label), press, { labelText -> labelText.get() }) {
        protected override fun extractContents(g: GuiGraphicsExtractor) {
            val hot = active && (isHovered || isFocused)
            val x = getX()
            val y = getY()
            g.fill(x, y, x + getWidth(), y + getHeight(), (if (hot) theme().light else theme().panel))
            g.outline(x, y, getWidth(), getHeight(), (if (hot) theme().text else theme().border))
            g.fill(x, y + 5, x + 2, y + 17, (if (active) theme().accent else theme().muted))
            val ink = (if (!active) theme().muted else (if (hot) theme().top else theme().light))
            g.text(font, label, x + 13, y + 7, ink, false)
            g.text(font, ">", x + getWidth() - 16, y + 7, ink, false)
        }
    }

    override fun shouldCloseOnEsc(): Boolean = false

    override fun keyPressed(event: KeyEvent): Boolean {
        if (!linked && (event.isEscape() || event.isSelection() || event.isConfirmation())) {
            finish()
            return true
        }
        return super.keyPressed(event)
    }

    private fun finish() {
        linked = true
        if (ThemePreference.CLIENT.needsChoice()) {
            minecraft.gui.setScreen(ThemeScreen(null))
        } else {
            rebuildWidgets()
        }
    }

    override fun tick() {
        if (minecraft.gui.overlay() != null) return
        if (linked) {
            if (ThemePreference.CLIENT.needsChoice()) minecraft.gui.setScreen(ThemeScreen(null))
            return
        }
        if (start == 0L) start = System.nanoTime()
        if (elapsed() >= LinkFlight.DURATION) finish()
    }

    private fun elapsed(): Double {
        if (linked) return LinkFlight.DURATION
        return (if (start == 0L) 0.0 else (System.nanoTime() - start) / 1_000_000_000.0)
    }

    override fun extractBackground(g: GuiGraphicsExtractor) {
        g.fillGradient(0, 0, width, height, theme().top, theme().bottom)
        for (i in 0 until 84) {
            val x = (i * 197 + 23) % width
            val y = (i * i * 31 + i * 17) % height
            g.fill(x, y, x + 1, y + 1, Theme.alpha(theme().accent, 0x44))
        }
        if (linked) {
            g.text(font, "PROJECTCARDINAL", 14, 14, theme().muted, false)
            g.text(font, "26.4", width - 14 - font.width("26.4"), 14, theme().muted, false)
        }
    }

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        val cx = width / 2
        val cy = height / 2
        val time = elapsed()
        if (!linked) {
            LinkFlight.draw(g, font, width, height, time)
            if (time < LinkFlight.COMPASS_START) {
                g.centeredText(font, "Space to skip", cx, height - 21, theme().muted)
                return
            }
        }
        val t = LinkFlight.smooth(LinkFlight.COMPASS_START, LinkFlight.DURATION, time)
        val settle = 1 - t
        val center = cy - ((57 * t)).toInt()
        // Three broken orbits converge into a stationary compass.
        for (ring in 0 until 3) {
            val count = 32 + 16 * ring
            val radius = 16 + 6 * ring + settle * (height * 0.27 + 12 * ring)
            for (i in 0 until count) {
                if (i % (count / 4) == 0) continue
                val a = 2 * Math.PI * (i / count.toDouble() + (if (ring == 1) -1 else 1) * settle)
                val x = cx + (Math.round(radius * Math.cos(a))).toInt()
                val y = center + (Math.round(radius * Math.sin(a))).toInt()
                val size = if (ring == 1) 2 else 1
                g.fill(
                    x,
                    y,
                    x + size,
                    y + size,
                    (if (i < count * t) ((if (ring == 1) theme().accent else theme().muted)) else theme().border)
                )
            }
        }
        for (i in -11..11) {
            val span = (11 - Math.abs(i)) / 3
            g.fill(cx - span, center + i, cx + span + 1, center + i + 1, (if (i < 0) theme().light else theme().accent))
        }
        g.fill(cx - 9, center, cx + 10, center + 1, theme().light)
        if (t > 0.83) {
            val alpha = (((255 * LinkFlight.smooth(0.83, 1.0, t))).toInt() shl 24)
            g.pose().pushMatrix().translate(cx.toFloat(), (cy - 18).toFloat()).scale(2f)
            g.centeredText(font, "N E U R O N", 0, 0, (alpha or ((theme().light and 0xffffff))))
            g.pose().popMatrix()
            g.centeredText(
                font,
                (if (minecraft.allowsMultiplayer()) "LINK READY" else "Cartridges unavailable"),
                cx,
                cy + 6,
                (alpha or ((theme().accent and 0xffffff)))
            )
        }
        super.extractRenderState(g)
    }

    companion object {
        private var linked = false
    }
}
