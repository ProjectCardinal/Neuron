package org.projectcardinal.neuron

import kotlin.math.*

/**
 * Original adult skull study, in the same units as SkeletonAtlas. Build the solid once,
 * retain only the outer surface, then project the visible depth for each camera angle.
 */
internal object SkullModel {
    private const val RES=3
    const val SIZE=64*RES
    private const val MID=SIZE/2
    private const val SLICE=SIZE*SIZE
    private val surface=buildSurface()

    private fun buildSurface():IntArray {
        val solid=ByteArray(SIZE*SLICE)
        fun ellipsoid(x:Double,y:Double,z:Double,rx:Double,ry:Double,rz:Double,fill:Boolean=true) {
            val cx=MID+x*RES
            val cy=y*RES
            val cz=MID+z*RES
            for (j in ceil(cy-ry*RES).toInt()..(cy+ry*RES).toInt()) {
                val h=(j-cy)/(ry*RES)
                for(i in ceil(cx-rx*RES).toInt()..(cx+rx*RES).toInt()) {
                    val u=(i-cx)/(rx*RES)
                    val span=1-h*h-u*u
                    if(span<0) continue
                    val half=sqrt(span)*rz*RES
                    val base=j*SLICE+i*SIZE
                    for(k in max(1,ceil(cz-half).toInt())..min(SIZE-2,(cz+half).toInt()))
                        solid[base+k]=if(fill) 1 else -1
                }
            }
        }
        // Vault, forehead, occiput and skull base. The braincase extends behind the jaw hinge.
        ellipsoid(0.0,21.5,-4.3,20.4,20.7,24.4)
        ellipsoid(0.0,20.0,5.4,19.0,17.4,18.0)
        ellipsoid(0.0,30.5,-12.0,16.4,11.8,15.6)
        ellipsoid(0.0,31.0,-1.0,17.4,9.5,15.0)
        ellipsoid(0.0,35.0,14.8,16.3,9.0,8.2)
        ellipsoid(0.0,42.1,17.6,10.9,5.4,7.3)
        ellipsoid(0.0,32.2,22.4,2.7,6.7,3.8)
        ellipsoid(0.0,55.9,20.3,7.4,3.9,4.2)

        for(s in listOf(-1.0,1.0)) {
            fun ridge(r:Double,vararg pts:Int) {
                for(i in 3 until pts.size step 3) {
                    val steps=(0..2).maxOf { abs(pts[i+it]-pts[i-3+it]) }*RES
                    for(n in 0..steps) {
                        fun value(axis:Int)=pts[i-3+axis]+(pts[i+axis]-pts[i-3+axis])*n.toDouble()/steps
                        ellipsoid(s*value(0),value(1),value(2),r,r,r)
                    }
                }
            }
            // Brow, zygomatic arch, mastoid and ear canal.
            ellipsoid(8.2*s,24.8,16.8,9.9,6.3,6.0)
            ridge(1.9,3,26,22, 9,25,21, 14,26,19, 17,29,16, 17,34,15)
            ellipsoid(15.1*s,35.1,14.5,4.0,4.1,5.2)
            ridge(1.36,17,36,16, 19,35,8, 18,34,0, 16,34,-5)
            ellipsoid(14.9*s,37.6,-7.8,2.5,4.0,3.0)
            ellipsoid(18*s,36.0,-3.8,5.2,1.8,1.9,false)

            // Ramus, mandibular angle, horizontal body and chin.
            ellipsoid(14.0*s,43.5,3.3,1.7,7.3,4.5)
            ridge(2.0,15,36,0, 14,49,1, 13,51,4, 10,54,13, 6,56,20)
            ridge(1.3,14,44,7, 14,37,10)
            ridge(1.9,11,53,12, 9,53,18, 5,54,22, 0,54,22)
            // Elliptical sockets cut back into the orbital floor.
            ellipsoid(9.3*s,32.0,20.2,6.1,5.55,10.2,false)
            ellipsoid(9.8*s,31.4,22.0,5.65,5.25,8.7,false)
            // Dental arcade. Keep a narrow separation between the two rows.
            for(i in 0..6) {
                val a=(i+.5)*.225
                val x=s*10.1*sin(a)
                val z=12.0+12.0*cos(a)
                ellipsoid(x,46.3,z,1.03,2.35,1.65)
                ellipsoid(x*.94,50.85,z-.5,1.02,1.88,1.46)
            }
        }
        // Pear-shaped opening with a thin central partition.
        ellipsoid(0.0,39.9,24.4,3.75,4.2,10.0,false)
        ellipsoid(0.0,37.3,24.3,2.05,4.3,8.6,false)
        ellipsoid(0.0,41.2,21.8,.4,3.1,1.5)

        var count=0
        var points=IntArray(SLICE*4)
        val neighbors=intArrayOf(-1,1,-SIZE,SIZE,-SLICE,SLICE)
        for(i in SLICE until solid.size-SLICE) {
            if(solid[i].toInt()!=1) continue
            var adjacent=1
            for(offset in neighbors) adjacent=min(adjacent,solid[i+offset].toInt())
            if(adjacent==1) continue
            if(count==points.size) points=points.copyOf(points.size*2)
            // Retain cavity walls separately so light doesn't illuminate the inside of the skull.
            points[count++]=if(adjacent<0) -i else i
        }
        return points.copyOf(count)
    }

    fun project(yaw:Double,depth:FloatArray,recessed:BooleanArray?=null) {
        depth.fill(-200f)
        recessed?.fill(false)
        val c=cos(yaw).toFloat()
        val s=sin(yaw).toFloat()
        for(sample in surface) {
            val i=abs(sample)
            val x=i/SIZE%SIZE-MID
            val z=i%SIZE-MID
            val u=(x*c+z*s).roundToInt()+MID
            val d=z*c-x*s
            val v=i/SLICE+(d*.09f).roundToInt()
            val index=v*SIZE+u
            if(d>depth[index]) {
                depth[index]=d
                if(recessed!=null) recessed[index]=sample<0
            }
        }
    }
}
