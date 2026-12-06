package com.dinesh.raindrop.platform

import android.content.Context
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import com.dinesh.raindrop.data.CacheManager
import com.dinesh.raindrop.data.cache.CacheDatabase
import com.dinesh.raindrop.data.cache.RaindropCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Coil's image cache plus the offline copy of the account's bookmarks. */
@OptIn(ExperimentalCoilApi::class)
class AndroidCacheManager(
    private val context: Context,
    private val bookmarks: RaindropCache,
) : CacheManager {
    private val loader get() = SingletonImageLoader.get(context)

    override suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        val db = context.getDatabasePath(CacheDatabase.NAME)
        val dbBytes = listOf(db.path, "${db.path}-wal", "${db.path}-shm").sumOf { java.io.File(it).length() }
        (loader.diskCache?.size ?: 0L) + dbBytes
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
        bookmarks.clear()
    }
}
