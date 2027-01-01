package org.projectcardinal.neuron.mixin;

import org.projectcardinal.neuron.ProjectionMarker;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import org.spongepowered.asm.mixin.*;

@Mixin(ItemDisplayEntityRenderState.class)
abstract class LocalProjectionMixin implements ProjectionMarker {
    @Unique private boolean neuron$local;
    @Override public boolean neuronLocal() { return neuron$local; }
    @Override public void neuronSetLocal(boolean value) { neuron$local=value; }
}
