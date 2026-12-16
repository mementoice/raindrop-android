@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.bookmarks

import com.dinesh.raindrop.ui.common.pressHaptic
import com.dinesh.raindrop.ui.icons.Ph
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.ui.theme.CollectionTint
import com.dinesh.raindrop.ui.theme.CountStyle
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.derivedStateOf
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
import com.dinesh.raindrop.data.settings.CardSize
import com.dinesh.raindrop.ui.common.BookmarkPager
import com.dinesh.raindrop.ui.common.PagedBookmarks
import com.dinesh.raindrop.ui.components.BookmarkList
import com.dinesh.raindrop.ui.components.BookmarkRow
import com.dinesh.raindrop.ui.components.EmptyState
import com.dinesh.raindrop.ui.components.FilterToggle
import com.dinesh.raindrop.ui.components.MetaText
import com.dinesh.raindrop.ui.components.FrostedHeader
import com.dinesh.raindrop.ui.components.frostSource
import com.dinesh.raindrop.ui.components.rememberScreenFrost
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
    /** The type tab this list belongs to; null is All. */
    type: BookmarkType? = null,
    sort: SortOrder = SortOrder.Newest,
) : ViewModel() {
    private val pager = BookmarkPager(viewModelScope, repository)
    val bookmarks: StateFlow<PagedBookmarks> = pager.state

    private val _query = MutableStateFlow(
        RaindropQuery(collectionId = collectionId, tags = listOfNotNull(tag), type = type, sort = sort),
    )
    val query: StateFlow<RaindropQuery> = _query.asStateFlow()

    /** The collections nested directly inside this one, as on the web app. */
    private val _children = MutableStateFlow<List<Collection>>(emptyList())
    val children: StateFlow<List<Collection>> = _children.asStateFlow()

    init {
        pager.load(_query.value)
        // Only the All tab shows the nested folders, so only it looks them up.
        if (collectionId > 0 && type == null) {
            viewModelScope.launch {
                fun pick(all: List<Collection>) = all
                    .filter { it.parent?.id == collectionId && it.id != collectionId }
                    .distinctBy { it.id }
                    .sortedWith(compareBy<Collection> { it.sort }.thenBy { it.title.lowercase() })
                repository.cachedCollections()?.let { _children.value = pick(it) }
                try {
                    _children.value = pick(repository.collections())
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }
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

/** The type tabs inside a collection, in order: All, then one per bookmark type. */
private val TypeTabs: List<BookmarkType?> = listOf<BookmarkType?>(null) + BookmarkType.entries

@Composable
fun BookmarkListScreen(
    collectionId: Long,
    title: String,
    tag: String?,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onAdd: (collectionId: Long) -> Unit,
    onOpenCollection: (id: Long, title: String) -> Unit = { _, _ -> },
) {
    val deps = LocalAppDependencies.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var sortName by rememberSaveable { mutableStateOf(SortOrder.Newest.name) }
    val sort = SortOrder.valueOf(sortName)
    var sortMenu by remember { mutableStateOf(false) }
    var cardOptions by remember { mutableStateOf(false) }
    val appearance by deps.appearance.appearance.collectAsStateWithLifecycle()
    val cards = appearance.cards
    val isTrash = collectionId == SystemCollection.TRASH

    // All, Links, Articles, Videos... sit side by side: swipe sideways or tap a tab to move.
    val pager = rememberPagerState { TypeTabs.size }
    val listStates = TypeTabs.map { rememberLazyListState() }
    val scrolled by listStates[pager.currentPage].rememberScrolledPastHeader()
    // The All tab's list, read here too so its tab can show the total.
    val allVm = listViewModel(collectionId, tag, null, sort)
    val allState by allVm.bookmarks.collectAsStateWithLifecycle()

    // The tab the chips show as chosen, and the one tick per move between tabs, change together,
    // the moment the page under the finger passes halfway, not when the swipe settles. During a
    // swipe that is the pager's current page (the page nearest the middle). A tap jumps straight
    // to its tab: it ticks as the finger lands and shows its tab at once, and the pages it scrolls
    // past on the way stay quiet.
    var tappedPage by remember { mutableIntStateOf(-1) }
    val shownTab by remember { derivedStateOf { if (tappedPage >= 0) tappedPage else pager.currentPage } }
    LaunchedEffect(pager) {
        snapshotFlow { shownTab }.drop(1).collect {
            if (tappedPage < 0) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }
    // A tap's scroll is over once the pager stops, or once a finger takes the pager over.
    LaunchedEffect(pager) {
        snapshotFlow { pager.isScrollInProgress }.collect { scrolling -> if (!scrolling) tappedPage = -1 }
    }
    LaunchedEffect(pager) {
        pager.interactionSource.interactions.collect { if (it is DragInteraction.Start) tappedPage = -1 }
    }

    val frost = rememberScreenFrost()

    Scaffold(
        topBar = {
            // The bar and the type tabs share one sheet of frosted glass.
            FrostedHeader(frost, lifted = listStates[pager.currentPage].canScrollBackward) {
                ScreenTopBar(
                    title = title,
                    scrolled = scrolled,
                    onBack = onBack,
                    pinnedTitle = true,
                    actions = {
                        IconButton(onClick = { cardOptions = true }, modifier = Modifier.pressHaptic()) {
                            Icon(Ph.Cards, contentDescription = "Card options")
                        }
                        IconButton(onClick = { sortMenu = true }, modifier = Modifier.pressHaptic()) {
                            Icon(Ph.SortAscending, contentDescription = "Sort")
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            listOf(
                                SortOrder.Newest to "Newest first",
                                SortOrder.Oldest to "Oldest first",
                                SortOrder.Title to "By title",
                            ).forEach { (option, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    trailingIcon = {
                                        if (sort == option) Icon(Ph.Check, contentDescription = "Selected")
                                    },
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        sortName = option.name
                                        sortMenu = false
                                    },
                                )
                            }
                        }
                    },
                )
                TypeTabsRow(
                    selected = shownTab,
                    allTotal = allState.total.takeIf { allState.loaded },
                    onSelect = { index ->
                        if (index != shownTab) tappedPage = index
                        scope.launch { pager.animateScrollToPage(index) }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!isTrash) {
                // A medium FAB cut as a nine-sided cookie, one of the Expressive shapes.
                MediumFloatingActionButton(
                    onClick = { onAdd(if (collectionId > 0) collectionId else SystemCollection.UNSORTED) },
                    shape = MaterialShapes.Cookie9Sided.toShape(),
                    modifier = Modifier.pressHaptic(HapticFeedbackType.Confirm),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Ph.Plus, contentDescription = "Add bookmark", modifier = Modifier.size(28.dp))
                }
            }
        },
    ) { padding ->
        HorizontalPager(
            state = pager,
            // Full height: each page's rows scroll on up behind the frosted header.
            modifier = Modifier.fillMaxSize().frostSource(frost),
            key = { TypeTabs[it]?.name ?: "all" },
        ) { page ->
            val type = TypeTabs[page]
            val vm = if (type == null) allVm else listViewModel(collectionId, tag, type, sort)
            LaunchedEffect(vm, sort) { vm.setSort(sort) }
            val state by vm.bookmarks.collectAsStateWithLifecycle()
            val children by vm.children.collectAsStateWithLifecycle()
            BookmarkList(
                state = state,
                onRefresh = vm::refresh,
                onLoadMore = vm::loadMore,
                listState = listStates[page],
                columns = if (cards.size == CardSize.Grid) 2 else 1,
                // Edge to edge: rows run on behind the gesture area and stop clear of the FAB.
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + 112.dp,
                ),
                refreshIndicatorPadding = padding.calculateTopPadding(),
                header = {
                    item(key = "count", contentType = "header") {
                        val noun = type?.plural?.lowercase() ?: "links"
                        MetaText(
                            if (state.loaded) "${state.total} $noun" else " ",
                            Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
                        )
                    }
                    if (type == null && children.isNotEmpty()) {
                        item(key = "children", contentType = "children") {
                            NestedCollections(children, onOpen = onOpenCollection)
                        }
                    }
                },
                empty = {
                    when {
                        isTrash && type == null -> EmptyState("Trash is empty", icon = Ph.Trash)
                        type != null -> EmptyState("No ${type.plural.lowercase()} here")
                        else -> EmptyState(
                            "Nothing saved here yet",
                            "Save a link with the + button, or share it to this app from your browser.",
                            icon = Ph.BookmarkSimple,
                        )
                    }
                },
            ) { raindrop ->
                BookmarkRow(raindrop, onClick = { onOpen(raindrop.id) }, style = cards)
            }
        }
    }

    if (cardOptions) {
        CardOptionsSheet(style = cards, onChange = deps.appearance::setCards, onDismiss = { cardOptions = false })
    }
}

/** One list per type tab, kept for as long as this collection stays open. */
@Composable
private fun listViewModel(collectionId: Long, tag: String?, type: BookmarkType?, sort: SortOrder): BookmarkListViewModel {
    val deps = LocalAppDependencies.current
    return viewModel(key = "list-$collectionId-$tag-${type?.name ?: "all"}") {
        BookmarkListViewModel(deps.repository, collectionId, tag, type, sort)
    }
}

/** The collections inside this one, as a row of folders above its bookmarks, like the web app. */
@Composable
private fun NestedCollections(children: List<Collection>, onOpen: (Long, String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(children, key = { it.id }) { child ->
            val tint = CollectionTint.forCollection(child.id)
            Surface(
                onClick = { onOpen(child.id, child.title) },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    Modifier.padding(start = 10.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Ph.FolderSimpleFill, contentDescription = null, tint = tint.content, modifier = Modifier.size(18.dp))
                    Text(child.title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    Text(child.count.toString(), style = CountStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * All, then one chip per bookmark type, pinned under the top bar. The selected chip follows the
 * pages as they are swiped; tapping the selected type again goes back to All.
 */
@Composable
private fun TypeTabsRow(selected: Int, allTotal: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val rowState = rememberLazyListState()
    // Keep the selected chip in view when a swipe moves to a tab that is off the edge.
    LaunchedEffect(selected) {
        val info = rowState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == selected }
        val fullyVisible = item != null &&
            item.offset >= info.viewportStartOffset &&
            item.offset + item.size <= info.viewportEndOffset
        if (!fullyVisible) rowState.animateScrollToItem((selected - 1).coerceAtLeast(0))
    }
    LazyRow(
        state = rowState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(TypeTabs, key = { _, type -> type?.name ?: "all" }) { index, type ->
            FilterToggle(
                checked = selected == index,
                onClick = { onSelect(if (selected == index && index != 0) 0 else index) },
                // The tick comes as the finger lands, the same moment the chip lights up.
                modifier = Modifier.pressHaptic(HapticFeedbackType.SegmentTick),
                label = when {
                    type != null -> type.plural
                    allTotal != null -> "All $allTotal"
                    else -> "All"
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
