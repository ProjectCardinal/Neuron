package org.projectcardinal.neuron

import kotlin.math.abs
import kotlin.math.sign

object InputMath {
    // Snap like edges and equal 6 px gutters. Preserve unrounded drag coordinates outside this helper.
    fun snap(pos:Int,size:Int,peers:List<Pair<Int,Int>>):Pair<Int,Int?> {
        val best=peers.flatMap { (p,w) -> listOf(p to p,(p+w-size) to p+w,
            (p-size-6) to (p-3),(p+w+6) to (p+w+3)) }.minByOrNull { abs(it.first-pos) }
        return if(best!=null && abs(best.first-pos)<=3) best else pos to null
    }
    fun deadZone(peak:Int)=((peak.coerceIn(0,32768)*100+32766)/32767+2).coerceIn(5,45)

    fun alignment(x:Double,y:Double,dx:Double,dy:Double): Double {
        val distance=kotlin.math.hypot(x,y)
        if (distance<.001) return Double.NEGATIVE_INFINITY
        val cosine=(x*dx+y*dy)/distance/kotlin.math.hypot(dx,dy)
        return if(cosine>=.55) cosine-distance*.3 else Double.NEGATIVE_INFINITY
    }
    fun axis(raw: Int, deadZone: Int): Double {
        val unit = (raw / 32767.0).coerceIn(-1.0, 1.0)
        val dead = deadZone.coerceIn(5, 45) / 100.0
        return sign(unit) * ((abs(unit) - dead) / (1 - dead)).coerceAtLeast(0.0)
    }

    // SDL's PS5 effects payload. Change only the two trigger blocks, never the motors or lights.
    fun resistance(left: Int, right: Int): ByteArray {
        val report = ByteArray(47)
        report[0] = 0x0c
        fun trigger(offset: Int, force: Int) {
            if (force <= 0) {
                report[offset] = 0x05
                return
            }
            report[offset] = 0x01
            report[offset + 1] = 64
            report[offset + 2] = force.coerceIn(0, 170).toByte()
        }
        trigger(10, right)
        trigger(21, left)
        return report
    }

    fun yawStep(desired: Float, current: Float): Float {
        val delta = Math.IEEEremainder((desired - current).toDouble(), 360.0).toFloat()
        return (delta * .45f).coerceIn(-14f, 14f)
    }
}
