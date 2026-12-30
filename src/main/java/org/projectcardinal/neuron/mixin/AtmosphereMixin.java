package org.projectcardinal.neuron.mixin;

import java.util.List;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.resources.Identifier;
import org.projectcardinal.neuron.Atmosphere;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GameRenderer.class, priority = 900)
abstract class AtmosphereMixin {
    @Shadow @Final private List<Identifier> requestedPostEffects;

    // Vanilla has now collected player and spectator effects. The world (including
    // Iris's final pass) renders before this list, while the HUD renders after it.
    @Inject(method = "update", at = @At("TAIL"), order = 1500)
    private void neuron$effect(DeltaTracker delta, CallbackInfo ci) {
        var server = Atmosphere.effects();
        if (server.isEmpty()) return;
        requestedPostEffects.removeAll(server);
        requestedPostEffects.addAll(server);
    }
}
