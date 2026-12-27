package org.projectcardinal.neuron.mixin

import net.minecraft.client.player.LocalPlayer
import net.minecraft.resources.Identifier
import org.projectcardinal.neuron.ScenePlayer
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable

@Mixin(LocalPlayer::class)
abstract class AtmosphereMixin {
    @Inject(method = ["getActivePostEffects"], at = [At("RETURN")], cancellable = true)
    private fun addAtmosphere(cir: CallbackInfoReturnable<List<Identifier>>) {
        val id = ScenePlayer.activeEffect() ?: return
        if (id !in cir.returnValue) cir.returnValue = cir.returnValue + id
    }
}
