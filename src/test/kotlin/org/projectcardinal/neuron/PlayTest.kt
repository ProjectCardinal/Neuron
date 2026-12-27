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
