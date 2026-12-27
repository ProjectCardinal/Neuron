package org.projectcardinal.neuron

import java.util.Random
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.resources.Identifier

/** Camera flight and simulated sense checks, timed in seconds. */
object LinkFlight {
    private val SENSES: Array<String> = arrayOf("TOUCH", "SIGHT", "HEARING", "SMELL", "TASTE")
    private val FIRST_OK = 4.55
    private val STEP = 0.35
    private val LAST_OK: Double = FIRST_OK + (SENSES.size - 1) * STEP
    @JvmField val COMPASS_START: Double = LAST_OK + 0.65
    @JvmField val DURATION: Double = COMPASS_START + 1
    private val HALO: Identifier = texture("halo")
    private val ORBIT: Identifier = texture("orbit")
    private val BEAM: Identifier = texture("beam")
    private val COLORS: IntArray = intArrayOf(0x00b9ff, 0x1cf6ff, 0x00e6f2, 0x4afcfa, 0xb2ffff, 0x108ceb)
    private val RAYS: Array<Ray> = rays()

    @JvmRecord
    private data class Ray(
        val angle: Float,
        val phase: Double,
        val radius: Double,
        val length: Double,
        val width: Double,
        val color: Int
    )

    private fun rays(): Array<Ray> {
        val random = Random(264L)
        return Array(240) { i ->
            val width = (if (i < 100) 0.022 else 0.12 + random.nextDouble() * 0.48)
            Ray(
                ((i * 2.399963)).toFloat(),
                random.nextDouble(),
                0.034 + random.nextDouble() * 0.085,
                0.09 + random.nextDouble() * 0.28,
                width,
                COLORS[random.nextInt(COLORS.size)]
            )
        }
    }

    private fun texture(name: String): Identifier = Identifier.fromNamespaceAndPath("neuron", "textures/gui/" + name + ".png")

    @JvmStatic
    fun smooth(start: Double, end: Double, time: Double): Double {
        val t = Math.clamp((time - start) / (end - start), 0.0, 1.0)
        return t * t * (3 - 2 * t)
    }

    private fun tint(rgb: Int, alpha: Double): Int = Theme.alpha(ThemePreference.theme().flight(rgb), ((255 * Math.clamp(alpha, 0.0, 1.0))).toInt())

    // The three textures are just opacity masks. All motion and projection happen here.
    private fun sprite(g: GuiGraphicsExtractor, id: Identifier, w: Double, h: Double, color: Int) {
        if (((color ushr 24)) == 0 || w <= 0 || h <= 0) return
        g.pose().pushMatrix().scale(((w / 128)).toFloat(), ((h / 128)).toFloat())
        g.blit(GuiPipeline.TEXTURED, id, -64, -64, 0f, 0f, 128, 128, 128, 128, color)
        g.pose().popMatrix()
    }

    @JvmStatic
    fun draw(g: GuiGraphicsExtractor, font: Font, width: Int, height: Int, time: Double) {
        val launch = smooth(0.65, 1.42, time)
        val flight = launch * (1 - smooth(3.02, 3.66, time))
        val pulse = smooth(2.65, 3.27, time) * (1 - smooth(3.27, 3.92, time))
        val drift = Math.sin(Math.PI * smooth(1.0, 3.3, time))
        val x = ((width * (0.5 + 0.058 * drift * Math.sin(time * 2.6)))).toFloat()
        val y = ((height * (0.5 + 0.043 * drift * Math.cos(time * 3.2)))).toFloat()
        g.pose().pushMatrix().translate(x, y)
        if (flight > 0) {
            sprite(g, HALO, width * 1.55, height * 1.9, tint(0x0083af, 0.68 * flight))
            tunnel(g, width, height, time, flight)
            sprite(g, HALO, height * 0.84, height * 0.84, tint(0x00eeff, flight))
            sprite(g, HALO, height * 0.32, height * 0.32, tint(0xf3ffff, flight))
            sprite(g, HALO, width * 0.96, height * 0.027, tint(0xd3ffff, 0.9 * flight))
        }
        if (launch < 1) ignition(g, font, height, time, launch)
        if (pulse > 0) {
            val size = height * (0.18 + 3.6 * pulse * pulse)
            sprite(g, HALO, size, size, tint(0x67faff, pulse))
            sprite(g, HALO, size * 0.6, size * 0.6, tint(0xe3ffff, pulse))
        }
        if (time > 3.5 && time < COMPASS_START + 0.24) {
            senses(g, font, width, height, time)
        }
        g.pose().popMatrix()
    }

    private fun senses(g: GuiGraphicsExtractor, font: Font, width: Int, height: Int, time: Double) {
        // Keep all five indicators in frame even at the minimum GUI size.
        val scale = Math.min(width / 410f, height / 205f)
        val collapse = smooth(COMPASS_START - 0.2, COMPASS_START + 0.24, time)
        val spread = smooth(3.5, 3.96, time) * (1 - collapse)
        g.pose().pushMatrix().scale(scale)
        sprite(g, HALO, 480.0, 152.0, tint(0x006e98, 0.48 * spread))
        for (i in 0 until SENSES.size) {
            val age = time - (FIRST_OK + STEP * i)
            val reveal = smooth(3.55, 3.93, time) * (1 - collapse)
            val x = (((i - 2) * 78 * spread)).toFloat()
            g.pose().pushMatrix().translate(x, 0f)
            indicator(g, font, SENSES[i], age, reveal)
            g.pose().popMatrix()
        }
        g.pose().popMatrix()
    }

    private fun indicator(g: GuiGraphicsExtractor, font: Font, sense: String, age: Double, reveal: Double) {
        // A sweep lights the rim, then the confirmation replaces the label in place.
        val scan = smooth(-0.42, 0.0, age)
        val echo = smooth(0.0, 0.38, age)
        val ok = age >= 0
        val glow = (if (ok) 0.58 + 0.42 * (1 - echo) else 0.23 + 0.25 * scan)
        sprite(g, HALO, 92.0, 92.0, tint(if (ok) 0x00defc else 0x0086be, glow * reveal))
        sprite(g, ORBIT, 68.0, 68.0, tint(if (ok) 0x85ffff else 0x1eb8e1, reveal))
        if (ok && echo < 1) {
            val size = 68 + 30 * echo
            sprite(g, ORBIT, size, size, tint(0x8fffff, reveal * (1 - echo)))
        }
        for (tick in 0 until 32) {
            val lit = tick < scan * 32
            g.pose().pushMatrix().rotate(((tick * Math.PI / 16)).toFloat())
            g.fill(-1, -35, 1, -32, tint(if (lit) 0x74ffff else 0x205575, reveal))
            g.pose().popMatrix()
        }
        val label = if (ok) "OK" else sense
        val size = (if (ok) 1.65f + 0.25f * ((1 - echo)).toFloat() else 1f)
        val fade = smooth(0.68, 1.0, reveal) * ((if (ok) 1.0 else 1 - smooth(-0.09, 0.0, age)))
        if (fade > 0) {
            g.pose().pushMatrix().scale(size)
            g.text(font, label, -font.width(label) / 2, -4, tint(if (ok) 0xeaffff else 0xb9ecff, fade), false)
            g.pose().popMatrix()
        }
    }

    private fun ignition(g: GuiGraphicsExtractor, font: Font, height: Int, time: Double, launch: Double) {
        val intensity = 1 - launch
        val diameter = height * (0.64 + launch * 1.7 - 0.14 * smooth(0.0, 0.68, time))
        sprite(g, HALO, diameter * 1.6, diameter * 1.6, tint(0x008ab8, intensity * 0.56))
        sprite(g, ORBIT, diameter, diameter, tint(0x36f9ff, intensity))
        sprite(g, ORBIT, diameter * 1.18, diameter * 1.18, tint(0x009edd, intensity * 0.55))
        for (i in 0 until 60) {
            g.pose().pushMatrix().rotate(((i * Math.PI / 30 + time * 0.35 + launch)).toFloat()).translate(0f, ((diameter * 0.49)).toFloat())
            g.fill(0, 0, 1, if (i % 5 == 0) 5 else 2, tint(0x9dffff, intensity * (if (i % 5 == 0) 1.0 else 0.5)))
            g.pose().popMatrix()
        }
        val alpha = 1 - smooth(0.72, 1.07, time)
        val scale = ((1.8 + 0.2 * smooth(0.0, 0.62, time) + launch * 1.7)).toFloat()
        if (alpha > 0) {
            g.pose().pushMatrix().scale(scale)
            val title = "LINK START"
            g.text(font, title, -font.width(title) / 2, -4, tint(0xc6ffff, alpha), false)
            g.pose().popMatrix()
        }
    }

    private fun tunnel(g: GuiGraphicsExtractor, width: Int, height: Int, time: Double, opacity: Double) {
        val speed = time - 0.65
        val travel = 0.28 * speed + 0.31 * speed * speed
        val limit = Math.hypot(width.toDouble(), height.toDouble()) * 0.65
        g.pose().pushMatrix().rotate(((speed * 0.27)).toFloat())
        for (ray in RAYS) {
            val phase = (ray.phase + travel) % 1
            val z = 1 - 1.4 * phase
            // Project both ends independently. Clip the tail once it passes the camera.
            if (z + ray.length <= 0) continue
            val radius = height * ray.radius
            val tail = radius / (z + ray.length)
            if (tail > limit) continue
            val head = (if (z <= 0) limit * 1.7 else Math.min(limit * 1.7, radius / z))
            val brightness = opacity * smooth(0.0, 0.58, phase)
            val thickness = Math.max(1.8, ray.width * Math.min(head, 2.5 * tail))
            g.pose().pushMatrix().rotate(ray.angle).translate(0f, (((head + tail) * 0.5)).toFloat())
            sprite(g, BEAM, thickness, head - tail, tint(ray.color, brightness))
            g.pose().popMatrix()
        }
        for (i in 0 until 3) {
            val phase = (travel * 0.65 + i / 3.0) % 1
            val d = height * 0.2 / (1.05 - phase)
            sprite(g, ORBIT, d, d, tint(0x5bffff, 0.56 * opacity * smooth(0.0, 0.4, phase)))
        }
        g.pose().popMatrix()
    }
}
