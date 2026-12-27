@file:JvmName("QuickPlayMixin")
@file:Mixin(QuickPlay::class)

package org.projectcardinal.neuron.mixin

import net.minecraft.client.Minecraft
import net.minecraft.client.quickplay.QuickPlay
import org.projectcardinal.neuron.LinkScreen
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

@Inject(method = ["connect"], at = [At("HEAD")], cancellable = true)
private fun showMenu(ci: CallbackInfo) {
    ci.cancel()
    Minecraft.getInstance().gui.setScreen(LinkScreen())
}
