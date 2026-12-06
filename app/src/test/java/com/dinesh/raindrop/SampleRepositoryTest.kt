package com.dinesh.raindrop

import com.dinesh.raindrop.data.auth.InMemoryTokenStore
import com.dinesh.raindrop.data.model.NewRaindrop
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.data.sample.SampleRaindropRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleRepositoryTest {
    private val repo = SampleRaindropRepository(InMemoryTokenStore("test"), latencyMs = 0)

    @Test fun `pages cover every bookmark once`() = runTest {
        val all = RaindropQuery(SystemCollection.ALL)
        val first = repo.raindrops(all, 0)
        assertTrue(first.hasMore)
        val ids = mutableListOf<Long>()
        var page = 0
        do {
            val p = repo.raindrops(all, page++)
            ids += p.items.map { it.id }
        } while (p.hasMore)
        assertEquals(first.total, ids.size)
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun `delete moves to Trash, delete again removes for good`() = runTest {
        val id = repo.raindrops(RaindropQuery(), 0).items.first().id
        val before = repo.systemCounts()

        repo.delete(id)
        assertTrue(repo.raindrop(id).removed)
        assertEquals(before.all - 1, repo.systemCounts().all)
        assertEquals(before.trash + 1, repo.systemCounts().trash)

        repo.delete(id)
        assertEquals(before.trash, repo.systemCounts().trash)
        assertTrue(repo.raindrops(RaindropQuery(SystemCollection.TRASH), 0).items.none { it.id == id })
    }

    @Test fun `moving a trashed bookmark restores it`() = runTest {
        val r = repo.raindrops(RaindropQuery(), 0).items.first()
        repo.delete(r.id)
        val restored = repo.update(repo.raindrop(r.id).copy(collection = com.dinesh.raindrop.data.model.Ref(SystemCollection.UNSORTED)))
        assertFalse(restored.removed)
    }

    @Test fun `search narrows by text, tag and type`() = runTest {
        val hits = repo.raindrops(RaindropQuery(text = "frappe"), 0).items
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.all { "frappe" in (it.title + it.link + it.excerpt + it.note).lowercase() })

        val tagged = repo.raindrops(RaindropQuery(tags = listOf("compose", "performance")), 0, perPage = 50).items
        assertTrue(tagged.isNotEmpty())
        assertTrue(tagged.all { "compose" in it.tags && "performance" in it.tags })
    }

    @Test fun `new bookmark lands in its collection and bumps changes`() = runTest {
        val before = repo.changes.value
        val created = repo.create(NewRaindrop(link = "https://example.com/new", collectionId = SystemCollection.UNSORTED))
        assertEquals("example.com", created.title)
        assertEquals(before + 1, repo.changes.value)
        assertEquals(created.id, repo.raindrops(RaindropQuery(SystemCollection.UNSORTED), 0).items.first().id)
    }
}
