package org.projectcardinal.neuron

import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MonoAudioTest {
    @Test fun stereoInBothByteOrdersPreservesSourceAndFrameCount() {
        for (order in listOf(ByteOrder.LITTLE_ENDIAN,ByteOrder.BIG_ENDIAN)) {
            val format=AudioFormat(44100f,16,2,true,order==ByteOrder.BIG_ENDIAN)
            val data=ByteBuffer.allocateDirect(14).order(order)
            data.putShort(100).putShort(32767).putShort(32767).putShort(-4).putShort(4).putShort(-32768).putShort(-32768)
            data.flip().position(2)
            val dst=ByteBuffer.allocateDirect(data.remaining())
            MonoAudio.downmix(data.asReadOnlyBuffer(),format,dst)
            assertEquals(2,data.position())
            assertEquals(-4,data.getShort(6).toInt())
            assertEquals(12,dst.position())
            dst.flip()
            assertEquals(listOf(32767,32767,0,0,-32768,-32768),List(6) { dst.short.toInt() })
        }
    }
    @Test fun unsignedAndInvalidFormats() {
        val format=AudioFormat(22050f,8,2,false,false)
        val dst=ByteBuffer.allocate(4)
        MonoAudio.downmix(ByteBuffer.wrap(byteArrayOf(0,-1,-1,-1)),format,dst)
        assertArrayEquals(byteArrayOf(127,127,-1,-1),dst.array())
        assertFalse(MonoAudio.supported(format,3))
        assertFalse(MonoAudio.supported(AudioFormat(22050f,16,1,true,false),4))
    }
    @Test fun theListenerAndEmitterCanMoveIndependently() {
        val sample=Vec3(3.0,0.0,4.0)
        val moved=Vec3(3.0,0.0,0.0)
        assertEquals(5f,MonoAudio.radius(sample,Vec3.ZERO,false))
        assertEquals(4f,MonoAudio.radius(sample,moved,false))
        assertEquals(0f,MonoAudio.radius(moved,moved,false))
        assertEquals(5f,MonoAudio.radius(sample,moved,true))
    }
}
