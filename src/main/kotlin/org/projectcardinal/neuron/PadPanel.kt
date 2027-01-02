package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.components.EditBox
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.input.KeyEvent

internal class PadPanel(private val parent:Screen, private var page:Int=0):DeckScreen("Input lab") {
    private val o=PlayOptions
    private var slot=0
    private var samples=0
    private var peaks=IntArray(2)
    private val pages=listOf("Devices","Bindings","Feedback","Mouse")
    private val roles=listOf("Jump","Sneak","Swap","Bag","Interact","Lock","Recenter")
    override fun isPauseScreen()=false
    override fun onClose() { minecraft.gui.setScreen(parent) }
    override fun removed() { o.save() }
    override fun init() {
        val x=width/2-145
        pages.forEachIndexed { i,s ->
            button(s,x+73*i,33,70,i==page) { page=i; rebuildWidgets() }
        }
        fun choice(i:Int,label:String,change:()->Unit) {
            button(label,x,58+23*i,148,false) { change(); rebuildWidgets() }
        }
        fun step(value:Int,max:Int=200)=if(value>=max)25 else value+25
        when(page) {
            0 -> {
                val devices=DualSense.devices()
                slot=slot.coerceIn(0,maxOf(0,devices.lastIndex))
                val device=devices.getOrNull(slot)
                choice(0,device?.let { "${slot+1}/${devices.size}  ${it.second.take(20)}" } ?: "Rescan") {
                    slot=(slot+1)%maxOf(1,devices.size)
                }
                choice(1,"Select and test") { if(device!=null) DualSense.select(device.first) }
                choice(2,"Sample drift   2 s") { peaks.fill(0); samples=40 }
                choice(3,"Apply suggested zones") {
                    if(samples==-1) {
                        o.dead=InputMath.deadZone(peaks[0])
                        o.deadRight=InputMath.deadZone(peaks[1])
                    }
                }
                choice(4,"Gyro bow aim   "+if(o.gyro)"On" else "Off") { o.gyro=!o.gyro }
            }
            1 -> {
                val modifier=listOf("Off","Left bumper","Right bumper")
                choice(0,"Hold   "+modifier[o.modifier]) { o.modifier=(o.modifier+1)%3 }
                o.alternate.forEachIndexed { i,role ->
                    choice(1+i,DualSense.glyph(i)+"    "+roles[role]) { o.alternate[i]=(role+1)%roles.size }
                }
            }
            2 -> {
                listOf("Movement","Combat","Interface").forEachIndexed { i,s ->
                    choice(i,s+"   "+o.channels[i]+"%") {
                        o.channels[i]=(o.channels[i]+25)%125
                        DualSense.pulse(120,i)
                    }
                }
                choice(3,"Cursor brake   "+o.magnet+"%") { o.magnet=(o.magnet+10)%90 }
                choice(4,"Recenter gyro") { DualSense.recenter() }
            }
            3 -> {
                choice(0,"Free look   "+o.freeGain+"%") { o.freeGain=step(o.freeGain) }
                choice(1,"Aiming   "+o.aimGain+"%") { o.aimGain=step(o.aimGain) }
                choice(2,"Model preview   "+o.previewGain+"%") { o.previewGain=step(o.previewGain) }
                choice(3,"Wheel step   "+o.wheel+"%") { o.wheel=step(o.wheel,300) }
            }
        }
        button("Back",x,height-33,290,true,this::onClose)
    }
    override fun tick() {
        if(samples>0) {
            if(!DualSense.connected) { samples=0; return }
            for(i in 0..1) peaks[i]=maxOf(peaks[i],DualSense.peak(i))
            if(--samples==0) samples=-1
        }
    }
    override fun extractBackground(g:GuiGraphicsExtractor) {
        super.extractBackground(g)
        val c=palette()
        val x=width/2+12
        g.text(font,font.plainSubstrByWidth(DualSense.status,125),x,64,c.text,false)
        for(i in 0..1) {
            val raw=DualSense.trigger(i)
            val ratio=InputMath.axis(raw,o.dead)
            val y=79+27*i
            g.text(font,(if(i==0)"L " else "R ")+"$raw / "+(ratio*100).toInt()+"%",x,y,c.muted,false)
            g.fill(x,y+11,x+122,y+17,c.border)
            g.fill(x,y+11,x+(122*ratio).toInt(),y+17,c.accent)
            for(column in 0..121 step 2) {
                val curve=InputMath.axis(32767*column/121,o.dead)
                val h=y+21-(curve*12).toInt()
                g.fill(x+column,h,x+column+1,h+1,c.light)
            }
            val tick=x+raw*121/32767
            g.fill(tick,y+10,tick+1,y+22,c.light)
        }
        val msg=when {
            samples>0 -> "Rest both sticks..."
            samples<0 -> "Try ${InputMath.deadZone(peaks[0])}% / ${InputMath.deadZone(peaks[1])}%"
            else -> "Zones   ${o.dead}% / ${o.deadRight}%"
        }
        g.text(font,msg,x,137,c.text,false)
        g.text(font,if(DualSense.hasGyro)"Gyro available" else "Gyro unavailable",x,150,c.muted,false)
        g.text(font,"West + field   Keyboard",x,163,c.muted,false)
    }
}

/** The draft stays here until Done. Escape leaves the original field untouched. */
internal class PadKeyboard(private val parent:Screen,private val box:EditBox) : DeckScreen("Keyboard") {
    private var draft=box.value
    private var upper=false
    private val keys="1234567890qwertyuiopasdfghjkl-zxcvbnm.:_"
    private var index=0
    private val commands=listOf("Shift","Space","Delete","Done")
    private val buttons=mutableListOf<net.minecraft.client.gui.components.Button>()
    override fun isPauseScreen()=false
    override fun onClose() { minecraft.gui.setScreen(parent) }
    override fun init() {
        buttons.clear()
        val x=width/2-130
        keys.forEachIndexed { i,k ->
            val key=if(upper)k.uppercase() else k.toString()
            buttons+=button(key,x+26*(i%10),63+23*(i/10),24,false) { if(draft.length<259) draft+=key }
        }
        commands.forEachIndexed { i,name ->
            buttons+=button(name,x+65*i,158,63,i==3) {
                when(i) {
                    0 -> { upper=!upper; rebuildWidgets() }
                    1 -> if(draft.length<259) draft+=" "
                    2 -> draft=draft.dropLast(1)
                    3 -> { box.value=draft; onClose() }
                }
            }
        }
        setInitialFocus(buttons[index])
    }
    override fun keyPressed(event:KeyEvent):Boolean {
        val step=when(event.key()) {
            InputConstants.KEY_LEFT -> -1
            InputConstants.KEY_RIGHT -> 1
            InputConstants.KEY_UP -> -10
            InputConstants.KEY_DOWN -> 10
            else -> return super.keyPressed(event)
        }
        index=(index+step).coerceIn(0,buttons.lastIndex)
        focused=buttons[index]
        return true
    }
    override fun extractBackground(g:GuiGraphicsExtractor) {
        super.extractBackground(g)
        g.centeredText(font,font.plainSubstrByWidth(draft.takeLast(35),252),width/2,42,palette().text)
        val b=buttons.getOrNull(index) ?: return
        g.fill(b.x,b.y-2,b.x+b.width,b.y,palette().accent)
    }
}
