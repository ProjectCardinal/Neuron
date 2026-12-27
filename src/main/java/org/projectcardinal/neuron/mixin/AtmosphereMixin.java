package org.projectcardinal.neuron.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import org.projectcardinal.neuron.ScenePlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
abstract class AtmosphereMixin {
    @Inject(method = "getActivePostEffects", at = @At("RETURN"), cancellable = true)
    private void neuron$effect(CallbackInfoReturnable<List<Identifier>> cir) {
        Identifier id = ScenePlayer.activeEffect();
        if (id == null || cir.getReturnValue().contains(id)) return;
        var combined = new ArrayList<>(cir.getReturnValue());
        combined.add(id);
        cir.setReturnValue(combined);
    }
}
