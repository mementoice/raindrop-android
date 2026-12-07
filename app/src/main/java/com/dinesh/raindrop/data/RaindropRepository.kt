package com.dinesh.raindrop.data

import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.NewRaindrop
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.RaindropPage
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.SystemCounts
import com.dinesh.raindrop.data.model.Tag
import com.dinesh.raindrop.data.model.User
import kotlinx.coroutines.flow.StateFlow

/**
 * Everything the screens need from Raindrop. Screens only see this interface:
 * [com.dinesh.raindrop.data.api.ApiRaindropRepository] backs it for a signed-in account, and
 * [com.dinesh.raindrop.data.sample.SampleRaindropRepository] in demo mode.
 */
interface RaindropRepository {

    /** Goes up by one after every change made through this repository, so open screens know to reload. */
    val changes: StateFlow<Int>

    /** Checks the token and returns its account. Throws [AuthException] when the token is refused. */
    suspend fun currentUser(): User

    /** Every collection the user owns, nested ones included (each carries its parent). */
    suspend fun collections(): List<Collection>

    suspend fun systemCounts(): SystemCounts

    /** One page of bookmarks, counted from 0. */
    suspend fun raindrops(query: RaindropQuery, page: Int, perPage: Int = RaindropPage.PAGE_SIZE): RaindropPage

    suspend fun raindrop(id: Long): Raindrop

    /**
     * The copy of a bookmark this repository last served, if it still holds one, without waiting.
     * The detail screen draws from it at once, so the cover can fly in from the list row, then
     * swaps in the fresh copy from [raindrop].
     */
    fun peek(id: Long): Raindrop? = null

    suspend fun create(draft: NewRaindrop): Raindrop

    suspend fun update(raindrop: Raindrop): Raindrop

    /** Moves a bookmark to Trash, or deletes it for good when it is already there. */
    suspend fun delete(id: Long)

    /** Tags across all collections, with how many bookmarks carry each. */
    suspend fun tags(): List<Tag>

    // What the offline cache holds from the last visit, or null. Screens draw these at once,
    // then replace them with the fresh answer from the calls above.

    suspend fun cachedCollections(): List<Collection>? = null

    suspend fun cachedUser(): User? = null

    suspend fun cachedSystemCounts(): SystemCounts? = null

    suspend fun cachedRaindrops(query: RaindropQuery, page: Int, perPage: Int = RaindropPage.PAGE_SIZE): RaindropPage? = null

    suspend fun cachedTags(): List<Tag>? = null
}

class AuthException(message: String) : Exception(message)
