package org.projectcardinal.neuron

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.ItemAttributeModifiers
import net.minecraft.world.item.component.TooltipDisplay
import org.projectcardinal.neuron.mixin.ServerAccess
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.UUID

/** Per-player and per-cartridge private preferences. No messages or container contents on disk. */
internal class JournalPrefs(private val path:Path?=null) {
    private val values=Properties()
    private val log=com.mojang.logging.LogUtils.getLogger()
    init {
        if(path!=null && Files.isRegularFile(path)) try {
            require(Files.size(path)<1_000_000)
            Files.newInputStream(path).use(values::load)
        } catch(_:Exception) { log.warn("Cannot read field journal preferences") }
    }
    operator fun get(key:String):String=values.getProperty(key,"")
    fun put(key:String,value:String):Boolean {
        val out=path ?: return false
        if(values.size>=1024 && !values.containsKey(key)) return false
        val next=Properties().also { it.putAll(values) }
        if(value.isBlank()) next.remove(key) else next.setProperty(key,value.take(128))
        return try {
            Files.createDirectories(out.parent)
            val tmp=Files.createTempFile(out.parent,"journal",".tmp")
            try {
                Files.newOutputStream(tmp).use { next.store(it,null) }
                Files.move(tmp,out,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
            } finally { Files.deleteIfExists(tmp) }
            values.clear()
            values.putAll(next)
            true
        } catch(_:Exception) { log.warn("Cannot save field journal preferences");false }
    }
    fun toggle(key:String)=put(key,if(get(key).isBlank())"1" else "")
}

internal object Gear {
    fun type(s:ItemStack)=BuiltInRegistries.ITEM.getKey(s.item).toString()
    private fun custom(s:ItemStack)=s.get(DataComponents.CUSTOM_DATA)?.copyTag()?.let {
        if(it.contains("PublicBukkitValues")) it.getCompoundOrEmpty("PublicBukkitValues") else it
    }
    fun uid(s:ItemStack)=custom(s)?.getStringOr("projectcardinal:item_id","")
        ?.takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,80}")) }
    fun key(s:ItemStack)=uid(s)?.let { "item.$it" }?:"type."+type(s)
    fun overflow(s:ItemStack):Int? {
        val data=custom(s)?:return null
        return JournalRules.remainder(data.getIntOr("projectcardinal:xp",-1),data.getIntOr("projectcardinal:threshold",-1))
    }
    fun slot(s:ItemStack)=s.get(DataComponents.EQUIPPABLE)?.slot()?:EquipmentSlot.MAINHAND
    fun lore(s:ItemStack):List<Component> = if(shows(s,DataComponents.LORE))
        s.get(DataComponents.LORE)?.styledLines().orEmpty() else emptyList()
    private fun shows(s:ItemStack,key:net.minecraft.core.component.DataComponentType<*>)=
        s.getOrDefault(DataComponents.TOOLTIP_DISPLAY,TooltipDisplay.DEFAULT).shows(key)
    fun attributes(s:ItemStack):List<String> {
        if(!shows(s,DataComponents.ATTRIBUTE_MODIFIERS)) return emptyList()
        return s.get(DataComponents.ATTRIBUTE_MODIFIERS)?.modifiers().orEmpty().filter {
            it.display()==ItemAttributeModifiers.Display.attributeModifiers() && it.slot().test(slot(s))
        }.take(16).map {
            val m=it.modifier()
            val unit=when(m.operation().name) {
                "ADD_VALUE"->"flat"
                "ADD_MULTIPLIED_BASE"->"× base"
                else->"× total"
            }
            Component.translatable(it.attribute().value().descriptionId).string+"  "+java.math.BigDecimal.valueOf(m.amount()).setScale(4,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()+" "+unit
        }
    }
    fun match(s:ItemStack,q:String)=s.hoverName.string.contains(q,true) || slot(s).name.contains(q,true) ||
        type(s).contains(q,true) || lore(s).any { it.string.contains(q,true) } || FieldJournal.prefs["label."+key(s)].contains(q,true)
    fun bag(p:Player)=p.inventory.let { inv -> (0 until inv.containerSize).map { inv.getItem(it) } }
    fun forecast(bundle:List<ItemStack>,bag:List<ItemStack>):String {
        val pending=bundle.filterNot { it.isEmpty }.toMutableList()
        var need=0
        while(pending.isNotEmpty()) {
            val item=pending.first()
            fun same(s:ItemStack)=ItemStack.isSameItemSameComponents(s,item)
            val count=pending.filter(::same).sumOf { it.count }
            pending.removeAll(::same)
            val room=bag.filter(::same).sumOf { (it.maxStackSize-it.count).coerceAtLeast(0) }
            need+=JournalRules.required(count,item.maxStackSize,room)
        }
        return "$need slots needed  /  ${bag.count { it.isEmpty }} free"
    }
}

object FieldJournal {
    internal var nextPattern:net.minecraft.world.item.crafting.display.RecipeDisplay?=null
    private lateinit var healing:net.minecraft.client.KeyMapping
    internal val healingOrder get()=::healing.isInitialized && healing.isDown
    internal val charts=linkedMapOf<Pair<Int,String>,Chart>()
    internal var prefs=JournalPrefs()
        private set
    internal var inbox=Inbox<ItemStack>()
        private set
    internal var roster=Roster()
        private set
    internal data class Observation(val time:Long,val items:List<String>)
    internal val containers=linkedMapOf<String,Observation>()
    internal val history=linkedMapOf<String,MutableList<String>>()
    internal val changes=linkedMapOf<String,Int>()
    private var previous:Map<String,Int>?=null
    private var confirm=""
    private var expiry=0L
    private val mc get()=Minecraft.getInstance()
    internal fun clear() {
        nextPattern=null
        charts.clear()
        inbox=Inbox()
        roster=Roster()
        containers.clear()
        history.clear()
        resetTrip()
        prefs=JournalPrefs()
        confirm=""
    }
    internal fun resetTrip() { previous=null; changes.clear() }
    internal fun restrict(rules:org.projectcardinal.protocol.FloorRules) {
        if(!rules.atlas) charts.clear()
        if(!rules.social) {
            roster=Roster()
            inbox=Inbox()
        }
    }
    internal fun party(list:List<VitalState.Member>) {
        if(!FloorPolicy.current.social) return
        roster.accept(list,System.currentTimeMillis())?.let {
            mc.gui.hud.setOverlayMessage(Component.literal("Party leader  /  "+it),false)
        }
    }
    private fun verified()=ScenePlayer.verified(mc.connection)
    private fun capture(p:Player) {
        val inv=Gear.bag(p).filterNot { it.isEmpty }
        val totals=inv.groupingBy { Gear.type(it) }.fold(0) { n,s -> n+s.count }
        previous?.let { before ->
            (before.keys+totals.keys).forEach { key ->
                val value=(changes[key]?:0)+(totals[key]?:0)-(before[key]?:0)
                if(value==0) changes.remove(key)
                else if(changes.size<512 || key in changes) changes[key]=value
            }
        }
        previous=totals
        for(item in inv) {
            val id=Gear.uid(item)?:continue
            if(history.size>=256 && id !in history) continue
            val record=history.getOrPut(id) { mutableListOf() }
            val detail=item.hoverName.string.take(64)+"  "+Gear.attributes(item).joinToString().take(240)
            if(record.lastOrNull()?.substringAfter("  /  ")!=detail) {
                if(record.size==16) record.removeAt(1)
                record.add(Stage.root.str("floor").ifBlank { "Unknown floor" }+"  /  "+detail)
            }
        }
        val screen=mc.gui.screen() as? AbstractContainerScreen<*> ?: return
        if(screen.menu===p.inventoryMenu || screen.menu!==p.containerMenu) return
        val name=screen.title.string.take(80)
        if(name.isBlank()) return
        val items=screen.menu.slots.filter { it.container!==p.inventory && it.hasItem() }.take(100)
            .map { "${it.item.count} × ${it.item.hoverName.string.take(64)}" }
        containers.remove(name)
        if(containers.size==32) containers.remove(containers.keys.first())
        containers[name]=Observation(System.currentTimeMillis(),items)
    }
    @JvmStatic fun guard(item:ItemStack):Boolean {
        if(item.isEmpty || !verified()) return false
        val key=Gear.key(item)
        if(prefs["protect."+key].isEmpty()) return false
        return prompt(key,"Protected")
    }
    @JvmStatic fun guardClear(player:Player):Boolean {
        if(!verified()) return false
        val keys=Gear.bag(player).filterNot { it.isEmpty }.map(Gear::key).filter { prefs["protect.$it"].isNotEmpty() }
        return keys.isNotEmpty() && prompt("clear/"+keys.joinToString(),"Clear protected inventory")
    }
    private fun prompt(key:String,label:String):Boolean {
        val now=System.nanoTime()
        if(confirm==key && now<expiry && mc.hasAltDown()) { confirm="";return false }
        confirm=key
        expiry=now+4_000_000_000L
        mc.gui.hud.setOverlayMessage(Component.literal("$label • Hold Alt and repeat within 4s to confirm"),false)
        return true
    }
    @JvmStatic fun guardClick(player:Player,slot:Int,input:ContainerInput):Boolean {
        val menu=player.containerMenu
        val item=when {
            input==ContainerInput.THROW -> menu.slots.getOrNull(slot)?.item
            input==ContainerInput.PICKUP && slot==-999 -> menu.carried
            else->null
        }
        return item!=null && guard(item)
    }
    private fun link(c:Component,depth:Int=0):ItemStack? {
        if(depth>4) return null
        val hover=c.style.hoverEvent
        if(hover is HoverEvent.ShowItem) return hover.item().create()
        return c.siblings.take(6).firstNotNullOfOrNull { link(it,depth+1) }
    }
    fun register() {
        healing=net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
            net.minecraft.client.KeyMapping("key.neuron.healing",com.mojang.blaze3d.platform.InputConstants.KEY_H,
                net.minecraft.client.KeyMapping.Category.GAMEPLAY))
        ClientPlayConnectionEvents.JOIN.register { handler,_,client ->
            val gateway=(handler as? ServerAccess)?.neuronServer() as? Gateway ?: return@register
            val key=UUID.nameUUIDFromBytes((client.user.profileId.toString()+"@"+gateway.entry.address()).toByteArray())
            prefs=JournalPrefs(DeckScreen.FILE.resolveSibling("neuron-journal/$key.properties"))
        }
        ClientTickEvents.END_CLIENT_TICK.register { client ->
            val p=client.player ?: return@register
            val table=client.gui.screen() as? net.minecraft.client.gui.screens.inventory.CraftingScreen
            if(table!=null && verified()) nextPattern?.let {
                table.fillGhostRecipe(it)
                nextPattern=null
            }
            if(p.tickCount%10==0 && verified()) capture(p)
        }
        ClientReceiveMessageEvents.CHAT.register { text,_,profile,type,_ ->
            if(verified() && FloorPolicy.current.social && FloorPolicy.current.chat) {
                val source=type.chatType().unwrapKey().orElse(null)?.identifier()?.toString()
                inbox.add(JournalRules.channel(source),profile?.name().orEmpty(),text.string,link(text))
            }
        }
        ClientReceiveMessageEvents.GAME.register { text,overlay ->
            if(verified() && FloorPolicy.current.social && !overlay) inbox.add("System","",text.string,link(text))
        }
        ItemTooltipCallback.EVENT.register { stack,_,_,lines ->
            if(verified() && !stack.isEmpty) {
                val id=Gear.key(stack)
                prefs["label.$id"].takeIf { it.isNotBlank() }?.let { lines.add(Component.literal("Local  /  "+it)) }
                if(prefs["protect.$id"].isNotEmpty()) lines.add(Component.literal("Protected"))
                if(confirm==id && System.nanoTime()<expiry) lines.add(Component.literal("Hold Alt and repeat to drop"))
                Gear.overflow(stack)?.let { lines.add(Component.literal("After upgrade  /  $it XP")) }
                if(mc.hasShiftDown()) {
                    fun describe(prefix:String,item:ItemStack) {
                        lines.add(Component.literal(prefix+if(item.isEmpty)"—" else item.hoverName.string))
                        Gear.attributes(item).forEach { lines.add(Component.literal("  "+it)) }
                    }
                    describe("Inspect  /  ",stack)
                    mc.player?.getItemBySlot(Gear.slot(stack))?.let { describe("Equipped  /  ",it) }
                }
            }
        }
    }
}
