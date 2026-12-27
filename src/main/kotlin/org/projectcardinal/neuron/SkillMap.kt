package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.world.item.Items
import net.minecraft.world.item.ItemStack
import org.projectcardinal.neuron.Mastery.Node
import org.projectcardinal.neuron.Theme.Companion.alpha
import kotlin.math.*

/** The game node supplies the graph. This screen only inspects the current player's visible paths. */
class SkillMap @JvmOverloads constructor(private val parent: Screen, initial: String = "") : DeckScreen("SKILL TREES") {
    private var branch = initial
    private var selected = ""
    private var zoom = 1.0
    private var panX = 0.0
    private var panY = 0.0
    private var dragging = false
    private var mouseMode = false
    private val trees get() = Stage.mastery?.trees.orEmpty()
    private val tree get() = trees.find { it.id == branch } ?: trees.firstOrNull()
    private val split get() = width - (width / 3).coerceIn(115,180)
    private val bottom get() = height - 34
    private val stacks = mutableMapOf<String,ItemStack>()
    private data class Spot(val node: Node, val x: Int, val y: Int, val joint: SkeletonAtlas.Point?)
    private var stamp: List<String> = emptyList()

    override fun init() {
        stamp = trees.map { it.id }
        branch = tree?.id.orEmpty()
        val capacity = ((width - 115) / 58).coerceAtLeast(1)
        val count = minOf(capacity,trees.size)
        val start = (trees.indexOf(tree) - count/2).coerceIn(0,trees.size-count)
        val step = (width-115) / max(1,count)
        trees.drop(start).take(count).forEachIndexed { i,t ->
            button(font.plainSubstrByWidth(t.name,step-8),104+i*step,6,step-4,t.id==branch) { choose(t.id) }
        }
        button("-",10,bottom+5,20,false) { scaleBy(1/1.25,split/2,bottom/2) }
        button("Fit",33,bottom+5,37,false) { fit() }
        button("+",73,bottom+5,20,false) { scaleBy(1.25,split/2,bottom/2) }
        button("Back",split+7,bottom+5,width-split-17,true,this::onClose)
        if (tree?.byId?.containsKey(selected) != true) selected = defaultNode()
    }

    private fun defaultNode(): String {
        val t = tree ?: return ""
        return (t.nodes.firstOrNull { it.unique } ?: t.nodes.filter { it.unlocked }.maxByOrNull { it.at }
            ?: t.nodes.firstOrNull())?.id.orEmpty()
    }

    private fun choose(id: String) {
        branch = id
        selected = defaultNode()
        fit()
        rebuildWidgets()
    }

    private var turning = false
    private var angle: Double? = null
    private val startNanos=System.nanoTime()
    private val time get()=if (Stage.reduced(minecraft)) 0.0 else (System.nanoTime()-startNanos)/1e9
    private fun yaw(seconds: Double)=angle ?: (.44*sin(seconds*.88))

    private fun fit() {
        zoom=1.0
        panX=0.0
        panY=0.0
        angle=null
    }
    private fun inside(x: Double,y: Double) = x>=7 && x<split-4 && y>=34 && y<bottom-2

    private fun projection(t: Mastery.Tree): SkillProjection {
        val view=SkillProjection(t,split-15,bottom-34,zoom)
        panX=panX.coerceIn(-view.limitX,view.limitX)
        panY=panY.coerceIn(-view.limitY,view.limitY)
        return view
    }

    private fun spots(t: Mastery.Tree, view: SkillProjection) = t.nodes.map { n ->
        val anchor=view.anchor(n)
        Spot(n,(split/2.0+panX+anchor.x).roundToInt(),
            ((bottom+33)/2.0+panY+anchor.y).roundToInt(),anchor.joint)
    }

    private fun spots()=tree?.let { spots(it,projection(it)) }.orEmpty()

    private fun scaleBy(factor: Double,x: Int,y: Int) {
        val next=(zoom*factor).coerceIn(1.0,3.0)
        val ratio=next/zoom
        panX=panX*ratio+(x-split/2)*(1-ratio)
        panY=panY*ratio+(y-(bottom+31)/2)*(1-ratio)
        zoom=next
        if (next==1.0) { panX=0.0; panY=0.0 }
    }

    private fun hit(points: List<Spot>,x: Double,y: Double): Spot? {
        if (!inside(x,y)) return null
        return points.minByOrNull { hypot(x-it.x,y-it.y) }?.takeIf { hypot(x-it.x,y-it.y)<=16 }
    }

    override fun isPauseScreen() = false
    override fun onClose() { minecraft.gui.setScreen(parent) }
    override fun tick() {
        if (minecraft.player==null || !ScenePlayer.verified(minecraft.connection)) minecraft.gui.setScreen(null)
        else if (trees.isEmpty()) onClose()
        else if (trees.map { it.id } != stamp) rebuildWidgets()
        else if (tree?.byId?.containsKey(selected) != true) selected=defaultNode()
    }

    override fun mouseMoved(x: Double,y: Double) { mouseMode=true }
    override fun mouseClicked(event: MouseButtonEvent, twice: Boolean): Boolean {
        if (!inside(event.x(),event.y())) return super.mouseClicked(event,twice)
        if (event.isLeftMouse()) {
            mouseMode=true
            val point=hit(spots(),event.x(),event.y())
            if (point!=null) selected=point.node.id
            dragging=true
        } else if (event.isRightMouse()) {
            turning=true
            angle=yaw(time)
        }
        return true
    }
    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        if (turning) {
            angle=yaw(time)+dx*.021
            return true
        }
        if (!dragging) return super.mouseDragged(event,dx,dy)
        panX+=dx; panY+=dy
        return true
    }
    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        turning=false
        dragging=false
        return super.mouseReleased(event)
    }
    override fun mouseScrolled(x: Double,y: Double,horizontal: Double,vertical: Double): Boolean {
        if (!inside(x,y)) return super.mouseScrolled(x,y,horizontal,vertical)
        scaleBy(if (vertical>0) 1.25 else 1/1.25,x.toInt(),y.toInt())
        return true
    }
    override fun keyPressed(event: KeyEvent): Boolean {
        mouseMode=false
        val code=event.input()
        if (code==InputConstants.KEY_Q || code==InputConstants.KEY_E) {
            if (trees.isNotEmpty()) choose(trees[Math.floorMod(trees.indexOf(tree)+if(code==InputConstants.KEY_Q) -1 else 1,trees.size)].id)
            return true
        }
        val (dx,dy)=when(code) {
            InputConstants.KEY_LEFT -> -1 to 0
            InputConstants.KEY_RIGHT -> 1 to 0
            InputConstants.KEY_UP -> 0 to -1
            InputConstants.KEY_DOWN -> 0 to 1
            else -> return super.keyPressed(event)
        }
        val points=spots()
        val here=points.find { it.node.id==selected } ?: return true
        val next=points.filter { (it.x-here.x)*dx+(it.y-here.y)*dy>0 }.minByOrNull {
            hypot((it.x-here.x).toDouble(),(it.y-here.y).toDouble()) + abs((it.y-here.y)*dx+(it.x-here.x)*dy)*.4
        } ?: return true
        selected=next.node.id
        panX+=next.x.coerceIn(28,split-26)-next.x
        panY+=next.y.coerceIn(54,bottom-23)-next.y
        return true
    }

    private fun icon(id: String) = stacks.getOrPut(id) {
        ItemStack(when(id) {
            "sword" -> Items.IRON_SWORD
            "slash" -> Items.GOLDEN_SWORD
            "dual","edge" -> Items.DIAMOND_SWORD
            "boots" -> Items.DIAMOND_BOOTS
            "wing" -> Items.ELYTRA
            "feather" -> Items.FEATHER
            "wind" -> Items.WIND_CHARGE
            "bow" -> Items.BOW
            "fork" -> Items.CROSSBOW
            "eye" -> Items.ENDER_EYE
            "scope" -> Items.SPYGLASS
            "arrow" -> Items.SPECTRAL_ARROW
            "web" -> Items.COBWEB
            "rain" -> Items.ARROW
            "sun" -> Items.SUNFLOWER
            "star" -> Items.NETHER_STAR
            "moon" -> Items.PHANTOM_MEMBRANE
            "prism" -> Items.END_CRYSTAL
            "eclipse" -> Items.DRAGON_EGG
            "totem" -> Items.TOTEM_OF_UNDYING
            "heavy" -> Items.NETHERITE_SWORD
            "guard" -> Items.SHIELD
            "hammer" -> Items.MACE
            "gear" -> Items.HEAVY_CORE
            "fire" -> Items.FIRE_CHARGE
            "rock" -> Items.POINTED_DRIPSTONE
            "anvil" -> Items.ANVIL
            "wall" -> Items.NETHERITE_CHESTPLATE
            "peak" -> Items.AMETHYST_CLUSTER
            "anchor" -> Items.RESPAWN_ANCHOR
            else -> Items.AMETHYST_SHARD
        })
    }
    private val gold = 0xffffcb69.toInt()
    // Fractional line weights keep the bone and path layers distinct at high GUI scales.
    private fun stroke(g: GuiGraphicsExtractor,x: Double,y: Double,endX: Double,endY: Double,weight: Double,ink: Int) {
        val dx=endX-x
        val dy=endY-y
        g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).rotate(atan2(dy,dx).toFloat())
            .scale((hypot(dx,dy)/100).toFloat(),(weight*.5).toFloat())
        g.fill(0,-1,100,1,ink)
        g.pose().popMatrix()
    }

    private fun orbit(g: GuiGraphicsExtractor,x: Double,y: Double,rx: Double,ry: Double,ink: Int,segments: Int,
                      start: Double=0.0,extent: Double=2*PI) {
        var px=x+rx*cos(start)
        var py=y+ry*sin(start)
        for (i in 1..segments) {
            val a=start+extent*i/segments
            val u=x+rx*cos(a)
            val v=y+ry*sin(a)
            stroke(g,px,py,u,v,.48,ink)
            px=u
            py=v
        }
    }

    private fun field(g: GuiGraphicsExtractor,body: SkeletonAtlas.Pose,seconds: Double) {
        val c=palette()
        val s=body.scale
        val x=body.x
        val y=body.y+233*s
        g.fillGradient(7,33,split-4,bottom,c.top,c.bottom)
        for (i in 0..9) {
            val r=(300-i*26)*s
            orbit(g,x,y,r,r,alpha(c.glow,if(i%3==0) 47 else 20),72)
        }
        for (i in 0 until 120) {
            val a=i*PI/60
            val r=if(i%5==0) 289 else 298
            stroke(g,x+s*r*cos(a),y+s*r*sin(a),x+s*304*cos(a),y+s*304*sin(a),.6,alpha(c.accent,86))
        }
        // A double helix drawn on the same axis as the projected bones.
        for (j in 0..1) {
            var px=x
            var py=y
            for (i in 0..90) {
                val a=i*PI/28+j*PI+seconds*.35
                val u=x+244*s*cos(a)
                val v=body.y+s*(i*5.5+32*sin(a))
                if (i>0) stroke(g,px,py,u,v,.6,alpha(c.glow,(47+25*sin(a)).toInt()))
                if (i%6==0) {
                    val k=u.roundToInt()
                    val l=v.roundToInt()
                    g.fill(k,l,k+1,l+1,alpha(c.accent,110))
                }
                px=u
                py=v
            }
        }
        for (i in 0..40) {
            val h=42+(bottom-51)*i/40
            val w=if (i%5==0) 5 else 2
            g.fill(8,h,8+w,h+1,alpha(c.muted,100))
            g.fill(split-6-w,h,split-6,h+1,alpha(c.muted,100))
        }
        for (i in 0..2) {
            val r=(111+15*i)*s
            orbit(g,x,body.y+490*s,r,r*.15,alpha(c.glow,134-42*i),48)
        }
        val scan=if (Stage.reduced(minecraft)) null else 249-251*cos(seconds*1.42)
        if (scan!=null) {
            val v=body.y+s*scan
            orbit(g,x,v,s*183,s*19,alpha(c.glow,103),64)
            stroke(g,x-s*195,v,x+s*195,v,.65,alpha(c.accent,97))
        }
        body.draw(g,c,scan)
    }

    private fun edge(g: GuiGraphicsExtractor,a: Spot,b: Spot,color: Int,lit: Boolean,seconds: Double) {
        val x=a.x.toDouble()
        val y=a.y.toDouble()
        val dx=(b.x-a.x).toDouble()
        val dy=(b.y-a.y).toDouble()
        val d=hypot(dx,dy)
        stroke(g,x,y,x+dx,y+dy,3.2,alpha(color,if(lit) 36 else 14))
        stroke(g,x,y,x+dx,y+dy,if(lit) 1.05 else .8,color)
        if (lit && seconds>0 && d>20) {
            val f=.2+.6*((seconds*.69)%1)
            stroke(g,x+dx*f,y+dy*f,x+dx*(f+4/d),y+dy*(f+4/d),1.6,palette().text)
        }
    }

    private fun emblem(g: GuiGraphicsExtractor,p: Spot,hot: Boolean,reachable: Boolean,seconds: Double) {
        val c=palette()
        val (n,x,y)=p
        val color=when { n.unique -> gold; n.unlocked -> c.accent; reachable -> c.secondary; else -> c.muted }
        val radius=if(hot) 9 else 8
        g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).scale(.5f)
        val r=radius*2
        for (i in -r until r) {
            val w=sqrt((r*r)-(i+.5).pow(2)).roundToInt()
            g.fill(-w,i,w,i+1,c.top)
            g.fill(-w,i,w,i+1,alpha(color,if (n.unlocked) 40 else 14))
        }
        orbit(g,0.0,0.0,r.toDouble(),r.toDouble(),color,32)
        for (j in 0..2) {
            val a=2*j*PI/3+if(hot) seconds else -.6
            orbit(g,0.0,0.0,r+2.0,r+2.0,if(hot) c.text else color,9,a,1.3)
        }
        g.pose().popMatrix()
        if(hot) {
            for (j in 0..3) {
                val a=j*PI/2-seconds*.6
                orbit(g,x.toDouble(),y.toDouble(),11.0,11.0,color,8,a,.88)
            }
        }
        g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).scale(if(hot) .82f else .71f)
        g.item(icon(n.icon),-8,-8)
        g.pose().popMatrix()
        g.nextStratum()
        if (!n.unlocked) {
            g.fill(x+3,y+2,x+10,y+10,c.top)
            g.outline(x+5,y+3,3,5,c.muted)
            g.fill(x+4,y+5,x+9,y+9,if(reachable) c.light else c.muted)
        }
    }

    private fun inspect(g:GuiGraphicsExtractor,t:Mastery.Tree,n:Node) {
        val c=palette()
        val x=split+9
        val w=width-x-11
        val hue=if(n.unique) gold else c.accent
        g.fill(split,33,width-7,bottom,c.panel)
        g.fill(split,33,split+1,bottom,c.border)
        g.fill(split,33,split+1,58,hue)
        g.enableScissor(split,33,width-7,bottom)
        fun label(s:String,y:Int,color:Int) = g.text(font,font.plainSubstrByWidth(s,w),x,y,color,false)
        val xp=if(t.level==1000) "MAX" else t.xp.toString()+"/100 XP"
        label("Lv. "+t.level,41,c.text)
        g.text(font,xp,x+w-font.width(xp),41,c.muted,false)
        g.fill(x,54,x+w,57,c.border)
        g.fill(x,54,x+if(t.level==1000) w else w*t.xp/100,57,c.accent)
        val state=when { n.unique -> "UNIQUE"; n.unlocked -> "LEARNED"; else -> "LOCKED" }
        g.item(icon(n.icon),x,65)
        g.text(font,state,x+21,69,if(n.unlocked) hue else c.muted,false)
        label(n.name,88,c.text)
        var y=103
        var line=""
        for (word in n.description.split(' ')) {
            val more=if(line.isEmpty()) word else "$line $word"
            if (font.width(more)>w && line.isNotEmpty()) {
                label(line,y,c.muted)
                line=word
                y+=10
            } else line=more
        }
        if (line.isNotEmpty()) { label(line,y,c.muted); y+=10 }
        if (n.unique) {
            g.disableScissor()
            return
        }
        y+=6
        g.fill(x,y,x+w,y+1,c.border)
        y+=7
        if (n.requires.isEmpty()) {
            label("Starting skill",y,c.accent)
        } else {
            val count=n.requires.count { t.byId.getValue(it).unlocked }
            label("Lv. "+n.at+"   /   "+count+" of "+n.requires.size,y,
                if(t.level>=n.at && count==n.requires.size) hue else c.muted)
            for (id in n.requires) {
                y+=11
                val req=t.byId.getValue(id)
                label((if(req.unlocked) "+ " else "- ")+req.name,y,if(req.unlocked) c.light else c.muted)
            }
        }
        g.disableScissor()
    }

    override fun extractBackground(g:GuiGraphicsExtractor) {
        super.extractBackground(g)
        val t=tree ?: return
        val c=palette()
        val view=projection(t)
        val points=spots(t,view)
        val focus=(if (mouseMode && !dragging) hit(points,g.mouseX().toDouble(),g.mouseY().toDouble()) else null)
            ?: points.find { it.node.id==selected } ?: points.firstOrNull()
        g.enableScissor(7,33,split-4,bottom)
        val seconds=time
        val body=SkeletonAtlas.Pose(view.scale,split/2.0+panX,
            (bottom+33)/2.0+panY-244*view.scale,yaw(seconds))
        val cx=split/2
        val cy=(bottom+31)/2
        field(g,body,seconds)
        g.nextStratum()
        for (p in points) {
            val joint=p.joint ?: continue
            val x=body.x+body.u(joint)*body.scale
            val y=body.y+body.v(joint)*body.scale
            val color=if(p==focus) c.text else alpha(c.accent,128)
            val steps=max(1,(hypot(p.x-x,p.y-y)/3).roundToInt())
            for (step in 0 until steps) {
                val u=(p.x-x)/steps
                val v=(p.y-y)/steps
                stroke(g,x+u*step,y+v*step,x+u*(step+.6),y+v*(step+.6),.58,color)
            }
            orbit(g,x,y,3.0,3.0,color,18)
            if(p==focus) orbit(g,x,y,5.0,5.0,c.accent,24)
        }
        val byId=points.associateBy { it.node.id }
        val path=mutableSetOf<String>()
        fun trace(n:Node) {
            if (path.add(n.id)) n.requires.forEach { trace(t.byId.getValue(it)) }
        }
        if(focus!=null) trace(focus.node)
        val children=t.children[focus?.node?.id].orEmpty()
        for (p in points) for (id in p.node.requires) {
            val a=byId.getValue(id)
            val color=when {
                p.node.id in children && id==focus?.node?.id -> c.glow
                p.node.id in path -> if(p.node.unlocked) c.light else c.secondary
                p.node.unlocked -> c.accent
                else -> c.border
            }
            edge(g,a,p,color,p.node.unlocked,seconds)
        }
        for (p in points) emblem(g,p,p==focus,p.node.requires.all { t.byId.getValue(it).unlocked },seconds)
        if (zoom==1.0 && panX==0.0 && panY==0.0 && split>194 && t.nodes.size<=12 &&
            points.none { it.x<64 && it.y<71 }) {
            // Count only public skills so the readout cannot hint at undiscovered awards.
            val total=t.nodes.count { !it.unique }
            val known=t.nodes.count { !it.unique && it.unlocked }
            g.pose().pushMatrix().translate(18f,41f).scale(.7f)
            g.text(font,"LEARNED",0,0,c.muted,false)
            g.text(font,"$known / $total",0,12,c.light,false)
            for (i in 0 until total) {
                g.fill(4*i,25,4*i+3,28,if(i<known) c.accent else c.border)
            }
            g.pose().popMatrix()
        }
        if (points.none { it.x<75 && it.y>bottom-28 }) {
            g.pose().pushMatrix().translate(18f,bottom-14f).scale(.7f)
            val degrees=Math.floorMod(Math.toDegrees(yaw(seconds)).roundToInt()+180,360)-180
            g.text(font,"$degrees°   /   ${(zoom*100).roundToInt()}%",0,0,c.muted,false)
            g.pose().popMatrix()
        }
        g.disableScissor()
        g.nextStratum()
        if (focus!=null) inspect(g,t,focus.node)
        else g.centeredText(font,"No skills yet",cx,cy,c.muted)
        val help=if (split>=269) "RMB  Rotate    /    Q E  Switch" else "RMB   Rotate"
        g.text(font,font.plainSubstrByWidth(help,split-102),100,bottom+11,c.muted,false)
    }
}
