package org.projectcardinal.neuron

import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.fog.FogData
import net.minecraft.client.renderer.state.level.SkyRenderState
import net.minecraft.resources.Identifier
import net.minecraft.world.level.dimension.DimensionType
import org.joml.Vector3f
import org.joml.Vector4f

object Atmosphere {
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
        color("skyColor")?.let { s.skyColor = it }
        if (e.has("time")) {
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
        val water = Minecraft.getInstance().player?.isUnderWater == true
        val tint = color(if (water) "water" else "fog")
        if (tint != null) f.color = Vector4f(tint,1f)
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
            if (name.isBlank() || !mc.resourceManager.getResource(asset("post_effect/" + name + ".json")).isPresent) return null
            return asset(name)
        }
        return listOfNotNull(effect(primary) ?: current,effect("bloom"),
            if (Stage.reduced(mc)) null else effect("distortion")).distinct()
    }
}
