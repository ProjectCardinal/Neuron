package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.InputConstants
import java.io.IOException
import java.nio.ByteBuffer
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.gui.screens.FaviconTexture
import java.security.GeneralSecurityException
import net.minecraft.SharedConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.ConnectScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.multiplayer.ServerData
import net.minecraft.client.multiplayer.ServerStatusPinger
import net.minecraft.client.multiplayer.resolver.ServerAddress
import net.minecraft.network.chat.Component
import net.minecraft.server.network.EventLoopGroupHolder
import org.projectcardinal.neuron.ThemePreference.Companion.theme

class ServersScreen : DeckScreen("CARTRIDGES") {
    private var entries: List<Directory> = listOf()
    private var library: CartridgeLibrary? = null
    private var noteError = false
    private var favorite: Button? = null
    private lateinit var previous: Button
    private lateinit var next: Button
    private lateinit var open: Button
    private var selected = 0
    private var selectAddress: String? = null
    private var error: String? = null
    private lateinit var status: NetworkStatus
    private var probe: ServerStatusPinger? = null
    private var cover: FaviconTexture? = null
    private var announcement = ""
    private var probeTicks = 0
    private var from = 0.0
    private var slideStart = 0L
    private val start: Long = System.nanoTime()
    private var direction=1

    protected override fun init() {
        resetProbe()
        try {
            entries = Directory.load(FILE)
            library = try { CartridgeLibrary.open() } catch (_: IOException) { null }
            entries = library?.sorted(entries) ?: entries
            noteError = library == null
            error = null
        } catch (invalid: IOException) {
            entries = listOf()
            error = "Check config/neuron-servers.txt"
        } catch (invalid: GeneralSecurityException) {
            entries = listOf()
            error = "Check config/neuron-servers.txt"
        } catch (invalid: IllegalArgumentException) {
            entries = listOf()
            error = "Check config/neuron-servers.txt"
        }
        for (i in 0 until entries.size) {
            if ((entries[i].address() == selectAddress)) selected = i
        }
        selectAddress = null
        selected = selected.coerceIn(0, entries.lastIndex.coerceAtLeast(0))
        slideStart = 0L
        val cx = width / 2
        val y = height - 36
        if (entries.isEmpty()) {
            button("Back", cx - 98, y, 66, false, this::onClose)
            open = button("+ Add Server", cx - 27, y, 125, true, { edit(null) })
            open.active = error == null
            return
        }
        val offset = Math.round(spacing() * 0.54f)
        previous = button("<", cx - offset - 10, centerY().toInt() - 10, 20, false, { move(-1) })
        next = button(">", cx + offset - 10, centerY().toInt() - 10, 20, false, { move(1) })
        button("Back", cx - 145, y, 37, false, this::onClose)
        button("Edit", cx - 105, y, 36, false) { edit(current()) }
        button("Search", cx - 66, y, 44, false) {
            minecraft.gui.setScreen(LibraryScreen(this,entries,library,current()))
        }
        open = button("Connect", cx - 19, y, 60, true, this::activate)
        favorite = button("Pin",cx+44,y,39,false) {
            val notes = library ?: return@button
            val entry = current()
            try {
                notes.save(entry,notes[entry].copy(favorite=!notes[entry].favorite))
                selectAddress = entry.address()
                rebuildWidgets()
            } catch (_: IOException) { noteError = true }
        }.apply { active = library != null }
        button("+ Add Server", cx + 86, y, 59, false) { edit(null) }
        updateControls()
    }

    protected override fun setInitialFocus() {
        if (open.active) setInitialFocus(open) else super.setInitialFocus()
    }

    private fun current(): Directory = entries[selected]

    private fun updateControls() {
        favorite?.message = Component.literal(if (library?.get(current())?.favorite == true) "Unpin" else "Pin")
        previous.isVisible=entries.size>1
        next.isVisible=entries.size>1
        previous.active = selected > 0
        next.active = selected + 1 < entries.size
        open.active = minecraft.allowsMultiplayer()
        scheduleNarration()
    }

    override fun getNarrationMessage(): Component {
        if (entries.isEmpty()) return title
        return Component.literal("Cartridges. " + current().label + ", " + (selected + 1) + " of " + entries.size)
    }

    private fun edit(entry: Directory?) {
        minecraft.gui.setScreen(ServerEditor(this, entry))
    }

    fun saved(entry: Directory?, install:Boolean=false) {
        selectAddress = (if (entry == null) null else entry.address())
        minecraft.gui.setScreen(this)
        if(install && entries.getOrNull(selected)?.address()==entry?.address()) activate()
    }

    private fun activate() {
        if (!minecraft.allowsMultiplayer() || error != null) return
        if (entries.isEmpty()) {
            edit(null)
        } else {
            ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(current().address()), Gateway(current()), false, null)
        }
    }

    private fun position(): Double {
        if (slideStart == 0L || minecraft.options.screenEffectScale().get() == 0.0) return selected.toDouble()
        val t = LinkFlight.smooth(0.0, 0.32, (System.nanoTime() - slideStart) / 1e9)
        return from + (selected - from) * t
    }

    private fun move(step: Int) {
        val target = selected + step
        if (target < 0 || target >= entries.size) return
        direction=step.compareTo(0)
        from = position()
        slideStart = System.nanoTime()
        selected = target
        resetProbe()
        updateControls()
    }

    private fun artwork(server: ServerData) {
        val bytes = server.iconBytes ?: return
        if (bytes.size !in 24..65536) return
        val header = ByteBuffer.wrap(bytes)
        if (header.getInt(16)!=64 || header.getInt(20)!=64) return
        try {
            val texture = FaviconTexture.forServer(minecraft.textureManager,server.ip)
            if (cover != null) { cover?.close(); cover=null }
            texture.upload(NativeImage.read(bytes))
            cover = texture
        } catch (_: IOException) {
            // The pixel PCO label remains available for malformed or missing icons.
        }
    }

    internal fun releaseCover() { cover?.close(); cover=null }

    private fun resetProbe() {
        cover?.close()
        cover = null
        announcement = ""
        probe?.removeAll()
        probe = null
        probeTicks = 0
        status = NetworkStatus.CHECKING
    }

    override fun removed() {
        resetProbe()
    }

    override fun tick() {
        if (entries.isEmpty() || !minecraft.allowsMultiplayer()) return
        if (probeTicks==0) {
            val cached=CartridgeProfile.read(current().address())
            announcement=cached.news()
            cached.icon()?.let { bytes -> artwork(ServerData(current().label,current().address(),ServerData.Type.OTHER).apply { setIconBytes(bytes) }) }
        }
        probe?.tick()
        // Only query the selected address after the carousel has settled.
        if (++probeTicks == 7) {
            val entry = current()
            val data = ServerData(entry.label, entry.address(), ServerData.Type.OTHER)
            val request = ServerStatusPinger()
            probe = request
            val transport = EventLoopGroupHolder.remote(minecraft.options.useNativeTransport())
            Thread.startVirtualThread({
                try {
                    request.pingServer(
                        data,
                        {},
                        { minecraft.execute({
                            if (probe === request) {
                                status = NetworkStatus.advertised(entry,data.version.string,data.protocol == SharedConstants.getProtocolVersion())
                                announcement = data.motd?.string?.lineSequence()?.firstOrNull()?.take(90).orEmpty()
                                CartridgeProfile.remember(entry.address(),announcement,data.iconBytes)
                                announcement=CartridgeProfile.read(entry.address()).news()
                                artwork(data)
                            }
                        }) },
                        transport
                    )
                } catch (offline: Exception) {
                    minecraft.execute({
                        if (probe === request) status = NetworkStatus.OFFLINE
                    })
                } finally {
                    minecraft.execute({
                        if (probe !== request) request.removeAll()
                    })
                }
            })
        } else if (probeTicks == 127) {
            if (status == NetworkStatus.CHECKING) status = NetworkStatus.OFFLINE
            probe?.removeAll()
            probe = null
        }
    }

    override fun onClose() {
        minecraft.gui.setScreen(LinkScreen())
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        val left = event.isLeft() || event.input() == InputConstants.KEY_A || event.input() == InputConstants.KEY_NUMPAD4
        val right = event.isRight() || event.input() == InputConstants.KEY_D || event.input() == InputConstants.KEY_NUMPAD6
        if (left || right) {
            move(if (left) -1 else 1)
            setInitialFocus()
            return true
        }
        if (event.isConfirmation() && getFocused() == null) {
            activate()
            return true
        }
        return super.keyPressed(event)
    }

    override fun mouseScrolled(x: Double, y: Double, horizontal: Double, vertical: Double): Boolean {
        val delta = (if (Math.abs(horizontal) > Math.abs(vertical)) horizontal else vertical)
        if (delta != 0.0) move(if (delta > 0) -1 else 1)
        return true
    }

    private fun spacing(): Float = Math.min(width * 0.33f, height * 0.65f)

    private fun centerY(): Float = (height - 53) * 0.5f

    private fun size(): Float = Math.min((height - 126) / 122f, width / 365f)

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (super.mouseClicked(event, doubleClick)) return true
        if (event.isLeftMouse() && Math.abs(event.y() - centerY()) < 55 * size()) {
            val pos = position()
            val hit = pos + (event.x() - width * 0.5) / spacing()
            val slot = Math.round(hit).toInt()
            if (Math.abs(hit - slot) < 0.44 && slot >= 0 && slot < Math.max(1, entries.size)) {
                if (slot != selected) move(slot - selected) else if (Math.abs(pos - selected) < 0.01 && !doubleClick) activate()
                return true
            }
        }
        return false
    }

    override fun extractRenderState(g: GuiGraphicsExtractor) {
        val cx = width / 2
        val animate = minecraft.options.screenEffectScale().get() != 0.0
        val time = (if (animate) (System.nanoTime() - start) / 1e9 else 0.0)
        val position = position()
        val c=theme()
        val count=entries.size
        val title=if(count==0) "Library empty" else "${selected + 1} of $count"
        g.text(font,title,width-13-font.width(title),11,c.muted,false)
        val turn=if(!animate || slideStart==0L) 1.0 else LinkFlight.smooth(0.0,.58,(System.nanoTime()-slideStart)/1e9)
        val yaw=-.37+.135*kotlin.math.sin(time*.75)+direction*2*Math.PI*(turn-1)
        for(i in 0 until maxOf(1,count)) {
            val dx=(i-position).toFloat()
            if(kotlin.math.abs(dx)>1.5) continue
            val focus=1f-minOf(1f,kotlin.math.abs(dx))
            val x=cx+dx*spacing()
            val scale=size()*(.67f+.33f*focus)
            val rotation=if(i==selected) yaw else -.37-dx*.21
            val coverIndex=if(count==0) -1 else i
            Cartridge.draw(g,x,centerY()+(1-focus)*3,scale,rotation,coverIndex,focus,
                if(i==selected) cover?.textureLocation() else null)
            if(kotlin.math.abs(dx)>=.92 && count>0) {
                val name=font.plainSubstrByWidth(entries[i].label,(spacing()*.78).toInt())
                g.text(font,name,x.toInt()-font.width(name)/2,(centerY()+scale*73).toInt(),c.muted,false)
            }
        }
        fun center(value:String,y:Int,ink:Int,scale:Float=1f) {
            val clipped=font.plainSubstrByWidth(value,((width-30)/scale).toInt())
            g.pose().pushMatrix().translate(cx.toFloat(),y.toFloat()).scale(scale)
            g.text(font,clipped,-font.width(clipped)/2,0,ink,false)
            g.pose().popMatrix()
        }
        if(count==0) {
            center(error ?: "Add your first server",height-73,if(error==null) c.text else ERROR,1.15f)
            if(error==null) center("Each server gets its own cartridge.",height-56,c.muted)
        } else {
            val color=when (status) {
                NetworkStatus.NEW,NetworkStatus.CHECKING -> c.accent
                NetworkStatus.OFFLINE -> c.muted
                else -> status.color
            }
            center(status.label,12,color,.85f)
            center((if(library?.get(current())?.favorite==true) "* " else "")+current().label,height-78,c.text,1.2f)
            val address = current().address()
            val detail = if (announcement.isBlank()) address else "$address  /  $announcement"
            if (noteError) center("Check config/neuron-library.tsv",height-64,ERROR)
            else center(detail,height-64,c.muted)
            center("Joining shares your mod list and installs server packs.",height-50,c.muted,.86f)
        }
        super.extractRenderState(g)
    }
}
