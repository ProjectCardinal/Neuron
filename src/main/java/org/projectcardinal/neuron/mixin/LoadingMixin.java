package org.projectcardinal.neuron.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.projectcardinal.neuron.ConnectionState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ConnectScreen.class,LevelLoadingScreen.class})
abstract class LoadingMixin {
    @Inject(method="extractRenderState",at=@At("TAIL"))
    private void neuron$progress(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        ConnectionState.progress(graphics,(Object)this instanceof LevelLoadingScreen);
    }
}
