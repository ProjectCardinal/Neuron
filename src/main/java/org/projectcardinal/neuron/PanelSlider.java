package org.projectcardinal.neuron;

import static org.projectcardinal.neuron.ThemePreference.theme;

import java.util.function.DoubleConsumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

final class PanelSlider extends AbstractSliderButton {
    private final RigScreen panel;
    private final DoubleConsumer change;
    private final Supplier<String> label;

    PanelSlider(RigScreen panel, int row, double initial, DoubleConsumer change, Supplier<String> label) {
        super(panel.left, panel.row(row), panel.panelWidth, 20, Component.empty(), initial);
        this.panel = panel;
        this.change = change;
        this.label = label;
        updateMessage();
    }

    @Override protected void applyValue() { change.accept(value); }
    @Override protected void updateMessage() { setMessage(Component.literal(label.get())); }

    @Override public void extractWidgetRenderState(GuiGraphicsExtractor g) {
        boolean hot = active && (isHovered() || isFocused());
        int x = getX(), y = getY(), w = getWidth();
        g.fill(x, y, x + w, y + 20, hot ? theme().hover : theme().panel);
        g.outline(x, y, w, 20, hot ? theme().accent : theme().border);
        int end = x + 4 + (int) Math.round((w - 8) * value);
        g.fill(x + 4, y + 16, x + w - 4, y + 17, theme().border);
        g.fill(x + 4, y + 16, end, y + 17, theme().accent);
        g.fill(end - 1, y + 14, end + 1, y + 19, theme().text);
        panel.drawLabel(g, getMessage().getString(), x, y + 4, w, active ? theme().text : theme().muted);
    }
}
