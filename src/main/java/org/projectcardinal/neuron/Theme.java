package org.projectcardinal.neuron;

/** Colors for Neuron's own UI. Minecraft skins and network warnings keep their original colors. */
enum Theme {
    MONOCHROME("MonoChrome", "Black",
            0xff000000, 0xff101010, 0xff171717, 0xff292929, 0xff505050, 0xffb0b0b0,
            0xffffffff, 0xffeeeeee, 0xff999999, 0xffcccccc, 0xfffafafa),
    NEON_GREEN("Neon Green", "Futuristic",
            0xff010c09, 0xff05251b, 0xff0c3022, 0xff154833, 0xff247655, 0xff93d5ae,
            0xffebfff0, 0xff48ff79, 0xff00cd94, 0xff09ef59, 0xffc1ff8a),
    NEURON("Neuron", "Default",
            0xff050d19, 0xff0e2237, 0xff10283d, 0xff16415a, 0xff33526c, 0xff8eaec6,
            0xffe5fcff, 0xff68f3ff, 0xff108ceb, 0xff12cfff, 0xffbafaff),
    SUNSET("Sunset", "Dusk",
            0xff190d2b, 0xff512042, 0xff381b39, 0xff592543, 0xff99516e, 0xffefb1bd,
            0xfffff1e5, 0xffffa36e, 0xffff5394, 0xffff7958, 0xffffda88);

    final String label, description;
    final int top, bottom, panel, hover, border, muted, text, accent, secondary, glow, light;

    Theme(String label, String description, int top, int bottom, int panel, int hover, int border,
          int muted, int text, int accent, int secondary, int glow, int light) {
        this.label = label;
        this.description = description;
        this.top = top;
        this.bottom = bottom;
        this.panel = panel;
        this.hover = hover;
        this.border = border;
        this.muted = muted;
        this.text = text;
        this.accent = accent;
        this.secondary = secondary;
        this.glow = glow;
        this.light = light;
    }

    static int alpha(int color, int opacity) {
        return opacity << 24 | (color & 0xffffff);
    }

    // The original cyan flight encodes brightness in green and white highlights in red.
    int flight(int rgb) {
        if (this == NEURON) return rgb;
        int base = mix(secondary, glow, (rgb >> 8) & 255);
        return mix(base, text, (rgb >> 16) & 255);
    }

    int metal(int color) {
        return this == NEURON ? color : mix(top, text, (color >> 8) & 255);
    }

    private static int mix(int a, int b, int weight) {
        int result = 0xff000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int x = (a >> shift) & 255, y = (b >> shift) & 255;
            result |= (x + (y - x) * weight / 255) << shift;
        }
        return result;
    }
}
