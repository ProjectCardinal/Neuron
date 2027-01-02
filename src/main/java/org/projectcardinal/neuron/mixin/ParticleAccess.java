package org.projectcardinal.neuron.mixin;

import java.util.Queue;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ParticleEngine.class)
public interface ParticleAccess {
    @Accessor("trackingEmitters") Queue<?> neuronEmitters();
}
