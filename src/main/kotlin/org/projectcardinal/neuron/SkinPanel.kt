package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.entity.player.PlayerModelPart
import org.projectcardinal.neuron.PlayerRig.Target
import org.projectcardinal.neuron.ThemePreference.Companion.theme

class SkinPanel(parent: Screen) : RigScreen(parent, "SKIN") {
    private val preview: SkinRotation = SkinRotation()
    private var turning = false
    private lateinit var mainHand: Button

    override fun controls() {
        val o = minecraft.options
        turning = false
        var i = 0
        for (part in PlayerModelPart.entries) {
            val target = when (part) {
                PlayerModelPart.CAPE -> Target.BACK
                PlayerModelPart.HAT -> Target.HEAD
                PlayerModelPart.JACKET -> Target.CHEST
                PlayerModelPart.LEFT_SLEEVE -> Target.LEFT_ARM
                PlayerModelPart.RIGHT_SLEEVE -> Target.ARM
                PlayerModelPart.LEFT_PANTS_LEG -> Target.LEG
                PlayerModelPart.RIGHT_PANTS_LEG -> Target.RIGHT_LEG
            }
            link(
                addRenderableWidget(object : Button(
                    left,
                    row(i++),
                    panelWidth,
                    step - 3,
                    label(part),
                    { b ->
                        o.setModelPart(part, !o.isModelPartEnabled(part))
                        b.setMessage(label(part))
                    },
                    { text -> text.get() }
                ) {
                    protected override fun extractContents(g: GuiGraphicsExtractor) {
                        val enabled = o.isModelPartEnabled(part)
                        val hot = isHovered || (isFocused && minecraft.lastInputType.isKeyboard)
                        val x = getX()
                        val y = getY()
                        val w = getWidth()
                        val h = getHeight()
                        val mid = y + h / 2
                        g.fill(x, y, x + w, y + h, (if (hot) theme().hover else theme().panel))
                        g.outline(x, y, w, h, (if (hot) theme().accent else theme().border))
                        g.fill(x, y + 4, x + 2, y + h - 4, (if (enabled) theme().accent else theme().muted))
                        drawLabel(g, part.getName().string, x + 3, mid - 4, w - 58, theme().text)
                        g.text(
                            font,
                            (if (enabled) "ON" else "OFF"),
                            x + w - 48,
                            mid - 4,
                            (if (enabled) theme().accent else theme().muted),
                            false
                        )
                        val sx = x + w - 26
                        g.fill(sx, mid - 4, sx + 18, mid + 4, (if (enabled) theme().glow else theme().border))
                        val knob = sx + (if (enabled) 11 else 1)
                        g.fill(knob, mid - 3, knob + 6, mid + 3, (if (enabled) theme().text else theme().muted))
                    }
                }),
                target
            )
        }
        val w = panelWidth - 46
        mainHand = button(
            handLabel(),
            left,
            row(7),
            w,
            false,
            {
                o.mainHand().set((if (o.mainHand().get() == HumanoidArm.LEFT) HumanoidArm.RIGHT else HumanoidArm.LEFT))
                updateHand()
            }
        )
        updateHand()
        button("Back", left + w + 4, row(7), 42, false, this::onClose)
        button("<", cx - 56, row(7), 24, false, { preview.turn(-45f) })
        button("Front", cx - 28, row(7), 56, false, { preview.set(0f) })
        button(">", cx + 32, row(7), 24, false, { preview.turn(45f) })
    }

    private fun updateHand() {
        mainHand.setMessage(Component.literal(handLabel()))
        link(
            mainHand,
            (if (minecraft.options.mainHand().get() == HumanoidArm.RIGHT) Target.HAND else Target.LEFT_ARM)
        )
    }

    private fun label(part: PlayerModelPart): Component = part.getName().copy().append((if (minecraft.options.isModelPartEnabled(part)) " ON" else " OFF"))

    private fun handLabel(): String = "Main hand  " + ((if (minecraft.options.mainHand().get() == HumanoidArm.RIGHT) "Right" else "Left"))

    override fun rotation(target: Target?, reducedMotion: Boolean): Float = preview.sample(if (turning) null else target, System.nanoTime(), reducedMotion)

    override fun previewHeight(): Int = Math.min(super.previewHeight(), row(7) - 52)

    override fun previewTop(): Int = (row(7) + 40 - span) / 2

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        super.extractRenderState(g)
        g.centeredText(font, (if (rig.hasCape()) "Drag to rotate" else "Drag to rotate  /  No cape"), cx, 34, theme().muted)
    }

    override fun mouseClicked(event: MouseButtonEvent, twice: Boolean): Boolean {
        if (event.isLeftMouse() && event.x() < left && event.y() >= 40 && event.y() < row(7)) {
            preview.stop()
            turning = true
            return true
        }
        return super.mouseClicked(event, twice)
    }

    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        if (!turning) return super.mouseDragged(event, dx, dy)
        preview.turn(((dx * 360 / span)).toFloat())
        return true
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        turning = false
        return super.mouseReleased(event)
    }

    override fun removed() {
        minecraft.options.save()
    }
}
