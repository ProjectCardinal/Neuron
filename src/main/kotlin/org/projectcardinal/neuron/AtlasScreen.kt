package org.projectcardinal.neuron

import com.google.gson.JsonObject
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component

/** One page of the player's field atlas. Only server replies can change visible geography. */
class AtlasScreen(private val parent:Screen?): Screen(Component.literal("Field atlas")) {
    private data class Hit(val x:Int,val y:Int,val w:Int,val h:Int,val action:()->Unit) {
        fun contains(px:Int,py:Int)=px in x until x+w && py in y until y+h
    }
    private val hits=mutableListOf<Hit>()
    private var chart:Chart?=null
    private var pin=-1
    private var holding=false
    private var pulse=0
    private var pending=0
    private var noticeTicks=0
    internal var error=""
    override fun init() { if(chart==null) request("open") }
    override fun isPauseScreen()=false
    override fun onClose() { stop(); minecraft.gui.setScreen(parent) }
    internal fun receive(value:Chart) {
        if(value.scope!=chart?.scope || value.floor!=chart?.floor) pin=-1
        chart=value
        noticeTicks=if(value.notice.isEmpty()) 0 else 50
        if(value.elapsed==30000 || value.notice.isNotEmpty()) holding=false
        pending=0
        error=""
    }
    private fun request(op:String,floor:Int?=chart?.floor,scope:String?=chart?.scope,page:Int=chart?.page?:0,at:Int=-1) {
        if(!Atlas.available()) { error="Maps unavailable"; return }
        val r=JsonObject()
        r.addProperty("v",1)
        r.addProperty("op",op)
        if(floor!=null) {
            r.addProperty("floor",floor)
            r.addProperty("scope",scope)
            r.addProperty("page",page)
        }
        if(op=="copy") r.addProperty("id",chart?.edition?.id)
        if(op=="pin") { r.addProperty("label",tactics[pin]); r.addProperty("at",at) }
        Atlas.send(r)
        if(op!="study" && op!="stop") pending=50
    }
    override fun tick() {
        if(minecraft.player?.isAlive!=true || Stage.filming || !ScenePlayer.verified(minecraft.connection)) {
            minecraft.gui.setScreen(null)
            return
        }
        if(pending>0 && --pending==0) error="No reply. Reopen Maps."
        if(noticeTicks>0) noticeTicks--
        if(holding && --pulse<=0) { pulse=15; request("study") }
    }
    private fun stop() {
        if(holding) { holding=false; request("stop") }
    }
    override fun mouseClicked(event:MouseButtonEvent,twice:Boolean):Boolean {
        if(!event.isLeftMouse()) { pin=-1; return true }
        hits.lastOrNull { it.contains(event.x().toInt(),event.y().toInt()) }?.action?.invoke()
        return true
    }
    override fun mouseReleased(event:MouseButtonEvent):Boolean {
        if(event.isLeftMouse()) stop()
        return true
    }

    override fun extractRenderState(g:GuiGraphicsExtractor) {
        val c=ThemePreference.theme()
        val mx=g.mouseX()
        val my=g.mouseY()
        hits.clear()
        val pitch=minOf((width-174)/25,(height-64)/25).coerceAtLeast(4)
        val span=pitch*25
        val side=minOf(145,(width-span-20)/2)
        val left=(width-span)/2
        val right=left+span
        val top=(height-span)/2
        val bottom=top+span
        val x=left-side-5
        val rx=right+10
        val w=side-5
        val step=((span-4)/10).coerceIn(13,24)
        fun text(s:String,tx:Int,ty:Int,color:Int=c.text,max:Int=w) {
            g.text(font,font.plainSubstrByWidth(s,max),tx,ty,color,false)
        }
        fun button(s:String,bx:Int,by:Int,bw:Int=w,active:Boolean=false,enabled:Boolean=true,fn:()->Unit) {
            val hit=Hit(bx,by,bw,step-1,fn)
            val hot=enabled && hit.contains(mx,my)
            if(enabled) hits.add(hit)
            g.fill(bx,by,bx+bw,by+step-2,when { active->c.accent; hot->c.hover; else->c.panel })
            val label=font.plainSubstrByWidth(s,bw-2)
            text(label,bx+(bw-font.width(label))/2,by+(step-10)/2,when {
                active->c.top; !enabled->c.muted; hot->c.accent; else->c.text
            },bw)
        }
        g.fill(0,0,width,height,c.top)
        g.fill(x,top-8,rx+w,top-7,c.border)
        g.fill(x,bottom+6,rx+w,bottom+7,c.border)
        text("FIELD ATLAS",x,top-22,c.accent)
        button("Back",rx+w-42,top-8-step,42) { onClose() }
        val a=chart
        if(a==null) {
            text(error.ifEmpty { "Opening atlas..." },left,top,c.text,span)
            return
        }
        val colors=mapOf("town" to 0xffff625e.toInt(),"quest" to 0xff479bff.toInt(),
            "labyrinth" to c.light,"pin" to 0xff58e893.toInt())
        val gold=0xffffcf49.toInt()
        fun symbol(kind:String,cx:Int,cy:Int,r:Int) {
            val ink=colors[kind]?:gold
            g.fill(cx-r-1,cy-r-1,cx+r+2,cy+r+2,c.top)
            when(kind) {
                "town" -> {
                    g.fill(cx-r,cy,cx+r+1,cy+r+1,ink)
                    for(i in 0..r) g.fill(cx-i,cy-r+i,cx+i+1,cy-r+i+1,ink)
                    g.fill(cx,cy+1,cx+1,cy+r+1,c.top)
                }
                "quest" -> for(i in -r..r) {
                    val d=r-kotlin.math.abs(i)
                    g.fill(cx-d,cy+i,cx+d+1,cy+i+1,ink)
                }
                "pin" -> {
                    g.fill(cx-r,cy-r,cx-r+1,cy+r+1,ink)
                    g.fill(cx-r,cy-r,cx+r+1,cy+1,ink)
                }
                "labyrinth" -> {
                    g.fill(cx-r,cy-r,cx+r+1,cy+r+1,ink)
                    g.fill(cx-r+1,cy-r+1,cx+r,cy+r+1,c.top)
                }
                else -> for(i in 0..r) g.fill(cx-i,cy-r+2*i,cx+i+1,cy-r+2*i+2,ink)
            }
        }
        val coverage=a.cells.size*100/625
        text(a.scope.uppercase()+"   /   "+coverage+"%",left,top-22,c.text,span)
        text("N",right-7,top-22,c.muted)
        val small=18
        button("<",x,top,small,enabled=a.floor>1) {request("open",a.floor-1,a.scope,0)}
        button(">",x+w-small,top,small,enabled=a.floor<100) {request("open",a.floor+1,a.scope,0)}
        val number="F"+a.floor
        text(number,x+(w-font.width(number))/2,top+(step-9)/2)
        scopes.forEachIndexed { i,s ->
            button(listOf("Floor","Labyrinth","Boss room")[i],x,top+(i+1)*step,active=a.scope==s) {
                request("open",a.floor,s,0)
            }
        }
        listOf("town" to "Town","quest" to "Quest","labyrinth" to "Entrance","enemy" to "Danger","pin" to "Strategy")
            .forEachIndexed { i,(kind,name) ->
                val y=top+step*(5+i)+step/2
                symbol(kind,x+5,y,3)
                text(name,x+15,y-4,c.text,w-14)
            }
        text("CART.  LV "+a.level,rx,top+2,c.accent)
        button("Make chart",rx,top+step,active=a.fresh,enabled=a.fresh) {request("publish")}
        val e=a.edition
        text(e?.let { "#"+it.id+"  "+it.author }?:"No editions",rx,top+step*2+2,c.muted)
        val half=w/2
        button("Prev",rx,top+step*3,half-1,enabled=a.page>0) {request("open",page=a.page-1)}
        button("Next",rx+half,top+step*3,w-half,enabled=a.older) {request("open",page=a.page+1)}
        val need=e?.required?:30
        button(if(a.level<need)"Copy  Lv "+need else "Copy chart",rx,top+step*4,enabled=e!=null && a.level>=need) {
            request("copy")
        }
        button(if(a.level<71)"Pins  Lv 71" else tactics.getOrNull(pin)?:"Add pin",rx,top+step*6,
            active=pin>=0,enabled=a.level>70) {pin=if(pin==tactics.lastIndex)-1 else pin+1}
        val study=if(holding) "Study  "+(a.elapsed/1000)+"s" else if(a.level==100)"Hold 30s" else "Study  Lv 100"
        button(study,rx,top+step*7,enabled=a.level==100 && a.cells.isNotEmpty()) { holding=true; pulse=1 }
        if(holding) g.fill(rx,top+8*step-2,rx+w*a.elapsed/30000,top+8*step,c.accent)
        button("Locate me",rx,top+step*9) {request("open",null,null,0)}
        g.fill(left-2,top-2,right+2,bottom+2,c.border)
        g.fill(left,top,right,bottom,c.bottom)
        for(i in 0..624) {
            val tx=left+i%25*pitch
            val ty=top+i/25*pitch
            val ink=if(i in a.cells) c.panel else 0xff525861.toInt()
            g.fill(tx,ty,tx+pitch-(if(i%5==4)1 else 0),ty+pitch-(if(i/25%5==4)1 else 0),ink)
            if(i==a.at) {
                g.fill(tx-1,ty-1,tx+pitch+1,ty+pitch+1,c.accent)
                g.fill(tx+1,ty+1,tx+pitch-1,ty+pitch-1,c.bottom)
            }
        }
        val hover=if(mx in left until right && my in top until bottom) (mx-left)/pitch+(my-top)/pitch*25 else -1
        if(hover>=0) {
            val hx=left+hover%25*pitch
            val hy=top+hover/25*pitch
            g.fill(hx,hy,hx+pitch,hy+pitch,0x45ffffff)
            if(pin>=0) hits.add(Hit(hx,hy,pitch,pitch) {request("pin",at=hover)})
        }
        for(mark in a.marks) symbol(mark.type,left+mark.at%25*pitch+pitch/2,top+mark.at/25*pitch+pitch/2,
            ((pitch-3)/2).coerceIn(1,5))
        val details=a.marks.filter {it.at==hover}.joinToString("   /   ") {it.name+"  "+it.detail}
        val hint=when {
            error.isNotEmpty()->error
            noticeTicks>0->a.notice
            holding->"Keep holding to chart safe locations."
            pin>=0->"Click a surveyed tile to toggle. Right-click to exit."
            details.isNotEmpty()->details
            a.fresh->"Make chart shares your own discoveries. Trade the paper item."
            else->"Explore to chart new ground. Right-click a paper chart to claim."
        }
        text(hint,x,bottom+12,c.text,rx+w-x)
    }
}
