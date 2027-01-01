package org.projectcardinal.neuron.mixin;

import org.projectcardinal.neuron.MixDesk;
import org.projectcardinal.neuron.MonoAudio;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import com.mojang.blaze3d.audio.SoundBuffer;
import java.nio.ByteBuffer;
import javax.sound.sampled.AudioFormat;
import org.lwjgl.openal.AL10;
import org.lwjgl.system.MemoryUtil;

@Mixin(SoundBuffer.class)
abstract class MonoBufferMixin {
    @Shadow @Final private AudioFormat format;

    @Redirect(method="getAlBuffer", at=@At(value="INVOKE",
        target="Lorg/lwjgl/openal/AL10;alBufferData(IILjava/nio/ByteBuffer;I)V"))
    private void neuron$upload(int id, int kind, ByteBuffer data, int frequency) {
        if (!MixDesk.mono || !MonoAudio.supported(format, data.remaining())) {
            AL10.alBufferData(id, kind, data, frequency);
            return;
        }
        // OpenAL copies the PCM synchronously for both decoded clips and queued stream chunks.
        ByteBuffer scratch = MemoryUtil.memAlloc(data.remaining());
        try {
            MonoAudio.downmix(data, format, scratch);
            AL10.alBufferData(id, kind, scratch.flip(), frequency);
        } finally {
            MemoryUtil.memFree(scratch);
        }
    }
}
