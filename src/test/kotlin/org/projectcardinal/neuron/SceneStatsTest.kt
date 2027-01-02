package org.projectcardinal.neuron

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class SceneStatsTest {
    @Test fun burstWindowAndCompression() {
        val gate=BurstGate()
        assertFalse(gate.duplicate("a",1))
        assertTrue(gate.duplicate("a",200))
        assertFalse(gate.duplicate("b",200))
        assertFalse(gate.duplicate("a",50000000))
        assertEquals(0f,MixDesk.compress(0f))
        assertTrue(MixDesk.compress(.04f)>.04f)
        assertTrue(MixDesk.compress(1f)<1f)
    }
    @Test fun falloff() {
        assertEquals(1,SceneStats.interval(10.0))
        assertEquals(6,SceneStats.interval(5000.0))
        assertEquals(1.0,SceneStats.density(225.0))
        assertEquals(.25,SceneStats.density(1024.0))
    }
}
