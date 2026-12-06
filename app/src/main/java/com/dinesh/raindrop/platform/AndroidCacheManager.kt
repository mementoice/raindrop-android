package com.dinesh.raindrop.platform

import android.content.Context
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import com.dinesh.raindrop.data.CacheManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Coil's image cache, which is all the app caches until the API layer adds its own. */
@OptIn(ExperimentalCoilApi::class)
class AndroidCacheManager(private val context: Context) : CacheManager {
    private val loader get() = SingletonImageLoader.get(context)

    override suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        loader.diskCache?.size ?: 0L
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
        Unit
    }
}
