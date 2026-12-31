package org.projectcardinal.neuron

/** Unauthenticated hints for the carousel. The configuration exchange is authoritative. */
enum class NetworkStatus(val label: String, val color: Int) {
    CHECKING("SYNCHRONIZING", 0xff68f3ff.toInt()),
    NEW("FIRST VISIT", 0xff68f3ff.toInt()),
    READY("LINK READY", 0xff74f5b0.toInt()),
    CHANGED("IDENTITY CHANGED", 0xffffa963.toInt()),
    OUTDATED("OUTDATED", 0xffffdd7d.toInt()),
    INCOMPATIBLE("INCOMPATIBLE", 0xffff798a.toInt()),
    OFFLINE("OFFLINE", 0xff8eaec6.toInt());

    companion object {
        @JvmStatic
        fun advertised(entry: Directory, version: String, compatible: Boolean): NetworkStatus {
            if (!version.startsWith("ProjectCardinal/")) return NetworkStatus.INCOMPATIBLE
            val fields = version.split("/")
            if (fields.size != 3 || !fields[2].matches(Regex("[0-9a-f]{64}"))) return NetworkStatus.INCOMPATIBLE
            if (!compatible || !(fields[1] == Link.VERSION.toString())) return NetworkStatus.OUTDATED
            val key = entry.key ?: return NEW
            return (if ((Link.fingerprint(key) == fields[2])) NetworkStatus.READY else NetworkStatus.CHANGED)
        }
    }
}
