package org.projectcardinal.neuron;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.regex.Pattern;
import static org.projectcardinal.neuron.Scene.ID;
import static org.projectcardinal.neuron.Scene.DIMENSION;
import org.projectcardinal.neuron.DungeonScene.Ambience;
import org.projectcardinal.neuron.DungeonScene.Entry;
import org.projectcardinal.neuron.DungeonScene.Rotation;

/** Ordered v2 commands for a single play connection. Partial snapshots never reach the renderer. */
final class SceneStream {
    private static final Pattern OPTIONAL_ID = Pattern.compile("[a-z0-9_-]{0,64}");
    private DungeonScene live, staging;
    private int revision, pendingRevision, nextPage, pages;
    private long started, deadline;

    DungeonScene current() { return live; }
    long age(long clock) { return clock - started; }

    void expire(long clock) {
        if (staging != null && clock >= deadline) staging = null;
    }

    boolean receive(byte[] bytes, String world, long clock) {
        expire(clock);
        try {
            var b = ByteBuffer.wrap(bytes);
            require(bytes.length <= 8192 && b.get() == 2);
            int op = b.get(), seq = b.getInt();
            String instance = Scene.text(b, ID);
            if (seq <= revision || seq < pendingRevision) return false;
            if (op == 0) return page(b, seq, instance, world, clock);
            if (op == 5) {
                require(!b.hasRemaining() && (live != null && live.instance.equals(instance)
                        || staging != null && staging.instance.equals(instance)));
                staging = live = null;
                pendingRevision = 0;
                revision = seq;
                return true;
            }
            require(staging == null && live != null && live.instance.equals(instance)
                    && live.dimension.equals(world) && seq == revision + 1);
            // Validate the entire command before mutating any live index.
            switch (op) {
                case 1 -> {
                    var global = ambience(b);
                    require(!b.hasRemaining());
                    live.global = global;
                }
                case 2 -> {
                    var entry = entry(b, age(clock));
                    require(!b.hasRemaining());
                    live.put(entry, false);
                }
                case 3 -> {
                    String id = Scene.text(b, ID);
                    require(!b.hasRemaining());
                    live.remove(id);
                }
                case 4 -> {
                    String zone = Scene.text(b, ID), asset = Scene.text(b, ID);
                    int transition = transition(b);
                    require(!b.hasRemaining());
                    live.change(zone, asset, transition);
                }
                default -> throw new IllegalArgumentException("Unknown scene operation");
            }
            revision = seq;
            return true;
        } catch (IllegalArgumentException | BufferUnderflowException invalid) {
            return false;
        }
    }

    private boolean page(ByteBuffer b, int seq, String instance, String world, long clock) {
        int index = Short.toUnsignedInt(b.getShort()), total = Short.toUnsignedInt(b.getShort());
        String dimension = Scene.text(b, DIMENSION);
        Ambience global = ambience(b);
        int count = Byte.toUnsignedInt(b.get());
        require(dimension.equals(world) && total >= 1 && total <= 128 && index < total && count <= 32
                && (index == total - 1 || count == 32) && (total == 1 || count > 0));
        if (index == 0) {
            require(seq > pendingRevision);
            staging = new DungeonScene(instance, dimension, global);
            pendingRevision = seq;
            pages = total;
            nextPage = 0;
            deadline = clock + 600;
        }
        require(staging != null && seq == pendingRevision && index == nextPage && total == pages
                && staging.instance.equals(instance) && staging.dimension.equals(dimension) && staging.global.equals(global));
        try {
            for (int i = 0; i < count; i++) staging.put(entry(b, 0), true);
            require(!b.hasRemaining());
        } catch (IllegalArgumentException | BufferUnderflowException invalid) {
            staging = null;
            throw invalid;
        }
        if (++nextPage != pages) return false;
        live = staging;
        staging = null;
        revision = seq;
        pendingRevision = 0;
        started = clock;
        return true;
    }

    private static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid scene frame");
    }

    private static int transition(ByteBuffer b) {
        int ticks = Short.toUnsignedInt(b.getShort());
        require(ticks <= 200);
        return ticks;
    }

    private static Ambience ambience(ByteBuffer b) {
        String asset = Scene.text(b, OPTIONAL_ID);
        return new Ambience(asset.isEmpty() ? null : asset, transition(b));
    }

    private static Entry entry(ByteBuffer b, long age) {
        int type = b.get();
        String id = Scene.text(b, ID), asset = Scene.text(b, ID);
        int delay = b.getInt(), duration = b.getInt();
        require(delay >= 0 && delay <= 1728000 && duration >= 0 && duration <= 1728000);
        var from = Scene.Point.read(b);
        if (type == 1) {
            var to = Scene.Point.read(b);
            require(from.x() < to.x() && from.y() < to.y() && from.z() < to.z());
            return new Entry(id, asset, age + delay, duration, from, to, b.getShort(), transition(b), 0, null);
        }
        require(type == 2);
        float scale = b.getFloat();
        float x = b.getFloat(), y = b.getFloat(), z = b.getFloat();
        require(scale >= .125f && scale <= 32 && Math.abs(x) <= 360 && Math.abs(y) <= 360 && Math.abs(z) <= 360);
        return new Entry(id, asset, age + delay, duration, from, null, 0, 0, scale, new Rotation(x, y, z));
    }
}
