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
            for (side in SkeletonAtlas.sides) with(side) {
                fun bone(name:String,root:String,index:Int,vararg path:Point) {
                    val label=(if(sign<0) "Right " else "Left ")+name
                    add(SkillBone(label,root,listOf(SkeletonAtlas.vertebra(index))+path.dropLast(1),path.last()))
                }
                bone("humerus","C5",4,acromion,shoulder,elbow)
                bone("radius","C6",5,acromion,shoulder,elbow,radialHead,radius)
                bone("femur","L2",20,pelvis,hip,knee)
                bone("tibia","L4",22,pelvis,hip,knee,tibia,ankle)
                bone("clavicle","C4",3,collar,acromion)
                bone("scapula","T2",8,blade,lowerBlade)
                bone("ulna","C7",6,acromion,shoulder,elbow,ulna,ulnarWrist)
                bone("fibula","L5",23,pelvis,hip,knee,fibula,outerAnkle)
            }
        }
        private val preferred=mapOf("sword" to slots[0],"archery" to slots[9],"claymore" to slots[2])
        fun assign(ids: List<String>): Map<String,SkillBone> {
            val free=(slots-ids.mapNotNull { preferred[it] }.toSet()).iterator()
            return ids.sorted().associateWith { preferred[it] ?: free.next() }
        }
    }
}
