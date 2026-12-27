package org.projectcardinal.neuron.mixin;

import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.projectcardinal.neuron.Atmosphere;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
abstract class FogMixin {
    @Inject(method="setupFog", at=@At("RETURN"))
    private void neuron$fog(CallbackInfoReturnable<FogData> cir) {
        Atmosphere.fog(cir.getReturnValue());
    }
}
