package org.projectcardinal.neuron;

import static org.projectcardinal.neuron.ThemePreference.theme;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.projectcardinal.neuron.PlayerRig.Target;

abstract class RigScreen extends DeckScreen {
    final Screen parent;
    private final Map<AbstractWidget, Target> links = new LinkedHashMap<>();
    PlayerRig rig;
    int cx, span;
    int left, panelWidth, top, step;

    RigScreen(Screen parent, String title) {
        super(title);
        this.parent = parent;
    }

    @Override
    protected final void init() {
        links.clear();
        step = Math.clamp((height - 54) / 8, 23, 32);
        top = (height - step * 8) / 2 + 9;
        panelWidth = Math.clamp(width * 43 / 100, 148, 240);
        left = width / 2 + (width / 2 - panelWidth) / 2;
        cx = width - left - panelWidth / 2;
        span = previewHeight();
        rig = new PlayerRig(minecraft, cx, previewTop(), span);
        controls();
    }

    abstract void controls();

    int previewHeight() { return Math.min(left * 4 / 5, step * 7); }
    int previewTop() { return (height - span) / 2 + 2; }

    PreviewMotion.Frame camera(Target target) { return PreviewMotion.Frame.PLAYER; }
    float rotation(Target target, boolean reducedMotion) { return PlayerRig.YAW; }

    int row(int i) { return top + step * i; }

    void drawLabel(GuiGraphicsExtractor g, String label, int x, int y, int w, int color) {
        float size = Math.min(1f, (w - 8f) / Math.max(1, font.width(label)));
        g.pose().pushMatrix().translate(x + w / 2f, y + 4).scale(size);
        g.text(font, label, -font.width(label) / 2, -4, color, false);
        g.pose().popMatrix();
    }

    <T extends AbstractWidget> T link(T widget, Target part) {
        links.put(widget, part);
        return widget;
    }

    Button nav(int i, String label, Target part, Runnable action) {
        return link(addRenderableWidget(new Button(left, row(i), panelWidth, step - 3,
                Component.literal(label), b -> action.run(), text -> text.get()) {
            @Override protected void extractContents(GuiGraphicsExtractor g) {
                boolean hot = active && (isHovered() || (isFocused() && minecraft.getLastInputType().isKeyboard()));
                int x = getX(), y = getY(), w = getWidth(), h = getHeight();
                int ink = !active ? theme().muted : hot ? theme().top : theme().text;
                int body = hot ? theme().accent : theme().panel;
                int trim = hot ? theme().text : theme().border;
                g.fill(x, y, x + w - 5, y + h, body);
                for (int j = 0; j < 5; j++) g.fill(x + w - 5 + j, y + j + 1, x + w - 4 + j, y + h, body);
                g.fill(x, y, x + w - 5, y + 1, trim);
                g.fill(x, y + h - 1, x + w, y + h, trim);
                g.fill(x, y + 4, x + 2, y + h - 4, hot ? theme().text : theme().accent);
                int mid = y + h / 2;
                icon(g, part, x + 15, mid, hot ? ink : theme().accent);
                g.fill(x + 28, y + 4, x + 29, y + h - 4, hot ? Theme.alpha(theme().top, 0x44) : theme().border);
                g.text(font, getMessage(), x + 37, mid - 4, ink, false);
                g.text(font, ">", x + w - 13, mid - 4, hot ? ink : theme().muted, false);
            }
        }), part);
    }

    private static void icon(GuiGraphicsExtractor g, Target part, int x, int y, int color) {
        switch (part) {
            case EYE -> {
                g.outline(x - 6, y - 5, 12, 8, color);
                g.fill(x - 1, y + 3, x + 1, y + 5, color);
                g.fill(x - 4, y + 5, x + 4, y + 6, color);
            }
            case EAR -> {
                for (int j = -2; j <= 2; j++) {
                    int h = j == 0 ? 6 : Math.abs(j) == 1 ? 4 : 2;
                    g.fill(x + j * 3, y - h, x + j * 3 + 1, y + h, color);
                }
            }
            case ARM -> {
                g.outline(x - 4, y - 5, 8, 11, color);
                g.fill(x - 2, y - 6, x + 2, y - 5, color);
                g.fill(x, y - 3, x + 1, y, color);
                g.fill(x - 3, y, x + 3, y + 1, color);
            }
            case HAND -> {
                g.outline(x - 7, y - 4, 14, 9, color);
                for (int j = -4; j <= 4; j += 2) g.fill(x + j, y - 2, x + j + 1, y, color);
                g.fill(x - 3, y + 2, x + 4, y + 3, color);
            }
            case CHEST -> {
                g.outline(x - 5, y - 5, 10, 10, color);
                g.fill(x - 3, y - 1, x - 1, y + 1, color);
                g.fill(x + 1, y - 1, x + 3, y + 1, color);
            }
            case LEG -> {
                g.fill(x - 1, y - 6, x + 2, y - 3, color);
                g.fill(x - 5, y - 2, x + 6, y - 1, color);
                g.fill(x, y - 2, x + 1, y + 2, color);
                for (int k = 1; k <= 4; k++) {
                    g.fill(x - k, y + k, x - k + 1, y + k + 2, color);
                    g.fill(x + k, y + k, x + k + 1, y + k + 2, color);
                }
            }
            default -> {
                for (int k = -4; k <= 4; k += 4) g.fill(x + k - 1, y - 1, x + k + 1, y + 1, color);
            }
        }
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        g.text(font, "PROJECTCARDINAL", width - 16 - font.width("PROJECTCARDINAL"), 12, theme().muted, false);
        int floor = height / 2 + span / 4;
        g.enableScissor(0, floor, left - 4, height);
        for (int i = -16; i <= 16; i++) {
            g.pose().pushMatrix().translate(cx + i * 14, floor).rotate((float) Math.atan2(height - floor, i * 15));
            g.fill(0, 0, height, 1, Theme.alpha(theme().glow, 0x16));
            g.pose().popMatrix();
        }
        for (int i = 0; floor + i * i < height; i++) g.fill(0, floor + i*i, left, floor + i*i + 1, Theme.alpha(theme().glow, 0x19));
        g.disableScissor();
        int mid = height / 2;
        for (int side : new int[]{-1, 1}) {
            int x = cx + side * span * 2 / 5;
            for (int i = -8; i <= 8; i++) {
                int y = mid + i * span / 18;
                int len = i % 4 == 0 ? 6 : 2;
                g.fill(x - len / 2, y, x + len / 2, y + 1, i == 0 ? theme().accent : theme().border);
            }
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        boolean reducedMotion = minecraft.options.screenEffectScale().get() == 0;
        double time = reducedMotion ? 0 : System.nanoTime() / 1e9;
        AbstractWidget selected = null;
        for (var widget : links.keySet()) {
            if (widget.active && (minecraft.getLastInputType().isKeyboard() ? widget.isFocused()
                    : widget.isMouseOver(g.mouseX(), g.mouseY()))) {
                selected = widget;
                break;
            }
        }
        Target target = links.get(selected);
        rig.draw(g, time, camera(target), rotation(target, reducedMotion));
        g.nextStratum();
        g.centeredText(font, minecraft.getGameProfile().name(), cx, height - 17, theme().text);
        super.extractRenderState(g);
        if (selected != null) {
            rig.link(g, target, selected.getX(), selected.getY() + selected.getHeight() / 2, time);
        }
    }
}
