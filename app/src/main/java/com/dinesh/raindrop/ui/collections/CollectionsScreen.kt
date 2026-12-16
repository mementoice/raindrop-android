package com.dinesh.raindrop.ui.collections

import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import com.dinesh.raindrop.ui.common.pressHaptic
import java.text.NumberFormat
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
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
    // Each group's folders split into top-level branches once per change, not on every frame
    // the list recomposes. Each group travels with its own branches, so the list never pairs
    // a newer set of groups with older branches.
    val groups = remember(state.sections) { state.sections.map { it to it.nodes.toBranches() } }
    val openCollection: (id: Long, title: String) -> Unit = { id, title ->
        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
        onOpenCollection(id, title)
    }

    Scaffold(
        topBar = {
            FrostedHeader(frost, lifted = listState.canScrollBackward) {
                ScreenTopBar(
                    title = "Collections",
                    scrolled = scrolled,
                    pinnedTitle = true,
                    actions = {
                        // Search has its own bar on the page now; the light and dark switch stays here.
                        val dark = LocalRaindropExtras.current.dark
                        IconButton(
                            onClick = { deps.appearance.setMode(if (dark) DarkMode.Light else DarkMode.Dark) },
                            // The tick comes as the finger lands, not after it lifts.
                            modifier = Modifier.pressHaptic(HapticFeedbackType.SegmentTick),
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
        // Adding lives on the floating bar, so this screen has no FAB of its own.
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
                item(key = "search", contentType = "search") {
                    SearchBar(onSearch)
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
                item(key = "shelf", contentType = "shelf") {
                    Shelf(counts, openCollection)
                }
                if (state.recent.isNotEmpty()) {
                    item(key = "recent", contentType = "recent") {
                        RecentStrip(
                            items = state.recent,
                            onOpen = onOpenBookmark,
                            onSeeAll = { openCollection(SystemCollection.ALL, "All bookmarks") },
                        )
                    }
                }
                if (state.sections.isNotEmpty()) {
                    item(key = "folders-label", contentType = "label") {
                        SectionLabel("Folders", Modifier.padding(top = 28.dp, bottom = 2.dp))
                    }
                }
                groups.forEachIndexed { index, (section, branches) ->
                    val open = index !in state.collapsedSections
                    // No item placement animation anywhere in this list: a folding branch shrinks
                    // inside its own item, so everything below follows it frame by frame instead
                    // of sliding up early on a spring of its own.
                    item(key = "section-$index", contentType = "section") {
                        GroupHeader(
                            number = index + 1,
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
                    // shrinks every one of them at once, on the same spring. The group's card is
                    // drawn in pieces: the header is its top, each folder a slice, the foot its end.
                    branches.forEachIndexed { position, branch ->
                        item(key = branch.node.collection.id, contentType = "branch") {
                            Fold(visible = open) {
                                Branch(
                                    branch = branch,
                                    expanded = state.expanded,
                                    onToggle = { node, expanded ->
                                        haptics.performHapticFeedback(
                                            if (expanded) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                                        )
                                        vm.toggle(node.collection.id)
                                    },
                                    onOpen = { node -> openCollection(node.collection.id, node.collection.title) },
                                    modifier = Modifier
                                        .groupSlice()
                                        // A hairline between top-level folders, from where their names start.
                                        .then(if (position > 0) Modifier.topRule(RowRuleInset) else Modifier),
                                )
                            }
                        }
                    }
                    item(key = "section-foot-$index", contentType = "section-foot") {
                        GroupFoot()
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
                item(key = "colophon", contentType = "status") {
                    Colophon(state)
                }
            }
        }
    }
}

private val Count: NumberFormat get() = NumberFormat.getIntegerInstance()

private fun Int.grouped(): String = Count.format(this)

/** The line under the title: how much there is, and how fresh this copy of it is. */
@Composable
private fun Header(state: CollectionsState) {
    val counts = state.counts
    val folders = remember(state.sections) { state.sections.sumOf { it.nodes.size } }
    MetaText(
        when {
            counts == null -> "Loading"
            state.syncedAt == null -> "${counts.all.grouped()} links · $folders folders"
            else -> "${counts.all.grouped()} links · $folders folders · synced ${metaTime(state.syncedAt.toString())}"
        },
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
    )
}

/** Looks like a search field, opens Search, where the real field already has the keyboard up. */
@Composable
private fun SearchBar(onSearch: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(50.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh)
            .pressHaptic()
            .clickable(onClickLabel = "Search", onClick = onSearch)
            .padding(start = 18.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Ph.MagnifyingGlass, contentDescription = null, tint = colors.onSurfaceVariant)
        Text(
            "Search bookmarks",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        MetaText("Titles · notes · tags")
    }
}

/**
 * The three places every bookmark can be, side by side: All, Unsorted and Trash, each with its
 * count set large. All gets the most room and the accent.
 */
@Composable
private fun Shelf(counts: SystemCounts, onOpen: (id: Long, title: String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ShelfTile(
            icon = Ph.Stack,
            title = "All bookmarks",
            count = counts.all,
            container = colors.primaryContainer,
            content = colors.onPrimaryContainer,
            onClick = { onOpen(SystemCollection.ALL, "All bookmarks") },
            modifier = Modifier.weight(1.35f),
        )
        ShelfTile(
            icon = Ph.Tray,
            title = "Unsorted",
            count = counts.unsorted,
            container = colors.surfaceContainerLow,
            content = colors.onSurface,
            onClick = { onOpen(SystemCollection.UNSORTED, "Unsorted") },
            // Something waiting to be filed gets a dot, the way an inbox would show it.
            flag = counts.unsorted > 0,
            modifier = Modifier.weight(1f),
        )
        ShelfTile(
            icon = Ph.Trash,
            title = "Trash",
            count = counts.trash,
            container = colors.surfaceContainerLow,
            content = colors.onSurface,
            onClick = { onOpen(SystemCollection.TRASH, "Trash") },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ShelfTile(
    icon: ImageVector,
    title: String,
    count: Int,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    flag: Boolean = false,
) {
    val shape = MaterialTheme.shapes.large
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxHeight()
            .clip(shape)
            .background(container)
            .clickable(onClickLabel = "Open $title", onClick = onClick)
            .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = content.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
            Spacer(Modifier.weight(1f))
            if (flag) Box(Modifier.size(7.dp).clip(CircleShape).background(colors.primary))
        }
        Spacer(Modifier.height(18.dp))
        Text(
            count.grouped(),
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 23.sp, lineHeight = 26.sp),
            color = content,
            maxLines = 1,
        )
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = content.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A small label over a part of the page, in the machine type, with an optional action at the end. */
@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp).heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetaText(text, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

/**
 * The newest bookmarks as a carousel of small cards: the cover, then the title and where it is
 * from, so each one can be recognised without opening it. It moves the way the first carousel
 * did, as a multi-browse carousel: the cards near the edges shrink as they leave, and the one
 * coming in grows to full size.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecentStrip(items: List<Raindrop>, onOpen: (Long) -> Unit, onSeeAll: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val carousel = rememberCarouselState { items.size }
    // Cover, two lines of title and the meta line, so a larger font size still fits.
    val height = with(LocalDensity.current) { RecentCoverHeight + 18.dp + 36.sp.toDp() + 14.sp.toDp() }
    Column(Modifier.padding(top = 22.dp)) {
        SectionLabel("Recently saved") {
            TextButton(onClick = onSeeAll) { Text("See all", style = MaterialTheme.typography.labelMedium) }
        }
        HorizontalMultiBrowseCarousel(
            state = carousel,
            preferredItemWidth = RecentWidth,
            itemSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(height),
        ) { index ->
            val raindrop = items.getOrNull(index) ?: return@HorizontalMultiBrowseCarousel
            RecentCard(
                raindrop,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onOpen(raindrop.id)
                },
            )
        }
    }
}

/** One card of the carousel. The carousel's mask trims it as it shrinks toward the edges. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarouselItemScope.RecentCard(raindrop: Raindrop, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier
            .fillMaxSize()
            .maskClip(RectangleShape)
            .clickable(onClick = onClick),
    ) {
        Cover(
            url = raindrop.cover,
            domain = raindrop.domain,
            tint = CollectionTint.forCollection(raindrop.collection.id),
            shape = RectangleShape,
            border = false,
            letterSize = 28.sp,
            modifier = Modifier
                .fillMaxWidth()
                .height(RecentCoverHeight)
                // Rounded on the part of the cover that shows, at whatever width the card is.
                .maskClip(shape)
                .maskBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape),
        )
        // The words follow the card's visible left edge and fade as it narrows, so a shrunken card
        // shows its cover and not a cut-off line of text.
        Column(
            Modifier.graphicsLayer {
                val info = carouselItemDrawInfo
                translationX = info.maskRect.left
                val range = info.maxSize - info.minSize
                alpha = if (range <= 0f) 1f else ((info.size - info.minSize) / range).coerceIn(0f, 1f)
            },
        ) {
            Text(
                raindrop.title.ifBlank { raindrop.domain },
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp, lineHeight = 18.sp),
                color = MaterialTheme.colorScheme.onSurface,
                // Two lines always, so cards with short titles keep the strip's edge level.
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp),
            )
            MetaText(
                listOf(raindrop.domain, metaTime(raindrop.created)).filter { it.isNotBlank() }.joinToString(" · "),
                modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 4.dp),
            )
        }
    }
}

private val RecentWidth = 164.dp

/** The cover at 16:10 on a full-size card. */
private val RecentCoverHeight = 102.dp

/** How far in from the screen edge each group's card sits. */
private val CardInset = 16.dp

/** The rounding of a group's card at its top and bottom. */
private val CardCorner = 24.dp

/** Where a top-level folder's name starts inside the card: caret slot, icon, gap. */
private val RowRuleInset = 4.dp + 36.dp + 34.dp + 12.dp

/** A middle slice of a group's card: inset like the rest of it and filled the same. */
@Composable
private fun Modifier.groupSlice(): Modifier =
    padding(horizontal = CardInset).background(MaterialTheme.colorScheme.surfaceContainerLow)

/** A hairline along the top edge, starting [start] in. */
@Composable
private fun Modifier.topRule(start: Dp): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    return drawBehind {
        val line = 1.dp.toPx()
        drawRect(color, topLeft = Offset(start.toPx(), 0f), size = Size(size.width - start.toPx(), line))
    }
}

/**
 * A group's title, like the web sidebar's, as the top of its card: a chapter number, the name and
 * how many folders it holds. Tap it to fold the group away; the card closes up to just this line.
 */
@Composable
private fun GroupHeader(number: Int, title: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (open) 90f else 0f, label = "section-caret")
    val rule by animateFloatAsState(if (open) 1f else 0f, label = "section-rule")
    val colors = MaterialTheme.colorScheme
    val ruleColor = colors.outlineVariant
    val shape = RoundedCornerShape(topStart = CardCorner, topEnd = CardCorner)
    Row(
        Modifier
            .padding(start = CardInset, end = CardInset, top = GroupGap)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerLow)
            // The rule under the title shows only while the group's folders are out.
            .drawBehind {
                val line = 1.dp.toPx()
                val inset = 18.dp.toPx()
                drawRect(
                    ruleColor.copy(alpha = ruleColor.alpha * rule),
                    topLeft = Offset(inset, size.height - line),
                    size = Size(size.width - 2 * inset, line),
                )
            }
            .clickable(onClick = onToggle)
            .padding(start = 18.dp, end = 18.dp, top = 15.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            number.toString().padStart(2, '0'),
            style = CountStyle,
            color = colors.primary,
        )
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            count.toString(),
            style = CountStyle,
            color = colors.onSurfaceVariant,
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.surfaceContainerHighest)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        Icon(
            Ph.CaretRight,
            contentDescription = if (open) "Fold $title" else "Unfold $title",
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp).rotate(turn),
        )
    }
}

/** The rounded bottom of a group's card, under its last folder, or under the title when folded. */
@Composable
private fun GroupFoot() {
    Box(
        Modifier
            .padding(horizontal = CardInset)
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(bottomStart = CardCorner, bottomEnd = CardCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    )
}

/** The end of the page: a quiet line, the way a printed index ends. */
@Composable
private fun Colophon(state: CollectionsState) {
    val counts = state.counts ?: return
    val groups = state.sections.size
    MetaText(
        "${counts.all.grouped()} links in $groups ${if (groups == 1) "group" else "groups"}",
        modifier = Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 8.dp).wrapContentWidth(Alignment.CenterHorizontally),
    )
}

/** Space above each group's card, the same whether the group above it is open or folded. */
private val GroupGap = 12.dp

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

