package com.dinesh.raindrop.data

import com.dinesh.raindrop.data.auth.TokenStore
import com.dinesh.raindrop.data.auth.isDemo
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.NewRaindrop
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.RaindropPage
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.SystemCounts
import com.dinesh.raindrop.data.model.Tag
import com.dinesh.raindrop.data.model.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * The repository screens use. It sends each call to the real account, or to the sample data
 * while the app is in demo mode, so switching between them needs no change anywhere else.
 */
class SessionRepository(
    scope: CoroutineScope,
    private val tokenStore: TokenStore,
    private val account: RaindropRepository,
    private val demo: RaindropRepository,
) : RaindropRepository {

    private val current: RaindropRepository get() = if (tokenStore.isDemo) demo else account

    private val _changes = MutableStateFlow(0)
    override val changes: StateFlow<Int> = _changes.asStateFlow()

    init {
        scope.launch { merge(account.changes.drop(1), demo.changes.drop(1)).collect { _changes.value += 1 } }
    }

    override suspend fun currentUser(): User = current.currentUser()
    override suspend fun collections(): List<Collection> = current.collections()
    override suspend fun systemCounts(): SystemCounts = current.systemCounts()
    override suspend fun raindrops(query: RaindropQuery, page: Int, perPage: Int): RaindropPage =
        current.raindrops(query, page, perPage)
    override suspend fun raindrop(id: Long): Raindrop = current.raindrop(id)
    override fun peek(id: Long): Raindrop? = current.peek(id)
    override suspend fun create(draft: NewRaindrop): Raindrop = current.create(draft)
    override suspend fun update(raindrop: Raindrop): Raindrop = current.update(raindrop)
    override suspend fun delete(id: Long) = current.delete(id)
    override suspend fun tags(): List<Tag> = current.tags()
    override suspend fun cachedCollections(): List<Collection>? = current.cachedCollections()
    override suspend fun cachedUser(): User? = current.cachedUser()
    override suspend fun cachedSystemCounts(): SystemCounts? = current.cachedSystemCounts()
    override suspend fun cachedRaindrops(query: RaindropQuery, page: Int, perPage: Int): RaindropPage? =
        current.cachedRaindrops(query, page, perPage)
    override suspend fun cachedTags(): List<Tag>? = current.cachedTags()
}
