package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import org.projectcardinal.neuron.ThemePreference.Companion.theme

/** Store relative coordinates so a resized window keeps the layout on screen. */
class HudEditor(private val parent: Screen) : DeckScreen("HUD LAYOUT") {
    private var drag: String? = null
    private var selected="Vitals"
    private var gx:Int?=null
    private var gy:Int?=null
    private var rawX=0.0
    private var rawY=0.0
    private val boxes = linkedMapOf<String,Box>()
    private data class Box(val x:Int,val y:Int,val w:Int,val h:Int)

    override fun init() {
        val o=PlayOptions
        button(o.presets[o.preset],width/2-148,height-30,64,false) { o.switch((o.preset+1)%3); rebuildWidgets() }
        button("Reset",width/2-80,height-30,48,false) {
            PlayOptions.layout.clear()
            PlayOptions.hidden.clear()
            o.scale=100
            o.parts.forEach { o.sizes[it]=100 }
            rebuildWidgets()
        }
        button(selected+" "+(o.factor(selected)*100).toInt()+"%",width/2-28,height-30,102,false) {
            if(selected=="Vitals") o.scale=if(o.scale>=125)75 else o.scale+25
            else o.sizes[selected]=if (o.sizes.getValue(selected)>=150)75 else o.sizes.getValue(selected)+25
            rebuildWidgets()
        }
        button("Done",width/2+78,height-30,70,true,this::onClose)
    }
    override fun onClose() { minecraft.gui.setScreen(parent) }
    override fun removed() { PlayOptions.save() }
    override fun isPauseScreen() = false

    override fun extractBackground(g: GuiGraphicsExtractor) {
        super.extractBackground(g)
        val c=theme()
        g.centeredText(font,"Drag to align   /   Right-click to hide   /   Click to size",width/2,34,c.muted)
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
            val label=when(name) {
                "Vitals" -> "Lv 63    Aveline    1280 / 1460"
                "Objective" -> "Defend the eastern causeway"
                "Skills" -> "Ward 14s     Haste 08s     Slow 02s"
                "Clock" -> if (PlayOptions.dualClock) "Aincrad 12:30   Local 09:14" else "12:30"
                else -> "Cinder Drake"
            }
            val title=if(hidden) "$name off" else label
            g.pose().pushMatrix().translate(box.x+box.w/2f,box.y+box.h/2f).scale(minOf(PlayOptions.factor(name),(box.w-6f)/font.width(title)))
            g.centeredText(font,title,0,-4,if(hidden)c.muted else c.text)
            g.pose().popMatrix()
            if(name=="Vitals" && !hidden) {
                val s=PlayOptions.factor(name)
                g.enableScissor(0,46,width,height-34)
                g.pose().pushMatrix().translate(box.x.toFloat(),box.y+box.h.toFloat()).scale(s)
                for(i in 0..6) {
                    surface(g,0,17*i,115,15,Theme.alpha(c.panel,175))
                    g.text(font,"Ally ${i+1}",4,17*i+3,c.text,false)
                    g.fill(52,17*i+5,111-i*7,17*i+10,c.accent)
                }
                g.pose().popMatrix()
                g.disableScissor()
            }
        }
        gx?.let { g.fill(it,46,it+1,height-34,c.light) }
        gy?.let { g.fill(0,it,width,it+1,c.light) }
    }

    override fun mouseClicked(event: MouseButtonEvent, twice: Boolean): Boolean {
        val x=event.x().toInt()
        val y=event.y().toInt()
        val item=boxes.entries.lastOrNull { (_,b) -> x in b.x until b.x+b.w && y in b.y until b.y+b.h }
            ?: return super.mouseClicked(event,twice)
        selected=item.key
        rawX=item.value.x.toDouble()
        rawY=item.value.y.toDouble()
        if (event.isLeftMouse()) {
            drag=item.key
        } else if (event.isRightMouse() && !PlayOptions.hidden.add(item.key)) PlayOptions.hidden.remove(item.key)
        return true
    }

    override fun mouseDragged(event: MouseButtonEvent, deltaX: Double, deltaY: Double): Boolean {
        val name=drag ?: return super.mouseDragged(event,deltaX,deltaY)
        val b=boxes.getValue(name)
        fun fraction(pos:Double,range:Int)=(pos*1000/range.coerceAtLeast(1)).toInt().coerceIn(0,1000)
        val gain=if (Play.precisionHeld()) .25 else 1.0
        rawX+=deltaX*gain
        rawY+=deltaY*gain
        val other=boxes.filterKeys { it!=name }.values
        val sx=InputMath.snap(rawX.toInt(),b.w,other.map { it.x to it.w })
        val sy=InputMath.snap(rawY.toInt(),b.h,other.map { it.y to it.h })
        gx=sx.second
        gy=sy.second
        PlayOptions.layout[name] = fraction(sx.first.toDouble(),width-b.w) to fraction(sy.first-46.0,height-80-b.h)
        return true
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        if(drag!=null) rebuildWidgets()
        gx=null
        gy=null
        drag=null
        return super.mouseReleased(event)
    }
}
