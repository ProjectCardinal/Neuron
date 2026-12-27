package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor

/** Pixel landscapes drawn at GUI resolution, so previews stay crisp at any GUI scale. */
object ThemeArt {
    @JvmStatic
    fun draw(g: GuiGraphicsExtractor, t: Theme, x: Int, y: Int, w: Int, h: Int) {
        g.pose().pushMatrix().translate(x.toFloat(), y.toFloat())
        val cx = w / 2
        val horizon = h * 3 / 4
        g.fillGradient(0, 0, w, horizon, t.top, if (t == Theme.SUNSET) t.secondary else t.border)
        g.fillGradient(0, horizon, w, h, t.panel, t.top)
        for (i in 1..34) {
            val sx = i * 37 % w
            val sy = (i * 13 + i * i) % (horizon - 8)
            g.fill(sx, sy, sx + 1, sy + 1, Theme.alpha(t.light, 72 + i * 71 % 180))
        }
        if (t == Theme.ORCHID) {
            // Four ribbons meet above the horizon.
            for (i in 0 until w) for (wave in 0..3) {
                val line = (horizon * (.48 + wave * .07 + .18 * kotlin.math.sin(i * .075 + wave * .56))).toInt()
                val color = if (wave % 2 == 0) t.accent else t.secondary
                g.fillGradient(i, line - 10, i + 1, line, Theme.alpha(color, 0), color)
                g.fill(i, line, i + 1, line + 1, t.light)
            }
        } else if (t == Theme.NEON_GREEN) {
            city(g, t, w, horizon)
        } else {
            val r = Math.min(w / 4, h / 5)
            val cy = horizon - r - 4
            for (dy in -r..r) {
                val dx = (Math.sqrt((r * r - dy * dy).toDouble())).toInt()
                if (t == Theme.SUNSET && dy > 0 && dy % 4 == 0) continue
                g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, if (dy < 0) t.light else t.accent)
                if (t != Theme.SUNSET && dx > 2 && Math.abs(dy) < r - 1) {
                    g.fill(cx - dx + 2, cy + dy, cx + dx - 1, cy + dy + 1, t.top)
                }
            }
            if (t == Theme.NEURON) {
                for (i in -r - 8..r + 8) {
                    val v = cy - i / 3
                    g.fill(cx + i, v, cx + i + 1, v + 2, t.accent)
                }
                g.fill(cx - 1, cy - r + 6, cx + 1, cy + r - 5, t.light)
            }
            for (i in 0 until w step 2) {
                val edge = Math.abs(i - cx)
                val ridge = ((edge * 0.5 + 4 * Math.cos(i * 0.34) + 3 * Math.sin(i * 0.17))).toInt()
                val end = Math.min(w, i + 2)
                g.fill(i, horizon - Math.max(1, ridge + 5), end, horizon, t.hover)
                g.fill(i, horizon - Math.max(1, ridge / 2), end, horizon, t.top)
            }
        }
        g.fill(0, horizon, w, horizon + 1, t.glow)
        for (i in 3 until h - horizon step 3) {
            val length = Math.max(1, w / 5 - i / 2)
            val offset = i * 13 % 9 - 4
            g.fill(
                cx + offset - length,
                horizon + i,
                cx + offset + length,
                horizon + i + 1,
                Theme.alpha(t.accent, 190 - i * 4)
            )
        }
        g.pose().popMatrix()
    }

    private fun city(g: GuiGraphicsExtractor, t: Theme, w: Int, horizon: Int) {
        for (i in 2 until w - 1 step 6) {
            val end = 9 + i * 17 % (horizon - 14)
            g.fillGradient(i, Math.max(0, end - 24), i + 1, end, Theme.alpha(t.glow, 0), t.glow)
            g.fill(i, end, i + 1, end + 2, t.light)
        }
        for (i in 0 until w step 7) {
            val roof = horizon - 6 - (i * 23 + 9) % (horizon / 2)
            g.fill(i, roof, Math.min(w, i + 7), horizon, if (i % 2 == 0) t.top else t.panel)
            if (i + 5 >= w) break
            g.fill(i + 3, roof - 4, i + 4, roof, t.accent)
            for (j in roof + 3 until horizon - 1 step 4) {
                g.fill(i + 2, j, i + 5, j + 1, (if ((i + j) % 3 == 0) t.accent else t.border))
            }
        }
    }
}
