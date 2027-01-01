package org.projectcardinal.neuron

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AtlasTest {
    private val valid="""{"v":1,"scope":"labyrinth","floor":99,"level":71,"at":42,"cells":[42],
        "marks":[{"at":42,"type":"pin","name":"Flank"}],"page":0,"older":false,
        "edition":{"id":9,"author":"Scout","required":50},"fresh":true,"elapsed":0}"""
    @Test fun decodesSurveyAndEdition() {
        val page=Chart.decode(valid.encodeToByteArray())
        assertEquals("labyrinth",page.scope)
        assertEquals(71,page.level)
        assertEquals("Flank",page.marks.single().name)
        assertEquals(50,page.edition?.required)
    }
    @Test fun lensesOnlyOperateOnSurveyedTiles() {
        val json=valid.replace("[42]","[42,68]").dropLast(1)+""","width":75,"depth":100,"changes":[42],"borrowed":[68]}"""
        val page=Chart.decode(json.encodeToByteArray())
        assertEquals(5.0,page.distance(42,68))
        assertNull(page.distance(0,42))
        assertEquals(1,page.quadrant(1))
        assertThrows(IllegalArgumentException::class.java) { Chart.decode(json.replace("[68]","[69]").encodeToByteArray()) }
    }
    @Test fun rejectsUnknownVersionsInvalidScopesAndHiddenPins() {
        for((from,to) in listOf("\"v\":1" to "\"v\":2","labyrinth" to "field","99" to "101",
            "[42]" to "[43]","[42]" to "[625]","[42]" to "[0.1]","pin" to "other","50" to "31")) {
            assertThrows(IllegalArgumentException::class.java) { Chart.decode(valid.replace(from,to).encodeToByteArray()) }
        }
    }
}
