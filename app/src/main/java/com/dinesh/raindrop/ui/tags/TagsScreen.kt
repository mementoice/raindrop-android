@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.tags

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.Tag
import com.dinesh.raindrop.ui.components.EmptyState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TagsState(
    val tags: List<Tag> = emptyList(),
    val loaded: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
)

class TagsViewModel(private val repository: RaindropRepository) : ViewModel() {
    private val _state = MutableStateFlow(TagsState())
    val state: StateFlow<TagsState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.cachedTags()?.let { cached ->
                if (!_state.value.loaded) _state.value = TagsState(tags = cached, loaded = true, refreshing = true)
            }
        }
        refresh()
        viewModelScope.launch { repository.changes.drop(1).collect { refresh() } }
    }

    fun refresh() {
        _state.update { it.copy(refreshing = true, error = null) }
        viewModelScope.launch {
            try {
                val tags = repository.tags()
                _state.value = TagsState(tags = tags, loaded = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(refreshing = false, loaded = true, error = e.message ?: "Couldn't load tags") }
            }
        }
    }
}

@Composable
fun TagsScreen(onOpenTag: (String) -> Unit) {
    val deps = LocalAppDependencies.current
    val vm = viewModel { TagsViewModel(deps.repository) }
    val state by vm.state.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("") }
    val shown = state.tags.filter { it.name.contains(filter.trim().removePrefix("#"), ignoreCase = true) }

    Scaffold(topBar = { TopAppBar(title = { Text("Tags") }) }) { padding ->
        Column(Modifier.padding(padding)) {
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = { Text("Filter tags") },
                leadingIcon = { Icon(Icons.Outlined.FilterList, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            PullToRefreshBox(
                isRefreshing = state.refreshing && state.loaded,
                onRefresh = vm::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    !state.loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        if (state.error != null) {
                            item { EmptyState("Couldn't load tags", state.error) }
                        } else if (shown.isEmpty()) {
                            item {
                                EmptyState(
                                    if (state.tags.isEmpty()) "No tags yet" else "No tag matches \"$filter\"",
                                    icon = Icons.AutoMirrored.Outlined.Label,
                                )
                            }
                        }
                        items(shown, key = { it.name }) { tag ->
                            ListItem(
                                headlineContent = { Text("#${tag.name}") },
                                trailingContent = {
                                    Text(
                                        tag.count.toString(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                modifier = Modifier.clickable { onOpenTag(tag.name) },
                            )
                        }
                    }
                }
            }
        }
    }
}
