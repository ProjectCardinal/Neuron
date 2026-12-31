package org.projectcardinal.neuron

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.math.abs

class FieldMenuTest {
    @Test fun eyeDriftIsBoundedAndCanBeDisabled() {
        assertEquals(EyeMotion(0f,0f),EyeMotion.sample(0.0,1.0))
        for (frame in 0..3600) {
            val time = frame/60.0
            assertEquals(EyeMotion(0f,0f),EyeMotion.sample(time,0.0))
            val view = EyeMotion.sample(time,1.0)
            assertTrue(abs(view.yaw) <= .142 && abs(view.pitch) <= .097)
            assertEquals(view.pitch/2,EyeMotion.sample(time,.5).pitch)
        }
        assertNotEquals(EyeMotion.sample(1.0,1.0),EyeMotion.sample(2.0,1.0))
    }

    @Test fun allGroupsFitTheSmallestGuiAndWideScreens() {
        for (width in listOf(320,360,427,640,1920)) for (height in listOf(180,240,360,1080)) {
            val m = FieldLayout(width,height)
            assertTrue(m.left >= 0 && m.card >= 80)
            assertTrue(m.right + m.main <= width)
            for (index in 0..4) for (size in 2..6) {
                val start = m.subY(index,size)
                val end = start + size*m.row + 5
                assertTrue(start >= 0 && end <= height)
                assertTrue(m.mainY(index)+m.row/2 in start..end)
                val mid = (start + end)/2
                assertTrue(mid-40 >= 0 && mid+40 <= height)
            }
        }
    }
}
