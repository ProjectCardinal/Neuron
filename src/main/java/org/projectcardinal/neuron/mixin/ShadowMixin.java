package org.projectcardinal.neuron.mixin;

import org.projectcardinal.neuron.ProjectionMarker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class ShadowMixin {
    @Inject(method="extractShadow", at=@At("RETURN"))
    private void neuron$grid(EntityRenderState state, Minecraft client, Level level, CallbackInfo ci) {
        if (!(state instanceof ProjectionMarker local) || !local.neuronLocal() || state.shadowRadius <= 0) return;
        // Each projected shadow has 64 texels across its diameter. Leave the model and hit box untouched.
        final float step=state.shadowRadius/32f;
        state.shadowPieces.replaceAll(p -> new EntityRenderState.ShadowPiece(
            Math.round(p.relativeX()/step)*step,p.relativeY(),Math.round(p.relativeZ()/step)*step,
            p.shapeBelow(),p.alpha()));
    }
}
