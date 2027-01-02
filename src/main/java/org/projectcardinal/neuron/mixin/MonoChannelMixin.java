package org.projectcardinal.neuron.mixin;

import org.projectcardinal.neuron.MixDesk;
import org.projectcardinal.neuron.MonoAudio;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import com.mojang.blaze3d.audio.Channel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Channel.class)
abstract class MonoChannelMixin {
    @Shadow @Final private int source;

    @Inject(method="setSelfPosition", at=@At("HEAD"), cancellable=true)
    private void neuron$position(Vec3 at, CallbackInfo ci) {
        if (MixDesk.mono) {
            MonoAudio.position(source, at);
            ci.cancel();
        }
    }
    @ModifyVariable(method="setRelative", at=@At("HEAD"), argsOnly=true, ordinal=0)
    private boolean neuron$relative(boolean value) {
        if (!MixDesk.mono) return value;
        MonoAudio.relative(source, value);
        return true;
    }
    @Inject(method="destroy", at=@At("HEAD"))
    private void neuron$release(CallbackInfo ci) {
        MonoAudio.forget(source);
    }
}
