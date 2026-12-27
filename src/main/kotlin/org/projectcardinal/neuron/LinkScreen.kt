package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component
import org.projectcardinal.neuron.ThemePreference.Companion.theme

class LinkScreen : Screen(Component.literal("Neuron")) {
    private var start = 0L

    protected override fun init() {
        if (minecraft.options.screenEffectScale().get() == 0.0) linked = true
        if (!linked || ThemePreference.CLIENT.needsChoice()) return
        addRenderableWidget(action(menuY,"Cartridges") { minecraft.gui.setScreen(ServersScreen()) })
            .active=minecraft.allowsMultiplayer()
        addRenderableWidget(action(menuY+27,"Settings") { minecraft.gui.setScreen(SettingsScreen(this)) })
    }

    private val margin get()=(width*.09f).toInt()
    private val span get()=minOf((width*.37f).toInt(),(height*.63f).toInt(),210)
    private val menuY get()=height/2+7

    private fun action(y:Int,label:String,press:Button.OnPress):Button =
        object:Button(margin,y,span,23,Component.literal(label),press,{ it.get() }) {
            override fun extractContents(g:GuiGraphicsExtractor) {
                val c=theme()
                val hot=active && (isHovered || (isFocused && minecraft.lastInputType.isKeyboard))
                val primary=active && label=="Cartridges"
                val fill=when {
                    primary -> if(hot) c.light else c.accent
                    hot -> c.hover
                    else -> Theme.alpha(c.panel,229)
                }
                val ink=when {
                    !active -> c.muted
                    primary -> c.top
                    hot -> c.light
                    else -> c.text
                }
                DeckScreen.surface(g,x,y,span,23,fill)
                g.text(font,label,x+11,y+8,ink,false)
                DeckScreen.arrow(g,x+span-if(hot) 9 else 12,y+11,true,ink)
            }
        }

    override fun shouldCloseOnEsc(): Boolean = false

    override fun keyPressed(event: KeyEvent): Boolean {
        if (!linked && (event.isEscape() || event.isSelection() || event.isConfirmation())) {
            finish()
            return true
        }
        return super.keyPressed(event)
    }

    private fun finish() {
        linked = true
        if (ThemePreference.CLIENT.needsChoice()) {
            minecraft.gui.setScreen(ThemeScreen(null))
        } else {
            rebuildWidgets()
        }
    }

    override fun tick() {
        if (minecraft.gui.overlay() != null) return
        if (linked) {
            if (ThemePreference.CLIENT.needsChoice()) minecraft.gui.setScreen(ThemeScreen(null))
            return
        }
        if (start == 0L) start = System.nanoTime()
        if (elapsed() >= LinkFlight.DURATION) finish()
    }

    private fun elapsed(): Double {
        if (linked) return LinkFlight.DURATION
        return (if (start == 0L) 0.0 else (System.nanoTime() - start) / 1_000_000_000.0)
    }

    override fun extractBackground(g:GuiGraphicsExtractor) {
        val c=theme()
        g.fill(0,0,width,height,c.top)
        if(linked || elapsed()>=LinkFlight.COMPASS_START) {
            ThemeArt.panorama(g,c,width,height)
            ThemeArt.shade(g,width,height,c.top)
            g.fillGradient(0,height*3/4,width,height,Theme.alpha(c.top,0),Theme.alpha(c.top,162))
        }
    }

    override fun extractRenderState(g:GuiGraphicsExtractor) {
        val c=theme()
        if(!linked) {
            val time=elapsed()
            if(time<LinkFlight.COMPASS_START) {
                LinkFlight.draw(g,font,width,height,time)
                g.centeredText(font,"Space to skip",width/2,height-21,c.muted)
                return
            }
            val veil=1-LinkFlight.smooth(LinkFlight.COMPASS_START,LinkFlight.DURATION,time)
            g.fill(0,0,width,height,Theme.alpha(c.top,(255*veil).toInt()))
            if(veil>.55) return
        }
        val y=menuY-21-span/5
        g.pose().pushMatrix().translate(margin.toFloat(),(y-15).toFloat()).scale(.8f)
        g.text(font,"PROJECT CARDINAL",0,0,c.accent,false)
        g.pose().popMatrix()
        wordmark(g,margin,y,span,c.text)
        if(!minecraft.allowsMultiplayer()) g.text(font,"Multiplayer unavailable",margin,menuY+58,c.text,false)
        g.pose().pushMatrix().translate(margin.toFloat(),height-20f).scale(.8f)
        g.text(font,"Minecraft 26.4",0,0,c.muted,false)
        g.pose().popMatrix()
        super.extractRenderState(g)
    }

    private fun wordmark(g:GuiGraphicsExtractor,x:Int,y:Int,w:Int,color:Int) {
        g.pose().pushMatrix().translate(x.toFloat(),y.toFloat()).scale(w/64f)
        for((row,pixels) in logo.withIndex()) {
            var start=pixels.indexOf('#')
            while(start>=0) {
                val end=pixels.indexOf('.',start).let { if(it<0) pixels.length else it }
                g.fill(start,row,end,row+1,color)
                start=pixels.indexOf('#',end)
            }
        }
        g.pose().popMatrix()
    }

    companion object {
        private var linked=false
        private val logo=arrayOf(
            "###....##..#########..##.....##..########....#######...###....##",
            "###....##..#########..##.....##..########....#######...###....##",
            "####...##..##.........##.....##..##.....##..##.....##..####...##",
            "#####..##..##.........##.....##..##.....##..##.....##..#####..##",
            "##.###.##..#######....##.....##..########...##.....##..##.###.##",
            "##.###.##..#######....##.....##..########...##.....##..##.###.##",
            "##..#####..##.........##.....##..##..###....##.....##..##..#####",
            "##...####..##.........##.....##..##...###...##.....##..##...####",
            "##....###..#########...#######...##....###...#######...##....###",
            "##....###..#########...#######...##....###...#######...##....###"
        )
    }
}
