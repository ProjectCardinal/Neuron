package org.projectcardinal.neuron

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class PresentationTest {
    @Test fun onlyExplicitBoundedUltimatesAreMandatory() {
        fun read(flag:String,first:Int=0,last:Int=94)=StageData.decode(
            """{"v":1,"revision":1,"world":"minecraft:overworld","ultimate":$flag,
              "camera":[{"tick":$first,"at":[0,1,0]},{"tick":$last,"at":[1,1,1]}]}""".toByteArray())
        assertFalse(StageData.decode(sample.toByteArray()).ultimate)
        assertFalse(read("false",last=2400).ultimate)
        assertTrue(read("true",last=200).ultimate)
        assertThrows(IllegalArgumentException::class.java){read("true",first=1)}
        assertFalse(read("true",last=6000).skippable)
        assertThrows(IllegalArgumentException::class.java){read("true",last=Int.MAX_VALUE)}
        assertThrows(IllegalArgumentException::class.java){read("\"true\"")}
    }
    @Test fun serverDirectsLongIntroductions() {
        fun read(skip:String, protect:Boolean,ultimate:Boolean=false)=StageData.decode(
            """{"v":1,"revision":3,"world":"minecraft:overworld","ultimate":$ultimate,"startGameTick":12345,
              "cinematic":{"id":"city","skippable":$skip,"protect":$protect},
              "camera":[{"tick":0,"at":[0,1,0]},{"tick":6000,"at":[96,1,1]}]}""".toByteArray())
        assertFalse(read("false",true).skippable)
        assertEquals(12345L,read("true",false).startGameTick)
        assertTrue(read("true",false).skippable)
        assertThrows(IllegalArgumentException::class.java){read("true",true)}
        assertThrows(IllegalArgumentException::class.java){read("true",false,true)}
        assertThrows(IllegalArgumentException::class.java){read("1",false)}
    }
    private val sample="""{"v":1,"revision":1,"world":"minecraft:overworld","avatars":[{
        "uuid":"12345678-abcd-abcd-abcd-123456789abc","slots":{"head":"hat","back":"cloak"},
        "pose":{"left":[{"tick":0,"rotate":[0,0,0]},{"tick":10,"rotate":[90,0,0]}]}}]}"""
    @Test fun separateSocketsAndInterpolatedKeys() {
        val a=StageData.decode(sample.toByteArray()).avatars.values.single()
        assertEquals("cloak",a.slots["back"])
        assertEquals("hat",a.slots["head"])
        assertEquals(45.0,a.sample("left",5f)!![0])
        assertNull(a.sample("left",11f))
    }
    @Test fun invalidTracksFailClosed() {
        for(s in listOf(sample.replace("cloak","../x"),sample.replace("90","190"),
            sample.replace("back","other"),sample.replace("10,","0,")))
            assertThrows(IllegalArgumentException::class.java){StageData.decode(s.toByteArray())}
    }
    @Test fun allPacksMustLoad() {
        assertTrue(InstallState.parse(byteArrayOf(1,2,1,0)).locked)
        val loaded=InstallState.parse(byteArrayOf(1,2,2,1))
        assertFalse(loaded.locked)
        assertTrue(loaded.canon)
        for (data in listOf(byteArrayOf(1,2,3,0),byteArrayOf(2,1,1,1),byteArrayOf(1,17,0,0)))
            assertThrows(IllegalArgumentException::class.java){InstallState.parse(data)}
    }
    @Test fun validateShopAndModel() {
        fun data(price:Int)=readObject("""{"template":"shop","rows":[{"price":$price,"model":"crystal"}]}""".toByteArray(),200)
        validateTemplate(data(2))
        assertThrows(IllegalArgumentException::class.java){validateTemplate(data(-1))}
        assertEquals("crystal",SkillStyle.read(data(2).rows("rows",1)[0]).model)
    }
}
