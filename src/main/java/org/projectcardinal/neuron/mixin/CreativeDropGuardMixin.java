package org.projectcardinal.neuron.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.projectcardinal.neuron.FieldJournal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Creative inventory mutates its own slots before sending the drop to game mode. */
@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeDropGuardMixin {
    @Shadow private Slot destroyItemSlot;

    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void neuronCreativeDrop(SlotWidget widget, int id, int mouseButton, ContainerInput action, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        Slot slot = widget == null ? null : widget.slot();
        if (slot != null && slot == destroyItemSlot && action == ContainerInput.QUICK_MOVE) {
            if (FieldJournal.guardClear(player)) ci.cancel();
        } else if (slot != null && action == ContainerInput.THROW) {
            if (FieldJournal.guard(slot.getItem())) ci.cancel();
        } else if ((id == -999 || (slot != null && slot == destroyItemSlot))
                && (action == ContainerInput.PICKUP || action == ContainerInput.THROW)) {
            if (FieldJournal.guard(player.containerMenu.getCarried())) ci.cancel();
        }
    }
}
