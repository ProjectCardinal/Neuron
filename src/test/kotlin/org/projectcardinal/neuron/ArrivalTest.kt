package org.projectcardinal.neuron

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.projectcardinal.protocol.Banner

class ArrivalTest {
    @Test fun levelBoundaries() {
        assertEquals(Advice.BELOW,Advice.forLevel(99,100))
        assertEquals(Advice.MATCH,Advice.forLevel(100,100))
        for(level in 101..105) assertEquals(Advice.ABOVE,Advice.forLevel(level,100))
        for(level in listOf(106,110)) assertNull(Advice.forLevel(level,100))
        assertNull(Advice.forLevel(0,null))
    }
    @Test fun sharedWire() {
        for(b in listOf(Banner.area("Aether Keep",100),Banner("floor","The Backrooms",null,88),
            Banner.gate(),Banner.announcement("Gate open"))) assertEquals(b,Banner.read(readObject(b.bytes(),Banner.MAX)))
        assertThrows(IllegalArgumentException::class.java) { Banner.area("Place",0) }
        assertThrows(IllegalArgumentException::class.java) { Banner.announcement("§cBad") }
        assertThrows(IllegalArgumentException::class.java) { Banner("floor","Place",null,101) }
    }
    @Test fun gateDropsStaleAreasButKeepsNews() {
        val q=ArrivalQueue()
        q.offer(Banner.area("Old gate",10))
        q.offer(Banner.announcement("News"))
        q.offer(Banner.gate())
        q.offer(Banner("floor","Next",null,2))
        q.offer(Banner.area("West gate",15))
        q.offer(Banner.area("East gate",15))
        assertEquals("Next",q.item?.title)
        repeat(q.duration) {q.tick()}
        assertEquals("East gate",q.item?.title)
        repeat(q.duration) {q.tick()}
        assertEquals("News",q.item?.title)
        repeat(q.duration) {q.tick()}
        assertNull(q.item)
    }
}
