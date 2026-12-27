package org.projectcardinal.neuron;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Pixel landscapes drawn at GUI resolution, so previews stay crisp at any GUI scale. */
final class ThemeArt {
    static void draw(GuiGraphicsExtractor g, Theme t, int x, int y, int w, int h) {
        g.pose().pushMatrix().translate(x, y);
        int cx = w / 2, horizon = h * 3 / 4;
        g.fillGradient(0, 0, w, horizon, t.top, t == Theme.SUNSET ? t.secondary : t.border);
        g.fillGradient(0, horizon, w, h, t.panel, t.top);
        for (int i = 1; i <= 34; i++) {
            int sx = i * 37 % w, sy = (i * 13 + i * i) % (horizon - 8);
            g.fill(sx, sy, sx + 1, sy + 1, Theme.alpha(t.light, 72 + i * 71 % 180));
        }
        if (t == Theme.NEON_GREEN) {
            city(g, t, w, horizon);
        } else {
            int r = Math.min(w / 4, h / 5), cy = horizon - r - 4;
            for (int dy = -r; dy <= r; dy++) {
                int dx = (int) Math.sqrt(r * r - dy * dy);
                if (t == Theme.SUNSET && dy > 0 && dy % 4 == 0) continue;
                g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1,
                        dy < 0 ? t.light : t.accent);
                if (t != Theme.SUNSET && dx > 2 && Math.abs(dy) < r - 1) {
                    g.fill(cx - dx + 2, cy + dy, cx + dx - 1, cy + dy + 1, t.top);
                }
            }
            if (t == Theme.NEURON) {
                for (int i = -r - 8; i <= r + 8; i++) {
                    int v = cy - i / 3;
                    g.fill(cx + i, v, cx + i + 1, v + 2, t.accent);
                }
                g.fill(cx - 1, cy - r + 6, cx + 1, cy + r - 5, t.light);
            }
            for (int i = 0; i < w; i += 2) {
                int edge = Math.abs(i - cx);
                int ridge = (int) (edge * .5 + 4 * Math.cos(i * .34) + 3 * Math.sin(i * .17));
                int end = Math.min(w, i + 2);
                g.fill(i, horizon - Math.max(1, ridge + 5), end, horizon, t.hover);
                g.fill(i, horizon - Math.max(1, ridge / 2), end, horizon, t.top);
            }
        }
        g.fill(0, horizon, w, horizon + 1, t.glow);
        for (int i = 3; i < h - horizon; i += 3) {
            int length = Math.max(1, w / 5 - i / 2);
            int offset = i * 13 % 9 - 4;
            g.fill(cx + offset - length, horizon + i, cx + offset + length, horizon + i + 1,
                    Theme.alpha(t.accent, 190 - i * 4));
        }
        g.pose().popMatrix();
    }

    private static void city(GuiGraphicsExtractor g, Theme t, int w, int horizon) {
        for (int i = 2; i < w - 1; i += 6) {
            int end = 9 + i * 17 % (horizon - 14);
            g.fillGradient(i, Math.max(0, end - 24), i + 1, end, Theme.alpha(t.glow, 0), t.glow);
            g.fill(i, end, i + 1, end + 2, t.light);
        }
        for (int i = 0; i < w; i += 7) {
            int roof = horizon - 6 - (i * 23 + 9) % (horizon / 2);
            g.fill(i, roof, Math.min(w, i + 7), horizon, i % 2 == 0 ? t.top : t.panel);
            if (i + 5 >= w) break;
            g.fill(i + 3, roof - 4, i + 4, roof, t.accent);
            for (int j = roof + 3; j < horizon - 1; j += 4) {
                g.fill(i + 2, j, i + 5, j + 1, (i + j) % 3 == 0 ? t.accent : t.border);
            }
        }
    }
}
