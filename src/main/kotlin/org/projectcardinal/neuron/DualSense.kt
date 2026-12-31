package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.input.KeyEvent
import org.lwjgl.sdl.SDLGamepad.*
import org.lwjgl.sdl.SDLHints.*
import org.lwjgl.sdl.SDLInit.*
import org.lwjgl.sdl.SDLStdinc.SDL_free
import org.lwjgl.system.MemoryStack

/** SDL owns the transport and device mapping on USB and Bluetooth. Only the render thread polls. */
object DualSense {
    private var pad = 0L
    private var initialized = false
    private var retry = 0
    private var previous = 0
    private var swinging = false
    private var resistance = -1
    private var lastCue = 0
    private var cue: TriggerCue? = null
    private var until = 0L
    private var ready = 0L
    private var led = -1
    private val held = mutableSetOf<KeyMapping>()
    var status = "Searching"
        private set

    private fun open() {
        if (retry-- > 0) return
        retry = 40
        if (!initialized) {
            SDL_SetHint(SDL_HINT_JOYSTICK_ENHANCED_REPORTS, "1")
            initialized = SDL_InitSubSystem(SDL_INIT_GAMEPAD)
            if (!initialized) { status = "SDL unavailable"; return }
        }
        val devices = SDL_GetGamepads() ?: return
        try {
            for (i in 0 until devices.remaining()) {
                val handle = SDL_OpenGamepad(devices[i])
                if (handle == 0L) continue
                if (SDL_GetGamepadType(handle) == SDL_GAMEPAD_TYPE_PS5) {
                    pad = handle
                    status = "DualSense"
                    break
                }
                SDL_CloseGamepad(handle)
            }
        } finally { SDL_free(devices) }
    }

    fun pulse(ms: Int) {
        if (pad != 0L && PlayOptions.rumble && Minecraft.getInstance().isWindowActive)
            SDL_RumbleGamepad(pad, 19000, 28000, ms)
    }

    internal fun cue(next: TriggerCue, mc: Minecraft) {
        if (next.id <= lastCue) return
        lastCue = next.id
        val now = System.nanoTime()
        if (pad == 0L || !PlayOptions.serverFeedback || !mc.isWindowActive || mc.gui.screen() != null ||
            mc.gui.overlay() != null || mc.player?.isAlive != true || Stage.filming || (ready != 0L && now < ready)) return
        cue = next
        until = now + next.ticks * 50_000_000L
        ready = until + 250_000_000L
        if (next.pulseMs > 0) pulse(next.pulseMs)
    }

    fun endLink() {
        lastCue = 0
        ready = 0L
        release()
    }

    private fun force(value: Int, left: Int = value / 2) {
        val pair = (left shl 8) or value
        if (pair == resistance) return
        resistance = pair
        MemoryStack.stackPush().use { stack ->
            val bytes = InputMath.resistance(left, value)
            val sent = SDL_SendGamepadEffect(pad, stack.malloc(bytes.size).put(bytes).flip())
            status = if (sent) "DualSense" else "Pad / no triggers"
        }
    }

    private fun release() {
        if (cue != null && pad != 0L) SDL_RumbleGamepad(pad,0,0,0)
        cue = null
        held.forEach { it.isDown = false }
        held.clear()
        if (pad != 0L) force(0)
    }

    fun close() {
        release()
        if (pad != 0L) {
            SDL_RumbleGamepad(pad, 0, 0, 0)
            SDL_SetGamepadLED(pad, 0, 0, 0)
            SDL_CloseGamepad(pad)
            pad = 0
        }
        previous = 0
        resistance = -1
        led = -1
        status = if (PlayOptions.controller) "Searching" else "Off"
        if (initialized) SDL_QuitSubSystem(SDL_INIT_GAMEPAD)
        initialized = false
    }

    private fun hold(mapping: KeyMapping, down: Boolean, click: Boolean = false) {
        if (down) {
            if (held.add(mapping) && click) KeyMapping.click(KeyMappingHelper.getBoundKeyOf(mapping))
            mapping.isDown = true
        } else if (held.remove(mapping)) mapping.isDown = false
    }

    fun tick(mc: Minecraft) {
        if (!PlayOptions.controller) {
            if (initialized) close()
            return
        }
        if (pad == 0L) open()
        if (pad == 0L) return
        SDL_UpdateGamepads()
        if (!SDL_GamepadConnected(pad)) return close()
        var buttons = 0
        for (b in 0 until SDL_GAMEPAD_BUTTON_COUNT) {
            if (SDL_GetGamepadButton(pad, b)) buttons = buttons or (1 shl b)
        }
        val pressed = buttons and previous.inv()
        previous = buttons
        fun down(b: Int) = (buttons and (1 shl b)) != 0
        fun tap(b: Int) = (pressed and (1 shl b)) != 0
        if (!mc.isWindowActive || mc.gui.overlay() != null) return release()
        val p = mc.player
        val tint = when {
            p != null && p.health < p.maxHealth * .3 -> 0xff2635
            TargetLock.target != null -> 0xff9124
            else -> ThemePreference.theme().accent
        }
        if (tint != led) {
            SDL_SetGamepadLED(pad, (tint shr 16).toByte(), (tint shr 8).toByte(), tint.toByte())
            led = tint
        }
        val screen = mc.gui.screen()
        if (screen != null) {
            release()
            val key = when {
                screen is SkillMap && tap(SDL_GAMEPAD_BUTTON_LEFT_SHOULDER) -> InputConstants.KEY_Q
                screen is SkillMap && tap(SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER) -> InputConstants.KEY_E
                tap(SDL_GAMEPAD_BUTTON_DPAD_UP) -> InputConstants.KEY_UP
                tap(SDL_GAMEPAD_BUTTON_DPAD_DOWN) -> InputConstants.KEY_DOWN
                tap(SDL_GAMEPAD_BUTTON_DPAD_LEFT) -> InputConstants.KEY_LEFT
                tap(SDL_GAMEPAD_BUTTON_DPAD_RIGHT) -> InputConstants.KEY_RIGHT
                tap(SDL_GAMEPAD_BUTTON_SOUTH) -> InputConstants.KEY_RETURN
                tap(SDL_GAMEPAD_BUTTON_EAST) || tap(SDL_GAMEPAD_BUTTON_START) -> InputConstants.KEY_ESCAPE
                else -> return
            }
            val event = KeyEvent(key, 0, 0, false)
            if (key == InputConstants.KEY_ESCAPE && screen.shouldCloseOnEsc()) screen.onClose()
            else screen.keyPressed(event)
            return
        }
        if (p == null || !p.isAlive || mc.isPaused) return release()
        if (tap(SDL_GAMEPAD_BUTTON_START) || tap(SDL_GAMEPAD_BUTTON_TOUCHPAD)) {
            release()
            Play.open(mc)
            return
        }
        if (tap(SDL_GAMEPAD_BUTTON_EAST) && Stage.skip()) return
        if (Stage.filming) return release()
        if (tap(SDL_GAMEPAD_BUTTON_RIGHT_STICK)) TargetLock.toggle(mc)
        if (tap(SDL_GAMEPAD_BUTTON_DPAD_RIGHT)) TargetLock.toggle(mc, true)
        if (tap(SDL_GAMEPAD_BUTTON_DPAD_UP)) Projections.interaction?.let(Stage::send)
        if (tap(SDL_GAMEPAD_BUTTON_DPAD_DOWN)) {
            release()
            mc.gui.setScreen(PlaySettings(SystemPanel("system")))
            return
        }
        if (tap(SDL_GAMEPAD_BUTTON_LEFT_SHOULDER)) p.inventory.selectedSlot = (p.inventory.selectedSlot + 8) % 9
        if (tap(SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER)) p.inventory.selectedSlot = (p.inventory.selectedSlot + 1) % 9
        fun axis(id: Int) = InputMath.axis(SDL_GetGamepadAxis(pad, id).toInt(), PlayOptions.dead)
        val x = axis(SDL_GAMEPAD_AXIS_LEFTX)
        val y = axis(SDL_GAMEPAD_AXIS_LEFTY)
        val o = mc.options
        hold(o.keyUp, y < -.12)
        hold(o.keyDown, y > .12)
        hold(o.keyLeft, x < -.12)
        hold(o.keyRight, x > .12)
        hold(o.keyJump, down(SDL_GAMEPAD_BUTTON_SOUTH))
        hold(o.keyShift, down(SDL_GAMEPAD_BUTTON_EAST))
        hold(o.keySprint, down(SDL_GAMEPAD_BUTTON_LEFT_STICK))
        hold(o.keyInventory, down(SDL_GAMEPAD_BUTTON_NORTH), true)
        hold(o.keySwapOffhand, down(SDL_GAMEPAD_BUTTON_WEST), true)
        hold(o.keyAttack, axis(SDL_GAMEPAD_AXIS_RIGHT_TRIGGER) > .2, true)
        hold(o.keyUse, axis(SDL_GAMEPAD_AXIS_LEFT_TRIGGER) > .2, true)
        if (TargetLock.target == null) p.turn(axis(SDL_GAMEPAD_AXIS_RIGHTX)*PlayOptions.look, axis(SDL_GAMEPAD_AXIS_RIGHTY)*PlayOptions.look)
        val strength = PlayOptions.strength
        val active = cue?.takeIf { PlayOptions.serverFeedback && System.nanoTime() < until }
        cue = active
        if (active != null) force(strength * active.right / 100, strength * active.left / 100)
        else force(when {
            p.isUsingItem -> strength
            TargetLock.target != null -> strength * 3 / 4
            !p.mainHandItem.isEmpty -> strength / 2
            else -> 0
        })
        if (p.hurtTime == 9) pulse(160)
        if (p.isSwinging && !swinging) pulse(50)
        swinging = p.isSwinging
    }
}
