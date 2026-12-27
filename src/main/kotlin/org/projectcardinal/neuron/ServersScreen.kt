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

    protected override fun init() {
        resetProbe()
        try {
            entries = Directory.load(FILE)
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
        button("Back", cx - 145, y, 48, false, this::onClose)
        button("Edit", cx - 93, y, 47, false, { edit(current()) })
        open = button("Connect", cx - 42, y, 92, true, this::activate)
        button("+ Add Server", cx + 54, y, 91, false, { edit(null) })
        updateControls()
    }

    protected override fun setInitialFocus() {
        if (open.active) setInitialFocus(open) else super.setInitialFocus()
    }

    private fun current(): Directory = entries[selected]

    private fun updateControls() {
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

    fun saved(entry: Directory?) {
        selectAddress = (if (entry == null) null else entry.address())
        minecraft.gui.setScreen(this)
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
            texture.upload(NativeImage.read(bytes))
            cover?.close()
            cover = texture
        } catch (_: IOException) {
            // The pixel PCO label remains available for malformed or missing icons.
        }
    }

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

    private fun centerY(): Float = (height - 54) * 0.5f

    private fun size(): Float = Math.min((height - 119) / 114f, width / 338f)

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (super.mouseClicked(event, doubleClick)) return true
        if (event.isLeftMouse() && Math.abs(event.y() - centerY()) < 48 * size()) {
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
        val angle = time * 0.57
        val yaw = -0.55 + angle - 0.22 * Math.sin(2 * angle)
        for (i in 0 until Math.max(1, entries.size)) {
            val dx = ((i - position)).toFloat()
            if (Math.abs(dx) > 1.55) continue
            val focus = 1 - Math.min(1f, Math.abs(dx))
            val x = cx + dx * spacing()
            val scale = size() * (0.65f + 0.35f * focus)
            val rotation = (if (animate || dx == 0f) yaw - dx * 0.78 else -dx * 0.62)
            Cartridge.draw(g, x, centerY(), scale, rotation, i, focus, if (i==selected) cover?.textureLocation() else null)
            if (Math.abs(dx) >= 0.95 && !entries.isEmpty()) {
                val name = font.plainSubstrByWidth(entries[i].label, ((spacing() * 0.76)).toInt())
                g.centeredText(font, name, Math.round(x), Math.round(centerY() + scale * 67), theme().muted)
            }
        }
        if (entries.isEmpty()) {
            g.centeredText(
                font,
                error ?: "Add your first server",
                cx,
                height - 64,
                (if (error == null) theme().text else ERROR)
            )
        } else {
            val count = "${selected + 1} / ${entries.size}"
            val color = when (status) {
                NetworkStatus.NEW, NetworkStatus.CHECKING -> theme().accent
                NetworkStatus.OFFLINE -> theme().muted
                else -> status.color
            }
            g.centeredText(font, status.label, cx, 12, color)
            if (announcement.isNotBlank()) g.centeredText(font,font.plainSubstrByWidth(announcement,width-32),cx,32,theme().muted)
            g.text(font, count, width - 16 - font.width(count), 12, theme().accent, false)
            g.centeredText(font, current().label, cx, height - 76, theme().text)
            g.centeredText(font, font.plainSubstrByWidth(current().address(), width - 40), cx, height - 63, theme().muted)
            g.centeredText(font, "Joining shares your mod list and installs server packs.", cx, height - 49, theme().accent)
        }
        super.extractRenderState(g)
    }
}
