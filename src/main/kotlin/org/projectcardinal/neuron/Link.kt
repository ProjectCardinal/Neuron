package org.projectcardinal.neuron

import java.io.IOException
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.security.*
import java.security.spec.X509EncodedKeySpec
import java.util.Arrays
import java.util.HexFormat
import java.util.UUID
import java.util.concurrent.TimeUnit

/** One handshake per configuration phase, including backend reconfiguration. */
class Link(private var entry: Directory, private val player: UUID, private val directory: Path) {
    private var offered: PublicKey? = null
    private var challenge: ByteArray? = null
    @Volatile private var deadline: Long = System.nanoTime() + TIMEOUT
    @Volatile private var verified = false

    fun expired(now: Long): Boolean = !verified && now - deadline >= 0

    fun verified(): Boolean = verified

    fun entry(): Directory = entry

    // A status ping is advisory. Only a fresh signed configuration exchange establishes trust.
    @Synchronized
    fun offer(hello: ByteArray): Boolean {
        if (offered != null || expired(System.nanoTime())) throw IllegalStateException("Unexpected network hello")
        if (hello.size != HELLO_SIZE || hello[0].toInt() != VERSION || hello[1].toInt() != FEATURES) {
            throw IOException("Incompatible ProjectCardinal network. Requires link v2 for 26.4.")
        }
        val der = Arrays.copyOfRange(hello, 2, HELLO_SIZE)
        val candidate = KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(der))
        if (!Arrays.equals(der, candidate.encoded)) throw IOException("Invalid network identity.")
        if (entry.pinned() && entry.key != candidate) {
            throw IOException("Network identity changed. Check with your host before using Edit > Forget trust.")
        }
        offered = candidate
        if (!entry.pinned()) deadline = System.nanoTime() + CONSENT_TIMEOUT
        return !entry.pinned()
    }

    fun fingerprint(): String = fingerprint(checkNotNull(offered))

    fun challengeFrame(): ByteArray = ByteBuffer.allocate(33).put(VERSION.toByte()).put(begin()).array()

    // Invoked only after approval or an exact match with the remembered identity.
    @Synchronized
    fun begin(): ByteArray {
        if (offered == null || challenge != null || verified || expired(System.nanoTime())) {
            throw IllegalStateException("Unexpected link request")
        }
        deadline = System.nanoTime() + TIMEOUT
        val nonce = ByteArray(32).also(RANDOM::nextBytes)
        challenge = nonce
        return nonce.copyOf()
    }

    @Synchronized
    fun accept(proof: ByteArray): Boolean {
        val nonce = challenge ?: return false
        val key = offered ?: return false
        if (verified || expired(System.nanoTime()) || proof.size != 65 || proof[0].toInt() != VERSION) {
            return false
        }
        val message = "projectcardinal:link/v2/26.4/07/" + player + "/" + HexFormat.of().formatHex(nonce)
        val verifier = Signature.getInstance("Ed25519")
        verifier.initVerify(key)
        verifier.update(message.toByteArray(StandardCharsets.US_ASCII))
        if (!verifier.verify(proof, 1, 64)) return false
        if (!entry.pinned()) {
            val trusted = entry.withIdentity(key)
            Directory.update(directory, entry, trusted)
            entry = trusted
        }
        verified = true
        return true
    }

    fun allowsPack(url: String, hash: String): Boolean {
        if (!verified || !hash.matches(Regex("[0-9a-f]{40}"))) return false
        try {
            val uri = URI.create(url)
            return "https".equals(uri.getScheme(), ignoreCase = true) && uri.getHost() != null && uri.getRawUserInfo() == null && uri.getFragment() == null
        } catch (invalid: IllegalArgumentException) {
            return false
        }
    }

    companion object {
        @JvmField val TIMEOUT: Long = TimeUnit.SECONDS.toNanos(15L)
        private val RANDOM: SecureRandom = SecureRandom()
        const val VERSION = 2
        const val FEATURES = 7
        // Mod inventory, resource packs, scenes.
        const val HELLO_SIZE = 46
        private val CONSENT_TIMEOUT: Long = TimeUnit.SECONDS.toNanos(60L)

        @JvmStatic
        fun fingerprint(key: PublicKey): String {
            try {
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.encoded))
            } catch (impossible: NoSuchAlgorithmException) {
                throw AssertionError(impossible)
            }
        }
    }
}
