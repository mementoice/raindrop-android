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
import com.dinesh.raindrop.data.settings.CardSize
import com.dinesh.raindrop.ui.common.BookmarkPager
import com.dinesh.raindrop.ui.common.PagedBookmarks
import com.dinesh.raindrop.ui.components.BookmarkList
import com.dinesh.raindrop.ui.components.BookmarkRow
import com.dinesh.raindrop.ui.components.EmptyState
import com.dinesh.raindrop.ui.components.FilterToggle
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

    /** The collections nested directly inside this one, as on the web app. */
    private val _children = MutableStateFlow<List<Collection>>(emptyList())
    val children: StateFlow<List<Collection>> = _children.asStateFlow()

    init {
        pager.load(_query.value)
        if (collectionId > 0) {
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
    onOpenCollection: (id: Long, title: String) -> Unit = { _, _ -> },
) {
    val deps = LocalAppDependencies.current
    val vm = viewModel(key = "list-$collectionId-$tag") { BookmarkListViewModel(deps.repository, collectionId, tag) }
    val state by vm.bookmarks.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val children by vm.children.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scrolled by listState.rememberScrolledPastHeader()
    val haptics = LocalHapticFeedback.current
    var sortMenu by remember { mutableStateOf(false) }
    var cardOptions by remember { mutableStateOf(false) }
    val appearance by deps.appearance.appearance.collectAsStateWithLifecycle()
    val cards = appearance.cards
    val isTrash = collectionId == SystemCollection.TRASH

    Scaffold(
        topBar = {
            ScreenTopBar(
                title = title,
                scrolled = scrolled,
                onBack = onBack,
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
                        ).forEach { (sort, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                trailingIcon = {
                                    if (query.sort == sort) Icon(Ph.Check, contentDescription = "Selected")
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
        BookmarkList(
            state = state,
            onRefresh = vm::refresh,
            onLoadMore = vm::loadMore,
            listState = listState,
            columns = if (cards.size == CardSize.Grid) 2 else 1,
            // Edge to edge: rows run on behind the gesture area and stop clear of the FAB.
            contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 112.dp),
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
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
                if (children.isNotEmpty()) {
                    item(key = "children", contentType = "children") {
                        NestedCollections(children, onOpen = onOpenCollection)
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
                    isTrash -> EmptyState("Trash is empty", icon = Ph.Trash)
                    query.type != null -> EmptyState("No ${query.type!!.plural.lowercase()} here")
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

    if (cardOptions) {
        CardOptionsSheet(style = cards, onChange = deps.appearance::setCards, onDismiss = { cardOptions = false })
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

/** All, then one chip per bookmark type. Picking the selected type again goes back to All. */
@Composable
private fun TypeChips(selected: BookmarkType?, total: Int?, onSelect: (BookmarkType?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            FilterToggle(
                checked = selected == null,
                onClick = { onSelect(null) },
                label = if (total != null) "All $total" else "All",
            )
        }
        items(BookmarkType.entries, key = { it.name }) { type ->
            FilterToggle(
                checked = selected == type,
                onClick = { onSelect(if (selected == type) null else type) },
                label = type.plural,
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
