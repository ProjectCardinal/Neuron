package org.projectcardinal.neuron.mixin;

import java.util.ArrayList;
import java.util.HashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.world.entity.Display;
import org.projectcardinal.neuron.ProjectionMarker;
import org.projectcardinal.neuron.ScenePlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets="net.minecraft.client.renderer.entity.DisplayRenderer$ItemDisplayRenderer")
abstract class ProjectionMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/Display$ItemDisplay;Lnet/minecraft/client/renderer/entity/state/ItemDisplayEntityRenderState;F)V",at=@At("RETURN"))
    private void neuron$depth(Display.ItemDisplay display, ItemDisplayEntityRenderState state, float delta, CallbackInfo ci) {
        boolean local=ScenePlayer.localDisplay(display);
        ((ProjectionMarker)(Object)state).neuronSetLocal(local);
        if(!local) return;
        var direction=Minecraft.getInstance().gameRenderer.mainCamera().position().subtract(display.position());
        if(direction.lengthSqr()>48*48) return;
        var layers=(ModelLayers)(Object)state.item;
        for(int i=0;i<layers.neuronActive();i++) {
            var layer=layers.neuronLayers()[i];
            var original=((LayerQuads)(Object)layer).neuronQuads();
            if(original==null || original.translucent().isEmpty() || original.all().size()>512) continue;
            var back=new ArrayList<BakedQuad>(original.translucent().size());
            var tints=layer.tintLayers();
            int size=tints.size();
            var faded=new HashMap<Integer,Integer>();
            for(var q:original.translucent()) {
                var n=q.direction();
                if(direction.x*n.getStepX()+direction.y*n.getStepY()+direction.z*n.getStepZ()>=0) {
                    back.add(q);
                    continue;
                }
                var m=q.materialInfo();
                int slot=faded.computeIfAbsent(m.tintIndex(),index->{
                    int rgba=index>=0 && index<size ? tints.getInt(index) : -1;
                    tints.add((rgba & 0xffffff) | (((rgba>>>24)*2/5)<<24));
                    return tints.size()-1;
                });
                var tint=new BakedQuad.MaterialInfo(m.sprite(),m.layer(),m.itemRenderType(),m.itemGlintRenderType(),
                    m.itemGlintSpecialRenderType(),slot,m.shadeDirectionOverride(),m.lightEmission());
                back.add(new BakedQuad(q.position0(),q.position1(),q.position2(),q.position3(),q.packedUV0(),
                        q.packedUV1(),q.packedUV2(),q.packedUV3(),n,tint));
            }
            if(!faded.isEmpty()) {
                var all=new ArrayList<>(original.solid());
                all.addAll(back);
                layer.setQuads(new ItemQuads(all,original.solid(),back));
            }
        }
    }
}
