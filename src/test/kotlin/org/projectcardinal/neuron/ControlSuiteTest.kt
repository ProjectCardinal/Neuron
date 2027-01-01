package org.projectcardinal.neuron

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ControlSuiteTest {
    private fun node(id:String, vararg parents:String, learned:Boolean=false, secret:Boolean=false)=
        Mastery.Node(id,id,0,learned,parents.toList(),"apple","",secret)

    private val tree=Mastery.Tree("","General",0,0,listOf(
        node("origin",learned=true),node("a","origin"),node("b","a"),node("c","a"),node("d","b","c"),
        node("secret",learned=true,secret=true)))

    @Test fun branchPlanningIsAtomicAndRespectsSharedParents() {
        val book=SkillNotebook(tree,3)
        book.pinned="b"
        assertEquals("A 2   B 2   Shared 1   Both 3",book.compare("c"))
        assertFalse(book.plan("d"))
        assertTrue(book.planned.isEmpty())
        assertTrue(book.plan("c"))
        assertEquals(listOf("a","c"),book.planned.toList())
        assertEquals(1,book.remaining)
        assertTrue(book.plan("b"))
        assertFalse(book.plan("d"))
        assertTrue(book.path("secret").isEmpty())
        assertTrue(book.cost("unknown").isEmpty())
        assertEquals(0,book.remaining)
        assertFalse(tree.byId.getValue("b").unlocked)
        assertEquals(listOf("b","c"),tree.children["a"])
    }

    @Test fun directionalFlickNeverSelectsBehindTheRequestedDirection() {
        assertTrue(InputMath.alignment(-.2,.1,1.0,0.0).isInfinite())
        assertTrue(InputMath.alignment(.2,0.0,1.0,0.0)>InputMath.alignment(.8,0.0,1.0,0.0))
        assertTrue(InputMath.alignment(.2,.2,0.0,0.0).isInfinite())
        assertTrue(InputMath.alignment(.0,-.2,0.0,-1.0).isFinite())
    }

    @Test fun driftAdviceAndMagneticGuttersAreBounded() {
        assertEquals(5,InputMath.deadZone(0))
        assertEquals(45,InputMath.deadZone(32768))
        assertEquals(13,InputMath.deadZone(3500))
        val other=listOf(100 to 45)
        assertEquals(100 to 100,InputMath.snap(102,12,other))
        assertEquals(82 to 97,InputMath.snap(80,12,other))
        assertEquals(151 to 148,InputMath.snap(153,12,other))
        assertEquals(173 to null,InputMath.snap(173,12,other))
    }

    @Test fun stageReceiptsGroupsAndLockZonesDecodeWithoutInferringResults() {
        val json="""{"v":1,"world":"minecraft:overworld","revision":4,"lock":1,
            "zones":[{"id":"town","from":[0,0,0],"to":[3,3,3],"lock":0}],
            "skills":[{"id":"arc","name":"Arc","cooldownGroup":"sword"}],
            "receipt":{"action":"arc","reason":"No stamina"}}"""
        val stage=StageData.decode(json.toByteArray())
        assertEquals(0,stage.environment(1.0,1.0,1.0).int("lock"))
        assertEquals("No stamina",stage.root.getAsJsonObject("receipt").str("reason"))
        assertThrows(IllegalArgumentException::class.java) {
            StageData.decode(json.replace("sword","/invalid").toByteArray())
        }
    }

    @Test fun statEvidenceReferencesOnlyDisclosedTracks() {
        val json="""{"points":1,"next":2,"tracks":[{"id":"agility","name":"Agility","bonus":"+1",
            "nodes":[[5,6,0]],"owned":[1]}],"gear":[{"track":"agility","item":"Boots","bonus":"+2"}]}"""
        val general=General.decode(readObject(json.toByteArray(),1024))
        assertEquals(listOf("Boots  +2"),general.gear["agility"])
        assertThrows(IllegalArgumentException::class.java) {
            General.decode(readObject(json.replace("agility", "other").replaceFirst("other","agility").toByteArray(),1024))
        }
    }
}
