@file:JvmName("ConnectMixin")
@file:Mixin(ConnectScreen::class)

package org.projectcardinal.neuron.mixin

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.ConnectScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.multiplayer.ServerData
import net.minecraft.client.multiplayer.TransferState
import net.minecraft.client.multiplayer.resolver.ServerAddress
import org.projectcardinal.neuron.Gateway
import org.projectcardinal.neuron.LinkScreen
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

@Inject(method = ["startConnecting"], at = [At("HEAD")], cancellable = true)
private fun onlyDirectory(
    parent: Screen,
    client: Minecraft,
    address: ServerAddress,
    data: ServerData,
    quick: Boolean,
    transfer: TransferState?,
    ci: CallbackInfo
) {
    if (data !is Gateway || !data.matches(address) || quick || transfer != null || !client.allowsMultiplayer()) {
        ci.cancel()
        client.gui.setScreen(LinkScreen())
    }
}
