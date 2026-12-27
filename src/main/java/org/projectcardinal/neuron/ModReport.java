package org.projectcardinal.neuron;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Only public mod metadata. Never inspect installation paths, files or settings. */
record ModReport(byte[] bytes) implements CustomPacketPayload {
    static final Type<ModReport> TYPE = new Type<>(Identifier.fromNamespaceAndPath("projectcardinal", "mods"));
    static final StreamCodec<FriendlyByteBuf, ModReport> CODEC = StreamCodec.of(
            (buf, report) -> buf.writeBytes(report.bytes), buf -> {
                throw new IllegalArgumentException("Serverbound only");
            });
    @Override public Type<ModReport> type() { return TYPE; }

    static List<ModReport> collect() {
        var entries = FabricLoader.getInstance().getAllMods().stream()
                .map(mod -> mod.getMetadata())
                .map(m -> new Inventory.Entry(m.getId(), m.getName(), m.getVersion().getFriendlyString()))
                .toList();
        return Inventory.frames(entries).stream().map(ModReport::new).toList();
    }
}

final class Inventory {
    record Entry(String id, String name, String version) {}
    private static final Gson JSON = new GsonBuilder().disableHtmlEscaping().create();

    static List<byte[]> frames(List<Entry> mods) {
        if (mods.isEmpty() || mods.size() > 2048) throw new IllegalArgumentException("Invalid mod count");
        List<Entry> sorted = mods.stream().sorted(Comparator.comparing(Entry::id)).toList();
        for (Entry e : sorted) {
            if (!e.id.matches("[a-z][a-z0-9_-]{0,63}") || e.name.isBlank() || e.version.isBlank()
                    || e.name.length() > 128 || e.version.length() > 128) {
                throw new IllegalArgumentException("Invalid mod metadata");
            }
        }
        List<byte[]> result = new ArrayList<>();
        int count = (mods.size() + 15) / 16;
        for (int i = 0; i < count; i++) {
            byte[] body = JSON.toJson(sorted.subList(i * 16, Math.min(i * 16 + 16, mods.size())))
                    .getBytes(StandardCharsets.UTF_8);
            result.add(ByteBuffer.allocate(5 + body.length).put((byte) 1).putShort((short) i)
                    .putShort((short) count).put(body).array());
        }
        return result;
    }
}
