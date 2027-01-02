package org.projectcardinal.neuron

import com.google.gson.JsonObject
import java.util.UUID
import kotlin.math.*

internal data class VitalState(
    val self: Health?, val level: Int?, val clock: Int?, val party: List<Member>?,
    val cursors: Map<UUID,String>, val stunTicks:Int, val xp: Int? = null, val feedback: TriggerCue? = null
) {
    data class Health(val hp:Double,val max:Double) { val part get() = hp/max }
    data class Member(val name:String,val health:Health,val floor:String="",val instance:String="",
                      val guest:Boolean=false,val leader:Boolean=false,val online:Boolean=true)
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
            val party=if(o.has("party")) o.rows("party",8).map { m ->
                fun flag(key:String,default:Boolean=false):Boolean {
                    val value=m.get(key) ?: return default
                    require(value.isJsonPrimitive && value.asJsonPrimitive.isBoolean)
                    return value.asBoolean
                }
                fun label(key:String):String {
                    val value=m.get(key) ?: return ""
                    require(value.isJsonPrimitive && value.asJsonPrimitive.isString && value.asString.length<=32)
                    return m.str(key).also { require(it.isNotBlank()) }
                }
                Member(label("name").also { require(it.isNotBlank()) },health(m),label("floor"),label("instance"),
                    flag("guest"),flag("leader"),flag("online",true))
            }.also { list ->
                require(list.count { it.leader }<=1 && list.distinctBy { it.name }.size==list.size)
            } else null
            val cursors=o.rows("cursors",128).associate {
                UUID.fromString(it.str("uuid")) to it.str("kind").also { kind ->
                    require(kind in listOf("player","criminal","npc","monster","boss"))
                }
            }
            val duration=o.number("stunTicks")
            require(duration in 0.0..72000.0 && duration==duration.toInt().toDouble())
            val xp = if (o.has("xp")) o.number("xp").also {
                require(it in 0.0..Int.MAX_VALUE.toDouble() && it % 1 == 0.0)
            }.toInt() else null
            return VitalState(self,level,clock,party,cursors,duration.toInt(),xp,
                o.getAsJsonObject("feedback")?.let(TriggerCue::decode))
        }
    }
}

internal data class TriggerCue(val id:Int, val ticks:Int, val left:Int, val right:Int, val pulseMs:Int) {
    companion object {
        fun decode(o: JsonObject): TriggerCue {
            fun field(key:String, range:IntRange):Int {
                val v = o.get(key)
                require(v != null && v.isJsonPrimitive && v.asJsonPrimitive.isNumber)
                val n = v.asBigDecimal.intValueExact()
                require(n in range)
                return n
            }
            return TriggerCue(field("id",1..Int.MAX_VALUE),field("ticks",1..40),
                field("left",0..100),field("right",0..100),field("pulseMs",0..200))
        }
    }
}

/** First snapshots establish baselines. Healing and duplicate packets never rearm the timer. */
internal class VitalVisibility {
    private var ticks = 0
    private var previous: VitalState.Health? = null
    private var xp: Int? = null
    private var level: Int? = null
    private var nativeXp: Int? = null
    private var nativeLevel: Int? = null
    val danger get() = (previous?.part ?: 1.0) <= .20
    val visible get() = danger || ticks > 0

    fun observe(hp: VitalState.Health, experience: Int?, rank: Int?, vanillaXp: Int, vanillaLevel: Int) {
        if (previous?.let { hp.hp < it.hp } == true ||
            gained(xp,experience) || gained(level,rank) ||
            gained(nativeXp,vanillaXp) || gained(nativeLevel,vanillaLevel)) reveal()
        previous = hp
        xp = experience
        level = rank
        nativeXp = vanillaXp
        nativeLevel = vanillaLevel
    }
    private fun gained(before: Int?, after: Int?) = before != null && after != null && after > before
    fun reveal() { ticks = 100 }
    fun tick() { if (ticks > 0) ticks-- }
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
