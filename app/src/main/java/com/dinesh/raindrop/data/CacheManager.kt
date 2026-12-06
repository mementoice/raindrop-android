package com.dinesh.raindrop.data

/** The app's on-device caches (images today, API responses later). */
interface CacheManager {
    suspend fun sizeBytes(): Long
    suspend fun clear()
}
