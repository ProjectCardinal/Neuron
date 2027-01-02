package org.projectcardinal.neuron

import com.mojang.logging.LogUtils
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Local annotations have no effect on network trust. Nothing here goes in the handshake. */
internal data class CartridgeNotes(
    val favorite: Boolean = false,
    val tags: String = "",
    val floors: Set<Int> = emptySet()
)

internal class CartridgeLibrary(private val file: Path) {
    private val notes = mutableMapOf<String,CartridgeNotes>()
    init {
        if (Files.exists(file)) {
            if (Files.size(file) > MAX_BYTES) throw IOException("Library metadata too large.")
            for (line in Files.readAllLines(file)) {
                val fields = line.split('\t')
                if (fields.size != 4 || fields[1] !in listOf("0","1")) throw IOException("Malformed library.")
                val floors = if (fields[3].isEmpty()) emptySet() else fields[3].split(',').map {
                    it.toIntOrNull()?.takeIf { f -> f in 1..100 } ?: throw IOException("Invalid floor.")
                }.toSet()
                val entry = CartridgeNotes(fields[1]=="1", fields[2], floors)
                checkNotes(entry)
                notes[fields[0]] = entry
            }
        }
    }

    operator fun get(entry: Directory) = notes[entry.address()] ?: CartridgeNotes()

    fun sorted(servers: List<Directory>) = servers.sortedByDescending { this[it].favorite }

    fun filter(servers: List<Directory>, text: String): List<Directory> {
        val query = text.trim()
        if (query.isEmpty()) return servers
        val floor = FLOOR_QUERY.matchEntire(query)?.groupValues?.get(1)?.toIntOrNull()
        return servers.filter {
            val n = this[it]
            it.label.contains(query,true) || n.tags.contains(query,true) || (floor != null && floor in n.floors)
        }
    }

    fun save(entry: Directory, data: CartridgeNotes) {
        checkNotes(data)
        if (this[entry] == data) return
        val updated = notes.toMutableMap()
        if (data == CartridgeNotes()) updated.remove(entry.address()) else updated[entry.address()] = data
        val parent = Files.createDirectories(file.toAbsolutePath().parent)
        val temp = Files.createTempFile(parent,"cartridge-library-",".tmp")
        try {
            Files.write(temp,updated.map { (address,n) ->
                listOf(address,if(n.favorite) "1" else "0",n.tags,n.floors.sorted().joinToString(",")).joinToString("\t")
            })
            if (Files.size(temp) > MAX_BYTES) throw IOException("Cartridge library is full.")
            Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
            notes.clear()
            notes.putAll(updated)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    companion object {
        private const val MAX_BYTES = 512 * 1024
        private val FLOOR_QUERY = Regex("(?i)(?:floor\\s*|f|#)?(100|[1-9][0-9]?)")
        private val FLOOR_NAME = Regex("(?i)^(?:floor\\s*|f|#)?(100|[1-9][0-9]?)(?:\\b|$)")
        private fun checkNotes(n: CartridgeNotes) {
            if (n.tags.length > 64 || n.tags.any { it.isISOControl() || it == '§' } || n.floors.any { it !in 1..100 })
                throw IOException("Invalid local cartridge data.")
        }
        fun floor(label: String) = FLOOR_NAME.find(label.trim())?.groupValues?.get(1)?.toInt()
        private val visited = mutableSetOf<Int>()
        private var server: Directory? = null
        fun record(entry: Directory, label: String) {
            val number = floor(label) ?: return
            if (entry.address()!=server?.address()) visited.clear()
            server = entry
            visited += number
        }
        fun open() = CartridgeLibrary(DeckScreen.FILE.resolveSibling("neuron-library.tsv"))

        // Consolidate stage updates. Never read or write settings inside a play packet callback.
        fun flush() {
            val active = server ?: return
            try {
                val library = open()
                val saved = library[active]
                library.save(active,saved.copy(floors=saved.floors + visited))
            } catch (_: IOException) {
                LogUtils.getLogger().warn("Could not save cartridge history. Check config/neuron-library.tsv")
            } finally {
                server = null
                visited.clear()
            }
        }

        fun forget(entry: Directory) {
            CartridgeProfile.forget(entry.address())
            try { open().save(entry,CartridgeNotes()) }
            catch (_: IOException) { LogUtils.getLogger().warn("Could not clear cartridge notes. Check config/neuron-library.tsv") }
        }
    }
}
