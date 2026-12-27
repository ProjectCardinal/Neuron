package org.projectcardinal.neuron;

import static org.projectcardinal.neuron.ThemePreference.theme;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.projectcardinal.neuron.PlayerRig.Target;

public final class SkinPanel extends RigScreen {
    private final SkinRotation preview = new SkinRotation();
    private boolean turning;
    private Button mainHand;

    public SkinPanel(Screen parent) {
        super(parent, "SKIN");
    }

    @Override void controls() {
        var o = minecraft.options;
        turning = false;
        int i = 0;
        for (var part : PlayerModelPart.values()) {
            Target target = switch (part) {
                case CAPE -> Target.BACK;
                case HAT -> Target.HEAD;
                case JACKET -> Target.CHEST;
                case LEFT_SLEEVE -> Target.LEFT_ARM;
                case RIGHT_SLEEVE -> Target.ARM;
                case LEFT_PANTS_LEG -> Target.LEG;
                case RIGHT_PANTS_LEG -> Target.RIGHT_LEG;
            };
            link(addRenderableWidget(new Button(left, row(i++), panelWidth, step - 3, label(part), b -> {
                o.setModelPart(part, !o.isModelPartEnabled(part));
                b.setMessage(label(part));
            }, text -> text.get()) {
                @Override protected void extractContents(GuiGraphicsExtractor g) {
                    boolean enabled = o.isModelPartEnabled(part);
                    boolean hot = isHovered() || (isFocused() && minecraft.getLastInputType().isKeyboard());
                    int x = getX(), y = getY(), w = getWidth(), h = getHeight(), mid = y + h / 2;
                    g.fill(x, y, x + w, y + h, hot ? theme().hover : theme().panel);
                    g.outline(x, y, w, h, hot ? theme().accent : theme().border);
                    g.fill(x, y + 4, x + 2, y + h - 4, enabled ? theme().accent : theme().muted);
                    drawLabel(g, part.getName().getString(), x + 3, mid - 4, w - 58, theme().text);
                    g.text(font, enabled ? "ON" : "OFF", x + w - 48, mid - 4, enabled ? theme().accent : theme().muted, false);
                    int sx = x + w - 26;
                    g.fill(sx, mid - 4, sx + 18, mid + 4, enabled ? theme().glow : theme().border);
                    int knob = sx + (enabled ? 11 : 1);
                    g.fill(knob, mid - 3, knob + 6, mid + 3, enabled ? theme().text : theme().muted);
                }
            }), target);
        }
        int w = panelWidth - 46;
        mainHand = button(handLabel(), left, row(7), w, false, () -> {
            o.mainHand().set(o.mainHand().get() == HumanoidArm.LEFT ? HumanoidArm.RIGHT : HumanoidArm.LEFT);
            updateHand();
        });
        updateHand();
        button("Back", left + w + 4, row(7), 42, false, this::onClose);
        button("<", cx - 56, row(7), 24, false, () -> preview.turn(-45));
        button("Front", cx - 28, row(7), 56, false, () -> preview.set(0));
        button(">", cx + 32, row(7), 24, false, () -> preview.turn(45));
    }

    private void updateHand() {
        mainHand.setMessage(Component.literal(handLabel()));
        link(mainHand, minecraft.options.mainHand().get() == HumanoidArm.RIGHT ? Target.HAND : Target.LEFT_ARM);
    }

    private Component label(PlayerModelPart part) {
        return part.getName().copy().append(minecraft.options.isModelPartEnabled(part) ? " ON" : " OFF");
    }

    private String handLabel() {
        return "Main hand  " + (minecraft.options.mainHand().get() == HumanoidArm.RIGHT ? "Right" : "Left");
    }

    @Override float rotation(Target target, boolean reducedMotion) {
        return preview.sample(turning ? null : target, System.nanoTime(), reducedMotion);
    }
    @Override int previewHeight() { return Math.min(super.previewHeight(), row(7) - 52); }
    @Override int previewTop() { return (row(7) + 40 - span) / 2; }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.centeredText(font, rig.hasCape() ? "Drag to rotate" : "Drag to rotate  /  No cape", cx, 34, theme().muted);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (event.isLeftMouse() && event.x() < left && event.y() >= 40 && event.y() < row(7)) {
            preview.stop();
            turning = true;
            return true;
        }
        return super.mouseClicked(event, twice);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!turning) return super.mouseDragged(event, dx, dy);
        preview.turn((float) (dx * 360 / span));
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        turning = false;
        return super.mouseReleased(event);
    }

    @Override public void removed() { minecraft.options.save(); }
}
