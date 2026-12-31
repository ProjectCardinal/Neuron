package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import org.projectcardinal.neuron.ThemePreference.Companion.theme

/** Store relative coordinates so a resized window keeps the layout on screen. */
class HudEditor(private val parent: Screen) : DeckScreen("HUD LAYOUT") {
    private var drag: String? = null
    private var dx = 0
    private var dy = 0
    private val boxes = linkedMapOf<String,Box>()
    private data class Box(val x:Int,val y:Int,val w:Int,val h:Int)

    override fun init() {
        button("Reset",width/2-126,height-30,80,false) {
            PlayOptions.layout.clear()
            PlayOptions.hidden.clear()
        }
        button("Size "+PlayOptions.scale+"%",width/2-40,height-30,80,false) {
            PlayOptions.scale = if (PlayOptions.scale>=125) 75 else PlayOptions.scale+25
            rebuildWidgets()
        }
        button("Done",width/2+46,height-30,80,true,this::onClose)
    }
    override fun onClose() { minecraft.gui.setScreen(parent) }
    override fun removed() { PlayOptions.save() }
    override fun isPauseScreen() = false

    override fun extractBackground(g: GuiGraphicsExtractor) {
        super.extractBackground(g)
        val c=theme()
        g.centeredText(font,"Drag to move    /    Right-click to hide",width/2,34,c.muted)
        boxes.clear()
        for (name in PlayOptions.parts) {
            val b=PlayOptions.box(name,width,height-80)
            val y = if (name in PlayOptions.layout) b[1]+46 else when(name) {
                "Target" -> height-95
                "Skills" -> height-59
                "Clock" -> height-78
                else -> b[1]+46
            }
            val box=Box(b[0],y,b[2],b[3])
            boxes[name]=box
            val hidden=name in PlayOptions.hidden
            surface(g,box.x,box.y,box.w,box.h,if(hidden) c.top else c.panel)
            g.fill(box.x,box.y,box.x+2,box.y+box.h,if(hidden) c.border else c.accent)
            g.centeredText(font,name + if(hidden) "  /  Off" else "",box.x+box.w/2,box.y+box.h/2-4,if(hidden)c.muted else c.text)
        }
    }

    override fun mouseClicked(event: MouseButtonEvent, twice: Boolean): Boolean {
        val x=event.x().toInt()
        val y=event.y().toInt()
        val item=boxes.entries.lastOrNull { (_,b) -> x in b.x until b.x+b.w && y in b.y until b.y+b.h }
            ?: return super.mouseClicked(event,twice)
        if (event.isLeftMouse()) {
            dx=x-item.value.x
            dy=y-item.value.y
            drag=item.key
        } else if (event.isRightMouse() && !PlayOptions.hidden.add(item.key)) PlayOptions.hidden.remove(item.key)
        return true
    }

    override fun mouseDragged(event: MouseButtonEvent, deltaX: Double, deltaY: Double): Boolean {
        val name=drag ?: return super.mouseDragged(event,deltaX,deltaY)
        val b=boxes.getValue(name)
        fun fraction(pos:Double,range:Int)=(pos*1000/range.coerceAtLeast(1)).toInt().coerceIn(0,1000)
        PlayOptions.layout[name] = fraction(event.x()-dx,width-b.w) to fraction(event.y()-dy-46,height-80-b.h)
        return true
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        drag=null
        return super.mouseReleased(event)
    }
}
