package com.dinesh.raindrop.ui.components

import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.CollectionGroup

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

/** A collection with the collections nested under it, for drawing a branch that folds as one. */
data class CollectionBranch(
    val node: CollectionNode,
    val children: List<CollectionBranch>,
)

/**
 * Turns the flat, depth-first node list back into nested branches: each node owns every node
 * after it that sits deeper, up to the next node at its own depth or shallower.
 */
fun List<CollectionNode>.toBranches(): List<CollectionBranch> {
    var i = 0
    fun take(depth: Int): List<CollectionBranch> {
        val out = mutableListOf<CollectionBranch>()
        while (i < size && this[i].depth >= depth) {
            val node = this[i++]
            out += CollectionBranch(node, take(node.depth + 1))
        }
        return out
    }
    val roots = mutableListOf<CollectionBranch>()
    // A list that starts deeper than 0 still comes out whole: each run is taken from its own depth.
    while (i < size) roots += take(this[i].depth)
    return roots
}

/** One sidebar group: its title and its collections as a tree. */
data class CollectionSection(
    val title: String,
    val nodes: List<CollectionNode>,
    /** Collapsed on the web; starts collapsed here too. */
    val hiddenOnWeb: Boolean = false,
) {
    val topLevelCount: Int get() = nodes.count { it.depth == 0 }
}

/**
 * Lays collections out the way the Raindrop web app's sidebar does: one section per group, each
 * group's top-level collections in the group's own order, and every collection's children nested
 * under it. Top-level collections that no group lists go in a last section, and with no groups at
 * all everything is one "My collections" section. Each collection shows once.
 */
fun List<Collection>.toSections(groups: List<CollectionGroup>): List<CollectionSection> {
    val tree = toTree()
    if (tree.isEmpty()) return emptyList()
    // The tree as top-level branches: each top-level node followed by everything under it.
    val branches = mutableListOf<MutableList<CollectionNode>>()
    for (node in tree) {
        if (node.depth == 0 || branches.isEmpty()) branches += mutableListOf(node) else branches.last() += node
    }
    val byRoot = branches.associateBy { it.first().collection.id }
    val placed = mutableSetOf<Long>()
    val sections = groups
        .sortedBy { it.sort }
        .mapNotNull { group ->
            val nodes = group.collections.distinct().mapNotNull { id ->
                if (id in placed) null else byRoot[id]?.also { placed += id }
            }.flatten()
            if (nodes.isEmpty()) null
            else CollectionSection(group.title.ifBlank { "Collections" }, nodes, group.hidden)
        }
    val rest = branches.filter { it.first().collection.id !in placed }.flatten()
    if (rest.isEmpty()) return sections
    val title = if (sections.isEmpty()) "My collections" else "Other collections"
    return sections + CollectionSection(title, rest)
}
