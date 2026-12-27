package org.projectcardinal.neuron.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import org.projectcardinal.neuron.Atmosphere;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
abstract class WeatherMixin {
    @Inject(method="extractRenderState", at=@At("TAIL"))
    private void neuron$weather(ClientLevel level, float partial, Vec3 pos, WeatherRenderState state, CallbackInfo ci) {
        if (Atmosphere.replaceWeather()) state.reset();
    }
}
