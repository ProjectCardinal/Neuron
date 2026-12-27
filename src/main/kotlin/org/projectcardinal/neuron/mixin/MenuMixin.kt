package org.projectcardinal.neuron.mixin

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen
import net.minecraft.client.gui.screens.options.OptionsScreen
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
import org.projectcardinal.neuron.AccessibilityPanel
import org.projectcardinal.neuron.LinkScreen
import org.projectcardinal.neuron.ServersScreen
import org.projectcardinal.neuron.SettingsScreen
import org.projectcardinal.neuron.SkinPanel
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.ModifyVariable

@Mixin(Gui::class)
abstract class MenuMixin {
    @ModifyVariable(method = ["setScreen"], at = [At("HEAD")], argsOnly = true)
    private fun routeMenu(screen: Screen?): Screen? = when {
        screen?.javaClass == AccessibilityOptionsScreen::class.java ->
            AccessibilityPanel((screen as OptionsParent).neuronParent())
        screen?.javaClass == SkinCustomizationScreen::class.java ->
            SkinPanel((screen as OptionsParent).neuronParent())
        screen?.javaClass == OptionsScreen::class.java -> SettingsScreen((screen as OptionsScreen).lastScreen)
        screen is TitleScreen || screen is SelectWorldScreen ||
            (screen == null && Minecraft.getInstance().level == null) -> LinkScreen()
        screen is JoinMultiplayerScreen || screen is SafetyScreen -> ServersScreen()
        else -> screen
    }
}
