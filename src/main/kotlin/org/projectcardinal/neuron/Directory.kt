package org.projectcardinal.neuron

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.KeyFactory
import java.security.PublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.*

@JvmRecord
data class Directory(val label: String, val host: String, val port: Int, val key: PublicKey?) {
    class Duplicate(val existing: Directory) : IOException("This server is already in Cartridges.")
    fun address(): String = "$host:$port"

    fun pinned(): Boolean = key != null

    fun pin(): String = key?.let { Base64.getEncoder().encodeToString(it.encoded) }.orEmpty()

    fun edited(label: String, endpoint: String): Directory {
        val next = fromForm(label, endpoint)
        return if (address() == next.address()) next.withIdentity(key) else next
    }

    fun withIdentity(identity: PublicKey?): Directory = copy(key = identity)

    companion object {
        private val MAX_BYTES = 16384

        @JvmStatic
        fun fromForm(label: String, endpoint: String): Directory {
            val value = endpoint.trim()
            return parse(label.trim(), if (':' in value) value else "$value:25565", "")
        }

        private fun parse(label: String, endpoint: String, pin: String): Directory {
            if (!label.matches(Regex("[a-zA-Z0-9 ._-]{1,24}")) || label.isBlank()) {
                throw IOException("Use 1-24 letters, numbers, spaces, dots, - or _.")
            }
            if (!endpoint.matches(Regex("[A-Za-z0-9.-]{1,253}:[1-9][0-9]{0,4}"))) {
                throw IOException("Use a hostname or IPv4 address and optional port.")
            }
            val address = endpoint.split(":")
            val host = address[0].lowercase(Locale.ROOT).removeSuffix(".")
            val port = address[1].toInt()
            for (part in host.split(".")) {
                if (part.isEmpty() || part.length > 63 || part.startsWith("-") || part.endsWith("-")) {
                    throw IOException("Invalid host")
                }
            }
            if (port > 65535) throw IOException("Port must be between 1 and 65535.")
            val key = (if (pin.isEmpty()) null else KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(pin))))
            return Directory(label, host, port, key)
        }

        @JvmStatic
        fun load(file: Path): List<Directory> = read(file, ArrayList())

        private fun read(file: Path, lines: MutableList<String>): List<Directory> {
            if (Files.notExists(file)) return listOf()
            if (Files.size(file) > MAX_BYTES) throw IOException("Directory too large")
            lines.addAll(Files.readAllLines(file))
            val entries = ArrayList<Directory>()
            val addresses = HashSet<String>()
            for (line in lines) {
                if (line.isBlank() || line.trimStart().startsWith("#")) continue
                val fields = line.split("|")
                if (fields.size != 2 && fields.size != 3) throw IOException("Invalid server entry")
                val entry = parse(fields[0], fields[1], (if (fields.size == 2) "" else fields[2]))
                if (!addresses.add(entry.address())) throw IOException("Duplicate server address")
                entries.add(entry)
            }
            return entries.toList()
        }

        // Preserve operator comments and refuse stale edits. A null replacement removes one row.
        @JvmStatic
        fun update(file: Path, original: Directory?, replacement: Directory?) {
            val lines = ArrayList<String>()
            val entries = read(file, lines)
            if (replacement != null) entries.find { it != original && it.address() == replacement.address() }
                ?.let { throw Duplicate(it) }
            var row = lines.size
            if (original != null) {
                var index = entries.indexOf(original)
                if (index < 0) throw IOException("Server changed. Reopen Cartridges.")
                row = 0
                while (row < lines.size) {
                    val line = lines[row]
                    if (!line.isBlank() && !line.trimStart().startsWith("#") && index-- == 0) break
                    row++
                }
                lines.removeAt(row)
            }
            if (replacement != null) {
                lines.add(
                    row,
                    replacement.label + "|" + replacement.address() + ((if (replacement.pinned()) "|" + replacement.pin() else ""))
                )
            }
            val parent = file.toAbsolutePath().getParent()
            Files.createDirectories(parent)
            val temp = Files.createTempFile(parent, "neuron-servers-", ".tmp")
            try {
                Files.write(temp, lines)
                if (Files.size(temp) > MAX_BYTES) throw IOException("Server directory is full.")
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(temp)
            }
        }
    }
}
