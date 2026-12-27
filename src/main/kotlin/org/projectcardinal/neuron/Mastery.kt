package org.projectcardinal.neuron

/** A read-only snapshot belongs to the authenticated player for the entire link. */
data class Mastery(val sequence: Long, val trees: List<Tree>) {
    data class Tree(val id: String, val name: String, val level: Int, val xp: Int, val nodes: List<Node>)
    data class Node(val name: String, val at: Int, val unlocked: Boolean, val requires: List<String>)

    companion object {
        const val MAX = 16384
        fun decode(bytes: ByteArray): Mastery {
            val root = readObject(bytes, MAX)
            require(root.number("v") == 1.0)
            val seq = root.get("sequence").asLong
            require(seq >= 0)
            val ids = mutableSetOf<String>()
            val trees = root.rows("trees",16).map { tree ->
                val id = tree.id("id")
                require(ids.add(id))
                val level = tree.int("level",-1)
                val xp = tree.int("xp",-1)
                require(level in 0..1000 && xp in 0..99 && (level < 1000 || xp == 0))
                val nodes = tree.rows("nodes",32).map { n ->
                    val at = n.int("at",-1)
                    require(at in 0..1000)
                    val deps = n.getAsJsonArray("requires")
                    require(deps.size() <= 8)
                    Node(n.str("name"),at,n.get("unlocked").asBoolean,
                        deps.map { it.asString.take(64).filter { c -> c >= ' ' && c != '§' } })
                }
                Tree(id,tree.str("name"),level,xp,nodes)
            }
            return Mastery(seq,trees)
        }
    }
}
