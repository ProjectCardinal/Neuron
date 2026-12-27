package org.projectcardinal.neuron.mixin

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket
import org.projectcardinal.neuron.Gateway
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

@Mixin(ClientCommonPacketListenerImpl::class)
abstract class PackMixin {
    @Inject(method = ["handleResourcePackPush"], at = [At("HEAD")], cancellable = true)
    private fun checkOffer(offer: ClientboundResourcePackPushPacket, ci: CallbackInfo) {
        val access = this as ServerAccess
        val server = access.neuronServer() as? Gateway
        if (server?.allowsPack(offer.url(), offer.hash()) != true) {
            ci.cancel()
            access.neuronConnection().disconnect(Component.literal("Unverified server or invalid resource pack offer."))
        }
    }

    @Inject(method = ["handleTransfer"], at = [At("HEAD")], cancellable = true)
    private fun rejectExternalTransfer(ci: CallbackInfo) {
        ci.cancel()
        (this as ServerAccess).neuronConnection().disconnect(Component.literal("Reconnect through the ProjectCardinal menu."))
    }
}
