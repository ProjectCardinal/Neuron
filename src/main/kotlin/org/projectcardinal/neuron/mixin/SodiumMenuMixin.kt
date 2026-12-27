@file:JvmName("SodiumMenuMixin")
@file:Pseudo
@file:Mixin(targets = ["net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen"], remap = false)

package org.projectcardinal.neuron.mixin

import net.caffeinemc.mods.sodium.client.config.structure.OptionPage
import net.minecraft.client.gui.screens.Screen
import org.projectcardinal.neuron.VideoPanel
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.Pseudo
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable

/** Keep Sodium's recovery dialogs intact when redirecting its settings factory. */
@Inject(
    method = ["createScreen(Lnet/minecraft/client/gui/screens/Screen;Lnet/caffeinemc/mods/sodium/client/config/structure/OptionPage;)Lnet/minecraft/client/gui/screens/Screen;"],
    at = [At("RETURN")],
    cancellable = true,
    require = 0
)
private fun video(parent: Screen, page: OptionPage?, cir: CallbackInfoReturnable<Screen>) {
    if (cir.returnValue?.javaClass?.name == "net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen") {
        cir.returnValue = VideoPanel(parent, page)
    }
}
