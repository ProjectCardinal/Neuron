package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

/** Measure using the current Minecraft Font, including the active resource pack. */
internal class LoreBench(private val parent:Screen):DeckScreen("LORE WORKBENCH") {
    private var limit=150
    private var draft="A weathered blade|Forged along the eastern rim."
    override fun init() {
        val left=width/2-138
        val input=EditBox(font,left,55,276,20,Component.literal("Item description"))
        input.setMaxLength(512)
        input.setValue(draft)
        input.setResponder { draft=it }
        addRenderableWidget(input)
        button("Width    $limit px",left,height-35,118,false) { limit=if(limit>=240)80 else limit+10; rebuildWidgets() }
        button("Back",left+196,height-35,80,true,::onClose)
    }
    override fun extractRenderState(g:GuiGraphicsExtractor) {
        val left=width/2-138
        val c=palette()
        g.text(font,"Separate lines with |",left,40,c.muted,false)
        g.fill(left+limit,85,left+limit+1,height-58,c.border)
        val lines=draft.split('|')
        val n=lines.count { font.width(it)>limit }
        lines.take(((height-145)/13).coerceAtLeast(1)).forEachIndexed { i,line ->
            val size=font.width(line)
            val ink=if(size>limit) ERROR else c.text
            g.text(font,font.plainSubstrByWidth(line,242),left,90+i*13,ink,false)
            g.text(font,"$size",left+249,90+i*13,ink,false)
        }
        g.text(font,"$n of ${lines.size} lines over budget",left,height-51,if(n>0)ERROR else c.accent,false)
        super.extractRenderState(g)
    }
}
