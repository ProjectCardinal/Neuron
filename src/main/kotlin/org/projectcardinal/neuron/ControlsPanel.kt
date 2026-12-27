package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.KeyMapping
import net.minecraft.client.OptionInstance
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.joml.Matrix3x2f
import org.joml.Vector2f
import org.projectcardinal.neuron.ThemePreference.Companion.theme

/** Rebinds the actual Minecraft mappings, including those registered by other mods. */
class ControlsPanel(private val parent: Screen) : DeckScreen("CONTROLS") {
    private val buttons: MutableList<Button> = ArrayList<Button>()
    private lateinit var bindings: Array<KeyMapping>
    private var editing: KeyMapping? = null
    private var page = 0
    private var left = 0
    private var top = 0
    private var panelWidth = 0
    private var behavior = false

    protected override fun init() {
        bindings = minecraft.options.keyMappings.clone()
        bindings.sort()
        buttons.clear()
        panelWidth = (width * 42 / 100).coerceIn(142, 240)
        left = width - panelWidth - 12
        top = (height - 196) / 2 + 12
        val half = (panelWidth - 4) / 2
        button("Bindings", left, top, half, !behavior, { mode(false) })
        button("Behavior", left + half + 4, top, half, behavior, { mode(true) })
        if (behavior) {
            val o = minecraft.options
            val options = ArrayList<OptionInstance<*>>(listOf(
                o.toggleCrouch(),
                o.toggleSprint(),
                o.toggleAttack(),
                o.toggleUse(),
                o.autoJump(),
                o.sprintWindow(),
                o.quitShortcuts(),
                o.operatorItemsTab()
            ))
            if (net.minecraft.util.Util.getPlatform() == net.minecraft.util.Util.OS.OSX) options.add(o.ctrlClickEmulatesRightClick())
            for (i in 0 until PAGE) {
                if (first() + i >= options.size) break
                addRenderableWidget(options[first() + i].createButton(o, left, row(i), panelWidth))
            }
            navigation(options.size)
        } else {
            for (i in 0 until PAGE) {
                if (first() + i >= bindings.size) break
                val key = bindings[first() + i]
                val name = Component.translatable(key.name).string
                val value = key.translatedKeyMessage.string
                val conflict = !key.isUnbound && bindings.any { it !== key && it.same(key) }
                val suffix = font.plainSubstrByWidth(value, panelWidth / 3)
                val label = font.plainSubstrByWidth(name, panelWidth - font.width(suffix) - 39) + "  " + suffix
                val bind = button(
                    (if (key === editing) "Press a key..." else label),
                    left,
                    row(i),
                    panelWidth - 24,
                    key === editing,
                    {
                        editing = key
                        rebuildWidgets()
                    }
                )
                bind.setTooltip(Tooltip.create(Component.literal(name + "  " + value + (if (conflict) " (shared binding)" else ""))))
                buttons.add(bind)
                button("R", left + panelWidth - 20, row(i), 20, false, { bind(key, key.getDefaultKey()) }).setTooltip(Tooltip.create(Component.literal("Restore default")))
            }
            navigation(bindings.size)
        }
    }

    private fun first(): Int = page * PAGE

    private fun row(i: Int): Int = top + 24 + i * 24

    private fun mode(next: Boolean) {
        behavior = next
        page = 0
        rebuildWidgets()
    }

    private fun navigation(count: Int) {
        button("<", left, row(PAGE), 22, false, { turn(-1) }).active = page > 0
        button("Back", left + 26, row(PAGE), panelWidth - 52, false, this::onClose)
        button(">", left + panelWidth - 22, row(PAGE), 22, false, { turn(1) }).active = first() + PAGE < count
        pages = (count + PAGE - 1) / PAGE
    }

    private var pages = 0

    private fun turn(direction: Int) {
        if (page + direction < 0 || page + direction >= pages) return
        page += direction
        rebuildWidgets()
    }

    override fun mouseScrolled(x: Double, y: Double, horizontal: Double, vertical: Double): Boolean {
        if (editing == null && vertical != 0.0) turn(if (vertical > 0) -1 else 1)
        return true
    }

    override fun mouseClicked(event: MouseButtonEvent, twice: Boolean): Boolean {
        val binding = editing ?: return super.mouseClicked(event, twice)
        bind(binding, InputConstants.Type.MOUSE.getOrCreate(event.button()))
        return true
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        val binding = editing ?: return super.keyPressed(event)
        if (event.isEscape()) {
            editing = null
            rebuildWidgets()
        } else if (event.input() == InputConstants.KEY_BACKSPACE) bind(binding, InputConstants.UNKNOWN) else {
            val key = InputConstants.getKey(event)
            if (key != InputConstants.UNKNOWN) bind(binding, key)
        }
        return true
    }

    private fun bind(key: KeyMapping, value: InputConstants.Key) {
        key.setKey(value)
        KeyMapping.resetMapping()
        editing = null
        minecraft.options.save()
        rebuildWidgets()
    }

    override fun removed() {
        minecraft.options.save()
    }

    override fun onClose() {
        minecraft.gui.setScreen(parent)
    }

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        super.extractRenderState(g)
        val cx = left / 2
        val cy = height / 2 + 4
        var selected = -1
        for (i in 0 until buttons.size) {
            val button = buttons[i]
            if ((if (editing != null) bindings[first() + i] === editing else button.isHovered || (button.isFocused && minecraft.lastInputType.isKeyboard))) {
                selected = i
                break
            }
        }
        val key = (if (selected < 0) null else bindings[first() + selected])
        val code = (if (key == null) "" else key.saveString())
        val label = (if (key == null) "INPUT LAYOUT" else Component.translatable(key.name).string)
        g.centeredText(font, font.plainSubstrByWidth(label, left - 12), cx, top + 5, theme().text)
        g.centeredText(font, "${page + 1} / $pages", width - 33, 12, theme().accent)
        val scale = Math.min((left - 14) / 222f, (height - 112) / 114f)
        val plane = Matrix3x2f().translate(cx.toFloat(), cy.toFloat()).scale(scale).mul(Matrix3x2f(1f, -0.12f, 0.35f, 0.86f, 0f, 0f)).translate(-94f, -44f)
        g.pose().pushMatrix().mul(plane)
        for (i in 8 downTo 0 + 1 step 2) g.outline(-3, i - 4, 195, 97, Theme.alpha(theme().glow, 0x55))
        g.fill(-3, -4, 192, 93, Theme.alpha(theme().hover, 0xbb))
        g.outline(-3, -4, 195, 97, theme().accent)
        val point = Vector2f(94f, 44f)
        for (r in 0 until ROWS.size) {
            for (i in 0 until ROWS[r].length) {
                val letter = ROWS[r][i]
                cap(
                    g,
                    3 + 4 * r + i * 14,
                    2 + 17 * r,
                    13,
                    letter.toString(),
                    (code == "key.keyboard." + Character.toLowerCase(letter)),
                    point
                )
            }
        }
        cap(g, 3, 70, 28, "CTRL", (code == "key.keyboard.left.control"), point)
        cap(g, 33, 70, 72, "SPACE", (code == "key.keyboard.space"), point)
        cap(g, 107, 70, 38, "SHIFT", (code == "key.keyboard.left.shift"), point)
        cap(g, 155, 21, 14, "L", (code == "key.mouse.left"), point)
        cap(g, 171, 21, 14, "R", (code == "key.mouse.right"), point)
        cap(g, 155, 38, 30, "M", (code == "key.mouse.middle"), point)
        g.outline(155, 54, 30, 14, theme().glow)
        g.pose().popMatrix()
        if (selected >= 0) {
            plane.transformPosition(point)
            PlayerRig.segment(g, Math.round(point.x), Math.round(point.y), left, row(selected) + 10)
        }
        g.centeredText(font, if (editing == null) "Scroll to browse" else "Esc cancels", cx, row(PAGE) - 7, theme().accent)
        g.centeredText(
            font,
            (if (editing == null) "R resets a binding" else "Backspace unbinds"),
            cx,
            row(PAGE) + 7,
            theme().muted
        )
    }

    private fun cap(
        g: GuiGraphicsExtractor,
        x: Int,
        y: Int,
        w: Int,
        label: String,
        hot: Boolean,
        point: Vector2f
    ) {
        g.fill(x, y + 2, x + w, y + 17, theme().border)
        g.fill(x, y, x + w, y + 15, (if (hot) theme().accent else theme().panel))
        g.outline(x, y, w, 15, (if (hot) theme().text else theme().accent))
        g.text(font, label, x + (w - font.width(label)) / 2, y + 4, (if (hot) theme().top else theme().text), false)
        if (hot) point.set(x + w / 2f, (y + 7).toFloat())
    }

    companion object {
        private val ROWS: Array<String> = arrayOf("1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
        private val PAGE = 6
    }
}
