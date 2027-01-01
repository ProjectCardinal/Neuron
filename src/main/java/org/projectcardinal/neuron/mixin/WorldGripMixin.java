package org.projectcardinal.neuron.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.projectcardinal.neuron.Wardrobe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class WorldGripMixin {
    @Inject(method="submitArmWithItem", at=@At(value="INVOKE",
        target="Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void neuronWorldGrip(ArmedEntityRenderState state, ItemStackRenderState model, ItemStack item,
            HumanoidArm arm, PoseStack pose, SubmitNodeCollector nodes, int light, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar && state.currentSwing != null) {
            boolean main = state.currentSwing.hand() == net.minecraft.world.InteractionHand.MAIN_HAND;
            if (main == (arm == state.mainArm)) Wardrobe.captureGrip(avatar, pose, false);
        }
    }
}
