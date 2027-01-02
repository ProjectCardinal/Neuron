package org.projectcardinal.neuron

import com.google.gson.JsonObject

private val studioId = Regex("[a-z][a-z0-9_]{0,31}")
private val vanillaId = Regex("[a-z][a-z0-9_]{0,63}")

internal data class StudioField(
    val key: String, val label: String, val initial: String,
    val range: IntRange? = null, val choices: List<String> = emptyList()
)

internal enum class StudioKind(val label: String, val fields: List<StudioField>) {
    ITEM("Items", listOf(
        StudioField("material", "Material", "iron_sword"),
        StudioField("damage", "Damage", "6", 0..1000)
    )),
    ACCESSORY("Accessories", listOf(
        StudioField("material", "Material", "amethyst_shard"),
        StudioField("slot", "Slot", "ring", choices = listOf("ring", "neck", "back", "face")),
        StudioField("bonus", "Bonus", "1", 0..1000)
    )),
    ARMOR("Armor", listOf(
        StudioField("material", "Material", "iron_chestplate"),
        StudioField("slot", "Slot", "chest", choices = listOf("head", "chest", "legs", "feet")),
        StudioField("defense", "Defense", "6", 0..1000)
    )),
    SKILL("Skills", listOf(
        StudioField("icon", "Icon", "blaze_powder"),
        StudioField("cooldown", "Cooldown (ticks)", "40", 0..72000),
        StudioField("power", "Power", "10", 0..1000)
    )),
    MOB("Mobs", listOf(
        StudioField("species", "Species", "skeleton"),
        StudioField("health", "Health", "20", 1..100000),
        StudioField("damage", "Damage", "4", 0..1000)
    )),
    DUNGEON("Dungeons", listOf(
        StudioField("floor", "Floor", "1", 1..100),
        StudioField("partySize", "Party size", "4", 1..40),
        StudioField("boss", "Boss", "")
    ));

    val wire = name.lowercase()
    val sampleAllowed get() = this == ITEM || this == ACCESSORY || this == ARMOR
    val form = listOf(StudioField("name","Display name",""), StudioField("id","ID","")) + fields
    fun blank() = StudioEntry(this, 0, form.associate { it.key to it.initial })
}

internal data class StudioEntry(val kind: StudioKind, val revision: Int, val fields: Map<String, String>) {
    val id get() = fields.getValue("id")
    val name get() = fields.getValue("name")
    val key get() = kind to id

    fun validate() {
        require(studioId.matches(id)) { "ID needs a letter first, then a-z, 0-9 or _ (max 32)." }
        require(name.length in 1..48 && name.isNotBlank() && name.trim() == name &&
            name.none { it.isISOControl() || it == '§' }) { "Use 1–48 plain characters for the name." }
        require(revision >= 0)
        for (field in kind.fields) {
            val value = fields.getValue(field.key)
            val range = field.range
            when {
                range != null -> require(value.toIntOrNull()?.let { it in range } == true) {
                    "${field.label} must be ${range.first}–${range.last}."
                }
                field.choices.isNotEmpty() -> require(value in field.choices) { "Choose a valid ${field.label}." }
                field.key == "boss" -> require(studioId.matches(value)) { "Save a mob, then choose it as boss." }
                else -> require(vanillaId.matches(value) && value != "air") {
                    "Use a vanilla ${field.label.lowercase()} ID without minecraft:."
                }
            }
        }
    }

    fun save(catalog: List<StudioEntry>): JsonObject {
        validate()
        val old = catalog.find { it.key == key }
        require(revision != 0 || old == null) { "ID taken. Choose another or edit the saved entry." }
        require((old?.revision ?: 0) == revision) { "Version changed. Reload the saved entry." }
        require(old != null || catalog.size < StudioWire.MAX_ENTRIES) { "Catalog full. Edit an existing entry." }
        if (kind == StudioKind.DUNGEON) require(catalog.any {
            it.kind == StudioKind.MOB && it.id == fields["boss"]
        }) { "Choose a saved mob as boss." }
        val entry = JsonObject().apply {
            addProperty("kind", kind.wire)
            addProperty("revision", revision)
            for (field in kind.form) {
                val value = fields.getValue(field.key)
                if (field.range != null) addProperty(field.key, value.toInt()) else addProperty(field.key, value)
            }
        }
        return StudioWire.request("save").apply { add("entry", entry) }
    }

    fun give(): JsonObject {
        require(kind.sampleAllowed && revision > 0)
        return StudioWire.request("give").apply {
            addProperty("kind", kind.wire)
            addProperty("id", id)
            addProperty("revision", revision)
        }
    }
}

internal data class StudioReply(val op: String, val entries: List<StudioEntry>, val error: String = "")

internal object StudioWire {
    const val MAX_ENTRIES = 60
    const val MAX_REQUEST = 4096
    const val MAX_RESPONSE = 30000
    fun request(op: String) = JsonObject().apply { addProperty("v",1); addProperty("op",op) }

    private fun JsonObject.text(key: String): String {
        val value = get(key)
        require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString)
        return value.asString
    }
    private fun JsonObject.integer(key: String): Int {
        val value = get(key)
        require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isNumber)
        return value.asString.toInt()
    }
    fun decode(bytes: ByteArray): StudioReply {
        val j = readObject(bytes, MAX_RESPONSE)
        require(j.integer("v") == 1 && j.getAsJsonPrimitive("ok").isBoolean)
        if (!j["ok"].asBoolean) {
            val error = j.text("error").take(180).filterNot { it.isISOControl() || it == '§' }
            return StudioReply("error", emptyList(), error.ifBlank { "Request refused." })
        }
        val op = j.text("op")
        require(op in setOf("open","save","give","list"))
        require(j["entries"]?.isJsonArray == true)
        val entries = j.rows("entries", MAX_ENTRIES).map { row ->
            val kind = StudioKind.entries.first { it.wire == row.text("kind") }
            val revision = row.integer("revision")
            require(revision > 0)
            val fields = kind.form.associate {
                it.key to if (it.range == null) row.text(it.key) else row.integer(it.key).toString()
            }
            StudioEntry(kind, revision, fields).also { it.validate() }
        }
        require(entries.distinctBy { it.key }.size == entries.size)
        return StudioReply(op, entries)
    }
}
