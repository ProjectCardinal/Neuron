package org.projectcardinal.neuron

import net.minecraft.world.phys.Vec3
import org.lwjgl.openal.AL10
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat

/** OpenAL consumes interleaved PCM. Preserve channel count, frame timing and the decoder's backing buffer. */
object MonoAudio {
    @JvmStatic fun supported(format:AudioFormat, size:Int): Boolean {
        if (format.channels!=2 || size<=0) return false
        return when(format.sampleSizeInBits) {
            16 -> format.encoding==AudioFormat.Encoding.PCM_SIGNED && format.frameSize==4 && size%4==0
            8 -> format.encoding==AudioFormat.Encoding.PCM_UNSIGNED && format.frameSize==2 && size%2==0
            else -> false
        }
    }
    @JvmStatic fun downmix(src:ByteBuffer, format:AudioFormat, dst:ByteBuffer) {
        require(supported(format,src.remaining()) && dst.remaining()>=src.remaining())
        val order=if(format.isBigEndian) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
        val data=src.duplicate().order(order)
        dst.order(order)
        if (format.sampleSizeInBits==16) {
            while(data.hasRemaining()) {
                val center=((data.short.toInt()+data.short.toInt())/2).toShort()
                dst.putShort(center).putShort(center)
            }
        } else {
            while(data.hasRemaining()) {
                val center=(((data.get().toInt() and 255)+(data.get().toInt() and 255))/2).toByte()
                dst.put(center).put(center)
            }
        }
    }

    /** Channel callbacks and listener updates execute on Minecraft's audio executor.
     * Original world coordinates stay untouched for subtitles and occlusion.
     * Only live sources are retained. A mode change reloads buffers and destroys old channels.
     */
    private data class Emitter(var at:Vec3=Vec3.ZERO,var relative:Boolean=false)
    private val sources=mutableMapOf<Int,Emitter>()
    private var ear=Vec3.ZERO

    internal fun radius(at:Vec3,listener:Vec3,relative:Boolean)=
        (if(relative) at.length() else at.distanceTo(listener)).toFloat()
    private fun apply(source:Int,emitter:Emitter) {
        val d=radius(emitter.at,ear,emitter.relative)
        AL10.alSource3f(source,AL10.AL_POSITION,0f,0f,-d)
    }
    @Synchronized @JvmStatic fun position(source:Int,at:Vec3) {
        val emitter=sources.getOrPut(source) { Emitter() }
        emitter.at=at
        apply(source,emitter)
    }
    @Synchronized @JvmStatic fun relative(source:Int,relative:Boolean) {
        val emitter=sources.getOrPut(source) { Emitter() }
        emitter.relative=relative
        apply(source,emitter)
    }
    @Synchronized @JvmStatic fun listener(at:Vec3) {
        if(ear==at) return
        ear=at
        sources.forEach { (id,emitter) -> if(!emitter.relative) apply(id,emitter) }
    }
    @Synchronized @JvmStatic fun forget(source:Int) { sources.remove(source) }
}
