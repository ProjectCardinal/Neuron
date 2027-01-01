package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.crafting.display.*
import kotlin.math.roundToInt

internal class Reader(private val parent:Screen,label:String,private val content:List<Component>):DeckScreen(label.take(32)) {
    private var offset=0
    private var zoom=1f
    private val size get()=((height-78)/(11*zoom)).toInt().coerceAtLeast(1)
    private val span get()=((width-44)/zoom).toInt()
    private var lines=emptyList<net.minecraft.util.FormattedCharSequence>()
    override fun onClose()=minecraft.gui.setScreen(parent)
    override fun isPauseScreen()=false
    override fun init() {
        lines=content.flatMap { font.split(it,span) }
        offset=offset.coerceIn(0,maxOf(0,lines.size-size))
        button("Back",14,height-30,55,false,::onClose)
        button("<",width-120,height-30,25,false) {offset-=size;rebuildWidgets()}.active=offset>0
        button(">",width-92,height-30,25,false) {offset+=size;rebuildWidgets()}.active=offset+size<lines.size
        button("${(zoom*100).roundToInt()}%",width-64,height-30,50,false) {
            zoom=if(zoom>=2f)1f else zoom+.25f
            rebuildWidgets()
        }
    }
    override fun mouseScrolled(x:Double,y:Double,dx:Double,dy:Double):Boolean {
        offset-=dy.roundToInt()*3;rebuildWidgets();return true
    }
    override fun extractRenderState(g:GuiGraphicsExtractor) {
        g.pose().pushMatrix().translate(22f,40f).scale(zoom)
        lines.drop(offset).take(size).forEachIndexed { i,line -> g.text(font,line,0,i*11,palette().text,false) }
        if(lines.isEmpty()) g.text(font,"No details available",0,0,palette().muted,false)
        g.pose().popMatrix()
        super.extractRenderState(g)
    }
}

internal class RecipeView(private val parent:Screen,private val entry:RecipeDisplayEntry,private val result:ItemStack):
    DeckScreen("Crafting pattern") {
    private val cells=mutableListOf<List<ItemStack>>()
    private var columns=3
    private var shortages=listOf<String>()
    private var space=""
    private var ticks=0
    override fun onClose()=minecraft.gui.setScreen(parent)
    override fun isPauseScreen()=false
    override fun init() {
        val p=minecraft.player ?: return
        val context=SlotDisplayContext.fromLevel(p.level())
        cells.clear()
        val slots=when(val d=entry.display()) {
            is ShapedCraftingRecipeDisplay->{ columns=d.width();d.ingredients() }
            is ShapelessCraftingRecipeDisplay->d.ingredients()
            else->emptyList()
        }
        for(slot in slots.take(9)) cells.add(slot.resolveForStacks(context))
        refresh()
        val d=entry.display()
        val small=if(d is ShapedCraftingRecipeDisplay)d.width()<=2 && d.height()<=2 else slots.size<=4
        button(if(small)"Inventory pattern" else "Show at next crafting table",x=12,y=height-56,w=132,primary=false) {
            if(small) {
                val screen=net.minecraft.client.gui.screens.inventory.InventoryScreen(p)
                minecraft.gui.setScreen(screen)
                screen.fillGhostRecipe(d)
            } else {
                FieldJournal.nextPattern=d
                minecraft.gui.setScreen(null)
                minecraft.gui.hud.setOverlayMessage(Component.literal("Open a crafting table to see the pattern"),false)
            }
        }.active=p.containerMenu===p.inventoryMenu && !p.hasInfiniteMaterials()
        button("Back",12,height-30,55,false,::onClose)
    }
    private fun refresh() {
        val p=minecraft.player?:return
        val inv=p.inventory.nonEquipmentItems
        space=Gear.forecast(listOf(result),inv)
        val stock=inv.filter { Inventory.isUsableForCrafting(it) }
        val requirements=entry.craftingRequirements().orElse(null)
        val ingredients=cells.filter { it.any { item->!item.isEmpty } }
        val choices=if(requirements!=null && requirements.size<=9) requirements.map { ing ->
            stock.indices.filter { ing.test(stock[it]) }
        } else ingredients.map { slot ->
            stock.indices.filter { i -> slot.any { ItemStack.isSameItem(it,stock[i]) } }
        }
        val missing=JournalRules.missing(stock.map { it.count },choices)
        val context=SlotDisplayContext.fromLevel(p.level())
        shortages=missing.groupingBy { i ->
            val alternatives=requirements?.getOrNull(i)?.display()?.resolveForStacks(context)?:ingredients.getOrNull(i).orEmpty()
            alternatives.take(2).joinToString(" / ") { it.hoverName.string } + if(alternatives.size>2)" …" else ""
        }.eachCount().map { (name,n)->"$n × $name" }
    }
    override fun tick() {
        if(++ticks%20==0) refresh()
    }
    override fun extractRenderState(g:GuiGraphicsExtractor) {
        val c=palette()
        val x=(width-310)/2
        fun icon(item:ItemStack,sx:Int,sy:Int) {
            g.fill(sx-3,sy-3,sx+19,sy+19,c.panel)
            if(!item.isEmpty) {
                g.item(item,sx,sy)
                g.itemDecorations(font,item,sx,sy)
                if(g.mouseX() in sx until sx+16 && g.mouseY() in sy until sy+16) g.setTooltipForNextFrame(font,item,g.mouseX(),g.mouseY())
            }
        }
        icon(result,x+17,45)
        g.text(font,font.plainSubstrByWidth(result.hoverName.string,238),x+46,49,c.accent,false)
        for((i,options) in cells.withIndex()) {
            icon(if(options.isEmpty())ItemStack.EMPTY else options[(ticks/30)%options.size],x+17+(i%columns)*24,80+(i/columns)*24)
        }
        g.text(font,if(shortages.isEmpty())"Ready to craft" else "Missing",x+105,76,c.accent,false)
        shortages.forEachIndexed { i,s->g.text(font,font.plainSubstrByWidth(s,195),x+105,90+i*11,c.text,false) }
        g.text(font,space,width-12-font.width(space),height-24,c.muted,false)
        super.extractRenderState(g)
    }
}
