package com.dinesh.raindrop.ui.common

import androidx.compose.runtime.Immutable
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.RaindropQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PagedBookmarks(
    val items: List<Raindrop> = emptyList(),
    val total: Int = 0,
    /** True for the first load and for pull to refresh. */
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: String? = null,
    /** False until the first page has come back, so screens can tell "loading" from "empty". */
    val loaded: Boolean = false,
)

/** Page-by-page loading of one query, shared by the bookmark list and search. */
class BookmarkPager(
    private val scope: CoroutineScope,
    private val repository: RaindropRepository,
) {
    private val _state = MutableStateFlow(PagedBookmarks())
    val state: StateFlow<PagedBookmarks> = _state.asStateFlow()

    private var query: RaindropQuery? = null
    private var nextPage = 0
    private var job: Job? = null

    /** Starts over with a new query, clearing what is shown. */
    fun load(query: RaindropQuery) {
        this.query = query
        _state.value = PagedBookmarks(isRefreshing = true)
        fetchFirstPage(query)
    }

    /** Reloads the current query from page 0, keeping the rows on screen until the answer arrives. */
    fun refresh() {
        val current = query ?: return
        _state.update { it.copy(isRefreshing = true, error = null) }
        fetchFirstPage(current)
    }

    fun loadMore() {
        val current = query ?: return
        val s = _state.value
        if (s.isRefreshing || s.isLoadingMore || s.endReached || !s.loaded) return
        _state.update { it.copy(isLoadingMore = true, error = null) }
        job = scope.launch {
            try {
                val page = repository.raindrops(current, nextPage)
                nextPage = page.page + 1
                _state.update {
                    it.copy(
                        // A bookmark saved while paging shifts the pages, so the next one can repeat a row; each id once.
                        items = (it.items + page.items).distinctBy { r -> r.id },
                        total = page.total,
                        isLoadingMore = false,
                        endReached = !page.hasMore,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoadingMore = false, error = e.message ?: "Couldn't load more") }
            }
        }
    }

    private fun fetchFirstPage(query: RaindropQuery) {
        job?.cancel()
        job = scope.launch {
            // Nothing on screen yet: show the offline copy at once, then swap in the fresh page.
            if (_state.value.items.isEmpty()) {
                repository.cachedRaindrops(query, 0)?.let { cached ->
                    _state.value = PagedBookmarks(
                        items = cached.items.distinctBy { it.id },
                        total = cached.total,
                        isRefreshing = true,
                        loaded = true,
                    )
                }
            }
            try {
                val page = repository.raindrops(query, 0)
                nextPage = 1
                _state.value = PagedBookmarks(
                    items = page.items.distinctBy { it.id },
                    total = page.total,
                    endReached = !page.hasMore,
                    loaded = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(isRefreshing = false, loaded = true, error = e.message ?: "Couldn't load bookmarks")
                }
            }
        }
    }
}
