package org.projectcardinal.neuron

import java.nio.file.Path
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

abstract class DeckScreen(title: String) : Screen(Component.literal(title)) {
    open fun palette(): Theme = ThemePreference.theme()

    fun button(label: String, x: Int, y: Int, w: Int, primary: Boolean, action: () -> Unit): Button =
        addRenderableWidget(object : Button(x, y, w, 20, Component.literal(label), { action() }, { it.get() }) {
            protected override fun extractContents(g: GuiGraphicsExtractor) {
                val colors = palette()
                val hot = active && (isHovered || isFocused)
                val bg = when {
                    !active -> colors.bottom
                    hot -> colors.text
                    primary -> colors.accent
                    else -> colors.panel
                }
                val ink = when {
                    !active -> colors.muted
                    hot || primary -> colors.top
                    else -> colors.text
                }
                g.fill(x, y, x + w, y + 20, bg)
                g.outline(x, y, w, 20, if (hot || primary) colors.text else colors.border)
                g.text(font, getMessage(), x + (w - font.width(getMessage())) / 2, y + 6, ink, false)
            }
        })

    override fun extractBackground(g: GuiGraphicsExtractor) {
        val colors = palette()
        g.fillGradient(0, 0, width, height, colors.top, colors.bottom)
        g.fill(15, 28, width - 15, 29, colors.border)
        for (i in 0 until 3) g.fill(16 + 4 * i, 12, 18 + 4 * i, 20, colors.accent)
        g.text(font, title, 33, 12, colors.text, false)
    }

    companion object {
        @JvmField val FILE: Path = FabricLoader.getInstance().getConfigDir().resolve("neuron-servers.txt")
        @JvmField val ERROR: Int = 0xffffb194.toInt()
    }
}
