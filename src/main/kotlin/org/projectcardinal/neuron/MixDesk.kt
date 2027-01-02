package org.projectcardinal.neuron

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.resources.sounds.*
import net.minecraft.resources.Identifier
import net.minecraft.sounds.*
import net.minecraft.util.RandomSource
import net.minecraft.world.phys.*
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.block.Blocks
import java.nio.file.Files
import java.util.Properties
import kotlin.math.*

internal class BurstGate {
    private val heard=linkedMapOf<String,Long>()
    @Synchronized fun duplicate(name:String,now:Long):Boolean {
        val previous=heard[name]
        if(previous!=null && now-previous in 0 until 46000000L) return true
        heard.remove(name)
        heard[name]=now
        if(heard.size>256) heard.remove(heard.keys.first())
        return false
    }
}

object MixDesk {
    private val prefs=Properties()
    private val file get()=DeckScreen.FILE.resolveSibling("neuron-effects.properties")
    var night=false
    @Volatile @JvmField var mono=false
    var layers=true
    var muffle=true
    var limiter=true
    var rain=25
    var exposure=1
    var reflections=1
    private val gate=BurstGate()
    fun load() {
        if(!Files.isRegularFile(file)) return
        runCatching { Files.newInputStream(file).use { prefs.load(it) } }.onFailure { return }
        night=prefs["night"]=="true"; mono=prefs["mono"]=="true"
        layers=prefs["layers"]!="false"; muffle=prefs["muffle"]!="false"; limiter=prefs["limiter"]!="false"
        rain=prefs.getProperty("rain")?.toIntOrNull()?.coerceIn(0,100) ?: 25
        exposure=prefs.getProperty("exposure")?.toIntOrNull()?.coerceIn(0,3) ?: 1
        reflections=prefs.getProperty("reflections")?.toIntOrNull()?.coerceIn(0,2) ?: 1
    }
    fun save():Boolean = runCatching {
        mapOf("night" to night,"mono" to mono,"muffle" to muffle,"layers" to layers,
            "limiter" to limiter,"rain" to rain,"exposure" to exposure,"reflections" to reflections).forEach { (k,v)-> prefs[k]=v.toString() }
        Files.newOutputStream(file).use { prefs.store(it,null) }
    }.isSuccess
    internal fun compress(input:Float) = .68f*sqrt(input.coerceIn(0f,1f))
    @JvmStatic fun gain(v:Float) = if(night) compress(v) else v
    @JvmStatic fun suppress(s:SoundInstance):Boolean {
        if(!limiter || s.isLooping || s.isRelative || s.source==SoundSource.MUSIC || s.source==SoundSource.VOICE) return false
        return gate.duplicate("${s.identifier}/${floor(s.x/2)}/${floor(s.y/2)}/${floor(s.z/2)}",System.nanoTime())
    }
    @JvmStatic fun wall(s:SoundInstance):Float {
        if(!muffle || s.isRelative || s.source!=SoundSource.AMBIENT) return 1f
        val mc=Minecraft.getInstance()
        val p=mc.player ?: return 1f
        if(!mc.isSameThread || p.distanceToSqr(s.x,s.y,s.z)>32*32) return 1f
        val hit=p.level().clip(ClipContext(p.eyePosition,Vec3(s.x,s.y,s.z),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p))
        return if(hit.type==HitResult.Type.BLOCK) .35f else 1f
    }
    val samples=listOf("Select" to "ui.button.click","Ready" to "entity.experience_orb.pickup",
        "Strike" to "entity.player.attack.strong","Guard" to "item.shield.block","Arrow" to "entity.arrow.hit_player")
    fun sample(id:String,volume:Float,at:Vec3?=null) {
        val mc=Minecraft.getInstance()
        val sound=SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("minecraft",id))
        mc.soundManager.play(if(at==null) SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(sound),1f,volume)
            else SimpleSoundInstance(sound,SoundSource.PLAYERS,volume,1f,RandomSource.create(),at.x,at.y,at.z))
    }
    private var last:Vec3?=null
    private var walk=0.0
    fun step(mc:Minecraft) {
        val p=mc.player
        val before=last
        last=p?.position()
        if(!layers || p==null || before==null || !p.onGround() || p.isSilent || p.isPassenger || p.isCrouching) return
        val dx=before.distanceTo(p.position())
        if(dx>1.2) return
        walk+=dx
        if(walk<1.35) return
        walk=0.0
        val block=p.level().getBlockState(p.blockPosition().below()).block
        val id=when {
            block==Blocks.ICE || block==Blocks.PACKED_ICE || block==Blocks.BLUE_ICE -> "block.glass.step"
            p.isInWater || p.level().isRainingAt(p.blockPosition()) -> "entity.player.splash"
            block==Blocks.SAND || block==Blocks.GRAVEL || block==Blocks.DIRT || block==Blocks.RED_SAND -> "block.sand.step"
            else -> return
        }
        sample(id,.14f,p.position())
    }
}

internal class EffectsScreen(val owner:Screen):DeckScreen("SOUND & ATMOSPHERE") {
    private var tab=0
    private var note=""
    private var side=1
    override fun init() {
        val x=width/2-137
        val desk=MixDesk
        listOf("Mix","Samples","World","Session").forEachIndexed { i,title ->
            button(title,x+69*i,34,66,tab==i){ tab=i; note=""; rebuildWidgets() }
        }
        fun choice(i:Int,title:String,f:()->Unit) {
            listRow(title,x,59+i*21,273) {
                f()
                if(!desk.save()) note="Could not save settings"
                rebuildWidgets()
            }
        }
        fun flag(on:Boolean)=if(on)"On" else "Off"
        when(tab) {
            0-> {
                choice(0,"Night listening    "+flag(desk.night)){desk.night=!desk.night}
                choice(1,"Mono output    "+flag(desk.mono)) {
                    desk.mono=!desk.mono
                    // Static OpenAL buffers are shared. Flush once per explicit change.
                    minecraft.soundManager.reload()
                    note="Sound reloaded"
                }
                choice(2,"Material steps    "+flag(desk.layers)){desk.layers=!desk.layers}
                choice(3,"Wall occlusion    "+flag(desk.muffle)){desk.muffle=!desk.muffle}
                choice(4,"Limit repeated sounds    "+flag(desk.limiter)){desk.limiter=!desk.limiter}
                choice(5,"Test left / right in world") {
                    val p=minecraft.player
                    if (p==null) note="Join a world first"
                    else {
                        side = -side
                        note=if(side<0)"Left" else "Right"
                        val right=p.lookAngle.cross(Vec3(0.0,1.0,0.0)).normalize()
                        desk.sample(desk.samples[1].second,.65f,p.eyePosition.add(right.scale(side*4.0)))
                    }
                }
            }
            1->desk.samples.forEachIndexed { i,(name,id)-> choice(i,name){desk.sample(id,.55f)} }
            2-> {
                choice(0,"Lens rain    ${desk.rain}%"){desk.rain=(desk.rain+25)%125}
                choice(1,"Light adjustment    ${desk.exposure}s"){desk.exposure=(desk.exposure+1)%4}
                choice(2,"Highlights    "+listOf("Off","Static","Screen space")[desk.reflections]){desk.reflections=(desk.reflections+1)%3}
            }
        }
        if(tab==3) button("Lore workbench",x,height-32,126,false) { minecraft.gui.setScreen(LoreBench(this)) }
        button("Back",x+198,height-32,75,false,::onClose)
    }
    override fun onClose(){ minecraft.gui.setScreen(owner) }
    override fun extractRenderState(g:net.minecraft.client.gui.GuiGraphicsExtractor) {
        if(tab==3) SceneStats.lines().forEachIndexed { i,line->
            g.text(font,font.plainSubstrByWidth(line,273),width/2-136,65+i*15,palette().text,false)
        }
        g.text(font,note,width/2-136,height-26,palette().accent,false)
        super.extractRenderState(g)
    }
}
