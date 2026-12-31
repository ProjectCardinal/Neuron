package org.projectcardinal.neuron.mixin;

import net.caffeinemc.mods.sodium.client.config.structure.OptionPage;
import net.minecraft.client.gui.screens.Screen;
import org.projectcardinal.neuron.VideoPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Route Sodium's factory (including add-on shortcuts) through Neuron. Leave recovery dialogs alone. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen", remap = false)
abstract class SodiumMenuMixin {
    @Inject(method = "createScreen(Lnet/minecraft/client/gui/screens/Screen;Lnet/caffeinemc/mods/sodium/client/config/structure/OptionPage;)Lnet/minecraft/client/gui/screens/Screen;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private static void neuron$video(Screen parent, OptionPage page, CallbackInfoReturnable<Screen> cir) {
        if (cir.getReturnValue() != null && cir.getReturnValue().getClass().getName().equals(
                "net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen")) {
            cir.setReturnValue(new VideoPanel(parent, page));
        }
    }
}
