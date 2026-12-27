package org.projectcardinal.neuron;

/** Unauthenticated hints for the carousel. The configuration exchange is authoritative. */
enum NetworkStatus {
    CHECKING("SYNCHRONIZING", 0xff68f3ff), NEW("FIRST VISIT", 0xff68f3ff),
    READY("LINK READY", 0xff74f5b0), CHANGED("IDENTITY CHANGED", 0xffffa963),
    OUTDATED("OUTDATED", 0xffffdd7d), INCOMPATIBLE("INCOMPATIBLE", 0xffff798a),
    OFFLINE("OFFLINE", 0xff8eaec6);

    final String label;
    final int color;

    NetworkStatus(String label, int color) {
        this.label = label;
        this.color = color;
    }

    static NetworkStatus advertised(Directory entry, String version, boolean compatible) {
        if (!version.startsWith("ProjectCardinal/")) return INCOMPATIBLE;
        var fields = version.split("/", -1);
        if (fields.length != 3 || !fields[2].matches("[0-9a-f]{64}")) return INCOMPATIBLE;
        if (!compatible || !fields[1].equals(Integer.toString(Link.VERSION))) return OUTDATED;
        if (!entry.pinned()) return NEW;
        return Link.fingerprint(entry.key()).equals(fields[2]) ? READY : CHANGED;
    }
}
