package org.projectcardinal.neuron.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import org.projectcardinal.neuron.Atmosphere;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
abstract class AtmosphereMixin {
    @Inject(method = "getActivePostEffects", at = @At("RETURN"), cancellable = true)
    private void neuron$effect(CallbackInfoReturnable<List<Identifier>> cir) {
        var extra = Atmosphere.effects();
        if (extra.isEmpty()) return;
        var combined = new ArrayList<>(cir.getReturnValue());
        for (Identifier id : extra) if (!combined.contains(id)) combined.add(id);
        cir.setReturnValue(combined);
    }
}
