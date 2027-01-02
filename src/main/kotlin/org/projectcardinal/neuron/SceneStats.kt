package org.projectcardinal.neuron

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.world.entity.Display
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import org.projectcardinal.neuron.mixin.*
import kotlin.math.*

internal object SceneStats {
    private val mesh=linkedMapOf<String,ItemStack>()
    private val samples=ArrayDeque<String>()
    private var low=false
    private var resources:Any?=null
    private var tick=0
    private var brightness=-1
    private var flash=0
    private var drops=0
    private var revision=-1
    var wind=0.0;private set
    var covered=false;private set
    fun density(squared:Double)=if(squared<=256) 1.0 else (256/squared).coerceAtLeast(.05)
    fun interval(squared:Double)=when { squared>4096 -> 6; squared>1024 -> 3; else -> 1 }
    fun shadow(e:Display,scale:Float) {
        val access=e as DisplayAccess
        access.neuronRadius((scale*.24f).coerceIn(.125f,.65f))
        access.neuronStrength(.45f)
    }
    fun model(key:String):ItemStack? {
        val manager=Minecraft.getInstance().resourceManager
        if(manager!==resources) { mesh.clear(); resources=manager }
        return mesh[key] ?: run {
            if(manager.getResource(asset("items/$key.json")).isEmpty) return null
            if(mesh.size>=if(low) 12 else 128) mesh.remove(mesh.keys.first())
            ItemStack(Items.PAPER).apply { set(DataComponents.ITEM_MODEL,asset(key)); mesh[key]=this }
        }
    }
    fun lines()=listOf("Cache   ${mesh.size}   /   "+(if(low)"Reduced" else "Normal"),
        "Stage    Emitters    Sounds    Models") + samples.takeLast(6)
    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register { mc ->
            tick++
            if(tick%60==0) {
                val rt=Runtime.getRuntime()
                val headroom=rt.maxMemory()-rt.totalMemory()+rt.freeMemory()
                low=headroom<rt.maxMemory()/8
                if(low) { mesh.clear(); (mc.gui.screen() as? ServersScreen)?.releaseCover() }
            }
            MixDesk.step(mc)
            val p=mc.player
            if(p==null || !ScenePlayer.verified(mc.connection)) {
                wind=0.0; flash=0; drops=0; brightness=-1; covered=false; revision=-1
                if(mesh.isNotEmpty()) mesh.clear()
                return@register
            }
            val world=p.level()
            val at=BlockPos.containing(mc.gameRenderer.mainCamera().position())
            val reduced=Stage.reduced(mc)
            covered=!world.canSeeSky(at)
            val rain=when(Stage.env.str("weather")) {
                "rain"->true
                "clear","snow"->false
                else->world.isRainingAt(at)
            }
            wind=if(reduced) 0.0 else sin(tick*.071)*(if(rain) 1.0 else .29)
            drops=(drops+if(rain && !covered && !reduced) 2 else -1).coerceIn(0,32)
            val light=world.getMaxLocalRawBrightness(at)
            if(brightness>=0 && light-brightness>=6) flash=20*MixDesk.exposure
            brightness=light
            if(flash>0) flash--
            val id=Stage.data?.revision ?: 0
            if(id!=revision || tick%600==0) {
                revision=id
                if(samples.size==8) samples.removeFirst()
                val emitters=(mc.particleEngine as ParticleAccess).neuronEmitters().size
                val engine=(mc.soundManager as MixerAccess).neuronEngine()
                val sounds=(engine as ChannelAccess).neuronChannels().size
                samples.addLast("$id         $emitters          $sounds          ${ScenePlayer.count+Projections.count}")
            }
        }
        HudElementRegistry.addFirst(asset("lens")) { g ->
            val mc=Minecraft.getInstance()
            if(Stage.reduced(mc) || mc.player==null) return@addFirst
            val w=g.guiWidth()
            val h=g.guiHeight()
            if(flash>0 && MixDesk.exposure>0) {
                val t=(flash/(20f*MixDesk.exposure)).coerceIn(0f,1f)
                g.fill(0,0,w,h,Theme.alpha(0xfffbe9,(51*t*t).toInt()))
            }
            val storm=(mc.gui.screen() as? ReplayScreen)?.lighting==3
            if(storm) {
                g.fill(0,0,w,h,0x30203756)
                repeat(60) { i->
                    val x=(i*151)%w
                    val y=Math.floorMod(tick*6+i*89,h)
                    g.fill(x,y,x+1,y+5,0x4079b7de)
                }
            }
            if(MixDesk.rain>0 && drops>0) repeat(drops/2) { i->
                val x=if(i%2==0) 2+(i*17)%(w/9) else w-4-(i*17)%(w/9)
                val y=Math.floorMod(tick/3+i*47,h)
                g.fill(x,y,x+2,y+4,Theme.alpha(0x9cdbff,MixDesk.rain))
                g.fill(x,y,x+1,y+1,Theme.alpha(0xffffff,MixDesk.rain))
            }
        }
    }
}
