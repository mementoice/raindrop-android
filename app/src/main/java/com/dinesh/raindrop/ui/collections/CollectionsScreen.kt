package com.dinesh.raindrop.ui.collections

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import com.dinesh.raindrop.ui.icons.Ph
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.settings.DarkMode
import com.dinesh.raindrop.ui.theme.LocalRaindropExtras
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.CollectionGroup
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
import com.dinesh.raindrop.ui.components.FrostedHeader
import com.dinesh.raindrop.ui.components.frostSource
import com.dinesh.raindrop.ui.components.rememberScreenFrost
import com.dinesh.raindrop.ui.components.ScreenTopBar
import com.dinesh.raindrop.ui.components.rememberScrolledPastHeader
import com.dinesh.raindrop.ui.components.CollectionSection
import com.dinesh.raindrop.ui.components.toSections
import com.dinesh.raindrop.ui.components.CollectionBranch
import com.dinesh.raindrop.ui.components.toBranches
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
    /** The web app's sidebar groups, each a tree of collections. */
    val sections: List<CollectionSection> = emptyList(),
    val expanded: Set<Long> = emptySet(),
    /** Groups folded away by tapping their title, by position. */
    val collapsedSections: Set<Int> = emptySet(),
    val counts: SystemCounts? = null,
    val syncedAt: Instant? = null,
    val refreshing: Boolean = false,
    val error: String? = null,
    val recent: List<Raindrop> = emptyList(),
) {
    val loaded: Boolean get() = counts != null
}

private const val RECENT = 10

class CollectionsViewModel(private val repository: RaindropRepository) : ViewModel() {
    private val _state = MutableStateFlow(CollectionsState())
    val state: StateFlow<CollectionsState> = _state.asStateFlow()
    private var expandedFromServer = false
    private var collapsedFromServer = false
    private var groups: List<CollectionGroup> = emptyList()

    init {
        viewModelScope.launch {
            // The offline copy first, so the screen opens full; the network answer replaces it.
            repository.cachedUser()?.let { if (groups.isEmpty()) groups = it.groups }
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
                    // The sidebar groups come with the account; without them the tree is one group.
                    val g = async {
                        try {
                            repository.currentUser().groups
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            groups
                        }
                    }
                    groups = g.await()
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
        val sections = collections.toSections(groups)
        _state.update { s ->
            // Start from Raindrop's own expanded flags, then keep whatever the user toggles here.
            val expanded = if (expandedFromServer) s.expanded
            else collections.filter { it.expanded }.map { it.id }.toSet()
            expandedFromServer = true
            val collapsed = if (collapsedFromServer || groups.isEmpty()) s.collapsedSections
            else sections.indices.filter { sections[it].hiddenOnWeb }.toSet().also { collapsedFromServer = true }
            s.copy(
                sections = sections,
                collapsedSections = collapsed,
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

    fun toggleSection(index: Int) = _state.update {
        it.copy(collapsedSections = if (index in it.collapsedSections) it.collapsedSections - index else it.collapsedSections + index)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionsScreen(
    onOpenCollection: (id: Long, title: String) -> Unit,
    onOpenBookmark: (id: Long) -> Unit,
    onSearch: () -> Unit,
) {
    val deps = LocalAppDependencies.current
    val vm = viewModel { CollectionsViewModel(deps.repository) }
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scrolled by listState.rememberScrolledPastHeader()
    val haptics = LocalHapticFeedback.current
    val frost = rememberScreenFrost()

    Scaffold(
        topBar = {
            FrostedHeader(frost, lifted = listState.canScrollBackward) {
                ScreenTopBar(
                    title = "Collections",
                    scrolled = scrolled,
                    pinnedTitle = true,
                    actions = {
                        IconButton(onClick = onSearch) {
                            Icon(Ph.MagnifyingGlass, contentDescription = "Search")
                        }
                        // Settings is a tab now; its old place flips between light and dark.
                        val dark = LocalRaindropExtras.current.dark
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                deps.appearance.setMode(if (dark) DarkMode.Light else DarkMode.Dark)
                            },
                        ) {
                            Icon(
                                if (dark) Ph.Sun else Ph.Moon,
                                contentDescription = if (dark) "Switch to light mode" else "Switch to dark mode",
                            )
                        }
                    },
                )
            }
        },
    ) { padding ->
        // Adding lives on the floating bar now, so this screen has no FAB of its own.
        RefreshBox(
            isRefreshing = state.refreshing && state.loaded,
            onRefresh = {
                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                vm.refresh()
            },
            // Full height, under the frosted header too: the rows scroll on up behind it.
            modifier = Modifier.fillMaxSize().frostSource(frost),
            indicatorTopPadding = padding.calculateTopPadding(),
        ) {
            LazyColumn(
                state = listState,
                // Rows start below the header and scroll on behind it, the floating bar and the
                // gesture area, and stop clear of all of them.
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + LocalFloatingBarClearance.current,
                ),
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
                            icon = Ph.Stack,
                            label = "All",
                            count = counts.all,
                            title = "All bookmarks",
                            onClick = { onOpenCollection(SystemCollection.ALL, "All bookmarks") },
                            modifier = Modifier.weight(1f),
                        )
                        SystemTile(
                            icon = Ph.Tray,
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
                state.sections.forEachIndexed { index, section ->
                    val open = index !in state.collapsedSections
                    // No item placement animation anywhere in this list: a folding branch shrinks
                    // inside its own item, so everything below follows it frame by frame instead
                    // of sliding up early on a spring of its own.
                    item(key = "section-$index", contentType = "section") {
                        SectionHeader(
                            title = section.title,
                            count = section.topLevelCount,
                            open = open,
                            onToggle = {
                                haptics.performHapticFeedback(
                                    if (open) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                                )
                                vm.toggleSection(index)
                            },
                        )
                    }
                    // One item per top-level folder, its whole subtree inside it. Folding the group
                    // shrinks every one of them at once, on the same spring.
                    val branches = section.nodes.toBranches()
                    branches.forEachIndexed { position, branch ->
                        val last = position == branches.lastIndex
                        item(key = branch.node.collection.id, contentType = "branch") {
                            Fold(visible = open) {
                                // Open, the group's box runs on down around all of its folders:
                                // each folder draws the box's two sides, the last one its bottom.
                                Branch(
                                    branch = branch,
                                    expanded = state.expanded,
                                    onToggle = { node, expanded ->
                                        haptics.performHapticFeedback(
                                            if (expanded) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                                        )
                                        vm.toggle(node.collection.id)
                                    },
                                    onOpen = { node -> onOpenCollection(node.collection.id, node.collection.title) },
                                    modifier = Modifier
                                        .padding(horizontal = 20.dp)
                                        .groupBoxSides(MaterialTheme.colorScheme.outlineVariant, bottom = last)
                                        // Rows and their press ripple stay inside the lines.
                                        .padding(horizontal = 1.dp)
                                        .padding(
                                            // A small, even gap under the title line and above the box's bottom.
                                            top = if (position == 0) HeaderToRows else 0.dp,
                                            bottom = if (last) HeaderToRows else 0.dp,
                                        ),
                                )
                            }
                        }
                    }
                }
                if (state.sections.isEmpty()) {
                    item(key = "no-collections", contentType = "status") {
                        MetaText(
                            "No collections yet",
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 6.dp),
                        )
                    }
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
    // The page title sits in the bar above, level with Search and Settings; this is the line under it.
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        val counts = state.counts
        MetaText(
            when {
                counts == null -> "Loading"
                state.syncedAt == null -> "${counts.all} links"
                else -> "${counts.all} links · synced ${metaTime(state.syncedAt.toString())}"
            },
        )
    }
}

/** A short count card: icon, name and count on one line. */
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
    Row(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(count.toString(), style = MaterialTheme.typography.titleLarge)
    }
}

/** Space above each main folder's box, the same whether the group above it is open or folded. */
private val GroupGap = 16.dp

/** Space between a main folder's box and its first folder. */
private val HeaderToRows = 4.dp

/**
 * The left and right lines of a group's box, and its bottom line on the group's last folder, at
 * the same weight as the title's box so they read as one square frame.
 */
private fun Modifier.groupBoxSides(color: Color, bottom: Boolean): Modifier = drawBehind {
    val line = 1.dp.toPx()
    drawRect(color, topLeft = Offset.Zero, size = Size(line, size.height))
    drawRect(color, topLeft = Offset(size.width - line, 0f), size = Size(line, size.height))
    if (bottom) drawRect(color, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
}

/**
 * A group's title, like the web sidebar's: tap it to fold the group away. It sits in a square box,
 * outlined on all four sides, inset like the rows under it, with the same padding all round. When
 * the group is open the box carries on down around its folders, and this box's bottom line becomes
 * the rule under the title.
 */
@Composable
private fun SectionHeader(title: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (open) 90f else 0f, label = "section-caret")
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = GroupGap)
            .border(1.dp, colors.outlineVariant, RectangleShape)
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(count.toString(), style = CountStyle, color = colors.onSurfaceVariant)
        Icon(
            Ph.CaretRight,
            contentDescription = if (open) "Fold $title" else "Unfold $title",
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp).rotate(turn),
        )
    }
}

/**
 * Shows or hides content by shrinking the space it takes while it fades, so the rows below close
 * up exactly as fast as it goes, and it is gone by the time they arrive. Clipped, so nothing
 * draws over the rows below on the way out. Critically damped: no bounce at the end.
 */
@Composable
private fun Fold(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(FoldSize, expandFrom = Alignment.Top, clip = true) + fadeIn(FoldFadeIn),
        exit = shrinkVertically(FoldSize, shrinkTowards = Alignment.Top, clip = true) + fadeOut(FoldFadeOut),
    ) {
        content()
    }
}

private val FoldSize = spring(dampingRatio = 1f, stiffness = 700f, visibilityThreshold = IntSize.VisibilityThreshold)
private val FoldFadeIn = spring<Float>(dampingRatio = 1f, stiffness = 500f)
// Out a little faster than the space closes, so the rows have faded before the row below reaches them.
private val FoldFadeOut = spring<Float>(dampingRatio = 1f, stiffness = 1400f)

/** A folder and, under it, the folders nested in it, which fold away with it. */
@Composable
private fun Branch(
    branch: CollectionBranch,
    expanded: Set<Long>,
    onToggle: (CollectionNode, expanded: Boolean) -> Unit,
    onOpen: (CollectionNode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val node = branch.node
    val open = node.collection.id in expanded
    Column(modifier) {
        CollectionRow(
            node = node,
            expanded = open,
            onToggle = { onToggle(node, open) },
            onClick = { onOpen(node) },
        )
        if (branch.children.isNotEmpty()) {
            Fold(visible = open) {
                Column {
                    branch.children.forEach { child ->
                        key(child.node.collection.id) {
                            Branch(child, expanded, onToggle, onOpen)
                        }
                    }
                }
            }
        }
    }
}

/**
 * One collection in the tree, laid out like the web app's sidebar: a guide line for each level
 * above it, then the expand caret, the collection's own icon, its title and its count.
 */
@Composable
private fun CollectionRow(
    node: CollectionNode,
    expanded: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val caretTurn by animateFloatAsState(if (expanded) 90f else 0f, label = "caret")
    val guide = MaterialTheme.colorScheme.outlineVariant
    val topLevel = node.depth == 0
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = if (topLevel) 60.dp else 52.dp)
            // Inside the group's box: the count lines up with the title box's padding.
            .padding(start = 4.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // One indent per level, each with a hairline that ties children to their parent.
        repeat(node.depth) {
            Box(Modifier.width(IndentStep).height(52.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(1.dp).fillMaxHeight().background(guide))
            }
        }
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            if (node.hasChildren) {
                IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Ph.CaretRight,
                        contentDescription = if (expanded) "Collapse ${node.collection.title}" else "Expand ${node.collection.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp).rotate(caretTurn),
                    )
                }
            }
        }
        CollectionIcon(node.collection, open = node.hasChildren && expanded, size = if (topLevel) 34.dp else 26.dp)
        Text(
            node.collection.title,
            // Top-level folders read as headings; nested ones stay compact under them.
            style = if (topLevel) {
                MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 12.dp, end = 8.dp),
        )
        Text(
            node.collection.count.toString(),
            style = CountStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val IndentStep = 18.dp

/**
 * The collection's own icon, as set on the web (its cover), or a folder in the collection's tint
 * when it has none.
 */
@Composable
private fun CollectionIcon(collection: Collection, open: Boolean, size: Dp) {
    val tint = CollectionTint.forCollection(collection.id)
    val url = collection.cover.firstOrNull { it.isNotBlank() }
    Box(
        Modifier
            .size(size)
            .clip(MaterialTheme.shapes.small)
            .background(tint.container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (open) Ph.FolderOpenFill else Ph.FolderSimpleFill,
            contentDescription = null,
            tint = tint.content,
            modifier = Modifier.size(size * 0.58f),
        )
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.matchParentSize().padding(size * 0.12f),
            )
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
            Icon(Ph.Trash, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
    // No extra room underneath: the first main folder keeps the same gap above it as every other.
    Column(Modifier.padding(top = 24.dp)) {
        MetaText("Recently saved", modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp))
        val carousel = rememberCarouselState { items.size }
        HorizontalMultiBrowseCarousel(
            state = carousel,
            preferredItemWidth = 220.dp,
            itemSpacing = 8.dp,
            // The margin sits outside the carousel, so cards stop 20dp short of both screen edges
            // while they scroll, in line with the tiles and folders above and below them.
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(98.dp),
        ) { index ->
            // The list can shrink when fresh data replaces the offline copy.
            val raindrop = items.getOrNull(index) ?: return@HorizontalMultiBrowseCarousel
            val shape = MaterialTheme.shapes.large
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
                    letterSize = 34.sp,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))))
                        .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 9.dp),
                ) {
                    Text(
                        raindrop.title.ifBlank { raindrop.domain },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
