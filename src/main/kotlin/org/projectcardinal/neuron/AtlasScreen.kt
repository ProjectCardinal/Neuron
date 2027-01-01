package org.projectcardinal.neuron

import com.google.gson.JsonObject
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import kotlin.math.pow

/** One page of the player's field atlas. Only server replies can change visible geography. */
class AtlasScreen(private val parent:Screen?): Screen(Component.literal("Field atlas")) {
    private data class Hit(val x:Int,val y:Int,val w:Int,val h:Int,val action:()->Unit) {
        fun contains(px:Int,py:Int)=px in x until x+w && py in y until y+h
    }
    private val hits=mutableListOf<Hit>()
    private var chart:Chart?=null
    private var pin=-1
    private var facing=false
    private var scale=1.0
    private var focusX=12.5
    private var focusZ=12.5
    private var focusTile=312
    fun gesture(dx: Double,dy: Double,zoom: Double,x: Double,y: Double) {
        if(listOf(dx,dy,zoom,x,y).any { !it.isFinite() }) return
        val next=(scale*1.25.pow(zoom)).coerceIn(1.0,5.0)
        val half=12.5/next
        fun move(center:Double,delta:Double,p:Double)=
            (center+25*((p-.5)*(1/scale-1/next)-delta/next)).coerceIn(half,25-half)
        focusX=move(focusX,dx,x)
        focusZ=move(focusZ,dy,y)
        scale=next
    }
    override fun mouseScrolled(x:Double,y:Double,dx:Double,dy:Double):Boolean {
        val span=minOf((width-174)/25,(height-64)/25).coerceAtLeast(4)*25.0
        gesture(0.0,0.0,dy,.5+(x-width/2)/span,.5+(y-height/2)/span)
        return true
    }
    private val hidden=mutableSetOf<String>()
    private var lens=0
    private var stackAt=-1
    private var stackIndex=0
    private val ruler=mutableListOf<Int>()
    private fun category(type:String)=if(type=="boss" || type=="spawn") "enemy" else type
    private fun label(tile:Int)=('A'+tile%25).toString()+(1+tile/25)
    private var holding=false
    private var pulse=0
    private var pending=0
    private var noticeTicks=0
    internal var error=""
    override fun init() { if(chart==null) request("open") }
    override fun isPauseScreen()=false
    override fun onClose() { stop(); minecraft.gui.setScreen(parent) }
    internal fun receive(value:Chart) {
        if(value.scope!=chart?.scope || value.floor!=chart?.floor) {
            pin=-1; stackAt=-1; ruler.clear(); lens=0
        }
        chart=value
        FieldJournal.charts[value.floor to value.scope]=value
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
        if(!event.isLeftMouse()) { pin=-1; stackAt=-1; ruler.clear(); return true }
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
        val turn=if(facing) Math.floorMod(kotlin.math.round((minecraft.player?.yRot?:0f)/90).toInt()+2,4) else 0
        button(if(facing) listOf("N ↑","E ↑","S ↑","W ↑")[turn] else "North",rx,top-8-step,w-44,active=facing) {
            facing=!facing
            gesture(0.0,0.0,-20.0,.5,.5)
        }
        val small=18
        button("<",x,top,small,enabled=a.floor>1) {request("open",a.floor-1,a.scope,0)}
        button(">",x+w-small,top,small,enabled=a.floor<100) {request("open",a.floor+1,a.scope,0)}
        button("Index / PNG",x,top+step*4) {
            minecraft.gui.setScreen(SurveyScreen(this,a,focusTile) { floor,scope,at ->
                request("open",floor,scope,0)
                focusTile=at
                val rotated=SurveyMath.rotate(at,turn)
                scale=3.0
                focusX=rotated%25+.5
                focusZ=rotated/25+.5
                gesture(0.0,0.0,0.0,.5,.5)
            })
        }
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
                val hit=Hit(x,y-step/2,w,step) {
                    if(!hidden.add(kind)) hidden.remove(kind)
                    stackAt=-1
                }
                hits.add(hit)
                text(name,x+15,y-4,if(kind in hidden)c.muted else if(hit.contains(mx,my))c.accent else c.text,w-14)
                if(kind in hidden) g.fill(x,y,x+minOf(w,font.width(name)+15),y+1,c.muted)
            }
        text("CART.  LV "+a.level,rx,top+2,c.accent)
        button("Make chart",rx,top+step,active=a.fresh,enabled=a.fresh && FloorPolicy.current.publishing) {request("publish")}
        val e=a.edition
        text(e?.let { "#"+it.id+"  "+it.author }?:"No editions",rx,top+step*2+2,c.muted)
        val half=w/2
        button("Prev",rx,top+step*3,half-1,enabled=a.page>0) {request("open",page=a.page-1)}
        button("Next",rx+half,top+step*3,w-half,enabled=a.older) {request("open",page=a.page+1)}
        val need=e?.required?:30
        button(if(a.level<need)"Copy  Lv "+need else "Copy chart",rx,top+step*4,enabled=FloorPolicy.current.publishing && e!=null && a.level>=need) {
            request("copy")
        }
        button(if(a.level<71)"Pins  Lv 71" else tactics.getOrNull(pin)?:"Add pin",rx,top+step*6,
            active=pin>=0,enabled=FloorPolicy.current.publishing && a.level>70) {lens=0; ruler.clear(); pin=if(pin==tactics.lastIndex)-1 else pin+1}
        val lenses=listOf("Map","Sources","Changes","Regions","Ruler")
        fun enabled(i:Int)=when(i) {
            1 -> a.borrowed!=null
            2 -> a.changes!=null
            4 -> a.width!=null && a.depth!=null
            else -> true
        }
        if(!enabled(lens)) lens=0
        button(lenses[lens]+"  >",rx,top+step*5,active=lens!=0) {
            do {lens=(lens+1)%lenses.size} while(!enabled(lens))
            pin=-1; ruler.clear(); stackAt=-1
        }
        val study=if(holding) "Study  "+(a.elapsed/1000)+"s" else if(a.level==100)"Hold 30s" else "Study  Lv 100"
        button(study,rx,top+step*7,enabled=a.level==100 && a.cells.isNotEmpty()) { holding=true; pulse=1 }
        if(holding) g.fill(rx,top+8*step-2,rx+w*a.elapsed/30000,top+8*step,c.accent)
        button("Locate me",rx,top+step*9) {request("open",null,null,0)}
        g.fill(left-2,top-2,right+2,bottom+2,c.border)
        g.fill(left,top,right,bottom,c.bottom)
        val cell=kotlin.math.ceil(pitch*scale).toInt()
        val originX=left+span/2-(focusX*cell).toInt()
        val originY=top+span/2-(focusZ*cell).toInt()
        fun tx(i:Int)=originX+SurveyMath.rotate(i,turn)%25*cell
        fun ty(i:Int)=originY+SurveyMath.rotate(i,turn)/25*cell
        g.enableScissor(left,top,right,bottom)
        for(i in 0..624) {
            val tx=tx(i)
            val ty=ty(i)
            if(tx+cell<left || ty+cell<top || tx>=right || ty>=bottom) continue
            val ink=when {
                i !in a.cells -> 0xff525861.toInt()
                lens==1 && a.borrowed?.contains(i)==true -> 0xff346493.toInt()
                lens==2 && a.changes?.contains(i)==true -> 0xff218264.toInt()
                lens==4 && i in ruler -> c.accent
                else -> c.panel
            }
            val rotated=SurveyMath.rotate(i,turn)
            g.fill(tx,ty,tx+cell-(if(rotated%5==4)1 else 0),ty+cell-(if(rotated/25%5==4)1 else 0),ink)
            if(i==a.at) {
                g.fill(tx-1,ty-1,tx+cell+1,ty+cell+1,c.accent)
                g.fill(tx+1,ty+1,tx+cell-1,ty+cell-1,c.bottom)
            }
        }
        val hover=if(mx in left until right && my in top until bottom && mx in originX until originX+25*cell &&
            my in originY until originY+25*cell) SurveyMath.rotate((mx-originX)/cell+(my-originY)/cell*25,-turn) else -1
        val shown=a.marks.filter {category(it.type) !in hidden}
        val under=shown.filter {it.at==hover}
        if(hover>=0) {
            val hx=tx(hover)
            val hy=ty(hover)
            g.fill(hx,hy,hx+cell,hy+cell,0x45ffffff)
            hits.add(Hit(hx,hy,cell,cell) {
                focusTile=hover
                when {
                    pin>=0 -> request("pin",at=hover)
                    lens==4 && hover in a.cells && ruler.size<64 -> ruler.add(hover)
                    under.isNotEmpty() -> {
                        stackIndex=if(stackAt==hover) (stackIndex+1)%under.size else 0
                        stackAt=hover
                    }
                }
            })
        }
        for(mark in shown) symbol(mark.type,tx(mark.at)+cell/2,ty(mark.at)+cell/2,((cell-3)/2).coerceIn(1,5))
        g.disableScissor()
        if(hover>=0) text(label(hover),rx,top+8*step+2,c.accent)
        val stack=if(stackAt>=0) shown.filter {it.at==stackAt} else under
        val selected=if(stackAt>=0) stackIndex else 0
        val details=stack.getOrNull(selected)?.let {
            label(it.at)+"  "+(if(stack.size>1) "${selected+1}/${stack.size} · Click to cycle   " else "")+it.name+"  "+it.detail
        }.orEmpty()
        val legend=when(lens) {
            1 -> "Blue tiles come from other charts."
            2 -> "Green tiles show new terrain or changed flags since this edition."
            3 -> listOf("NW","NE","SW","SE").mapIndexed {i,s->s+" "+a.quadrant(i)+"%"}.joinToString("   /   ")
            4 -> {
                val path=if(hover in a.cells && ruler.size<64) ruler+hover else ruler
                val blocks=path.zipWithNext().sumOf { (u,v)->a.distance(u,v) ?: 0.0 }
                "≈ "+kotlin.math.round(blocks).toLong()+" blocks  ·  Click surveyed tiles to measure. Right-click clears."
            }
            else -> ""
        }
        val hint=when {
            error.isNotEmpty()->error
            noticeTicks>0->a.notice
            holding->"Keep holding to chart safe locations."
            pin>=0->"Click a surveyed tile to toggle. Right-click to exit."
            lens==4->legend
            details.isNotEmpty()->details
            lens!=0->legend
            a.fresh->"Make chart shares your own discoveries. Trade the paper item."
            else->"Explore to chart new ground. Right-click a paper chart to claim."
        }
        text(hint,x,bottom+12,c.text,rx+w-x)
    }
}
