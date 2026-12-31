package org.projectcardinal.neuron.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.projectcardinal.neuron.FieldMenu;
import org.projectcardinal.neuron.Stage;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Inject(method="alignWithEntity", at=@At("TAIL"))
    private void neuron$frame(float partial, CallbackInfo ci) {
        double[] f = Stage.camera(partial);
        if (f != null) {
            setPosition(f[0],f[1],f[2]);
            setRotation((float)f[3],(float)f[4]);
        } else if (Minecraft.getInstance().gui.screen() instanceof FieldMenu menu) {
            // alignWithEntity rebuilds the base pose every frame. Never steer the player.
            Camera camera = (Camera)(Object)this;
            var drift = menu.eyeMotion();
            setRotation(camera.yRot() + drift.getYaw(), camera.xRot() + drift.getPitch());
        }
    }
}
