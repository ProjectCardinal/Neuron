package org.projectcardinal.neuron;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SceneStreamTest {
    private static final String WORLD = "minecraft:overworld";
    // Brain's floor_99.json on run_1, followed by shader, global, model, removal and clear commands.
    private static final String[] FRAMES = {
        "0200000000010572756e5f3100000001136d696e6563726166743a6f766572776f726c64046475736b001403"
        + "0109626f73735f726f6f6d037265640000000000000000407860000000000000000000000000004072200000000000"
        + "407a40000000000040340000000000004074000000000000000a0014010973616e6374756172790369636500000000"
        + "000000004079a0000000000000000000000000004072c000000000004079f000000000004034000000000000407360"
        + "00000000000014000c0206626561636f6e0378797a0000000000000000407900000000000040140000000000004072"
        + "c0000000000040000000000000004234000000000000",
        "0204000000020572756e5f3109626f73735f726f6f6d036963650028",
        "0201000000030572756e5f31037265640000",
        "0202000000040572756e5f310206626561636f6e0378797a000000010000000200000000000000004014000000000000"
        + "000000000000000040000000000000004234000000000000",
        "0203000000050572756e5f3109626f73735f726f6f6d",
        "0203000000060572756e5f3106626561636f6e",
        "0205000000070572756e5f31"
    };
    private static byte[] frame(int i) { return HexFormat.of().parseHex(FRAMES[i]); }
    private final SceneStream stream = new SceneStream();

    private String effect(int x) {
        return stream.current().ambience(2000000, x, 5, 300, name -> true).asset();
    }

    @Test void persistentOverridesAndLiveDeltas() {
        assertTrue(stream.receive(frame(0), WORLD, 10));
        assertEquals("dusk", effect(389));
        assertEquals("red", effect(390));
        assertEquals("ice", effect(410));
        assertEquals("red", effect(415));
        assertEquals("dusk", effect(420));
        var s = stream.current();
        assertEquals("red", s.ambience(0, 410, 5, 300, a -> !a.equals("ice")).asset());
        var model = s.visible(0, 400, 5, 300, a -> true).iterator().next();
        assertEquals(new Scene.Point(400, 5, 300), model.origin());
        assertEquals(45f, model.rotation().y());
        assertEquals(2f, model.scale());
        assertTrue(stream.receive(frame(1), WORLD, 90));
        assertEquals("ice", effect(400));
        assertEquals(40, s.ambience(80, 400, 5, 300, a -> true).transition());
        assertTrue(stream.receive(frame(2), WORLD, 100));
        assertEquals("red", effect(420));
        assertTrue(stream.receive(frame(3), WORLD, 110));
        assertFalse(s.visible(100, 0, 5, 0, a -> true).iterator().hasNext());
        assertTrue(s.visible(101, -128, 5, 0, a -> true).iterator().hasNext());
        assertFalse(s.visible(102, -129, 5, 0, a -> true).iterator().hasNext());
        assertFalse(s.visible(103, 0, 5, 0, a -> true).iterator().hasNext());
        assertTrue(stream.receive(frame(4), WORLD, 111));
        assertEquals("red", effect(400));
        assertTrue(stream.receive(frame(5), WORLD, 111));
        assertFalse(s.visible(101, 0, 5, 0, a -> true).iterator().hasNext());
        assertTrue(stream.receive(frame(6), WORLD, 112));
        assertNull(stream.current());
        assertFalse(stream.receive(frame(0), WORLD, 113));
    }

    @Test void malformedOrWrongScopeCannotMutateLiveScene() {
        assertFalse(stream.receive(frame(0), "minecraft:the_nether", 0));
        assertTrue(stream.receive(frame(0), WORLD, 0));
        assertFalse(stream.receive(frame(2), WORLD, 0));
        byte[] wrong = frame(1);
        wrong[7] = 'x';
        assertFalse(stream.receive(wrong, WORLD, 0));
        assertFalse(stream.receive(java.util.Arrays.copyOf(frame(1), 29), WORLD, 0));
        for (int n = 0; n < frame(1).length; n++)
            assertFalse(stream.receive(java.util.Arrays.copyOf(frame(1), n), WORLD, 0));
        assertEquals("red", effect(400));
        assertTrue(stream.receive(frame(1), WORLD, 0));
        assertFalse(stream.receive(frame(1), WORLD, 0));
    }

    private static void text(ByteBuffer b, String text) {
        b.put((byte) text.length()).put(text.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] page(int seq, int index, int pages) {
        ByteBuffer b = ByteBuffer.allocate(8192);
        b.put((byte) 2).put((byte) 0).putInt(seq);
        text(b, "second");
        b.putShort((short) index).putShort((short) pages);
        text(b, WORLD);
        text(b, "");
        b.putShort((short) 0).put((byte) 32);
        for (int i = 0; i < 32; i++) {
            b.put((byte) 2);
            text(b, "id_" + (index * 32 + i));
            text(b, "xyz");
            b.putInt(0).putInt(0).putDouble(i).putDouble(0).putDouble(0);
            b.putFloat(1).putFloat(0).putFloat(0).putFloat(0);
        }
        return java.util.Arrays.copyOf(b.array(), b.position());
    }

    @Test void maximumSnapshotCommitsOnceAndCapsNearbyEntities() {
        assertTrue(stream.receive(frame(0), WORLD, 0));
        for (int i = 0; i < 128; i++) {
            assertEquals(i == 127, stream.receive(page(2, i, 128), WORLD, i));
            if (i != 127) assertEquals("red", effect(400));
        }
        assertEquals(0, stream.age(127));
        assertNull(effect(400));
        var models = stream.current().visible(0, 0, 0, 0, a -> true);
        assertEquals(128, StreamSupport.stream(models.spliterator(), false).count());
        for (var model : models) assertEquals(0, model.origin().x());
    }

    @Test void partialDuplicateAndExpiredSyncKeepPreviousScene() {
        assertTrue(stream.receive(frame(0), WORLD, 0));
        assertFalse(stream.receive(page(2, 0, 2), WORLD, 0));
        assertFalse(stream.receive(page(2, 1, 2), WORLD, 600));
        assertFalse(stream.receive(page(3, 0, 2), WORLD, 601));
        var duplicate = page(3, 0, 2);
        duplicate[14] = 1;
        assertFalse(stream.receive(duplicate, WORLD, 602));
        assertEquals("red", effect(400));
        assertTrue(stream.receive(page(4, 0, 1), WORLD, 603));
    }

    @Test void transitionSwapsAtMidpointAndHonorsReducedMotion() {
        var fade = new SceneFade();
        var red = new DungeonScene.Ambience("red", 4);
        assertNull(fade.step(red, false));
        assertEquals("red", fade.step(red, false));
        assertEquals(160, fade.opacity());
        fade.step(red, false);
        fade.step(red, false);
        assertEquals(0, fade.opacity());
        assertEquals("ice", fade.step(new DungeonScene.Ambience("ice", 40), true));
        assertEquals(0, fade.opacity());
    }
}
