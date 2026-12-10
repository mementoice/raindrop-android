@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.tags

import com.dinesh.raindrop.ui.icons.Ph
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.dinesh.raindrop.data.model.Tag
import com.dinesh.raindrop.ui.components.EmptyState
import com.dinesh.raindrop.ui.components.Loading
import com.dinesh.raindrop.ui.components.MetaText
import com.dinesh.raindrop.ui.components.RefreshBox
import com.dinesh.raindrop.ui.components.FrostedHeader
import com.dinesh.raindrop.ui.components.frostSource
import com.dinesh.raindrop.ui.components.rememberScreenFrost
import com.dinesh.raindrop.ui.components.ScreenTopBar
import com.dinesh.raindrop.ui.components.rememberScrolledPastHeader
import com.dinesh.raindrop.ui.navigation.LocalFloatingBarClearance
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
    val listState = rememberLazyListState()
    val scrolled by listState.rememberScrolledPastHeader()
    val haptics = LocalHapticFeedback.current

    val frost = rememberScreenFrost()

    Scaffold(
        topBar = { FrostedHeader(frost, lifted = listState.canScrollBackward) { ScreenTopBar(title = "Tags", scrolled = scrolled) } },
    ) { padding ->
        RefreshBox(
            isRefreshing = state.refreshing && state.loaded,
            onRefresh = {
                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                vm.refresh()
            },
            modifier = Modifier.fillMaxSize().frostSource(frost),
            indicatorTopPadding = padding.calculateTopPadding(),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + LocalFloatingBarClearance.current,
                ),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header", contentType = "header") {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
                        MetaText(if (state.loaded) "${state.tags.size} tags" else "Loading")
                        Text(
                            "Tags",
                            style = MaterialTheme.typography.headlineLarge,
                            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                        )
                        OutlinedTextField(
                            value = filter,
                            onValueChange = { filter = it },
                            placeholder = { Text("Filter tags") },
                            leadingIcon = { Icon(Ph.FunnelSimple, contentDescription = null) },
                            singleLine = true,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                when {
                    !state.loaded -> item(key = "loading", contentType = "status") {
                        Loading(Modifier.fillMaxWidth().padding(top = 48.dp))
                    }
                    state.error != null -> item(key = "error", contentType = "status") {
                        EmptyState("Couldn't load tags", state.error)
                    }
                    shown.isEmpty() -> item(key = "empty", contentType = "status") {
                        EmptyState(
                            if (state.tags.isEmpty()) "No tags yet" else "No tag matches \"$filter\"",
                            icon = Ph.Tag,
                        )
                    }
                }
                items(shown, key = { it.name }, contentType = { "tag" }) { tag ->
                    ListItem(
                        headlineContent = { Text("#${tag.name}") },
                        trailingContent = {
                            Text(
                                tag.count.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        modifier = Modifier.animateItem().clickable { onOpenTag(tag.name) },
                    )
                }
            }
        }
    }
}
