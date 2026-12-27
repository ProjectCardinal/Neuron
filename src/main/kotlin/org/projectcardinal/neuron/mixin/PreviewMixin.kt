package org.projectcardinal.neuron.mixin

import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.gui.render.pip.GuiSkinRenderer
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.state.gui.pip.GuiSkinRenderState
import org.projectcardinal.neuron.PreviewModel
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

@Mixin(GuiSkinRenderer::class)
abstract class PreviewMixin {
    @Inject(
        method = ["renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/GuiSkinRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"],
        at = [At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/resources/Identifier;III)V"
        )],
        cancellable = true
    )
    private fun preview(state: GuiSkinRenderState, pose: PoseStack, collector: SubmitNodeCollector, ci: CallbackInfo) {
        val model = state.playerModel() as? PreviewModel ?: return
        model.submit(pose, collector, state.texture())
        ci.cancel()
    }
}
