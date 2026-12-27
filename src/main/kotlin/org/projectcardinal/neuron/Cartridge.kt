package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.resources.Identifier
import org.joml.Matrix3x2f
import org.projectcardinal.neuron.ThemePreference.Companion.theme

/** Orthographic projection of a double-sided cartridge, rotating about its vertical axis. */
object Cartridge {
    private val HALO: Identifier = Identifier.fromNamespaceAndPath("neuron", "textures/gui/halo.png")
    private val ORBIT: Identifier = Identifier.fromNamespaceAndPath("neuron", "textures/gui/orbit.png")
    private val ACCENTS: IntArray = intArrayOf(0xff4aeaf3.toInt(), 0xffbf98ff.toInt(), 0xffffae57.toInt(), 0xff7ff0ac.toInt(), 0xffff7d98.toInt())
    private val PCO: Array<String> = arrayOf(
        "11110 01111 01110",
        "10001 10000 10001",
        "10001 10000 10001",
        "11110 10000 10001",
        "10000 10000 10001",
        "10000 10000 10001",
        "10000 01111 01110"
    )
    private val TILT = 0.39f
    private val DOWN: Float = (Math.sqrt((1 - TILT * TILT).toDouble())).toFloat()

    @JvmStatic
    fun draw(
        g: GuiGraphicsExtractor,
        x: Float,
        y: Float,
        scale: Float,
        yaw: Double,
        index: Int,
        focus: Float,
        artwork: Identifier? = null
    ) {
        val colors = ThemePreference.theme()
        val accent = (if (colors == Theme.NEURON) ACCENTS[index % ACCENTS.size] else when (index % 3) {
            0 -> colors.accent
            1 -> colors.light
            else -> colors.secondary
        })
        g.pose().pushMatrix().translate(x, y).scale(scale)
        light(g, HALO, 0, 0, 188, 160, accent, 0.08f + 0.16f * focus)
        light(g, HALO, 0, 54, 148, 26, accent, 0.24f + 0.26f * focus)
        light(g, ORBIT, 0, 54, 120, 18, accent, 0.25f + 0.57f * focus)
        // Project local X, Y and Z onto the GUI. Draw just the three camera-facing planes.
        val c = Math.cos(yaw).toFloat()
        // Project local X, Y and Z onto the GUI. Draw just the three camera-facing planes.
        val s = Math.sin(yaw).toFloat()
        val front = Math.copySign(1f, c)
        val side = Math.copySign(1f, -s)
        if (Math.abs(s) > 0.001) {
            g.pose().pushMatrix().mul(Matrix3x2f(-side * s, -side * c * TILT, 0f, DOWN, 44 * side * c, -44 * side * s * TILT)).translate(-8f, -45f)
            edge(g, accent)
            g.pose().popMatrix()
        }
        g.pose().pushMatrix().mul(Matrix3x2f(c, -s * TILT, s, c * TILT, 0f, -45 * DOWN)).translate(-44f, -8f)
        top(g, accent)
        g.pose().popMatrix()
        if (Math.abs(c) > 0.001) {
            g.pose().pushMatrix().mul(Matrix3x2f(front * c, -front * s * TILT, 0f, DOWN, 8 * front * s, 8 * front * c * TILT)).translate(-44f, -45f)
            face(g, accent, c < 0)
            if (artwork != null && c > 0) {
                g.fill(10,20,78,70,colors.top)
                g.blit(GuiPipeline.TEXTURED,artwork,19,20,0f,0f,50,50,50,50)
                g.fill(10,20,13,70,accent)
                g.fill(75,20,78,70,accent)
            }
            val shade = ((92 * (1 - focus) + 65 * (1 - Math.abs(c)))).toInt()
            g.fill(0, 0, 88, 90, Theme.alpha(colors.top, shade))
            g.pose().popMatrix()
        }
        g.pose().popMatrix()
    }

    private fun light(
        g: GuiGraphicsExtractor,
        id: Identifier,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        rgb: Int,
        opacity: Float
    ) {
        val tint = (((rgb and 0xffffff)) or ((((opacity * 255)).toInt() shl 24)))
        g.blit(GuiPipeline.TEXTURED, id, x - w / 2, y - h / 2, 0f, 0f, w, h, w, h, tint)
    }

    private fun top(g: GuiGraphicsExtractor, accent: Int) {
        g.fill(0, 0, 88, 16, theme().metal(0xff667f91.toInt()))
        g.fill(1, 1, 87, 15, theme().metal(0xff45576a.toInt()))
        g.fill(0, 7, 88, 9, theme().metal(0xff19293c.toInt()))
        g.fill(20, 3, 68, 13, theme().metal(0xff172536.toInt()))
        g.fill(22, 5, 66, 11, accent)
        for (i in 3 until 17 step 4) {
            g.fill(i, 2, i + 2, 14, theme().metal(0xff243245.toInt()))
            g.fill(86 - i, 2, 88 - i, 14, theme().metal(0xff243245.toInt()))
        }
    }

    private fun edge(g: GuiGraphicsExtractor, accent: Int) {
        g.fill(0, 0, 16, 90, theme().metal(0xff273849.toInt()))
        g.fill(2, 1, 14, 89, theme().metal(0xff1c293a.toInt()))
        g.fill(7, 0, 9, 90, theme().metal(0xff0a1221.toInt()))
        g.fill(3, 12, 13, 15, accent)
        for (y in 48 until 81 step 4) {
            g.fill(2, y, 14, y + 2, theme().metal(0xff0b1421.toInt()))
            g.fill(2, y + 2, 14, y + 3, theme().metal(0xff45576a.toInt()))
        }
    }

    private fun face(g: GuiGraphicsExtractor, accent: Int, reverse: Boolean) {
        g.fill(0, 0, 88, 90, theme().metal(0xff101928.toInt()))
        g.fill(0, 0, 87, 88, theme().metal(0xff657c8e.toInt()))
        g.fill(2, 2, 86, 87, theme().metal(0xff304156.toInt()))
        g.fill(4, 3, 84, 85, theme().metal(0xff263648.toInt()))
        for (y in 5 until 15 step 3) {
            g.fill(4, y, 84, y + 2, theme().metal(0xff111e30.toInt()))
            g.fill(4, y + 2, 84, y + 3, theme().metal(0xff526579.toInt()))
        }
        g.fill(28, 3, 60, 17, theme().metal(0xff263648.toInt()))
        for (i in 0 until 4) g.fill(37 + 2 * i, 7 + 2 * i, 51 - 2 * i, 9 + 2 * i, accent)
        g.fill(7, 18, 81, 74, theme().metal(0xff526579.toInt()))
        g.fill(7, 17, 81, 73, theme().metal(0xff0a1426.toInt()))
        g.fillGradient(10, 20, 78, 70, theme().metal(0xff101a36.toInt()), accent)
        // Stepped horizon and foil stripes behind the raised pixel lettering.
        for (i in 0 until 34) {
            val y = 61 - Math.max(0, Math.max(11 - Math.abs(i - 6) * 2, 14 - Math.abs(i - 26) * 2))
            g.fill(10 + 2 * i, y, 12 + 2 * i, 70, theme().metal(0xff122139.toInt()))
        }
        g.fill(10, 63, 78, 64, accent)
        g.fill(10, 66, 78, 67, accent)
        if (reverse) {
            g.fill(19, 52, 69, 66, theme().metal(0xffe8eff5.toInt()))
            for (i in 21 until 66 step 3) g.fill(i, 54, i + 1 + (i % 5) % 2, 64, theme().metal(0xff122139.toInt()))
        }
        for (row in 0 until PCO.size) {
            for (col in 0 until PCO[row].length) {
                if (PCO[row][col] != '1') continue
                val x = 19 + col * 3
                val y = 27 + row * 3
                g.fill(x, y + 2, x + 4, y + 5, theme().metal(0xff071527.toInt()))
                g.fill(x, y, x + 3, y + 3, theme().metal(0xfff2ffff.toInt()))
            }
        }
        for (x in 5..77 step 72) {
            g.fill(x, 78, x + 6, 84, theme().metal(0xff102032.toInt()))
            g.fill(x + 1, 79, x + 5, 83, theme().metal(0xff889bab.toInt()))
            g.fill(x + 1, 80, x + 5, 81, theme().metal(0xff1c2634.toInt()))
        }
        g.fill(15, 77, 73, 90, theme().metal(0xff0a1120.toInt()))
        for (x in 18 until 72 step 5) {
            g.fill(x, 80, x + 3, 89, theme().metal(0xffb77b32.toInt()))
            g.fill(x, 81, x + 3, 86, theme().metal(0xffffd87d.toInt()))
        }
    }
}
