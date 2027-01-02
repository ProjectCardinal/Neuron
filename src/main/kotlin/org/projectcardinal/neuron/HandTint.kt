package org.projectcardinal.neuron

import com.mojang.blaze3d.framegraph.FrameGraphBuilder
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.resource.GraphicsResourceAllocator
import com.mojang.blaze3d.resource.RenderTargetDescriptor
import com.mojang.blaze3d.resource.RenderTargetDescriptor.TextureProperties
import com.mojang.blaze3d.resource.ResourceHandle
import com.mojang.renderpearl.api.GpuFormat
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.PostChain
import net.minecraft.resources.Identifier
import org.joml.Vector4f

/** One frame of first-person coverage. All texture access stays on the render thread. */
class HandTint private constructor(
    private val main: RenderTarget,
    private val hands: RenderTarget,
    private val pool: GraphicsResourceAllocator,
    private val blend: PostChain
) {
    private val colorDepth = RenderTargetDescriptor(main.width,main.height,
        TextureProperties(Vector4f(),GpuFormat.RGBA8_UNORM),TextureProperties.DEFAULT_DEPTH)
    private val depthOnly = RenderTargetDescriptor(main.width,main.height,null,TextureProperties.DEFAULT_DEPTH)
    private val original = pool.acquire(colorDepth)
    private var irisDepth: RenderTarget? = null
    private var saved = false

    private fun compose() {
        val graph = FrameGraphBuilder()
        val targets = mutableMapOf(
            PostChain.MAIN_TARGET_ID to graph.importExternal("scene",main),
            BASE to graph.importExternal("before server effects",original),
            COVERAGE to graph.importExternal("first person depth",irisDepth ?: hands)
        )
        blend.addToFrame(graph,main.width,main.height,object: PostChain.TargetBundle {
            override fun get(id: Identifier) = targets[id]
            override fun replace(id: Identifier, handle: ResourceHandle<RenderTarget>) { targets[id] = handle }
        })
        graph.execute(pool)
    }

    companion object {
        private fun id(path: String) = Identifier.fromNamespaceAndPath("neuron",path)
        private val BASE = id("original")
        private val COVERAGE = id("hands")
        private val EFFECT = id("hand_tint")
        private val targets = setOf(PostChain.MAIN_TARGET_ID,BASE,COVERAGE)
        private val monochrome=setOf("greyscale","black_white")
        private var frame: HandTint? = null

        @JvmStatic fun begin(main: RenderTarget,hands: RenderTarget,pool: GraphicsResourceAllocator) {
            val mc = Minecraft.getInstance()
            val primary=if(mc.player?.isUnderWater==true && Stage.env.has("underwater")) "underwater" else "shader"
            if (FloorPolicy.current.shader!="none" || Stage.env.str(primary) in monochrome) return
            if (!mc.options.cameraType.isFirstPerson || Stage.filming || !ScenePlayer.verified(mc.connection)) return
            val blend = mc.shaderManager.getPostChain(EFFECT,targets) ?: return
            frame = HandTint(main,hands,pool,blend)
        }

        // Iris draws hands into world depth. Only compare values immediately around the hand draw.
        @JvmStatic fun beforeIris() {
            val f = frame ?: return
            if (f.irisDepth == null) f.original.copyDepthFrom(f.main)
        }
        @JvmStatic fun afterIris() {
            val f = frame ?: return
            if (f.irisDepth == null) {
                f.irisDepth = f.pool.acquire(f.depthOnly)
                f.irisDepth!!.copyDepthFrom(f.main)
            }
        }
        @JvmStatic fun beforeEffect(chain: PostChain) {
            val f = frame ?: return
            if (!f.saved && chain.id().namespace == "projectcardinal") {
                f.original.copyColorFrom(f.main)
                f.saved = true
            }
        }
        @JvmStatic fun finish() {
            val f = frame ?: return
            frame = null
            try {
                if (f.saved) f.compose()
            } finally {
                f.irisDepth?.let { f.pool.release(f.depthOnly,it) }
                f.pool.release(f.colorDepth,f.original)
            }
        }
    }
}
