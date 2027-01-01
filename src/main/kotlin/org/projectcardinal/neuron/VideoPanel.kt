package org.projectcardinal.neuron

import java.time.Duration
import net.caffeinemc.mods.sodium.client.config.ConfigManager
import net.caffeinemc.mods.sodium.client.config.structure.*
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.projectcardinal.neuron.PlayerRig.Target
import org.projectcardinal.neuron.ThemePreference.Companion.theme

/** Loaded only from Sodium's screen factory. Sodium owns validation, storage and renderer updates. */
class VideoPanel(parent: Screen, initial: OptionPage?) : RigScreen(parent, "VIDEO") {
    private val config: Config = ConfigManager.CONFIG
    private val providers = config.modOptions.filter { it.pages().isNotEmpty() }
    private var provider = 0
    private var page = 0
    private var offset = 0
    private lateinit var undo: Button
    private lateinit var apply: Button

    init {
        if (initial != null) {
            for (i in providers.indices) {
                val index = providers[i].pages().indexOf(initial)
                if (index >= 0) {
                    provider = i
                    page = index
                    break
                }
            }
        }
    }

    override fun controls() {
        config.invalidateGlobalRebuildDependents()
        val mod = providers[provider]
        val category = mod.pages()[page]
        val half = panelWidth / 2 - 2
        selector(
            0,
            mod.name(),
            providers.size,
            { dir ->
                provider = Math.floorMod(provider + dir, providers.size)
                page = 0
            }
        )
        selector(
            1,
            category.name().string,
            mod.pages().size,
            { dir -> page = Math.floorMod(page + dir, mod.pages().size) }
        )
        if (category is ExternalPage) {
            button("Open", left, row(2), panelWidth, true, { category.currentScreenConsumer().accept(this) })
        } else {
            val options = category.groups().flatMap { it.options() }
            for (i in 0 until 4) {
                if (offset + i >= options.size) break
                addOption(options[offset + i], i + 2)
            }
            if (options.size > 4) {
                button("< Prev", left, row(6), half, false, { turn(-1) }).active = offset > 0
                button("Next >", left + panelWidth - half, row(6), half, false, { turn(1) }).active = offset + 4 < options.size
            }
        }
        val third = (panelWidth - 8) / 3
        button("Back", left, row(7), third, false, this::onClose)
        undo = button(
            "Undo",
            left + third + 4,
            row(7),
            third,
            false,
            {
                config.resetAllOptionsFromBindings()
                rebuildWidgets()
            }
        )
        apply = button(
            "Apply",
            left + 2 * third + 8,
            row(7),
            panelWidth - 2 * third - 8,
            true,
            {
                config.applyAllOptions()
                rebuildWidgets()
            }
        )
        updateActions()
    }

    private fun selector(index: Int, label: String, count: Int, change: (Int) -> Unit) {
        val y = row(index)
        button("<", left, y, 20, false, { select(change, -1) }).active = count > 1
        button(
            font.plainSubstrByWidth(label, panelWidth - 54),
            left + 24,
            y,
            panelWidth - 48,
            index == 0,
            { select(change, 1) }
        ).active = count > 1
        button(">", left + panelWidth - 20, y, 20, false, { select(change, 1) }).active = count > 1
    }

    private fun select(change: (Int) -> Unit, direction: Int) {
        change(direction)
        offset = 0
        rebuildWidgets()
    }

    private fun turn(direction: Int) {
        offset += direction * 4
        rebuildWidgets()
    }

    private fun addOption(option: Option, row: Int) {
        val title = option.name.string
        val widget: AbstractWidget
        if (option is IntegerOption) {
            val range = option.steppedValidator
            val span = range.max() - range.min()
            val initial = (option.validatedValue - range.min()) / (Math.max(1, span)).toDouble()
            widget = addRenderableWidget(PanelSlider(
                this,
                row,
                initial,
                { v -> option.modifyValue(range.min() + (Math.round(v * span / range.step())).toInt() * range.step()) },
                { title + "  " + option.formatValue(option.validatedValue.toInt()).string }
            ))
        } else {
            widget = addRenderableWidget(object : Button(
                left,
                row(row),
                panelWidth,
                20,
                Component.literal(title),
                { b -> cycle(option) },
                { text -> text.get() }
            ) {
                protected override fun extractContents(g: GuiGraphicsExtractor) {
                    val hot = active && (isHovered || isFocused)
                    val x = getX()
                    val y = getY()
                    if(hot) surface(g,x,y,panelWidth,20,theme().hover)
                    else g.fill(x+6,y+20,x+panelWidth-6,y+21,Theme.alpha(theme().border,116))
                    drawLabel(g, title + "  " + value(option), x, y + 6, panelWidth, (if (active) theme().text else theme().muted))
                }
            })
        }
        link(widget, Target.EYE)
        widget.active = option.isEnabled()
        val impact = when {
            title.contains("distance",true) -> "Longer range raises CPU and memory use."
            title.contains("shadow",true) || title.contains("quality",true) -> "Higher detail increases GPU work."
            title.contains("thread",true) -> "More workers use more CPU and memory."
            title.contains("resolution",true) || title.contains("frame",true) -> "Higher targets demand more GPU time."
            title.contains("cloud",true) || title.contains("particle",true) -> "More effects increase GPU work."
            else -> ""
        }
        widget.setTooltip(Tooltip.create(if(impact.isEmpty()) option.tooltip else option.tooltip.copy().append("\n"+impact)))
        widget.setTooltipDelay(Duration.ofMillis(650L))
    }

    private fun cycle(option: Option) {
        if (option is ExternalButtonOption) {
            option.currentScreenConsumer.accept(this)
            return
        }
        if (option is BooleanOption) option.modifyValue(!option.validatedValue)
        if (option is EnumOption<*>) nextAllowed(option)
        rebuildWidgets()
    }

    private fun updateActions() {
        val changed = config.anyOptionChanged()
        undo.active = changed
        apply.active = changed
    }

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        updateActions()
        super.extractRenderState(g)
    }

    override fun onClose() {
        config.resetAllOptionsFromBindings()
        super.onClose()
    }

    companion object {
        private fun value(option: Option): String {
            if (option is BooleanOption) return if (option.validatedValue) "ON" else "OFF"
            if (option is EnumOption<*>) return enumName(option)
            return ">"
        }

        private fun <E: Enum<E>> enumName(option: EnumOption<E>): String = option.getElementName(option.validatedValue).string

        private fun <E: Enum<E>> nextAllowed(option: EnumOption<E>) {
            val values = option.enumClass.getEnumConstants()
            val current = option.validatedValue.ordinal
            for (i in 1..values.size) {
                val next = values[(current + i) % values.size]
                if (option.isValueAllowed(next)) {
                    option.modifyValue(next)
                    return
                }
            }
        }
    }
}
