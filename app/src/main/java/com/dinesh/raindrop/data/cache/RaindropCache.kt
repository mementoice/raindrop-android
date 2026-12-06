package com.dinesh.raindrop.data.cache

import com.dinesh.raindrop.data.api.ApiJson
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.RaindropPage
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.SystemCounts
import com.dinesh.raindrop.data.model.Tag
import com.dinesh.raindrop.data.model.User
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/**
 * The offline copy of what the API last sent, so lists open at once and still show
 * without a connection. Reads and writes run off the main thread; a broken row reads as missing.
 */
class RaindropCache(private val db: CacheDatabase) {
    private val dao = db.dao()

    suspend fun page(query: RaindropQuery, page: Int, perPage: Int): RaindropPage? = read {
        val row = dao.page(query.cacheKey(perPage), page) ?: return@read null
        val ids = ApiJson.decodeFromString(IdList, row.ids)
        val byId = dao.raindrops(ids).associate { it.id to decode(Raindrop.serializer(), it.json) }
        val items = ids.mapNotNull { byId[it] }
        if (items.size < ids.size) null else RaindropPage(items = items, page = page, total = row.total)
    }

    suspend fun savePage(query: RaindropQuery, page: RaindropPage, perPage: Int) = write {
        dao.savePage(
            CachedPage(
                queryKey = query.cacheKey(perPage),
                page = page.page,
                total = page.total,
                ids = ApiJson.encodeToString(IdList, page.items.map { it.id }),
            ),
            page.items.map { it.toRow() },
        )
    }

    suspend fun raindrop(id: Long): Raindrop? = read { dao.raindrop(id)?.let { decode(Raindrop.serializer(), it.json) } }

    suspend fun putRaindrop(raindrop: Raindrop) = write { dao.putRaindrops(listOf(raindrop.toRow())) }

    suspend fun deleteRaindrop(id: Long) = write { dao.deleteRaindrop(id) }

    suspend fun collections(): List<Collection>? = value(KEY_COLLECTIONS, ListSerializer(Collection.serializer()))
    suspend fun putCollections(items: List<Collection>) = putValue(KEY_COLLECTIONS, ListSerializer(Collection.serializer()), items)

    suspend fun counts(): SystemCounts? = value(KEY_COUNTS, CountsJson.serializer())?.let { SystemCounts(it.all, it.unsorted, it.trash) }
    suspend fun putCounts(c: SystemCounts) = putValue(KEY_COUNTS, CountsJson.serializer(), CountsJson(c.all, c.unsorted, c.trash))

    suspend fun tags(): List<Tag>? = value(KEY_TAGS, ListSerializer(Tag.serializer()))
    suspend fun putTags(items: List<Tag>) = putValue(KEY_TAGS, ListSerializer(Tag.serializer()), items)

    suspend fun user(): User? = value(KEY_USER, User.serializer())
    suspend fun putUser(user: User) = putValue(KEY_USER, User.serializer(), user)

    /** Forgets everything, as on sign-out, so the next account starts clean. */
    suspend fun clear() = write { db.clearAllTables() }

    private suspend fun <T> value(key: String, serializer: KSerializer<T>): T? =
        read { dao.value(key)?.let { decode(serializer, it) } }

    private suspend fun <T> putValue(key: String, serializer: KSerializer<T>, value: T) =
        write { dao.putValue(CachedValue(key, ApiJson.encodeToString(serializer, value))) }

    private fun Raindrop.toRow() = CachedRaindrop(id, ApiJson.encodeToString(Raindrop.serializer(), this))

    private fun <T> decode(serializer: KSerializer<T>, json: String): T? =
        runCatching { ApiJson.decodeFromString(serializer, json) }.getOrNull()

    private suspend fun <T> read(block: suspend () -> T?): T? = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: VirtualMachineError) {
            throw e
        } catch (_: Throwable) {
            // Includes Errors such as a broken database library, which must not close the app.
            null
        }
    }

    /** The cache is best effort: a failed write never fails the call that fetched the data. */
    private suspend fun write(block: suspend () -> Unit) = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: VirtualMachineError) {
            throw e
        } catch (_: Throwable) {
        }
    }

    @Serializable
    private class CountsJson(val all: Int, val unsorted: Int, val trash: Int)

    private companion object {
        val IdList = ListSerializer(Long.serializer())
        const val KEY_COLLECTIONS = "collections"
        const val KEY_COUNTS = "counts"
        const val KEY_TAGS = "tags"
        const val KEY_USER = "user"
    }
}

/** Identifies one list (collection, filters, sort, page size) in the cache. */
fun RaindropQuery.cacheKey(perPage: Int): String = listOf(
    collectionId.toString(),
    sort.name,
    type?.name.orEmpty(),
    tags.map { it.lowercase() }.sorted().joinToString(","),
    text.trim().lowercase(),
    perPage.toString(),
).joinToString("|")
