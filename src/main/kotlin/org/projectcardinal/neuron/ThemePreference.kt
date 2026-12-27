package org.projectcardinal.neuron

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale

class ThemePreference {
    private lateinit var file: Path
    private var selection: Theme? = null

    fun current(): Theme = selection ?: Theme.NEURON

    fun needsChoice(): Boolean = selection == null

    fun load(config: Path) {
        file = config.resolve("neuron-theme.txt")
        selection = try {
            if (Files.isRegularFile(file) && Files.size(file) <= 64) {
                val saved = Files.readString(file).trim()
                Theme.entries.find { it.name.equals(saved, ignoreCase = true) }
            } else null
        } catch (_: IOException) {
            null
        }
    }

    fun useForSession(choice: Theme) {
        selection = choice
    }

    fun save(choice: Theme) {
        Files.createDirectories(file.parent)
        val tmp = Files.createTempFile(file.parent, "neuron-theme-", ".tmp")
        try {
            Files.writeString(tmp, choice.name.lowercase(Locale.ROOT) + "\n")
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING)
            selection = choice
        } finally {
            Files.deleteIfExists(tmp)
        }
    }

    companion object {
        @JvmField val CLIENT: ThemePreference = ThemePreference()

        @JvmStatic
        fun theme(): Theme = CLIENT.current()
    }
}
