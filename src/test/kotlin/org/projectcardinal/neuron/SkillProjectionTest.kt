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
                if (n.unique) assertNull(a.joint) else assertEquals(base.anchor(n),a)
                assertTrue(abs(a.x)+11<=width*.5)
                assertTrue(abs(a.y)+11<=height*.5)
                assertTrue(seen.none { hypot(it.x-a.x,it.y-a.y)<22 })
                seen.add(a)
            }
            assertEquals(6,seen.count { it.joint!=null })
        }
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
