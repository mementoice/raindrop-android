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
    fun visit(parentId: Long?, depth: Int) {
        byParent[parentId].orEmpty()
            .sortedWith(compareBy<Collection> { it.sort }.thenBy { it.title.lowercase() })
            .forEach { c ->
                out += CollectionNode(c, depth, hasChildren = byParent[c.id].orEmpty().isNotEmpty())
                visit(c.id, depth + 1)
            }
    }
    visit(null, 0)
    // A child whose parent isn't in the list (shared with the user, say) still shows, at the top level.
    filter { it.parent != null && it.parent.id !in ids }.forEach { orphan ->
        out += CollectionNode(orphan, 0, hasChildren = byParent[orphan.id].orEmpty().isNotEmpty())
        visit(orphan.id, 1)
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
