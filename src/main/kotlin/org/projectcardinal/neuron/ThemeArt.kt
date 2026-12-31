package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.resources.Identifier

/** Art is drawn at two logical pixels per GUI unit. The matching label crop keeps the skyline in view. */
object ThemeArt {
    private val skies=Theme.entries.associateWith {
        Identifier.fromNamespaceAndPath("neuron","textures/gui/"+it.name.lowercase()+".png")
    }
    fun panorama(g:GuiGraphicsExtractor,t:Theme,w:Int,h:Int) {
        val scale=maxOf(w/640f,h/360f)
        val x=((w*.72f-460*scale).coerceIn(minOf(w-640*scale,0f),0f))
        val y=(h-360*scale)*.42f
        g.pose().pushMatrix().translate(x,y).scale(scale)
        g.blit(GuiPipeline.TEXTURED,skies.getValue(t),0,0,0f,0f,640,360,640,360)
        g.pose().popMatrix()
    }

    fun draw(g:GuiGraphicsExtractor,t:Theme,x:Int,y:Int,w:Int,h:Int) {
        val sourceWidth=minOf(350,(325f*w/h).toInt())
        val sourceHeight=minOf(325,(sourceWidth*h/w.toFloat()).toInt())
        g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).scale(w.toFloat()/sourceWidth,h.toFloat()/sourceHeight)
        g.blit(GuiPipeline.TEXTURED,skies.getValue(t),0,0,450f-sourceWidth/2,
            maxOf(0f,159f-sourceHeight/2),sourceWidth,sourceHeight,640,360)
        g.pose().popMatrix()
    }

    /** Horizontal scrim with a clear window over the focal point. */
    fun shade(g:GuiGraphicsExtractor,w:Int,h:Int,ink:Int) {
        val steps = minOf(w, 384)
        for(i in 0 until steps) {
            val a=1-LinkFlight.smooth(.12,.66,i.toDouble()/steps)
            g.fill(i*w/steps,0,(i+1)*w/steps,h,Theme.alpha(ink,(a*205).toInt()))
        }
    }
}
