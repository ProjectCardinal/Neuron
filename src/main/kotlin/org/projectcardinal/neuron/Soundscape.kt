package org.projectcardinal.neuron

import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.util.RandomSource
import net.minecraft.world.phys.Vec3
import kotlin.math.*

internal object Soundscape {
    private val volumePercent get()=CartridgeProfile.active?.volume() ?: PlayOptions.audio
    val live get()=loops.count { !it.isStopped }
    private val loops = mutableListOf<Layer>()
    private var previousGrip:Vec3?=null
    private val mc get() = Minecraft.getInstance()

    private class Layer(val name: String, val channel: SoundSource, var gain: Float) :
        AbstractTickableSoundInstance(SoundEvent.createVariableRangeEvent(asset(name)), channel, RandomSource.create()) {
        init {
            looping = true
            relative = true
            attenuation = net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE
            volume = .001f
        }

        override fun tick() {
            val target = gain * volumePercent / 100f
            volume += (target-volume).coerceIn(-.035f,.035f)
            if (gain == 0f && volume <= .001f) stop()
        }
    }

    fun clear() {
        previousGrip=null
        Wardrobe.clearGrip()
        loops.forEach { mc.soundManager.stop(it) }
        loops.clear()
    }

    fun start(area: JsonObject) {
        loops.removeIf { it.isStopped }
        loops.forEach { it.gain = 0f }
        val volume = area.number("volume",.65).coerceIn(0.0,1.0).toFloat()
        fun play(key: String, channel: SoundSource) {
            val name = area.str(key)
            if (name.isEmpty() || volume == 0f) return
            val current = loops.find { it.name == name && it.channel == channel }
            if (current != null) current.gain = volume
            else {
                if (loops.size >= 6) mc.soundManager.stop(loops.removeAt(0))
                loops.add(Layer(name,channel,volume).also { mc.soundManager.play(it) })
            }
        }
        play("music",SoundSource.MUSIC)
        play("ambience",SoundSource.AMBIENT)
        cue(area.str("sound"))
    }

    fun cue(name: String, at: Vec3? = null) {
        if (name.isBlank() || volumePercent == 0) return
        val sound = SoundEvent.createVariableRangeEvent(asset(name))
        val gain = volumePercent / 100f
        mc.soundManager.play(if (at == null) SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(sound),1f,gain)
            else SimpleSoundInstance(sound,SoundSource.AMBIENT,gain,1f,RandomSource.create(),at.x,at.y,at.z))
    }

    fun particle(name: String, at: Vec3) {
        val particle = when (name) {
            "ash" -> ParticleTypes.ASH
            "flame" -> ParticleTypes.FLAME
            "snow" -> ParticleTypes.SNOWFLAKE
            "spark" -> ParticleTypes.ELECTRIC_SPARK
            "petal" -> ParticleTypes.CHERRY_LEAVES
            "mist" -> ParticleTypes.CLOUD
            "soul" -> ParticleTypes.SOUL_FIRE_FLAME
            "crit" -> ParticleTypes.CRIT
            "rain" -> ParticleTypes.RAIN
            else -> return
        }
        val p=mc.player ?: return
        if(name=="rain" && (SceneStats.covered || !p.level().canSeeSky(net.minecraft.core.BlockPos.containing(at)))) return
        if(p.random.nextDouble()>SceneStats.density(p.distanceToSqr(at))) return
        val drift=if(name=="petal" || name=="snow" || name=="ash") SceneStats.wind*.05 else 0.0
        mc.level?.addParticle(particle,at.x,at.y,at.z,drift,if (name == "rain") -.7 else .03,0.0)
    }

    fun tick(mc: Minecraft, age: Int) {
        val p = mc.player ?: return
        if (Stage.reduced(mc)) return
        val area = Stage.env
        val weather = area.str("weather")
        val pos = p.position()
        val random = p.random
        repeat(area.int("intensity",4).coerceIn(0,20)) {
            val origin = pos.add(random.nextDouble()*16-8,random.nextDouble()*6+1,random.nextDouble()*16-8)
            particle(area.str("particles"),origin)
            if (weather == "snow" || weather == "rain") particle(weather,origin)
        }
        val grip=if(p.isSwinging && !Stage.filming && mc.gui.screen()==null && Stage.root.has("trail")) Wardrobe.grip(mc) else null
        if(grip!=null) {
            val last=previousGrip?.takeIf { it.distanceToSqr(grip)<4 }?:grip
            val n=ceil(last.distanceTo(grip)*12).toInt().coerceIn(1,6)
            val name=Stage.root.str("trail")
            for(i in 1..n) particle(name,last.lerp(grip,i.toDouble()/n))
        }
        previousGrip=grip
        val target = TargetLock.target ?: p.lastHurtMob
        if (target != null && target.hurtTime == 9 && p.distanceToSqr(target) < 100 && p.hasLineOfSight(target))
            repeat(8) { particle(Stage.root.str("impact"),target.eyePosition.add(random.nextDouble()-.5,-.3,random.nextDouble()-.5)) }
    }
}
