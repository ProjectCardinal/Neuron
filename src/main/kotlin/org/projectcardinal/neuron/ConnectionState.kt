package org.projectcardinal.neuron

import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import org.projectcardinal.neuron.ThemePreference.Companion.theme

object ConnectionState {
    private val root = FabricLoader.getInstance().gameDir.resolve("downloads")
    private val index = FabricLoader.getInstance().configDir.resolve("neuron-downloads.txt")
    private val known = linkedSetOf<String>()
    private val valid = Regex("[0-9a-f-]{36}/[0-9a-f]{40}")
    init {
        runCatching {
            if (Files.isRegularFile(index) && Files.size(index)<512000)
                Files.readAllLines(index).filterTo(known) { valid.matches(it) }
        }
    }

    @Synchronized fun offer(id: UUID, hash: String) {
        last = "Synchronising resources"
        val key = "$id/$hash"
        if (valid.matches(key) && known.add(key)) {
            while (known.size>2048) known.remove(known.first())
            runCatching { Files.write(index,known) }
        }
    }

    @Synchronized fun cached(): List<Path> = known.map { root.resolve(it) }.filter {
        !Files.isSymbolicLink(root) && !Files.isSymbolicLink(it.parent) &&
            !Files.isSymbolicLink(it) && Files.isRegularFile(it) &&
            it.toRealPath().startsWith(root.toRealPath())
    }

    @JvmStatic fun progress(g: GuiGraphicsExtractor, loading: Boolean) {
        val client = Minecraft.getInstance()
        val c = theme()
        val x = g.guiWidth()/2
        val y = g.guiHeight()/2 - 60
        val caption = if (PackTransfer.busy) PackTransfer.received.div(1024).toString()+" KiB   P "+(if(PackTransfer.paused) "Resume" else "Pause")
            else if (loading) "Loading world" else last
        DeckScreen.surface(g,x-86,y,172,31,c.top)
        DeckScreen.mark(g,x-78,y+7,c.accent)
        g.text(client.font,client.font.plainSubstrByWidth(caption,139),x-61,y+7,c.text,false)
        val step = if (Stage.reduced(client)) -1 else ((System.nanoTime()/75_000_000)%20).toInt()
        for (i in 0..19) {
            val px = x-79+i*8
            g.fill(px,y+21,px+6,y+24,if (step<0 || (20+step-i)%20<5) c.accent else c.border)
        }
    }

    @Volatile var last = "Waiting for network"
}

class CacheScreen(private val parent: Screen) : DeckScreen("DOWNLOADS") {
    private var page = 0
    private var confirm = false
    private var message = ""
    private var paths = emptyList<Path>()
    private var sizes = emptyList<Long>()
    override fun init() {
        try {
            paths = ConnectionState.cached()
            sizes = paths.map { Files.size(it) }
        } catch (_: java.io.IOException) {
            paths = emptyList()
            message = "Cannot read cache"
        }
        val x = width/2
        val y = height-35
        button("<",x-145,y,26,false) { page--; rebuildWidgets() }.active=page>0
        button(">",x-115,y,26,false) { page++; rebuildWidgets() }.active=(page+1)*5<paths.size
        button(if (confirm) "Confirm clear" else "Clear cache",x-85,y,140,confirm) {
            if (confirm && minecraft.level==null) {
                message = try {
                    val cached = ConnectionState.cached().toSet()
                    val n = paths.count { it in cached && Files.deleteIfExists(it) }
                    "Removed $n packs"
                } catch (_: java.io.IOException) { "File in use" }
                page=0
            }
            confirm=!confirm
            rebuildWidgets()
        }.active=paths.isNotEmpty() && minecraft.level==null
        button("Back",x+60,y,85,false,this::onClose)
    }
    override fun onClose() { minecraft.gui.setScreen(parent) }
    override fun extractBackground(g: GuiGraphicsExtractor) {
        super.extractBackground(g)
        val x = width/2
        if (paths.isEmpty()) {
            val y = height/2 - 26
            val c = theme()
            g.fill(x-11,y+15,x+11,y+17,c.accent)
            g.fill(x-1,y-2,x+1,y+11,c.accent)
            for (i in 0..5) {
                g.fill(x-1-i,y+10-i,x+1-i,y+12-i,c.accent)
                g.fill(x-1+i,y+10-i,x+1+i,y+12-i,c.accent)
            }
            val label = "No server packs saved"
            g.text(font,label,x-font.width(label)/2,y+28,c.text,false)
        } else {
            val total = (sizes.sum()/1024).toString() + " KiB"
            g.text(font,"Server packs  " + paths.size,x-140,42,theme().text,false)
            g.text(font,total,x+140-font.width(total),42,theme().accent,false)
        }
        paths.indices.drop(page*5).take(5).forEachIndexed { i,n ->
            val y=62+i*21
            g.fill(x-140,y,x+140,y+19,theme().panel)
            g.text(font,paths[n].fileName.toString().take(18),x-132,y+5,theme().text,false)
            g.text(font,(sizes[n]/1024).toString()+" KiB",x+48,y+5,theme().muted,false)
        }
        val note = message.ifBlank {
            if (paths.isEmpty()) "Join a server to download its packs." else "Cleared packs download again on join."
        }
        g.text(font,note,x-font.width(note)/2,height-55,theme().muted,false)
    }
}
