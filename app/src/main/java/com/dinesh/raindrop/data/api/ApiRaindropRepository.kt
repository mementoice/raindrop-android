package com.dinesh.raindrop.data.api

import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.cache.RaindropCache
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.NewRaindrop
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.RaindropPage
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.Ref
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.data.model.SystemCounts
import com.dinesh.raindrop.data.model.Tag
import com.dinesh.raindrop.data.model.User
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.ConcurrentHashMap

/**
 * The real Raindrop account. Every answer is also written to [cache]; when the phone is offline,
 * reads fall back to what the cache holds, and only fail when it holds nothing.
 */
class ApiRaindropRepository(
    private val api: RaindropApi,
    private val cache: RaindropCache,
) : RaindropRepository {

    private val _changes = MutableStateFlow(0)
    override val changes: StateFlow<Int> = _changes.asStateFlow()

    /** What has been served, by id, for [peek]. */
    private val served = ConcurrentHashMap<Long, Raindrop>()

    override suspend fun currentUser(): User =
        orCached({ cache.user() }) { api.user().also { cache.putUser(it) } }

    override suspend fun collections(): List<Collection> = orCached({ cache.collections() }) {
        // Raindrop serves top-level and nested collections from two calls; each nested one names its parent.
        val all = coroutineScope {
            val roots = async { api.rootCollections() }
            val children = async { api.childCollections() }
            // Each id once: the lists key rows by id, and a repeat would stop them drawing.
            (roots.await() + children.await()).distinctBy { it.id }
        }
        all.also { cache.putCollections(it) }
    }

    override suspend fun systemCounts(): SystemCounts = orCached({ cache.counts() }) {
        val stats = api.stats().associate { it.id to it.count }
        SystemCounts(
            all = stats[SystemCollection.ALL] ?: 0,
            unsorted = stats[SystemCollection.UNSORTED] ?: 0,
            trash = stats[SystemCollection.TRASH] ?: 0,
        ).also { cache.putCounts(it) }
    }

    override suspend fun raindrops(query: RaindropQuery, page: Int, perPage: Int): RaindropPage =
        orCached({ cache.page(query, page, perPage) }) {
            val answer = api.raindrops(query, page, perPage)
            RaindropPage(items = answer.items, page = page, total = answer.count ?: answer.items.size)
                .also { cache.savePage(query, it, perPage) }
        }.also { p -> p.items.forEach { served[it.id] = it } }

    override fun peek(id: Long): Raindrop? = served[id]

    override suspend fun raindrop(id: Long): Raindrop =
        orCached({ cache.raindrop(id) }) { api.raindrop(id).also { cache.putRaindrop(it) } }
            .also { served[it.id] = it }

    override suspend fun create(draft: NewRaindrop): Raindrop {
        val created = api.create(
            RaindropBody(
                link = draft.link,
                title = draft.title.ifBlank { null },
                note = draft.note.ifBlank { null },
                tags = draft.tags,
                collection = Ref(draft.collectionId),
                pleaseParse = JsonObject(emptyMap()),
            ),
        )
        cache.putRaindrop(created)
        served[created.id] = created
        bump()
        return created
    }

    override suspend fun update(raindrop: Raindrop): Raindrop {
        val updated = api.update(
            raindrop.id,
            RaindropBody(
                link = raindrop.link,
                title = raindrop.title,
                note = raindrop.note,
                excerpt = raindrop.excerpt,
                tags = raindrop.tags,
                collection = raindrop.collection,
                important = raindrop.important,
            ),
        )
        cache.putRaindrop(updated)
        served[updated.id] = updated
        bump()
        return updated
    }

    override suspend fun delete(id: Long) {
        api.delete(id)
        cache.deleteRaindrop(id)
        served.remove(id)
        bump()
    }

    override suspend fun tags(): List<Tag> = orCached({ cache.tags() }) {
        api.tags().distinctBy { it.name }.sortedWith(compareByDescending<Tag> { it.count }.thenBy { it.name.lowercase() })
            .also { cache.putTags(it) }
    }

    override suspend fun cachedCollections(): List<Collection>? = cache.collections()
    override suspend fun cachedUser(): User? = cache.user()
    override suspend fun cachedSystemCounts(): SystemCounts? = cache.counts()
    override suspend fun cachedRaindrops(query: RaindropQuery, page: Int, perPage: Int): RaindropPage? =
        cache.page(query, page, perPage)?.also { p -> p.items.forEach { served[it.id] = it } }
    override suspend fun cachedTags(): List<Tag>? = cache.tags()

    /** Drops everything kept for the signed-out account. */
    suspend fun forget() {
        served.clear()
        cache.clear()
    }

    private fun bump() {
        _changes.value += 1
    }

    /** Fresh from the API; offline, the cached copy if there is one. */
    private suspend fun <T> orCached(cached: suspend () -> T?, fresh: suspend () -> T): T = try {
        fresh()
    } catch (e: OfflineException) {
        cached() ?: throw e
    }
}
