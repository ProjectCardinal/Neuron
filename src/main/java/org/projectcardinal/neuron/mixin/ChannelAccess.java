package org.projectcardinal.neuron.mixin;

import java.util.Map;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SoundEngine.class)
public interface ChannelAccess {
    @Accessor("instanceToChannel") Map<?,?> neuronChannels();
}
