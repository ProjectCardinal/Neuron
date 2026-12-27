package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import org.projectcardinal.neuron.Theme.Companion.alpha
import kotlin.math.*

/** Orthographic anatomy study. The mesh is shared by every weapon and contains no skill IDs. */
internal object SkeletonAtlas {
    data class Point(val x: Int, val y: Int, val z: Int = 0)
    private data class Stroke(val a: Point, val b: Point, val width: Int, val shade: Int)
    private val bones = buildList {
        fun line(a: Point, b: Point, width: Int, shade: Int = 1) {
            add(Stroke(a,b,width,shade))
        }
        fun chain(width: Int, vararg p: Point) {
            for (i in 1..p.lastIndex) line(p[i-1],p[i],width)
        }
        fun joint(p: Point, size: Int) {
            line(p.copy(x=p.x-size/3),p.copy(x=p.x+size/3),size,2)
        }
        fun shaft(a: Point,b: Point,w: Int) {
            line(a,b,w)
            joint(a,w+3)
            joint(b,w+3)
        }

        // Cervical, thoracic and lumbar spine with a shallow S curve.
        for (i in 0..23) {
            val y=50+i*8
            val z=(-14-10*sin((y-65)*PI/100)).roundToInt()
            val w=if(i<5) 5 else 7
            line(Point(-w,y,z),Point(w,y,z),6,0)
            line(Point(0,y,z),Point(0,y+8,z),5)
        }
        line(Point(0,91,24),Point(0,145,31),6)
        // Cranium and cheekbones. The gaps leave the orbits and nasal cavity open.
        for (i in 0..9) {
            val y=3+i*4
            val radius=sqrt(21.0.pow(2)-(y-23.0).pow(2))
            fun rim(step: Int): Point {
                val a=PI*step/6
                return Point((radius*cos(a)).roundToInt(),y,(radius*sin(a)).roundToInt()-3)
            }
            for (step in (if (i<6) 0 else 6) until 12) {
                line(rim(step),rim(step+1),5,if (step<6) 1 else 0)
            }
        }
        for (s in listOf(-1,1)) {
            fun p(x: Int,y: Int,z: Int=0)=Point(x*s,y,z)
            chain(5,p(20,19),p(20,34,6),p(15,43,10),p(10,54,13),p(0,55,17))
            chain(5,p(1,27,21),p(12,24,18),p(21,27,8))
            chain(5,p(19,32,11),p(14,38,16),p(6,38,18),p(2,33,21),p(2,27,21))
            line(p(6,39,16),p(5,45,18),5)
            line(p(0,45,19),p(11,45,16),4)
            // Clavicles, scapulae and individually curved ribs wrapping the torso.
            chain(5,p(0,90,24),p(32,82,12),p(52,84,-3),p(63,91,-4))
            chain(4,p(58,89,-8),p(27,93,-26),p(34,129,-21),p(58,89,-8))
            for (i in 0..9) {
                val r=(48-0.62*(i-5)*(i-5)).roundToInt()
                val y=85+9*i
                val end=if (i<6) 2 else 2+(i-5)*8
                line(p(1,y,-20),p(r-10,y+1,-19),3,0)
                line(p(r-10,y+1,-19),p(r,y+9),3,0)
                chain(3,p(r,y+9),p(r-3,y+17,12),p((r+end)/2,y+17,25),
                    p(end,y+10-max(0,i-5)*2,30))
            }
            // Ilium, pelvic brim and pubic arch.
            chain(10,p(3,232,-14),p(23,216,-11),p(42,215),p(37,237,3),p(29,249,6))
            chain(6,p(10,231,-12),p(27,225,2),p(32,246,6),p(15,265,12),p(0,256,17))
            chain(5,p(0,238,-8),p(30,242,9),p(0,256,17))
            shaft(p(64,94),p(102,157,4),8)
            shaft(p(101,164,3),p(144,215,22),5)
            shaft(p(109,161,8),p(151,210,23),4)
            line(p(144,219,23),p(154,211,25),9)
            for (i in 0..4) {
                val knuckle=p(144+5*i,235-4*i,22)
                line(p(145+2*i,221-2*i,23),knuckle,3)
                val tip=p(knuckle.x*s+2+3*i,knuckle.y+9-abs(2-i)*2,25)
                line(knuckle,tip,2)
                line(tip,p(tip.x*s+1+i,tip.y+4,29),2)
            }
            chain(10,p(34,251,6),p(46,261,2),p(58,354,9))
            joint(p(34,251,6),12)
            joint(p(46,261,2),12)
            joint(p(58,354,9),14)
            joint(p(58,361,16),9)
            shaft(p(57,367,8),p(72,474,-5),8)
            shaft(p(66,368,3),p(80,472,-4),4)
            line(p(75,477,-5),p(80,485,13),11)
            for (i in 0..4) {
                line(p(76+i*2,484,11),p(79+5*i,495-i,40-2*i),4)
            }
        }
    }

    /** Screen-space measurements in model units, from the crown (0) to the toes (500). */
    class Pose(val scale: Double, val x: Double, val y: Double, yaw: Double) {
        private val cosYaw=cos(yaw)
        private val sinYaw=sin(yaw)
        fun u(p: Point)=p.x*cosYaw+p.z*sinYaw
        fun v(p: Point)=p.y+(p.z*cosYaw-p.x*sinYaw)*.09
        private fun depth(p: Point)=p.z*cosYaw-p.x*sinYaw
        fun draw(g: GuiGraphicsExtractor,c: Theme,scan: Double?) {
            g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).scale(scale.toFloat())
            for (bone in bones) {
                val (a,b,w,shade)=bone
                val dx=u(b)-u(a)
                val dy=v(b)-v(a)
                val near=(depth(a)+depth(b))/2
                val active=scan!=null && abs((a.y+b.y)/2-scan)<16
                val hue=when {
                    active -> c.text
                    shade==0 -> c.secondary
                    shade==2 -> c.light
                    near < -6 -> c.glow
                    else -> c.accent
                }
                val len=hypot(dx,dy).roundToInt()
                val r=(w+1)/2
                g.pose().pushMatrix().translate(u(a).toFloat(),v(a).toFloat()).rotate(atan2(dy,dx).toFloat())
                g.fill(-r-3,-r-4,len+r+3,r+4,alpha(c.glow,if(active) 54 else 16))
                g.fill(-r/2,-r,len+r/2,r,alpha(hue,(175+near.toInt()).coerceIn(90,235)))
                if (w>=5) g.fill(0,-r+1,len,-r+3,alpha(c.text,110))
                g.pose().popMatrix()
            }
            g.pose().popMatrix()
        }
    }
}
