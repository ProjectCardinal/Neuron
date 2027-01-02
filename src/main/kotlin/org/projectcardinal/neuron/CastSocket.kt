package org.projectcardinal.neuron

import org.joml.Matrix4fc
import org.joml.Quaternionfc
import org.joml.Vector3f

/** One immutable grip sample crosses from render extraction to the next client tick. */
internal data class CastSocket(
    val player:Int,val tick:Int,val revision:Int,val first:Boolean,
    val x:Double,val y:Double,val z:Double
) {
    fun valid(id:Int,now:Int,stage:Int,view:Boolean)=player==id && now-tick in 0..2 && revision==stage && view==first
    companion object {
        fun sample(matrix:Matrix4fc,rotation:Quaternionfc?,id:Int,tick:Int,stage:Int,
                   x:Double,y:Double,z:Double):CastSocket? {
            val origin=matrix.transformPosition(Vector3f())
            // First-person hands are in view space. World item layers already use camera-relative axes.
            rotation?.transform(origin)
            if(!origin.isFinite) return null
            return CastSocket(id,tick,stage,rotation!=null,x+origin.x,y+origin.y,z+origin.z)
        }
    }
}
