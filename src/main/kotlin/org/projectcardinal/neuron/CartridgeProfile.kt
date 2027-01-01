package org.projectcardinal.neuron

import net.fabricmc.fabric.api.client.event.lifecycle.v1.*
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.gui.GuiGraphicsExtractor
import com.mojang.blaze3d.platform.InputConstants
import org.projectcardinal.neuron.mixin.ServerAccess
import java.nio.file.*
import java.time.*
import java.time.format.*
import java.util.*

internal class Visit : Properties() {
    fun date(epoch: Long) = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(epoch))
    fun news(now:Long = Instant.now().epochSecond): String {
        val text=getProperty("news","")
        val marker=Regex("\\[maintenance:(\\d{10})-(\\d{10})]").find(text) ?: return text
        val (a,b)=marker.destructured
        if (a.toLong()>=b.toLong() || b.toLong()<now) return text.replace(marker.value,"").trim()
        return "Maintenance  "+date(a.toLong())+" - "+date(b.toLong())
    }
    fun summary(): String {
        val start=getProperty("last")?.toLongOrNull() ?: return "No previous visit"
        val seconds=getProperty("seconds")?.toLongOrNull() ?: 0L
        return "Last played  "+date(start)+"   "+seconds/60+"m "+seconds%60+"s"
    }
    fun icon()=getProperty("icon")?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }
    fun volume()=getProperty("audio")?.toIntOrNull()?.coerceIn(0,100)
    fun magnification()=getProperty("scale")?.toIntOrNull()?.coerceIn(75,125)
}

/** The profile contains local presentation settings only. No credentials or network trust. */
object CartridgeProfile {
    private val root get() = FabricLoader.getInstance().configDir.resolve("neuron-visits")
    private fun file(address:String) = root.resolve(UUID.nameUUIDFromBytes(address.toByteArray()).toString()+".properties")
    private val offers=mutableMapOf<String,MutableSet<String>>()
    private var playing:String?=null
    private var started=0L
    private var pressed=false
    internal var active:Visit?=null
        private set
    @Synchronized internal fun read(address:String): Visit {
        val f=file(address)
        return try {
            Visit().also { if(Files.isRegularFile(f) && Files.size(f)<180000) Files.newInputStream(f).use(it::load) }
        } catch (_:Exception) { Visit() }
    }
    @Synchronized internal fun edit(address:String, change:Visit.()->Unit):Boolean = runCatching {
        Files.createDirectories(root)
        val state=read(address).apply(change)
        val tmp=Files.createTempFile(root,"visit",".tmp")
        try {
            Files.newOutputStream(tmp).use { state.store(it,null) }
            Files.move(tmp,file(address),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(tmp) }
    }.onFailure { com.mojang.logging.LogUtils.getLogger().warn("Could not update cartridge details") }.isSuccess
    @Synchronized fun forget(address:String) {
        offers.remove(address)
        runCatching { Files.deleteIfExists(file(address)) }
    }
    internal fun remember(address:String,text:String,bytes:ByteArray?) {
        edit(address) {
            setProperty("news",text.filter { !it.isISOControl() && it!='§' }.take(100))
            if(bytes!=null && bytes.size in 24..65536) setProperty("icon",Base64.getEncoder().encodeToString(bytes))
        }
    }
    @Synchronized fun offer(address:String, hash:String) {
        val pending=offers.getOrPut(address){ linkedSetOf() }
        if(pending.size<128) pending+=hash
    }
    @Synchronized private fun leave() {
        val address=playing ?: return
        playing=null
        active=null
        val seconds=(System.nanoTime()-started)/1_000_000_000
        val hashes=offers.remove(address).orEmpty()
        edit(address) {
            setProperty("seconds",seconds.toString())
            setProperty("last",(Instant.now().epochSecond-seconds).toString())
            if (hashes.isNotEmpty()) setProperty("packs",hashes.joinToString(","))
        }
    }
    @Volatile var assetCounts=emptyMap<String,Int>()
    private val index by lazy { PackIndex(root.resolve("packs.idx")) }
    private fun refresh() {
        Thread.startVirtualThread {
            runCatching { assetCounts=index.refresh(ConnectionState.cached()) }
                .onFailure { com.mojang.logging.LogUtils.getLogger().warn("Could not index cartridge metadata") }
        }
    }
    fun register() {
        refresh()
        ClientPlayConnectionEvents.JOIN.register { handler,_,_ ->
            val g=(handler as? ServerAccess)?.neuronServer() as? Gateway ?: return@register
            if(g.verified()) {
                leave()
                refresh()
                playing=g.entry.address()
                active=read(g.entry.address())
                started=System.nanoTime()
            }
        }
        ClientPlayConnectionEvents.DISCONNECT.register { _,_-> leave(); PackTransfer.reset() }
        ClientLifecycleEvents.CLIENT_STOPPING.register { leave(); PackTransfer.reset() }
        ClientTickEvents.END_CLIENT_TICK.register { mc ->
            val down=PackTransfer.busy && InputConstants.isKeyDown(InputConstants.KEY_P)
            if(!pressed && down) PackTransfer.paused=!PackTransfer.paused
            pressed=down
        }
    }
}

internal class ProfileScreen(private val parent:LibraryScreen,private val entry:Directory):DeckScreen("CARTRIDGE DETAILS") {
    private val address=entry.address()
    private var visit=CartridgeProfile.read(address)
    private var note=""
    private var page=0
    private var packs=emptyList<String>()
    private fun change(update:Visit.()->Unit) {
        note=if(CartridgeProfile.edit(address,update)) "" else "Save failed"
        visit=CartridgeProfile.read(address)
        rebuildWidgets()
    }
    override fun init() {
        val known=visit.getProperty("packs","").split(",").toSet()
        packs=runCatching { ConnectionState.cached().map { it.fileName.toString() }.filter(known::contains) }.getOrDefault(emptyList())
        val x=width/2-136
        val y=height-64
        button("Audio   "+(visit.volume()?.let{"$it%"} ?: "Global"),x,y,132,false) {
            change {
                val next=(volume() ?: -25)+25
                if(next>100) remove("audio") else setProperty("audio",next.toString())
            }
        }
        button("HUD   "+(visit.magnification()?.let{"$it%"} ?: "Global"),x+140,y,132,false) {
            change {
                val next=(magnification() ?: 50)+25
                if(next>125) remove("scale") else setProperty("scale",next.toString())
            }
        }
        button("<",x,y+26,30,false){page--;rebuildWidgets()}.active=page>0
        button(">",x+34,y+26,30,false){page++;rebuildWidgets()}.active=page*3+3<packs.size
        button("Back",x+194,y+26,78,true,::onClose)
    }
    override fun onClose() { minecraft.gui.setScreen(parent) }
    override fun extractRenderState(g:GuiGraphicsExtractor) {
        val c=palette()
        val lines=listOf(entry.label,address,visit.news(),visit.summary(),"Installed pack hashes   "+packs.size)+packs.drop(page*3).take(3).map { hash -> hash.take(18)+"    "+(CartridgeProfile.assetCounts[hash]?.let{"$it assets"} ?: "Unindexed") }
        lines.forEachIndexed { i,s -> g.text(font,font.plainSubstrByWidth(s,272),width/2-136,43+i*15,if(i==0||i==4)c.accent else c.text,false) }
        g.text(font,note,width/2-64,height-32,c.text,false)
        super.extractRenderState(g)
    }
}
