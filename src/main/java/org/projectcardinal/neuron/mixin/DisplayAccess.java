package org.projectcardinal.neuron.mixin;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface DisplayAccess {
    @Invoker("setShadowRadius") void neuronRadius(float radius);
    @Invoker("setShadowStrength") void neuronStrength(float strength);
}
