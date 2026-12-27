package org.projectcardinal.neuron;

import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** One handshake per configuration phase, including backend reconfiguration. */
final class Link {
    static final long TIMEOUT = TimeUnit.SECONDS.toNanos(15);
    private static final SecureRandom RANDOM = new SecureRandom();
    static final int VERSION = 2;
    static final int FEATURES = 7; // Mod inventory, resource packs, scenes.
    static final int HELLO_SIZE = 46;
    private static final long CONSENT_TIMEOUT = TimeUnit.SECONDS.toNanos(60);
    private final UUID player;
    private final Path directory;
    private Directory entry;
    private PublicKey offered;
    private byte[] challenge;
    private volatile long deadline = System.nanoTime() + TIMEOUT;
    private volatile boolean verified;

    Link(Directory entry, UUID player, Path directory) {
        this.entry = entry;
        this.player = player;
        this.directory = directory;
    }

    boolean expired(long now) { return !verified && now - deadline >= 0; }
    boolean verified() { return verified; }
    Directory entry() { return entry; }

    static String fingerprint(PublicKey key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getEncoded()));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    // A status ping is advisory. Only a fresh signed configuration exchange establishes trust.
    synchronized boolean offer(byte[] hello) throws GeneralSecurityException, IOException {
        if (offered != null || expired(System.nanoTime())) throw new IllegalStateException("Unexpected network hello");
        if (hello.length != HELLO_SIZE || hello[0] != VERSION || hello[1] != FEATURES) {
            throw new IOException("Incompatible ProjectCardinal network. Requires link v2 for 26.4.");
        }
        byte[] der = Arrays.copyOfRange(hello, 2, HELLO_SIZE);
        var candidate = KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(der));
        if (!Arrays.equals(der, candidate.getEncoded())) throw new IOException("Invalid network identity.");
        if (entry.pinned() && !entry.key().equals(candidate)) {
            throw new IOException("Network identity changed. Check with your host before using Edit > Forget trust.");
        }
        offered = candidate;
        if (!entry.pinned()) deadline = System.nanoTime() + CONSENT_TIMEOUT;
        return !entry.pinned();
    }

    String fingerprint() { return fingerprint(offered); }

    byte[] challengeFrame() {
        return ByteBuffer.allocate(33).put((byte) VERSION).put(begin()).array();
    }

    // Invoked only after approval or an exact match with the remembered identity.
    synchronized byte[] begin() {
        if (offered == null || challenge != null || verified || expired(System.nanoTime())) {
            throw new IllegalStateException("Unexpected link request");
        }
        deadline = System.nanoTime() + TIMEOUT;
        challenge = new byte[32];
        RANDOM.nextBytes(challenge);
        return challenge.clone();
    }

    synchronized boolean accept(byte[] proof) throws IOException, GeneralSecurityException {
        if (challenge == null || verified || expired(System.nanoTime()) || proof.length != 65 || proof[0] != VERSION) {
            return false;
        }
        String message = "projectcardinal:link/v2/26.4/07/" + player + "/" + HexFormat.of().formatHex(challenge);
        Signature verifier = Signature.getInstance("Ed25519");
        verifier.initVerify(offered);
        verifier.update(message.getBytes(StandardCharsets.US_ASCII));
        if (!verifier.verify(proof, 1, 64)) return false;
        if (!entry.pinned()) {
            Directory trusted = entry.withIdentity(offered);
            Directory.update(directory, entry, trusted);
            entry = trusted;
        }
        verified = true;
        return true;
    }

    boolean allowsPack(String url, String hash) {
        if (!verified || !hash.matches("[0-9a-f]{40}")) return false;
        try {
            URI uri = URI.create(url);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getRawUserInfo() == null && uri.getFragment() == null;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }
}
