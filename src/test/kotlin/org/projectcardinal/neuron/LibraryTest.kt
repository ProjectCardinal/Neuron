package org.projectcardinal.neuron

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class LibraryTest {
    @TempDir lateinit var temp: Path

    @Test fun normalizedDuplicatesReturnTheStoredEntryWithoutOverwriting() {
        val path = temp.resolve("servers.txt")
        val stored = Directory.fromForm("Home","  EXAMPLE.test.:25565  ")
        Directory.update(path,null,stored)
        val before = Files.readString(path)
        val duplicate = assertThrows(Directory.Duplicate::class.java) {
            Directory.update(path,null,Directory.fromForm("Other","example.TEST"))
        }
        assertEquals(stored,duplicate.existing)
        assertEquals(before,Files.readString(path))
        Directory.update(path,null,Directory.fromForm("Port","example.test:24444"))
        assertEquals(2,Directory.load(path).size)
        assertThrows(IOException::class.java) { Directory.fromForm("Bad","example.test..") }
    }

    @Test fun localPinsAreStableAcrossReloadAndIndependentOfTrust() {
        val path = temp.resolve("notes")
        val a = Directory.fromForm("A","a.test")
        val b = Directory.fromForm("B","b.test")
        val c = Directory.fromForm("C","c.test")
        val d = Directory.fromForm("D","d.test")
        val all = listOf(a,b,c,d)
        val notes = CartridgeLibrary(path)
        notes.save(d,CartridgeNotes(true))
        notes.save(b,CartridgeNotes(true))
        assertEquals(listOf(b,d,a,c),CartridgeLibrary(path).sorted(all))
        assertEquals(listOf(d,b,c,a),notes.sorted(all.reversed()))
        notes.save(d,CartridgeNotes())
        assertEquals(listOf(b,a,c,d),CartridgeLibrary(path).sorted(all))
        assertFalse(b.pinned())
        assertTrue(notes[b.edited("New label","b.test")].favorite)
        assertFalse(notes[b.edited("New","b.test:24444")].favorite)
    }

    @Test fun filterByDisplayNameTagAndKnownFloor() {
        val path = temp.resolve("notes")
        val a = Directory.fromForm("Home","a.test")
        val b = Directory.fromForm("Cave","b.test")
        val all = listOf(a,b)
        val num = requireNotNull(CartridgeLibrary.floor("Floor 99   /   Cinder"))
        assertEquals(99,num)
        assertNull(CartridgeLibrary.floor("Floor 101"))
        val original = CartridgeNotes(tags="friends, arena",floors=setOf(num))
        CartridgeLibrary(path).save(b,original)
        val notes = CartridgeLibrary(path)
        assertEquals(listOf(a),notes.filter(all,"  hoME "))
        for (query in listOf("friEnds","arena","f99","Floor 99","#99","99"))
            assertEquals(listOf(b),notes.filter(all,query))
        assertTrue(notes.filter(all,"Floor 9").isEmpty())
        assertEquals(all,notes.filter(all,""))
        assertThrows(IOException::class.java) { notes.save(b,CartridgeNotes(tags="bad\nvalue")) }
        assertEquals(original,CartridgeLibrary(path)[b])
    }
}
