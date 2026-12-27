package org.projectcardinal.neuron

import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.texture.TextureResources
import org.projectcardinal.neuron.SkullModel.SIZE
import kotlin.math.*

/** One reusable depth image per open skill viewer, updated only when the head turns. */
internal class SkullView : AutoCloseable {
    private val depth=FloatArray(SIZE*SIZE)
    private val recessed=BooleanArray(depth.size)
    private val luminance=IntArray(depth.size)
    private val smooth=FloatArray(depth.size)
    private val tones=IntArray(256)
    private var texture:TextureResources?=null
    private var pixels:NativeImage?=null
    private var lastYaw=Double.NaN
    private var theme:Theme?=null

    private fun shade(image:NativeImage,c:Theme) {
        if(theme!=c) {
            val stops=intArrayOf(c.top,c.secondary,c.glow,c.accent,c.light,c.text)
            for(i in tones.indices) {
                val j=min(4,i/51)
                val a=stops[j]
                val b=stops[j+1]
                fun channel(bit:Int):Int {
                    val l=(a ushr bit) and 255
                    val r=(b ushr bit) and 255
                    return (l+(r-l)*(i-51*j)/51) shl bit
                }
                tones[i]=(245 shl 24) or channel(16) or channel(8) or channel(0)
            }
            theme=c
        }
        // Close subpixel holes from the rotated surface and smooth the normal estimates.
        for(i in SIZE+1 until depth.size-SIZE-1) {
            val d=max(depth[i],max(max(depth[i-1],depth[i+1]),max(depth[i-SIZE],depth[i+SIZE])))
            smooth[i]=if(d < -100) -200f else
                (d*4+max(d-4,depth[i-1])+max(d-4,depth[i+1])+max(d-4,depth[i+SIZE])+max(d-4,depth[i-SIZE]))/8
        }
        for(y in 2 until SIZE-2) for(x in 2 until SIZE-2) {
            val i=y*SIZE+x
            val z=smooth[i]
            if(z < -100) {
                luminance[i]=-1
                continue
            }
            val l=smooth[i-2]
            val r=smooth[i+2]
            val u=smooth[i-2*SIZE]
            val v=smooth[i+2*SIZE]
            val dx=(r-l)*.25f
            val dy=(v-u)*.25f
            val normal=1f/sqrt(1+dx*dx+dy*dy)
            val light=(.65f+.38f*dx+.65f*dy)*normal
            val cavity=max(0f,max(max(l,r),max(u,v))-z-3)
            val rim=if(min(min(l,r),min(u,v))<z-9) 95f else 0f
            var walls=0
            for(j in -1..1) for(k in -1..1) if(recessed[i+j*SIZE+k]) walls++
            val shadow=walls>=4
            val value=if(shadow) 3+max(0f,light)*19 else 62+light*118+z*.32f+rim-10*cavity
            luminance[i]=value.toInt().coerceIn(0,255)
        }
        // A small cross median suppresses isolated highlights during rotation.
        for(y in 2 until SIZE-2) for(x in 2 until SIZE-2) {
            val i=y*SIZE+x
            val value=luminance[i]
            if(value<0) {
                image.setPixel(x,y,0)
                continue
            }
            val a=luminance[i-1]
            val b=luminance[i+1]
            val d=luminance[i-SIZE]
            val e=luminance[i+SIZE]
            val low=max(min(a,b),min(d,e))
            val high=min(max(a,b),max(d,e))
            val middle=max(min(low,high),min(value,max(low,high)))
            image.setPixel(x,y,tones[max(0,middle)])
        }
    }

    fun draw(g:GuiGraphicsExtractor,body:SkeletonAtlas.Pose,c:Theme) {
        val yaw=body.yaw
        if(texture==null || theme!=c || abs(yaw-lastYaw)>.004) {
            val image=pixels ?: NativeImage(SIZE,SIZE,true).also { pixels=it }
            SkullModel.project(yaw,depth,recessed)
            shade(image,c)
            val existing=texture
            if(existing==null) {
                texture=TextureResources.from2dImage({"Neuron skull"},image,
                    RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR))
            } else {
                image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(),existing.texture())
            }
            lastYaw=yaw
        }
        val tex=texture ?: return
        g.pose().pushMatrix().translate(body.x.toFloat(),body.y.toFloat()).scale(body.scale.toFloat())
        g.blit(tex.textureView(),tex.sampler(),-32,0,32,64,0f,1f,0f,1f)
        g.pose().popMatrix()
    }

    override fun close() {
        texture?.close()
        texture=null
        pixels?.close()
        pixels=null
    }
}
