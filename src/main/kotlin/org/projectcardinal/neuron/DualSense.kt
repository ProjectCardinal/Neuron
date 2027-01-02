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
import org.lwjgl.sdl.SDLSensor.SDL_SENSOR_GYRO
import org.lwjgl.sdl.SDLMouse.SDL_WarpMouseInWindow
import org.lwjgl.sdl.SDLPower.*
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.world.item.BowItem
import kotlin.math.*

/** SDL owns the transport and device mapping on USB and Bluetooth. Only the render thread polls. */
object DualSense {
    private var pad = 0L
    private var type=SDL_GAMEPAD_TYPE_UNKNOWN
    private var chosen=0
    private var gyroX=0f
    private var gyroY=0f
    private var gyroSamples=0
    private var battery=-1
    private var chargeTimer=0
    private var previousTouch:Touch?=null
    private data class Touch(val x:Double,val y:Double,val gap:Double)
    private var flickReady=true
    private var pointer:Screen?=null
    private var layer=false
    private var noticeUntil=0L
    private val recent=linkedMapOf<String,String>()
    private var fallback=""
    private var test=false
    private var grounded=false
    val connected get()=pad!=0L
    val hasGyro get()=connected && SDL_GamepadHasSensor(pad,SDL_SENSOR_GYRO)
    fun recenter() {
        if (!hasGyro) return
        gyroX=0f
        gyroY=0f
        gyroSamples=10
    }
    private fun raw(id:Int)=if(connected)SDL_GetGamepadAxis(pad,id).toInt() else 0
    fun trigger(i:Int)=raw(if(i==0)SDL_GAMEPAD_AXIS_LEFT_TRIGGER else SDL_GAMEPAD_AXIS_RIGHT_TRIGGER).coerceAtLeast(0)
    fun peak(i:Int)=max(abs(raw(i*2)),abs(raw(i*2+1)))
    fun glyph(i:Int)=when(type) {
        SDL_GAMEPAD_TYPE_PS5, SDL_GAMEPAD_TYPE_PS4 -> listOf("Cross","Circle","Square","Triangle")
        in SDL_GAMEPAD_TYPE_NINTENDO_SWITCH_PRO..SDL_GAMEPAD_TYPE_NINTENDO_SWITCH_JOYCON_PAIR -> listOf("B","A","Y","X")
        else -> listOf("A","B","X","Y")
    }[i]
    fun devices():List<Pair<Int,String>> {
        if(!initialized) return emptyList()
        val devices=SDL_GetGamepads() ?: return emptyList()
        return try {
            (0 until devices.remaining()).map { i ->
                val id=devices[i]
                id to (SDL_GetGamepadNameForID(id) ?: "Pad $id")
            }
        } finally { SDL_free(devices) }
    }
    fun select(id:Int) {
        if(connected && SDL_GetGamepadID(pad)==id) { pulse(150); return }
        close(keepDevices=true)
        chosen=id
        retry=0
        test=true
    }
    private fun sensor(mc:Minecraft) {
        if(!hasGyro) return
        val want=PlayOptions.gyro || gyroSamples>0
        if (SDL_GamepadSensorEnabled(pad,SDL_SENSOR_GYRO)!=want &&
            !SDL_SetGamepadSensorEnabled(pad,SDL_SENSOR_GYRO,want)) return
        if(!want) return
        val p=mc.player
        MemoryStack.stackPush().use { stack ->
            val data=stack.mallocFloat(3)
            if(!SDL_GetGamepadSensorData(pad,SDL_SENSOR_GYRO,data) || !data[0].isFinite() || !data[1].isFinite()) return
            if(gyroSamples>0) {
                gyroX+=data[0]/10
                gyroY+=data[1]/10
                gyroSamples--
            } else if (p!=null && p.useItem.item is BowItem && mc.gui.screen()==null &&
                !Stage.filming && (TargetLock.target==null || Play.freeLook)) {
                p.turn(((gyroY-data[1])*9.0).coerceIn(-18.0,18.0),((gyroX-data[0])*9.0).coerceIn(-18.0,18.0))
            }
        }
    }
    private fun touch(screen:AtlasScreen) {
        if(SDL_GetNumGamepadTouchpads(pad)<1) return
        MemoryStack.stackPush().use { stack ->
            val down=stack.malloc(1)
            val x=stack.mallocFloat(1)
            val y=stack.mallocFloat(1)
            val pressure=stack.mallocFloat(1)
            fun finger(i:Int):Boolean = SDL_GetGamepadTouchpadFinger(pad,0,i,down,x,y,pressure) &&
                down[0].toInt()!=0 && x[0] in 0f..1f && y[0] in 0f..1f
            if(!finger(0)) { previousTouch=null; return }
            val a=x[0].toDouble()
            val b=y[0].toDouble()
            val t=if(SDL_GetNumGamepadTouchpadFingers(pad,0)>1 && finger(1))
                Touch((a+x[0])/2,(b+y[0])/2,hypot(a-x[0],b-y[0])) else Touch(a,b,0.0)
            val old=previousTouch
            previousTouch=t
            if(old!=null && (old.gap>0)==(t.gap>0)) screen.gesture(t.x-old.x,t.y-old.y,(t.gap-old.gap)*7,t.x,t.y)
        }
    }
    private fun pointer(mc:Minecraft,screen:Screen,click:Boolean):Boolean {
        val x=InputMath.axis(raw(SDL_GAMEPAD_AXIS_LEFTX),PlayOptions.dead)
        val y=InputMath.axis(raw(SDL_GAMEPAD_AXIS_LEFTY),PlayOptions.dead)
        val window=mc.window
        val u=mc.mouseHandler.getScaledXPos(window)
        val v=mc.mouseHandler.getScaledYPos(window)
        if(x!=0.0 || y!=0.0) {
            val close=screen.children().any { it is AbstractWidget && it.active &&
                u>=it.x-6 && u<=it.x+it.width+6 && v>=it.y-6 && v<=it.y+it.height+6 }
            val speed=if(close) 12*(1-PlayOptions.magnet/100.0) else 12.0
            val px=(u+x*speed).coerceIn(0.0,window.guiScaledWidth-1.0)
            val py=(v+y*speed).coerceIn(0.0,window.guiScaledHeight-1.0)
            SDL_WarpMouseInWindow(window.handle(),(px*window.screenWidth/window.guiScaledWidth).toFloat(),(py*window.screenHeight/window.guiScaledHeight).toFloat())
            pointer=screen
        }
        if(click && pointer===screen) {
            val event=MouseButtonEvent(u,v,MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0))
            screen.mouseClicked(event,false)
            if (mc.gui.screen()===screen) screen.mouseReleased(event)
            pulse(35)
            return true
        }
        return false
    }

    fun indicator(g:net.minecraft.client.gui.GuiGraphicsExtractor) {
        val f=Minecraft.getInstance().font
        val text=when {
            System.nanoTime()<noticeUntil -> fallback
            layer -> "Alternate   "+PlayOptions.alternate.mapIndexed { i,r ->
                glyph(i)+" "+listOf("Jump","Sneak","Swap","Bag","Use","Lock","Center")[r]
            }.joinToString("   ")
            battery in 0..15 -> "Low battery   $battery%"
            battery>=0 -> "Pad   $battery%"
            else -> return
        }
        g.centeredText(f,f.plainSubstrByWidth(text,g.guiWidth()-16),g.guiWidth()/2,7,
            if(battery in 0..15)0xffff9248.toInt() else ThemePreference.theme().muted)
    }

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
                if (chosen!=0 && devices[i]!=chosen) continue
                val handle = SDL_OpenGamepad(devices[i])
                if (handle == 0L) continue
                type=SDL_GetGamepadType(handle)
                pad=handle
                status=if(type==SDL_GAMEPAD_TYPE_PS5)"DualSense" else SDL_GetGamepadName(handle) ?: "Gamepad"
                if(test) { pulse(150); test=false }
                break
            }
        } finally { SDL_free(devices) }
    }

    fun pulse(ms: Int, channel:Int=2, side:Double=0.0) {
        if (!connected || !PlayOptions.rumble || !Minecraft.getInstance().isWindowActive) return
        val gain=PlayOptions.channels[channel]/100.0
        if(gain==0.0) return
        val l=(19000*gain*(1-max(0.0,side))).toInt().toShort()
        val r=(28000*gain*(1+min(0.0,side))).toInt().toShort()
        SDL_RumbleGamepad(pad,l,r,ms)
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
        if (next.pulseMs > 0) pulse(next.pulseMs,1)
    }

    fun endLink() {
        lastCue = 0
        ready = 0L
        release()
    }

    private fun force(value: Int, left: Int = value / 2) {
        if(type!=SDL_GAMEPAD_TYPE_PS5) return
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

    fun close(keepDevices:Boolean=false) {
        release()
        if (pad != 0L) {
            SDL_RumbleGamepad(pad, 0, 0, 0)
            SDL_SetGamepadLED(pad, 0, 0, 0)
            SDL_CloseGamepad(pad)
            pad = 0
        }
        type=SDL_GAMEPAD_TYPE_UNKNOWN
        gyroX=0f
        gyroY=0f
        gyroSamples=0
        layer=false
        pointer=null
        previousTouch=null
        battery=-1
        chargeTimer=0
        previous = 0
        resistance = -1
        led = -1
        status = if (PlayOptions.controller) "Searching" else "Off"
        if(!keepDevices) {
            chosen=0
            if (initialized) SDL_QuitSubSystem(SDL_INIT_GAMEPAD)
            initialized=false
        }
    }

    private fun hold(mapping: KeyMapping, down: Boolean, click: Boolean = false) {
        if (down) {
            if (held.add(mapping)) {
                if(click) KeyMapping.click(KeyMappingHelper.getBoundKeyOf(mapping))
                if(mapping.name !in listOf("key.up","key.down","key.left","key.right")) {
                    recent.remove(mapping.name)
                    recent[mapping.name]=net.minecraft.network.chat.Component.translatable(mapping.name).string+" "+mapping.translatedKeyMessage.string
                    if(recent.size>3)recent.remove(recent.keys.first())
                }
            }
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
        if (!SDL_GamepadConnected(pad)) {
            fallback="Disconnected   "+recent.values.joinToString("   ")
            noticeUntil=System.nanoTime()+5_000_000_000L
            recent.clear()
            chosen=0
            close()
            return
        }
        if(chargeTimer--<=0) {
            chargeTimer=400
            MemoryStack.stackPush().use { stack ->
                val charge=stack.callocInt(1)
                val power=SDL_GetGamepadPowerInfo(pad,charge)
                battery=if(power==SDL_POWERSTATE_ON_BATTERY && charge[0] in 0..100)charge[0] else -1
            }
        }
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
        if (screen !is AtlasScreen) previousTouch=null
        if (pointer!==screen) pointer=null
        if(!mc.isPaused && p?.isAlive==true || gyroSamples>0) sensor(mc)
        if (screen != null) {
            release()
            layer=false
            if(screen is AtlasScreen) touch(screen)
            if(tap(SDL_GAMEPAD_BUTTON_WEST) && screen.focused is EditBox && screen is DeckScreen && screen !is StudioScreen) {
                mc.gui.setScreen(PadKeyboard(screen,screen.focused as EditBox))
                return
            }
            if(screen is SkillMap && (tap(SDL_GAMEPAD_BUTTON_DPAD_RIGHT) || tap(SDL_GAMEPAD_BUTTON_DPAD_LEFT))) {
                screen.follow(tap(SDL_GAMEPAD_BUTTON_DPAD_RIGHT))
                return
            }
            if(pointer(mc,screen,tap(SDL_GAMEPAD_BUTTON_SOUTH))) return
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
            pointer=null
            if (key==InputConstants.KEY_RETURN) pulse(35)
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
        val modifier=PlayOptions.modifier
        layer=when(modifier) {
            1 -> down(SDL_GAMEPAD_BUTTON_LEFT_SHOULDER)
            2 -> down(SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER)
            else -> false
        }
        if (modifier!=1 && tap(SDL_GAMEPAD_BUTTON_LEFT_SHOULDER)) p.inventory.selectedSlot = (p.inventory.selectedSlot + 8) % 9
        if (modifier!=2 && tap(SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER)) p.inventory.selectedSlot = (p.inventory.selectedSlot + 1) % 9
        fun axis(id: Int) = InputMath.axis(raw(id),if(id in SDL_GAMEPAD_AXIS_RIGHTX..SDL_GAMEPAD_AXIS_RIGHTY)PlayOptions.deadRight else PlayOptions.dead)
        val x = axis(SDL_GAMEPAD_AXIS_LEFTX)
        val y = axis(SDL_GAMEPAD_AXIS_LEFTY)
        val o = mc.options
        hold(o.keyUp, y < -.12)
        hold(o.keyDown, y > .12)
        hold(o.keyLeft, x < -.12)
        hold(o.keyRight, x > .12)
        fun pressedRole(role:Int,tapped:Boolean=false):Boolean = (0..3).any { i ->
            (if(layer) PlayOptions.alternate[i] else i)==role && if(tapped) tap(i) else down(i)
        }
        hold(o.keyJump,pressedRole(0))
        hold(o.keyShift,pressedRole(1))
        if(pressedRole(4,true)) Projections.interaction?.let(Stage::send)
        if(pressedRole(5,true)) TargetLock.toggle(mc)
        if(pressedRole(6,true)) recenter()
        hold(o.keySprint, down(SDL_GAMEPAD_BUTTON_LEFT_STICK))
        hold(o.keyInventory,pressedRole(3),true)
        hold(o.keySwapOffhand,pressedRole(2),true)
        hold(o.keyAttack, axis(SDL_GAMEPAD_AXIS_RIGHT_TRIGGER) > .2, true)
        hold(o.keyUse, axis(SDL_GAMEPAD_AXIS_LEFT_TRIGGER) > .2, true)
        val rx=axis(SDL_GAMEPAD_AXIS_RIGHTX)
        val ry=axis(SDL_GAMEPAD_AXIS_RIGHTY)
        val magnitude=hypot(rx,ry)
        if(magnitude<.25) flickReady=true
        if (TargetLock.target==null || Play.freeLook) p.turn(rx*PlayOptions.look,ry*PlayOptions.look)
        else if (flickReady && magnitude>.75) {
            TargetLock.flick(mc,rx,ry)
            flickReady=false
        }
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
        if (!grounded && p.onGround()) pulse(35,0)
        grounded=p.onGround()
        if (p.isSwinging && !swinging) pulse(50,1)
        swinging = p.isSwinging
    }
}
