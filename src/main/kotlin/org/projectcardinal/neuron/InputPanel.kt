package org.projectcardinal.neuron

import net.minecraft.client.OptionInstance
import net.minecraft.client.gui.screens.Screen
import net.minecraft.sounds.SoundSource
import org.projectcardinal.neuron.PlayerRig.Target

class InputPanel(parent: Screen, private val target: Target) :
    RigScreen(parent, if (target == Target.EAR) "SOUND" else "MOUSE") {
    private var page = 0

    override fun controls() {
        val o = minecraft.options
        val settings = ArrayList<OptionInstance<*>>()
        if (target == Target.EAR) {
            for (source in SoundSource.entries) settings.add(o.getSoundSourceOptionInstance(source))
            settings.addAll(listOf(o.soundDevice(), o.showSubtitles(), o.directionalAudio(), o.musicFrequency(), o.musicToast()))
        } else {
            settings.addAll(listOf(
                o.sensitivity(),
                o.mouseWheelSensitivity(),
                o.discreteMouseScroll(),
                o.invertMouseX(),
                o.invertMouseY(),
                o.allowCursorChanges()
            ))
        }
        if (target!=Target.EAR) nav(6,"Pointer tuning",Target.ARM) { minecraft.gui.setScreen(PadPanel(this,3)) }
        val pages = (settings.size + 6) / 7
        for (i in 0 until 7) {
            if (page * 7 + i >= settings.size) break
            addSetting(settings[page * 7 + i], i)
        }
        val back = (if (pages > 1) panelWidth / 2 - 2 else panelWidth)
        button("Back", left, row(7), back, false, this::onClose)
        if (pages > 1) button(
            "Next " + (page + 1) + "/" + pages,
            left + back + 4,
            row(7),
            panelWidth - back - 4,
            true,
            {
                page = (page + 1) % pages
                rebuildWidgets()
            }
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> addSetting(option: OptionInstance<T>, row: Int) {
        val values = option.values()
        if (values is OptionInstance.SliderableValueSet<T> && option.get() is Double) {
            link(
                addRenderableWidget(PanelSlider(
                    this,
                    row,
                    values.toSliderValue(option.get()),
                    { value -> option.set(values.fromSliderValue(value)) },
                    {
                        val v = option.get() as Double
                        val value = if (option === minecraft.options.mouseWheelSensitivity()) {
                            String.format(java.util.Locale.ROOT, "%.2f", v)
                        } else {
                            val scale = if (option === minecraft.options.sensitivity()) 200 else 100
                            "${Math.round(v * scale)}%"
                        }
                        "$option  $value"
                    }
                )),
                target
            )
        } else if (option.get() is Boolean) {
            link(
                button(
                    toggleLabel(option),
                    left,
                    row(row),
                    panelWidth,
                    false,
                    {
                        val toggle = (option as OptionInstance<Boolean>)
                        toggle.set(!toggle.get())
                        rebuildWidgets()
                    }
                ),
                target
            )
        } else {
            link(addRenderableWidget(option.createButton(minecraft.options, left, row(row), panelWidth)), target)
        }
    }

    private fun toggleLabel(option: OptionInstance<*>): String = font.plainSubstrByWidth(option.toString(), panelWidth - 35) + ((if ((option.get() as Boolean)) "  ON" else "  OFF"))

    override fun removed() {
        minecraft.options.save()
    }
}
