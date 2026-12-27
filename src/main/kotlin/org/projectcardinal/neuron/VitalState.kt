package org.projectcardinal.neuron

import com.google.gson.JsonObject
import java.util.UUID
import kotlin.math.*

internal data class VitalState(
    val self: Health?, val level: Int?, val clock: Int?, val party: List<Member>?,
    val cursors: Map<UUID,String>, val stunTicks:Int
) {
    data class Health(val hp:Double,val max:Double) { val part get() = hp/max }
    data class Member(val name:String,val health:Health)
    companion object {
        const val MAX=16384
        private fun health(o:JsonObject): Health {
            val hp=o.number("hp",-1.0)
            val max=o.number("maxHp",1.0)
            require(max in .001..999999999.0 && hp in 0.0..max)
            return Health(hp,max)
        }
        fun decode(bytes:ByteArray): VitalState {
            val o=readObject(bytes,MAX)
            require(o.number("v")==1.0)
            val self=if (o.has("hp") || o.has("maxHp")) health(o) else null
            val level=if(o.has("level")) o.int("level").also { require(it in 0..999999) } else null
            val clock=if(o.has("clock")) o.int("clock").also { require(it in 0..23999) } else null
            val party=if(o.has("party")) o.rows("party",8).map {
                Member(it.str("name",32).also { name -> require(name.isNotBlank()) },health(it))
            } else null
            val cursors=o.rows("cursors",128).associate {
                UUID.fromString(it.str("uuid")) to it.str("kind").also { kind ->
                    require(kind in listOf("player","criminal","npc","monster","boss"))
                }
            }
            val duration=o.number("stunTicks")
            require(duration in 0.0..72000.0 && duration==duration.toInt().toDouble())
            return VitalState(self,level,clock,party,cursors,duration.toInt())
        }
    }
}

/** Animate from the currently visible edge, even if a second hit interrupts healing. */
internal class Gauge(private var goal:Double) {
    private var start=goal
    private var since=0L
    fun sample(target:Double, now:Long, reduced:Boolean):Double {
        if (reduced) { start=target; goal=target; return target }
        val elapsed=((now-since)/(if (goal<start) 370.0 else 490.0)).coerceIn(0.0,1.0)
        val edge=start+(goal-start)*elapsed*elapsed*(3-2*elapsed)
        if (target!=goal) { start=edge; goal=target; since=now }
        return edge
    }
    companion object {
        fun color(part:Double) = when {
            part<=.20 -> 0xffed4938.toInt()
            part<=.50 -> 0xffe1d623.toInt()
            else -> 0xff93d222.toInt()
        }
        fun time(ticks:Long):String {
            val minutes=((Math.floorMod(ticks,24000L)+6000)%24000)*1440/24000
            return (minutes/60).toString().padStart(2,'0')+":"+(minutes%60).toString().padStart(2,'0')
        }
    }
}
