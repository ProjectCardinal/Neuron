package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import org.projectcardinal.neuron.Theme.Companion.alpha
import kotlin.math.*

/** Orthographic anatomy study. The mesh is shared by every weapon and contains no skill IDs. */
internal object SkeletonAtlas {
    data class Point(val x: Int, val y: Int, val z: Int = 0)
    private data class Stroke(val a: Point, val b: Point, val width: Int, val shade: Int)
    /** Landmarks shared by the renderer, spine routes and bone picking. */
    class Side(val sign: Int) {
        fun p(x:Int,y:Int,z:Int=0)=Point(x*sign,y,z)
        val shoulder=p(53,94)
        val elbow=p(56,171,-5)
        val radialHead=p(61,176,-2)
        val radius=p(69,242,7)
        val ulna=p(54,175,-5)
        val ulnarWrist=p(62,242,6)
        val pelvis=p(24,247,2)
        val hip=p(35,255,1)
        val knee=p(21,358,7)
        val tibia=p(20,369,5)
        val ankle=p(17,475,-5)
        val fibula=p(28,370,2)
        val outerAnkle=p(24,477,-6)
        val collar=p(1,90,20)
        val acromion=p(46,85,-3)
        val blade=p(19,94,-22)
        val lowerBlade=p(27,130,-22)
    }
    val sides=listOf(Side(-1),Side(1))

    fun vertebra(i:Int):Point {
        val y=if(i<7) 43+8*i else 99+8*(i-7)
        return Point(0,y,(-12-8*sin((y-65)*PI/100)).roundToInt())
    }

    private val bones = buildList {
        fun line(a:Point,b:Point,width:Int,shade:Int=1) {
            add(Stroke(a,b,width,shade))
        }
        fun chain(width:Int,vararg points:Point) {
            for(i in 1..points.lastIndex) line(points[i-1],points[i],width)
        }
        fun joint(p:Point,size:Int) {
            line(p.copy(x=p.x-size/3),p.copy(x=p.x+size/3),size,2)
        }
        fun shaft(a:Point,b:Point,w:Int) {
            line(a,b,w)
            joint(a,w+3)
            joint(b,w+3)
        }

        for(i in 0..23) {
            val p=vertebra(i)
            val w=if(i<7) 4 else 6
            line(p.copy(x=-w),p.copy(x=w),5,0)
            if(i<23) line(p,vertebra(i+1),5)
        }
        line(Point(0,90,20),Point(0,101,24),7)
        line(Point(0,101,24),Point(0,148,26),5)
        line(Point(0,148,26),Point(0,155,24),3)

        for(side in sides) with(side) {
            chain(4,collar,p(23,86,12),acromion,shoulder)
            line(acromion,blade,3,0)
            line(blade,lowerBlade,3,0)
            line(lowerBlade,acromion,3,0)
            // The upper seven pairs meet the sternum. The next three follow the
            // costal margin, and the short floating ribs end behind the flank.
            val radii=intArrayOf(17,23,28,32,35,37,38,37,35,32,26,20)
            for((i,r) in radii.withIndex()) {
                val spine=vertebra(7+i)
                val y=spine.y
                val rear=p(r*2/3,y-2,-22)
                val flank=p(r,y+6,-6)
                line(spine,rear,2,0)
                line(rear,p(r-3,y+1,-16),2,0)
                line(p(r-3,y+1,-16),flank,2,0)
                if(i>=10) continue
                val inner=2+max(0,i-6)*6
                val front=if(i<7) 22 else 22-(i-6)*3
                chain(2,flank,p(r-1,y+11,5),p(r-5,y+15,front-5),
                    p((r+inner)/2,y+14,front),p(inner,y+3,front+2))
                if(i>=7) line(p(inner,y+3,front+2),p(inner-6,y-5,front+5),2)
            }

            chain(7,p(3,230,-12),p(16,217,-10),p(32,215,-3),p(30,234,3),pelvis)
            chain(5,p(9,231,-10),p(21,225,2),pelvis,p(12,260,12),p(0,254,16))
            chain(4,p(0,238,-8),p(23,241,9),p(0,254,16))

            shaft(shoulder,elbow,7)
            shaft(ulna,ulnarWrist,4)
            shaft(radialHead,radius,4)
            line(p(62,246,6),p(69,246,7),7)
            // Relaxed fingers stay parallel from the palm to the distal phalanges.
            for(i in 0..3) {
                val x=60+i*4
                val tip=292-intArrayOf(7,2,0,3)[i]
                chain(2,p(62+2*i,249,7),p(x,266,8),p(x,tip-9,9),
                    p(x,tip-4,10),p(x,tip,12))
                joint(p(x,266,8),3)
            }
            chain(3,p(70,248,8),p(75,257,11),p(76,266,13),p(75,272,14))

            chain(9,pelvis,hip,knee)
            joint(pelvis,10)
            joint(hip,10)
            joint(knee,13)
            joint(p(21,363,14),8)
            shaft(tibia,ankle,7)
            shaft(fibula,outerAnkle,4)
            line(p(20,481,-11),p(19,483,8),11)
            // Heel, arch and forefoot. Toe rays share a forward axis.
            for(i in 0..4) {
                val x=12+4*i
                val tip=43-max(0,i-1)*2
                chain(3,p(15+2*i,483,7),p(x,490,28),p(x,492,tip-5),p(x,492,tip))
            }
        }
    }

    /** Screen-space measurements in model units, from the crown (0) to the toes (500). */
    class Pose(val scale: Double, val x: Double, val y: Double, val yaw: Double) {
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
                val opacity=if(shade==0) 87 else (175+near.toInt()).coerceIn(90,235)
                g.pose().pushMatrix().translate(u(a).toFloat(),v(a).toFloat()).rotate(atan2(dy,dx).toFloat())
                g.fill(-r-3,-r-4,len+r+3,r+4,alpha(c.glow,if(active) 38 else if(w<4) 5 else 14))
                g.fill(-r/2,-r,len+r/2,r,alpha(hue,opacity))
                if (w>=5) g.fill(0,-r+1,len,-r+3,alpha(c.text,110))
                g.pose().popMatrix()
            }
            g.pose().popMatrix()
        }
    }
}
