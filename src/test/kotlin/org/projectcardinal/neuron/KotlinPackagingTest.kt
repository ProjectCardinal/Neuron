package org.projectcardinal.neuron

import com.google.gson.JsonParser
import java.util.jar.JarFile
import javax.imageio.ImageIO
import org.junit.jupiter.api.Assertions.assertEquals
import java.util.jar.JarInputStream
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KotlinPackagingTest {
    @Test
    fun eachThemeHasItsOwnPanoramaAtTheExpectedResolution() {
        JarFile(System.getProperty("neuron.clientJar")).use { client ->
            val images = Theme.entries.map { theme ->
                val path = "assets/neuron/textures/gui/${theme.name.lowercase()}.png"
                val entry = requireNotNull(client.getJarEntry(path)) { path }
                val image = client.getInputStream(entry).use { ImageIO.read(it) }
                assertEquals(640, image.width, path)
                assertEquals(360, image.height, path)
                entry.crc
            }
            assertEquals(Theme.entries.size, images.distinct().size)
        }
    }

    @Test
    fun fabricCanLoadTheRuntimeFromTheClientJar() {
        JarFile(System.getProperty("neuron.clientJar")).use { client ->
            val metadata = client.getInputStream(client.getJarEntry("fabric.mod.json")).bufferedReader().use {
                JsonParser.parseReader(it).asJsonObject
            }
            val runtime = metadata.getAsJsonArray("jars")
                .map { it.asJsonObject["file"].asString }
                .single { it.startsWith("META-INF/jars/kotlin-stdlib-") }
            JarInputStream(client.getInputStream(client.getJarEntry(runtime))).use { jar ->
                val files = generateSequence { jar.nextJarEntry?.name }.toSet()
                assertTrue("fabric.mod.json" in files)
                assertTrue("kotlin/jvm/internal/Intrinsics.class" in files)
            }
        }
    }
}
