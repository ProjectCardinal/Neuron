package org.projectcardinal.neuron

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.hypot

class SkillProjectionTest {
    private fun node(id:String,vararg parents:String,unique:Boolean=false)=
        Mastery.Node(id,id,0,true,parents.toList(),"","",unique)

    private val nodes=listOf(
        node("a"),node("b","a"),node("c","a"),node("d","b"),node("e","b","c"),
        node("f","c"),node("g","d","e"),node("h","e","f"),node("i","g","h")
    )
    private fun tree(skills:List<Mastery.Node>)=Mastery.Tree("test","Test",1,0,skills)

    @Test fun allAnchorsFitAndUniquesDoNotMovePublicSkills() {
        val withUniques=nodes+(1..3).map { node("extra"+it,unique=true) }
        for ((width,height) in listOf(190 to 172,225 to 172,305 to 179,305 to 300)) {
            val base=SkillProjection(tree(nodes),width,height,1.0)
            val view=SkillProjection(tree(withUniques),width,height,1.0)
            val seen=mutableListOf<SkillProjection.Anchor>()
            for (n in withUniques) {
                val a=view.anchor(n)
                if (!n.unique) assertEquals(base.anchor(n),a)
                assertTrue(abs(a.x)+11<=width*.5)
                assertTrue(abs(a.y)+11<=height*.5)
                assertTrue(seen.none { hypot(it.x-a.x,it.y-a.y)<22 })
                seen.add(a)
            }
            assertEquals(-base.halfLength,base.anchor(nodes.first()).y)
            assertEquals(base.halfLength,base.anchor(nodes.last()).y)
        }
    }

    @Test fun oneBonePerTreeEvenAtProtocolLimit() {
        val ids=listOf("sword","archery","claymore")+(1..13).map { "custom"+it }
        val mapped=SkillBone.assign(ids)
        assertEquals(mapped,SkillBone.assign(ids.reversed()))
        assertEquals(16,mapped.values.toSet().size)
        assertEquals("Right humerus",mapped.getValue("sword").label)
        for(bone in mapped.values) {
            assertEquals(0,bone.route.first().x)
            val body=SkeletonAtlas.Pose(.52,140.0,-60.0,.67)
            val line=bone.project(body)
            assertEquals(0.0,line.distance(line.a.mix(line.b,.8)),.001)
            assertTrue(line.distance(SkillBone.XY(500.0,500.0))>7)
        }
    }

    @Test fun skullHasRecessedOrbitsAndADeeperProfile() {
        val n=SkullModel.SIZE
        val depth=FloatArray(n*n)
        fun span():Int {
            val columns=depth.indices.filter { depth[it]>-100 }.map { it%n }
            return columns.max()-columns.min()
        }
        val recessed=BooleanArray(n*n)
        SkullModel.project(0.0,depth,recessed)
        assertTrue(recessed[100*n+n/2+28])
        val front=span()
        val brow=depth[85*n+n/2+28]
        val socket=depth[100*n+n/2+28]
        assertTrue(brow>socket+9)
        for(i in 1..72) SkullModel.project(i*2*Math.PI/72,depth)
        SkullModel.project(Math.PI/2,depth)
        assertTrue(span()>front)
    }

    @Test fun arbitraryForksAndMergesRespectDepthAtEveryZoom() {
        val graph=tree(listOf(node("end","l","r"),node("r","start"),node("l","start"),node("start")))
        for (zoom in listOf(1.0,2.0,3.0)) {
            val view=SkillProjection(graph,190,172,zoom)
            for (n in graph.nodes) {
                for (parent in n.requires) assertTrue(view.anchor(graph.byId.getValue(parent)).y < view.anchor(n).y)
            }
            assertEquals(0.0,view.anchor(graph.byId.getValue("end")).x)
        }
    }
}
