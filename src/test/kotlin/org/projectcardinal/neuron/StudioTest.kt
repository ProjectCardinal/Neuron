package org.projectcardinal.neuron

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StudioTest {
    private fun entry(kind: StudioKind, id: String = kind.wire): StudioEntry {
        val blank = kind.blank()
        val fields = blank.fields + mapOf("name" to "Hollow Crown", "id" to id)
        return blank.copy(fields = if (kind == StudioKind.DUNGEON) fields + ("boss" to "mob") else fields)
    }
    private fun decode(json: String) = StudioWire.decode(json.encodeToByteArray())

    @Test fun sixCatalogTypesRoundtripAndSendTypedNumbers() {
        val rows = JsonArray()
        val boss = entry(StudioKind.MOB).copy(revision = 1)
        for (kind in StudioKind.entries) {
            val request = entry(kind).save(if (kind == StudioKind.DUNGEON) listOf(boss) else emptyList())
            assertEquals("save", request["op"].asString)
            assertEquals(1, request["v"].asInt)
            val row = request.getAsJsonObject("entry")
            assertEquals(0,row["revision"].asInt)
            row.addProperty("revision",1)
            for (field in kind.fields) {
                assertEquals(field.range != null, row.getAsJsonPrimitive(field.key).isNumber)
            }
            rows.add(row)
        }
        val reply = decode("""{"v":1,"ok":true,"op":"open","entries":$rows}""")
        assertEquals(StudioKind.entries.map { entry(it).copy(revision = 1) },reply.entries)
        assertEquals("open",reply.op)
    }

    @Test fun rejectMissingBossInvalidIdsNamesAndOutOfBoundsValues() {
        assertThrows(IllegalArgumentException::class.java) { entry(StudioKind.DUNGEON).save(emptyList()) }
        for (kind in StudioKind.entries) {
            val draft = entry(kind)
            val invalid = mutableListOf("name" to "§1", "name" to "a\r", "name" to " ", "id" to "1a", "id" to "a".repeat(33))
            for (field in kind.fields) invalid += field.key to (field.range?.let { (it.last+1).toString() } ?: "!")
            for (field in invalid) {
                assertThrows(IllegalArgumentException::class.java) { draft.copy(fields=draft.fields + field).validate() }
            }
        }
    }

    @Test fun giveSendsOnlyTheSavedKeyAndRevision() {
        for (kind in StudioKind.entries) {
            val draft = entry(kind)
            assertThrows(IllegalArgumentException::class.java) { draft.give() }
            val saved = draft.copy(revision=3)
            if (kind.sampleAllowed) {
                val request = saved.give()
                assertEquals(setOf("v","op","kind","id","revision"),request.keySet())
                assertEquals("give", request["op"].asString)
                assertEquals(3, request["revision"].asInt)
            } else assertThrows(IllegalArgumentException::class.java) { saved.give() }
        }
    }

    @Test fun enforceRevisionsDuplicatesAndSize() {
        val original = entry(StudioKind.ARMOR)
        val library = List(60) { entry(StudioKind.ARMOR,"armor$it").copy(revision=1) }
        val saved = library.first()
        for (draft in listOf(original, saved.copy(revision=0), saved.copy(revision=2))) {
            assertThrows(IllegalArgumentException::class.java) { draft.save(library) }
        }
        assertEquals(1,saved.save(library).getAsJsonObject("entry")["revision"].asInt)
    }

    @Test fun refuseMalformedAndOversizedReplies() {
        val body = entry(StudioKind.ITEM).save(emptyList()).getAsJsonObject("entry")
        body.addProperty("revision",1)
        val array = List(61) { i -> body.deepCopy().apply { addProperty("id","i$i") } }
        for (items in listOf("[$body,$body]",array.toString(),"[] trailing","[{}]","null")) {
            assertThrows(Exception::class.java) { decode("""{"v":1,"ok":true,"op":"save","entries":$items}""") }
        }
        body.addProperty("damage","1")
        assertThrows(Exception::class.java) { decode("""{"v":1,"ok":true,"op":"list","entries":[$body]}""") }
        assertThrows(Exception::class.java) { decode("""{"v":2,"ok":true,"op":"open","entries":[]}""") }
        assertThrows(Exception::class.java) { decode(" ".repeat(30001)) }
        val error = decode("""{"v":1,"ok":false,"error":"Stale revision"}""")
        assertEquals("Stale revision",error.error)
    }
}
