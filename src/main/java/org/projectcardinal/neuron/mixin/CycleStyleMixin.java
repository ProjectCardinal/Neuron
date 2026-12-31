package org.projectcardinal.neuron.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CycleButton;
import org.projectcardinal.neuron.DeckScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CycleButton.class)
abstract class CycleStyleMixin {
    @Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
    private void neuron$drawOption(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof DeckScreen deck) {
            deck.drawOption(graphics, (CycleButton<?>) (Object) this, -1.0);
            ci.cancel();
        }
    }
}
