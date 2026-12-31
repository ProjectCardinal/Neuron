package org.projectcardinal.neuron

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.components.Button
import net.minecraft.network.chat.Component
import kotlin.math.*
import kotlin.random.Random

class InstallScreen:DeckScreen("CARTRIDGE") {
    override fun isPauseScreen()=false
    override fun shouldCloseOnEsc()=false
    override fun init() {
        button("Disconnect",width/2-54,height-34,108,false) { minecraft.disconnectWithSavingScreen() }
    }
    override fun extractRenderState(g:GuiGraphicsExtractor) {
        super.extractRenderState(g)
        val c=palette()
        val s=Stage.installation
        val x=width/2
        val y=height/2
        Cartridge.draw(g,x.toFloat(),y-32f,.62f,-.31,0,1f)
        g.centeredText(font,"Installing assets",x,y+24,c.text)
        g.fill(x-85,y+40,x+85,y+43,c.border)
        g.fill(x-85,y+40,x-85+170*s.loaded/maxOf(1,s.total),y+43,c.accent)
        g.centeredText(font,"Locked   /   "+s.loaded+" of "+s.total+" packs loaded",x,y+54,c.muted)
    }
}

/** Keep the original death transition and use the normal respawn request. */
class FractureScreen private constructor(private val canon:Boolean):DeckScreen("Link interrupted") {
    private var ticks=0
    private var retry:Button?=null
    override fun isPauseScreen()=false
    override fun shouldCloseOnEsc()=false
    override fun init() {
        val y=height/2+29
        if(!canon) retry=button("Respawn",width/2-98,y,94,true) {
            if(ticks>=20 && minecraft.player?.isDeadOrDying==true && !Stage.installation.canon) {
                retry?.active=false
                minecraft.player?.respawn()
            }
        }.also { it.active=ticks>=20 }
        button("Disconnect",width/2+if(canon) -49 else 4,y,if(canon) 98 else 94,false) { minecraft.disconnectWithSavingScreen() }
    }
    override fun tick() {
        if(++ticks==20) retry?.active=true
        if(minecraft.player?.isAlive==true) minecraft.gui.setScreen(null)
    }
    override fun extractBackground(g:GuiGraphicsExtractor) {
        g.fillGradient(0,0,width,height,0x93071725.toInt(),0xe5050b18.toInt())
        val rand=Random(907)
        val r=if(Stage.reduced(minecraft)) 1f else min(1f,(ticks+1)/10f)
        fun line(x:Float,y:Float,angle:Float,length:Float,color:Int) {
            g.pose().pushMatrix().translate(x,y).rotate(angle)
            g.fill(0,0,length.toInt(),1,color)
            g.pose().popMatrix()
        }
        for(i in 0..12) {
            var x=width*.24f
            var y=height*.31f
            val base=i*6.283f/13
            for(j in 0..10) {
                val a=base+(rand.nextFloat()-.5f)*.85f
                val len=(.05f+rand.nextFloat()*.09f)*max(width,height)
                val segment=(r*11-j).coerceIn(0f,1f)
                line(x,y,a,len*segment+1,if(j<2) 0xb9e3fbff.toInt() else 0x6aaceaff)
                line(x,y,a+.71f,len*.52f*segment,0x487acaee)
                x+=cos(a)*len; y+=sin(a)*len
            }
        }
        val x=width/2; val y=height/2
        g.fillGradient(x-114,y-39,x+114,y+60,0xd00b1522.toInt(),0xf209111d.toInt())
        g.fill(x-114,y-39,x+114,y-38,palette().accent)
        g.pose().pushMatrix().translate(x.toFloat(),y-21f).scale(1.7f)
        g.centeredText(font,"You fell",0,0,palette().text)
        g.pose().popMatrix()
        g.centeredText(font,if(canon) "Canon world   /   No respawn" else "Return to your respawn point",x,y+6,palette().muted)
    }
    companion object {
        @JvmStatic fun replace(original:Screen):Screen {
            val mc=Minecraft.getInstance()
            if(!ScenePlayer.verified(mc.connection)) return original
            if(mc.level?.levelData?.isHardcore==true && !Stage.installation.canon) return original
            return FractureScreen(Stage.installation.canon)
        }
    }
}
