package org.projectcardinal.neuron

/** Colors for Neuron's own UI. Minecraft skins and network warnings keep their original colors. */
enum class Theme(
    val label: String,
    val description: String,
    val top: Int,
    val bottom: Int,
    val panel: Int,
    val hover: Int,
    val border: Int,
    val muted: Int,
    val text: Int,
    val accent: Int,
    val secondary: Int,
    val glow: Int,
    val light: Int
) {
    MONOCHROME(
        "MonoChrome",
        "Black",
        0xff000000.toInt(),
        0xff101010.toInt(),
        0xff171717.toInt(),
        0xff292929.toInt(),
        0xff505050.toInt(),
        0xffb0b0b0.toInt(),
        0xffffffff.toInt(),
        0xffeeeeee.toInt(),
        0xff999999.toInt(),
        0xffcccccc.toInt(),
        0xfffafafa.toInt()
    ),
    NEON_GREEN(
        "Neon Green",
        "Futuristic",
        0xff010c09.toInt(),
        0xff05251b.toInt(),
        0xff0c3022.toInt(),
        0xff154833.toInt(),
        0xff247655.toInt(),
        0xff93d5ae.toInt(),
        0xffebfff0.toInt(),
        0xff48ff79.toInt(),
        0xff00cd94.toInt(),
        0xff09ef59.toInt(),
        0xffc1ff8a.toInt()
    ),
    NEURON(
        "Neuron",
        "Default",
        0xff050d19.toInt(),
        0xff0e2237.toInt(),
        0xff10283d.toInt(),
        0xff16415a.toInt(),
        0xff33526c.toInt(),
        0xff8eaec6.toInt(),
        0xffe5fcff.toInt(),
        0xff68f3ff.toInt(),
        0xff108ceb.toInt(),
        0xff12cfff.toInt(),
        0xffbafaff.toInt()
    ),
    SUNSET(
        "Sunset",
        "Dusk",
        0xff190d2b.toInt(),
        0xff512042.toInt(),
        0xff381b39.toInt(),
        0xff592543.toInt(),
        0xff99516e.toInt(),
        0xffefb1bd.toInt(),
        0xfffff1e5.toInt(),
        0xffffa36e.toInt(),
        0xffff5394.toInt(),
        0xffff7958.toInt(),
        0xffffda88.toInt()
    ),
    ORCHID(
        "Orchid",
        "Pink mist",
        0xff53153f.toInt(), 0xff210c53.toInt(), 0xff301440.toInt(),
        0xff602469.toInt(), 0xff983ce9.toInt(), 0xffe5aacd.toInt(),
        0xfffff1fc.toInt(), 0xffff78cc.toInt(), 0xffa470ff.toInt(),
        0xffef45e6.toInt(), 0xffffbcdf.toInt()
    );

    // The original cyan flight encodes brightness in green and white highlights in red.
    fun flight(rgb: Int): Int {
        if (this == Theme.NEURON) return rgb
        val base = mix(secondary, glow, (((rgb shr 8)) and 255))
        return mix(base, text, (((rgb shr 16)) and 255))
    }

    fun metal(color: Int): Int = (if (this == Theme.NEURON) color else mix(top, text, (((color shr 8)) and 255)))

    companion object {
        @JvmStatic
        fun alpha(color: Int, opacity: Int): Int = ((opacity shl 24) or ((color and 0xffffff)))

        private fun mix(a: Int, b: Int, weight: Int): Int {
            var result = 0xff000000.toInt()
            for (shift in 0..16 step 8) {
                val x = (((a shr shift)) and 255)
                val y = (((b shr shift)) and 255)
                result = result or ((x + (y - x) * weight / 255) shl shift)
            }
            return result
        }
    }
}
