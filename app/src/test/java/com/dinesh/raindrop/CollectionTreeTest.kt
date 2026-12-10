package com.dinesh.raindrop

import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.CollectionGroup
import com.dinesh.raindrop.data.model.Ref
import com.dinesh.raindrop.ui.components.CollectionBranch
import com.dinesh.raindrop.ui.components.toBranches
import com.dinesh.raindrop.ui.components.toSections
import com.dinesh.raindrop.ui.components.toTree
import com.dinesh.raindrop.ui.components.visible
import org.junit.Assert.assertEquals
import org.junit.Test

class CollectionTreeTest {
    private val collections = listOf(
        Collection(3, "Child B", parent = Ref(1), sort = 1),
        Collection(1, "Root", sort = 0),
        Collection(2, "Child A", parent = Ref(1), sort = 0),
        Collection(4, "Grandchild", parent = Ref(2)),
        Collection(5, "Second root", sort = 1),
        Collection(6, "Orphan", parent = Ref(99)),
    )

    @Test fun `children sit under their parent in sort order`() {
        val tree = collections.toTree()
        assertEquals(
            listOf("Root" to 0, "Child A" to 1, "Grandchild" to 2, "Child B" to 1, "Second root" to 0, "Orphan" to 0),
            tree.map { it.collection.title to it.depth },
        )
        assertEquals(listOf(true, true, false, false, false, false), tree.map { it.hasChildren })
    }

    @Test fun `branches nest children under their parent`() {
        val branches = collections.toTree().toBranches()
        fun CollectionBranch.shape(): String =
            node.collection.id.toString() + children.joinToString("", "(", ")") { it.shape() }.takeIf { children.isNotEmpty() }.orEmpty()
        assertEquals(listOf("1(2(4)3)", "5", "6"), branches.map { it.shape() })
        // Every node comes out exactly once.
        fun CollectionBranch.count(): Int = 1 + children.sumOf { it.count() }
        assertEquals(collections.size, branches.sumOf { it.count() })
    }

    @Test fun `collapsed branches are hidden`() {
        val tree = collections.toTree()
        assertEquals(listOf(1L, 5L, 6L), tree.visible(expanded = emptySet()).map { it.collection.id })
        assertEquals(listOf(1L, 2L, 3L, 5L, 6L), tree.visible(expanded = setOf(1L)).map { it.collection.id })
        assertEquals(listOf(1L, 2L, 4L, 3L, 5L, 6L), tree.visible(expanded = setOf(1L, 2L)).map { it.collection.id })
    }

    @Test
    fun repeatsAndParentLoopsShowEachCollectionOnce() {
        val odd = listOf(
            Collection(1, "Root"),
            Collection(1, "Root again"),
            Collection(2, "Loop A", parent = Ref(3)),
            Collection(3, "Loop B", parent = Ref(2)),
            Collection(4, "Own parent", parent = Ref(4)),
        )
        val tree = odd.toTree()
        assertEquals(listOf(1L, 2L, 3L, 4L), tree.map { it.collection.id }.sorted())
    }

    @Test fun `groups order top-level collections like the web sidebar`() {
        val groups = listOf(
            CollectionGroup(title = "Later", sort = 1, collections = listOf(5)),
            CollectionGroup(title = "First", sort = 0, collections = listOf(1, 999)),
        )
        val sections = collections.toSections(groups)
        assertEquals(listOf("First", "Later", "Other collections"), sections.map { it.title })
        assertEquals(listOf(1L, 2L, 4L, 3L), sections[0].nodes.map { it.collection.id })
        assertEquals(listOf(5L), sections[1].nodes.map { it.collection.id })
        assertEquals(listOf(6L), sections[2].nodes.map { it.collection.id })
        // Each collection once, across every section.
        val ids = sections.flatMap { s -> s.nodes.map { it.collection.id } }
        assertEquals(ids.distinct(), ids)
    }

    @Test fun `without groups everything is one section`() {
        val sections = collections.toSections(emptyList())
        assertEquals(listOf("My collections"), sections.map { it.title })
        assertEquals(6, sections.single().nodes.size)
        assertEquals(emptyList<Any>(), emptyList<Collection>().toSections(emptyList()))
    }
}
