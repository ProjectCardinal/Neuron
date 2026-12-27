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
import org.projectcardinal.neuron.SkillBone.XY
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
    private val tree get() = trees.find { it.id == branch }
    private val split get() = width - (width / 3).coerceIn(115,180)
    private val bottom get() = height - 34
    private val stacks = mutableMapOf<String,ItemStack>()
    private data class Spot(val node: Node, val x: Int, val y: Int)
    private var stamp: List<String> = emptyList()

    private val startNanos=System.nanoTime()
    private val clock get()=(System.nanoTime()-startNanos)/1e9
    private val time get()=if (Stage.reduced(minecraft)) 0.0 else clock
    private val skull=SkullView()

    override fun removed() {
        skull.close()
        super.removed()
    }

    private var turning=false
    private var angle: Double?=null
    private var bones=emptyMap<String,SkillBone>()
    private var preview=""
    private var travelStart=-2.0
    private var departing=""
    private var firstRow=0
    private var infoScroll=0
    private var source: SkeletonAtlas.Pose?=null
    private val cx get()=split/2.0
    private val cy get()=(bottom+33)/2.0
    private val overview get()=branch.isEmpty()
    val focusedTreeId: String get()=branch
    private val rowHeight get()=if(overview) 38 else 16
    private val rowTop get()=if(overview) 53 else 33
    private val visible get()=minOf(trees.size,if(overview) max(1,(bottom-rowTop-13)/rowHeight) else 3)
    private val rowEnd get()=rowTop+visible*rowHeight

    override fun init() {
        stamp=trees.map { it.id }
        bones=SkillBone.assign(stamp)
        if (branch !in bones) branch=""
        if (preview !in bones) preview=stamp.firstOrNull().orEmpty()
        if (tree?.byId?.containsKey(selected)!=true) selected=defaultNode()
        reveal(if(overview) preview else branch)
        button("-",10,bottom+5,20,false) { scaleBy(.8,cx.toInt(),cy.toInt()) }
        button("Fit",33,bottom+5,37,false) { fit() }
        button("+",73,bottom+5,20,false) { scaleBy(1.25,cx.toInt(),cy.toInt()) }
        button(if(overview) "Back" else "Skeleton",split+7,bottom+5,width-split-17,true,this::onClose)
    }

    private fun reveal(id:String) {
        val i=stamp.indexOf(id)
        firstRow=firstRow.coerceIn(max(0,i-visible+1),max(0,i)).coerceAtMost(trees.size-visible)
    }

    private fun sideAt(x:Double,y:Double):Mastery.Tree? {
        if(x<split || x>=width-7 || y<rowTop || y>=rowEnd) return null
        return trees.getOrNull(firstRow+(y.toInt()-rowTop)/rowHeight)
    }

    private fun defaultNode(): String {
        val t = tree ?: return ""
        return (t.nodes.firstOrNull { it.unique } ?: t.nodes.filter { it.unlocked }.maxByOrNull { it.at }
            ?: t.nodes.firstOrNull())?.id.orEmpty()
    }

    private fun idleYaw(seconds:Double)=.27*sin(max(0.0,seconds-2.0)*.7)

    private fun body(seconds:Double):SkeletonAtlas.Pose {
        val scale=min((bottom-46)/500.0,(split-30)/390.0)*zoom
        return SkeletonAtlas.Pose(scale,cx+panX,cy+panY-248*scale,angle ?: idleYaw(seconds))
    }

    private fun motion():Double {
        if(Stage.reduced(minecraft)) return 1.0
        val t=((clock-travelStart)/.48).coerceIn(0.0,1.0)
        return t*t*(3-2*t)
    }

    private fun choose(id:String) {
        if(id !in bones) return
        val from=if(overview) body(time) else null
        departing=branch
        branch=id
        mouseMode=false
        preview=id
        selected=defaultNode()
        fit()
        source=from
        travelStart=clock
        rebuildWidgets()
    }

    private fun fit() {
        zoom=1.0
        panX=0.0
        panY=0.0
        angle=null
        dragging=false
        turning=false
        infoScroll=0
        travelStart=-2.0
        source=null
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
            ((bottom+33)/2.0+panY+anchor.y).roundToInt())
    }

    private fun spots()=tree?.let { spots(it,projection(it)) }.orEmpty()

    private fun scaleBy(factor: Double,x: Int,y: Int) {
        val next=(zoom*factor).coerceIn(1.0,if(overview) 5.0 else 3.0)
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
    override fun onClose() {
        if(overview || trees.isEmpty()) return minecraft.gui.setScreen(parent)
        departing=branch
        branch=""
        fit()
        travelStart=clock
        rebuildWidgets()
    }

    override fun tick() {
        if (minecraft.player==null || !ScenePlayer.verified(minecraft.connection)) minecraft.gui.setScreen(null)
        else if (trees.isEmpty()) onClose()
        else if (trees.map { it.id } != stamp) rebuildWidgets()
        else if (!overview && tree?.byId?.containsKey(selected) != true) selected=defaultNode()
    }

    private fun boneAt(body:SkeletonAtlas.Pose,x:Double,y:Double):String? {
        if (!inside(x,y)) return null
        val mouse=XY(x,y)
        val nearest=bones.minByOrNull { it.value.project(body).distance(mouse) } ?: return null
        if(nearest.value.project(body).distance(mouse)<=max(7.0,body.scale*7)) return nearest.key
        if(trees.size<=5) for ((id,bone) in bones) {
            val p=tag(body,bone)
            if(abs(x-p.x)<24 && abs(y-p.y)<8) return id
        }
        return null
    }

    override fun mouseMoved(x: Double,y: Double) { mouseMode=true }
    override fun mouseClicked(event: MouseButtonEvent, twice: Boolean): Boolean {
        val x=event.x()
        val y=event.y()
        if(event.isLeftMouse()) sideAt(x,y)?.let { choose(it.id); return true }
        if (!inside(x,y)) return super.mouseClicked(event,twice)
        if (event.isLeftMouse()) {
            mouseMode=true
            if(overview) {
                boneAt(body(time),x,y)?.let { choose(it); return true }
            } else {
                hit(spots(),x,y)?.let { selected=it.node.id; infoScroll=0 }
            }
            dragging=true
        } else if (event.isRightMouse() && overview) {
            turning=true
            angle=angle ?: idleYaw(time)
        }
        return true
    }
    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        if (turning) {
            angle=(angle ?: 0.0)+dx*.021
            return true
        }
        if (!dragging) return super.mouseDragged(event,dx,dy)
        panX+=dx
        panY+=dy
        if(overview) {
            val limit=body(time).scale
            panX=panX.coerceIn(-172*limit,172*limit)
            panY=panY.coerceIn(-240*limit,240*limit)
        }
        return true
    }
    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        turning=false
        dragging=false
        return super.mouseReleased(event)
    }
    override fun mouseScrolled(x: Double,y: Double,horizontal: Double,vertical: Double): Boolean {
        if (x>=split && y>=33 && y<bottom) {
            val direction=-vertical.sign.toInt()
            if(overview || y<rowEnd) firstRow=(firstRow+direction).coerceIn(0,trees.size-visible)
            else infoScroll=max(0,infoScroll+direction*12)
            return true
        }
        if (!inside(x,y)) return super.mouseScrolled(x,y,horizontal,vertical)
        scaleBy(if (vertical>0) 1.25 else .8,x.toInt(),y.toInt())
        return true
    }
    override fun keyPressed(event: KeyEvent): Boolean {
        mouseMode=false
        val code=event.input()
        if (code==InputConstants.KEY_Q || code==InputConstants.KEY_E) {
            val step=if(code==InputConstants.KEY_Q) -1 else 1
            if (trees.isNotEmpty()) choose(trees[Math.floorMod(trees.indexOf(tree)+step,trees.size)].id)
            return true
        }
        if(overview && code==InputConstants.KEY_RETURN) { choose(preview); return true }
        val (dx,dy)=when(code) {
            InputConstants.KEY_LEFT -> -1 to 0
            InputConstants.KEY_RIGHT -> 1 to 0
            InputConstants.KEY_UP -> 0 to -1
            InputConstants.KEY_DOWN -> 0 to 1
            else -> return super.keyPressed(event)
        }
        if(overview) {
            if(stamp.isNotEmpty()) {
                preview=stamp[Math.floorMod(stamp.indexOf(preview)+dx+dy,stamp.size)]
                reveal(preview)
            }
            return true
        }
        val points=spots()
        val here=points.find { it.node.id==selected } ?: return true
        val next=points.filter { (it.x-here.x)*dx+(it.y-here.y)*dy>0 }.minByOrNull {
            hypot((it.x-here.x).toDouble(),(it.y-here.y).toDouble()) + abs((it.y-here.y)*dx+(it.x-here.x)*dy)*.4
        } ?: return true
        selected=next.node.id
        infoScroll=0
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
        skull.draw(g,body,c)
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

    private fun segment(g:GuiGraphicsExtractor,a:XY,b:XY,w:Double,color:Int) =
        stroke(g,a.x,a.y,b.x,b.y,w,color)

    private fun tag(body:SkeletonAtlas.Pose,bone:SkillBone):XY {
        val mid=bone.project(body).middle
        val side=if(mid.x<body.x) -1 else 1
        return XY((mid.x+side*55).coerceIn(38.0,split-34.0),mid.y+if(bone.start.y<130) -10 else 9)
    }

    private fun overviewBones(g:GuiGraphicsExtractor,body:SkeletonAtlas.Pose,hover:String,seconds:Double) {
        val c=palette()
        fun point(p:SkeletonAtlas.Point)=XY(body.x+body.u(p)*body.scale,body.y+body.v(p)*body.scale)
        var last:XY?=null
        for(i in 3..23) {
            val p=point(SkeletonAtlas.vertebra(i))
            last?.let { segment(g,it,p,1.15,c.light) }
            last=p
        }
        for ((id,bone) in bones) {
            val hot=id==hover
            val ink=if(hot) gold else c.light
            val line=bone.project(body)
            val route=bone.route.map(::point)
            for(i in 1..route.lastIndex) {
                val a=route[i-1]
                val b=route[i]
                segment(g,a,b,2.8,alpha(c.top,125))
                segment(g,a,b,if(hot) 1.2 else .85,ink)
                val t=seconds*.85%1
                if(seconds>0) segment(g,a.mix(b,t),a.mix(b,min(1.0,t+.17)),1.7,c.text)
            }
            val root=route.first()
            orbit(g,root.x,root.y,3.0,3.0,ink,16)
            segment(g,line.a,line.b,6.0,alpha(ink,64))
            segment(g,line.a,line.b,2.1,ink)
            val mid=line.middle
            orbit(g,mid.x,mid.y,5.0,5.0,ink,22)
            if(hot) orbit(g,mid.x,mid.y,7.0,7.0,ink,20,seconds,4.5)
            if(trees.size>5 || mid.y<39 || mid.y>bottom-5 || mid.x !in 12.0..split-10.0) continue
            val tag=tag(body,bone)
            val x=tag.x.roundToInt()
            val y=tag.y.roundToInt()
            segment(g,mid,tag,.7,ink)
            g.fill(x-24,y-7,x+24,y+7,c.top)
            g.fill(x-24,y+6,x+24,y+7,ink)
            val name=font.plainSubstrByWidth(trees.first { it.id==id }.name,45)
            g.text(font,name,x-font.width(name)/2,y-4,ink,false)
        }
    }

    /** The two ends move from the actual projected bone into the inspection plane. */
    private fun shaft(g:GuiGraphicsExtractor,line:SkillBone.Segment,amount:Double,bone:SkillBone) {
        val c=palette()
        val length=line.a.distance(line.b)
        val w=length*.052
        val dx=(line.b.y-line.a.y)*.052
        val dy=(line.a.x-line.b.x)*.052
        val kind=bone.label.substringAfter(' ')
        val hand=bone.side
        fun point(t:Double,side:Double):XY {
            val p=line.a.mix(line.b,t)
            // The radius flares at the wrist. The ball of the femur sits medial to its shaft.
            val proximal=exp(-((t-.055)*12).pow(2))
            val distal=exp(-((t-.95)*13).pow(2))
            val width=when(kind) {
                "radius" -> .64+.48*proximal+1.24*t.pow(6)
                "femur" -> 1.06+1.25*proximal+1.5*distal
                "humerus" -> .91+1.62*proximal+1.17*distal
                else -> .8+proximal+distal
            }
            val bow=when(kind) {
                "radius" -> .6*sin(PI*t)-.32*distal
                "femur" -> .52*sin(PI*t)-1.56*proximal
                "humerus" -> .26*sin(t*2*PI)-.62*proximal
                else -> .18*sin(t*2*PI)
            }
            val k=side*width+hand*bow
            return XY(p.x+k*dx,p.y+k*dy)
        }
        segment(g,line.a,line.b,w*5.0,alpha(c.glow,20))
        for (i in 0..39) {
            val t=i/40.0
            val end=t+.025
            val a=point(t,-1.0)
            val b=point(t,1.0)
            segment(g,a,b,length/37,alpha(c.glow,57))
            segment(g,a,point(end,-1.0),1.1,c.accent)
            segment(g,b,point(end,1.0),1.1,c.accent)
            segment(g,point(t,-.64),point(end,-.64),.65,c.light)
            segment(g,point(t,.55),point(end,.55),.65,c.glow)
            if(i%2==0) segment(g,a,b,.35,alpha(c.light,130))
        }
        fun cap(t:Double,side:Double,rx:Double,ry:Double) {
            val p=point(t,side)
            orbit(g,p.x,p.y,w*rx,w*ry,c.accent,32)
            orbit(g,p.x,p.y,w*rx*.76,w*ry*.76,alpha(c.light,122),24)
        }
        when(kind) {
            "radius" -> {
                cap(.04,0.0,1.14,.54)
                cap(.98,0.0,1.78,.63)
            }
            "femur" -> {
                cap(.044,-hand*.7,1.65,1.65)
                cap(.08,hand*.61,1.15,1.25)
                cap(.957,-.51,1.22,1.32)
                cap(.957,.51,1.22,1.32)
            }
            else -> {
                cap(.054,-hand*.28,1.98,1.73)
                cap(.96,-.4,1.24,1.08)
                cap(.96,.51,1.09,1.31)
            }
        }
        if(amount<1) segment(g,line.a,line.b,2.0,alpha(gold,(255*(1-amount)).toInt()))
    }

    private fun spineRoot(g:GuiGraphicsExtractor,bone:SkillBone,root:XY,points:List<Spot>) {
        val c=palette()
        val x=root.x-64
        val y=root.y
        for(i in -2..2) {
            val k=if(i==0) c.accent else c.border
            val v=y+5*i
            stroke(g,x-4,v,x+4,v,3.0,k)
            stroke(g,x-6,v-1,x-4,v+1,1.3,k)
            stroke(g,x+4,v+1,x+6,v-1,1.3,k)
        }
        val title=bone.vertebra
        g.text(font,title,(x-10-font.width(title)).toInt(),y.toInt()-4,c.light,false)
        for (p in points) if(!p.node.unique && p.node.requires.isEmpty()) {
            stroke(g,x+6,y,p.x.toDouble(),p.y.toDouble(),1.1,c.accent)
        }
    }
    private fun index(g:GuiGraphicsExtractor,hover:String) {
        val c=palette()
        val x=split
        val w=width-7-x
        g.fill(x,33,x+w,bottom,c.panel)
        if(overview) {
            g.text(font,"SKILL INDEX",x+7,39,c.text,false)
            val count=trees.size.toString()
            g.text(font,count,x+w-8-font.width(count),39,c.accent,false)
        }
        for(i in 0 until visible) {
            val t=trees[firstRow+i]
            val y=rowTop+i*rowHeight
            val active=if(overview) t.id==hover else branch==t.id
            val over=sideAt(g.mouseX().toDouble(),g.mouseY().toDouble())==t
            val color=if(active) c.accent else c.muted
            g.fill(x,y,x+w,y+rowHeight-1,if(active || over) c.hover else c.bottom)
            g.fill(x,y,x+2,y+rowHeight-1,color)
            val item=t.nodes.firstOrNull { !it.unique && it.requires.isEmpty() }?.icon.orEmpty()
            g.pose().pushMatrix().translate(x+12f,y+if(overview) 15f else 8f).scale(if(overview) .95f else .68f)
            g.item(icon(item),-8,-8)
            g.pose().popMatrix()
            val lv=if(overview) "Lv "+t.level else t.level.toString()
            val name=font.plainSubstrByWidth(t.name,w-32-font.width(lv))
            g.text(font,name,x+23,y+if(overview) 6 else 4,if(active) c.light else c.text,false)
            g.text(font,lv,x+w-6-font.width(lv),y+if(overview) 6 else 4,color,false)
            if(overview) {
                val bone=bones.getValue(t.id)
                g.pose().pushMatrix().translate(x+23f,y+19f).scale(.75f)
                g.text(font,bone.vertebra+" / "+bone.label,0,0,c.muted,false)
                g.pose().popMatrix()
                val xp=if(t.level>=1000) 100 else t.xp
                g.fill(x+7,y+30,x+w-6,y+32,c.border)
                g.fill(x+7,y+30,x+7+(w-13)*xp/100,y+32,c.accent)
            }
        }
        if(trees.size>visible) {
            val h=visible*rowHeight
            g.fill(x+w-2,rowTop+h*firstRow/trees.size,x+w,rowTop+h*(firstRow+visible)/trees.size,c.accent)
        }
        if(overview && bottom-rowEnd>=13) {
            g.text(font,if(visible<trees.size) "Scroll for more" else "Select a bone",x+7,(rowEnd+bottom)/2-4,c.muted,false)
        }
    }

    private fun inspect(g:GuiGraphicsExtractor,t:Mastery.Tree,n:Node) {
        val c=palette()
        val top=rowEnd+2
        val hue=if(n.unique) gold else c.accent
        val scale=.8f
        val w=((width-split-20)/scale).toInt()
        val lines=mutableListOf<Pair<String,Int>>()
        var line=""
        for (word in n.description.split(' ')) {
            val more=if(line.isEmpty()) word else "$line $word"
            if (font.width(more)>w && line.isNotEmpty()) {
                lines.add(line to c.muted)
                line=word
            } else line=more
        }
        if (line.isNotEmpty()) lines.add(line to c.muted)
        if (!n.unique) {
            lines.add("" to c.border)
            val count=n.requires.count { t.byId.getValue(it).unlocked }
            val heading=if(n.requires.isEmpty()) "Starting skill" else "Lv. "+n.at+"   /   "+count+" of "+n.requires.size
            lines.add(heading to if(t.level>=n.at && count==n.requires.size) hue else c.muted)
            for(id in n.requires) {
                val req=t.byId.getValue(id)
                lines.add(((if(req.unlocked) "+ " else "- ")+req.name) to if(req.unlocked) c.light else c.muted)
            }
        }
        val maxScroll=max(0,54+lines.size*11-((bottom-top)/scale).toInt())
        infoScroll=infoScroll.coerceIn(0,maxScroll)
        g.enableScissor(split,top,width-7,bottom)
        g.pose().pushMatrix().translate(split+7f,top-infoScroll*scale).scale(scale)
        val xp=if(t.level==1000) "MAX" else t.xp.toString()+"/100 XP"
        val state=when { n.unique -> "UNIQUE"; n.unlocked -> "LEARNED"; else -> "LOCKED" }
        g.text(font,state,0,7,if(n.unlocked) hue else c.muted,false)
        g.text(font,xp,w-font.width(xp),7,c.muted,false)
        g.fill(0,20,w,22,c.border)
        g.fill(0,20,if(t.level==1000) w else w*t.xp/100,22,hue)
        g.item(icon(n.icon),0,27)
        g.text(font,font.plainSubstrByWidth(n.name,w-20),20,31,c.text,false)
        lines.forEachIndexed { i,(text,color) ->
            val y=49+i*11
            if(text.isEmpty()) g.fill(0,y+3,w,y+4,c.border)
            else g.text(font,font.plainSubstrByWidth(text,w),0,y,color,false)
        }
        g.pose().popMatrix()
        if(maxScroll>0) {
            val y=top+(bottom-top-12)*infoScroll/maxScroll
            g.fill(width-9,y,width-7,y+12,c.accent)
        }
        g.disableScissor()
    }
    override fun extractBackground(g:GuiGraphicsExtractor) {
        super.extractBackground(g)
        if(trees.isEmpty() || bones.keys!=trees.map { it.id }.toSet()) return
        val c=palette()
        val seconds=time
        val view=tree?.let { projection(it) }
        val body=source ?: body(seconds)
        val mx=g.mouseX().toDouble()
        val my=g.mouseY().toDouble()
        val hover=if(overview && mouseMode && !dragging && !turning)
            sideAt(mx,my)?.id ?: boneAt(body,mx,my) ?: preview else preview
        val title=if(overview) "Spinal map" else tree!!.name+"  /  "+bones.getValue(branch).label
        val text=font.plainSubstrByWidth(title,width-124)
        g.text(font,text,width-16-font.width(text),12,c.accent,false)
        val t=tree
        val phase=motion()
        val switch=!overview && departing.isNotEmpty() && phase<1
        val amount=when {
            overview -> 1-phase
            switch -> abs(phase*2-1)
            else -> phase
        }
        val bone=bones[if(overview || (switch && phase<.5)) departing else branch]
        val start=bone?.project(body)
        val half=view?.halfLength ?: (bottom-34)/2.0-19
        val a=XY(cx+panX,cy+panY-half)
        val b=XY(cx+panX,cy+panY+half)
        val line=start?.let { SkillBone.Segment(it.a.mix(a,amount),it.b.mix(b,amount)) }
        g.enableScissor(7,33,split-4,bottom)
        g.fillGradient(7,33,split-4,bottom,c.top,c.bottom)
        if(amount<1) {
            g.pose().pushMatrix()
            // Follow both projected endpoints so the entire body shares the bone's zoom and roll.
            if(start!=null && line!=null) {
                fun heading(s:SkillBone.Segment)=atan2(s.b.y-s.a.y,s.b.x-s.a.x)
                val magnification=line.a.distance(line.b)/max(1.0,start.a.distance(start.b))
                g.pose().translate(line.middle.x.toFloat(),line.middle.y.toFloat())
                    .rotate((heading(line)-heading(start)).toFloat())
                    .scale(magnification.toFloat())
                    .translate(-start.middle.x.toFloat(),-start.middle.y.toFloat())
            }
            field(g,body,seconds)
            if(amount==0.0) overviewBones(g,body,hover,seconds)
            g.pose().popMatrix()
            g.nextStratum()
        }
        if(amount>0 && bone!=null && line!=null) {
            g.fill(7,33,split-4,bottom,alpha(c.top,(amount*224).toInt()))
            for (i in 1..5) orbit(g,cx,cy,i*18.0,i*18.0,alpha(c.glow,(36*amount).toInt()),64)
            shaft(g,line,amount,bone)
        }
        g.disableScissor()
        g.nextStratum()
        index(g,hover)
        val help=if(overview) "RMB   Rotate" else "Q E   Switch"
        g.text(font,font.plainSubstrByWidth(help,split-102),100,bottom+11,c.muted,false)
        if(t==null || phase<1 || view==null) return
        val points=spots(t,view)
        val focus=(if (mouseMode && !dragging) hit(points,mx,my) else null)
            ?: points.find { it.node.id==selected } ?: points.firstOrNull()
        g.enableScissor(7,33,split-4,bottom)
        spineRoot(g,bones.getValue(branch),XY(cx+panX,cy+panY-view.halfLength),points)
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
        g.disableScissor()
        g.nextStratum()
        if(focus!=null) inspect(g,t,focus.node)
        else g.centeredText(font,"No skills yet",cx.toInt(),cy.toInt(),c.muted)
    }
}
