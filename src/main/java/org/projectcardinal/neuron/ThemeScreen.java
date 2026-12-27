package org.projectcardinal.neuron;

import java.io.IOException;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class ThemeScreen extends DeckScreen {
    private final Screen parent;
    private Theme selected = ThemePreference.theme();
    private boolean saveFailed;
    private int top, cardHeight;

    ThemeScreen(Screen parent) {
        super("Choose your theme");
        this.parent = parent;
    }

    @Override Theme palette() { return selected; }

    @Override protected void init() {
        Theme[] themes = Theme.values();
        int gap = Math.clamp(width / 54, 5, 12);
        int w = Math.min(126, (width - 20 - gap * (themes.length - 1)) / themes.length);
        int x = (width - themes.length * (w + gap) + gap) / 2;
        cardHeight = Math.min(height - 116, Math.min(172, w + 56));
        top = (height - cardHeight) / 2;
        for (Theme option : themes) {
            addRenderableWidget(card(option, x, w));
            x += w + gap;
        }
        int y = top + cardHeight + 23;
        if (parent == null) {
            button(saveFailed ? "Use for session" : "Continue", width / 2 - 67, y, 134, true, this::apply);
        } else {
            button("Cancel", width / 2 - 119, y, 106, false, this::onClose);
            button(saveFailed ? "Use for session" : "Apply", width / 2 - 7, y, 126, true, this::apply);
        }
    }

    private void apply() {
        if (saveFailed) {
            ThemePreference.CLIENT.useForSession(selected);
        } else {
            try {
                ThemePreference.CLIENT.save(selected);
            } catch (IOException e) {
                saveFailed = true;
                rebuildWidgets();
                return;
            }
        }
        minecraft.gui.setScreen(parent == null ? new LinkScreen() : parent);
    }

    @Override public boolean shouldCloseOnEsc() { return parent != null; }
    @Override public void onClose() {
        if (parent != null) minecraft.gui.setScreen(parent);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        int cx = width / 2;
        g.fillGradient(0, 0, width, height, selected.top, selected.bottom);
        for (int i = 0; i < 96; i++) {
            int x = (i * 197 + 23) % width;
            int y = (i * i * 31 + i * 17) % height;
            g.fill(x, y, x + 1, y + 1, Theme.alpha(selected.accent, 54));
        }
        int y = top - 48;
        g.fill(cx - 70, y + 3, cx - 37, y + 4, selected.border);
        g.fill(cx + 37, y + 3, cx + 70, y + 4, selected.border);
        g.centeredText(font, "N E U R O N", cx, y, selected.accent);
        g.pose().pushMatrix().translate(cx, top - 30).scale(1.5f);
        g.centeredText(font, title, 0, 0, selected.text);
        g.pose().popMatrix();
        String note = saveFailed ? "Could not save. Use this theme for this session?"
                : parent == null ? "You can change this later in Settings." : "Previewing " + selected.label;
        g.centeredText(font, note, cx, top + cardHeight + 9, saveFailed ? ERROR : selected.muted);
    }

    private Button card(Theme option, int x, int w) {
        return new Button(x, top, w, cardHeight, Component.literal(option.label + " / " + option.description),
                b -> selected = option, text -> text.get()) {
            @Override protected void extractContents(GuiGraphicsExtractor g) {
                boolean chosen = option == selected;
                boolean hot = isHovered() || (isFocused() && minecraft.getLastInputType().isKeyboard());
                int bottom = top + cardHeight;
                int cx = x + w / 2;
                g.fill(x, top, x + w, bottom, hot ? option.hover : option.panel);
                ThemeArt.draw(g, option, x + 3, top + 3, w - 6, cardHeight - 48);
                g.outline(x, top, w, cardHeight, chosen ? option.accent : hot ? option.text : option.border);
                if (chosen) {
                    g.outline(x + 1, top + 1, w - 2, cardHeight - 2, option.accent);
                    int bx = x + w - 18, by = top + 6;
                    g.fill(bx, by, bx + 12, by + 12, option.accent);
                    for (int i = 0; i < 8; i++) {
                        int yy = by + 7 - Math.abs(i - 2);
                        g.fill(bx + i + 2, yy, bx + i + 3, yy + 2, option.top);
                    }
                }
                if (hot) g.outline(x - 2, top - 2, w + 4, cardHeight + 4, option.text);
                g.centeredText(font, option.label, cx, bottom - 38, option.text);
                g.centeredText(font, option.description, cx, bottom - 25, option.muted);
                g.fill(cx - 17, bottom - 10, cx - 7, bottom - 7, option.secondary);
                g.fill(cx - 5, bottom - 10, cx + 5, bottom - 7, option.accent);
                g.fill(cx + 7, bottom - 10, cx + 17, bottom - 7, option.light);
            }
        };
    }
}
