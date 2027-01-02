package org.projectcardinal.neuron

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Path

class ReplayTrackTest {
    private fun pose(t: Int, x: Int, cut: Boolean = false) =
        """{"t":$t,"pos":[$x,0,0],"yaw":0,"pitch":0,"hp":1800,"max":2000,"item":"iron_sword","flags":2,"cut":$cut}"""
    private val tape = """{"version":1,"synthetic":true,"hz":20,"duration":3,
        "tracks":[[${pose(0,0)},${pose(1,150)},${pose(2,30000,true)},${pose(3,30100)}]],
        "actions":[{"t":0,"actor":0,"kind":"swing","detail":"","amount":0},
            {"t":1,"actor":0,"kind":"strike","at":[1600,0,0],"detail":"entity_attack","amount":200},
            {"t":3,"actor":0,"kind":"damage","at":[30200,0,0],"detail":"entity_attack","amount":200}]}"""
    private fun load(text: String) = ReplayTrack.read(text.byteInputStream())

    @Test fun seekingRestoresMotionAndActionBoundaries() {
        val r = load(tape)
        val p = r.players.single()
        assertEquals(3,r.through(3))
        assertEquals(1,r.through(0))
        assertEquals(2,r.through(2))
        assertEquals(0,p[1].swing)
        assertTrue(p[1].walk > 0f)
        assertEquals(0f,p[2].walk)
        assertTrue(p[2].swing < 0)
        assertEquals(3,p[3].hurt)
        assertTrue(r.synthetic)
    }

    @Test fun sparseOrInvalidDataNeverReachesTheRenderer() {
        for (invalid in listOf(
            tape.replace("\"version\":1","\"version\":2"),
            tape.replace("\"t\":2","\"t\":4"),
            tape.replace("\"actor\":0","\"actor\":1"),
            tape.replace("iron_sword","../config"),
            tape.replace("\"hz\":20","\"hz\":20,\"hz\":20"),
            tape.replace("30000","100000001"),
            tape.replace("\"at\":[1600,0,0],",""),
            tape+"{}"
        )) assertThrows(Exception::class.java) { load(invalid) }
    }

    @Test fun cappedBeforeParsing() {
        assertThrows(IllegalArgumentException::class.java) {
            ReplayTrack.read(ByteArray(ReplayTrack.MAX_BYTES+1).inputStream())
        }
    }

    @Test fun rustExpandedFixtureWhenConfigured() {
        val folder = System.getenv("NEURON_REPLAY_TEST_DIR") ?: return
        val ordinary = ReplayTrack.open(Path.of(folder,"ordinary.json"))
        assertEquals(3,ordinary.players.size)
        assertEquals(160,ordinary.duration)
        val review = ReplayTrack.open(Path.of(folder,"review.json"))
        assertEquals(400,review.duration)
        assertTrue(review.players.single()[345].cut)
        assertTrue(review.events.any { it.kind=="strike" && it.tick==252 })
    }
}
