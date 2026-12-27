package org.projectcardinal.neuron;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Predicate;

/** One dimension and instance. Entry times are relative to the atomic snapshot commit. */
final class DungeonScene {
    record Ambience(String asset, int transition) {}
    record Rotation(float x, float y, float z) {}
    record Entry(String id, String asset, long start, int duration, Scene.Point origin, Scene.Point max,
                 int priority, int transition, float scale, Rotation rotation) {
        boolean model() { return max == null; }
        boolean active(long tick) { return tick >= start && (duration == 0 || tick - start < duration); }
        boolean contains(double x, double y, double z) {
            return origin.x() <= x && x < max.x() && origin.y() <= y && y < max.y()
                    && origin.z() <= z && z < max.z();
        }
        double distance(double x, double y, double z) {
            double dx = x - origin.x(), dy = y - origin.y(), dz = z - origin.z();
            return dx * dx + dy * dy + dz * dz;
        }
    }

    final String instance, dimension;
    Ambience global;
    private final Map<String, Entry> entries = new HashMap<>();
    private final Map<Long, List<Entry>> zones = new HashMap<>(), models = new HashMap<>();
    private final List<Entry> wide = new ArrayList<>();

    DungeonScene(String instance, String dimension, Ambience global) {
        this.instance = instance;
        this.dimension = dimension;
        this.global = global;
    }

    private static int chunk(double value) { return (int) Math.floor(value / 16); }
    private static long key(int x, int z) { return (long) x << 32 | (z & 0xffffffffL); }

    // Bound index expansion even for world-sized boxes. Models occupy just their origin chunk.
    private void index(Entry e, boolean add) {
        int x0 = chunk(e.origin.x()), z0 = chunk(e.origin.z());
        int x1 = e.model() ? x0 : chunk(e.max.x()), z1 = e.model() ? z0 : chunk(e.max.z());
        if ((long) (x1 - x0 + 1) * (z1 - z0 + 1) > 16) {
            if (add) wide.add(e); else wide.remove(e);
            return;
        }
        var buckets = e.model() ? models : zones;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            long k = key(x, z);
            if (add) buckets.computeIfAbsent(k, ignored -> new ArrayList<>()).add(e);
            else {
                var bucket = buckets.get(k);
                bucket.remove(e);
                if (bucket.isEmpty()) buckets.remove(k);
            }
        }
    }

    void put(Entry entry, boolean snapshot) {
        Entry old = entries.get(entry.id);
        if (old == null && entries.size() >= 4096 || old != null && (snapshot || old.model() != entry.model()))
            throw new IllegalArgumentException("Invalid scene ID");
        if (old != null) index(old, false);
        entries.put(entry.id, entry);
        index(entry, true);
    }

    void remove(String id) {
        Entry old = entries.remove(id);
        if (old == null) throw new IllegalArgumentException("Unknown scene ID");
        index(old, false);
    }

    void change(String id, String asset, int transition) {
        var e = entries.get(id);
        if (e == null || e.model()) throw new IllegalArgumentException("Unknown zone");
        put(new Entry(id, asset, e.start, e.duration, e.origin, e.max, e.priority, transition, 0, null), false);
    }

    Ambience ambience(long tick, double x, double y, double z, Predicate<String> available) {
        Entry best = null;
        for (var bucket : List.of(wide, zones.getOrDefault(key(chunk(x), chunk(z)), List.of()))) {
            for (Entry e : bucket) {
                if (e.active(tick) && e.contains(x, y, z) && (best == null || e.priority > best.priority
                        || e.priority == best.priority && e.id.compareTo(best.id) < 0) && available.test(e.asset)) {
                    best = e;
                }
            }
        }
        if (best != null) return new Ambience(best.asset, best.transition);
        return global.asset == null || available.test(global.asset) ? global : new Ambience(null, global.transition);
    }

    // Bound client entities in dense scenes. The ID tie break avoids churn at equal distances.
    Iterable<Entry> visible(long tick, double x, double y, double z, Predicate<String> available) {
        if (models.isEmpty()) return List.of();
        var order = Comparator.comparingDouble((Entry e) -> e.distance(x, y, z)).thenComparing(Entry::id);
        var nearest = new PriorityQueue<>(order.reversed());
        for (int cx = chunk(x) - 8; cx <= chunk(x) + 8; cx++) {
            for (int cz = chunk(z) - 8; cz <= chunk(z) + 8; cz++) {
                var bucket = models.get(key(cx, cz));
                if (bucket == null) continue;
                for (var e : bucket) {
                    if (!e.active(tick) || e.distance(x, y, z) > 128 * 128
                            || nearest.size() == 128 && order.compare(e, nearest.peek()) >= 0
                            || !available.test(e.asset)) continue;
                    if (nearest.size() == 128) nearest.poll();
                    nearest.add(e);
                }
            }
        }
        return nearest;
    }
}
