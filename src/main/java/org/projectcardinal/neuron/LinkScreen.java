package org.projectcardinal.neuron;

import static org.projectcardinal.neuron.ThemePreference.theme;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public final class LinkScreen extends Screen {
    private static boolean linked;
    private long start;

    public LinkScreen() {
        super(Component.literal("Neuron"));
    }

    @Override
    protected void init() {
        if (minecraft.options.screenEffectScale().get() == 0) linked = true;
        if (!linked || ThemePreference.CLIENT.needsChoice()) return;
        int y = height / 2 + 24;
        addRenderableWidget(action(y, "Cartridges", button -> minecraft.gui.setScreen(
                minecraft.options.skipMultiplayerWarning ? new ServersScreen() : new SafetyScreen(this))))
                .active = minecraft.allowsMultiplayer();
        addRenderableWidget(action(y + 28, "Settings",
                button -> minecraft.gui.setScreen(new SettingsScreen(this))));
    }

    private Button action(int y, String label, Button.OnPress press) {
        return new Button(width / 2 - 84, y, 168, 22, Component.literal(label), press, labelText -> labelText.get()) {
            @Override
            protected void extractContents(GuiGraphicsExtractor g) {
                boolean hot = active && (isHovered() || isFocused());
                int x = getX(), y = getY();
                g.fill(x, y, x + getWidth(), y + getHeight(), hot ? theme().light : theme().panel);
                g.outline(x, y, getWidth(), getHeight(), hot ? theme().text : theme().border);
                g.fill(x, y + 5, x + 2, y + 17, active ? theme().accent : theme().muted);
                int ink = !active ? theme().muted : hot ? theme().top : theme().light;
                g.text(font, label, x + 13, y + 7, ink, false);
                g.text(font, ">", x + getWidth() - 16, y + 7, ink, false);
            }
        };
    }

    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!linked && (event.isEscape() || event.isSelection() || event.isConfirmation())) {
            finish();
            return true;
        }
        return super.keyPressed(event);
    }

    private void finish() {
        linked = true;
        if (ThemePreference.CLIENT.needsChoice()) {
            minecraft.gui.setScreen(new ThemeScreen(null));
        } else {
            rebuildWidgets();
        }
    }

    @Override
    public void tick() {
        if (minecraft.gui.overlay() != null) return;
        if (linked) {
            if (ThemePreference.CLIENT.needsChoice()) minecraft.gui.setScreen(new ThemeScreen(null));
            return;
        }
        if (start == 0) start = System.nanoTime();
        if (elapsed() >= LinkFlight.DURATION) finish();
    }

    private double elapsed() {
        if (linked) return LinkFlight.DURATION;
        return start == 0 ? 0 : (System.nanoTime() - start) / 1_000_000_000.0;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        g.fillGradient(0, 0, width, height, theme().top, theme().bottom);
        for (int i = 0; i < 84; i++) {
            int x = (i * 197 + 23) % width;
            int y = (i * i * 31 + i * 17) % height;
            g.fill(x, y, x + 1, y + 1, Theme.alpha(theme().accent, 0x44));
        }
        if (linked) {
            g.text(font, "PROJECTCARDINAL", 14, 14, theme().muted, false);
            g.text(font, "26.4", width - 14 - font.width("26.4"), 14, theme().muted, false);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int cx = width / 2, cy = height / 2;
        double time = elapsed();
        if (!linked) {
            LinkFlight.draw(g, font, width, height, time);
            if (time < LinkFlight.COMPASS_START) {
                g.centeredText(font, "Space to skip", cx, height - 21, theme().muted);
                return;
            }
        }
        double t = LinkFlight.smooth(LinkFlight.COMPASS_START, LinkFlight.DURATION, time);
        double settle = 1 - t;
        int center = cy - (int) (57 * t);
        // Three broken orbits converge into a stationary compass.
        for (int ring = 0; ring < 3; ring++) {
            int count = 32 + 16 * ring;
            double radius = 16 + 6 * ring + settle * (height * 0.27 + 12 * ring);
            for (int i = 0; i < count; i++) {
                if (i % (count / 4) == 0) continue;
                double a = 2 * Math.PI * (i / (double) count + (ring == 1 ? -1 : 1) * settle);
                int x = cx + (int) Math.round(radius * Math.cos(a));
                int y = center + (int) Math.round(radius * Math.sin(a));
                int size = ring == 1 ? 2 : 1;
                g.fill(x, y, x + size, y + size, i < count * t ? (ring == 1 ? theme().accent : theme().muted) : theme().border);
            }
        }
        for (int i = -11; i <= 11; i++) {
            int span = (11 - Math.abs(i)) / 3;
            g.fill(cx - span, center + i, cx + span + 1, center + i + 1, i < 0 ? theme().light : theme().accent);
        }
        g.fill(cx - 9, center, cx + 10, center + 1, theme().light);
        if (t > .83) {
            int alpha = (int) (255 * LinkFlight.smooth(.83, 1, t)) << 24;
            g.pose().pushMatrix().translate(cx, cy - 18).scale(2f);
            g.centeredText(font, "N E U R O N", 0, 0, alpha | (theme().light & 0xffffff));
            g.pose().popMatrix();
            g.centeredText(font, minecraft.allowsMultiplayer() ? "LINK READY" : "Cartridges unavailable",
                    cx, cy + 6, alpha | (theme().accent & 0xffffff));
        }
        super.extractRenderState(g);
    }
}
