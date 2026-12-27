package org.projectcardinal.neuron

/** A read-only snapshot belongs to the authenticated player for the entire link. */
data class Mastery(val sequence: Long, val trees: List<Tree>) {
    data class Tree(val id: String, val name: String, val level: Int, val xp: Int, val nodes: List<Node>) {
        val byId = nodes.associateBy { it.id }

        init {
            require(byId.size == nodes.size && nodes.distinctBy { it.x to it.y }.size == nodes.size)
            val seen = mutableSetOf<String>()
            val active = mutableSetOf<String>()
            fun visit(node: Node) {
                if (node.id in seen) return
                require(active.add(node.id))
                node.requires.forEach { visit(requireNotNull(byId[it])) }
                active.remove(node.id)
                seen.add(node.id)
            }
            nodes.forEach(::visit)
        }
    }

    data class Node(val id: String, val name: String, val at: Int, val unlocked: Boolean,
        val requires: List<String>, val x: Int, val y: Int, val icon: String, val description: String,
        val unique: Boolean)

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
                val nodes = tree.rows("nodes",32).mapIndexed { index,n ->
                    val at = n.int("at",-1)
                    require(at in 0..1000)
                    val deps = n.getAsJsonArray("requires")
                    require(deps.size() <= 8)
                    val name = n.str("name")
                    val parents = deps.map { it.asString.take(64).filter { c -> c >= ' ' && c != '§' } }
                    require(parents.distinct().size == parents.size)
                    val x = if (legacy) index / 3 else n.int("x",99)
                    val y = if (legacy) index % 3 else n.int("y",99)
                    require(x in -32..32 && y in -32..32)
                    val unlocked = n.get("unlocked").asBoolean
                    val unique = n.get("unique")?.asBoolean ?: false
                    require(!unique || unlocked)
                    Node(if (legacy) name else n.id("id"),name,at,unlocked,parents,x,y,
                        n.str("icon"),n.str("description",160),unique)
                }
                Tree(id,tree.str("name"),level,xp,nodes)
            }
            return Mastery(seq,trees)
        }
    }
}
