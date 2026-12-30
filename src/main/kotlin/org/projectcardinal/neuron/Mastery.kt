package org.projectcardinal.neuron

/** A read-only snapshot belongs to the authenticated player for the entire link. */
data class Mastery(val sequence: Long, val trees: List<Tree>, val general: General? = null, val panel: Boolean = false) {
    data class Tree(val id: String, val name: String, val level: Int, val xp: Int, val nodes: List<Node>) {
        val byId = nodes.associateBy { it.id }

        data class Cell(val column: Int, val row: Int)
        val layout: Map<String, Cell>
        val children = nodes.flatMap { node -> node.requires.map { it to node.id } }
            .groupBy({ it.first },{ it.second })

        init {
            require(byId.size == nodes.size)
            // Longest prerequisite path sets the row. A merge always follows its last parent.
            val depth = mutableMapOf<String,Int>()
            val active = mutableSetOf<String>()
            fun rank(node: Node):Int {
                depth[node.id]?.let { return it }
                require(active.add(node.id))
                val row = (node.requires.maxOfOrNull { id ->
                    val parent = requireNotNull(byId[id])
                    require(!parent.unique)
                    rank(parent)
                } ?: -1) + 1
                active.remove(node.id)
                depth[node.id] = row
                return row
            }
            val cells=mutableMapOf<String,Cell>()
            val layers=nodes.filterNot { it.unique }.groupBy(::rank).toSortedMap()
            for ((row,layer) in layers) {
                // Keep siblings together and place a join between its incoming branches.
                val ordered=layer.sortedBy { n ->
                    if (n.requires.isEmpty()) 0.0 else n.requires.map { cells.getValue(it).column }.average()
                }
                ordered.forEachIndexed { i,n -> cells[n.id]=Cell(i*2-ordered.lastIndex,row) }
            }
            // An independent side column cannot reveal which path granted a unique.
            val side=(cells.values.maxOfOrNull { it.column } ?: -1)+1
            nodes.filter { it.unique }.forEachIndexed { i,n -> cells[n.id]=Cell(side,i*2) }
            layout=cells
        }
    }

    data class Node(val id: String, val name: String, val at: Int, val unlocked: Boolean,
        val requires: List<String>, val icon: String, val description: String,
        val unique: Boolean, val style: SkillStyle = SkillStyle.DEFAULT)

    companion object {
        const val MAX = 16384
        fun decode(bytes: ByteArray): Mastery {
            val root = readObject(bytes, MAX)
            val legacy = root.number("v") == 1.0
            require(legacy || root.number("v") == 2.0)
            val seq = root.get("sequence").asLong
            require(seq >= 0)
            val ids = mutableSetOf<String>()
            val trees = root.rows("trees",16).map { tree ->
                val id = tree.id("id")
                require(ids.add(id))
                val level = tree.int("level",-1)
                val xp = tree.int("xp",-1)
                require(level in 0..1000 && xp in 0..99 && (level < 1000 || xp == 0))
                val style = SkillStyle.read(tree.getAsJsonObject("style"))
                val nodes = tree.rows("nodes",32).map { n ->
                    val unique = n.get("unique")?.asBoolean ?: false
                    // Older servers included secret unlock rules. Never retain those on the client.
                    val at = if (unique) 0 else n.int("at",-1)
                    require(at in 0..1000)
                    val deps = if (unique) emptyList() else n.getAsJsonArray("requires").toList()
                    require(deps.size <= 8)
                    val name = n.str("name")
                    val parents = deps.map { it.asString.take(64).filter { c -> c >= ' ' && c != '§' } }
                    require(parents.distinct().size == parents.size)
                    val unlocked = n.get("unlocked").asBoolean
                    require(!unique || unlocked)
                    val visual = SkillStyle.read(n.getAsJsonObject("style"),style)
                    Node(if (legacy) name else n.id("id"),visual.label ?: name,at,unlocked,parents,
                        n.str("icon"),n.str("description",160),unique,visual)
                }
                Tree(id,tree.str("name"),level,xp,nodes)
            }
            return Mastery(seq,trees,root.getAsJsonObject("general")?.let { General.decode(it) },root.int("panel")==1)
        }
    }
}
