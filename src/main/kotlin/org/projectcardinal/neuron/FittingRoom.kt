package org.projectcardinal.neuron

import net.minecraft.client.Screenshot
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.model.HumanoidModel
import net.minecraft.client.renderer.entity.state.AvatarRenderState
import net.minecraft.client.renderer.item.ItemStackRenderState
import net.minecraft.core.component.DataComponents
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.Pose
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.DyedItemColor
import org.joml.Quaternionf
import org.joml.Vector3f
import java.nio.file.Files
import java.util.concurrent.CompletableFuture
import kotlin.math.*

/** Vanilla entity renderer with a disposable state per view. Equipment is copied, never equipped. */
internal class FittingRoom(private val parent:Screen,candidate:ItemStack?=null):DeckScreen("Fitting room") {
    private val slots=listOf(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)
    private val replacement=candidate?.takeIf { Gear.slot(it) in slots }?.copy()
    private var compare=replacement!=null
    private var pose=0
    private var turn=0
    private var idle=0
    private var speed=1f
    private var slot=0
    private var start=0L
    private var saveAfter=0
    private var writing=false
    private var message=if(candidate!=null && replacement==null)"Choose armor for A/B" else ""
    private val dyes=mutableMapOf<EquipmentSlot,DyeColor>()
    private val rail get()=minOf(188,width/2-10)
    private val left get()=width-rail-12
    private val player get()=minecraft.player
    private fun shown(at:EquipmentSlot):ItemStack {
        if(compare && replacement!=null && Gear.slot(replacement)==at) return replacement.copy()
        return player?.getItemBySlot(at)?.copy()?:ItemStack.EMPTY
    }
    private fun canDye(item:ItemStack)=Gear.type(item).startsWith("minecraft:leather_") || item.has(DataComponents.DYED_COLOR)
    private fun piece(at:EquipmentSlot)=shown(at).apply {
        val dye=dyes[at]
        if(dye!=null && canDye(this)) set(DataComponents.DYED_COLOR,DyedItemColor.applyDyes(null,listOf(dye)))
    }
    override fun isPauseScreen()=false
    override fun onClose()=minecraft.gui.setScreen(parent)
    override fun init() {
        val step=((height-72)/7).coerceIn(22,30)
        val w=(rail-3)/2
        fun pair(row:Int,a:String,b:String,action:()->Unit,other:()->Unit) {
            button(a,left,35+row*step,w,false,action)
            button(b,left+w+3,35+row*step,w,false,other)
        }
        pair(0,listOf("Standing","Crouch","Ready")[pose],"Turn  ${turn*90}°",
            { pose=(pose+1)%3;rebuildWidgets() },{turn=(turn+1)%4;rebuildWidgets()})
        pair(1,listOf("Still","Breathe","Walk")[idle],"$speed ×",
            {idle=(idle+1)%3;rebuildWidgets()},{speed=if(speed>=2f).5f else speed+.5f;rebuildWidgets()})
        pair(2,slots[slot].name.lowercase(),dyes[slots[slot]]?.name?:"Dye",
            {slot=(slot+1)%4;rebuildWidgets()},{
                val at=slots[slot]
                if(!canDye(shown(at))) message="Select dyeable armor"
                else {
                    val next=(dyes[at]?.ordinal?:-1)+1
                    if(next==DyeColor.entries.size) dyes.remove(at) else dyes[at]=DyeColor.entries[next]
                    message=""
                    rebuildWidgets()
                }
            })
        button(if(compare)"B   /   Preview" else "A   /   Equipped",left,35+3*step,rail,compare) {
            compare=!compare;rebuildWidgets()
        }.active=replacement!=null
        button("Cape check  /  6s",left,35+4*step,rail,false) {
            start=System.nanoTime()
            message=""
        }
        button("Save 3 views + item list",left,35+5*step,rail,true) {
            start=0
            saveAfter=4
            message=""
        }.active=!writing
        button("Back",left,35+6*step,rail,false,::onClose)
    }
    override fun tick() {
        if(player?.isAlive!=true || Stage.filming || !ScenePlayer.verified(minecraft.connection)) minecraft.gui.setScreen(null)
    }
    private fun avatar(g:GuiGraphicsExtractor,x:Int,w:Int,yaw:Float,t:Float,walking:Boolean):Float {
        val p=player?:return 0f
        val state=minecraft.entityRenderDispatcher.getRenderer(p).createRenderState(p,1f) as? AvatarRenderState ?: return 0f
        state.apply {
            nameTag=null
            shadowPieces.clear()
            outlineColor=0
            bodyRot=180+yaw
            xRot=0f
            yRot=0f
            scale=1f
            isCrouching=this@FittingRoom.pose==1
            pose=if(isCrouching)Pose.CROUCHING else Pose.STANDING
            isFallFlying=false
            isVisuallySwimming=false
            swimAmount=0f
            swingAnimation=0f
            isUsingItem=false
            if(this@FittingRoom.pose==2) rightArmPose=HumanoidModel.ArmPose.CROSSBOW_HOLD
            walkAnimationPos=t*8
            walkAnimationSpeed=if(walking) .85f else 0f
            ageInTicks=t*20
            if(walking) { capeFlap=10f+sin(t*6)*6;capeLean=8f }
            headEquipment=piece(EquipmentSlot.HEAD)
            chestEquipment=piece(EquipmentSlot.CHEST)
            legsEquipment=piece(EquipmentSlot.LEGS)
            feetEquipment=piece(EquipmentSlot.FEET)
        }
        val size=minOf((height-74)*.47f,w*.74f)
        g.entity(state,size,Vector3f(0f,.9f,0f),Quaternionf().rotateZ(PI.toFloat()),Quaternionf(),x,32,x+w,height-28)
        return 9+state.capeFlap*.5f+state.capeLean
    }
    // Approximate a moving cape as horizontal strips against the model bounds of waist/chest attachments.
    private fun overlap(angle:Float):String? {
        val p=player?:return null
        val look=Stage.data?.avatars?.get(p.uuid)?:return null
        val parts=look.slots
        if(("back" !in parts || look.backAccessory) && p.skin.cape()==null) return null
        for((slot,key) in parts) {
            if(slot!="waist" && slot!="chest" && !(slot=="back" && look.backAccessory)) continue
            val model=Wardrobe.model(key)?:continue
            val state=ItemStackRenderState()
            minecraft.itemModelResolver.updateForLiving(state,model,ItemDisplayContext.FIXED,p)
            if(state.isEmpty) continue
            val box=state.modelBoundingBox
            val anchor=look.anchors[slot]
            val x=anchor?.get(0)?:0.0
            val y=when(slot) {"waist"->.67;"back"->.0;else->.31}-(anchor?.get(1)?:0.0)
            val z=when(slot) {"waist"->.0;"back"->.19;else->-.18}+(anchor?.get(2)?:0.0)
            val rad=Math.toRadians(angle.toDouble())
            for(i in 1..16) {
                val depth=.19+i/16.0*sin(rad)
                val down=i/16.0*cos(rad)
                if(box.intersects(-.31-x,y-down-.04,z-depth-.03,.31-x,y-down+.04,z-depth+.03)) return slot
            }
        }
        return null
    }
    private fun save() {
        val prefix="outfit-${System.currentTimeMillis()}"
        val directory=minecraft.gameDirectory.toPath().resolve("screenshots")
        val names=(slots+EquipmentSlot.MAINHAND+EquipmentSlot.OFFHAND).map {
            val s=shown(it)
            it.name+"  /  "+if(s.isEmpty)"—" else s.hoverName.string.take(100)+" "+(dyes[it]?.name?:"")
        } + Stage.data?.avatars?.get(player?.uuid)?.slots.orEmpty().map { it.key+"  /  "+it.value }
        writing=true
        try {
            Screenshot.takeScreenshot(minecraft.gameRenderer.mainRenderTarget()) { image ->
                CompletableFuture.runAsync {
                    image.use {
                        Files.createDirectories(directory)
                        it.writeToFile(directory.resolve("$prefix.png"))
                        Files.write(directory.resolve("$prefix.txt"),names)
                    }
                }.whenComplete { _,err->minecraft.execute {
                    message=if(err==null)"Saved in screenshots" else "Export failed"
                    writing=false
                    if(minecraft.gui.screen()===this)rebuildWidgets()
                } }
            }
        } catch(_:Exception) { writing=false;message="Capture unavailable" }
        rebuildWidgets()
    }
    override fun extractRenderState(g:GuiGraphicsExtractor) {
        val c=palette()
        if(saveAfter>0) {
            listOf("Front","Side","Back").forEachIndexed { i,label->
                avatar(g,i*width/3,width/3,i*90f,0f,false)
                g.centeredText(font,label,(2*i+1)*width/6,height-20,c.text)
            }
            if(--saveAfter==0) save()
            return
        }
        val now=System.nanoTime()
        val dt=(now-start)/1e9f
        val testing=start!=0L && dt<6f
        val t=if(testing)dt else if(idle==0 || Stage.reduced(minecraft))0f else now%60_000_000_000L/1e9f*speed
        val angle=avatar(g,4,left-8,if(testing)dt*60 else turn*90f,t,testing || idle==2)
        if(testing) {
            val clash=overlap(angle)
            message=if(clash==null)"Checking accessory bounds" else "Possible overlap  /  $clash"
            if(clash!=null) g.fill(8,height/2,left-12,height/2+2,ERROR)
        } else if(start!=0L) {start=0L;message="Cycle finished"}
        g.text(font,font.plainSubstrByWidth(message,width-26),13,height-18,c.accent,false)
        super.extractRenderState(g)
    }
}
