package org.projectcardinal.neuron;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** A bounded, per-player snapshot. Durations are relative to the first tick after receipt. */
record Scene(List<Entry> entries) {
    static final Scene EMPTY = new Scene(List.of());
    record Point(double x, double y, double z) {
        static Point read(ByteBuffer b) {
            var p = new Point(b.getDouble(), b.getDouble(), b.getDouble());
            if (!(Math.abs(p.x) <= 30_000_000 && Math.abs(p.z) <= 30_000_000 && Math.abs(p.y) <= 4096)) {
                throw new IllegalArgumentException("Invalid position");
            }
            return p;
        }
    }

    record Entry(String dimension, String asset, int delay, int duration, Point origin, Point max, float scale) {
        boolean active(String world, long tick) {
            return dimension.equals(world) && tick >= delay && tick - delay < duration;
        }

        boolean contains(double x, double y, double z) {
            return max != null && x >= origin.x && x < max.x && y >= origin.y && y < max.y && z >= origin.z && z < max.z;
        }
    }

    String effect(String world, long tick, double x, double y, double z) {
        for (Entry e : entries) if (e.active(world, tick) && e.contains(x, y, z)) return e.asset;
        return null;
    }

    static String text(ByteBuffer buf, Pattern pattern) {
        int n = Byte.toUnsignedInt(buf.get());
        byte[] bytes = new byte[n];
        buf.get(bytes);
        String value = new String(bytes, StandardCharsets.US_ASCII);
        if (!pattern.matcher(value).matches()) throw new IllegalArgumentException("Invalid identifier");
        return value;
    }

    static final Pattern DIMENSION = Pattern.compile("[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,96}");
    static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,64}");

    static Scene decode(byte[] bytes) {
        var buf = ByteBuffer.wrap(bytes);
        if (buf.get() != 1) throw new IllegalArgumentException("Unknown scene version");
        int count = Byte.toUnsignedInt(buf.get());
        if (count > 32) throw new IllegalArgumentException("Too many scene entries");
        var entries = new ArrayList<Entry>();
        for (int i = 0; i < count; i++) {
            int type = buf.get();
            String dimension = text(buf, DIMENSION);
            String asset = text(buf, ID);
            int delay = buf.getInt(), duration = buf.getInt();
            if (delay < 0 || delay > 1_728_000 || duration < 1 || duration > 1_728_000) {
                throw new IllegalArgumentException("Invalid scene times");
            }
            Point p = Point.read(buf);
            if (type == 1) {
                Point max = Point.read(buf);
                if (p.x >= max.x || p.y >= max.y || p.z >= max.z) throw new IllegalArgumentException("Empty zone");
                entries.add(new Entry(dimension, asset, delay, duration, p, max, 0));
            } else if (type == 2) {
                float scale = buf.getFloat();
                if (!(scale >= .125f && scale <= 32)) throw new IllegalArgumentException("Invalid scale");
                entries.add(new Entry(dimension, asset, delay, duration, p, null, scale));
            } else throw new IllegalArgumentException("Unknown scene entry");
        }
        if (buf.hasRemaining()) throw new IllegalArgumentException("Trailing scene bytes");
        return new Scene(List.copyOf(entries));
    }
}
