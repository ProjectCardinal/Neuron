package org.projectcardinal.neuron;

import static org.projectcardinal.neuron.ThemePreference.theme;

import java.time.Duration;
import java.util.List;
import net.caffeinemc.mods.sodium.client.config.ConfigManager;
import net.caffeinemc.mods.sodium.client.config.structure.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.projectcardinal.neuron.PlayerRig.Target;

/** Loaded only from Sodium's screen factory. Sodium owns validation, storage and renderer updates. */
public final class VideoPanel extends RigScreen {
    private final Config config = ConfigManager.CONFIG;
    private final List<ModOptions> providers;
    private int provider, page, offset;
    private Button undo, apply;

    public VideoPanel(Screen parent, Object initial) {
        super(parent, "VIDEO");
        providers = config.getModOptions().stream().filter(mod -> !mod.pages().isEmpty()).toList();
        if (initial != null) {
            for (int i = 0; i < providers.size(); i++) {
                int index = providers.get(i).pages().indexOf(initial);
                if (index >= 0) {
                    provider = i;
                    page = index;
                    break;
                }
            }
        }
    }

    @Override void controls() {
        config.invalidateGlobalRebuildDependents();
        ModOptions mod = providers.get(provider);
        Page category = mod.pages().get(page);
        int half = panelWidth / 2 - 2;
        selector(0, mod.name(), providers.size(), dir -> {
            provider = Math.floorMod(provider + dir, providers.size());
            page = 0;
        });
        selector(1, category.name().getString(), mod.pages().size(), dir ->
                page = Math.floorMod(page + dir, mod.pages().size()));
        if (category instanceof ExternalPage external) {
            button("Open", left, row(2), panelWidth, true, () -> external.currentScreenConsumer().accept(this));
        } else {
            List<Option> options = category.groups().stream().flatMap(group -> group.options().stream()).toList();
            for (int i = 0; i < 4 && offset + i < options.size(); i++) addOption(options.get(offset + i), i + 2);
            if (options.size() > 4) {
                button("< Prev", left, row(6), half, false, () -> turn(-1)).active = offset > 0;
                button("Next >", left + panelWidth - half, row(6), half, false, () -> turn(1))
                        .active = offset + 4 < options.size();
            }
        }
        int third = (panelWidth - 8) / 3;
        button("Back", left, row(7), third, false, this::onClose);
        undo = button("Undo", left + third + 4, row(7), third, false, () -> {
            config.resetAllOptionsFromBindings();
            rebuildWidgets();
        });
        apply = button("Apply", left + 2 * third + 8, row(7), panelWidth - 2 * third - 8, true, () -> {
            config.applyAllOptions();
            rebuildWidgets();
        });
        updateActions();
    }

    private void selector(int index, String label, int count, java.util.function.IntConsumer change) {
        int y = row(index);
        button("<", left, y, 20, false, () -> select(change, -1)).active = count > 1;
        button(font.plainSubstrByWidth(label, panelWidth - 54), left + 24, y, panelWidth - 48,
                index == 0, () -> select(change, 1)).active = count > 1;
        button(">", left + panelWidth - 20, y, 20, false, () -> select(change, 1)).active = count > 1;
    }

    private void select(java.util.function.IntConsumer change, int direction) {
        change.accept(direction);
        offset = 0;
        rebuildWidgets();
    }

    private void turn(int direction) {
        offset += direction * 4;
        rebuildWidgets();
    }

    private void addOption(Option option, int row) {
        String title = option.getName().getString();
        AbstractWidget widget;
        if (option instanceof IntegerOption number) {
            var range = number.getSteppedValidator();
            int span = range.max() - range.min();
            double initial = (number.getValidatedValue() - range.min()) / (double) Math.max(1, span);
            widget = addRenderableWidget(new PanelSlider(this, row, initial,
                    v -> number.modifyValue(range.min() + (int) Math.round(v * span / range.step()) * range.step()),
                    () -> title + "  " + number.formatValue(number.getValidatedValue()).getString()));
        } else {
            widget = addRenderableWidget(new Button(left, row(row), panelWidth, 20, Component.literal(title),
                    b -> cycle(option), text -> text.get()) {
                @Override protected void extractContents(GuiGraphicsExtractor g) {
                    boolean hot = active && (isHovered() || isFocused());
                    int x = getX(), y = getY();
                    g.fill(x, y, x + panelWidth, y + 20, hot ? theme().hover : theme().panel);
                    g.outline(x, y, panelWidth, 20, hot ? theme().accent : theme().border);
                    drawLabel(g, title + "  " + value(option), x, y + 6, panelWidth, active ? theme().text : theme().muted);
                }
            });
        }
        link(widget, Target.EYE);
        widget.active = option.isEnabled();
        widget.setTooltip(Tooltip.create(option.getTooltip()));
        widget.setTooltipDelay(Duration.ofMillis(650));
    }

    private static String value(Option option) {
        if (option instanceof BooleanOption b) return b.getValidatedValue() ? "ON" : "OFF";
        if (option instanceof EnumOption<?> e) return enumName(e);
        return ">";
    }

    private static <E extends Enum<E>> String enumName(EnumOption<E> option) {
        return option.getElementName(option.getValidatedValue()).getString();
    }

    private void cycle(Option option) {
        if (option instanceof ExternalButtonOption external) {
            external.getCurrentScreenConsumer().accept(this);
            return;
        }
        if (option instanceof BooleanOption b) b.modifyValue(!b.getValidatedValue());
        if (option instanceof EnumOption<?> e) nextAllowed(e);
        rebuildWidgets();
    }

    private static <E extends Enum<E>> void nextAllowed(EnumOption<E> option) {
        E[] values = option.getEnumClass().getEnumConstants();
        int current = option.getValidatedValue().ordinal();
        for (int i = 1; i <= values.length; i++) {
            E next = values[(current + i) % values.length];
            if (option.isValueAllowed(next)) {
                option.modifyValue(next);
                return;
            }
        }
    }

    private void updateActions() { undo.active = apply.active = config.anyOptionChanged(); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        updateActions();
        super.extractRenderState(g);
    }

    @Override public void onClose() {
        config.resetAllOptionsFromBindings();
        super.onClose();
    }
}
