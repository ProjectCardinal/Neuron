package org.projectcardinal.neuron.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.projectcardinal.neuron.MixDesk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
abstract class SoundMixin {
    @Inject(method="play",at=@At("HEAD"),cancellable=true)
    private void neuron$gate(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> ci) {
        if (MixDesk.suppress(sound)) ci.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
    }
    @ModifyVariable(method="calculateVolume(FLnet/minecraft/sounds/SoundSource;)F",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private float neuron$level(float input) { return MixDesk.gain(input); }
    @Inject(method="calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F",at=@At("RETURN"),cancellable=true)
    private void neuron$occlude(SoundInstance sound, CallbackInfoReturnable<Float> ci) {
        float factor=MixDesk.wall(sound);
        if(factor<1) ci.setReturnValue(ci.getReturnValueF()*factor);
    }
}
