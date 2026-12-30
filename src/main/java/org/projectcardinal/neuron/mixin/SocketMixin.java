package org.projectcardinal.neuron.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.projectcardinal.neuron.Wardrobe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CapeLayer.class)
abstract class SocketMixin {
    @Inject(method="submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V", at=@At("HEAD"), cancellable=true)
    private void neuron$gear(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState state, float a, float b, CallbackInfo ci) {
        if (Wardrobe.submit(((CapeLayer)(Object)this).getParentModel(),state,pose,nodes,light)) ci.cancel();
    }
}
