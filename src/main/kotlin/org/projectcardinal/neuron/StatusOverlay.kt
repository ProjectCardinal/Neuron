package org.projectcardinal.neuron

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.entity.npc.Npc
import net.minecraft.world.entity.player.Player
import kotlin.math.*

internal object StatusOverlay {
    private val mc get()=Minecraft.getInstance()
    private var owner: ClientLevel?=null
    private var state:VitalState?=null
    private var clockOrigin=0L
    private var stunRemaining=0
    val stunTicks get()=stunRemaining
    private var lastXP:Int?=null
    private var burst=0L
    private var count=0
    private var burstAt=0L
    private var clockMinute=-1
    private var local=""
    private var visibility = VitalVisibility()
    val danger get() = visibility.danger
    fun masteryGain() = visibility.reveal()
    private fun health(p: Player) = state?.self ?: VitalState.Health(p.health.toDouble(),max(1f,p.maxHealth).toDouble())
    private fun observe(p: Player) {
        visibility.observe(health(p),state?.xp,state?.level,p.totalExperience,p.experienceLevel)
    }
    private val gauges=mutableMapOf<String,Gauge>()
    private val markers=mutableListOf<Pair<LivingEntity,Int>>()
    private val white=0xfff9faff.toInt()
    private val dark=0xff26262c.toInt()
    private const val PERSONAL_WIDTH=186
    val serverLevel get()=state?.level
    fun hpLabel(player:Player):String {
        val live=state?.self
        return if(live==null) number(player.health.toString().toDouble())+" / "+number(player.maxHealth.toString().toDouble())
            else number(live.hp)+" / "+number(live.max)
    }

    fun reset() {
        gauges.clear()
        lastXP=null
        burst=0
        count=0
        markers.clear()
        owner=null
        state=null
        visibility = VitalVisibility()
        stunRemaining=0
    }
    fun apply(level:ClientLevel, data:VitalState) {
        if (owner!==level) reset()
        owner=level
        if ((state?.self == null) != (data.self == null)) visibility = VitalVisibility()
        state=data
        mc.player?.let(::observe)
        stunRemaining=data.stunTicks
        clockOrigin=level.overworldClockTime
    }

    private fun color(entity:LivingEntity,kind:String?) = when(kind) {
        "criminal" -> 0xffff8a20.toInt()
        "player" -> 0xff83ed39.toInt()
        "npc" -> 0xffffdf3d.toInt()
        "boss" -> 0xffb30f38.toInt()
        "monster" -> 0xffec1a29.toInt()
        else -> when(entity) {
            is Player -> 0xff83ed39.toInt()
            is Enemy -> if(entity.maxHealth>=80) 0xffb30f38.toInt() else 0xffec1a29.toInt()
            is Npc -> 0xffffdf3d.toInt()
            else -> null
        }
    }

    fun tick() {
        val p=mc.player ?: return
        val world=mc.level ?: return
        if (world!==owner) { reset(); owner=world }
        if (!mc.isPaused) visibility.tick()
        observe(p)
        val xp=state?.xp ?: p.totalExperience
        val now=System.nanoTime()
        lastXP?.let { old ->
            if (xp>old) {
                if (now-burstAt>900_000_000L) { count=0; burst=0 }
                count++
                burst+=xp.toLong()-old
                burstAt=now
            }
        }
        lastXP=xp
        if (stunRemaining>0 && !mc.isPaused) stunRemaining--
        if (p.tickCount%3!=0) return
        markers.clear()
        if (!PlayOptions.hud || Stage.filming || !ScenePlayer.verified(mc.connection)) return
        for (entity in world.entitiesForRendering()) {
            if (entity !is LivingEntity || entity===p || !entity.isAlive || entity.isSpectator ||
                entity.distanceToSqr(p)>40*40 || entity.isInvisibleTo(p)) continue
            val rgb=color(entity,state?.cursors?.get(entity.uuid)) ?: continue
            if (p.hasLineOfSight(entity)) markers.add(entity to rgb)
            if (markers.size>=64) break
        }
    }

    private fun cursors(g:GuiGraphicsExtractor,p:Player) {
        val partial=mc.deltaTracker.getGameTimeDeltaPartialTick(false)
        val camera=mc.gameRenderer.mainCamera()
        val forward=camera.forwardVector()
        for ((e,rgb) in markers) {
            if (danger && rgb != 0xffec1a29.toInt() && rgb != 0xffb30f38.toInt() && rgb != 0xffff8a20.toInt()) continue
            if (!e.isAlive || e.level()!==owner || e.isInvisibleTo(p) || e.isSpectator) continue
            val head=e.getPosition(partial).add(0.0,e.bbHeight+.32,0.0)
            val rel=head.subtract(camera.position())
            if (rel.x*forward.x()+rel.y*forward.y()+rel.z*forward.z()<=0) continue
            val point=mc.gameRenderer.projectPointToScreen(head)
            if (point.x !in -0.99..0.99 || point.y !in -0.99..0.99) continue
            val x=((point.x+1)*g.guiWidth()/2).roundToInt()
            val y=((1-point.y)*g.guiHeight()/2).roundToInt()
            val size=(7-rel.length()/6).roundToInt().coerceIn(3,6)
            for (i in 0..size) {
                val r=when(rgb) {
                    0xffffdf3d.toInt() -> size/2
                    0xffff8a20.toInt() -> if(i==size/2) size else 1
                    0xffec1a29.toInt() -> i
                    0xffb30f38.toInt() -> size-abs(i*2-size)
                    else -> size-i
                }
                g.fill(x-r-1,y-size+i,x+r+2,y-size+i+1,0xb2111019.toInt())
                g.fill(x-r,y-size+i,x+r+1,y-size+i+1,rgb)
                if (r>0) g.fill(x-r,y-size+i,x+1,y-size+i+1,0x48ffffff)
            }
            if(rgb==0xff83ed39.toInt()) g.fill(x-size,y-size,x+size+1,y-size+1,0x8affffff.toInt())
        }
    }

    private fun text(g:GuiGraphicsExtractor,s:String,x:Int,y:Int,max:Int,scale:Float,color:Int=white) {
        val f=mc.font
        val sx=minOf(scale,max.toFloat()/max(1,f.width(s)))
        g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).scale(sx,scale)
        g.text(f,s,0,0,color,false)
        g.pose().popMatrix()
    }

    // Scanlines keep the knee and slanted tip crisp at fractional GUI scales.
    private fun gauge(g:GuiGraphicsExtractor,x:Int,y:Int,w:Int,big:Boolean,edge:Double,goal:Double) {
        val rows=if(big) 11 else 7
        val color=Gauge.color(goal)
        val end=(w*edge).roundToInt()
        for (row in 0 until rows) {
            fun right(i:Int)=when {
                !big -> w-i/2
                i<=5 -> w-i/2
                else -> w*52/100-(i-6)/2
            }
            val hi=right(row)
            val border=row==0 || row==rows-1
            val yy=y+row
            g.fill(x,yy,x+hi,yy+1,0xccececec.toInt())
            if (border) continue
            val inner=if(big && row==5) right(6) else hi-1
            g.fill(x+1,yy,x+inner,yy+1,0xd9202125.toInt())
            val cut=min(inner-1,end-row/2)
            if(cut<=2 || edge<=0) continue
            g.fill(x+2,yy,x+cut,yy+1,color)
            if (row<=2) g.fill(x+2,yy,x+cut,yy+1,0x25000000)
            if (row>=4) g.fill(x+2,yy,x+cut,yy+1,0x22ffffff)
            if(cut>5 && end<hi) g.fill(x+cut-3,yy,x+cut,yy+1,0x6bffffff)
        }
    }

    private fun panel(g:GuiGraphicsExtractor,y:Int,w:Int,h:Int) {
        for (i in 0 until h) {
            val end=w-i/2
            g.fill(5,y+i,15,y+i+1,0x727e8286)
            g.fill(16,y+i,end,y+i+1,0x775f6268)
        }
        val cy=y+h/2
        g.fill(0,cy-4,10,cy+4,0xeef8f8f8.toInt())
        g.fill(1,cy-5,9,cy+5,0xeef8f8f8.toInt())
        g.fill(2,cy-1,8,cy+1,dark)
        g.fill(4,cy-3,6,cy+3,dark)
    }
    private fun number(v:Double) = java.math.BigDecimal.valueOf(v).stripTrailingZeros().toPlainString()
    fun draw(g:GuiGraphicsExtractor,p:Player) {
        if (!Play.clean || danger) cursors(g,p)
        val world=mc.level ?: return
        val live=state.takeIf { owner===world }
        val w=g.guiWidth(); val h=g.guiHeight()
        val ticks=live?.clock?.let { it+world.overworldClockTime-clockOrigin } ?: world.overworldClockTime
        val time=Gauge.time(ticks)
        if (Play.clean && !danger) {
            if(stunRemaining>0) g.centeredText(mc.font,"Stunned",w/2,h/2+20,0xffffdb46.toInt())
            return
        }
        if (!danger && burst>0 && System.nanoTime()-burstAt<1_400_000_000L) {
            val suffix=if(count>1 && PlayOptions.counts)"  x$count" else ""
            g.centeredText(mc.font,"+$burst XP$suffix",w/2,h/2+32,white)
        }
        if (!danger && "Clock" !in PlayOptions.hidden) {
            val (cx,cy)=PlayOptions.box("Clock",w,h)
            val minute=(System.currentTimeMillis()/60000).toInt()
            if (minute!=clockMinute) {
                clockMinute=minute
                local=java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
            }
            val dual=PlayOptions.dualClock
            val bw=if(dual)158 else 44
            g.pose().pushMatrix().translate(cx.toFloat(),cy.toFloat()).scale(PlayOptions.factor("Clock"))
            g.fill(0,0,bw,14,0x90232730.toInt())
            g.fill(0,0,2,14,0xbbffffff.toInt())
            g.centeredText(mc.font,if(dual)"Aincrad $time   Local $local" else time,bw/2,3,white)
            g.pose().popMatrix()
        }
        if ("Vitals" in PlayOptions.hidden && !danger) return
        val own=health(p)
        val wall=System.currentTimeMillis()
        val roster=FieldJournal.roster
        val party=if(roster.rows.isNotEmpty()) roster.rows.map { it.member } else live?.party ?: Stage.root.rows("party",8).map { m ->
            VitalState.Member(m.str("name",32),VitalState.Health(m.number("hp"),max(.001,m.number("maxHp",1.0))))
        }
        val ordered=FieldJournal.healingOrder
        val others=party.filter { FloorPolicy.current.social && !danger && !it.name.equals(p.name.string,true) }
        val members=if(ordered) others.filter { member ->
            roster.rows.firstOrNull { it.member.name==member.name }?.stale(wall)!=true
        }.sortedByDescending { it.health.max-it.health.hp } else others
        val personal = visibility.visible
        if (!personal && stunRemaining>0) g.centeredText(mc.font,"Stunned",w/2,h/2+20,0xffffdb46.toInt())
        if (!personal && members.isEmpty()) {
            if (gauges.size>1) gauges.clear()
            gauges.getOrPut("self") { Gauge(own.part) }.sample(own.part,0,true)
            return
        }
        val (px,py)=PlayOptions.box("Vitals",w,h)
        val scale=minOf(PlayOptions.factor("Vitals"),w/355f, (h-36f)/(30+members.size*17))
        g.pose().pushMatrix().translate(px.toFloat(),py.coerceAtMost((h-4-scale*(30+members.size*17)).toInt()).toFloat()).scale(scale)
        val now=System.nanoTime()/1_000_000
        val reduced=Stage.reduced(mc)
        val seen=mutableSetOf<String>()
        fun edge(key:String,hp:VitalState.Health):Double {
            seen.add(key)
            val part=hp.part.coerceIn(0.0,1.0)
            return gauges.getOrPut(key) { Gauge(part) }.sample(part,now,reduced)
        }
        val current = edge("self",own)
        if (personal) {
            panel(g,0,PERSONAL_WIDTH,20)
            text(g,p.name.string,20,6,32,.94f)
            gauge(g,56,4,116,true,current,own.part)
        }
        if (personal && live!=null && stunRemaining>0) {
            for(i in 0..9) {
                val x=175-i/2
                g.fill(x,4+i,x+11,5+i,0xfff1dc24.toInt())
            }
            val bolt=intArrayOf(181,184,179,182,177,180,176,182,178,181,177,179,175,177,174,175)
            for(i in 0..7) g.fill(bolt[2*i],5+i,bolt[2*i+1],6+i,dark)
        }
        if (personal) {
            g.fill(116,15,159,28,0xb51a1c22.toInt())
            g.fill(160,15,182,28,0xb51a1c22.toInt())
            text(g,hpLabel(p),119,19,37,.72f)
            text(g,"LV. "+(live?.level ?: p.experienceLevel),162,19,18,.72f)
        }
        members.forEachIndexed { i,member ->
            val y=(if (personal) 30 else 0)+i*17
            panel(g,y,115,15)
            text(g,member.name,20,y+4,31,.78f)
            gauge(g,54,y+4,55,false,edge("party/"+member.name,member.health),member.health.part)
            val row=roster.rows.firstOrNull { it.member.name==member.name }
            val stale=row?.stale(wall)==true
            if(stale) g.fill(0,y,115,y+15,0x9017202b.toInt())
            val details=buildList {
                if(member.leader) add("♛")
                if(member.guest) add("Guest")
                if(ordered) add("−"+number(member.health.max-member.health.hp))
                if(stale && row!=null) add("${row.age(wall)}s ago")
                if(member.floor.isNotBlank() && member.floor!=Stage.root.str("floor")) add(member.floor)
                if(member.instance.isNotBlank()) add(member.instance)
            }.joinToString(" · ")
            if(details.isNotEmpty()) text(g,details,119,y+4,120,.8f)
        }
        gauges.keys.retainAll(seen)
        g.pose().popMatrix()
    }
}
