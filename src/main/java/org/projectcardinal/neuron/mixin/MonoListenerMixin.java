package org.projectcardinal.neuron.mixin;

import org.projectcardinal.neuron.MixDesk;
import org.projectcardinal.neuron.MonoAudio;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import com.mojang.blaze3d.audio.Listener;
import com.mojang.blaze3d.audio.ListenerTransform;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Listener.class)
abstract class MonoListenerMixin {
    @Shadow public abstract ListenerTransform getTransform();
    @Inject(method="update", at=@At("TAIL"))
    private void neuron$listen(CallbackInfo ci) {
        if (MixDesk.mono) MonoAudio.listener(getTransform().position());
    }
}
