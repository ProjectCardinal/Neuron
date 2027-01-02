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
                        val c=theme()
                        if(hot) surface(g,x,y,w,h,c.hover)
                        else g.fill(x+6,y+h,x+w-6,y+h+1,Theme.alpha(c.border,118))
                        val name=font.plainSubstrByWidth(part.getName().string,w-42)
                        g.text(font,name,x+9,mid-4,if(hot) c.accent else c.text,false)
                        val sx=x+w-29
                        surface(g,sx,mid-5,20,10,if(enabled) c.accent else c.border)
                        val knob=sx+if(enabled) 11 else 2
                        surface(g,knob,mid-3,7,6,if(enabled) c.top else c.text)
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
        val hint=if(rig.hasCape()) "Drag to rotate" else "Drag to rotate  /  No cape"
        g.pose().pushMatrix().translate(cx.toFloat(),35f).scale(.8f)
        g.text(font,hint,-font.width(hint)/2,0,theme().muted,false)
        g.pose().popMatrix()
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
        preview.turn(((dx * 360 / span * PlayOptions.previewGain / 100)).toFloat())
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
