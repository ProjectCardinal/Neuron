package org.projectcardinal.neuron;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BundledModsTest {
    // Published SHA-512 for https://modrinth.com/mod/no-chat-restrictions/version/zF8Tc7MC
    private static final String SHA512 =
            "43e938803596ad278ef650f566f851098df4aff7080347e17383a8ab9a70bbac"
            + "56473f3e7e286b5375726544bfb16830ae9bc7b23f8c031cda07809579ea78c4";

    @Test void fabricCanDiscoverTheUnmodifiedChatMod() throws IOException, NoSuchAlgorithmException {
        try (var jar = new JarFile(System.getProperty("neuron.clientJar"));
             var metadata = new InputStreamReader(jar.getInputStream(jar.getJarEntry("fabric.mod.json")),
                     StandardCharsets.UTF_8)) {
            var nested = JsonParser.parseReader(metadata).getAsJsonObject().getAsJsonArray("jars");
            assertNotNull(nested);
            var paths = nested.asList().stream().map(entry -> entry.getAsJsonObject().get("file").getAsString())
                    .filter(path -> path.startsWith("META-INF/jars/no-chat-restrictions-")).toList();
            assertEquals(1, paths.size());
            var entry = jar.getJarEntry(paths.getFirst());
            assertNotNull(entry);
            try (var mod = jar.getInputStream(entry)) {
                var hash = MessageDigest.getInstance("SHA-512").digest(mod.readAllBytes());
                assertEquals(SHA512, HexFormat.of().formatHex(hash));
            }
        }
    }
}
