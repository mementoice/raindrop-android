package com.dinesh.raindrop.ui.collections

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.data.model.SystemCounts
import com.dinesh.raindrop.ui.common.metaTime
import com.dinesh.raindrop.ui.components.CollectionNode
import com.dinesh.raindrop.ui.components.CollectionTile
import com.dinesh.raindrop.ui.components.Cover
import com.dinesh.raindrop.ui.components.RefreshBox
import com.dinesh.raindrop.ui.components.MetaText
import com.dinesh.raindrop.ui.components.ScreenTopBar
import com.dinesh.raindrop.ui.components.rememberScrolledPastHeader
import com.dinesh.raindrop.ui.components.toTree
import com.dinesh.raindrop.ui.components.visible
import com.dinesh.raindrop.ui.navigation.LocalFloatingBarClearance
import com.dinesh.raindrop.ui.theme.CollectionTint
import com.dinesh.raindrop.ui.theme.CountStyle
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class CollectionsState(
    val tree: List<CollectionNode> = emptyList(),
    val expanded: Set<Long> = emptySet(),
    val counts: SystemCounts? = null,
    val syncedAt: Instant? = null,
    val refreshing: Boolean = false,
    val error: String? = null,
    val recent: List<Raindrop> = emptyList(),
) {
    val loaded: Boolean get() = counts != null
    val visibleTree: List<CollectionNode> get() = tree.visible(expanded)
    val topLevelCount: Int get() = tree.count { it.depth == 0 }
}

private const val RECENT = 10

class CollectionsViewModel(private val repository: RaindropRepository) : ViewModel() {
    private val _state = MutableStateFlow(CollectionsState())
    val state: StateFlow<CollectionsState> = _state.asStateFlow()
    private var expandedFromServer = false

    init {
        viewModelScope.launch {
            // The offline copy first, so the screen opens full; the network answer replaces it.
            val collections = repository.cachedCollections()
            val counts = repository.cachedSystemCounts()
            if (collections != null && counts != null && !_state.value.loaded) show(collections, counts, syncedAt = null)
            val recent = repository.cachedRaindrops(RaindropQuery(), page = 0)
            if (recent != null && _state.value.recent.isEmpty()) _state.update { it.copy(recent = recent.items.take(RECENT)) }
        }
        refresh()
        viewModelScope.launch { repository.changes.drop(1).collect { refresh() } }
    }

    fun refresh() {
        _state.update { it.copy(refreshing = true, error = null) }
        viewModelScope.launch {
            try {
                val (collections, counts) = coroutineScope {
                    val c = async { repository.collections() }
                    val n = async { repository.systemCounts() }
                    c.await() to n.await()
                }
                show(collections, counts, syncedAt = Instant.now())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(refreshing = false, error = e.message ?: "Couldn't load collections") }
            }
        }
        // The newest bookmarks, for the carousel. The same request as the first page of All
        // bookmarks, so it shares that page's offline copy. A failure here only hides the row.
        viewModelScope.launch {
            try {
                val page = repository.raindrops(RaindropQuery(), page = 0)
                _state.update { it.copy(recent = page.items.take(RECENT)) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private fun show(collections: List<Collection>, counts: SystemCounts, syncedAt: Instant?) {
        val tree = collections.toTree()
        _state.update { s ->
            // Start from Raindrop's own expanded flags, then keep whatever the user toggles here.
            val expanded = if (expandedFromServer) s.expanded
            else collections.filter { it.expanded }.map { it.id }.toSet()
            expandedFromServer = true
            s.copy(
                tree = tree,
                counts = counts,
                expanded = expanded,
                syncedAt = syncedAt ?: s.syncedAt,
                refreshing = s.refreshing && syncedAt == null,
            )
        }
    }

    fun toggle(id: Long) = _state.update {
        it.copy(expanded = if (id in it.expanded) it.expanded - id else it.expanded + id)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionsScreen(
    onOpenCollection: (id: Long, title: String) -> Unit,
    onOpenBookmark: (id: Long) -> Unit,
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val deps = LocalAppDependencies.current
    val vm = viewModel { CollectionsViewModel(deps.repository) }
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scrolled by listState.rememberScrolledPastHeader()
    val haptics = LocalHapticFeedback.current

    Scaffold(
        topBar = {
            ScreenTopBar(
                title = "Collections",
                scrolled = scrolled,
                actions = {
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Outlined.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
    ) { padding ->
        // Adding lives on the floating bar now, so this screen has no FAB of its own.
        RefreshBox(
            isRefreshing = state.refreshing && state.loaded,
            onRefresh = {
                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                vm.refresh()
            },
            modifier = Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                // Rows scroll on behind the floating bar and the gesture area, and stop clear of both.
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + LocalFloatingBarClearance.current),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header", contentType = "header") {
                    Header(state)
                }
                val counts = state.counts
                if (counts == null) {
                    if (state.error != null) {
                        item(key = "error", contentType = "status") {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        state.error ?: "Couldn't load collections",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = vm::refresh) { Text("Try again") }
                                        // A way back to sign-in, in case the token itself is the problem.
                                        TextButton(onClick = { deps.tokenStore.clear() }) { Text("Sign out") }
                                    }
                                }
                            }
                        }
                    }
                    return@LazyColumn
                }
                item(key = "system", contentType = "system") {
                    Row(
                        Modifier.padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SystemTile(
                            icon = Icons.Outlined.Layers,
                            label = "All",
                            count = counts.all,
                            title = "All bookmarks",
                            onClick = { onOpenCollection(SystemCollection.ALL, "All bookmarks") },
                            modifier = Modifier.weight(1f),
                        )
                        SystemTile(
                            icon = Icons.Outlined.Inbox,
                            label = "Inbox",
                            count = counts.unsorted,
                            title = "Unsorted",
                            onClick = { onOpenCollection(SystemCollection.UNSORTED, "Unsorted") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (state.recent.isNotEmpty()) {
                    item(key = "recent", contentType = "recent") {
                        RecentCarousel(state.recent, onOpen = onOpenBookmark)
                    }
                }
                item(key = "section", contentType = "section") {
                    MetaText(
                        "My collections · ${state.topLevelCount}",
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 6.dp),
                    )
                }
                items(
                    state.visibleTree,
                    key = { it.collection.id },
                    contentType = { "collection" },
                ) { node ->
                    val expanded = node.collection.id in state.expanded
                    CollectionRow(
                        node = node,
                        expanded = expanded,
                        onToggle = {
                            haptics.performHapticFeedback(
                                if (expanded) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                            )
                            vm.toggle(node.collection.id)
                        },
                        onClick = { onOpenCollection(node.collection.id, node.collection.title) },
                        modifier = Modifier.animateItem(),
                    )
                }
                item(key = "trash", contentType = "collection") {
                    TrashRow(counts.trash) { onOpenCollection(SystemCollection.TRASH, "Trash") }
                }
            }
        }
    }
}

@Composable
private fun Header(state: CollectionsState) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        val counts = state.counts
        MetaText(
            when {
                counts == null -> "Loading"
                state.syncedAt == null -> "${counts.all} links"
                else -> "${counts.all} links · synced ${metaTime(state.syncedAt.toString())}"
            },
        )
        Text(
            "Collections",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun SystemTile(
    icon: ImageVector,
    label: String,
    count: Int,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.large
    Column(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.weight(1f))
            MetaText(label)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(count.toString(), style = MaterialTheme.typography.displaySmall)
            Text(title, style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp))
        }
    }
}

@Composable
private fun CollectionRow(
    node: CollectionNode,
    expanded: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chevronTurn by animateFloatAsState(if (expanded) 90f else 0f, label = "chevron")
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(start = 20.dp + (node.depth * 20).dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CollectionTile(CollectionTint.forCollection(node.collection.id), size = if (node.depth == 0) 38.dp else 32.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                node.collection.title,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            node.collection.lastUpdate?.let { MetaText("Updated ${metaTime(it)}") }
        }
        Text(
            node.collection.count.toString(),
            style = CountStyle,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (node.hasChildren) {
            IconButton(onClick = onToggle) {
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(chevronTurn),
                )
            }
        } else {
            Spacer(Modifier.width(48.dp))
        }
    }
}

@Composable
private fun TrashRow(count: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 56.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("Trash", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(count.toString(), style = CountStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The newest bookmarks as a multi-browse carousel: one large cover, with the next ones shrinking
 * toward the edge. Covers lead, the way a podcast app leads with artwork.
 */
@Composable
private fun RecentCarousel(items: List<Raindrop>, onOpen: (Long) -> Unit) {
    Column(Modifier.padding(top = 24.dp)) {
        MetaText("Recently saved", modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp))
        val carousel = rememberCarouselState { items.size }
        HorizontalMultiBrowseCarousel(
            state = carousel,
            preferredItemWidth = 220.dp,
            itemSpacing = 8.dp,
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = Modifier.fillMaxWidth().height(196.dp),
        ) { index ->
            // The list can shrink when fresh data replaces the offline copy.
            val raindrop = items.getOrNull(index) ?: return@HorizontalMultiBrowseCarousel
            val shape = MaterialTheme.shapes.extraLarge
            Box(
                Modifier
                    .fillMaxSize()
                    .maskClip(shape)
                    .clickable { onOpen(raindrop.id) },
            ) {
                Cover(
                    url = raindrop.cover,
                    domain = raindrop.domain,
                    tint = CollectionTint.forCollection(raindrop.collection.id),
                    shape = shape,
                    letterSize = 56.sp,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))))
                        .padding(start = 14.dp, end = 14.dp, top = 28.dp, bottom = 12.dp),
                ) {
                    Text(
                        raindrop.title.ifBlank { raindrop.domain },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
