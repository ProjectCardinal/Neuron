package org.projectcardinal.neuron

import com.google.common.hash.Hashing
import com.sun.net.httpserver.HttpServer
import net.minecraft.util.HttpUtil
import org.junit.jupiter.api.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.io.TempDir
import java.io.IOException
import java.net.*
import java.nio.file.*
import java.util.OptionalLong

class PackTransferTest {
    @TempDir lateinit var dir:Path
    private val body=ByteArray(200000){ (it%127).toByte() }
    private val fn=Hashing.sha256()
    private val expected=fn.hashBytes(body)
    private val ranges=mutableListOf<String?>()
    private var ignore=false
    private var pause=false
    private lateinit var server:HttpServer
    private val progress=object:HttpUtil.DownloadProgressListener {
        override fun requestStart() {}
        override fun requestFinished(success:Boolean) {}
        override fun downloadStart(size:OptionalLong) {}
        override fun downloadedBytes(n:Long) {
            if(pause) {
                pause=false
                PackTransfer.paused=true
                Thread.startVirtualThread { Thread.sleep(250); PackTransfer.paused=false }
            }
        }
    }
    @BeforeEach fun setup() {
        server=HttpServer.create(InetSocketAddress("127.0.0.1",0),0)
        server.createContext("/") { req ->
            val header=req.requestHeaders.getFirst("Range")
            ranges.add(header)
            val offset=if(ignore || header==null) 0 else header.substringAfter('=').dropLast(1).toInt()
            if(offset>0) req.responseHeaders.add("Content-Range","bytes $offset-${body.lastIndex}/${body.size}")
            req.sendResponseHeaders(if(offset>0) 206 else 200,(body.size-offset).toLong())
            runCatching { req.responseBody.use { it.write(body,offset,body.size-offset) } }
        }
        server.start()
    }
    @AfterEach fun close() { server.stop(0); PackTransfer.reset() }
    private fun get(limit:Int=body.size)=PackTransfer.receive(dir,URI.create("http://127.0.0.1:${server.address.port}/").toURL(),
        emptyMap(),fn,expected,limit,Proxy.NO_PROXY,progress)
    @Test fun resumesAndReusesVerifiedFile() {
        Files.write(dir.resolve("$expected.part"),body.copyOf(777))
        repeat(2) { assertArrayEquals(body,Files.readAllBytes(get())) }
        assertEquals(listOf("bytes=777-"),ranges)
    }
    @Test @Timeout(10) fun pauseReopensAtCheckpoint() {
        pause=true
        assertArrayEquals(body,Files.readAllBytes(get()))
        assertEquals(2,ranges.size)
        assertTrue(ranges.last()!!.startsWith("bytes="))
    }
    @Test fun corruptPrefixRetries() {
        Files.write(dir.resolve("$expected.part"),ByteArray(99))
        assertArrayEquals(body,Files.readAllBytes(get()))
        assertEquals(listOf("bytes=99-",null),ranges)
    }
    @Test fun rangeIgnoredStartsOver() {
        ignore=true
        Files.write(dir.resolve("$expected.part"),ByteArray(13))
        assertArrayEquals(body,Files.readAllBytes(get()))
        assertEquals(1,ranges.size)
    }
    @Test fun neverPromoteOversizedOrCorrupt() {
        assertThrows(IOException::class.java) { get(300) }
        body[99]=1
        assertThrows(IOException::class.java) { get() }
        assertFalse(Files.exists(dir.resolve(expected.toString())))
    }
    @Test fun maintenanceExpires() {
        val v=Visit()
        v["news"]="Hello [maintenance:1800000000-1800000100]"
        assertTrue(v.news(1800000010).startsWith("Maintenance"))
        assertEquals("Hello",v.news(1800000200))
        v["scale"]="999"; assertEquals(125,v.magnification())
    }
}
