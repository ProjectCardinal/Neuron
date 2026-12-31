package org.projectcardinal.neuron.mixin;

import java.util.List;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.renderer.PostChain;
import org.projectcardinal.neuron.HandTint;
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
    @Shadow @Final private List<PostChain> appliedPostEffects;
    @Shadow @Final private RenderTarget mainRenderTarget;
    @Shadow @Final private RenderTarget hud3DTarget;
    @Shadow @Final private CrossFrameResourcePool resourcePool;

    @Inject(method="renderLevel",at=@At("HEAD"))
    private void neuron$startTint(CallbackInfo ci) {
        for (var effect : appliedPostEffects) if (effect.id().getNamespace().equals("projectcardinal")) {
            HandTint.begin(mainRenderTarget,hud3DTarget,resourcePool);
            break;
        }
    }

    @WrapOperation(method="applyPostEffects",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/renderer/PostChain;process(Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;)V"))
    private void neuron$saveHandColor(PostChain chain,RenderTarget target,GraphicsResourceAllocator pool,Operation<Void> call) {
        HandTint.beforeEffect(chain);
        call.call(chain,target,pool);
    }

    @Inject(method="applyPostEffects",at=@At("RETURN"))
    private void neuron$finishTint(CallbackInfo ci) { HandTint.finish(); }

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
