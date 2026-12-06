package com.dinesh.raindrop.ui.components

import com.dinesh.raindrop.data.model.Collection

data class CollectionNode(
    val collection: Collection,
    val depth: Int,
    val hasChildren: Boolean,
)

/** Orders collections depth-first, children under their parent, each level by its sort value. */
fun List<Collection>.toTree(): List<CollectionNode> {
    val byParent = groupBy { it.parent?.id }
    val ids = map { it.id }.toSet()
    val out = mutableListOf<CollectionNode>()
    // Each collection once, whatever the data says: a repeat or a parent loop can't hang or
    // double a row (the list keys rows by id).
    val seen = mutableSetOf<Long>()
    fun visit(parentId: Long?, depth: Int) {
        byParent[parentId].orEmpty()
            .sortedWith(compareBy<Collection> { it.sort }.thenBy { it.title.lowercase() })
            .forEach { c ->
                if (!seen.add(c.id)) return@forEach
                out += CollectionNode(c, depth, hasChildren = byParent[c.id].orEmpty().any { it.id != c.id })
                visit(c.id, depth + 1)
            }
    }
    visit(null, 0)
    // A child whose parent isn't in the list (shared with the user, say) still shows, at the top
    // level; so does anything a parent loop kept out of the tree.
    (filter { it.parent != null && it.parent.id !in ids } + this).forEach { c ->
        if (!seen.add(c.id)) return@forEach
        out += CollectionNode(c, 0, hasChildren = byParent[c.id].orEmpty().any { it.id != c.id })
        visit(c.id, 1)
    }
    return out
}

/** The tree with collapsed branches hidden. */
fun List<CollectionNode>.visible(expanded: Set<Long>): List<CollectionNode> {
    val out = mutableListOf<CollectionNode>()
    var hideDeeperThan = Int.MAX_VALUE
    for (node in this) {
        if (node.depth > hideDeeperThan) continue
        hideDeeperThan = Int.MAX_VALUE
        out += node
        if (node.hasChildren && node.collection.id !in expanded) hideDeeperThan = node.depth
    }
    return out
}
