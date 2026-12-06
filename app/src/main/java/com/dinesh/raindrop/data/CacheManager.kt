package com.dinesh.raindrop.data

/** The app's on-device caches: images and the offline copy of bookmarks. */
interface CacheManager {
    suspend fun sizeBytes(): Long
    suspend fun clear()
}
