@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.bookmarks

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.SortOrder
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.ui.common.BookmarkPager
import com.dinesh.raindrop.ui.common.PagedBookmarks
import com.dinesh.raindrop.ui.components.BookmarkList
import com.dinesh.raindrop.ui.components.EmptyState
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
    var sortMenu by remember { mutableStateOf(false) }
    val isTrash = collectionId == SystemCollection.TRASH

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (state.loaded) "$title (${state.total})" else title)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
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
                                leadingIcon = { RadioButton(selected = query.sort == sort, onClick = null) },
                                onClick = { vm.setSort(sort); sortMenu = false },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (!isTrash) {
                FloatingActionButton(onClick = {
                    onAdd(if (collectionId > 0) collectionId else SystemCollection.UNSORTED)
                }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add bookmark")
                }
            }
        },
    ) { padding ->
        BookmarkList(
            state = state,
            onRefresh = vm::refresh,
            onLoadMore = vm::loadMore,
            onOpen = { onOpen(it.id) },
            contentPadding = PaddingValues(bottom = 88.dp),
            modifier = Modifier.padding(padding),
            empty = {
                if (isTrash) {
                    EmptyState("Trash is empty", icon = Icons.Outlined.Delete)
                } else {
                    EmptyState(
                        "No bookmarks here yet",
                        "Save a link with the + button, or share it to this app from your browser.",
                        icon = Icons.Outlined.BookmarkBorder,
                    )
                }
            },
        )
    }
}
