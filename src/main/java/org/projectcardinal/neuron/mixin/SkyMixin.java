package org.projectcardinal.neuron.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.projectcardinal.neuron.Atmosphere;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
abstract class SkyMixin {
    @Inject(method="extractRenderState", at=@At("TAIL"))
    private void neuron$sky(ClientLevel level, float partial, Camera camera, SkyRenderState sky, CallbackInfo ci) {
        Atmosphere.sky(sky);
    }
}
