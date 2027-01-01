package org.projectcardinal.neuron

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import kotlin.math.*

/** Chat remains in vanilla's draft and send path. Message text never determines the tab or a command. */
internal class InboxScreen(private val parent:Screen):DeckScreen("Inbox") {
    private val tabs=listOf("Public","Party","Guild","System","Saved")
    private var tab="Public"
    private val box get()=FieldJournal.inbox
    private var offset=0
    private var divider:Long?=null
    private var first=true
    private val rows get()=((height-119)/22).coerceAtLeast(1)
    private val rendered=mutableListOf<Inbox.Line<ItemStack>>()
    private val footer get()=height-28
    private var selection:Inbox.Line<ItemStack>?=null
    private var lastSeen=0L
    private val alias get()=FieldJournal.prefs["alias"].ifBlank { minecraft.gameProfile.name() }
    override fun isPauseScreen()=false
    override fun onClose()=minecraft.gui.setScreen(parent)
    private fun page(target:String,id:Long?=null) {
        tab=target
        divider=box.firstUnread(tab)
        val all=box.list(tab)
        val anchor=all.indexOfFirst { it.id==(id?:divider) }
        offset=if(anchor<0)maxOf(0,all.size-rows) else maxOf(0,anchor-1)
        selection=all.firstOrNull { it.id==id }
    }
    override fun tick() {
        if(minecraft.player?.isAlive!=true || Stage.filming || !ScenePlayer.verified(minecraft.connection)) minecraft.gui.setScreen(null)
        else if(box.list(tab).lastOrNull()?.id!=lastSeen.takeIf { it!=0L }) rebuildWidgets()
    }
    override fun init() {
        if(first) {first=false;page(tab)}
        val w=width-24
        val all=box.list(tab)
        lastSeen=all.lastOrNull()?.id?:0L
        offset=offset.coerceIn(0,maxOf(0,all.size-rows))
        tabs.forEachIndexed { i,label->
            val dot=if(label!=tab && box.firstUnread(label)!=null)" •" else ""
            button(label+dot,12+i*w/5,33,w/5-1,label==tab) { page(label);rebuildWidgets() }
        }
        rendered.clear()
        rendered.addAll(all.drop(offset).take(rows))
        rendered.forEachIndexed { i,line ->
            val y=58+i*22
            button(if(line.saved)"★" else "☆",12,y,22,line.saved) {
                line.saved=!line.saved
                if(tab=="Saved") selection=null
                rebuildWidgets()
            }
            listRow(line.text,38,y,w-48) {
                if(tab=="Saved") page(line.channel,line.id)
                else if(selection===line) minecraft.gui.setScreen(Reader(this,"Message",listOf(Component.literal(line.text))))
                else selection=line
                rebuildWidgets()
            }
        }
        rendered.lastOrNull()?.let { box.seen(tab,it.id) }
        val sel=selection
        button("<",12,footer-24,22,false) {offset-=rows;rebuildWidgets()}.active=offset>0
        button(">",37,footer-24,22,false) {offset+=rows;rebuildWidgets()}.active=offset+rows<all.size
        button("Reply",width-72,footer-24,60,false) {
            sel ?: return@button
            val to=sel.author.filter { it.isLetterOrDigit() || it=='_' }
            minecraft.gui.setScreen(ReviewedChat("@$to ",sel.text))
        }.active=sel?.author?.isNotBlank()==true
        button("Back",12,footer,w/4-2,false,::onClose)
        button("Location",12+w/4,footer,w/4-2,false) {
            val p=minecraft.player?:return@button
            val floor=Stage.root.str("floor").ifBlank { p.level().dimension().identifier().path }
            val pos=p.blockPosition()
            minecraft.gui.setScreen(ReviewedChat("Location  /  $floor  [${pos.x}, ${pos.y}, ${pos.z}]","Check before sharing in chat"))
        }
        button("Callouts",12+w/2,footer,w/4-2,false) { minecraft.gui.setScreen(PhraseWheel(this)) }
        button("Mentions",12+3*w/4,footer,w/4,false) { minecraft.gui.setScreen(AliasScreen(this,alias)) }
    }
    override fun extractRenderState(g:GuiGraphicsExtractor) {
        super.extractRenderState(g)
        val c=palette()
        rendered.forEachIndexed { i,line->
            val y=58+i*22
            if(divider==line.id) {
                g.fill(12,y-2,width-12,y,c.accent)
                g.text(font,"•",2,y-4,c.accent,false)
            }
            if(selection===line || JournalRules.mention(line.text,alias)) g.fill(36,y,38,y+20,c.accent)
            line.linked?.let {
                val px=width-29
                g.item(it,px,y+2)
                if(g.mouseX() in px until px+16 && g.mouseY() in y until y+20) g.setTooltipForNextFrame(font,it,g.mouseX(),g.mouseY())
            }
        }
        g.text(font,font.plainSubstrByWidth(selection?.text?:"Select a line twice to read it",width-142),64,footer-18,c.muted,false)
    }
}

private class ReviewedChat(text:String,private val context:String):ChatScreen(text,false) {
    override fun extractRenderState(g:GuiGraphicsExtractor) {
        super.extractRenderState(g)
        g.fill(2,height-31,width-2,height-18,0xe5091623.toInt())
        g.text(font,font.plainSubstrByWidth(context,width-12),6,height-29,ThemePreference.theme().accent,false)
    }
}

private class AliasScreen(val parent:Screen,val alias:String):DeckScreen("Mention name") {
    override fun onClose()=minecraft.gui.setScreen(parent)
    override fun init() {
        val input=addRenderableWidget(EditBox(font,width/2-100,60,200,20,Component.literal("Exact name")))
        input.setMaxLength(32)
        input.value=alias
        button("Cancel",width/2-100,90,98,false,::onClose)
        button("Save",width/2+2,90,98,true) { if(FieldJournal.prefs.put("alias",input.value.trim())) onClose() }
    }
}

private class PhraseWheel(private val parent:Screen):DeckScreen("Callouts") {
    private val defaults=listOf("On my way","Wait here","Need healing","Fall back","Ready","Gather here")
    private fun text(i:Int)=FieldJournal.prefs["phrase.$i"].ifBlank { defaults[i] }
    private var index=0
    private lateinit var input:EditBox
    override fun onClose()=minecraft.gui.setScreen(parent)
    override fun init() {
        for(i in defaults.indices) {
            val a=PI*i/3-PI/2
            val x=width/2+(cos(a)*110).roundToInt()-49
            val y=(height-32)/2+(sin(a)*(height-154)/2).roundToInt()-10
            button(text(i),x,y,98,i==index) { index=i;input.value=text(i);rebuildWidgets() }
        }
        input=addRenderableWidget(EditBox(font,14,height-56,width-28,18,Component.literal("Your phrase")))
        input.setMaxLength(100)
        input.value=text(index)
        button("Back",14,height-30,64,false,::onClose)
        button("Save",width-172,height-30,60,false) {
            if(valid() && FieldJournal.prefs.put("phrase.$index",input.value.trim())) rebuildWidgets()
        }
        button("Review in chat",width-108,height-30,94,true) {
            if(valid()) minecraft.gui.setScreen(ReviewedChat(input.value.trim(),"Callout  /  review before sending"))
        }
    }
    private fun valid()=input.value.isNotBlank() && !input.value.trimStart().startsWith("/")
}
