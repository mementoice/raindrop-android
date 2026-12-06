package com.dinesh.raindrop

import com.dinesh.raindrop.data.model.BookmarkType
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.Raindrop
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/** The models must decode Raindrop's JSON as-is, so the API layer needs no mapping step. */
class ApiJsonTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun `raindrop item`() {
        val r = json.decodeFromString<Raindrop>(
            """
            {"_id": 123, "link": "https://example.com/a", "title": "A", "excerpt": "", "note": "n",
             "type": "article", "tags": ["x", "y"], "cover": "https://example.com/c.png",
             "domain": "example.com", "created": "2026-01-02T03:04:05.000Z",
             "lastUpdate": "2026-01-02T03:04:05.000Z", "collection": {"${'$'}id": -1},
             "highlights": [{"_id": "h1", "text": "t", "color": "blue", "note": "", "created": "2026-01-02T03:04:05.000Z"}],
             "important": true, "removed": false, "media": [], "user": {"${'$'}id": 9}, "sort": 5}
            """.trimIndent(),
        )
        assertEquals(123L, r.id)
        assertEquals(-1L, r.collection.id)
        assertEquals(BookmarkType.Article, r.type)
        assertEquals("blue", r.highlights.single().color)
    }

    @Test fun `child collection`() {
        val c = json.decodeFromString<Collection>(
            """{"_id": 8, "title": "Child", "count": 3, "parent": {"${'$'}id": 7}, "expanded": true, "view": "grid", "access": {"level": 4}}""",
        )
        assertEquals(7L, c.parent?.id)
        assertEquals(3, c.count)
    }
}
