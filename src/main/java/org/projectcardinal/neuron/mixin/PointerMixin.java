package org.projectcardinal.neuron.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.world.item.BowItem;
import org.projectcardinal.neuron.PlayOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(MouseHandler.class)
abstract class PointerMixin {
    @ModifyArgs(method = "turnPlayer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void neuron$turn(Args args) {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        var o = PlayOptions.INSTANCE;
        var aiming = p.isScoping() || p.getUseItem().getItem() instanceof BowItem;
        double gain = (aiming ? o.getAimGain() : o.getFreeGain()) / 100.0;
        args.set(0, (double) args.get(0) * gain);
        args.set(1, (double) args.get(1) * gain);
    }

    @ModifyArgs(method = "onScroll", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/ScrollWheelHandler;onMouseScroll(DD)Lorg/joml/Vector2i;"))
    private void neuron$scroll(Args args) {
        var p = Minecraft.getInstance().player;
        if (p == null || p.isSpectator()) return;
        double gain = 100.0 / PlayOptions.INSTANCE.getWheel();
        args.set(0, (double) args.get(0) * gain);
        args.set(1, (double) args.get(1) * gain);
    }
}
