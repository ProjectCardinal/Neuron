package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractSliderButton
import net.minecraft.network.chat.Component
import org.projectcardinal.neuron.ThemePreference.Companion.theme

class PanelSlider(
    private val panel: RigScreen,
    row: Int,
    initial: Double,
    private val change: (Double) -> Unit,
    private val label: () -> String
) : AbstractSliderButton(panel.left, panel.row(row), panel.panelWidth, 20, Component.empty(), initial) {
    init {
        updateMessage()
    }

    protected override fun applyValue() {
        change(value)
    }

    protected override fun updateMessage() {
        setMessage(Component.literal(label()))
    }

    override fun extractWidgetRenderState(g: GuiGraphicsExtractor) {
        val hot = active && (isHovered || isFocused)
        val x = getX()
        val y = getY()
        val w = getWidth()
        g.fill(x, y, x + w, y + 20, (if (hot) theme().hover else theme().panel))
        g.outline(x, y, w, 20, (if (hot) theme().accent else theme().border))
        val end = x + 4 + (Math.round((w - 8) * value)).toInt()
        g.fill(x + 4, y + 16, x + w - 4, y + 17, theme().border)
        g.fill(x + 4, y + 16, end, y + 17, theme().accent)
        g.fill(end - 1, y + 14, end + 1, y + 19, theme().text)
        panel.drawLabel(g, getMessage().string, x, y + 4, w, (if (active) theme().text else theme().muted))
    }
}
