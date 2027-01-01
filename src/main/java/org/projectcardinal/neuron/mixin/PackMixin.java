package org.projectcardinal.neuron.mixin;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import org.projectcardinal.neuron.Gateway;
import org.projectcardinal.neuron.ConnectionState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class PackMixin {
    @Inject(method = "handleResourcePackPush", at = @At("HEAD"), cancellable = true)
    private void neuron$checkOffer(ClientboundResourcePackPushPacket offer, CallbackInfo ci) {
        ServerAccess access = (ServerAccess) this;
        if (!(access.neuronServer() instanceof Gateway server) || !server.allowsPack(offer.url(), offer.hash())) {
            ci.cancel();
            access.neuronConnection().disconnect(Component.literal("Unverified server or invalid resource pack offer."));
        } else {
            ConnectionState.INSTANCE.offer(offer.id(), offer.hash());
            org.projectcardinal.neuron.PackTransfer.INSTANCE.allow(offer.id().toString(), offer.hash(), offer.url());
            org.projectcardinal.neuron.CartridgeProfile.INSTANCE.offer(server.getEntry().address(), offer.hash());
        }
    }

    @Inject(method = "handleTransfer", at = @At("HEAD"), cancellable = true)
    private void neuron$noRedirect(CallbackInfo ci) {
        ci.cancel();
        ((ServerAccess) this).neuronConnection().disconnect(Component.literal("Reconnect through the ProjectCardinal menu."));
    }
}
