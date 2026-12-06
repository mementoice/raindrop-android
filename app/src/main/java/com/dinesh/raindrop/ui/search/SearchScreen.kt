@file:OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)

package com.dinesh.raindrop.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.BookmarkType
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.Tag
import com.dinesh.raindrop.ui.common.BookmarkPager
import com.dinesh.raindrop.ui.common.PagedBookmarks
import com.dinesh.raindrop.ui.components.BookmarkList
import com.dinesh.raindrop.ui.components.EmptyState
import com.dinesh.raindrop.ui.components.icon
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchFilters(
    val text: String = "",
    val tags: Set<String> = emptySet(),
    val type: BookmarkType? = null,
) {
    val isEmpty: Boolean get() = text.isBlank() && tags.isEmpty() && type == null

    fun toQuery() = RaindropQuery(text = text.trim(), tags = tags.toList(), type = type)
}

class SearchViewModel(private val repository: RaindropRepository) : ViewModel() {
    private val pager = BookmarkPager(viewModelScope, repository)
    val results: StateFlow<PagedBookmarks> = pager.state

    private val _filters = MutableStateFlow(SearchFilters())
    val filters: StateFlow<SearchFilters> = _filters.asStateFlow()

    private val _tags = MutableStateFlow<List<Tag>>(emptyList())
    val tags: StateFlow<List<Tag>> = _tags.asStateFlow()

    init {
        viewModelScope.launch { _tags.value = runCatching { repository.tags() }.getOrDefault(emptyList()) }
        viewModelScope.launch {
            // Wait for a pause in typing before asking; chip taps go through almost at once.
            _filters.debounce(300).distinctUntilChanged().collect { f ->
                if (!f.isEmpty) pager.load(f.toQuery())
            }
        }
        viewModelScope.launch {
            repository.changes.drop(1).collect {
                if (!_filters.value.isEmpty) pager.refresh()
                _tags.value = runCatching { repository.tags() }.getOrDefault(_tags.value)
            }
        }
    }

    fun setText(text: String) = _filters.update { it.copy(text = text) }
    fun toggleTag(tag: String) = _filters.update { f ->
        f.copy(tags = if (tag in f.tags) f.tags - tag else f.tags + tag)
    }
    fun setType(type: BookmarkType?) = _filters.update { it.copy(type = type) }
    fun refresh() = pager.refresh()
    fun loadMore() = pager.loadMore()
}

@Composable
fun SearchScreen(onOpen: (Long) -> Unit) {
    val deps = LocalAppDependencies.current
    val vm = viewModel { SearchViewModel(deps.repository) }
    val filters by vm.filters.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("Search") }) }) { padding ->
        Column(Modifier.padding(padding)) {
            OutlinedTextField(
                value = filters.text,
                onValueChange = vm::setText,
                placeholder = { Text("Titles, notes, links and highlights") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (filters.text.isNotEmpty()) {
                        IconButton(onClick = { vm.setText("") }) {
                            Icon(Icons.Outlined.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )

            FilterLabel("Type")
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(BookmarkType.entries) { type ->
                    FilterChip(
                        selected = filters.type == type,
                        onClick = { vm.setType(if (filters.type == type) null else type) },
                        label = { Text(type.label) },
                        leadingIcon = { Icon(type.icon, contentDescription = null, Modifier.size(16.dp)) },
                    )
                }
            }

            if (tags.isNotEmpty()) {
                FilterLabel("Tags")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Selected tags first, so they stay in view.
                    val ordered = tags.sortedByDescending { it.name in filters.tags }
                    items(ordered, key = { it.name }) { tag ->
                        FilterChip(
                            selected = tag.name in filters.tags,
                            onClick = { vm.toggleTag(tag.name) },
                            label = { Text("#${tag.name}") },
                        )
                    }
                }
            }

            if (filters.isEmpty) {
                EmptyState(
                    "Search your bookmarks",
                    "Type a word, or pick a type or a tag.",
                    icon = Icons.Outlined.Search,
                )
            } else {
                BookmarkList(
                    state = results,
                    onRefresh = vm::refresh,
                    onLoadMore = vm::loadMore,
                    onOpen = { onOpen(it.id) },
                    contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                    empty = { EmptyState("Nothing matches", icon = Icons.Outlined.SearchOff) },
                )
            }
        }
    }
}

@Composable
private fun FilterLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}
