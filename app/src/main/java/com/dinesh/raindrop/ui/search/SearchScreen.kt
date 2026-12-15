@file:OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)

package com.dinesh.raindrop.ui.search

import com.dinesh.raindrop.ui.icons.Ph
import com.dinesh.raindrop.ui.common.pressHaptic
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.BookmarkType
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.data.model.Tag
import com.dinesh.raindrop.ui.common.BookmarkPager
import com.dinesh.raindrop.ui.common.PagedBookmarks
import com.dinesh.raindrop.ui.components.BookmarkList
import com.dinesh.raindrop.ui.components.EmptyState
import com.dinesh.raindrop.ui.components.FilterToggle
import com.dinesh.raindrop.ui.navigation.LocalFloatingBarClearance
import com.dinesh.raindrop.ui.components.MetaText
import com.dinesh.raindrop.ui.components.SearchResultRow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class SearchFilters(
    val text: String = "",
    val tags: Set<String> = emptySet(),
    val type: BookmarkType? = null,
    val collectionId: Long? = null,
) {
    val isEmpty: Boolean get() = text.isBlank() && tags.isEmpty() && type == null && collectionId == null

    fun toQuery() = RaindropQuery(
        collectionId = collectionId ?: SystemCollection.ALL,
        text = text.trim(),
        tags = tags.toList(),
        type = type,
    )
}

class SearchViewModel(private val repository: RaindropRepository) : ViewModel() {
    private val pager = BookmarkPager(viewModelScope, repository)
    val results: StateFlow<PagedBookmarks> = pager.state

    private val _filters = MutableStateFlow(SearchFilters())
    val filters: StateFlow<SearchFilters> = _filters.asStateFlow()

    private val _tags = MutableStateFlow<List<Tag>>(emptyList())
    val tags: StateFlow<List<Tag>> = _tags.asStateFlow()

    private val _collections = MutableStateFlow<List<Collection>>(emptyList())
    val collections: StateFlow<List<Collection>> = _collections.asStateFlow()

    /** Searches run this session, newest first. Kept in memory only. */
    private val _recent = MutableStateFlow<List<String>>(emptyList())
    val recent: StateFlow<List<String>> = _recent.asStateFlow()

    init {
        viewModelScope.launch {
            repository.cachedTags()?.let { if (_tags.value.isEmpty()) _tags.value = it }
            _tags.value = runCatching { repository.tags() }.getOrDefault(_tags.value)
        }
        viewModelScope.launch {
            repository.cachedCollections()?.let { if (_collections.value.isEmpty()) _collections.value = it }
            _collections.value = runCatching { repository.collections() }.getOrDefault(_collections.value)
        }
        viewModelScope.launch {
            // Wait for a pause in typing before asking; chip taps go through almost at once.
            _filters.debounce(250).distinctUntilChanged().collect { f ->
                if (!f.isEmpty) pager.load(f.toQuery())
            }
        }
        viewModelScope.launch {
            repository.changes.drop(1).collect {
                if (!_filters.value.isEmpty) pager.refresh()
                _tags.value = runCatching { repository.tags() }.getOrDefault(_tags.value)
                _collections.value = runCatching { repository.collections() }.getOrDefault(_collections.value)
            }
        }
    }

    fun setText(text: String) = _filters.update { it.copy(text = text) }
    fun setTag(tag: String?) = _filters.update { it.copy(tags = setOfNotNull(tag)) }
    fun setType(type: BookmarkType?) = _filters.update { it.copy(type = type) }
    fun setCollection(id: Long?) = _filters.update { it.copy(collectionId = id) }

    /** Keeps the current text among the recent searches, once the user has acted on it. */
    fun rememberText() {
        val text = _filters.value.text.trim()
        if (text.length < 2) return
        _recent.update { list -> (listOf(text) + list.filterNot { it.equals(text, ignoreCase = true) }).take(6) }
    }

    fun refresh() = pager.refresh()
    fun loadMore() = pager.loadMore()
}

@Composable
fun SearchScreen(onOpen: (Long) -> Unit, onBack: () -> Unit) {
    val deps = LocalAppDependencies.current
    val vm = viewModel { SearchViewModel(deps.repository) }
    val filters by vm.filters.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val titles = remember(collections) { collections.associate { it.id to it.title } }

    // Opening Search means typing: the field takes focus and the keyboard comes up on the same
    // tap. Only on arrival, though; coming back from a result leaves the keyboard down.
    val fieldFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focusedOnArrival by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!focusedOnArrival) {
            focusedOnArrival = true
            // One frame, so the field is laid out and attached before it asks for focus.
            withFrameNanos { }
            fieldFocus.requestFocus()
            keyboard?.show()
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // Search opens from the Collections top bar now, so it carries its own way back.
        Row(
            Modifier.padding(start = 4.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.pressHaptic()) {
                Icon(Ph.ArrowLeft, contentDescription = "Back")
            }
            SearchField(
                text = filters.text,
                onTextChange = vm::setText,
                onSearch = { vm.rememberText(); focus.clearFocus() },
                modifier = Modifier.weight(1f).focusRequester(fieldFocus),
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "type", contentType = "filter") {
                FilterDropdown(
                    label = filters.type?.label ?: "Type",
                    active = filters.type != null,
                    options = BookmarkType.entries.map { it.label },
                    selected = filters.type?.label,
                    onSelect = { label -> vm.setType(BookmarkType.entries.firstOrNull { it.label == label }) },
                )
            }
            item(key = "tag", contentType = "filter") {
                FilterDropdown(
                    label = filters.tags.firstOrNull()?.let { "#$it" } ?: "Tag",
                    active = filters.tags.isNotEmpty(),
                    options = tags.map { "#${it.name}" },
                    selected = filters.tags.firstOrNull()?.let { "#$it" },
                    onSelect = { label -> vm.setTag(label?.removePrefix("#")) },
                )
            }
            item(key = "collection", contentType = "filter") {
                FilterDropdown(
                    label = filters.collectionId?.let { titles[it] ?: SystemCollection.titleOf(it) } ?: "Collection",
                    active = filters.collectionId != null,
                    options = collections.map { it.title },
                    selected = filters.collectionId?.let { titles[it] },
                    onSelect = { title -> vm.setCollection(collections.firstOrNull { it.title == title }?.id) },
                )
            }
        }

        if (filters.isEmpty) {
            if (recent.isNotEmpty()) {
                MetaText("Recent", Modifier.padding(start = 20.dp, top = 4.dp, bottom = 8.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(recent, key = { it }, contentType = { "recent" }) { text ->
                        AssistChip(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                vm.setText(text)
                            },
                            label = { Text(text) },
                            leadingIcon = { Icon(Ph.ClockCounterClockwise, null, Modifier.size(16.dp)) },
                        )
                    }
                }
            }
            EmptyState(
                "Search your bookmarks",
                "Titles, notes, links and highlights. Or narrow by type, tag or collection.",
                icon = Ph.MagnifyingGlass,
            )
        } else {
            BookmarkList(
                state = results,
                onRefresh = vm::refresh,
                onLoadMore = vm::loadMore,
                // Results scroll on behind the floating bar and stop clear of it.
                contentPadding = PaddingValues(
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                        LocalFloatingBarClearance.current,
                ),
                header = {
                    if (results.loaded && results.items.isNotEmpty()) {
                        item(key = "count", contentType = "header") {
                            MetaText(
                                "${results.total} ${if (results.total == 1) "result" else "results"} · titles, notes, highlights",
                                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
                            )
                        }
                    }
                },
                empty = { EmptyState("Nothing matches", "Try fewer words, or clear a filter.", icon = Ph.MagnifyingGlassMinus) },
            ) { raindrop ->
                SearchResultRow(
                    raindrop = raindrop,
                    query = filters.text,
                    collectionTitle = titles[raindrop.collection.id] ?: SystemCollection.titleOf(raindrop.collection.id),
                    onClick = {
                        vm.rememberText()
                        onOpen(raindrop.id)
                    },
                )
            }
        }
    }
}

/** The search box: a pill on a raised tone, with the search icon and a clear button. */
@Composable
private fun SearchField(text: String, onTextChange: (String) -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface, fontSize = 16.sp)
    BasicTextField(
        value = text,
        onValueChange = onTextChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { field ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh)
                    .padding(start = 18.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ph.MagnifyingGlass, contentDescription = null, tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) {
                        Text("Search bookmarks", style = style.copy(color = colors.onSurfaceVariant))
                    }
                    field()
                }
                if (text.isNotEmpty()) {
                    IconButton(onClick = { onTextChange("") }, modifier = Modifier.pressHaptic()) {
                        Icon(Ph.XCircle, contentDescription = "Clear", tint = colors.onSurfaceVariant)
                    }
                } else {
                    Spacer(Modifier.width(14.dp))
                }
            }
        },
    )
}

/** A chip that opens a menu of options; picking the selected one again clears it. */
@Composable
private fun FilterDropdown(
    label: String,
    active: Boolean,
    options: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Box {
        FilterToggle(
            checked = active,
            onClick = { open = true },
            label = label,
            trailingIcon = Ph.CaretDown,
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (active) {
                DropdownMenuItem(
                    text = { Text("Any") },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(null); open = false
                    },
                )
            }
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    trailingIcon = if (option == selected) {
                        { Icon(Ph.Check, null) }
                    } else {
                        null
                    },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(if (option == selected) null else option)
                        open = false
                    },
                )
            }
        }
    }
}
