package org.projectcardinal.neuron.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.projectcardinal.neuron.LinkScreen;
import org.projectcardinal.neuron.ServersScreen;
import org.projectcardinal.neuron.SettingsScreen;
import org.projectcardinal.neuron.AccessibilityPanel;
import org.projectcardinal.neuron.SkinPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Gui.class)
abstract class MenuMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen neuron$menu(Screen screen) {
        if (screen instanceof net.minecraft.client.gui.screens.DeathScreen) {
            return org.projectcardinal.neuron.FractureScreen.replace(screen);
        }
        if (screen != null && screen.getClass() == AccessibilityOptionsScreen.class) {
            return new AccessibilityPanel(((OptionsParent) screen).neuronParent());
        }
        if (screen != null && screen.getClass() == SkinCustomizationScreen.class) {
            return new SkinPanel(((OptionsParent) screen).neuronParent());
        }
        if (screen != null && screen.getClass() == OptionsScreen.class) {
            return new SettingsScreen(((OptionsScreen) screen).getLastScreen());
        }
        if (screen instanceof TitleScreen || screen instanceof SelectWorldScreen
                || (screen == null && Minecraft.getInstance().level == null)) return new LinkScreen();
        if (screen instanceof JoinMultiplayerScreen || screen instanceof SafetyScreen) return new ServersScreen();
        return screen;
    }
}
