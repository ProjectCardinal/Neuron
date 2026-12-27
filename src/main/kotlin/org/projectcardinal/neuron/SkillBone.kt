package org.projectcardinal.neuron

import org.projectcardinal.neuron.SkeletonAtlas.Point
import kotlin.math.*

/** A weapon occupies one whole bone. Routes are visual and never grant prerequisites. */
internal data class SkillBone(
    val label: String, val vertebra: String, val route: List<Point>, val end: Point
) {
    val start get() = route.last()
    val side get() = start.x.sign
    data class XY(val x: Double, val y: Double) {
        fun mix(to: XY,t: Double)=XY(x+(to.x-x)*t,y+(to.y-y)*t)
        fun distance(p: XY)=hypot(p.x-x,p.y-y)
    }
    data class Segment(val a: XY,val b: XY) {
        val middle get()=a.mix(b,.5)
        fun distance(p: XY): Double {
            val dx=b.x-a.x
            val dy=b.y-a.y
            val t=((p.x-a.x)*dx+(p.y-a.y)*dy)/max(.001,dx*dx+dy*dy)
            return a.mix(b,t.coerceIn(0.0,1.0)).distance(p)
        }
    }
    fun project(body: SkeletonAtlas.Pose): Segment {
        fun point(p:Point)=XY(body.x+body.scale*body.u(p),body.y+body.scale*body.v(p))
        return Segment(point(start),point(end))
    }
    companion object {
        private val slots=buildList {
            for (s in listOf(-1,1)) {
                fun p(x:Int,y:Int,z:Int=0)=Point(s*x,y,z)
                val neck=p(0,82,-17)
                val shoulder=p(64,94)
                val elbow=p(102,157,4)
                val lumbar=p(0,210,-12)
                val hip=p(46,261,2)
                val knee=p(58,354,9)
                val arm=listOf(neck,p(32,82,12),shoulder)
                val leg=listOf(lumbar,p(34,251,6),hip)
                fun bone(name:String,root:String,path:List<Point>,end:Point) {
                    add(SkillBone((if(s<0) "Right " else "Left ")+name,root,path,end))
                }
                bone("humerus","C5",arm,elbow)
                bone("radius","C6",listOf(p(0,90,-20),shoulder,elbow,p(109,161,8)),p(151,210,23))
                bone("femur","L2",leg,knee)
                bone("tibia","L4",listOf(p(0,226,-14),hip,knee,p(57,367,8)),p(72,474,-5))
                bone("clavicle","C4",listOf(p(0,74,-17),p(1,90,24)),p(52,84,-3))
                bone("scapula","T2",listOf(p(0,114,-19),p(27,93,-26)),p(34,129,-21))
                bone("ulna","C7",listOf(p(0,98,-20),shoulder,p(101,164,3)),p(144,215,22))
                bone("fibula","L5",listOf(p(0,234,-14),hip,knee,p(66,368,3)),p(80,472,-4))
            }
        }
        private val preferred=mapOf("sword" to slots[0],"archery" to slots[9],"claymore" to slots[2])
        fun assign(ids: List<String>): Map<String,SkillBone> {
            val free=(slots-ids.mapNotNull { preferred[it] }.toSet()).iterator()
            return ids.sorted().associateWith { preferred[it] ?: free.next() }
        }
    }
}
