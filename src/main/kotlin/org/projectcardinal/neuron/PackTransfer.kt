package org.projectcardinal.neuron

import com.google.common.hash.HashCode
import com.google.common.hash.HashFunction
import net.minecraft.util.HttpUtil
import java.io.*
import java.net.*
import java.nio.file.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Only called for offers accepted by Link. A partial file is never mounted. */
object PackTransfer {
    private val offers = ConcurrentHashMap<String,String>()
    private val workers = AtomicInteger()
    val busy get() = workers.get() > 0
    @Volatile var paused = false
    @Volatile var received = 0L

    fun allow(id: String, hash: String, url: String) {
        if (offers.size >= 256) offers.clear()
        offers["$id/$hash"] = url
    }
    fun reset() { paused = false; offers.clear() }

    @JvmStatic fun download(dir: Path, url: URL, headers: Map<String,String>, fn: HashFunction,
        expected: HashCode?, limit: Int, proxy: Proxy, listener: HttpUtil.DownloadProgressListener): Path? {
        if (expected == null || url.protocol != "https" ||
            offers["${dir.fileName}/$expected"] != url.toString()) return null
        workers.incrementAndGet()
        received = 0
        listener.requestStart()
        var success = false
        try {
            return receive(dir,url,headers,fn,expected,limit,proxy,listener).also { success=true }
        } catch (e: IOException) {
            throw UncheckedIOException("Cartridge download incomplete",e)
        } finally {
            if (workers.decrementAndGet()==0) paused=false
            listener.requestFinished(success)
        }
    }

    @Synchronized internal fun receive(dir: Path, url: URL, headers: Map<String,String>, fn: HashFunction,
        expected: HashCode, limit: Int, proxy: Proxy, listener: HttpUtil.DownloadProgressListener): Path {
        Files.createDirectories(dir)
        val dest = dir.resolve(expected.toString())
        val part = dir.resolve("$expected.part")
        if (listOf(dir,part,dest).any { Files.isSymbolicLink(it) }) throw IOException("Invalid cache path")
        fun verified(file: Path) = Files.isRegularFile(file) && Files.size(file)<=limit &&
            com.google.common.io.Files.asByteSource(file.toFile()).hash(fn) == expected
        if (verified(dest)) return dest
        fun finish(): Path = Files.move(part,dest,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
        if (verified(part)) return finish()
        var offset = if (Files.isRegularFile(part)) Files.size(part).takeIf { it in 1L until limit } ?: 0L else 0L
        // On invalid range responses or a damaged prefix, retry once from byte zero.
        var retries = 1
        while (retries-- >= 0) {
            val c = url.openConnection(proxy) as HttpURLConnection
            try {
                c.connectTimeout=15000
                c.readTimeout=30000
                c.instanceFollowRedirects=true
                headers.forEach(c::setRequestProperty)
                c.setRequestProperty("Accept-Encoding","identity")
                if (offset>0) c.setRequestProperty("Range","bytes=$offset-")
                val size = when(c.responseCode) {
                    200 -> { offset=0; c.contentLengthLong }
                    206 -> {
                        val range = Regex("bytes (\\d+)-(\\d+)/(\\d+)").matchEntire(c.getHeaderField("Content-Range").orEmpty())
                            ?.groupValues?.drop(1)?.map { it.toLongOrNull() ?: -1L }
                        if (offset==0L || range==null || range[0]!=offset || range[2]<=offset || range[1]!=range[2]-1) {
                            offset=0; continue
                        }
                        range[2]
                    }
                    416 -> { offset=0; continue }
                    else -> throw IOException("Pack request failed (${c.responseCode})")
                }
                if (size>limit) throw IOException("Pack too large")
                listener.downloadStart(if (size<0) java.util.OptionalLong.empty() else java.util.OptionalLong.of(size))
                var n=offset
                c.inputStream.use { input ->
                    Files.newOutputStream(part,StandardOpenOption.CREATE,StandardOpenOption.WRITE,
                        if(offset>0) StandardOpenOption.APPEND else StandardOpenOption.TRUNCATE_EXISTING).use { out ->
                        val bytes=ByteArray(65536)
                        while(true) {
                            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
                            if (paused) break
                            val count=input.read(bytes)
                            if (count<0) break
                            n+=count
                            if (n>limit || size>=0 && n>size) throw IOException("Excess pack data")
                            out.write(bytes,0,count)
                            received=n
                            listener.downloadedBytes(n)
                        }
                    }
                }
                if (paused) {
                    c.disconnect()
                    val deadline=System.nanoTime()+300_000_000_000L
                    while(paused) {
                        if(System.nanoTime()>=deadline) throw IOException("Reconnect to resume paused pack")
                        Thread.sleep(100)
                    }
                    offset=n
                    retries++
                    continue
                }
                if ((size<0 || size==n) && verified(part)) return finish()
                Files.deleteIfExists(part)
                if(offset==0L) break
                offset=0
            } finally { c.disconnect() }
        }
        throw IOException("Incomplete pack or checksum mismatch")
    }
}
