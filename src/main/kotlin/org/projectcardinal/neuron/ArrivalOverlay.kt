package org.projectcardinal.neuron

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FontDescription
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier
import org.projectcardinal.protocol.Banner
import kotlin.math.roundToInt

internal enum class Advice(val rgb:Int) {
    BELOW(0xff7369), MATCH(0xffdf56), ABOVE(0xffffff);
    companion object {
        fun forLevel(level:Int,expected:Int?)=when {
            expected==null || level>expected+5 -> null
            level<expected -> BELOW
            level==expected -> MATCH
            else -> ABOVE
        }
    }
}

/** Keep at most one waiting location. Preserve a short queue of operator messages separately. */
internal class ArrivalQueue {
    var item:Banner?=null
        private set
    var age=0
        private set
    var gate=0
        private set
    val duration get()=if(item?.kind=="announcement") 95+(item?.title?.length?:0)/2 else 82
    private val news=ArrayDeque<Banner>()
    private var location:Banner?=null
    private fun show(next:Banner?) { item=next; age=0 }
    fun offer(next:Banner) {
        if(next.kind=="gate") {
            gate=14
            location=null
            if(item?.kind!="announcement") show(null)
        } else if(item==next) return
        else if(item==null) show(next)
        else if(next.kind=="announcement") {
            if(next !in news) {
                if(news.size>=4) news.removeFirst()
                news.addLast(next)
            }
        } else if(item?.kind=="announcement" || (item?.kind=="floor" && next.kind=="area")) location=next
        else { location=null;show(next) }
    }
    fun tick() {
        if(gate>0) gate--
        if(item!=null && ++age>=duration) {
            show(location ?: news.removeFirstOrNull())
            location=null
        } else if(item==null && news.isNotEmpty()) show(news.removeFirst())
    }
}

object ArrivalOverlay {
    data class Message(val bytes:ByteArray):CustomPacketPayload { override fun type()=TYPE }
    val TYPE=CustomPacketPayload.Type<Message>(asset("banner"))
    private val face=FontDescription.Resource(Identifier.fromNamespaceAndPath("neuron","arrival"))
    private var queue=ArrivalQueue()
    private var lastRpgLevel:Int?=null
    fun level(value:Int) { lastRpgLevel=value }
    fun reset() { queue=ArrivalQueue();lastRpgLevel=null }
    fun notice(text:String) {
        if(text.isNotBlank()) queue.offer(Banner.announcement(text))
    }
    fun register() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE,StreamCodec.of(
            { b,p -> b.writeBytes(p.bytes) }, { b -> Message(Stage.read(b,Banner.MAX)) }))
        ClientPlayNetworking.registerGlobalReceiver(TYPE) { packet,ctx ->
            val mc=ctx.client()
            if(ctx.player()!==mc.player || !ScenePlayer.verified(mc.connection)) return@registerGlobalReceiver
            runCatching { Banner.read(readObject(packet.bytes,Banner.MAX)) }.onSuccess(queue::offer)
                .onFailure { Stage.rejectedPacket() }
        }
    }
    fun tick(mc:Minecraft) {
        if(!mc.isPaused && !Stage.filming && !Stage.installing && !StatusOverlay.danger && mc.gui.screen()==null)
            queue.tick()
    }
    private fun smooth(x:Float)=x.coerceIn(0f,1f).let { it*it*(3-2*it) }

    fun draw(g:GuiGraphicsExtractor,level:Int) {
        val mc=Minecraft.getInstance()
        val w=g.guiWidth()
        val h=g.guiHeight()
        val reduced=Stage.reduced(mc)
        val partial=mc.deltaTracker.getGameTimeDeltaPartialTick(false)
        if(queue.gate>0 && !reduced) {
            val opacity=(154*smooth((queue.gate-partial)/14f)*mc.options.screenEffectScale().get()).toInt()
            g.fill(0,0,w,h,(opacity shl 24) or 0x0a1723)
        }
        val item=queue.item?:return
        val enter=smooth((queue.age+partial)/11f)
        val fade=enter*smooth((queue.duration-queue.age-partial)/16f)
        if(fade<0.04f) return
        fun ink(rgb:Int,a:Int=255)=((fade*a).roundToInt() shl 24) or rgb
        val f=mc.font
        val center=w/2
        val y=maxOf(44,h/5)+(if(item.kind=="area") 0 else 10)+(if(reduced) 0 else ((1-enter)*5f).roundToInt())
        val caption=when(item.kind) {
            "floor" -> "F L O O R   "+item.floor
            "announcement" -> "A N N O U N C E M E N T"
            else -> ""
        }
        val title=Component.literal(item.title).withStyle { it.withFont(face) }
        val maxWidth=(w*.76f).toInt()
        val scale=minOf(if(item.kind=="announcement") 1.45f else 1.95f,
            maxWidth.toFloat()/f.width(title).coerceAtLeast(1)).coerceAtLeast(1f)
        val lines=f.split(title,(maxWidth/scale).toInt()+1)
        val bottom=y+(scale*(13*lines.size-2)).roundToInt()
        val advice=Advice.forLevel(lastRpgLevel ?: level,item.recommended)
        val low=bottom+if(advice!=null) 20 else 8
        // A soft band behind the lettering keeps bright skies from washing out the title.
        val shade=ink(0x081523,117)
        g.fillGradient(0,y-30,w,y,0x00081523,shade)
        g.fill(0,y,w,low,shade)
        g.fillGradient(0,low,w,low+21,shade,0x00081523)
        if(caption.isNotEmpty()) g.centeredText(f,caption,center,y-16,ink(0xffe6ad))
        g.pose().pushMatrix().translate(center.toFloat(),y.toFloat()).scale(scale)
        for((i,line) in lines.withIndex()) {
            val left=-f.width(line)/2
            g.text(f,line,left,13*i+1,ink(0x07101d,155),false)
            g.text(f,line,left,13*i,ink(0xfffcf1),false)
        }
        g.pose().popMatrix()
        val span=(minOf(w*.28f,103f)*(if(reduced) 1f else enter)).roundToInt()
        for(dir in listOf(-1,1)) {
            for(i in 0..7) {
                val a=6+span*i/8
                val b=6+span*(i+1)/8
                val x=if(dir<0) center-b else center+a
                g.fill(x,bottom,x+b-a,bottom+1,ink(0xffe7af,210-i*27))
            }
        }
        for(i in -3..3) {
            val dx=if(i==0) 3 else if(kotlin.math.abs(i)==1) 1 else 0
            g.fill(center-dx,bottom+i,center+dx+1,bottom+i+1,ink(0xffefc8))
        }
        if(advice!=null) g.centeredText(f,"Recommended Lv. "+item.recommended,center,bottom+8,ink(advice.rgb))
    }
}
