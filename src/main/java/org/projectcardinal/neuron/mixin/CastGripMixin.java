package org.projectcardinal.neuron.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.projectcardinal.neuron.Wardrobe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class CastGripMixin {
    @Inject(method="submitArmWithItem", at=@At(value="INVOKE",
        target="Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void neuronGrip(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float partial,
            float pitch, InteractionHand hand, float swing, ItemStack item, float equip, PoseStack pose,
            SubmitNodeCollector nodes, int light, CallbackInfo ci) {
        if (player.avatarRenderState != null && hands.attackHand == hand)
            Wardrobe.captureGrip(player.avatarRenderState, pose, true);
    }

    @Inject(method="submitPlayerHand", at=@At("HEAD"))
    private void neuronFist(PoseStack pose, SubmitNodeCollector nodes, int light, HumanoidArm arm,
            PlayerRenderState player, CallbackInfo ci) {
        var avatar = player.avatarRenderState;
        if (avatar != null && avatar.mainArm == arm && avatar.getMainHandItemState().isEmpty()) {
            pose.pushPose();
            try {
                pose.translate(arm == HumanoidArm.RIGHT ? -.31f : .31f, .7f, 0f);
                Wardrobe.captureGrip(avatar, pose, true);
            } finally {
                pose.popPose();
            }
        }
    }
}
