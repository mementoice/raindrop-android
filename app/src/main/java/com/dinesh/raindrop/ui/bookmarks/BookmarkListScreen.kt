@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.bookmarks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.BookmarkType
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.SortOrder
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.ui.common.BookmarkPager
import com.dinesh.raindrop.ui.common.PagedBookmarks
import com.dinesh.raindrop.ui.components.BookmarkList
import com.dinesh.raindrop.ui.components.BookmarkRow
import com.dinesh.raindrop.ui.components.EmptyState
import com.dinesh.raindrop.ui.components.MetaText
import com.dinesh.raindrop.ui.components.ScreenTopBar
import com.dinesh.raindrop.ui.components.rememberScrolledPastHeader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class BookmarkListViewModel(
    repository: RaindropRepository,
    collectionId: Long,
    tag: String?,
) : ViewModel() {
    private val pager = BookmarkPager(viewModelScope, repository)
    val bookmarks: StateFlow<PagedBookmarks> = pager.state

    private val _query = MutableStateFlow(
        RaindropQuery(collectionId = collectionId, tags = listOfNotNull(tag)),
    )
    val query: StateFlow<RaindropQuery> = _query.asStateFlow()

    init {
        pager.load(_query.value)
        viewModelScope.launch { repository.changes.drop(1).collect { pager.refresh() } }
    }

    fun refresh() = pager.refresh()
    fun loadMore() = pager.loadMore()

    fun setType(type: BookmarkType?) {
        if (type == _query.value.type) return
        _query.value = _query.value.copy(type = type)
        pager.load(_query.value)
    }

    fun setSort(sort: SortOrder) {
        if (sort == _query.value.sort) return
        _query.value = _query.value.copy(sort = sort)
        pager.load(_query.value)
    }
}

@Composable
fun BookmarkListScreen(
    collectionId: Long,
    title: String,
    tag: String?,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onAdd: (collectionId: Long) -> Unit,
) {
    val deps = LocalAppDependencies.current
    val vm = viewModel(key = "list-$collectionId-$tag") { BookmarkListViewModel(deps.repository, collectionId, tag) }
    val state by vm.bookmarks.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scrolled by listState.rememberScrolledPastHeader()
    val haptics = LocalHapticFeedback.current
    var sortMenu by remember { mutableStateOf(false) }
    val isTrash = collectionId == SystemCollection.TRASH

    Scaffold(
        topBar = {
            ScreenTopBar(
                title = title,
                scrolled = scrolled,
                onBack = onBack,
                actions = {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Sort")
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        listOf(
                            SortOrder.Newest to "Newest first",
                            SortOrder.Oldest to "Oldest first",
                            SortOrder.Title to "By title",
                        ).forEach { (sort, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                trailingIcon = {
                                    if (query.sort == sort) Icon(Icons.Outlined.Check, contentDescription = "Selected")
                                },
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    vm.setSort(sort)
                                    sortMenu = false
                                },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (!isTrash) {
                FloatingActionButton(
                    onClick = { onAdd(if (collectionId > 0) collectionId else SystemCollection.UNSORTED) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add bookmark")
                }
            }
        },
    ) { padding ->
        BookmarkList(
            state = state,
            onRefresh = vm::refresh,
            onLoadMore = vm::loadMore,
            listState = listState,
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier.padding(padding),
            header = {
                item(key = "title", contentType = "header") {
                    Column(
                        Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(title, style = MaterialTheme.typography.headlineMedium)
                        MetaText(if (state.loaded) "${state.total} links" else " ")
                    }
                }
                item(key = "types", contentType = "chips") {
                    TypeChips(
                        selected = query.type,
                        total = state.total.takeIf { state.loaded && query.type == null },
                        onSelect = { type ->
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            vm.setType(type)
                        },
                    )
                }
            },
            empty = {
                when {
                    isTrash -> EmptyState("Trash is empty", icon = Icons.Outlined.Delete)
                    query.type != null -> EmptyState("No ${query.type!!.plural.lowercase()} here")
                    else -> EmptyState(
                        "Nothing saved here yet",
                        "Save a link with the + button, or share it to this app from your browser.",
                        icon = Icons.Outlined.BookmarkBorder,
                    )
                }
            },
        ) { raindrop ->
            BookmarkRow(raindrop, onClick = { onOpen(raindrop.id) })
        }
    }
}

/** All, then one chip per bookmark type. Picking the selected type again goes back to All. */
@Composable
private fun TypeChips(selected: BookmarkType?, total: Int?, onSelect: (BookmarkType?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text(if (total != null) "All $total" else "All") },
                leadingIcon = if (selected == null) {
                    { Icon(Icons.Outlined.Check, contentDescription = null, Modifier.size(16.dp)) }
                } else {
                    null
                },
            )
        }
        items(BookmarkType.entries, key = { it.name }) { type ->
            FilterChip(
                selected = selected == type,
                onClick = { onSelect(if (selected == type) null else type) },
                label = { Text(type.plural) },
                leadingIcon = if (selected == type) {
                    { Icon(Icons.Outlined.Check, contentDescription = null, Modifier.size(16.dp)) }
                } else {
                    null
                },
            )
        }
    }
}

private val BookmarkType.plural: String
    get() = when (this) {
        BookmarkType.Link -> "Links"
        BookmarkType.Article -> "Articles"
        BookmarkType.Image -> "Images"
        BookmarkType.Video -> "Videos"
        BookmarkType.Document -> "Docs"
        BookmarkType.Audio -> "Audio"
    }
