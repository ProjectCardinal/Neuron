package org.projectcardinal.neuron

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AdaptiveClientTest {
    @Test fun quietUntilDamageOrXpAndPinnedInDanger() {
        val view=VitalVisibility()
        fun show(hp:Int,xp:Int=7,native:Int=1):Boolean {
            view.observe(VitalState.Health(hp.toDouble(),100.0),xp,12,native,1)
            return view.visible
        }
        assertFalse(show(86))
        assertTrue(show(85))
        repeat(100) { view.tick(); show(85) }
        assertFalse(show(90))
        assertTrue(show(90,8))
        repeat(100) {view.tick()}
        assertFalse(show(90,8))
        assertTrue(show(90,8,2))
        assertTrue(show(20))
        repeat(200) {view.tick()}
        assertTrue(view.danger && view.visible)
        assertFalse(show(21))
    }

    @Test fun unknownAttributeWithCustomArtAndLinkedSlots() {
        val json="""{"v":2,"sequence":7,"trees":[],"general":{"points":2,"next":3,"tracks":[{
            "id":"flight","name":"Flight","bonus":"+1 height","nodes":[[10,0,0],[20,0,1]],"owned":[1],
            "style":{"texture":"wing_1","item":"minecraft:feather","holder":"#55CDEF"},
            "styles":{"2":{"label":"Lift","effects":["Glide"]}}}]}}"""
        fun decode(s:String) = Mastery.decode(s.toByteArray()).general!!
        val tree=decode(json)
        val n=tree.graph.byId.getValue("flight_2")
        assertEquals(listOf("flight_1"),n.requires)
        assertEquals("Lift",n.name)
        assertEquals("minecraft:feather",n.style.item)
        assertEquals(0xff55cdef.toInt(),n.style.holder)
        assertEquals(listOf("Glide"),n.style.effects)
        assertTrue(tree.canBuy("flight",2))
        for (bad in listOf("../wing","a/b","https://example.org","x.png","A")) {
            assertThrows(IllegalArgumentException::class.java) { decode(json.replace("wing_1",bad)) }
        }
        assertThrows(IllegalArgumentException::class.java) { decode(json.replace("#55CDEF","red")) }
        assertThrows(IllegalArgumentException::class.java) { decode(json.replace("minecraft:feather","other:wing")) }
    }

    @Test fun feedbackAndExperienceAreBounded() {
        val json="""{"v":1,"xp":10,"feedback":{"id":1,"ticks":9,"left":90,"right":10,"pulseMs":150}}"""
        val packet=VitalState.decode(json.toByteArray())
        assertEquals(10,packet.xp)
        assertEquals(90,packet.feedback!!.left)
        for ((from,to) in listOf("150" to "300","90" to "101",":9," to ":41,",":10," to ":-5,")) {
            assertThrows(IllegalArgumentException::class.java) { VitalState.decode(json.replace(from,to).toByteArray()) }
        }
    }
}
