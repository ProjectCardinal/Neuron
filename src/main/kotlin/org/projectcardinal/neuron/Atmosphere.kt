package org.projectcardinal.neuron

import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.fog.FogData
import net.minecraft.client.renderer.state.level.SkyRenderState
import net.minecraft.resources.Identifier
import net.minecraft.world.level.dimension.DimensionType
import org.joml.Vector3f
import org.joml.Vector4f

object Atmosphere {
    private var last:Vector3f?=null
    private var base:Vector3f?=null
    private var previous:String?=null
    private var changed=0L
    private var waterMix=-1f
    private var fogTime=0L
    fun reset() { last=null; base=null; previous=null; waterMix=-1f }
    private fun color(key: String): Vector3f? {
        val rgb = Stage.env.str(key).removePrefix("#").toIntOrNull(16) ?: return null
        return Vector3f((rgb shr 16)/255f, (rgb shr 8 and 255)/255f, (rgb and 255)/255f)
    }

    @JvmStatic fun sky(s: SkyRenderState) {
        val e = Stage.env
        when (e.str("sky")) {
            "void" -> s.skybox = DimensionType.Skybox.NONE
            "end" -> s.skybox = DimensionType.Skybox.END
            "overworld" -> s.skybox = DimensionType.Skybox.OVERWORLD
        }
        val mc=Minecraft.getInstance()
        val light=(mc.gui.screen() as? ReplayScreen)?.lighting ?: 0
        val palette=e.str("skyColor")+light
        val target=when(light) {
            1->Vector3f(.43f,.73f,1f)
            2->Vector3f(.84f,.35f,.18f)
            3->Vector3f(.15f,.22f,.3f)
            else->color("skyColor") ?: Vector3f(s.skyColor)
        }
        if(previous!=palette) { changed=System.nanoTime(); base=last; previous=palette }
        val t=if(Stage.reduced(mc)) 1f else ((System.nanoTime()-changed)/750000000f).coerceIn(0f,1f)
        s.skyColor=base?.let { Vector3f(it).lerp(target,t*t*(3-2*t)) } ?: target
        last=Vector3f(s.skyColor)
        if (light!=0) s.sunAngle=if(light==2) 1.5f else 0f
        else if (e.has("time")) {
            val angle = (Math.floorMod(e.int("time"),24000)/24000f + .75f) * 6.283185f
            s.sunAngle = angle
            s.moonAngle = angle
            s.starAngle = angle
            s.starBrightness = (-kotlin.math.cos(angle)).coerceAtLeast(0f)
        }
        if (replaceWeather()) s.rainBrightness = if (e.str("weather") == "clear") 1f else .6f
    }

    @JvmStatic fun replaceWeather() = Stage.env.str("weather") in listOf("clear","rain","snow")

    @JvmStatic fun fog(f: FogData) {
        val mc=Minecraft.getInstance()
        if(Stage.data==null) return
        val water=if(mc.gameRenderer.mainCamera().fogType==net.minecraft.world.level.material.FogType.WATER) 1f else 0f
        val now=System.nanoTime()
        val delta=((now-fogTime)/400000000f).coerceIn(0f,1f)
        fogTime=now
        waterMix=if(waterMix<0 || Stage.reduced(mc)) water else waterMix+(water-waterMix).coerceIn(-delta,delta)
        val original=Vector3f(f.color.x,f.color.y,f.color.z)
        val tint=(color("fog") ?: original).lerp(color("water") ?: original,waterMix)
        f.color=Vector4f(tint,1f)
        if (Stage.env.has("fogEnd")) {
            val end = Stage.env.number("fogEnd").coerceIn(4.0,256.0).toFloat()
            f.environmentalStart = 0f
            f.environmentalEnd = minOf(f.environmentalEnd,end)
        }
    }

    @JvmStatic fun effects(): List<Identifier> {
        val mc = Minecraft.getInstance()
        if (mc.player == null || !ScenePlayer.verified(mc.connection)) return emptyList()
        val e = Stage.env
        val current = ScenePlayer.activeEffect()
        val primary = if (mc.player?.isUnderWater == true && e.has("underwater")) "underwater" else "shader"
        fun effect(key: String): Identifier? {
            val name = e.str(key)
            if(name=="greyscale" || name=="black_white") return Identifier.fromNamespaceAndPath("neuron",name)
            if (name.isBlank() || !mc.resourceManager.getResource(asset("post_effect/" + name + ".json")).isPresent) return null
            return asset(name)
        }
        val strength=kotlin.math.round(8*(1-waterMix.coerceIn(0f,1f))).toInt()
        val reflection=if(MixDesk.reflections==2 && strength>0 && Projections.mirror)
            Identifier.fromNamespaceAndPath("neuron",if(strength==8) "polished" else "polished_$strength") else null
        val finalPass=FloorPolicy.current.shader.takeUnless { it=="none" }?.let {
            Identifier.fromNamespaceAndPath("neuron",it)
        }
        return listOfNotNull(reflection,effect(primary) ?: current,effect("bloom"),
            if (Stage.reduced(mc)) null else effect("distortion")).distinct().filterNot { it==finalPass } + listOfNotNull(finalPass)
    }
}
