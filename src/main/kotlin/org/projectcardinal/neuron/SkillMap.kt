package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.Items
import net.minecraft.world.item.ItemStack
import org.projectcardinal.neuron.Mastery.Node
import org.projectcardinal.neuron.Mastery.Tree
import org.projectcardinal.neuron.Theme.Companion.alpha
import kotlin.math.*

/** One General map and one horizontal track per server-provided discipline. */
class SkillMap @JvmOverloads constructor(private val parent: Screen, initial: String = "") : DeckScreen("Skill trees") {
    private var branch = initial
    val focusedTreeId get() = branch
    private val general get() = Stage.mastery?.general
    private val trees get() = Stage.mastery?.trees.orEmpty()
    private val tabs get() = listOfNotNull(general?.graph) + trees
    private val overview get() = branch.isEmpty()
    private val tree get() = if (overview) general?.graph else trees.find { it.id == branch }
    private val split get() = width - (width / 3).coerceIn(115,178)
    private val bottom get() = height - 34
    private val cx get() = (split+2)*.5
    private val cy get() = (bottom+33)*.5
    private val rowHeight get() = ((bottom-33)/8).coerceIn(18,26)
    private val visible get() = min(4,tabs.size)
    private val rowEnd get() = 33+rowHeight*visible
    private var firstRow = 0
    private var selected = ""
    private var book: SkillNotebook? = null
    private fun notebook(t: Tree): SkillNotebook {
        return book?.takeIf { it.tree === t } ?: SkillNotebook(t,general?.points ?: 0).also { book = it }
    }

    private fun jumpTo(t: Tree, id: String) {
        select(id)
        val v=view(t,zoom)
        val anchor=v.anchor(t.byId.getValue(id))
        panX=-anchor.x
        panY=-anchor.y
        clamp(v)
    }

    internal fun follow(forward: Boolean) {
        val t=tree ?: return
        val links=if (forward) t.children[selected].orEmpty() else t.byId[selected]?.requires.orEmpty()
        if (links.size==1) jumpTo(t,links.single())
        if (links.size>1) minecraft.gui.setScreen(Fork(t,links))
    }

    private inner class Fork(private val graph: Tree, private val links: List<String>) : DeckScreen("Linked nodes") {
        private var page=0
        override fun init() {
            val limit=((height-86)/23).coerceAtLeast(1)
            links.drop(page*limit).take(limit).forEachIndexed { i,id ->
                val node=graph.byId.getValue(id)
                val row=button(font.plainSubstrByWidth(node.name,208),width/2-110,40+23*i,220,false) {
                    if (tree===graph) jumpTo(graph,id)
                    onClose()
                }
                if (i==0) setInitialFocus(row)
            }
            button("<",width/2-110,height-33,45,false) { page--; rebuildWidgets() }.active=page>0
            button("Back",width/2-60,height-33,120,false,this::onClose)
            button(">",width/2+65,height-33,45,false) { page++; rebuildWidgets() }.active=(page+1)*limit<links.size
        }
        override fun isPauseScreen()=false
        override fun onClose() { minecraft.gui.setScreen(this@SkillMap) }
    }

    private inner class Inspect(private val graph: Tree, private val n: Node) : DeckScreen("Skill notebook") {
        private val plan=notebook(graph)
        private var note=""
        private var previewAngle=0f
        private val gear=mutableMapOf<String,MutableList<String>>()
        private fun readGear() {
            val p=minecraft.player ?: return
            gear.clear()
            val ids=mapOf("attack_damage" to "strength","movement_speed" to "agility","max_health" to "vitality",
                "attack_speed" to "dexterity","armor" to "defence","knockback_resistance" to "stability")
            for(slot in net.minecraft.world.entity.EquipmentSlot.entries) {
                val item=p.getItemBySlot(slot)
                if(item.isEmpty) continue
                item.forEachModifier(slot) { attribute,modifier ->
                    val key=BuiltInRegistries.ATTRIBUTE.getKey(attribute.value())?.path
                    ids[key]?.let { track ->
                        val op=modifier.operation().name.lowercase().replace('_',' ')
                        gear.getOrPut(track) { mutableListOf() }.add(item.hoverName.string.take(40)+"   "+modifier.amount()+" "+op)
                    }
                }
            }
        }
        override fun mouseDragged(event: MouseButtonEvent,dx: Double,dy: Double):Boolean {
            if(event.isLeftMouse() && event.x()<width/2-70) {
                previewAngle=(previewAngle+dx.toFloat()*.02f*PlayOptions.previewGain/100)%(2*PI).toFloat()
                return true
            }
            return super.mouseDragged(event,dx,dy)
        }
        private var offset=0
        override fun isPauseScreen()=false
        override fun onClose() { minecraft.gui.setScreen(this@SkillMap) }
        override fun tick() {
            if (minecraft.player==null) minecraft.gui.setScreen(null)
            else if (tree!==graph) onClose()
        }
        override fun init() {
            readGear()
            val x=width/2-147
            button(if (plan.pinned==n.id) "Unpin A" else "Pin as A",x,height-56,68,false) {
                plan.pinned=if(plan.pinned==n.id) null else n.id
                rebuildWidgets()
            }.active=!n.unique
            button("Plan path",x+72,height-56,74,false) {
                note=if(plan.plan(n.id)) "Preview only. No points spent." else "Already covered or over budget"
            }.active=overview && !n.unlocked
            button("Undo",x+150,height-56,65,false) {
                plan.planned.lastOrNull()?.let { plan.planned.remove(it) }
                note=""
            }
            button("Back",x+219,height-56,75,true,this::onClose)
        }
        override fun mouseScrolled(x:Double,y:Double,horizontal:Double,vertical:Double):Boolean {
            offset=(offset-vertical.sign.toInt()).coerceAtLeast(0)
            return true
        }
        override fun keyPressed(event: KeyEvent):Boolean {
            when(event.input()) {
                InputConstants.KEY_DOWN -> offset++
                InputConstants.KEY_UP -> offset=max(0,offset-1)
                else -> return super.keyPressed(event)
            }
            return true
        }
        override fun extractBackground(g:GuiGraphicsExtractor) {
            super.extractBackground(g)
            val c=palette()
            val x=width/2-147
            g.pose().pushMatrix().translate(x+34f,76f).rotate(previewAngle)
            glyph(g,n,n.icon,0.0,0.0,52.0)
            g.pose().popMatrix()
            g.text(font,"Drag to turn",x+3,116,c.muted,false)
            val lines=mutableListOf<String>()
            fun line(s:String) {
                var rest=s
                while(rest.isNotBlank()) {
                    val cut=font.plainSubstrByWidth(rest,214).length.coerceAtLeast(1)
                    lines+=rest.take(cut)
                    rest=rest.drop(cut).trimStart()
                }
            }
            line(n.name)
            if (!n.unique) {
                line("Additional nodes  "+plan.cost(n.id).size)
                plan.pinned?.let { line("A   "+graph.byId.getValue(it).name); line(plan.compare(n.id)) }
            }
            if (overview) line("Preview   "+plan.remaining+" pt left")
            line(n.description)
            n.style.effects.forEach(::line)
            general?.tracks?.filter { track ->
                track.id==n.icon || n.id=="origin" || (n.description+" "+n.style.effects.joinToString()).contains(track.name,true)
            }?.forEach { track ->
                val learned=track.slots.withIndex().filter { it.value.owned }
                line(track.name+"   "+learned.size+" learned")
                line(track.bonus)
                learned.forEach { (i,slot) ->
                    line("  #"+(i+1)+"   "+slot.style.effects.ifEmpty { listOf(track.bonus) }.joinToString())
                }
                val disclosed=general?.gear?.get(track.id) ?: gear[track.id].orEmpty()
                disclosed.forEach { line("Gear   "+it) }
            }
            if (plan.planned.isNotEmpty()) line("Planned   "+plan.planned.joinToString { graph.byId.getValue(it).name })
            val rows=((height-111)/11).coerceAtLeast(1)
            offset=min(offset,max(0,lines.size-rows))
            lines.drop(offset).take(rows).forEachIndexed { i,s -> g.text(font,s,x+77,37+11*i,if (i+offset==0)c.accent else c.text,false) }
            g.centeredText(font,note.ifEmpty { if(lines.size>rows) "Scroll / arrows for more" else "Local preview only" },width/2,height-69,c.muted)
        }
    }
    private fun inspect() {
        val t=tree ?: return
        val node=t.byId[selected] ?: return
        minecraft.gui.setScreen(Inspect(t,node))
    }
    private var infoScroll = 0
    private var maxScroll = 0
    private var zoom = 1.0
    private var panX = 0.0
    private var panY = 0.0
    private var dragging = false
    private var mouseMode = false
    private var stamp = emptyList<String>()
    private var pending = -1L
    private var requested = 0.0
    private var feedback = ""
    private var travelling = -5.0
    private var before: Tree? = null
    private var previousView = doubleArrayOf(1.0,0.0,0.0)
    private var generalView = previousView
    private var generalFocus = "origin"
    private val clock get() = System.nanoTime()/1e9
    private var purchase: Button? = null
    private val stacks = mutableMapOf<String,ItemStack>()
    private val textures = mutableMapOf<String,Identifier?>()
    private var drawnSequence = -1L
    private val tiles = Identifier.withDefaultNamespace("textures/block/deepslate_tiles.png")
    private data class Spot(val node: Node, val x: Double, val y: Double)
    private val pick get() = if (overview) general?.picks?.get(selected) else null
    private val canSpend get() = pending<0 && pick?.let { general?.canBuy(it.track.id,it.number) } == true

    override fun init() {
        button("Inspect",width-80,6,72,false,this::inspect)
        stamp = tabs.map { it.id }
        if (branch !in stamp) branch=stamp.firstOrNull().orEmpty()
        if (selected !in tree?.byId.orEmpty()) selected=defaultNode()
        reveal()
        button("-",9,bottom+5,19,false) { scaleBy(.8,cx,cy) }
        button("Fit",31,bottom+5,32,false) { fit() }
        button("+",66,bottom+5,19,false) { scaleBy(1.25,cx,cy) }
        purchase = if (overview) button("Spend 1 pt",90,bottom+5,split-96,true) { buy() } else null
        updateButton()
        button(if (overview || general==null) "Back" else "General",split,bottom+5,width-split-9,!overview,this::onClose)
    }

    private fun updateButton() {
        purchase?.apply {
            active = canSpend
            val label = when {
                pending>=0 -> "Saving..."
                pick==null -> "Select a node"
                pick?.slot?.owned==true -> "Learned"
                general?.points==0 -> "No points"
                !active -> "Locked"
                else -> "Spend 1 pt"
            }
            if (message.string != label) message=Component.literal(label)
        }
    }

    private fun buy() {
        val chosen=pick ?: return
        if (!canSpend || progress()<1) return
        if (Stage.upgrade(chosen.track.id,chosen.number)) {
            pending=Stage.mastery!!.sequence
            requested=clock
            feedback=""
        } else feedback="Unavailable"
        updateButton()
    }

    private fun select(id: String) {
        selected=id
        infoScroll=0
        feedback=""
        updateButton()
    }

    private fun defaultNode(): String {
        val nodes=tree?.nodes.orEmpty()
        return if (overview) generalFocus else (nodes.firstOrNull { it.unique }
            ?: nodes.filter { it.unlocked }.maxByOrNull { it.at } ?: nodes.firstOrNull())?.id.orEmpty()
    }

    override fun tick() {
        if (minecraft.player==null || !ScenePlayer.verified(minecraft.connection) || tabs.isEmpty()) {
            minecraft.gui.setScreen(null)
            return
        }
        if (pending>=0 && ((Stage.mastery?.sequence ?: -1)>pending || clock-requested>4)) {
            feedback=when {
                Stage.mastery?.sequence==pending -> "No reply. Retry."
                general?.accepted==false -> "Changed. Retry."
                else -> ""
            }
            pending=-1
        }
        if (stamp!=tabs.map { it.id }) rebuildWidgets()
        else if (selected !in tree?.byId.orEmpty()) select(defaultNode())
        updateButton()
    }

    private fun progress(): Double {
        if (Stage.reduced(minecraft)) return 1.0
        val t=((clock-travelling)/.44).coerceIn(0.0,1.0)
        return t*t*(3-2*t)
    }

    private fun choose(id: String) {
        if (id==branch || id !in stamp) return
        val source=tree
        previousView=doubleArrayOf(zoom,panX,panY)
        if (overview) {
            generalFocus=selected
            generalView=previousView
        }
        branch=id
        fit()
        before=source
        if (overview) {
            zoom=generalView[0]; panX=generalView[1]; panY=generalView[2]
        }
        select(defaultNode())
        mouseMode=false
        travelling=clock
        rebuildWidgets()
    }

    private fun fit() {
        panX=0.0
        panY=0.0
        zoom=1.0
        dragging=false
        infoScroll=0
        travelling=-5.0
        before=null
    }

    private fun reveal() {
        val i=stamp.indexOf(branch)
        firstRow=firstRow.coerceIn(max(0,i-visible+1),max(0,i)).coerceAtMost(tabs.size-visible)
    }

    private fun inside(x:Double,y:Double) = x>=8 && x<split-6 && y>=33 && y<bottom
    private fun side(x:Double,y:Double) = if (x>=split && x<width-8 && y>=33 && y<rowEnd)
        tabs.getOrNull(firstRow+(y.toInt()-33)/rowHeight) else null

    private fun view(t:Tree,z:Double) = SkillProjection(t,split-14,bottom-33,z,if (t.id=="") general else null)
    private fun spots(t: Tree,v: SkillProjection,px:Double,py:Double) = t.nodes.map { n ->
        val p=v.anchor(n)
        Spot(n,cx+px+p.x,cy+py+p.y)
    }

    private fun clamp(v:SkillProjection) {
        panX=panX.coerceIn(-v.limitX,v.limitX)
        panY=panY.coerceIn(-v.limitY,v.limitY)
    }

    private fun scaleBy(factor:Double,x:Double,y:Double) {
        val next=(zoom*factor).coerceIn(1.0,4.0)
        val ratio=next/zoom
        panX=panX*ratio+(x-cx)*(1-ratio)
        panY=panY*ratio+(y-cy)*(1-ratio)
        zoom=next
        tree?.let { clamp(view(it,zoom)) }
    }

    private fun hit(list:List<Spot>,r:Double,x:Double,y:Double):Spot? {
        if (!inside(x,y)) return null
        return list.filter { abs(x-it.x)<=r+2 && abs(y-it.y)<=r+2 }.minByOrNull { hypot(x-it.x,y-it.y) }
    }

    override fun isPauseScreen() = false
    override fun onClose() {
        if (overview || general==null) minecraft.gui.setScreen(parent) else choose("")
    }

    override fun mouseMoved(x: Double,y: Double) { mouseMode=true }
    override fun mouseClicked(event: MouseButtonEvent, twice: Boolean): Boolean {
        val x=event.x()
        val y=event.y()
        if (event.isLeftMouse() && x>=split && y>rowEnd && y<bottom) { inspect(); return true }
        if (event.isLeftMouse()) side(x,y)?.let { choose(it.id); return true }
        if (!inside(x,y)) return super.mouseClicked(event,twice)
        if (event.isRightMouse()) {
            tree?.let {
                val v=view(it,zoom)
                hit(spots(it,v,panX,panY),v.radius,x,y)?.let { s -> select(s.node.id) }
            }
            inspect()
            return true
        }
        if (event.isLeftMouse() && progress()==1.0) {
            mouseMode=true
            tree?.let {
                val v=view(it,zoom)
                hit(spots(it,v,panX,panY),v.radius,x,y)?.let { s -> select(s.node.id) }
            }
            dragging=true
        }
        return true
    }
    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        if (!dragging) return super.mouseDragged(event,dx,dy)
        panX+=dx; panY+=dy
        tree?.let { clamp(view(it,zoom)) }
        return true
    }
    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        dragging=false
        return super.mouseReleased(event)
    }
    override fun mouseScrolled(x: Double,y: Double,horizontal: Double,vertical: Double): Boolean {
        if (x>=split && y in 33.0..bottom.toDouble()) {
            val direction=-vertical.sign.toInt()
            if (y<rowEnd) firstRow=(firstRow+direction).coerceIn(0,tabs.size-visible)
            else infoScroll=(infoScroll+direction*12).coerceIn(0,maxScroll)
            return true
        }
        if (!inside(x,y)) return super.mouseScrolled(x,y,horizontal,vertical)
        scaleBy(if (vertical>0) 1.25 else .8,x,y)
        return true
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        mouseMode=false
        val code=event.input()
        if (code==InputConstants.KEY_I) { inspect(); return true }
        if (code==InputConstants.KEY_Q || code==InputConstants.KEY_E) {
            val step=if(code==InputConstants.KEY_Q) -1 else 1
            if (stamp.isNotEmpty()) choose(stamp[Math.floorMod(stamp.indexOf(branch)+step,stamp.size)])
            return true
        }
        if (code==InputConstants.KEY_RETURN && focused==null && overview) { buy(); return true }
        val (dx,dy)=when(code) {
            InputConstants.KEY_LEFT -> -1 to 0
            InputConstants.KEY_RIGHT -> 1 to 0
            InputConstants.KEY_UP -> 0 to -1
            InputConstants.KEY_DOWN -> 0 to 1
            else -> return super.keyPressed(event)
        }
        val t=tree ?: return true
        val v=view(t,zoom)
        val points=spots(t,v,panX,panY)
        val here=points.find { it.node.id==selected } ?: return true
        val next=points.filter { (it.x-here.x)*dx+(it.y-here.y)*dy>.1 }.minByOrNull {
            hypot(it.x-here.x,it.y-here.y) + abs((it.y-here.y)*dx+(it.x-here.x)*dy)*.85
        } ?: return true
        select(next.node.id)
        panX+=next.x.coerceIn(30.0,split-27.0)-next.x
        panY+=next.y.coerceIn(55.0,bottom-22.0)-next.y
        clamp(v)
        return true
    }

    private fun icon(id: String) = stacks.getOrPut(id) {
        if (id.startsWith("minecraft:")) {
            val item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).orElse(Items.AMETHYST_SHARD)
            return@getOrPut ItemStack(if (item == Items.AIR) Items.AMETHYST_SHARD else item)
        }
        ItemStack(when(id) {
            "apple" -> Items.APPLE
            "crystal" -> Items.AMETHYST_SHARD
            "strength" -> Items.IRON_AXE
            "agility" -> Items.LEATHER_BOOTS
            "vitality" -> Items.GOLDEN_APPLE
            "defence" -> Items.IRON_CHESTPLATE
            "dexterity" -> Items.RABBIT_FOOT
            "stability" -> Items.ANVIL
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

    private fun color(id:String) = when (id) {
        "strength" -> 0xffff825c.toInt()
        "agility" -> 0xff75e6aa.toInt()
        "vitality" -> 0xffff729a.toInt()
        "dexterity" -> gold
        "defence" -> 0xff76baff.toInt()
        "stability" -> 0xffc199ff.toInt()
        else -> palette().accent
    }

    private fun text(g: GuiGraphicsExtractor, label:String, x:Double, y:Double, ink:Int, size:Float=1f) {
        g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).scale(size)
        g.text(font,label,-font.width(label)/2,-4,ink,false)
        g.pose().popMatrix()
    }

    private fun item(g:GuiGraphicsExtractor,id:String,x:Double,y:Double,size:Double) {
        g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).scale((size/16).toFloat())
        g.item(icon(id),-8,-8)
        g.pose().popMatrix()
    }

    private fun glyph(g:GuiGraphicsExtractor,n:Node,fallback:String,x:Double,y:Double,size:Double) {
        n.style.model?.let { Wardrobe.model(it) }?.let {
            g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).scale((size/16).toFloat())
            g.item(it,-8,-8)
            g.pose().popMatrix()
            return
        }
        val key = n.style.texture
        if (key != null && !textures.containsKey(key)) {
            val asset = Identifier.fromNamespaceAndPath("projectcardinal","textures/gui/skills/$key.png")
            textures[key] = asset.takeIf { minecraft.resourceManager.getResource(it).isPresent }
        }
        val texture = key?.let { textures[it] }
        if (texture == null) return item(g,n.style.item ?: fallback,x,y,size)
        g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).scale((size/16).toFloat())
        g.blit(GuiPipeline.TEXTURED,texture,-8,-8,0f,0f,16,16,16,16)
        g.pose().popMatrix()
    }

    private fun route(g:GuiGraphicsExtractor,a:Spot,b:Spot,ink:Int,lit:Boolean,solid:Boolean) {
        val dx=b.x-a.x
        val dy=b.y-a.y
        val length=hypot(dx,dy)
        g.pose().pushMatrix().translate(a.x.toFloat(),a.y.toFloat()).rotate(atan2(dy,dx).toFloat())
        if (solid) {
            g.fill(0,-1,length.roundToInt(),1,alpha(ink,if (lit) 245 else 137))
        } else {
            g.pose().scale(.5f)
            for(i in 0 until (length*2).toInt() step 6)
                g.fill(i,-1,i+3,2,alpha(ink,if(lit) 240 else 155))
        }
        g.pose().popMatrix()
    }

    private fun drawGraph(g:GuiGraphicsExtractor,t:Tree,spots:List<Spot>,r:Double,focus:String) {
        val c=palette()
        val map=spots.associateBy { it.node.id }
        val plan=if (tree===t) notebook(t) else null
        val path=plan?.path(focus).orEmpty()
        val tracing=path.size>1
        val main=t.id.isEmpty()
        for (b in spots) for (parent in b.node.requires) {
            val a=map.getValue(parent)
            val hot=b.node.id in path
            val ink=when {
                hot -> c.light
                b.node.style.holder != null -> b.node.style.holder
                main -> color(b.node.icon)
                b.node.unlocked -> c.accent
                else -> c.muted
            }
            route(g,a,b,if(tracing && !hot)c.border else ink,hot || (!tracing && b.node.unlocked),b.node.unlocked || hot)
        }
        if (!main) {
            val bonus=spots.lastOrNull { it.node.unique }
            if (bonus!=null) {
                val y=(bonus.y-r-5).roundToInt()
                g.fill(16,y,split-14,y+1,alpha(gold,95))
                if (bonus.x+r+70 < split) text(g,"Discovered",bonus.x+r+38,bonus.y,gold,.82f)
            }
        }
        for ((n,x,y) in spots) {
            if (x+r+8<8 || x-r-8>split || y+r+10<32 || y-r-8>bottom) continue
            val hot=n.id==focus
            val origin=n.id=="origin" && main
            val active=n.unlocked
            val ready=n.requires.all { t.byId.getValue(it).unlocked }
            val hue=when {
                n.style.holder != null -> n.style.holder
                origin || n.unique -> gold
                main -> color(n.icon)
                active || hot -> c.accent
                else -> c.muted
            }
            val radius=(r*if(origin) 1.32 else 1.0).roundToInt().coerceAtLeast(5)
            val ix=x.roundToInt()
            val iy=y.roundToInt()
            val w=radius*2
            val left=ix-radius
            val top=iy-radius
            val outline=if (hot) c.text else if (active || (main && ready)) hue else alpha(hue,154)
            surface(g,left-1,top-1,w+2,w+3,0xff080b11.toInt())
            surface(g,left,top,w,w,outline)
            g.fill(left+1,top+1,left+w-1,top+w-1,c.top)
            g.fillGradient(left+1,top+1,left+w-1,top+w-1,alpha(hue,if(active) 128 else 50),alpha(hue,14))
            if (hot || n.unique) {
                val ink=if (hot) c.text else gold
                for (ax in listOf(-1,1)) for (ay in listOf(-1,1)) {
                    val u=ix+ax*(radius+2)
                    val v=iy+ay*(radius+2)
                    g.fill(u,v,u-ax*4,v-ay,ink)
                    g.fill(u,v,u-ax,v-ay*4,ink)
                }
            }
            val slot=if(main) general?.picks?.get(n.id)?.number else null
            val fallback=when (slot) {
                2,3,5,6,8 -> when(n.icon) {
                    "strength" -> "fire"
                    "agility" -> "feather"
                    "vitality" -> "apple"
                    "defence" -> "guard"
                    "dexterity" -> "arrow"
                    else -> "crystal"
                }
                else -> n.icon
            }
            glyph(g,n,fallback,x,y,radius*1.48)
            if (n.id in plan?.planned.orEmpty()) {
                g.fill(left,top+w-2,left+w,top+w,gold)
            }
            if (tracing && n.id !in path) g.fill(left,top,left+w,top+w,alpha(c.top,135))
            if (active && !origin) {
                g.fill(left+2,top+w-1,left+w-2,top+w+1,hue)
            } else if (main && ready && !origin) {
                g.fill(ix+radius-3,iy+radius-3,ix+radius+2,iy+radius+2,c.top)
                g.fill(ix+radius-1,iy+radius-3,ix+radius,iy+radius+2,hue)
                g.fill(ix+radius-3,iy+radius-1,ix+radius+2,iy+radius,hue)
            }
            if (!main && !n.unique) {
                val amount=if(n.at==0) "Start" else n.at.toString()
                text(g,amount,x,y+radius+6,if (active) c.light else c.muted,.75f)
            }
        }
    }

    private fun navigation(g:GuiGraphicsExtractor) {
        val c=palette()
        val w=width-9-split
        for ((i,t) in tabs.drop(firstRow).take(visible).withIndex()) {
            val y=33+i*rowHeight
            val mid=y+rowHeight/2
            val active=t.id==branch
            val hot=side(g.mouseX().toDouble(),g.mouseY().toDouble())===t
            val isRoot=t.id.isEmpty()
            val amount=if(isRoot) "${general?.points} pt" else "Lv ${t.level}"
            val measure=font.width(amount)*.77f
            val scale=min(1f,(w-measure-32)/max(1,font.width(t.name)))
            g.fill(split,y,split+w,y+rowHeight-1,if (active || hot) c.hover else c.panel)
            if (active) g.fill(split,y,split+2,y+rowHeight-1,c.accent)
            val root=t.nodes.firstOrNull { it.requires.isEmpty() && !it.unique }
            if (root==null) item(g,t.id,split+12.0,mid.toDouble(),14.0)
            else glyph(g,root,root.icon,split+12.0,mid.toDouble(),14.0)
            text(g,t.name,split+23.0+font.width(t.name)*scale/2,mid.toDouble(),if(active) c.light else c.text,scale)
            text(g,amount,width-14.0-measure/2,mid.toDouble(),if(isRoot) gold else c.muted,.77f)
            if(!isRoot) g.fill(split+3,y+rowHeight-2,split+3+(w-4)*(if(t.level>=1000) 100 else t.xp)/100,y+rowHeight-1,c.accent)
        }
        if(tabs.size>visible) {
            val h=rowEnd-33
            g.fill(width-8,33+h*firstRow/tabs.size,width-6,33+h*(firstRow+visible)/tabs.size,c.accent)
        }
    }
    private fun details(g:GuiGraphicsExtractor,t:Tree,n:Node) {
        val c=palette()
        val top=rowEnd+5
        val scale=if (width-split<140) .8f else .9f
        val w=((width-split-23)/scale).toInt()
        val lines=mutableListOf<Pair<String,Int>>()
        fun wrap(value:String,ink:Int) {
            var rest=value.trim()
            while(rest.isNotEmpty()) {
                val fit=font.plainSubstrByWidth(rest,w).length.coerceAtLeast(1)
                val end=if(fit==rest.length) fit else rest.lastIndexOf(' ',fit).takeIf { it>0 } ?: fit
                lines.add(rest.take(end) to ink)
                rest=rest.drop(end).trimStart()
            }
        }
        val stat=if (overview) general?.picks?.get(n.id) else null
        val hue=n.style.holder ?: if(n.unique) gold else color(n.icon)
        if (overview && stat==null) {
            val stats=general?.tracks.orEmpty()
            val step=min(14f,(bottom-top-6f)/max(1,stats.size))
            val factor=min(scale,step/12)
            g.fill(split,top,width-9,bottom,c.panel)
            for ((i,track) in stats.withIndex()) {
                val rank="${track.slots.count { it.owned }}/${track.slots.size}"
                val col=((width-split-23)/factor).toInt()
                val ink=track.slots.first().style.holder ?: color(track.id)
                g.pose().pushMatrix().translate(split+7f,top+3f+step*(i+.5f)).scale(factor)
                g.text(font,font.plainSubstrByWidth(track.name,col-font.width(rank)-5),0,-4,ink,false)
                g.text(font,rank,col-font.width(rank),-4,c.text,false)
                g.pose().popMatrix()
            }
            maxScroll=0
            return
        } else if (stat!=null) {
            val count=stat.track.slots.count { it.owned }
            wrap("Rank $count / ${stat.track.slots.size}",hue)
            wrap(n.description,c.text)
            val left=n.requires.count { !t.byId.getValue(it).unlocked }
            wrap(when {
                n.unlocked -> "Learned"
                left>0 -> "Requires $left linked "+if(left==1) "node" else "nodes"
                else -> "Cost  1 point"
            },if(left>0) c.muted else gold)
            if (feedback.isNotBlank()) wrap(feedback,c.light)
            val parents = n.requires.filter { it != "origin" }
            if (parents.isNotEmpty()) wrap("Prerequisites",c.muted)
            for (id in parents) {
                val parent=t.byId.getValue(id)
                wrap(parent.name,if(parent.unlocked) c.accent else c.muted)
            }
        } else {
            if (n.unique) wrap("Unique",gold)
            else {
                val status=if (n.unlocked) "Learned" else "Locked"
                wrap("$status   Lv ${n.at}",if(n.unlocked) c.accent else c.muted)
            }
            wrap(n.description,c.text)
            if (!n.unique && n.requires.isNotEmpty()) {
                wrap("Prerequisites",c.muted)
                for(id in n.requires) {
                    val parent=t.byId.getValue(id)
                    wrap(parent.name,if(parent.unlocked) c.accent else c.muted)
                }
            }
        }
        n.style.effects.forEach { wrap(it,hue) }
        val h=bottom-top
        val spacing=((h/scale-30)/max(1,lines.size)).toInt().coerceIn(10,12)
        maxScroll=max(0,30+lines.size*spacing-(h/scale).toInt())
        infoScroll=infoScroll.coerceIn(0,maxScroll)
        g.fill(split,top,width-9,bottom,c.panel)
        g.enableScissor(split,top,width-8,bottom)
        g.pose().pushMatrix().translate(split+7f,top-infoScroll*scale).scale(scale)
        glyph(g,n,n.icon,8.0,13.0,16.0)
        g.text(font,font.plainSubstrByWidth(n.name,w-20),20,9,c.text,false)
        g.fill(0,24,w,25,c.border)
        lines.forEachIndexed { i,(line,ink) -> g.text(font,line,0,30+i*spacing,ink,false) }
        g.pose().popMatrix()
        if(maxScroll>0) {
            val y=top+(h-12)*infoScroll/maxScroll
            g.fill(width-11,y,width-9,y+12,c.accent)
        }
        g.disableScissor()
    }

    override fun extractBackground(g:GuiGraphicsExtractor) {
        val sequence = Stage.mastery?.sequence ?: -1L
        if (sequence != drawnSequence) {
            drawnSequence=sequence
            stacks.clear()
            textures.clear()
        }
        super.extractBackground(g)
        val t=tree ?: return
        val c=palette()
        val next=general?.next ?: 0
        val mode=if(overview) (if(next==0) "General" else "Next point in $next levels") else t.name+"   "+(if(t.level>=1000) "Max" else "${t.xp}/100 XP")
        val title=font.plainSubstrByWidth(mode,width-206)
        g.text(font,title,width-86-font.width(title),11,c.accent,false)
        val v=view(t,zoom)
        clamp(v)
        val points=spots(t,v,panX,panY)
        val phase=progress()
        val hover=if(mouseMode && !dragging && phase==1.0)
            hit(points,v.radius,g.mouseX().toDouble(),g.mouseY().toDouble())?.node else null
        val n=hover ?: t.byId[selected]
        g.enableScissor(8,33,split-6,bottom)
        for (x in 8 until split-6 step 32) for (y in 33 until bottom step 32)
            g.blit(GuiPipeline.TEXTURED,tiles,x,y,0f,0f,32,32,32,32)
        g.fillGradient(8,33,split-6,bottom,alpha(c.top,181),alpha(c.top,212))
        // Dive through the map, with the same enlarged General network left under the track.
        val prior=before
        if (phase<.54 && prior!=null) {
            val q=phase/.54
            val z=previousView[0]*(if(prior.id=="") 1+q*1.6 else 1-q*.28)
            val back=view(prior,z)
            drawGraph(g,prior,spots(prior,back,previousView[1]*z/previousView[0],previousView[2]*z/previousView[0]),back.radius,"")
            g.nextStratum()
            g.fill(8,33,split-6,bottom,alpha(c.top,(255*q).toInt()))
        } else {
            val q=((phase-.54)/.46).coerceIn(0.0,1.0)
            if (!overview) general?.graph?.let { bg ->
                val ghost=view(bg,2.6)
                drawGraph(g,bg,spots(bg,ghost,0.0,0.0),ghost.radius,"")
                g.nextStratum()
                g.fill(8,33,split-6,bottom,alpha(c.top,232))
            }
            val visibleView=if (q>=1) v else view(t,zoom*(if(overview) 1+1.6*(1-q) else .72+.28*q))
            drawGraph(g,t,if(q>=1) points else spots(t,visibleView,panX,panY),visibleView.radius,n?.id.orEmpty())
            if(q<1) {
                g.nextStratum()
                g.fill(8,33,split-6,bottom,alpha(c.top,(255*(1-q)).toInt()))
            }
        }
        g.disableScissor()
        g.nextStratum()
        navigation(g)
        if (n!=null) details(g,t,n)
        if (!overview) text(g,"Q / E   Switch", (split+85)*.5,bottom+15.0,c.muted,.85f)
    }
}
