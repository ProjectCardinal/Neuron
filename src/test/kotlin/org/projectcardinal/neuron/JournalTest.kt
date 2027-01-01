package org.projectcardinal.neuron

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class JournalTest {
    @Test fun matchingSupportsAlternativesAndRepeatedIngredients() {
        // The first ingredient initially takes oak. The second forces a reassignment.
        assertEquals(emptyList<Int>(),JournalRules.missing(listOf(1,1),listOf(listOf(0,1),listOf(0,2))))
        assertEquals(listOf(2),JournalRules.missing(listOf(2),List(3){ listOf(0) }))
        assertEquals(listOf(0),JournalRules.missing(emptyList(),listOf(emptyList())))
        assertEquals(1,JournalRules.required(69,64,5))
        assertEquals(2,JournalRules.required(70,64,5))
        assertEquals(0,JournalRules.required(5,64,10))
        assertEquals(20,JournalRules.remainder(120,100))
        assertNull(JournalRules.remainder(90,100))
        assertNull(JournalRules.remainder(90,0))
    }
    @Test fun boundedLocalSettings(@TempDir dir:Path) {
        val path=dir.resolve("private.properties")
        val p=JournalPrefs(path)
        assertTrue(p.put("label.a","gift"))
        assertTrue(p.toggle("protect.a"))
        val again=JournalPrefs(path)
        assertEquals("gift",again["label.a"])
        assertEquals("1",again["protect.a"])
        assertTrue(again.toggle("protect.a"))
        assertEquals("",JournalPrefs(path)["protect.a"])
    }
    @Test fun mentionAndChannelMatching() {
        assertTrue(JournalRules.mention("Hello @Aki!","aki"))
        assertFalse(JournalRules.mention("Maki","aki"))
        assertFalse(JournalRules.mention("aki_2","aki"))
        assertTrue(JournalRules.mention("[a+b]","a+b"))
        assertEquals("Public",JournalRules.channel("[guild]"))
        assertEquals("Guild",JournalRules.channel("projectcardinal:guild"))
    }
    @Test fun boundedInboxAndPerTabUnread() {
        val inbox=Inbox<Int>()
        inbox.add("Party","","one",3)
        inbox.add("Guild","","two",null)
        val row=inbox.list("Party").single()
        row.saved=true
        assertSame(row,inbox.list("Saved").single())
        inbox.seen("Party",row.id)
        assertNull(inbox.firstUnread("Party"))
        assertEquals(2L,inbox.firstUnread("Guild"))
        repeat(300) { inbox.add("Public","","",null) }
        assertTrue(inbox.list("Saved").isEmpty())
        assertEquals(256,inbox.list("Public").size)
    }
    @Test fun partiesRetainOrderAndAgeWhenOffline() {
        val r=Roster()
        val a=VitalState.Member("a",VitalState.Health(1.0,10.0),leader=true)
        val b=VitalState.Member("b",VitalState.Health(2.0,20.0),guest=true)
        assertNull(r.accept(listOf(a,b),1000))
        assertEquals("b",r.priority(1000).first().member.name)
        assertEquals("b",r.accept(listOf(b.copy(leader=true),a.copy(leader=false,online=false)),5000))
        assertEquals("a",r.rows.first().member.name)
        assertEquals(4L,r.rows.first().age(5000))
        assertEquals(1,r.priority(5000).size)
        assertTrue(r.priority(40000).isEmpty())
    }
    @Test fun rosterMetadataIsStrict() {
        fun decode(extra:String)=VitalState.decode("""{"v":1,"party":[{"name":"Bo","hp":1,$extra}]}""".toByteArray())
        val bo=decode(""""floor":"F2","instance":"east","guest":true""").party!!.single()
        assertTrue(bo.guest)
        assertEquals("east",bo.instance)
        assertThrows(IllegalArgumentException::class.java) { decode(""""online":1""") }
    }
    @Test fun rotationAndRedaction() {
        for(i in 0..624) for(t in -3..3) assertEquals(i,SurveyMath.rotate(SurveyMath.rotate(i,t),-t))
        assertEquals(12,SurveyMath.rotate(12*25+24,1))
        val chart=Chart(1,"floor",0,80,setOf(0,1),listOf(Mark(1,"pin","private","")),true,"",0,0,false,Edition(1,"Owner",30))
        val safe=SurveyMath.postcard(chart,false,false,false)
        val full=SurveyMath.postcard(chart,true,true,true)
        assertNotEquals(safe.getRGB(90,115),full.getRGB(90,115))
        assertEquals(safe.getRGB(60,115),safe.getRGB(90,115))
        assertNotEquals(safe.getRGB(45,100),full.getRGB(45,100))
        assertTrue((370..730).any { x->(874..900).any { y->safe.getRGB(x,y)!=full.getRGB(x,y) } })
    }
}
