@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.collections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.data.model.SystemCounts
import com.dinesh.raindrop.ui.components.CollectionNode
import com.dinesh.raindrop.ui.components.parseHexColor
import com.dinesh.raindrop.ui.components.toTree
import com.dinesh.raindrop.ui.components.visible
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CollectionsState(
    val tree: List<CollectionNode> = emptyList(),
    val expanded: Set<Long> = emptySet(),
    val counts: SystemCounts? = null,
    val refreshing: Boolean = false,
    val error: String? = null,
) {
    val loaded: Boolean get() = counts != null
    val visibleTree: List<CollectionNode> get() = tree.visible(expanded)
}

class CollectionsViewModel(private val repository: RaindropRepository) : ViewModel() {
    private val _state = MutableStateFlow(CollectionsState())
    val state: StateFlow<CollectionsState> = _state.asStateFlow()
    private var expandedFromServer = false

    init {
        refresh()
        viewModelScope.launch { repository.changes.drop(1).collect { refresh() } }
    }

    fun refresh() {
        _state.update { it.copy(refreshing = true, error = null) }
        viewModelScope.launch {
            try {
                val collections = repository.collections()
                val counts = repository.systemCounts()
                _state.update { s ->
                    // Start from Raindrop's own expanded flags, then keep whatever the user toggles here.
                    val expanded = if (expandedFromServer) s.expanded
                    else collections.filter { it.expanded }.map { it.id }.toSet()
                    expandedFromServer = true
                    s.copy(tree = collections.toTree(), counts = counts, expanded = expanded, refreshing = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(refreshing = false, error = e.message ?: "Couldn't load collections") }
            }
        }
    }

    fun toggle(id: Long) = _state.update {
        it.copy(expanded = if (id in it.expanded) it.expanded - id else it.expanded + id)
    }
}

@Composable
fun CollectionsScreen(
    onOpenCollection: (id: Long, title: String) -> Unit,
    onAdd: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val deps = LocalAppDependencies.current
    val vm = viewModel { CollectionsViewModel(deps.repository) }
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Collections") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Outlined.Add, contentDescription = "Add bookmark")
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing && state.loaded,
            onRefresh = vm::refresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            if (!state.loaded) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (state.error != null) {
                        TextButton(onClick = vm::refresh) { Text("${state.error}. Try again") }
                    } else {
                        CircularProgressIndicator()
                    }
                }
                return@PullToRefreshBox
            }
            val counts = state.counts!!
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    SystemRow(Icons.Outlined.Bookmarks, "All bookmarks", counts.all) {
                        onOpenCollection(SystemCollection.ALL, "All bookmarks")
                    }
                }
                item {
                    SystemRow(Icons.Outlined.Inbox, "Unsorted", counts.unsorted) {
                        onOpenCollection(SystemCollection.UNSORTED, "Unsorted")
                    }
                }
                item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
                item {
                    Text(
                        "My collections",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                items(state.visibleTree, key = { it.collection.id }) { node ->
                    CollectionRow(
                        node = node,
                        expanded = node.collection.id in state.expanded,
                        onToggle = { vm.toggle(node.collection.id) },
                        onClick = { onOpenCollection(node.collection.id, node.collection.title) },
                    )
                }
                item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
                item {
                    SystemRow(Icons.Outlined.Delete, "Trash", counts.trash) {
                        onOpenCollection(SystemCollection.TRASH, "Trash")
                    }
                }
                // Room so the last row clears the + button.
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }
}

@Composable
private fun SystemRow(icon: ImageVector, title: String, count: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = { Count(count) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun CollectionRow(
    node: CollectionNode,
    expanded: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
) {
    val tint = parseHexColor(node.collection.color) ?: MaterialTheme.colorScheme.onSurfaceVariant
    ListItem(
        headlineContent = { Text(node.collection.title) },
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width((node.depth * 24).dp))
                if (node.hasChildren) {
                    IconButton(onClick = onToggle, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (expanded) Icons.Outlined.ExpandMore else Icons.Outlined.ChevronRight,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                        )
                    }
                } else {
                    Spacer(Modifier.width(32.dp))
                }
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Folder, contentDescription = null, tint = tint)
                }
            }
        },
        trailingContent = { Count(node.collection.count) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun Count(count: Int) {
    Text(
        count.toString(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 2.dp),
    )
}
