package org.projectcardinal.neuron.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import org.projectcardinal.neuron.Wardrobe;
import org.projectcardinal.neuron.Stage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HandMixin {
    @Inject(method="applyItemSwingAnimation", at=@At("TAIL"))
    private void neuron$swing(InteractionHand hand,float progress,PoseStack pose,LivingEntity.SwingDescription swing,int sign,HumanoidArm arm,CallbackInfo ci) {
        if (swing!=null && hand==swing.hand()) Wardrobe.firstPerson(pose,progress,arm);
    }
    @Inject(method="submitHandsWithItems", at=@At("HEAD"), cancellable=true)
    private void neuron$movie(CallbackInfo ci) {
        if (Stage.INSTANCE.getFilming()) ci.cancel();
    }
}
