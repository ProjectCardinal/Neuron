package org.projectcardinal.neuron

import java.nio.file.*
import java.util.Properties
import java.util.zip.ZipFile

/** Metadata only. The download verifier still hashes packs before mounting. */
internal class PackIndex(private val file:Path) {
    private val counts=Properties()
    var scans=0;private set
    @Synchronized fun refresh(paths:List<Path>):Map<String,Int> {
        val result=mutableMapOf<String,Int>()
        val next=Properties()
        if(Files.isRegularFile(file) && Files.size(file)<524288)
            runCatching { Files.newInputStream(file).use { counts.load(it) } }
        for(p in paths) {
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)) continue
            runCatching {
                val stamp="${p.fileName}:${Files.size(p)}:${Files.getLastModifiedTime(p).toMillis()}"
                val count=counts.getProperty(stamp)?.toIntOrNull() ?: ZipFile(p.toFile()).use { zip ->
                    scans++
                    zip.stream().filter { !it.isDirectory && it.name.startsWith("assets/") }.count().toInt()
                }
                next[stamp]=count.toString()
                result[p.fileName.toString()]=count
            }
        }
        if(next!=counts) {
            Files.createDirectories(file.parent)
            Files.newOutputStream(file).use { next.store(it,null) }
            counts.clear(); counts.putAll(next)
        }
        return result
    }
}
