package org.projectcardinal.neuron.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.projectcardinal.neuron.FieldJournal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class DropGuardMixin {
    @Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
    private void neuronDrop(LocalPlayer player, boolean all, CallbackInfo ci) {
        if (FieldJournal.guard(player.getInventory().getSelectedItem())) ci.cancel();
    }

    @Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
    private void neuronThrow(int id, int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
        if (FieldJournal.guardClick(player, slot, input)) ci.cancel();
    }
}
