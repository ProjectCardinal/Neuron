package org.projectcardinal.neuron

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import net.minecraft.client.Minecraft
import net.minecraft.client.model.player.PlayerModel
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.entity.state.AvatarRenderState
import net.minecraft.client.renderer.item.ItemStackRenderState
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import kotlin.math.*

/** Only render-state changes. Nothing here writes equipment, aim or attack timing. */
object Wardrobe {
    internal fun model(key:String): ItemStack? {
        if (Minecraft.getInstance().resourceManager.getResource(asset("items/$key.json")).isEmpty) return null
        return ItemStack(Items.PAPER).apply { set(DataComponents.ITEM_MODEL,asset(key)) }
    }
    private fun style(p:Player):String? {
        Stage.data?.avatars?.get(p.uuid)?.weapon?.let { return it }
        val key=BuiltInRegistries.ITEM.getKey(p.mainHandItem.item).path
        return when {
            key.endsWith("_sword") -> "sword"
            key.endsWith("_axe") || key=="mace" -> "axe"
            key.endsWith("_spear") || key=="trident" -> "thrust"
            else -> null
        }
    }
    private fun sweep(style:String,t:Float):Float {
        val peak=when(style) { "claymore" -> .68f; "axe" -> .6f; "thrust" -> .32f; else -> .44f }
        val u=if(t<peak) t/peak else (1-t)/(1-peak)
        return u*u*(3-2*u)
    }
    @JvmStatic fun firstPerson(pose:PoseStack,progress:Float,arm:HumanoidArm) {
        val mc=Minecraft.getInstance()
        val p=mc.player ?: return
        if(!ScenePlayer.verified(mc.connection) || Stage.reduced(mc) || arm!=p.mainArm || progress !in 0f..1f) return
        val kind=style(p) ?: return
        val t=sweep(kind,progress)*mc.options.screenEffectScale().get().toFloat()
        val side=if(arm==HumanoidArm.RIGHT) 1 else -1
        if(kind=="thrust") pose.translate(0f,0f,-.32f*t)
        else {
            val angle=when(kind) { "claymore" -> 42; "axe" -> 10; else -> 27 }
            pose.mulPose(org.joml.Matrix4f().rotate(Axis.ZP.rotationDegrees(side*angle*t))
                .rotate(Axis.XP.rotationDegrees((if(kind=="axe") -34 else -10)*t)))
        }
    }
    @JvmStatic fun animate(model:PlayerModel,s:AvatarRenderState) {
        val mc=Minecraft.getInstance()
        if(!ScenePlayer.verified(mc.connection) || Stage.reduced(mc)) return
        val p=mc.level?.getEntity(s.id) as? Player ?: return
        val kind=style(p)
        if(kind!=null && s.swingAnimation in 0f..1f && s.swingAnimation>0 && !s.isUsingItem) {
            val t=sweep(kind,s.swingAnimation)*mc.options.screenEffectScale().get().toFloat()
            val side=if(s.mainArm==HumanoidArm.RIGHT) 1 else -1
            val arm=if(side==1) model.rightArm else model.leftArm
            arm.xRot-=t*(if(kind=="axe") .95f else .35f)
            arm.zRot+=side*t*(when(kind) { "claymore" -> 1.1f; "sword" -> .7f; else -> .08f })
        }
        val look=Stage.data?.avatars?.get(p.uuid) ?: return
        if(look.tracks.isEmpty() || (!Stage.filming && Stage.data?.camera?.isNotEmpty()==true)) return
        for(bone in look.tracks.keys) {
            val part=when(bone) {
                "head" -> model.head
                "chest" -> model.body
                "left" -> model.leftArm
                "right" -> model.rightArm
                "left_leg" -> model.leftLeg
                else -> model.rightLeg
            }
            val a=look.sample(bone,Stage.age+s.ageInTicks%1f) ?: continue
            part.xRot+=Math.toRadians(a[0]).toFloat()
            part.yRot+=Math.toRadians(a[1]).toFloat()
            part.zRot+=Math.toRadians(a[2]).toFloat()
        }
    }

    @JvmStatic fun submit(model:PlayerModel,s:AvatarRenderState,pose:PoseStack,nodes:SubmitNodeCollector,light:Int):Boolean {
        if(s.isInvisible || s.isSpectator) return false
        val mc=Minecraft.getInstance()
        val p=mc.level?.getEntity(s.id) as? Player ?: return false
        val look=Stage.data?.avatars?.get(p.uuid) ?: return false
        if(!ScenePlayer.verified(mc.connection) || p.isInvisibleTo(mc.player ?: return false)) return false
        var customCape=false
        for((slot,key) in look.slots) {
            val stack=Wardrobe.model(key) ?: continue
            val render=ItemStackRenderState()
            mc.itemModelResolver.updateForLiving(render,stack,ItemDisplayContext.FIXED,p)
            if(render.isEmpty) continue
            pose.pushPose()
            try {
                val part=when(slot) {
                    "head" -> model.head
                    "left" -> model.leftArm
                    "right" -> model.rightArm
                    else -> model.body
                }
                part.translateAndRotate(pose)
                when(slot) {
                    "head" -> pose.translate(0f,-.5f,0f)
                    "back" -> {
                        customCape=true
                        pose.translate(0f,0f,.19f)
                        val flap=if(Stage.reduced(mc)) 0f else (s.capeFlap*.5f+s.capeLean).coerceIn(-3f,50f)
                        pose.mulPose(org.joml.Matrix4f().rotate(Axis.XP.rotationDegrees(9f+flap)))
                    }
                    "chest" -> pose.translate(0f,.31f,-.18f)
                    "waist" -> pose.translate(0f,.67f,0f)
                    else -> pose.translate(0f,.52f,0f)
                }
                pose.scale(1f,-1f,-1f)
                render.submit(pose,nodes,light,OverlayTexture.NO_OVERLAY,s.outlineColor)
            } finally { pose.popPose() }
        }
        return customCape
    }
}
