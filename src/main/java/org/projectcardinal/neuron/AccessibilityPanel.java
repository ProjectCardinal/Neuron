package org.projectcardinal.neuron;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonLinks;
import net.minecraft.world.flag.FeatureFlags;
import org.projectcardinal.neuron.PlayerRig.Target;

public final class AccessibilityPanel extends RigScreen {
    private enum Group {
        VISION("Vision", Target.EYE), AUDIO("Hearing & speech", Target.EAR),
        MOTION("Motion", Target.LEG), CHAT("Chat & text", Target.MOUTH),
        INTERFACE("Interface", Target.HAND);

        final String label;
        final Target part;
        Group(String label, Target part) { this.label = label; this.part = part; }
    }

    private final PreviewMotion motion = new PreviewMotion(System.nanoTime());
    private final List<OptionInstance.OptionInstanceSliderButton<?>> sliders = new ArrayList<>();
    private Group group;

    public AccessibilityPanel(Screen parent) {
        super(parent, "ACCESSIBILITY");
    }

    @Override void controls() {
        // Resizing also rebuilds widgets, without navigating away from the category.
        applySliders();
        narratorButton = null;
        if (group == null) {
            for (Group item : Group.values()) {
                nav(item.ordinal(), item.label, item.part, () -> {
                    group = item;
                    rebuildWidgets();
                });
            }
            nav(5, "Controls", Target.ARM, () -> minecraft.gui.setScreen(new ControlsPanel(this)));
            nav(6, "Help", Target.HEAD, () -> ConfirmLinkScreen.confirmLinkNow(this, CommonLinks.ACCESSIBILITY_HELP));
        } else {
            button("<  " + group.label, left, row(0), panelWidth, true, this::onClose);
            details();
        }
        button(group == null ? "Back" : "All categories", left, row(7), panelWidth, false, this::onClose);
    }

    private void details() {
        var o = minecraft.options;
        switch (group) {
            case VISION -> {
                var contrast = option(1, o.highContrast(), Target.EYE);
                if (!minecraft.getResourcePackRepository().getAvailableIds().contains("high_contrast")) {
                    contrast.active = false;
                    contrast.setTooltip(Tooltip.create(Component.translatable("options.accessibility.high_contrast.error.tooltip")));
                }
                option(2, o.highContrastBlockOutline(), Target.EYE);
                option(3, o.hideLightningFlash(), Target.EYE);
                option(4, o.darknessEffectScale(), Target.EYE);
                option(5, o.glintSpeed(), Target.HAND);
                option(6, o.glintStrength(), Target.HAND);
            }
            case AUDIO -> {
                var narrator = option(1, o.narrator(), Target.MOUTH);
                if (narrator instanceof CycleButton<?> cycle) {
                    @SuppressWarnings("unchecked")
                    var status = (CycleButton<net.minecraft.client.NarratorStatus>) cycle;
                    narratorButton = status;
                }
                narrator.active = minecraft.getNarrator().isActive();
                option(2, o.narratorHotkey(), Target.HAND);
                option(3, o.showSubtitles(), Target.EAR);
            }
            case MOTION -> {
                option(1, o.bobView(), Target.LEG);
                option(2, o.screenEffectScale(), Target.HEAD);
                option(3, o.fovEffectScale(), Target.EYE);
                option(4, o.damageTiltStrength(), Target.CHEST);
                option(5, o.panoramaSpeed(), Target.HEAD);
                option(6, o.rotateWithMinecart(), Target.LEG).active = minecraft.level != null
                        && minecraft.level.enabledFeatures().contains(FeatureFlags.MINECART_IMPROVEMENTS);
            }
            case CHAT -> {
                option(1, o.textBackgroundOpacity(), Target.EYE);
                option(2, o.backgroundForChatOnly(), Target.MOUTH);
                option(3, o.chatOpacity(), Target.MOUTH);
                option(4, o.chatLineSpacing(), Target.EYE);
                option(5, o.chatDelay(), Target.MOUTH);
            }
            case INTERFACE -> {
                option(1, o.menuBackgroundBlurriness(), Target.EYE);
                option(2, o.notificationDisplayTime(), Target.HAND);
                option(3, o.darkMojangStudiosBackground(), Target.HEAD);
                option(4, o.hideSplashTexts(), Target.HEAD);
            }
        }
    }

    // Use the original widgets for localized labels, narration, value ranges and callbacks.
    private AbstractWidget option(int index, OptionInstance<?> option, Target part) {
        var widget = option.createButton(minecraft.options, left, row(index), panelWidth);
        if (widget instanceof OptionInstance.OptionInstanceSliderButton<?> slider) sliders.add(slider);
        return link(addRenderableWidget(widget), part);
    }

    private void applySliders() {
        for (var slider : sliders) slider.applyUnsavedValue();
        sliders.clear();
    }

    private void flush() {
        applySliders();
        minecraft.options.save();
    }

    @Override PreviewMotion.Frame camera(Target target) {
        if (target == null && group != null) target = group.part;
        var focus = target == null ? PreviewMotion.Frame.SKELETON : switch (target) {
            case EYE, HEAD, EAR, MOUTH -> new PreviewMotion.Frame(1, 2.22f, target.x * .55f, 26);
            case LEG, RIGHT_LEG -> new PreviewMotion.Frame(1, 2, target.x, 7);
            case HAND, ARM, LEFT_ARM -> new PreviewMotion.Frame(1, 2.05f, target.x * .8f, 16);
            case CHEST, BACK -> new PreviewMotion.Frame(1, 1.85f, 0, 18);
        };
        return motion.sample(System.nanoTime(), focus, minecraft.options.screenEffectScale().get() == 0);
    }

    @Override public void onClose() {
        if (motion.leaving()) return;
        if (group != null) {
            flush();
            group = null;
            rebuildWidgets();
        } else if (minecraft.options.screenEffectScale().get() == 0) {
            super.onClose();
        } else {
            motion.exit(System.nanoTime());
            for (var child : children()) if (child instanceof AbstractWidget widget) widget.active = false;
        }
    }

    @Override public void tick() {
        super.tick();
        if (motion.done(System.nanoTime())) super.onClose();
    }

    @Override public void removed() { flush(); }
}
