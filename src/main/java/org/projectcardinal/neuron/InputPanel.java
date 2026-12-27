package org.projectcardinal.neuron;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.sounds.SoundSource;
import org.projectcardinal.neuron.PlayerRig.Target;

final class InputPanel extends RigScreen {
    private final Target target;
    private int page;

    InputPanel(Screen parent, Target target) {
        super(parent, target == Target.EAR ? "SOUND" : "MOUSE");
        this.target = target;
    }

    @Override void controls() {
        var o = minecraft.options;
        List<OptionInstance<?>> settings = new ArrayList<>();
        if (target == Target.EAR) {
            for (SoundSource source : SoundSource.values()) settings.add(o.getSoundSourceOptionInstance(source));
            settings.addAll(List.of(o.soundDevice(), o.showSubtitles(), o.directionalAudio(), o.musicFrequency(), o.musicToast()));
        } else {
            settings.addAll(List.of(o.sensitivity(), o.mouseWheelSensitivity(), o.discreteMouseScroll(),
                    o.invertMouseX(), o.invertMouseY(), o.allowCursorChanges()));
        }
        int pages = (settings.size() + 6) / 7;
        for (int i = 0; i < 7 && page * 7 + i < settings.size(); i++) {
            addSetting(settings.get(page * 7 + i), i);
        }
        int back = pages > 1 ? panelWidth / 2 - 2 : panelWidth;
        button("Back", left, row(7), back, false, this::onClose);
        if (pages > 1) button("Next " + (page + 1) + "/" + pages, left + back + 4, row(7),
                panelWidth - back - 4, true, () -> {
                    page = (page + 1) % pages;
                    rebuildWidgets();
                });
    }

    private <T> void addSetting(OptionInstance<T> option, int row) {
        if (option.values() instanceof OptionInstance.SliderableValueSet<T> range && option.get() instanceof Double) {
            link(addRenderableWidget(new PanelSlider(this, row, range.toSliderValue(option.get()),
                    value -> option.set(range.fromSliderValue(value)), () -> {
                        double v = (Double) option.get();
                        String value = option == minecraft.options.mouseWheelSensitivity()
                                ? String.format(java.util.Locale.ROOT, "%.2f", v)
                                : Math.round(v * (option == minecraft.options.sensitivity() ? 200 : 100)) + "%";
                        return option + "  " + value;
                    })), target);
        } else if (option.get() instanceof Boolean) {
            link(button(toggleLabel(option), left, row(row), panelWidth, false, () -> {
                @SuppressWarnings("unchecked") var toggle = (OptionInstance<Boolean>) option;
                toggle.set(!toggle.get());
                rebuildWidgets();
            }), target);
        } else {
            link(addRenderableWidget(option.createButton(minecraft.options, left, row(row), panelWidth)), target);
        }
    }

    private String toggleLabel(OptionInstance<?> option) {
        return font.plainSubstrByWidth(option.toString(), panelWidth - 35) + ((Boolean) option.get() ? "  ON" : "  OFF");
    }

    @Override public void removed() { minecraft.options.save(); }
}
