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
    private data class Spot(val node: Node, val x: Int, val y: Int)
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

    private fun fit() { zoom=1.0; panX=0.0; panY=0.0 }
    private fun inside(x: Double,y: Double) = x>=7 && x<split-4 && y>=34 && y<bottom-2

    private fun spots(): List<Spot> {
        val t = tree ?: return emptyList()
        val nodes = t.nodes.takeIf { it.isNotEmpty() } ?: return emptyList()
        val cells = t.layout.values
        val minX=cells.minOf { it.column }; val maxX=cells.maxOf { it.column }
        val minY=cells.minOf { it.row }; val maxY=cells.maxOf { it.row }
        val dx = ((split-57.0) / max(1,maxX-minX)).coerceIn(35.0,76.0)*zoom
        val dy = ((bottom-78.0) / max(1,maxY-minY)).coerceIn(32.0,68.0)*zoom
        val extentX = dx*(maxX-minX)/2
        val extentY = dy*(maxY-minY)/2
        panX = panX.coerceIn(-extentX,extentX)
        panY = panY.coerceIn(-extentY,extentY)
        return nodes.map { n -> Spot(n,
            (split/2.0+panX+(t.layout.getValue(n.id).column-(maxX+minX)/2.0)*dx).roundToInt(),
            ((bottom+31)/2.0+panY+(t.layout.getValue(n.id).row-(maxY+minY)/2.0)*dy).roundToInt()) }
    }

    private fun scaleBy(factor: Double,x: Int,y: Int) {
        val next=(zoom*factor).coerceIn(1.0,3.0)
        val ratio=next/zoom
        panX=panX*ratio+(x-split/2)*(1-ratio)
        panY=panY*ratio+(y-(bottom+31)/2)*(1-ratio)
        zoom=next
        if (next==1.0) fit()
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
        } else fit()
        return true
    }
    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        if (!dragging) return super.mouseDragged(event,dx,dy)
        panX+=dx; panY+=dy
        return true
    }
    override fun mouseReleased(event: MouseButtonEvent): Boolean {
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
    private fun diamond(g:GuiGraphicsExtractor,x:Int,y:Int,r:Int,color:Int) {
        g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).rotate((PI/4).toFloat())
        g.fill(-r,-r,r,r,color)
        g.pose().popMatrix()
    }

    private fun edge(g:GuiGraphicsExtractor,a:Spot,b:Spot,color:Int,lit:Boolean) {
        val dx=(b.x-a.x).toDouble()
        val dy=(b.y-a.y-22).toDouble()
        val d=hypot(dx,dy).roundToInt()
        g.fill(a.x-1,a.y,a.x+1,a.y+12,color)
        g.fill(b.x-1,b.y-12,b.x+1,b.y,color)
        g.pose().pushMatrix().translate(a.x.toFloat(),a.y+11f).rotate(atan2(dy,dx).toFloat())
        g.fill(0,-3,d,3,alpha(color,if(lit) 36 else 12))
        g.fill(0,-1,d,1,color)
        if (lit && !Stage.reduced(minecraft)) {
            val at=(((System.nanoTime()/1_000_000)%1800)*d/1800).toInt()
            g.fill(at-2,-1,at+2,1,palette().text)
        }
        g.pose().popMatrix()
        if (d>18) diamond(g,(a.x+b.x)/2,(a.y+b.y)/2,2,color)
    }

    private fun emblem(g:GuiGraphicsExtractor,p:Spot,hot:Boolean,reachable:Boolean) {
        val c=palette()
        val (n,x,y)=p
        val color=when { n.unique -> gold; n.unlocked -> c.accent; reachable -> c.secondary; else -> c.border }
        if (hot || n.unlocked) diamond(g,x,y,12,alpha(color,40))
        if (hot) {
            diamond(g,x,y,11,c.light)
            diamond(g,x,y,10,c.top)
        }
        diamond(g,x,y,9,color)
        diamond(g,x,y,8,c.top)
        diamond(g,x,y,7,if (n.unlocked) alpha(color,68) else c.panel)
        g.item(icon(n.icon),x-8,y-8)
        g.nextStratum()
        if (!n.unlocked) {
            g.fill(x+5,y+5,x+13,y+13,c.top)
            g.outline(x+7,y+5,4,5,c.muted)
            g.fill(x+6,y+8,x+12,y+12,if(reachable) c.light else c.muted)
        }
        if (n.requires.size>1) {
            g.fill(x-3,y-14,x+4,y-12,color)
            g.fill(x-2,y-12,x+3,y-11,color)
            g.fill(x-1,y-11,x+2,y-10,color)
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
        val points=spots()
        val focus=(if (mouseMode && !dragging) hit(points,g.mouseX().toDouble(),g.mouseY().toDouble()) else null)
            ?: points.find { it.node.id==selected } ?: points.firstOrNull()
        g.enableScissor(7,33,split-4,bottom)
        g.fillGradient(7,33,split-4,bottom,alpha(c.panel,126),alpha(c.top,185))
        val cx=split/2; val cy=(bottom+31)/2
        for (x in 14 until split step 12) for (y in 39 until bottom step 12)
            g.fill(x,y,x+1,y+1,alpha(c.muted,50))
        for (r in listOf(48,87,122)) for (i in 0 until 120) {
            val a=PI*i/60
            val x=cx+(cos(a)*r).roundToInt()
            val y=cy+(sin(a)*r).roundToInt()
            g.fill(x,y,x+1,y+1,alpha(c.glow,56))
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
            edge(g,a,p,color,p.node.unlocked)
            if (t.children[id].orEmpty().size>1) diamond(g,a.x,a.y+13,2,color)
        }
        for (p in points) emblem(g,p,p==focus,p.node.requires.all { t.byId.getValue(it).unlocked })
        g.disableScissor()
        g.nextStratum()
        if (focus!=null) inspect(g,t,focus.node)
        else g.centeredText(font,"No skills yet",cx,cy,c.muted)
        val help=if (split>=269) "Drag to pan   /   Q E to switch" else "Q E   Switch"
        g.text(font,font.plainSubstrByWidth(help,split-102),100,bottom+11,c.muted,false)
    }
}
