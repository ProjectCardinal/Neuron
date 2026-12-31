package org.projectcardinal.neuron;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.*;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class LinkTest {
    private static final String PACK = "https://cdn.example.org/pack.zip";
    private static final String HASH = "ab".repeat(20);
    private final KeyPair keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    private final UUID player = UUID.randomUUID();
    @TempDir Path temp;
    private Path file;
    private Directory draft;

    LinkTest() throws GeneralSecurityException {}

    @org.junit.jupiter.api.BeforeEach void setup() throws Exception {
        file = temp.resolve("directory.txt");
        draft = Directory.fromForm("Home", "localhost");
        Directory.update(file, null, draft);
    }

    private byte[] hello(KeyPair pair) {
        return java.nio.ByteBuffer.allocate(46).put((byte) 2).put((byte) 7)
                .put(pair.getPublic().getEncoded()).array();
    }

    private byte[] sign(UUID uuid, byte[] challenge) throws GeneralSecurityException {
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(keys.getPrivate());
        String text = "projectcardinal:link/v2/26.4/07/" + uuid + "/" + HexFormat.of().formatHex(challenge);
        signer.update(text.getBytes(StandardCharsets.US_ASCII));
        return java.nio.ByteBuffer.allocate(65).put((byte) 2).put(signer.sign()).array();
    }

    @Test void firstApprovalPersistsOnlyAfterProofAndSurvivesBackendSwitches() throws Exception {
        Link first = new Link(draft, player, file);
        assertThrows(IllegalStateException.class, first::begin);
        assertTrue(first.offer(hello(keys)));
        assertThrows(IllegalStateException.class, () -> first.offer(hello(keys)));
        assertFalse(first.expired(System.nanoTime() + Link.TIMEOUT));
        assertEquals(draft, Directory.load(file).getFirst());
        byte[] nonce = first.begin();
        assertEquals(32, nonce.length);
        assertThrows(IllegalStateException.class, first::begin);
        assertEquals(draft, Directory.load(file).getFirst());
        byte[] proof = sign(player, nonce);
        assertTrue(first.accept(proof));
        assertFalse(first.accept(proof));
        assertEquals(keys.getPublic(), first.entry().key());
        assertEquals(first.entry(), Directory.load(file).getFirst());
        for (Directory saved : new Directory[]{first.entry(), Directory.load(file).getFirst()}) {
            Link next = new Link(saved, player, file);
            assertFalse(next.offer(hello(keys)), "no new prompt on a floor switch or restart");
            byte[] fresh = next.begin();
            assertFalse(next.accept(proof));
            assertFalse(next.verified());
            assertTrue(next.expired(System.nanoTime() + Link.TIMEOUT));
            assertTrue(next.accept(sign(player, fresh)));
        }
    }

    @Test void failsClosedForWrongIdentityWrongPlayerAndStaleDirectory() throws Exception {
        Link wrong = new Link(draft, player, file);
        wrong.offer(hello(keys));
        assertFalse(wrong.accept(sign(UUID.randomUUID(), wrong.begin())));
        assertFalse(wrong.accept(new byte[5]));
        assertFalse(wrong.verified());
        assertFalse(Directory.load(file).getFirst().pinned());
        Link stale = new Link(draft, player, file);
        stale.offer(hello(keys));
        byte[] proof = sign(player, stale.begin());
        var replacement = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        Directory saved = draft.withIdentity(replacement.getPublic());
        Directory.update(file, draft, saved);
        assertThrows(IOException.class, () -> stale.accept(proof));
        assertFalse(stale.verified());
        Link changed = new Link(saved, player, file);
        assertThrows(IOException.class, () -> changed.offer(hello(keys)));
        assertThrows(IllegalStateException.class, changed::begin);
        assertEquals(saved, Directory.load(file).getFirst());
        assertFalse(changed.allowsPack(PACK, HASH));
    }

    @Test void rejectsIncompatibleHellosAndRequiresProofOfAdvertisedIdentity() throws Exception {
        for (int index : new int[]{0, 1, 2}) {
            var hello = hello(keys);
            hello[index] = 0;
            var link = new Link(draft, player, file);
            assertThrows(Exception.class, () -> link.offer(hello));
            assertThrows(IllegalStateException.class, link::begin);
        }
        var link = new Link(draft, player, file);
        link.offer(hello(KeyPairGenerator.getInstance("Ed25519").generateKeyPair()));
        assertFalse(link.accept(sign(player, link.begin())));
        assertFalse(Directory.load(file).getFirst().pinned());
    }

    @Test void advisoryStatusNeverGrantsTrust() {
        var trusted = draft.withIdentity(keys.getPublic());
        String marker = "ProjectCardinal/2/" + Link.fingerprint(keys.getPublic());
        assertEquals(NetworkStatus.NEW, NetworkStatus.advertised(draft, marker, true));
        assertEquals(NetworkStatus.READY, NetworkStatus.advertised(trusted, marker, true));
        assertEquals(NetworkStatus.CHANGED, NetworkStatus.advertised(trusted, "ProjectCardinal/2/" + "0".repeat(64), true));
        assertEquals(NetworkStatus.OUTDATED, NetworkStatus.advertised(trusted, marker, false));
        assertEquals(NetworkStatus.INCOMPATIBLE, NetworkStatus.advertised(trusted, "Vanilla", true));
        assertFalse(draft.pinned());
    }

    @Test void gatesResourcePackOffers() throws Exception {
        Link link = new Link(draft, player, file);
        link.offer(hello(keys));
        assertFalse(link.allowsPack(PACK, HASH));
        assertTrue(link.accept(sign(player, link.begin())));
        assertTrue(link.allowsPack(PACK, HASH));
        assertFalse(link.allowsPack(PACK, ""));
        assertFalse(link.allowsPack(PACK, "g".repeat(40)));
        for (String bad : new String[]{"http://example.org", "file:///test", "https://user@example.org", "bad url"}) {
            assertFalse(link.allowsPack(bad, HASH));
        }
    }

    @Test void validatesEntireDirectory(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("servers");
        assertTrue(Directory.load(file).isEmpty());
        String pin = Base64.getEncoder().encodeToString(keys.getPublic().getEncoded());
        String row = "Local|LOCALHOST:25565|" + pin;
        Files.writeString(file, "# Node\n" + row);
        assertEquals(new Directory("Local", "localhost", 25565, keys.getPublic()), Directory.load(file).getFirst());
        for (String bad : new String[]{row, "B|example.org:65536|" + pin, "C|bad/url:123|" + pin}) {
            Files.writeString(file, row + "\n" + bad);
            assertThrows(IOException.class, () -> Directory.load(file));
        }
        Files.writeString(file, "Bad|localhost:25565|AAAA");
        assertThrows(GeneralSecurityException.class, () -> Directory.load(file));
    }
}
