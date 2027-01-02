package org.projectcardinal.neuron

import com.google.gson.JsonObject
import com.mojang.math.Transformation
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.util.Brightness
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.*

internal object Projections {
    private val active = mutableMapOf<String, Display>()
    var mirror=false
        private set
    private val models = mutableMapOf<String,String>()
    var interaction: String? = null
        private set
    val count get() = active.size
    fun contains(e:Display)=active.containsValue(e)

    private fun remove(world: ClientLevel, e: Display) {
        if (world.getEntity(e.id) === e) world.removeEntity(e.id, Entity.RemovalReason.DISCARDED)
    }

    fun clear(world: ClientLevel?) {
        if (world != null) active.values.forEach { remove(world,it) }
        active.clear()
        mirror=false
        models.clear()
        interaction = null
    }

    private fun vec(o: JsonObject, key: String): Vec3 {
        val v = o.xyz(key)
        return Vec3(v[0],v[1],v[2])
    }

    private fun create(world: ClientLevel, o: JsonObject, at: Vec3): Display {
        val display = if (o.has("model")) Display.ItemDisplay(EntityTypes.ITEM_DISPLAY,world)
        else Display.TextDisplay(EntityTypes.TEXT_DISPLAY,world).apply {
            setText(Component.literal(o.str("text",128)))
            setTextOpacity((o.number("opacity",1.0).coerceIn(.05,1.0)*255).toInt().toByte())
            setBackgroundColor(0x96071625.toInt())
        }
        var id = -10000
        while (world.getEntity(id) != null) id--
        display.id = id
        if(display is Display.ItemDisplay) SceneStats.shadow(display,o.number("scale",1.0).toFloat())
        display.snapTo(at.x,at.y,at.z)
        display.setBrightnessOverride(Brightness.FULL_BRIGHT)
        if (o.int("billboard", if (display is Display.TextDisplay) 1 else 0) == 1)
            display.setBillboardConstraints(Display.BillboardConstraints.CENTER)
        world.addEntity(display)
        return display
    }

    fun tick(mc: Minecraft, stage: StageData, age: Int) {
        val player = mc.player ?: return
        val world = mc.level ?: return
        mirror=false
        val keep = mutableSetOf<String>()
        var best = .975
        interaction = null
        val reduced = Stage.reduced(mc)
        if(stage.root.get("cinematicObjects")?.toString()=="true" && !Stage.filming) {
            if(active.isNotEmpty()) clear(world)
            return
        }
        for (o in stage.objects) {
            val t = age - o.int("start").coerceIn(0,1728000)
            if (t < 0 || o.int("duration") in 1..t) continue
            val period = o.int("period",60).coerceIn(4,12000)
            val phase = if (reduced) 0.0 else (t % period).toDouble()/period
            var at = vec(o,"at")
            if (o.has("end")) at = at.lerp(vec(o,"end"),.5-.5*cos(phase*2*PI))
            if (o.has("follow")) {
                val e = world.getEntity(o.int("follow")) ?: continue
                if (e.isInvisibleTo(player) || e.isRemoved) continue
                at = e.position().add(at)
            }
            at = at.add(0.0, sin(phase*2*PI)*o.number("bob").coerceIn(-3.0,3.0),0.0)
            val distance = player.distanceToSqr(at)
            if (distance > o.number("radius",64.0).coerceIn(1.0,128.0).pow(2)) continue
            val id = o.id("id")
            val existing = active[id]?.takeUnless { it.isRemoved }
            val display = existing ?: create(world,o,at).also {
                active[id]=it
                models.remove(id)
                Soundscape.cue(o.str("sound"),at)
            }
            keep.add(id)
            display.setPos(at)
            if(display is Display.TextDisplay && o.int("billboard",1)==0) {
                val strength=if(player.z<at.z) .42 else 1.0
                display.setTextOpacity((255*strength*o.number("opacity",1.0).coerceIn(.05,1.0)).toInt().toByte())
            }
            if (display is Display.ItemDisplay) {
                val frames = o.rows("frames",16)
                val model = when {
                    o.has("fallback") && (SceneStats.model(o.id("model"))==null ||
                        o.str("material")=="mirror" && MixDesk.reflections<2) -> o.id("fallback")
                    o.has("lod") && distance > 32*32 -> o.id("lod")
                    frames.isNotEmpty() -> frames[(phase*frames.size).toInt()].id("model")
                    else -> o.id("model")
                }
                if(o.str("material")=="mirror" && model!=o.str("fallback")) mirror=true
                if (models[id] != model) {
                    val stack = ItemStack(Items.PAPER)
                    stack.set(DataComponents.ITEM_MODEL,asset(model))
                    display.setItemStack(stack)
                    models[id]=model
                }
            }
            val scale = o.number("scale",1.0).coerceIn(.125,12.0).toFloat()
            val spin = if (reduced) 0.0 else o.number("spin").coerceIn(-360.0,360.0)*t/20
            val sway=o.int("cloth")==1 || o.str("material")=="grass"
            if (existing == null || spin != 0.0 || sway) {
                val rotation=Quaternionf().rotationY(Math.toRadians(spin).toFloat())
                if(sway) rotation.rotateZ(SceneStats.wind.toFloat()*.09f)
                display.setTransformation(Transformation(null,rotation,Vector3f(scale),null))
            }
            if (!reduced && t%4==0 && (!o.has("follow") || distance>9 || t%12==0))
                Soundscape.particle(o.str("particle"),at)
            if (o.has("action") && distance <= 36 && player.hasLineOfSight(display)) {
                val score = at.subtract(player.eyePosition).normalize().dot(player.lookAngle)
                if (score > best) { best = score; interaction = o.id("action") }
            }
        }
        active.entries.removeIf { (id, display) ->
            if (id in keep) false else {
                remove(world,display)
                models.remove(id)
                true
            }
        }
    }
}
