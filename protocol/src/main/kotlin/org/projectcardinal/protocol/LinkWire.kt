package org.projectcardinal.protocol

import java.nio.ByteBuffer
import java.util.HexFormat
import java.util.UUID

/** Zero game dependencies. Both endpoints compile exactly this source. */
object LinkWire {
    const val VERSION = 2
    const val FEATURES = 7
    const val HELLO_SIZE = 46
    const val MAX_FRAME = 30_000
    const val MAX_REPORT = 900_000
    const val MAX_CHUNKS = 128
    const val PER_CHUNK = 16

    fun hello(key: ByteArray): ByteArray {
        require(key.size == 44)
        return byteArrayOf(VERSION.toByte(), FEATURES.toByte()) + key
    }

    fun accepts(bytes: ByteArray) = bytes.size == HELLO_SIZE &&
        bytes[0].toInt() == VERSION && bytes[1].toInt() == FEATURES

    fun challenge(bytes: ByteArray): ByteArray {
        require(bytes.size == 32)
        return byteArrayOf(VERSION.toByte()) + bytes
    }

    fun readChallenge(bytes: ByteArray): String {
        require(bytes.size == 33 && bytes[0].toInt() == VERSION)
        return HexFormat.of().formatHex(bytes, 1, 33)
    }

    fun message(player: UUID, nonce: ByteArray): ByteArray {
        require(nonce.size == 32)
        return "projectcardinal:link/v2/26.4/07/$player/${HexFormat.of().formatHex(nonce)}".toByteArray(Charsets.US_ASCII)
    }

    data class PanelRequest(val actionId: String, val requestId: String) {
        init {
            require(actionId == "player.profile.open" || actionId == "player.status.read")
            require(UUID.fromString(requestId).toString() == requestId)
        }
    }

    data class Chunk(val index: Int, val count: Int) {
        init {
            require(count in 1..MAX_CHUNKS && index in 0 until count)
        }
        fun frame(body: ByteArray): ByteArray {
            require(body.size in 2..MAX_FRAME-5)
            return ByteBuffer.allocate(body.size+5).put(1).putShort(index.toShort())
                .putShort(count.toShort()).put(body).array()
        }
        companion object {
            fun read(input: ByteBuffer): Chunk {
                require(input.remaining() in 7..MAX_FRAME && input.get().toInt() == 1)
                return Chunk(input.short.toInt(),input.short.toInt())
            }
        }
    }
}
