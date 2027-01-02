package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.network.chat.Component
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.util.concurrent.CompletableFuture
import javax.imageio.ImageIO

internal object SurveyMath {
    fun rotate(tile:Int,turn:Int):Int {
        val x=tile%25
        val y=tile/25
        return when(Math.floorMod(turn,4)) {
            1->y+25*(24-x)
            2->624-tile
            3->24-y+25*x
            else->tile
        }
    }

    fun label(i:Int)=('A'+i%25).toString()+(1+i/25)

    // Draw from permitted geography only. No world screenshot, chat or hidden metadata.
    fun postcard(chart:Chart, coordinates:Boolean, author:Boolean, pins:Boolean):BufferedImage {
        val image=BufferedImage(840,960,BufferedImage.TYPE_INT_RGB)
        val g=image.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.color=Color(0x091927)
            g.fillRect(0,0,840,960)
            g.color=Color(0xb2f8f8)
            g.font=Font("SansSerif",Font.BOLD,28)
            g.drawString("FLOOR ${chart.floor}    /    ${chart.scope.uppercase()}",45,65)
            g.font=Font("Monospaced",Font.PLAIN,20)
            g.drawString("${chart.cells.size*100/625}%    N ↑",660,65)
            fun x(i:Int)=45+i%25*30
            fun y(i:Int)=100+i/25*30
            for(i in 0..624) {
                g.color=Color(if(i in chart.cells) 0x145362 else 0x35404c)
                g.fillRect(x(i),y(i),29,29)
            }
            chart.marks.filter { pins || it.type!="pin" }.forEach {
                g.color=Color(when(it.type) {
                    "town"->0xff625e
                    "quest"->0x479bff
                    "labyrinth"->0xb2f8f8
                    "pin"->0x58e893
                    else->0xffcf49
                })
                g.fillOval(x(it.at)+6,y(it.at)+6,18,18)
            }
            g.color=Color(0xd6ffff)
            if(coordinates && chart.at>=0) {
                g.drawRect(x(chart.at),y(chart.at),28,28)
                g.drawString("Surveyor  /  "+label(chart.at),45,898)
            }
            if(author) chart.edition?.let { g.drawString("Edition by "+it.author,370,898) }
            g.font=Font("SansSerif",Font.PLAIN,14)
            g.drawString("P R O J E C T   C A R D I N A L      /      FIELD ATLAS",45,935)
        } finally { g.dispose() }
        return image
    }
}

internal class SurveyScreen(private val parent:AtlasScreen,private val chart:Chart,private val at:Int,
    private val open:(Int,String,Int)->Unit):DeckScreen("Survey index") {
    private val flags=BooleanArray(3)
    private var query=""
    private var nearby=false
    private var page=0
    private var result=""
    private var writing=false
    private lateinit var search:EditBox
    override fun onClose()=minecraft.gui.setScreen(parent)
    override fun isPauseScreen()=false
    override fun init() {
        val third=(width-24)/3
        search=addRenderableWidget(EditBox(font,12,36,third*2-4,18,Component.literal("Find a site")))
        search.value=query
        search.setHint(Component.literal("Search sites on opened charts"))
        search.setResponder { query=it; page=0; rebuildWidgets(); focused=search }
        button(if(nearby)"Near "+SurveyMath.label(at) else "All charts",12+third*2,35,third,nearby) {
            nearby=!nearby; page=0; rebuildWidgets()
        }
        val sites=FieldJournal.charts.values.flatMap { c ->
            c.marks.filter { mark -> mark.name.contains(query,true) && (!nearby ||
                (c==chart && kotlin.math.abs(mark.at%25-at%25)<=3 && kotlin.math.abs(mark.at/25-at/25)<=3)) }
                .map { c to it }
        }
        val count=((height-148)/22).coerceAtLeast(1)
        sites.drop(page*count).take(count).forEachIndexed { i,(c,m) ->
            val name="F${c.floor} / ${c.scope}   ${SurveyMath.label(m.at)}   ${m.type}   ${m.name}"
            listRow(name,12,62+i*22,width-24) {
                onClose()
                open(c.floor,c.scope,m.at)
            }
        }
        button("<",12,height-84,22,false) {page--;rebuildWidgets()}.active=page>0
        button(">",37,height-84,22,false) {page++;rebuildWidgets()}.active=sites.size>(page+1)*count
        listOf("Location","Author","Pins").forEachIndexed { i,label ->
            button(label+if(flags[i]) " visible" else " hidden",12+i*third,height-59,third-2,flags[i]) {
                flags[i]=!flags[i];rebuildWidgets()
            }
        }
        button("Back",12,height-30,third,false,::onClose)
        button("Export postcard PNG",14+third,height-30,2*third-2,true) {
            writing=true
            val path=minecraft.gameDirectory.toPath().resolve("screenshots").resolve("atlas-${System.currentTimeMillis()}.png")
            val mask=flags.clone()
            result="Exporting…"
            rebuildWidgets()
            CompletableFuture.runAsync {
                Files.createDirectories(path.parent)
                check(ImageIO.write(SurveyMath.postcard(chart,mask[0],mask[1],mask[2]),"png",path.toFile()))
            }.whenComplete { _,error -> minecraft.execute {
                result=if(error==null) "Saved  /  screenshots/${path.fileName}" else "Could not save PNG"
                writing=false
                if(minecraft.gui.screen()===this) rebuildWidgets()
            } }
        }.active=!writing && FloorPolicy.current.publishing
    }
    override fun extractRenderState(g:GuiGraphicsExtractor) {
        g.text(font,font.plainSubstrByWidth(result.ifBlank { "Page ${page+1}   /   Export floor ${chart.floor}" },width-78),68,height-78,palette().muted,false)
        super.extractRenderState(g)
    }
}
