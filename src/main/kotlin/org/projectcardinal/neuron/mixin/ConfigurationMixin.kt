package org.projectcardinal.neuron.mixin

import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl
import net.minecraft.network.chat.Component
import org.projectcardinal.neuron.Gateway
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

@Mixin(ClientConfigurationPacketListenerImpl::class)
abstract class ConfigurationMixin {
    @Inject(method = ["tick"], at = [At("HEAD")])
    private fun checkLinkTimeout(ci: CallbackInfo) {
        val access = this as ServerAccess
        val server = access.neuronServer() as? Gateway
        if (server?.expired() != false) {
            access.neuronConnection().disconnect(
                Component.literal("ProjectCardinal connection or trust approval timed out.")
            )
        }
    }

    @Inject(
        method = ["handleConfigurationFinished"],
        cancellable = true,
        at = [At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        )]
    )
    private fun requireProof(ci: CallbackInfo) {
        val access = this as ServerAccess
        val server = access.neuronServer() as? Gateway
        if (server?.verified() != true) {
            ci.cancel()
            access.neuronConnection().disconnect(Component.literal("Incompatible server. ProjectCardinal link v2 is required."))
        }
    }
}
