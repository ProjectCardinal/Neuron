package org.projectcardinal.neuron;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class DeckScreen extends Screen {
    static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("neuron-servers.txt");
    static final int ERROR = 0xffffb194;

    DeckScreen(String title) {
        super(Component.literal(title));
    }

    Theme palette() { return ThemePreference.theme(); }

    Button button(String label, int x, int y, int w, boolean primary, Runnable action) {
        return addRenderableWidget(new Button(x, y, w, 20, Component.literal(label),
                ignored -> action.run(), text -> text.get()) {
            @Override
            protected void extractContents(GuiGraphicsExtractor g) {
                Theme colors = palette();
                boolean hot = active && (isHovered() || isFocused());
                int bg = !active ? colors.bottom : hot ? colors.text : primary ? colors.accent : colors.panel;
                int ink = !active ? colors.muted : hot || primary ? colors.top : colors.text;
                g.fill(x, y, x + w, y + 20, bg);
                g.outline(x, y, w, 20, hot || primary ? colors.text : colors.border);
                g.text(font, getMessage(), x + (w - font.width(getMessage())) / 2, y + 6, ink, false);
            }
        });
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        Theme colors = palette();
        g.fillGradient(0, 0, width, height, colors.top, colors.bottom);
        g.fill(15, 28, width - 15, 29, colors.border);
        for (int i = 0; i < 3; i++) g.fill(16 + 4*i, 12, 18 + 4*i, 20, colors.accent);
        g.text(font, title, 33, 12, colors.text, false);
    }
}
