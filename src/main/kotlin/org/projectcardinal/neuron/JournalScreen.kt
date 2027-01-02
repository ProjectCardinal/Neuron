package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.crafting.display.*
import java.util.UUID

internal class JournalScreen(private val parent:Screen):DeckScreen("Field journal") {
    private val w get()=minOf(width-24,560)
    private val x get()=(width-w)/2
    private val half get()=w/2
    private val foot get()=height-28
    private var tab=0
    private var page=0
    private var query=""
    private var selected=0
    private var selectedKey=""
    private var favorite=false
    private var simple=false
    private var storage=false
    private var priority=false
    private var feedback=""
    private var elapsed=0
    private var gear=emptyList<ItemStack>()
    private var recipes:List<Pair<RecipeDisplayEntry,ItemStack>>?=null
    private lateinit var search:EditBox
    private val cell get()=minOf(24,(half-4)/9,(foot-87)/5).coerceAtLeast(16)
    private val gridTop get()=85
    private val p get()=minecraft.player
    private val prefs get()=FieldJournal.prefs
    private val lines=mutableListOf<Pair<String,Int>>()
    private val icons=mutableListOf<Pair<ItemStack,Int>>()
    override fun isPauseScreen()=false
    override fun onClose()=minecraft.gui.setScreen(parent)
    override fun tick() {
        if(p?.isAlive!=true || Stage.filming || !ScenePlayer.verified(minecraft.connection)) {
            minecraft.gui.setScreen(null)
            return
        }
        if(++elapsed%10==0 && tab==3) rebuildWidgets()
        if(elapsed%10==0 && tab==0 && !search.isFocused && focused !is EditBox) {
            val actual=Gear.bag(p!!)
            if(actual.size!=gear.size || actual.indices.any { !ItemStack.matches(actual[it],gear[it]) }) rebuildWidgets()
        }
    }
    private fun filterBox(span:Int) {
        search=addRenderableWidget(EditBox(font,x,60,span,18,Component.literal("Search")))
        search.setHint(Component.literal(if(tab==0)"Name, lore or slot" else "Find recipe"))
        search.value=query
        search.setResponder {
            query=it
            page=0
            rebuildWidgets()
            focused=search
        }
    }
    private fun report(ok:Boolean) {
        feedback=if(ok)"Saved locally" else "Could not save preference"
        rebuildWidgets()
    }
    private fun pager(n:Int,size:Int) {
        page=page.coerceIn(0,maxOf(0,n-1)/size)
        button("<",x+w-44,foot,21,false) {page--;rebuildWidgets()}.active=page>0
        button(">",x+w-21,foot,21,false) {page++;rebuildWidgets()}.active=(page+1)*size<n
        feedback=if(n==0)"Nothing recorded" else "${page*size+1}–${minOf(n,(page+1)*size)}  /  $n"
    }
    override fun init() {
        lines.clear()
        icons.clear()
        if(tab==3 && !FloorPolicy.current.social) tab=0
        val headings=listOf("Gear","Recipes","Trip","Party","Inbox","Looks")
        headings.forEachIndexed { i,label ->
            button(label,x+w*i/6,33,w/6-2,i==tab) {
                when(i) {
                    4 -> minecraft.gui.setScreen(InboxScreen(this))
                    5 -> minecraft.gui.setScreen(FittingRoom(this))
                    else -> {
                        tab=i
                        page=0
                        query=""
                        feedback=""
                        rebuildWidgets()
                    }
                }
            }.active=FloorPolicy.current.social || i !in 3..4
        }
        button("Back",x,foot,55,false,::onClose)
        val player=p ?: return
        when(tab) {
            0 -> {
                gear=Gear.bag(player).map { it.copy() }
                if(gear.getOrNull(selected)?.isEmpty!=false) selected=gear.indexOfFirst { !it.isEmpty }.coerceAtLeast(0)
                filterBox(half-6)
                val item=gear.getOrNull(selected) ?: return
                if(item.isEmpty) return
                val key=Gear.key(item)
                selectedKey=key
                val col=x+half+4
                val span=w-half-4
                val label=addRenderableWidget(EditBox(font,col,85,span-44,18,Component.literal("Private label")))
                label.setMaxLength(40)
                label.value=prefs["label.$key"]
                label.setHint(Component.literal("Private label"))
                button("Save",col+span-41,84,41,false) {report(prefs.put("label.$key",label.value))}
                button(if(prefs["protect.$key"].isEmpty())"Protect" else "Unprotect",col,108,span/2-1,false) {
                    report(prefs.toggle("protect.$key"))
                }
                button("Details",col+span/2,108,span-span/2,false) {
                    val history=Gear.uid(item)?.let { FieldJournal.history[it] }.orEmpty()
                    val details=Gear.attributes(item)+history.map { "Seen  /  "+it }
                    minecraft.gui.setScreen(Reader(this,item.hoverName.string,Gear.lore(item)+details.map(Component::literal)))
                }
                button("Compare appearance",col,132,span,false) { minecraft.gui.setScreen(FittingRoom(this,item)) }
                val bundle=item.get(net.minecraft.core.component.DataComponents.CONTAINER)?.nonEmptyItemCopyStream()?.toList().orEmpty()
                feedback=if(bundle.isNotEmpty()) Gear.forecast(bundle,player.inventory.nonEquipmentItems) else feedback
            }
            1 -> {
                filterBox(w-100)
                button(if(favorite)"Favorites" else "All recipes",x+w-96,59,96,favorite) {
                    favorite=!favorite; page=0;rebuildWidgets()
                }
                val context=SlotDisplayContext.fromLevel(player.level())
                val book=recipes ?: player.recipeBook.collections.flatMap { it.recipes }
                    .distinctBy { it.id() }.filter { it.display() is ShapedCraftingRecipeDisplay || it.display() is ShapelessCraftingRecipeDisplay }
                    .map { it to it.display().result().resolveForFirstStack(context) }.also { recipes=it }
                val matches=book.filter { (recipe,item) ->
                    item.hoverName.string.contains(query,true) && (!favorite || prefs[recipeKey(recipe,item)].isNotBlank())
                }
                val rows=((foot-85)/22).coerceAtLeast(1)
                pager(matches.size,rows)
                matches.drop(page*rows).take(rows).forEachIndexed { i,(recipe,item) ->
                    val y=84+i*22
                    val key=recipeKey(recipe,item)
                    val saved=prefs[key].isNotEmpty()
                    icons+=item to y
                    listRow(item.hoverName.string,x+21,y,w-68) {minecraft.gui.setScreen(RecipeView(this,recipe,item))}
                    button(if(saved)"Saved" else "Pin",x+w-44,y,44,saved) { report(prefs.toggle(key)) }
                }
            }
            2 -> {
                button(if(storage)"Containers" else "Trip totals",x,59,w/3-2,storage) {
                    storage=!storage;page=0;rebuildWidgets()
                }
                button(if(simple)"Hide common" else "Show all",x+w/3,59,w/3-2,simple) {
                    simple=!simple;page=0;rebuildWidgets()
                }.active=!storage
                button("New trip",x+2*w/3,59,w/3,false) { FieldJournal.resetTrip();page=0;rebuildWidgets() }.active=!storage
                val rows=((foot-85)/22).coerceAtLeast(1)
                if(storage) {
                    val data=FieldJournal.containers.entries.reversed()
                    pager(data.size,rows)
                    data.drop(page*rows).take(rows).forEachIndexed { i,(name,record) ->
                        val age=(System.currentTimeMillis()-record.time)/1000
                        listRow((if(age>60)"Possibly outdated · " else "")+"${age}s  /  $name",x,84+i*22,w) {
                            minecraft.gui.setScreen(Reader(this,name,record.items.map(Component::literal)))
                        }
                    }
                } else {
                    val data=FieldJournal.changes.filterKeys {
                        !simple || it.removePrefix("minecraft:") !in common
                    }.entries.sortedByDescending { kotlin.math.abs(it.value) }
                    pager(data.size,rows)
                    data.drop(page*rows).take(rows).forEach { (id,n) ->
                        lines+= (if(n>0)"+$n   $id" else "$n   $id") to if(n>0)palette().accent else ERROR
                    }
                }
            }
            3 -> {
                button("Roster",x,59,half-1,!priority) { priority=false;rebuildWidgets() }
                button("Healing priority",x+half,59,w-half,priority) { priority=true;rebuildWidgets() }
                val now=System.currentTimeMillis()
                val team=FieldJournal.roster
                val members=if(priority)team.priority(now) else team.rows
                for(row in members) {
                    val m=row.member
                    val prefix=(if(m.leader)"♛ " else "")+m.name+(if(m.guest)" [guest]" else "")
                    val location=listOf(m.floor,m.instance).filter { it.isNotEmpty() }.joinToString(" · ")
                    val note=if(row.stale(now))"  ·  ${row.age(now)}s ago" else ""
                    val value=if(priority)"${row.missing} missing" else "${m.health.hp} / ${m.health.max}"
                    lines+="$prefix   $value  $location$note" to when {
                        row.stale(now)->palette().muted
                        m.leader->palette().accent
                        else->palette().text
                    }
                }
                feedback=if(members.isEmpty())"No current party data" else "${members.size} members"
            }
        }
    }
    private fun recipeKey(recipe:RecipeDisplayEntry,item:ItemStack):String {
        val context=SlotDisplayContext.fromLevel(p!!.level())
        val slots=when(val d=recipe.display()) {
            is ShapedCraftingRecipeDisplay->d.ingredients()
            is ShapelessCraftingRecipeDisplay->d.ingredients()
            else->emptyList()
        }
        val identity=Gear.type(item)+slots.joinToString { Gear.type(it.resolveForFirstStack(context)) }
        return "recipe."+UUID.nameUUIDFromBytes(identity.toByteArray())
    }
    override fun mouseClicked(event:MouseButtonEvent,twice:Boolean):Boolean {
        if(tab==0 && event.isLeftMouse() && event.x()>=x && event.y()>=gridTop) {
            val i=(event.x().toInt()-x)/cell
            val j=(event.y().toInt()-gridTop)/cell
            if(i<9 && gear.getOrNull(i+j*9)?.isEmpty==false) {
                selected=i+j*9;feedback="";rebuildWidgets();return true
            }
        }
        return super.mouseClicked(event,twice)
    }
    override fun extractRenderState(g:GuiGraphicsExtractor) {
        val c=palette()
        if(tab==0) {
            gear.forEachIndexed { i,item ->
                val sx=x+(i%9)*cell
                val sy=gridTop+(i/9)*cell
                val match=query.isNotBlank() && !item.isEmpty && Gear.match(item,query)
                g.fill(sx,sy,sx+cell-1,sy+cell-1,when {match->c.accent;i==selected->c.secondary;else->c.panel})
                if(!item.isEmpty) {
                    g.item(item,sx+cell/2-8,sy+cell/2-8)
                    if(g.mouseX() in sx until sx+cell && g.mouseY() in sy until sy+cell) g.setTooltipForNextFrame(font,item,g.mouseX(),g.mouseY())
                }
            }
            val item=gear.getOrNull(selected)
            if(item!=null && !item.isEmpty) {
                val col=x+half+4
                val span=w-half-4
                fun note(s:String,y:Int,color:Int=c.text) {
                    if(y+9<foot) g.text(font,font.plainSubstrByWidth(s,span),col,y,color,false)
                }
                note(item.hoverName.string,60,c.accent)
                note(if(selectedKey.startsWith("type."))"Applies to this item type" else "Individual item",72,c.muted)
                note(Gear.overflow(item)?.let { "Upgrade  /  $it XP left" }?:"Shift + hover to compare",157,c.muted)
                Gear.attributes(item).forEachIndexed { i,s->note(s,170+i*11) }
            }
        }
        icons.forEach { (item,y)->g.item(item,x,y+2) }
        lines.forEachIndexed { i,(s,color) ->
            g.text(font,font.plainSubstrByWidth(s,w),x,85+i*minOf(20,(foot-85)/maxOf(1,lines.size)),color,false)
        }
        g.text(font,font.plainSubstrByWidth(feedback,w-110),x+61,foot+6,c.muted,false)
        super.extractRenderState(g)
    }
    companion object {
        private val common=setOf("stone","cobblestone","dirt","gravel","sand","netherrack","cobbled_deepslate","oak_planks")
    }
}
