package org.projectcardinal.neuron;

import static org.projectcardinal.neuron.ThemePreference.theme;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

/** Rebinds the actual Minecraft mappings, including those registered by other mods. */
final class ControlsPanel extends DeckScreen {
    private static final String[] ROWS = {"1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM"};
    private static final int PAGE = 6;
    private final Screen parent;
    private final List<Button> buttons = new ArrayList<>();
    private KeyMapping[] bindings;
    private KeyMapping editing;
    private int page, left, top, panelWidth;
    private boolean behavior;

    ControlsPanel(Screen parent) {
        super("CONTROLS");
        this.parent = parent;
    }

    @Override protected void init() {
        bindings = minecraft.options.keyMappings.clone();
        Arrays.sort(bindings);
        buttons.clear();
        panelWidth = Math.clamp(width * 42 / 100, 142, 240);
        left = width - panelWidth - 12;
        top = (height - 196) / 2 + 12;
        int half = (panelWidth - 4) / 2;
        button("Bindings", left, top, half, !behavior, () -> mode(false));
        button("Behavior", left + half + 4, top, half, behavior, () -> mode(true));
        if (behavior) {
            var o = minecraft.options;
            List<OptionInstance<?>> options = new ArrayList<>(List.of(o.toggleCrouch(), o.toggleSprint(),
                    o.toggleAttack(), o.toggleUse(), o.autoJump(), o.sprintWindow(), o.quitShortcuts(), o.operatorItemsTab()));
            if (net.minecraft.util.Util.getPlatform() == net.minecraft.util.Util.OS.OSX) options.add(o.ctrlClickEmulatesRightClick());
            for (int i = 0; i < PAGE && first() + i < options.size(); i++) {
                addRenderableWidget(options.get(first() + i).createButton(o, left, row(i), panelWidth));
            }
            navigation(options.size());
        } else {
            for (int i = 0; i < PAGE && first() + i < bindings.length; i++) {
                KeyMapping key = bindings[first() + i];
                String name = Component.translatable(key.getName()).getString();
                String value = key.getTranslatedKeyMessage().getString();
                boolean conflict = !key.isUnbound() && Arrays.stream(bindings).anyMatch(k -> k != key && k.same(key));
                String suffix = font.plainSubstrByWidth(value, panelWidth / 3);
                String label = font.plainSubstrByWidth(name, panelWidth - font.width(suffix) - 39) + "  " + suffix;
                Button bind = button(key == editing ? "Press a key..." : label, left, row(i),
                        panelWidth - 24, key == editing, () -> { editing = key; rebuildWidgets(); });
                bind.setTooltip(Tooltip.create(Component.literal(name + "  " + value +
                        (conflict ? " (shared binding)" : ""))));
                buttons.add(bind);
                button("R", left + panelWidth - 20, row(i), 20, false, () -> bind(key, key.getDefaultKey()))
                        .setTooltip(Tooltip.create(Component.literal("Restore default")));
            }
            navigation(bindings.length);
        }
    }

    private int first() { return page * PAGE; }
    private int row(int i) { return top + 24 + i * 24; }
    private void mode(boolean next) { behavior = next; page = 0; rebuildWidgets(); }

    private void navigation(int count) {
        button("<", left, row(PAGE), 22, false, () -> turn(-1)).active = page > 0;
        button("Back", left + 26, row(PAGE), panelWidth - 52, false, this::onClose);
        button(">", left + panelWidth - 22, row(PAGE), 22, false, () -> turn(1)).active = first() + PAGE < count;
        pages = (count + PAGE - 1) / PAGE;
    }

    private int pages;

    private void turn(int direction) {
        if (page + direction < 0 || page + direction >= pages) return;
        page += direction;
        rebuildWidgets();
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (editing == null && vertical != 0) turn(vertical > 0 ? -1 : 1);
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (editing == null) return super.mouseClicked(event, twice);
        bind(editing, InputConstants.Type.MOUSE.getOrCreate(event.button()));
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (editing == null) return super.keyPressed(event);
        if (event.isEscape()) {
            editing = null;
            rebuildWidgets();
        } else if (event.input() == InputConstants.KEY_BACKSPACE) bind(editing, InputConstants.UNKNOWN);
        else {
            var key = InputConstants.getKey(event);
            if (!key.equals(InputConstants.UNKNOWN)) bind(editing, key);
        }
        return true;
    }

    private void bind(KeyMapping key, InputConstants.Key value) {
        key.setKey(value);
        KeyMapping.resetMapping();
        editing = null;
        minecraft.options.save();
        rebuildWidgets();
    }

    @Override public void removed() { minecraft.options.save(); }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        int cx = left / 2, cy = height / 2 + 4;
        int selected = -1;
        for (int i = 0; i < buttons.size(); i++) {
            var button = buttons.get(i);
            if (editing != null ? bindings[first() + i] == editing :
                    button.isHovered() || (button.isFocused() && minecraft.getLastInputType().isKeyboard())) {
                selected = i;
                break;
            }
        }
        var key = selected < 0 ? null : bindings[first() + selected];
        String code = key == null ? "" : key.saveString();
        String label = key == null ? "INPUT LAYOUT" : Component.translatable(key.getName()).getString();
        g.centeredText(font, font.plainSubstrByWidth(label, left - 12), cx, top + 5, theme().text);
        g.centeredText(font, (page + 1) + " / " + pages, width - 33, 12, theme().accent);
        float scale = Math.min((left - 14) / 222f, (height - 112) / 114f);
        Matrix3x2f plane = new Matrix3x2f().translate(cx, cy).scale(scale)
                .mul(new Matrix3x2f(1, -.12f, .35f, .86f, 0, 0)).translate(-94, -44);
        g.pose().pushMatrix().mul(plane);
        for (int i = 8; i > 0; i -= 2) g.outline(-3, i - 4, 195, 97, Theme.alpha(theme().glow, 0x55));
        g.fill(-3, -4, 192, 93, Theme.alpha(theme().hover, 0xbb));
        g.outline(-3, -4, 195, 97, theme().accent);
        Vector2f point = new Vector2f(94, 44);
        for (int r = 0; r < ROWS.length; r++) {
            for (int i = 0; i < ROWS[r].length(); i++) {
                char letter = ROWS[r].charAt(i);
                cap(g, 3 + 4 * r + i * 14, 2 + 17 * r, 13, String.valueOf(letter),
                        code.equals("key.keyboard." + Character.toLowerCase(letter)), point);
            }
        }
        cap(g, 3, 70, 28, "CTRL", code.equals("key.keyboard.left.control"), point);
        cap(g, 33, 70, 72, "SPACE", code.equals("key.keyboard.space"), point);
        cap(g, 107, 70, 38, "SHIFT", code.equals("key.keyboard.left.shift"), point);
        cap(g, 155, 21, 14, "L", code.equals("key.mouse.left"), point);
        cap(g, 171, 21, 14, "R", code.equals("key.mouse.right"), point);
        cap(g, 155, 38, 30, "M", code.equals("key.mouse.middle"), point);
        g.outline(155, 54, 30, 14, theme().glow);
        g.pose().popMatrix();
        if (selected >= 0) {
            plane.transformPosition(point);
            PlayerRig.segment(g, Math.round(point.x), Math.round(point.y), left, row(selected) + 10);
        }
        g.centeredText(font, editing == null ? "Scroll to browse" : "Esc cancels", cx, row(PAGE) - 7, theme().accent);
        g.centeredText(font, editing == null ? "R resets a binding" : "Backspace unbinds", cx, row(PAGE) + 7, theme().muted);
    }

    private void cap(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean hot, Vector2f point) {
        g.fill(x, y + 2, x + w, y + 17, theme().border);
        g.fill(x, y, x + w, y + 15, hot ? theme().accent : theme().panel);
        g.outline(x, y, w, 15, hot ? theme().text : theme().accent);
        g.text(font, label, x + (w - font.width(label)) / 2, y + 4, hot ? theme().top : theme().text, false);
        if (hot) point.set(x + w / 2f, y + 7);
    }
}
