package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/** A local key binding avoids sending a filename or a staff command to the connected server. */
internal class ReplayScreen private constructor() : Screen(Component.literal("Local replays")) {
    companion object {
        private val log = LoggerFactory.getLogger("Neuron/Replay")
        private val loading = AtomicBoolean()
        private val directory get() = FabricLoader.getInstance().gameDir.resolve("cardinal-replays")

        fun register() {
            val open = KeyMappingHelper.registerKeyMapping(
                KeyMapping("key.neuron.replay",InputConstants.KEY_F8,KeyMapping.Category.GAMEPLAY))
            ClientTickEvents.END_CLIENT_TICK.register { mc ->
                while (open.consumeClick()) {
                    if (mc.gui.screen() == null && mc.gui.overlay() == null && mc.player?.isAlive == true &&
                        !Stage.filming && !Stage.installing) mc.gui.setScreen(ReplayScreen())
                }
            }
            LevelExtractionEvents.END_EXTRACTION.register { context ->
                val screen = Minecraft.getInstance().gui.screen() as? ReplayScreen ?: return@register
                val scene = screen.projection ?: return@register
                try {
                    scene.draw(context,screen.position())
                } catch (e: Exception) {
                    screen.failure("Could not draw this track",e)
                }
            }
        }
    }

    var lighting=0
    private var previewNote=""
    private val badges=mutableMapOf<Int,net.minecraft.client.gui.screens.FaviconTexture>()
    override fun removed() {
        badges.values.forEach { it.close() }
        badges.clear()
    }
    private fun swap() {
        val scene=projection ?: return
        val player=selected
        if(busy) return
        // Optional local badge or held-model definition. Never trigger a server pack reload.
        load({
            val bytes=runCatching {
                val path=directory.resolve("preview-p${player+1}.png")
                require(Files.isRegularFile(path,NOFOLLOW_LINKS) && Files.size(path) in 24..65536)
                Files.newInputStream(path,NOFOLLOW_LINKS).use { it.readNBytes(65537) }.also {
                    val header=java.nio.ByteBuffer.wrap(it)
                    require(it.size<=65536 && header.getLong(0)==-8552249625308161526L &&
                        header.getInt(16)==64 && header.getInt(20)==64)
                }
            }.getOrNull()
            bytes to runCatching {
                val path=directory.resolve("preview-p${player+1}.model")
                require(Files.isRegularFile(path,NOFOLLOW_LINKS) && Files.size(path)<=256)
                readObject(Files.newInputStream(path,NOFOLLOW_LINKS).use { it.readNBytes(257) },256).id("model")
            }.getOrNull()
        }) { (bytes,key) ->
            if(projection!==scene) return@load
            previewNote="Missing definition or badge"
            if(bytes!=null) {
                runCatching {
                    val image=com.mojang.blaze3d.platform.NativeImage.read(bytes)
                    val texture=badges.getOrPut(player) {
                        net.minecraft.client.gui.screens.FaviconTexture.forServer(minecraft.textureManager,"neuron-local-replay-$player")
                    }
                    texture.upload(image)
                    previewNote="P${player+1} badge"
                }.onFailure { previewNote="Invalid 64 x 64 badge" }
            }
            if(key!=null && Wardrobe.model(key)!=null) {
                scene.localModels[player]=key
                previewNote="P${player+1}  $key"
            }
        }
    }
    private var projection: ReplayProjection? = null
    private var files = listOf<Path>()
    private var fileIndex = 0
    private var busy = false
    private var initializedList = false
    private var message = ""
    private var selected = 0
    private var offset = 0.0
    private var started = 0L
    private var playing = false
    private var dragging = false
    private var rate = 1.0
    private var playButton: Button? = null

    private fun failure(text: String,e: Throwable) {
        val cause = generateSequence<Throwable>(e) { it.cause }.take(12).last()
        log.warn("{} ({} at {})",text,cause.javaClass.simpleName,cause.stackTrace.firstOrNull())
        playing = false
        projection = null
        message = text
        rebuildWidgets()
    }

    private fun <T> load(job: ()->T, result: (T)->Unit) {
        if (!loading.compareAndSet(false,true)) {
            message = "Previous read finishing. Refresh shortly."
            return
        }
        busy = true
        message = "Reading local files..."
        val mc = minecraft
        val world = mc.level
        CompletableFuture.supplyAsync(job).whenComplete { value, error ->
            mc.execute {
                loading.set(false)
                busy = false
                if (mc.gui.screen() !== this || mc.level !== world || world == null) return@execute
                try {
                    if (error != null) throw error
                    result(value)
                    rebuildWidgets()
                } catch (e: Exception) {
                    failure("Cannot load. Use Rust json or track exports.",e)
                }
            }
        }
    }

    private fun refresh() {
        load({
            Files.createDirectories(directory)
            require(Files.isDirectory(directory,NOFOLLOW_LINKS))
            Files.newDirectoryStream(directory,"*.json").use { stream ->
                val list = stream.asSequence().take(129).filter { Files.isRegularFile(it,NOFOLLOW_LINKS) }.toList()
                require(list.size <= 128) { "Move older tracks out of the replay folder" }
                list.sortedBy { it.fileName.toString() }
            }
        }) { list ->
            files = list
            fileIndex = 0
            message = if (files.isEmpty()) "Put Rust exports in cardinal-replays/ and refresh." else ""
        }
    }

    private fun open() {
        val file = files.getOrNull(fileIndex) ?: return
        load({ ReplayTrack.open(file) }) { tape ->
            projection = ReplayProjection(requireNotNull(minecraft.level),tape,ReplayProjection.anchor(minecraft))
            offset = 0.0
            badges.values.forEach { it.close() }
            badges.clear()
            previewNote=""
            selected = 0
            message = ""
        }
    }

    private fun position(): Double {
        val tape = projection?.tape ?: return 0.0
        if (!playing) return offset
        val elapsed = (System.nanoTime()-started)/50000000.0
        return (offset+elapsed*rate).coerceIn(0.0,tape.duration.toDouble())
    }

    private fun seek(to: Double) {
        playing = false
        playButton?.message = Component.literal("Play")
        offset = to.coerceIn(0.0,(projection?.tape?.duration ?: 0).toDouble())
    }

    private fun play() {
        val scene = projection ?: return
        if (playing) return seek(position())
        if (offset >= scene.tape.duration) offset = 0.0
        started = System.nanoTime()
        playing = true
        playButton?.message = Component.literal("Pause")
    }

    override fun init() {
        fun button(label: String,x: Int,y: Int,w: Int,click: (Button)->Unit): Button =
            addRenderableWidget(Button.builder(Component.literal(label)) { if (!busy) click(it) }
                .bounds(x,y,w,20).build())
        if (projection == null) {
            if (!initializedList) {
                initializedList = true
                refresh()
            }
            val x = width/2-131
            val y = height/2+12
            button("<",x,y,22) { if (fileIndex > 0) fileIndex-- }
            button("Open",x+24,y,70) { open() }
            button(">",x+96,y,22) { if (fileIndex < files.lastIndex) fileIndex++ }
            button("Refresh",x+120,y,70) { refresh() }
            button("Close",x+192,y,70) { onClose() }
            return
        }
        val scene = requireNotNull(projection)
        val x = width/2-149
        val y = height-48
        playButton = button(if (playing) "Pause" else "Play",x,y,44) { play() }
        button("-1",x+46,y,24) { seek(position().toInt()-1.0) }
        button("+1",x+72,y,24) { seek(position().toInt()+1.0) }
        button("${rate}x",x+98,y,44) {
            offset = position()
            started = System.nanoTime()
            rate = if (rate >= 2.0) .25 else rate*2
            it.message = Component.literal("${rate}x")
        }
        button("P${selected+1}",x+144,y,26) {
            selected = (selected+1)%scene.tape.players.size
            it.message = Component.literal("P${selected+1}")
        }
        button("Center",x+172,y,46) { scene.centerOn(selected,position().toInt()) }
        button("Turn",x+220,y,38) { scene.rotate() }
        button("Files",x+260,y,38) {
            seek(0.0)
            projection = null
            rebuildWidgets()
        }
    }

    override fun tick() {
        val scene = projection
        if (minecraft.player?.isAlive != true || Stage.filming || Stage.installing ||
            scene != null && minecraft.level !== scene.level) return onClose()
        if (scene != null && playing && position() >= scene.tape.duration) seek(scene.tape.duration.toDouble())
    }

    private fun scrub(x: Double) {
        val duration = projection?.tape?.duration ?: return
        seek(((x-width/2+148)*duration/296).roundToInt().toDouble())
    }
    override fun mouseClicked(event: MouseButtonEvent,twice: Boolean): Boolean {
        if (projection != null && event.isLeftMouse() && event.y().toInt() in height-61..height-51 &&
            event.x().toInt() in width/2-149..width/2+149) {
            dragging = true
            scrub(event.x())
            return true
        }
        return super.mouseClicked(event,twice)
    }
    override fun mouseDragged(event: MouseButtonEvent,dx: Double,dy: Double): Boolean {
        if (!dragging) return super.mouseDragged(event,dx,dy)
        scrub(event.x())
        return true
    }
    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        dragging = false
        return super.mouseReleased(event)
    }
    override fun keyPressed(event: KeyEvent): Boolean {
        if (projection != null) when (event.key()) {
            InputConstants.KEY_T -> { if (!event.repeat()) swap(); return true }
            InputConstants.KEY_L -> { if (!event.repeat()) lighting=(lighting+1)%4; return true }
            InputConstants.KEY_SPACE -> { if (!event.repeat()) play(); return true }
            InputConstants.KEY_LEFT -> { seek(position().toInt()-1.0); return true }
            InputConstants.KEY_RIGHT -> { seek(position().toInt()+1.0); return true }
            InputConstants.KEY_HOME -> { seek(0.0); return true }
            InputConstants.KEY_END -> { seek(Double.MAX_VALUE); return true }
        }
        return super.keyPressed(event)
    }
    override fun isPauseScreen() = false
    override fun extractBackground(g: GuiGraphicsExtractor) = Unit

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        val scene = projection
        val center = width/2
        val ink = 0xdd080808.toInt()
        val gold = 0xffffdb72.toInt()
        fun line(text: String,y: Int,color: Int = -1) {
            val s = font.plainSubstrByWidth(text,294)
            g.text(font,s,center-font.width(s)/2,y,color,true)
        }
        if (scene == null) {
            val y = height/2
            g.fill(center-154,y-53,center+154,y+49,ink)
            line("Local replays",y-42,gold)
            if (files.isNotEmpty()) line("${fileIndex+1}/${files.size}   ${files[fileIndex].fileName}",y-25)
            line(message.ifEmpty { "Face a clear area on level ground." },y-9)
        } else {
            line("T   Reload preview    $previewNote",height-111)
            line("L   Lighting    "+listOf("World","Noon","Dusk","Storm")[lighting],height-99,gold)
            val t = position().toInt()
            val tape = scene.tape
            for ((i,badge) in badges) if(i in tape.players.indices) {
                val point=minecraft.gameRenderer.projectPointToScreen(scene.head(i,t))
                if(point.x in -.98.. .98 && point.y in -.98.. .98)
                    g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED,badge.textureLocation(),
                        ((point.x+1)*width/2).toInt()-10,((1-point.y)*height/2).toInt()-10,0f,0f,20,20,20,20)
            }
            val f = tape.players[selected][t]
            val title = if (tape.synthetic) "Simulation" else "Replay"
            g.fill(center-152,height-82,center+152,height-25,ink)
            line("$title   T $t/${tape.duration}   P${selected+1}   ${f.hp/100.0} HP   ${f.item}",height-76)
            val x = center-148
            val end = x+296*t/maxOf(tape.duration,1)
            g.fill(x,height-58,x+296,height-54,0xff646464.toInt())
            g.fill(x,height-58,end,height-54,gold)
            g.fill(end-1,height-61,end+2,height-51,-1)
            val latest = tape.through(t)-1
            for (i in 0..2) {
                val e = tape.events.getOrNull(latest-i) ?: break
                if (t-e.tick > 60) break
                val target = e.target?.let { " → P${it+1}" }.orEmpty()
                val label = "T ${e.tick}   P${e.actor+1}  ${e.kind.replace('_',' ')}$target  ${e.detail}"
                val text = font.plainSubstrByWidth(label,width/2-8)
                val left = width-font.width(text)-6
                g.fill(left-3,4+i*12,width-3,16+i*12,ink)
                g.text(font,text,left,6+i*12,if (i == 0) gold else -1,true)
            }
        }
        super.extractRenderState(g)
    }
}
