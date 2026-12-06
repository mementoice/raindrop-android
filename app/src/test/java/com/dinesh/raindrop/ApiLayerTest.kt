package com.dinesh.raindrop

import com.dinesh.raindrop.data.SessionRepository
import com.dinesh.raindrop.data.api.ApiJson
import com.dinesh.raindrop.data.api.ItemsResponse
import com.dinesh.raindrop.data.api.RaindropBody
import com.dinesh.raindrop.data.api.RateLimiter
import com.dinesh.raindrop.data.api.StatItem
import com.dinesh.raindrop.data.api.searchParam
import com.dinesh.raindrop.data.auth.DEMO_TOKEN
import com.dinesh.raindrop.data.auth.InMemoryTokenStore
import com.dinesh.raindrop.data.cache.cacheKey
import com.dinesh.raindrop.data.model.BookmarkType
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.Ref
import com.dinesh.raindrop.data.model.SortOrder
import com.dinesh.raindrop.data.sample.SampleRaindropRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ApiLayerTest {

    @Test fun `query becomes Raindrop search syntax`() {
        val q = RaindropQuery(text = " design ", tags = listOf("ux", "type faces"), type = BookmarkType.Article)
        assertEquals("design #ux #\"type faces\" type:article", q.searchParam())
        assertEquals("", RaindropQuery().searchParam())
    }

    @Test fun `cache key ignores tag order and case but not sort`() {
        val a = RaindropQuery(collectionId = 5, tags = listOf("B", "a"))
        val b = RaindropQuery(collectionId = 5, tags = listOf("a", "b"))
        assertEquals(a.cacheKey(25), b.cacheKey(25))
        assertTrue(a.cacheKey(25) != a.copy(sort = SortOrder.Title).cacheKey(25))
        assertTrue(a.cacheKey(25) != a.cacheKey(50))
    }

    @Test fun `list answer decodes with unknown fields and nulls`() {
        val page = ApiJson.decodeFromString(
            ItemsResponse.serializer(Raindrop.serializer()),
            """
            {"result": true, "count": 120, "collectionId": 0, "items": [
              {"_id": 1, "link": "https://a.example", "title": null, "type": "book", "excerpt": null,
               "created": "2026-01-01T00:00:00.000Z", "lastUpdate": "2026-01-01T00:00:00.000Z",
               "collection": {"${'$'}id": 7, "${'$'}ref": "collections", "oid": 7}, "creatorRef": {"_id": 1},
               "highlights": [{"_id": "h", "text": "t"}]}
            ]}
            """.trimIndent(),
        )
        assertEquals(120, page.count)
        val r = page.items.single()
        assertEquals("", r.title)
        assertEquals(BookmarkType.Link, r.type) // an unknown type falls back instead of failing
        assertEquals(7L, r.collection.id)
    }

    @Test fun `stats decode`() {
        val stats = ApiJson.decodeFromString(
            ItemsResponse.serializer(StatItem.serializer()),
            """{"result":true,"items":[{"_id":0,"count":10},{"_id":-1,"count":2},{"_id":-99,"count":1}],"meta":{"pro":true}}""",
        )
        assertEquals(mapOf(0L to 10, -1L to 2, -99L to 1), stats.items.associate { it.id to it.count })
    }

    @Test fun `body leaves out empty fields and keeps the collection ref`() {
        val json = ApiJson.encodeToString(
            RaindropBody.serializer(),
            RaindropBody(link = "https://a.example", collection = Ref(-1), pleaseParse = JsonObject(emptyMap())),
        )
        assertEquals("""{"link":"https://a.example","collection":{"${'$'}id":-1},"pleaseParse":{}}""", json)
    }

    @Test fun `rate limiter waits when the window is full`() = runTest {
        val limiter = RateLimiter(perMinute = 2, now = { testScheduler.currentTime })
        limiter.acquire()
        limiter.acquire()
        var third = false
        launch { limiter.acquire(); third = true }
        runCurrent()
        assertFalse(third)
        advanceTimeBy(59_000)
        runCurrent()
        assertFalse(third)
        advanceTimeBy(1_001)
        runCurrent()
        assertTrue(third)
    }

    @Test fun `rate limiter honours a 429 reset`() = runTest {
        val limiter = RateLimiter(perMinute = 100, now = { testScheduler.currentTime })
        limiter.backOff(resetEpochSeconds = null, retryAfterSeconds = 10)
        var done = false
        launch { limiter.acquire(); done = true }
        advanceTimeBy(9_000)
        runCurrent()
        assertFalse(done)
        advanceTimeBy(1_001)
        runCurrent()
        assertTrue(done)
    }

    @Test fun `demo token routes to sample data`() = runTest {
        val tokens = InMemoryTokenStore(DEMO_TOKEN)
        val demo = SampleRaindropRepository(tokens, latencyMs = 0)
        val account = object : com.dinesh.raindrop.data.RaindropRepository by demo {
            override suspend fun tags() = error("should not reach the account in demo mode")
        }
        val session = SessionRepository(backgroundScope, tokens, account, demo)
        assertTrue(session.tags().isNotEmpty())
    }
}
