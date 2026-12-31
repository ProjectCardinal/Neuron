package org.projectcardinal.neuron;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DirectoryTest {
    @TempDir Path temp;

    @Test void twoFieldEditorPreservesTrustOnlyForTheSameEndpoint() throws Exception {
        Path file = temp.resolve("config/neuron-servers.txt");
        Directory draft = Directory.fromForm("Horizon", " PLAY.example.org ");
        assertFalse(draft.pinned());
        assertEquals("play.example.org:25565", draft.address());
        Directory.update(file, null, draft);
        assertEquals(List.of(draft), Directory.load(file));

        var publicKey = KeyPairGenerator.getInstance("Ed25519").generateKeyPair().getPublic();
        assertEquals("Horizon|play.example.org:25565", Files.readString(file).strip());
        Directory trusted = draft.withIdentity(publicKey);
        Directory.update(file, draft, trusted);
        Directory renamed = Directory.load(file).getFirst().edited("Horizon 2", "PLAY.EXAMPLE.ORG");
        assertEquals(publicKey, renamed.key());
        assertFalse(renamed.edited("Horizon 2", "play.example.org:25566").pinned());
        assertFalse(renamed.edited("Horizon 2", "different.example.org").pinned());
        Directory.update(file, trusted, renamed);
        Directory.update(file, renamed, null);
        assertTrue(Directory.load(file).isEmpty());
    }

    @Test void preservesCommentsOrderAndRejectsDuplicatesOrStaleEdits() throws Exception {
        Path file = temp.resolve("servers");
        Files.writeString(file, "# Operator notes\n\nA|one.test:25565|\n# Local\n");
        Directory a = Directory.load(file).getFirst();
        Directory b = Directory.fromForm("B", "two.test:1234");
        Directory.update(file, null, b);
        Directory renamed = Directory.fromForm("New", b.address());
        Directory.update(file, b, renamed);
        assertEquals(List.of(a, renamed), Directory.load(file));
        assertEquals("# Local", Files.readAllLines(file).get(3));
        String before = Files.readString(file);
        assertThrows(IOException.class, () -> Directory.update(file, b, null));
        assertThrows(IOException.class, () -> Directory.update(file, null,
                Directory.fromForm("Other", "ONE.TEST")));
        assertThrows(IOException.class, () -> Directory.update(file, a, renamed));
        assertEquals(before, Files.readString(file));
    }

    @Test void invalidFilesAndFormFieldsFailWithoutOverwriting() throws Exception {
        Path file = temp.resolve("servers");
        Files.writeString(file, "bad row\n");
        Directory entry = Directory.fromForm("Test", "localhost");
        assertThrows(IOException.class, () -> Directory.update(file, null, entry));
        assertEquals("bad row\n", Files.readString(file));
        assertThrows(IOException.class, () -> Directory.fromForm("Bad|line", "localhost"));
        for (String address : List.of("", "host:0", "host:99999", "host:abc", "https://host", "a..b")) {
            assertThrows(IOException.class, () -> Directory.fromForm("Test", address));
        }
    }
}
