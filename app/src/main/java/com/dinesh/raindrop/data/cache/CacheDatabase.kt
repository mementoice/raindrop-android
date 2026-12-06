package com.dinesh.raindrop.data.cache

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

/** One bookmark as the API last sent it, stored as its JSON so new API fields need no migration. */
@Entity(tableName = "raindrops")
data class CachedRaindrop(@PrimaryKey val id: Long, val json: String)

/** One page of one list: which bookmarks it held, in order, and how many the list had in all. */
@Entity(tableName = "pages", primaryKeys = ["queryKey", "page"])
data class CachedPage(val queryKey: String, val page: Int, val total: Int, val ids: String)

/** Small whole answers kept as JSON: collections, counts, tags and the account. */
@Entity(tableName = "kv")
data class CachedValue(@PrimaryKey val key: String, val json: String)

@Dao
interface CacheDao {
    @Upsert
    suspend fun putRaindrops(items: List<CachedRaindrop>)

    @Query("SELECT * FROM raindrops WHERE id IN (:ids)")
    suspend fun raindrops(ids: List<Long>): List<CachedRaindrop>

    @Query("SELECT * FROM raindrops WHERE id = :id")
    suspend fun raindrop(id: Long): CachedRaindrop?

    @Query("DELETE FROM raindrops WHERE id = :id")
    suspend fun deleteRaindrop(id: Long)

    @Upsert
    suspend fun putPage(page: CachedPage)

    @Query("SELECT * FROM pages WHERE queryKey = :queryKey AND page = :page")
    suspend fun page(queryKey: String, page: Int): CachedPage?

    /** A fresh first page makes the later pages of the same list stale. */
    @Query("DELETE FROM pages WHERE queryKey = :queryKey AND page > :page")
    suspend fun dropPagesAfter(queryKey: String, page: Int)

    @Upsert
    suspend fun putValue(value: CachedValue)

    @Query("SELECT json FROM kv WHERE `key` = :key")
    suspend fun value(key: String): String?

    @Transaction
    suspend fun savePage(page: CachedPage, items: List<CachedRaindrop>) {
        putRaindrops(items)
        if (page.page == 0) dropPagesAfter(page.queryKey, 0)
        putPage(page)
    }
}

@Database(
    entities = [CachedRaindrop::class, CachedPage::class, CachedValue::class],
    version = 1,
    exportSchema = false,
)
abstract class CacheDatabase : RoomDatabase() {
    abstract fun dao(): CacheDao

    companion object {
        const val NAME = "raindrop-cache.db"

        fun open(context: Context): CacheDatabase =
            Room.databaseBuilder(context.applicationContext, CacheDatabase::class.java, NAME)
                // It's only a cache: on a schema change, start empty and refill from the API.
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
