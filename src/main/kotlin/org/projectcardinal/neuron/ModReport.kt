package org.projectcardinal.neuron

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.nio.ByteBuffer
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier

/** Only public mod metadata. Never inspect installation paths, files or settings. */
@JvmRecord
data class ModReport(val bytes: ByteArray) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<ModReport> = TYPE

    companion object {
        @JvmField val TYPE = CustomPacketPayload.Type<ModReport>(
            Identifier.fromNamespaceAndPath("projectcardinal", "mods")
        )
        @JvmField val CODEC: StreamCodec<FriendlyByteBuf, ModReport> = StreamCodec.of(
            { buf, report -> buf.writeBytes(report.bytes) },
            { buf ->
                // The integrated floor fixture uses the same serverbound registry as the client.
                require(buf.readableBytes() in 7..30_000) { "Invalid mod frame size" }
                ModReport(ByteArray(buf.readableBytes()).also { buf.readBytes(it) })
            }
        )

        @JvmStatic
        fun collect(): List<ModReport> {
            val entries = FabricLoader.getInstance().allMods.map { mod ->
                val metadata = mod.metadata
                Inventory.Entry(metadata.id, metadata.name, metadata.version.friendlyString)
            }
            return Inventory.frames(entries).map(::ModReport)
        }
    }
}

object Inventory {
    @JvmRecord
    data class Entry(val id: String, val name: String, val version: String)

    private val JSON: Gson = GsonBuilder().disableHtmlEscaping().create()

    private val modId = Regex("[a-z][a-z0-9_-]{0,63}")

    @JvmStatic
    fun frames(mods: List<Entry>): List<ByteArray> {
        require(mods.size in 1..2048) { "Invalid mod count" }
        for ((id, name, version) in mods) {
            require(
                modId.matches(id) && name.isNotBlank() && name.length <= 128 &&
                    version.isNotBlank() && version.length <= 128
            ) { "Invalid mod metadata" }
        }

        val chunks = mods.sortedBy { it.id }.chunked(16)
        return chunks.mapIndexed { index, entries ->
            val body = JSON.toJson(entries).toByteArray()
            ByteBuffer.allocate(5 + body.size)
                .put(1)
                .putShort(index.toShort())
                .putShort(chunks.size.toShort())
                .put(body)
                .array()
        }
    }
}
