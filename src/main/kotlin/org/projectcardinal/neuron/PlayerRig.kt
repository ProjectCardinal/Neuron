package org.projectcardinal.neuron

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.player.PlayerModelType
import org.projectcardinal.neuron.ThemePreference.Companion.theme

/** Profile preview and attachment points in Minecraft skin pixels, measured from the feet. */
class PlayerRig(
    private val client: Minecraft,
    private val cx: Int,
    private val top: Int,
    private val height: Int
) {
    enum class Target(val x: Int, val y: Int, val z: Int) {
        EYE(2, 27, 4),
        EAR(-4, 27, 0),
        MOUTH(0, 25, 4),
        HEAD(0, 31, 3),
        ARM(-6, 17, 2),
        HAND(-6, 13, 2),
        CHEST(0, 20, 2),
        LEG(2, 7, 2),
        LEFT_ARM(6, 17, 2),
        RIGHT_LEG(-2, 7, 2),
        BACK(0, 17, -3)
    }

    private val skin = client.skinManager.createLookup(client.gameProfile, true)
    private val slim = PreviewModel(client.entityModels, true)
    private val wide = PreviewModel(client.entityModels, false)
    private val scale = height * 0.95f / 34
    private var rotation = 0f
    private lateinit var frame: PreviewMotion.Frame

    fun hasCape(): Boolean = skin.get().cape() != null

    fun draw(g: GuiGraphicsExtractor, time: Double, frame: PreviewMotion.Frame, rotation: Float) {
        this.frame = frame
        this.rotation = rotation
        val ground = top + height - Math.round(2 * scale)
        val r = Math.round(13 * scale)
        light(g, HALO, cx, top + height / 2, height, height + 30, Theme.alpha(theme().glow, 0x48))
        light(g, HALO, cx, ground, 3 * r, r, Theme.alpha(theme().accent, 0x99))
        light(g, ORBIT, cx, ground, 2 * r, r / 2, theme().accent)
        light(g, ORBIT, cx, ground, 2 * r - 14, r / 2 - 4, Theme.alpha(theme().accent, 0x99))
        for (i in 0 until 64) {
            val a = 2 * Math.PI * i / 64 + time * 0.18
            val x = cx + (Math.round(Math.cos(a) * (r + 4))).toInt()
            val y = ground + (Math.round(Math.sin(a) * (r / 4 + 2))).toInt()
            g.fill(
                x,
                y,
                x + (if (i % 8 == 0) 3 else 1),
                y + 1,
                (if (i % 8 == 0) theme().light else Theme.alpha(theme().accent, 0x88))
            )
        }
        val profile = skin.get()
        val model = (if (profile.model() == PlayerModelType.SLIM) slim else wide)
        model.update(client.options, profile, frame)
        g.skin(
            model,
            profile.body().texturePath(),
            16 * scale,
            PITCH,
            rotation,
            -1.0625f,
            cx - height / 2,
            top,
            cx + height / 2,
            top + height
        )
    }

    fun link(g: GuiGraphicsExtractor, target: Target, edge: Int, row: Int, time: Double) {
        val yaw = Math.toRadians(rotation.toDouble())
        val pitch = Math.toRadians(-PITCH.toDouble())
        var lateral = target.x.toDouble()
        if (Math.abs(lateral) == 6.0 && skin.get().model() == PlayerModelType.SLIM) {
            lateral -= Math.signum(lateral) * 0.5 * (1 - frame.bones)
        }
        lateral -= frame.x
        val unit = scale * frame.zoom
        val depth = target.z * Math.cos(yaw) - lateral * Math.sin(yaw)
        val x = cx + (Math.round(unit * (lateral * Math.cos(yaw) + target.z * Math.sin(yaw)))).toInt()
        val y = top + height / 2 + (Math.round(unit * ((frame.y - target.y) * Math.cos(pitch) + depth * Math.sin(pitch)))).toInt()
        if (y < top || y > top + height || Math.abs(x - cx) > height / 2) return
        val elbow = x + Math.max(8, (edge - x) / 3)
        val bend = (if (target == Target.EAR) y + Math.round(3.5f * scale) else y)
        segment(g, x, y, elbow, bend)
        segment(g, elbow, bend, edge - 11, row)
        segment(g, edge - 11, row, edge, row)
        light(g, HALO, x, y, 26, 26, Theme.alpha(theme().glow, 0xdf))
        val radius = 4 + (Math.round(Math.sin(time * 4))).toInt()
        g.pose().pushMatrix().translate(x.toFloat(), y.toFloat()).rotate(((Math.PI / 4)).toFloat())
        g.outline(-radius, -radius, radius * 2, radius * 2, theme().accent)
        g.pose().popMatrix()
        g.fill(x - 1, y - 1, x + 1, y + 1, 0xffffffff.toInt())
        g.fill(edge - 3, row - 2, edge + 1, row + 2, theme().light)
    }

    companion object {
        private val HALO: Identifier = Identifier.fromNamespaceAndPath("neuron", "textures/gui/halo.png")
        private val ORBIT: Identifier = Identifier.fromNamespaceAndPath("neuron", "textures/gui/orbit.png")
        @JvmField val YAW = 34f
        private val PITCH = -15f

        @JvmStatic
        fun segment(g: GuiGraphicsExtractor, x: Int, y: Int, endX: Int, endY: Int) {
            val dx = endX - x
            val dy = endY - y
            val length = (Math.ceil(Math.hypot(dx.toDouble(), dy.toDouble()))).toInt()
            g.pose().pushMatrix().translate(x.toFloat(), y.toFloat()).rotate((Math.atan2(dy.toDouble(), dx.toDouble())).toFloat())
            g.fill(0, -3, length, 3, Theme.alpha(theme().glow, 0x15))
            g.fill(0, -2, length, 2, Theme.alpha(theme().glow, 0x44))
            g.fill(0, -1, length, 1, theme().glow)
            g.fill(0, -1, length, 0, theme().light)
            g.pose().popMatrix()
        }

        private fun light(g: GuiGraphicsExtractor, id: Identifier, x: Int, y: Int, w: Int, h: Int, color: Int) {
            g.blit(GuiPipeline.TEXTURED, id, x - w / 2, y - h / 2, 0f, 0f, w, h, w, h, color)
        }
    }
}
