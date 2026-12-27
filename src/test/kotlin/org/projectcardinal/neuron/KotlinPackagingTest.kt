package org.projectcardinal.neuron

import com.google.gson.JsonParser
import java.util.jar.JarFile
import java.util.jar.JarInputStream
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KotlinPackagingTest {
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
