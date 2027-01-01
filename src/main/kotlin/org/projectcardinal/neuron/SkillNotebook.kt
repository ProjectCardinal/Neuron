package org.projectcardinal.neuron

/** Planning never mutates ownership, issues a request or persists a stale balance. */
internal class SkillNotebook(val tree: Mastery.Tree, private val points: Int) {
    val planned = linkedSetOf<String>()
    var pinned: String? = null
    val remaining get() = points - planned.size

    fun path(id: String): Set<String> {
        val seen = linkedSetOf<String>()
        fun visit(key: String) {
            val node = tree.byId[key] ?: return
            if (node.unique || key in seen) return
            node.requires.forEach(::visit)
            seen += key
        }
        visit(id)
        return seen
    }

    fun cost(id: String) = path(id).filterTo(linkedSetOf()) { !tree.byId.getValue(it).unlocked && it !in planned }
    fun plan(id: String): Boolean {
        val add = cost(id)
        if (tree.id.isNotEmpty() || add.isEmpty() || add.size > remaining) return false
        planned += add
        return true
    }
    fun compare(id: String): String {
        val other = pinned ?: return "Pin a goal first"
        val a = cost(other)
        val b = cost(id)
        return "A ${a.size}   B ${b.size}   Shared ${a.intersect(b).size}   Both ${a.union(b).size}"
    }
}
