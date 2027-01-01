package org.projectcardinal.neuron
import org.junit.jupiter.api.*
import org.junit.jupiter.api.io.TempDir
import java.nio.file.*
import java.util.zip.*

class PackIndexTest {
    @Test fun changesOnly(@TempDir dir:Path) {
        fun pack(name:String,n:Int):Path {
            val p=dir.resolve(name)
            ZipOutputStream(Files.newOutputStream(p)).use { zip ->
                repeat(n) { zip.putNextEntry(ZipEntry("assets/cardinal/$it")); zip.closeEntry() }
            }
            return p
        }
        val paths=listOf(pack("one",1),pack("two",2))
        val file=dir.resolve("index")
        val a=PackIndex(file)
        Assertions.assertEquals(2,a.refresh(paths)["two"])
        val b=PackIndex(file)
        b.refresh(paths)
        Assertions.assertEquals(0,b.scans)
        pack("two",3)
        Assertions.assertEquals(3,b.refresh(paths)["two"])
        Assertions.assertEquals(1,b.scans)
    }
}
