package com.dinesh.raindrop.data.sample

import com.dinesh.raindrop.data.AuthException
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.auth.TokenStore
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.NewRaindrop
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.RaindropPage
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.Ref
import com.dinesh.raindrop.data.model.SortOrder
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.data.model.SystemCounts
import com.dinesh.raindrop.data.model.Tag
import com.dinesh.raindrop.data.model.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * In-memory stand-in for the Raindrop API. It behaves like the API where the screens can tell
 * (paging, system collections, Trash, tag counts, a short network delay) and forgets
 * everything when the app process ends.
 */
class SampleRaindropRepository(
    private val tokenStore: TokenStore,
    private val latencyMs: Long = 350,
) : RaindropRepository {

    private val mutex = Mutex()
    private val collections = SampleData.collections.toMutableList()
    private val raindrops = SampleData.raindrops().toMutableList()

    private var nextId = 5000L

    /** What has been served, by id, for [peek]. An API-backed repository would keep the same. */
    private val served = java.util.concurrent.ConcurrentHashMap<Long, Raindrop>()

    private val _changes = MutableStateFlow(0)
    override val changes: StateFlow<Int> = _changes.asStateFlow()

    override suspend fun currentUser(): User = io {
        if (tokenStore.token.value.isNullOrBlank()) throw AuthException("No token")
        SampleData.user
    }

    override suspend fun collections(): List<Collection> = io {
        val live = raindrops.filterNot { it.removed }
        collections.map { c ->
            val inside = live.filter { it.collection.id == c.id }
            c.copy(count = inside.size, lastUpdate = inside.maxOfOrNull { it.lastUpdate })
        }
    }

    override suspend fun systemCounts(): SystemCounts = io {
        val live = raindrops.filterNot { it.removed }
        SystemCounts(
            all = live.size,
            unsorted = live.count { it.collection.id == SystemCollection.UNSORTED },
            trash = raindrops.count { it.removed },
        )
    }

    override suspend fun raindrops(query: RaindropQuery, page: Int, perPage: Int): RaindropPage = io {
        val inScope = when (query.collectionId) {
            SystemCollection.ALL -> raindrops.filterNot { it.removed }
            SystemCollection.TRASH -> raindrops.filter { it.removed }
            else -> raindrops.filter { it.collection.id == query.collectionId && !it.removed }
        }
        val text = query.text.trim()
        val matches = inScope.filter { r ->
            (text.isEmpty() || r.matchesText(text)) &&
                query.tags.all { tag -> r.tags.any { it.equals(tag, ignoreCase = true) } } &&
                (query.type == null || r.type == query.type)
        }
        val sorted = when (query.sort) {
            SortOrder.Newest -> matches.sortedByDescending { it.created }
            SortOrder.Oldest -> matches.sortedBy { it.created }
            SortOrder.Title -> matches.sortedBy { it.title.lowercase() }
        }
        RaindropPage(
            items = sorted.drop(page * perPage).take(perPage),
            page = page,
            total = sorted.size,
        ).also { page -> page.items.forEach { served[it.id] = it } }
    }

    override fun peek(id: Long): Raindrop? = served[id]

    override suspend fun raindrop(id: Long): Raindrop = io {
        raindrops.firstOrNull { it.id == id } ?: throw NoSuchElementException("Bookmark $id not found")
    }.also { served[it.id] = it }

    override suspend fun create(draft: NewRaindrop): Raindrop = io {
        val now = Instant.now().toString()
        val domain = SampleData.domainOf(draft.link)
        val raindrop = Raindrop(
            id = nextId++,
            link = draft.link,
            title = draft.title.ifBlank { domain },
            note = draft.note,
            tags = draft.tags,
            domain = domain,
            created = now,
            lastUpdate = now,
            collection = Ref(draft.collectionId),
        )
        raindrops.add(0, raindrop)
        raindrop
    }.also { served[it.id] = it; bump() }

    override suspend fun update(raindrop: Raindrop): Raindrop = io {
        val index = raindrops.indexOfFirst { it.id == raindrop.id }
        require(index >= 0) { "Bookmark ${raindrop.id} not found" }
        val previous = raindrops[index]
        // Moving a trashed bookmark to another collection takes it out of Trash, as in the API.
        val restored = previous.removed && previous.collection != raindrop.collection
        val updated = raindrop.copy(
            lastUpdate = Instant.now().toString(),
            removed = previous.removed && !restored,
        )
        raindrops[index] = updated
        updated
    }.also { served[it.id] = it; bump() }

    override suspend fun delete(id: Long) {
        io {
            val index = raindrops.indexOfFirst { it.id == id }
            require(index >= 0) { "Bookmark $id not found" }
            if (raindrops[index].removed) {
                raindrops.removeAt(index)
            } else {
                raindrops[index] = raindrops[index].copy(removed = true)
            }
        }
        served.remove(id)
        bump()
    }

    override suspend fun tags(): List<Tag> = io {
        raindrops.filterNot { it.removed }
            .flatMap { it.tags }
            .groupingBy { it }
            .eachCount()
            .map { (name, count) -> Tag(name, count) }
            .sortedWith(compareByDescending<Tag> { it.count }.thenBy { it.name })
    }

    private suspend fun <T> io(block: () -> T): T {
        delay(latencyMs)
        // Filtering and sorting stay off the main thread, as network and parsing will.
        return withContext(Dispatchers.Default) { mutex.withLock { block() } }
    }

    private fun bump() {
        _changes.value += 1
    }

    private fun Raindrop.matchesText(text: String): Boolean =
        title.contains(text, ignoreCase = true) ||
            excerpt.contains(text, ignoreCase = true) ||
            note.contains(text, ignoreCase = true) ||
            link.contains(text, ignoreCase = true) ||
            highlights.any { it.text.contains(text, ignoreCase = true) }
}
