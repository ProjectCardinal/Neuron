package org.projectcardinal.neuron

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PlayTest {
    private fun read(fields: String) = StageData.decode(
        """{"v":1,"revision":1,"world":"minecraft:overworld",$fields}""".toByteArray()
    )

    @Test fun axisHasDeadZoneAndSymmetricRange() {
        assertEquals(0.0, InputMath.axis(4500,15))
        assertEquals(1.0, InputMath.axis(32767,15))
        assertEquals(-1.0,InputMath.axis(-32768,15))
        assertEquals(-InputMath.axis(18000,10),InputMath.axis(-18000,10))
    }

    @Test fun resistanceHasIndependentSafeReset() {
        val off = InputMath.resistance(0,0)
        assertEquals(47, off.size)
        assertEquals(listOf(0,10,21),off.indices.filter { off[it] != 0.toByte() })
        assertEquals(5,off[10].toInt())
        assertEquals(5,off[21].toInt())
        val on = InputMath.resistance(60,110)
        assertEquals(12,on[0].toInt())
        assertEquals(110,on[12].toInt())
        assertEquals(60,on[23].toInt())
    }

    @Test fun trackingTakesShortArcAndLimitsRotation() {
        assertEquals(.9f,InputMath.yawStep(-179f,179f),.01f)
        assertEquals(-14f,InputMath.yawStep(-90f,0f))
    }

    @Test fun overlapUsesPriorityAndInheritsGlobalFields() {
        val scene = read(""""environment":{"ambience":"wind","weather":"clear"},"zones":[
            {"id":"ice","priority":4,"from":[0,0,0],"to":[4,2,4],"weather":"snow"},
            {"id":"other","from":[0,0,0],"to":[5,2,4],"weather":"rain"}]""")
        assertEquals("wind",scene.environment(0.0,0.0,0.0).str("ambience"))
        assertEquals("snow",scene.environment(0.0,0.0,0.0).str("weather"))
        assertEquals("rain",scene.environment(4.0,1.0,2.0).str("weather"))
        assertEquals("clear",scene.environment(4.0,2.0,2.0).str("weather"))
    }

    @Test fun stagesCannotChangeIdentity() {
        val legacy = read(""""choose":1,"character":"Scout","characters":[{"id":"scout"}]""")
        for (field in listOf("choose","character","characters")) assertFalse(legacy.root.has(field))
    }

    @Test fun independentMasteryLinesAreBounded() {
        val json = """{"v":1,"sequence":15,"trees":[
          {"id":"sword","name":"Sword","level":1,"xp":10,"nodes":[]},
          {"id":"archery","name":"Archery","level":0,"xp":40,"nodes":[]}
        ]}"""
        assertEquals(listOf(1,0),Mastery.decode(json.toByteArray()).trees.map { it.level })
        for (bad in listOf(json.replace("archery","sword"),json.replace("40","100"))) {
            assertThrows(IllegalArgumentException::class.java) { Mastery.decode(bad.toByteArray()) }
        }
    }

    @Test fun graphRejectsBrokenEdgesAndCycles() {
        fun readGraph(parent:String) = Mastery.decode("""{"v":2,"sequence":3,"trees":[
          {"id":"sword","name":"Sword","level":2,"xp":20,"nodes":[
            {"id":"a","name":"Start","x":0,"y":0,"at":0,"unlocked":true,"requires":[$parent]},
            {"id":"b","name":"Next","x":1,"y":1,"at":3,"unlocked":false,"requires":["a"]}
          ]}]}""".toByteArray())
        assertEquals("a",readGraph("").trees.first().byId.getValue("b").requires.single())
        for (id in listOf("b","missing"))
            assertThrows(IllegalArgumentException::class.java) { readGraph("\"$id\"") }
    }

    @Test fun unorderedForkRejoinsAfterBothParentsWithoutCoordinates() {
        val packet="""{"v":2,"sequence":4,"trees":[{"id":"life","name":"Life","level":7,"xp":0,"nodes":[
            {"id":"z","name":"Bloom","at":10,"unlocked":false,"requires":["b","c"]},
            {"id":"b","name":"Stem","at":5,"unlocked":true,"requires":["a"]},
            {"id":"a","name":"Seed","at":0,"unlocked":true,"requires":[]},
            {"id":"c","name":"Root","at":7,"unlocked":true,"requires":["a"]}
        ]}]}"""
        val tree=Mastery.decode(packet.toByteArray()).trees.single()
        assertEquals(setOf("b","c"),tree.children.getValue("a").toSet())
        assertEquals(listOf("z"),tree.children["b"])
        assertEquals(listOf("z"),tree.children["c"])
        assertEquals(Mastery.Tree.Cell(0,0),tree.layout["a"])
        assertEquals(Mastery.Tree.Cell(-1,1),tree.layout["b"])
        assertEquals(Mastery.Tree.Cell(1,1),tree.layout["c"])
        assertEquals(Mastery.Tree.Cell(0,2),tree.layout["z"])
    }

    @Test fun discoveredUniquesNeverExposeUnlockRules() {
        val json="""{"v":2,"sequence":1,"trees":[{"id":"bow","name":"Bow","level":800,"xp":0,"nodes":[
          {"id":"rare","unique":true,"unlocked":true,"name":"Rare","x":2,"y":3}
        ]}]}"""
        for (packet in listOf(json,json.replace("\"x\":2","\"x\":2,\"at\":720,\"requires\":[\"secret\"]"))) {
            val unique=Mastery.decode(packet.toByteArray()).trees.single().nodes.single()
            assertTrue(unique.unique)
            assertTrue(unique.requires.isEmpty())
            assertEquals(0,unique.at)
        }
    }

    @Test fun stunIsAnOptionalBoundedStatus() {
        fun duration(value:String)=VitalState.decode("""{"v":1,"stunTicks":$value}""".toByteArray()).stunTicks
        assertEquals(0,VitalState.decode("""{"v":1}""".toByteArray()).stunTicks)
        assertEquals(12,duration("12"))
        assertEquals(0,duration("0"))
        for (bad in listOf("-1","0.1","72001")) assertThrows(IllegalArgumentException::class.java) { duration(bad) }
    }

    @Test fun smoothGaugeReversesWithoutJumpingAndUsesExactThresholds() {
        val bar=Gauge(1.0)
        assertEquals(1.0,bar.sample(0.0,0,false))
        assertEquals(.5,bar.sample(1.0,185,false))
        assertEquals(.5,bar.sample(1.0,185,false))
        assertEquals(1.0,bar.sample(1.0,675,false))
        assertEquals(.1,bar.sample(.1,676,true))
        assertNotEquals(Gauge.color(.5001),Gauge.color(.5))
        assertNotEquals(Gauge.color(.2001),Gauge.color(.2))
        assertEquals("06:00",Gauge.time(0))
        assertEquals("00:00",Gauge.time(18000))
        assertEquals("23:59",Gauge.time(17999))
    }

    @Test fun vitalsSupportNumericAndFractionalPartyHealth() {
        val json="""{"v":1,"hp":3595,"maxHp":4000,"level":16,"party":[{"name":"Fern","hp":0.5}]}"""
        val status=VitalState.decode(json.toByteArray())
        assertEquals(.5,status.party!!.first().health.part)
        assertEquals(3595.0,status.self!!.hp)
        assertThrows(IllegalArgumentException::class.java) { VitalState.decode(json.replace("4000","0").toByteArray()) }
    }

    @Test fun untrustedPayloadsAreBounded() {
        for (invalid in listOf(
            """"environment":{"shader":"../../outside"}""",
            """"camera":[{"at":[1,2,3],"tick":10},{"at":[1,2,3],"tick":8}]""",
            """"objects":[{"id":"a","model":"x","at":[1,2]}]""",
            """"objects":[{"id":"a","model":"x","at":[1,2,3],"scale":"NaN"}]""",
            """"panels":[{"id":"a","rows":[{"action":"/op player"}]}]"""
        )) assertThrows(RuntimeException::class.java) { read(invalid) }
        assertThrows(IllegalArgumentException::class.java) { StageData.decode(ByteArray(30_001)) }
    }
}
