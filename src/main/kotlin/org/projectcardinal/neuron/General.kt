package org.projectcardinal.neuron

import com.google.gson.JsonObject

/** Server-provided geometry and ownership. Slots are stable, one-based within a stat. */
class General private constructor(
    val points: Int, val next: Int, val tracks: List<Track>, val accepted: Boolean?, val gear: Map<String,List<String>>
) {
    data class Track(val id: String, val name: String, val bonus: String, val slots: List<Slot>)
    data class Slot(val x: Int, val y: Int, val parents: List<Int>, val owned: Boolean,
                    val style: SkillStyle = SkillStyle.DEFAULT)
    data class Pick(val track: Track, val number: Int, val slot: Slot)

    val picks = tracks.flatMap { track ->
        track.slots.mapIndexed { i, slot -> Pick(track, i+1, slot) }
    }.associateBy { key(it.track.id, it.number) }

    val graph = Mastery.Tree("", "General", 0, 0, buildList {
        add(Mastery.Node("origin", "General", 0, true, emptyList(), "star", "", false))
        for ((id,pick) in picks) {
            val track = pick.track
            val style = pick.slot.style
            add(Mastery.Node(id, style.label ?: track.name + " " + pick.number, 0, pick.slot.owned,
                pick.slot.parents.map { key(track.id, it) }, track.id, track.bonus, false,style))
        }
    })

    fun canBuy(id: String, number: Int): Boolean {
        val pick = picks[key(id,number)] ?: return false
        return points > 0 && !pick.slot.owned && pick.slot.parents.all { it == 0 || pick.track.slots[it-1].owned }
    }

    companion object {
        private fun key(id: String, n: Int) = if (n == 0) "origin" else "${id}_$n"

        fun decode(data: JsonObject): General {
            val seen = mutableSetOf(0 to 0)
            val ids = mutableSetOf<String>()
            val tracks = data.rows("tracks", 8).map { row ->
                val id = row.id("id")
                require(ids.add(id))
                val nodes = row.getAsJsonArray("nodes")
                require(nodes.size() in 1..12)
                val style = SkillStyle.read(row.getAsJsonObject("style"))
                val overrides = row.getAsJsonObject("styles")
                require(overrides == null || overrides.keySet().all { key ->
                    key.toIntOrNull()?.let { it in 1..nodes.size() && it.toString() == key } == true
                })
                val owned = row.getAsJsonArray("owned").map { it.asInt }
                require(owned.distinct().size == owned.size && owned.all { it in 1..nodes.size() })
                val slots = nodes.mapIndexed { i, raw ->
                    val cell = raw.asJsonArray
                    require(cell.size() in 3..6)
                    val x = cell[0].asInt
                    val y = cell[1].asInt
                    require(x in -200..200 && y in -200..200 && seen.add(x to y))
                    val parents = cell.drop(2).map { it.asInt }
                    require(parents.distinct().size == parents.size && parents.all { it in 0..i })
                    if (i+1 in owned) require(parents.all { it == 0 || it in owned })
                    Slot(x,y,parents,i+1 in owned,SkillStyle.read(overrides?.getAsJsonObject((i+1).toString()),style))
                }
                Track(id,row.str("name"),row.str("bonus"),slots)
            }
            val points = data.int("points",-1)
            val next = data.int("next",-1)
            require(tracks.isNotEmpty() && points in 0..96 && next in 0..1000)
            val gear=data.rows("gear",32).groupBy({ row -> row.id("track").also { require(it in ids) } },
                { row -> row.str("item",40)+"  "+row.str("bonus",80) })
            return General(points,next,tracks,data.get("accepted")?.asBoolean,gear)
        }
    }
}
