package org.projectcardinal.neuron.mixin;

import org.projectcardinal.neuron.HandTint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="net.irisshaders.iris.pathways.HandRenderer",remap=false)
abstract class IrisHandMixin {
    @Inject(method={"renderSolid","renderTranslucent"},at=@At(value="INVOKE",
        target="Lcom/mojang/blaze3d/systems/RenderSystem;backupProjectionMatrix()V"),require=0)
    private void neuron$beforeHands(CallbackInfo ci) { HandTint.beforeIris(); }

    @Inject(method={"renderSolid","renderTranslucent"},at=@At(value="INVOKE",
        target="Lcom/mojang/blaze3d/systems/RenderSystem;restoreProjectionMatrix()V"),require=0)
    private void neuron$afterHands(CallbackInfo ci) { HandTint.afterIris(); }
}
