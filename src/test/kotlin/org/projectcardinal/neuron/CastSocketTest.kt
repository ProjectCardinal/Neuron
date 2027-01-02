package org.projectcardinal.neuron

import org.joml.Matrix4f
import org.joml.Quaternionf
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class CastSocketTest {
    @Test fun viewAndWorldGrip() {
        val matrix=Matrix4f().translation(.25f,-.4f,-.7f)
        val first=CastSocket.sample(matrix,Quaternionf().rotateY(Math.PI.toFloat()),3,20,8,100.0,2.0,50.0)!!
        assertEquals(99.75,first.x,.00001)
        assertEquals(1.6,first.y,.00001)
        assertEquals(50.7,first.z,.00001)
        assertTrue(first.valid(3,21,8,true))
        assertFalse(first.valid(3,23,8,true))
        assertFalse(first.valid(3,21,8,false))
        assertFalse(first.valid(4,21,8,true))
        assertFalse(first.valid(3,21,9,true))
        val world=CastSocket.sample(matrix,null,3,20,8,100.0,2.0,50.0)!!
        assertEquals(100.25,world.x,.00001)
        assertEquals(49.3,world.z,.00001)
        assertNull(CastSocket.sample(Matrix4f().translation(Float.NaN,0f,0f),null,3,20,8,0.0,0.0,0.0))
    }
}
