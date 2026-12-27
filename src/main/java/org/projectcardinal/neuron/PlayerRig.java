package org.projectcardinal.neuron;

import static org.projectcardinal.neuron.ThemePreference.theme;

import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** Profile preview and attachment points in Minecraft skin pixels, measured from the feet. */
final class PlayerRig {
    enum Target {
        EYE(2, 27, 4), EAR(-4, 27, 0), MOUTH(0, 25, 4), HEAD(0, 31, 3),
        ARM(-6, 17, 2), HAND(-6, 13, 2), CHEST(0, 20, 2), LEG(2, 7, 2),
        LEFT_ARM(6, 17, 2), RIGHT_LEG(-2, 7, 2), BACK(0, 17, -3);

        final int x, y, z;
        Target(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
    }

    private static final Identifier HALO = Identifier.fromNamespaceAndPath("neuron", "textures/gui/halo.png");
    private static final Identifier ORBIT = Identifier.fromNamespaceAndPath("neuron", "textures/gui/orbit.png");
    static final float YAW = 34;
    private static final float PITCH = -15;
    private final Minecraft client;
    private final Supplier<PlayerSkin> skin;
    private final PreviewModel slim, wide;
    private float rotation;
    private PreviewMotion.Frame frame;
    private final int cx, top, height;
    private final float scale;

    PlayerRig(Minecraft client, int cx, int top, int height) {
        this.client = client;
        this.cx = cx;
        this.top = top;
        this.height = height;
        scale = height * .95f / 34;
        skin = client.getSkinManager().createLookup(client.getGameProfile(), true);
        var models = client.getEntityModels();
        slim = new PreviewModel(models, true);
        wide = new PreviewModel(models, false);
    }

    boolean hasCape() { return skin.get().cape() != null; }

    void draw(GuiGraphicsExtractor g, double time, PreviewMotion.Frame frame, float rotation) {
        this.frame = frame;
        this.rotation = rotation;
        int ground = top + height - Math.round(2 * scale);
        int r = Math.round(13 * scale);
        light(g, HALO, cx, top + height / 2, height, height + 30, Theme.alpha(theme().glow, 0x48));
        light(g, HALO, cx, ground, 3 * r, r, Theme.alpha(theme().accent, 0x99));
        light(g, ORBIT, cx, ground, 2 * r, r / 2, theme().accent);
        light(g, ORBIT, cx, ground, 2 * r - 14, r / 2 - 4, Theme.alpha(theme().accent, 0x99));
        for (int i = 0; i < 64; i++) {
            double a = 2 * Math.PI * i / 64 + time * .18;
            int x = cx + (int) Math.round(Math.cos(a) * (r + 4));
            int y = ground + (int) Math.round(Math.sin(a) * (r / 4 + 2));
            g.fill(x, y, x + (i % 8 == 0 ? 3 : 1), y + 1, i % 8 == 0 ? theme().light : Theme.alpha(theme().accent, 0x88));
        }
        PlayerSkin profile = skin.get();
        PreviewModel model = profile.model() == PlayerModelType.SLIM ? slim : wide;
        model.update(client.options, profile, frame);
        g.skin(model, profile.body().texturePath(), 16 * scale, PITCH, rotation, -1.0625f,
                cx - height / 2, top, cx + height / 2, top + height);
    }

    void link(GuiGraphicsExtractor g, Target target, int edge, int row, double time) {
        double yaw = Math.toRadians(rotation), pitch = Math.toRadians(-PITCH);
        double lateral = target.x;
        if (Math.abs(lateral) == 6 && skin.get().model() == PlayerModelType.SLIM) {
            lateral -= Math.signum(lateral) * .5 * (1 - frame.bones());
        }
        lateral -= frame.x();
        float unit = scale * frame.zoom();
        double depth = target.z * Math.cos(yaw) - lateral * Math.sin(yaw);
        int x = cx + (int) Math.round(unit * (lateral * Math.cos(yaw) + target.z * Math.sin(yaw)));
        int y = top + height / 2 + (int) Math.round(unit * ((frame.y() - target.y) * Math.cos(pitch) + depth * Math.sin(pitch)));
        if (y < top || y > top + height || Math.abs(x - cx) > height / 2) return;
        int elbow = x + Math.max(8, (edge - x) / 3);
        int bend = target == Target.EAR ? y + Math.round(3.5f * scale) : y;
        segment(g, x, y, elbow, bend);
        segment(g, elbow, bend, edge - 11, row);
        segment(g, edge - 11, row, edge, row);
        light(g, HALO, x, y, 26, 26, Theme.alpha(theme().glow, 0xdf));
        int radius = 4 + (int) Math.round(Math.sin(time * 4));
        g.pose().pushMatrix().translate(x, y).rotate((float) (Math.PI / 4));
        g.outline(-radius, -radius, radius * 2, radius * 2, theme().accent);
        g.pose().popMatrix();
        g.fill(x - 1, y - 1, x + 1, y + 1, 0xffffffff);
        g.fill(edge - 3, row - 2, edge + 1, row + 2, theme().light);
    }

    static void segment(GuiGraphicsExtractor g, int x, int y, int endX, int endY) {
        int dx = endX - x, dy = endY - y, length = (int) Math.ceil(Math.hypot(dx, dy));
        g.pose().pushMatrix().translate(x, y).rotate((float) Math.atan2(dy, dx));
        g.fill(0, -3, length, 3, Theme.alpha(theme().glow, 0x15));
        g.fill(0, -2, length, 2, Theme.alpha(theme().glow, 0x44));
        g.fill(0, -1, length, 1, theme().glow);
        g.fill(0, -1, length, 0, theme().light);
        g.pose().popMatrix();
    }

    private static void light(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, int color) {
        g.blit(GuiPipeline.TEXTURED, id, x - w / 2, y - h / 2, 0, 0, w, h, w, h, color);
    }
}
