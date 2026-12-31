package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.resources.Identifier
import org.joml.Matrix3x2f
import kotlin.math.*

/** A 96 x 110 shell. Artwork, back plate and connector share the same turning axis. */
object Cartridge {
    private val shadow=Identifier.fromNamespaceAndPath("neuron","textures/gui/halo.png")
    private val covers=listOf(Theme.NEURON,Theme.SUNSET,Theme.ORCHID,Theme.NEON_GREEN,Theme.MONOCHROME)
    private val letters=arrayOf(
        "######.. .######. .######.",
        "#######. ######## ########",
        "##...##. ##...... ##....##",
        "##...##. ##...... ##....##",
        "#######. ##...... ##....##",
        "######.. ##...... ##....##",
        "##...... ######## ########",
        "##...... .######. .######."
    )

    fun draw(g:GuiGraphicsExtractor,x:Float,y:Float,scale:Float,yaw:Double,index:Int,
             focus:Float,artwork:Identifier?=null) {
        val blank=index<0
        val t=if(blank) ThemePreference.theme() else covers[index%covers.size]
        val c=cos(yaw).toFloat()
        val s=sin(yaw).toFloat()
        val face=if(c<0) -1 else 1
        val side=if(s>0) -1 else 1
        val tilt=.26f
        val down=sqrt(1-tilt*tilt)
        g.pose().pushMatrix().translate(x,y).scale(scale)
        g.blit(GuiPipeline.TEXTURED,shadow,-91,46,0f,0f,182,35,182,35,0xcc000000.toInt())
        if(abs(s)>.001f) {
            g.pose().pushMatrix().mul(Matrix3x2f(-side*s,-side*c*tilt,0f,down,48*side*c,-48*side*s*tilt))
                .translate(-7f,-55f)
            g.fill(0,0,14,110,0xff38434d.toInt())
            g.fill(1,1,13,109,0xff242b34.toInt())
            g.fill(6,0,8,110,0xff0b0f16.toInt())
            for(i in 0..6) {
                g.fill(0,5+i*3,14,7+i*3,0xff12171f.toInt())
                g.fill(0,7+i*3,14,8+i*3,0xff495360.toInt())
            }
            g.fill(2,92,12,104,0xff141a22.toInt())
            g.pose().popMatrix()
        }
        g.pose().pushMatrix().mul(Matrix3x2f(c,-s*tilt,s,c*tilt,0f,-55*down)).translate(-48f,-7f)
        g.fill(0,0,96,14,0xff67717b.toInt())
        g.fill(0,6,96,8,0xff1b222d.toInt())
        g.fill(16,2,80,12,0xff313844.toInt())
        g.fill(17,3,79,11,0xff171d26.toInt())
        g.fill(23,5,73,9,t.accent)
        g.pose().popMatrix()
        if(abs(c)>.001f) {
            g.pose().pushMatrix().mul(Matrix3x2f(face*c,-face*s*tilt,0f,down,7*face*s,7*face*c*tilt))
                .translate(-48f,-55f)
            shell(g,t,blank,face<0,artwork)
            g.fill(0,0,96,110,Theme.alpha(0x080e19,(110*(1-focus)+66*(1-abs(c))).toInt()))
            g.pose().popMatrix()
        }
        g.pose().popMatrix()
    }

    private fun shell(g:GuiGraphicsExtractor,t:Theme,blank:Boolean,reverse:Boolean,artwork:Identifier?) {
        val ink=0xff0a0e15.toInt()
        val light=0xff88909a.toInt()
        val plastic=0xff38424f.toInt()
        val paper=0xfff5efda.toInt()
        g.fill(0,0,96,110,ink)
        g.fill(0,0,95,108,light)
        g.fillGradient(1,1,95,108,0xff525e6b.toInt(),0xff242c38.toInt())
        g.fill(3,3,93,106,plastic)
        for(x in listOf(2,73)) for(y in 5..17 step 4) {
            g.fill(x,y, x+21,y+3,ink)
            g.fill(x,y+2,x+21,y+3,0xff67707b.toInt())
        }
        // Recessed index tab and a moulded insertion arrow.
        g.fill(25,3,71,20,0xff28313c.toInt())
        for(i in 0..4) g.fill(41+i,8+i,55-i,9+i,if(blank) light else t.accent)
        g.fill(5,22,91,94,0xff606976.toInt())
        g.fill(5,21,91,93,ink)
        if(reverse) {
            g.fill(8,24,88,90,0xff262f3a.toInt())
            for(i in 0..5) g.fill(16,35+4*i,80-i%3*7,36+4*i,0xff646d78.toInt())
            g.fill(16,66,80,81,paper)
            for(i in 0..24) g.fill(19+i*2,68,20+i*2+i%4%2,79,ink)
        } else if(blank) {
            g.fill(8,24,88,90,0xff1d2732.toInt())
            ThemeArt.draw(g,t,8,24,80,66)
            g.fill(8,24,88,90,Theme.alpha(ink,151))
            g.fill(36,55,60,59,paper)
            g.fill(46,45,50,69,paper)
        } else {
            if(artwork==null) {
                ThemeArt.draw(g,t,8,24,80,66)
            } else {
                g.fill(8,24,88,90,ink)
                g.blit(GuiPipeline.TEXTURED,artwork,19,24,0f,0f,58,58,58,58)
            }
            g.fillGradient(8,60,88,90,Theme.alpha(ink,0),Theme.alpha(ink,224))
            // Screen-printed initials with a narrow colour register.
            g.pose().pushMatrix().translate(13f,69f).scale(1.8f)
            letters.forEachIndexed { j,row ->
                row.forEachIndexed { i,p -> if(p=='#') g.fill(i,j,i+1,j+1,paper) }
            }
            g.pose().popMatrix()
            for(i in 0..2) g.fill(66+6*i,78,70+6*i,83,listOf(t.secondary,t.accent,paper)[i])
            g.fill(8,88,88,90,t.accent)
        }
        for(x in listOf(8,82)) {
            g.fill(x,98,x+6,104,ink)
            g.fill(x+1,99,x+5,103,light)
            g.fill(x+1,100,x+5,101,ink)
        }
        g.fill(21,98,75,110,ink)
        for(x in 24..70 step 5) {
            g.fill(x,101,x+3,109,0xffa7763d.toInt())
            g.fill(x,103,x+3,108,0xffefc67e.toInt())
        }
    }
}
