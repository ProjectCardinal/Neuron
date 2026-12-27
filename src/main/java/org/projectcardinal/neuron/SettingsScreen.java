package org.projectcardinal.neuron;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.*;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen;
import net.minecraft.network.chat.Component;
import static org.projectcardinal.neuron.PlayerRig.Target.*;

public final class SettingsScreen extends RigScreen {
    private final boolean more;

    public SettingsScreen(Screen parent) {
        this(parent, false);
    }

    private SettingsScreen(Screen parent, boolean more) {
        super(parent, more ? "MORE SETTINGS" : "SETTINGS");
        this.more = more;
    }

    @Override void controls() {
        var options = minecraft.options;
        var gui = minecraft.gui;
        if (!more) {
            nav(0, "Video", EYE, this::video);
            nav(1, "Sound", EAR, () -> gui.setScreen(new InputPanel(this, EAR)));
            nav(2, "Mouse", ARM, () -> gui.setScreen(new InputPanel(this, ARM)));
            nav(3, "Controls", HAND, () -> gui.setScreen(new ControlsPanel(this)));
            nav(4, "Skin", CHEST, () -> gui.setScreen(new SkinPanel(this)));
            nav(5, "Accessibility", LEG, () -> gui.setScreen(new AccessibilityPanel(this)));
            nav(6, "More settings", HEAD, () -> gui.setScreen(new SettingsScreen(this, true)));
            int half = (panelWidth - 4) / 2;
            link(button("Themes", left, row(7), half, false,
                    () -> gui.setScreen(new ThemeScreen(this))), EYE);
            button("Back", left + half + 4, row(7), panelWidth - half - 4, false, this::onClose);
        } else {
            link(addRenderableWidget(options.fov().createButton(options, left, row(0), panelWidth)), EYE);
            nav(1, "Language", MOUTH, () -> gui.setScreen(new LanguageSelectScreen(this, options, minecraft.getLanguageManager())));
            nav(2, "Chat", MOUTH, () -> gui.setScreen(new ChatOptionsScreen(this, options)));
            nav(3, "Resource packs", CHEST, () -> gui.setScreen(new PackSelectionScreen(
                    minecraft.getResourcePackRepository(), packs -> {
                        options.updateResourcePacks(packs);
                        gui.setScreen(this);
                    }, minecraft.getResourcePackDirectory(), Component.translatable("resourcePack.title"))));
            nav(4, "Online", HEAD, () -> gui.setScreen(new OnlineOptionsScreen(this, options)));
            nav(5, "Telemetry", HEAD, () -> gui.setScreen(new TelemetryInfoScreen(this, options)))
                    .active = minecraft.allowsTelemetry();
            nav(6, "Credits", HEAD, () -> gui.setScreen(new CreditsAndAttributionScreen(this)));
            button("Back", left, row(7), panelWidth, false, this::onClose);
        }
    }

    private void video() {
        if (FabricLoader.getInstance().isModLoaded("sodium")) {
            minecraft.gui.setScreen(net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen.createScreen(this));
        } else {
            minecraft.gui.setScreen(new VideoSettingsScreen(this, minecraft, minecraft.options));
        }
    }

    @Override public void removed() { minecraft.options.save(); }
}
