@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.tags

import com.dinesh.raindrop.ui.icons.Ph
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.dinesh.raindrop.ui.theme.CollectionTint
import kotlin.math.absoluteValue
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.SolidColor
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
    // Filtered once per change of the list or the words, not on every recomposition.
    val shown = remember(state.tags, filter) {
        val words = filter.trim().removePrefix("#")
        if (words.isEmpty()) state.tags else state.tags.filter { it.name.contains(words, ignoreCase = true) }
    }
    val gridState = rememberLazyGridState()
    val scrolled by remember(gridState) { derivedStateOf { gridState.firstVisibleItemIndex > 0 } }
    val haptics = LocalHapticFeedback.current

    val frost = rememberScreenFrost()

    Scaffold(
        topBar = { FrostedHeader(frost, lifted = gridState.canScrollBackward) { ScreenTopBar(title = "Tags", scrolled = scrolled, pinnedTitle = true) } },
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
            // Every tag is a tile on one even grid: its count in a Material shape, its name
            // centred under it, so nothing hangs off to one side of the screen.
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + LocalFloatingBarClearance.current,
                ),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header", contentType = "header", span = { GridItemSpan(maxLineSpan) }) {
                    // The same title, count line and pill field as Collections, at the same insets.
                    Column(Modifier.padding(bottom = 10.dp)) {
                        MetaText(
                            if (state.loaded) "${state.tags.size} tags" else "Loading",
                            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 14.dp),
                        )
                        FilterField(filter, onChange = { filter = it })
                    }
                }
                when {
                    !state.loaded -> item(key = "loading", contentType = "status", span = { GridItemSpan(maxLineSpan) }) {
                        Loading(Modifier.fillMaxWidth().padding(top = 48.dp))
                    }
                    state.error != null -> item(key = "error", contentType = "status", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState("Couldn't load tags", state.error)
                    }
                    shown.isEmpty() -> item(key = "empty", contentType = "status", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            if (state.tags.isEmpty()) "No tags yet" else "No tag matches \"$filter\"",
                            icon = Ph.Tag,
                        )
                    }
                }
                items(shown, key = { it.name }, contentType = { "tag" }) { tag ->
                    TagTile(tag, onClick = { onOpenTag(tag.name) }, modifier = Modifier.animateItem())
                }
            }
        }
    }
}

/**
 * One tag: its count inside a Material Expressive shape in one of the collection tints, and the
 * name centred under it. A tag keeps its shape and tint: both come from its name. The shape turns
 * a little and squeezes while it is pressed, on the theme's spring.
 */
@Composable
private fun TagTile(tag: Tag, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val seed = tag.name.lowercase().hashCode().absoluteValue
    val tint = CollectionTint.entries[seed % CollectionTint.entries.size]
    val shape = TagShapes[(seed / CollectionTint.entries.size) % TagShapes.size].toShape()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spring, label = "tag-press")
    val turn by animateFloatAsState(if (pressed) 18f else 0f, spring, label = "tag-turn")
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick)
            .padding(top = 12.dp, bottom = 10.dp, start = 6.dp, end = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(68.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    rotationZ = turn
                }
                .clip(shape)
                .background(tint.container),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tag.count.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tint.content,
                maxLines = 1,
                // Upright while the shape turns under it.
                modifier = Modifier.graphicsLayer { rotationZ = -turn },
            )
        }
        Text(
            "#${tag.name}",
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

private val TagShapes = listOf(
    MaterialShapes.Cookie6Sided,
    MaterialShapes.Clover4Leaf,
    MaterialShapes.Sunny,
    MaterialShapes.Cookie4Sided,
    MaterialShapes.SoftBurst,
    MaterialShapes.Cookie9Sided,
    MaterialShapes.Flower,
    MaterialShapes.Pentagon,
    MaterialShapes.Gem,
    MaterialShapes.Clover8Leaf,
    MaterialShapes.Puffy,
    MaterialShapes.Cookie12Sided,
)

/** A filled pill to type in, the same size and fill as the search bar on Collections. */
@Composable
private fun FilterField(value: String, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val text = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = text.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { field ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh)
                    .padding(start = 18.dp, end = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Ph.FunnelSimple, contentDescription = null, tint = colors.onSurfaceVariant)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text("Filter tags", style = text, color = colors.onSurfaceVariant)
                    field()
                }
            }
        },
    )
}
