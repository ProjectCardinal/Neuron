package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component

internal class FieldPalette(private val parent:FieldMenu) : DeckScreen("Search and pin") {
    data class Shortcut(val key:String,val title:String,val open:()->Unit)
    companion object {
        fun actions(parent:FieldMenu)=buildList {
            val gui=net.minecraft.client.Minecraft.getInstance().gui
            fun addScreen(key:String,label:String,screen:()->Screen) {
                add(Shortcut(key,label) { gui.setScreen(screen()) })
            }
            addScreen("hud","HUD layout editor") { HudEditor(parent) }
            addScreen("play","Controller and play preferences") { PlaySettings(parent) }
            addScreen("sound","Sound settings") { InputPanel(parent,PlayerRig.Target.EAR) }
            addScreen("mouse","Mouse settings") { InputPanel(parent,PlayerRig.Target.ARM) }
            addScreen("keys","Keyboard controls") { ControlsPanel(parent) }
            addScreen("access","Accessibility") { AccessibilityPanel(parent) }
            addScreen("journal","Journal and gear") { JournalScreen(parent) }
            addScreen("system","System") { SystemPanel("system",parent) }
            addScreen("status","Effects and durations") { SystemPanel("status",parent) }
            add(Shortcut("video","Display settings") { openVideo(parent) })
            if (Atlas.available()) addScreen("atlas","Atlas maps") { AtlasScreen(parent) }
            if(Stage.mastery!=null) addScreen("skills","Skill map") { SkillMap(parent) }
            Stage.data?.panels?.forEach { panel ->
                val id=panel.id("id")
                addScreen("panel.$id",panel.str("title")) { SystemPanel(id,parent) }
            }
            PlayOptions.presets.forEachIndexed { i,title ->
                add(Shortcut("preset$i","HUD preset   $title") { PlayOptions.switch(i); gui.setScreen(parent) })
            }
            fun toggle(key:String,title:String,state:Boolean,change:()->Unit) {
                add(Shortcut(key,title+if(state)"   On" else "   Off") {
                    change()
                    PlayOptions.save()
                    gui.setScreen(parent)
                })
            }
            toggle("clock","Show local clock",PlayOptions.dualClock) { PlayOptions.dualClock=!PlayOptions.dualClock }
            toggle("collapse","Close menus on damage",PlayOptions.collapse) { PlayOptions.collapse=!PlayOptions.collapse }
            toggle("counts","Show burst counts",PlayOptions.counts) { PlayOptions.counts=!PlayOptions.counts }
        }
    }
    private var query=""
    private var page=0
    private var filtered=emptyList<Shortcut>()
    private var limit=1
    override fun isPauseScreen()=false
    override fun tick() {
        if(minecraft.player?.isAlive!=true || !ScenePlayer.verified(minecraft.connection) || Stage.filming)
            minecraft.gui.setScreen(null)
    }
    override fun onClose() { minecraft.gui.setScreen(parent) }
    override fun init() {
        val x=width/2-140
        val box=addRenderableWidget(EditBox(font,x,34,280,18,Component.literal("Search actions")))
        box.value=query
        box.setHint(Component.literal("Search settings, maps or panels"))
        box.setResponder { query=it; page=0; rebuildWidgets() }
        setInitialFocus(box)
        focused=box
        limit=((height-97)/23).coerceAtLeast(1)
        filtered=actions(parent).filter { it.title.contains(query.trim(),true) }
        filtered.drop(page*limit).take(limit).forEachIndexed { i,a ->
            val y=57+i*23
            listRow(a.title,x,y,222,a.open)
            val pins=PlayOptions.pins
            button(if(a.key in pins)"Unpin" else "Pin",x+226,y,54,a.key in pins) {
                if(!pins.remove(a.key)) {
                    if(pins.size>=4) pins.removeAt(0)
                    pins.add(a.key)
                }
                PlayOptions.save()
                rebuildWidgets()
            }
        }
        button("<",x,height-33,54,false) { page--; rebuildWidgets() }.active=page>0
        button("Back",x+58,height-33,164,false,this::onClose)
        button(">",x+226,height-33,54,false) { page++; rebuildWidgets() }.active=(page+1)*limit<filtered.size
    }
    override fun keyPressed(event:KeyEvent):Boolean {
        if (event.key()==InputConstants.KEY_RETURN && focused is EditBox) {
            filtered.getOrNull(page*limit)?.open?.invoke()
            return true
        }
        return super.keyPressed(event)
    }
}
