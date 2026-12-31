package org.projectcardinal.neuron

import com.google.gson.JsonObject

/** Decorative data only. No URLs, commands, server-supplied components or stat application. */
data class SkillStyle(
    val item: String? = null, val texture: String? = null, val holder: Int? = null,
    val effects: List<String> = emptyList(), val label: String? = null, val model: String? = null
) {
    companion object {
        val DEFAULT = SkillStyle()
        private val itemId = Regex("minecraft:[a-z0-9_-]{1,64}")
        private val assetId = Regex("[a-z0-9_-]{1,64}")
        private val rgb = Regex("#[0-9a-fA-F]{6}")
        private val line = Regex("[^\\p{Cc}§]{1,80}")
        fun read(obj: JsonObject?, base: SkillStyle = DEFAULT): SkillStyle {
            if (obj == null) return base
            fun field(key: String, pattern: Regex): String? = obj.get(key)?.let {
                require(it.isJsonPrimitive && it.asJsonPrimitive.isString && pattern.matches(it.asString))
                it.asString
            }
            val effects = obj.getAsJsonArray("effects")?.also { require(it.size()<=4) }?.map {
                require(it.isJsonPrimitive && it.asJsonPrimitive.isString && line.matches(it.asString))
                it.asString
            }
            return SkillStyle(field("item",itemId) ?: base.item,
                field("texture",assetId) ?: base.texture,
                field("holder",rgb)?.drop(1)?.toInt(16)?.or(0xff000000.toInt()) ?: base.holder,
                effects ?: base.effects, field("label",line) ?: base.label, field("model",assetId) ?: base.model)
        }
    }
}
