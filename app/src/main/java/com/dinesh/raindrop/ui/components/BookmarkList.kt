@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.dinesh.raindrop.ui.components

import com.dinesh.raindrop.ui.icons.Ph
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.settings.CardSize
import com.dinesh.raindrop.data.settings.CardStyle
import com.dinesh.raindrop.ui.common.PagedBookmarks
import com.dinesh.raindrop.ui.common.metaTime
import com.dinesh.raindrop.ui.motion.sharedCover
import com.dinesh.raindrop.ui.theme.CollectionTint
import com.dinesh.raindrop.ui.theme.LocalRaindropExtras

private const val ROW = "bookmark"
private const val GRID_ROW = "bookmark-pair"
private const val STATUS = "status"

/**
 * A pull-to-refresh list of bookmarks that asks for the next page as the user nears the end.
 * Screens put their own header above the rows and pick the row style.
 */
@Composable
fun BookmarkList(
    state: PagedBookmarks,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    /** Keeps the pull-to-refresh indicator below a header that the rows scroll under. */
    refreshIndicatorPadding: Dp = 0.dp,
    /** Rows laid side by side; 2 for the two-column grid. */
    columns: Int = 1,
    header: LazyListScope.() -> Unit = {},
    empty: @Composable () -> Unit = {
        EmptyState("No bookmarks here yet", icon = Ph.BookmarkSimple)
    },
    row: @Composable (Raindrop) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 6
        }
    }
    LaunchedEffect(nearEnd, state.items.size) {
        if (nearEnd && state.items.isNotEmpty()) onLoadMore()
    }

    RefreshBox(
        isRefreshing = state.isRefreshing && state.loaded,
        onRefresh = {
            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            onRefresh()
        },
        modifier = modifier.fillMaxSize(),
        indicatorTopPadding = refreshIndicatorPadding,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            header()
            when {
                !state.loaded -> items(6, key = { "skeleton-$it" }, contentType = { "skeleton" }) {
                    SkeletonRow()
                }
                state.items.isEmpty() && state.error == null -> item(key = "empty", contentType = STATUS) { empty() }
                columns <= 1 -> items(state.items, key = { it.id }, contentType = { ROW }) { raindrop ->
                    row(raindrop)
                }
                else -> items(
                    state.items.chunked(columns),
                    key = { pair -> "row-${pair.first().id}" },
                    contentType = { GRID_ROW },
                ) { pair ->
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        pair.forEach { raindrop -> Box(Modifier.weight(1f)) { row(raindrop) } }
                        repeat(columns - pair.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if (state.isLoadingMore) {
                item(key = "more", contentType = STATUS) {
                    Loading(Modifier.fillMaxWidth().padding(12.dp), size = 36.dp)
                }
            }
            if (state.error != null) {
                item(key = "error", contentType = STATUS) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(state.error, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = if (state.items.isEmpty()) onRefresh else onLoadMore) {
                            Text("Try again")
                        }
                    }
                }
            }
        }
    }
}

/**
 * A bookmark in a collection's list, drawn at the size and with the parts chosen in the card
 * options: compact (one line and a small cover), comfortable (text beside a square cover) or large
 * (a wide cover above the text).
 */
@Composable
fun BookmarkRow(
    raindrop: Raindrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: CardStyle = CardStyle(),
    showDivider: Boolean = true,
) {
    when (style.size) {
        CardSize.Large -> LargeCard(raindrop, onClick, style, modifier)
        CardSize.Grid -> GridCard(raindrop, onClick, style, modifier)
        else -> Column(modifier) {
            val compact = style.size == CardSize.Compact
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .padding(horizontal = 20.dp, vertical = if (compact) 10.dp else 14.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 14.dp),
                verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top,
            ) {
                if (compact && style.cover) RowCover(raindrop, 44.dp, 10.dp, 18.sp)
                CardText(raindrop, style, compact, Modifier.weight(1f))
                if (!compact && style.cover) RowCover(raindrop, 78.dp, 14.dp, 30.sp)
            }
            if (showDivider) {
                HorizontalDivider(
                    Modifier.padding(horizontal = 20.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
        }
    }
}

@Composable
private fun RowCover(raindrop: Raindrop, size: Dp, corner: Dp, letterSize: TextUnit) {
    Cover(
        url = raindrop.cover,
        domain = raindrop.domain,
        tint = CollectionTint.forCollection(raindrop.collection.id),
        shape = RoundedCornerShape(corner),
        letterSize = letterSize,
        modifier = Modifier.sharedCover(raindrop.id, corner).size(size),
    )
}

/** The wide card: the cover across the top, then the text. */
@Composable
private fun LargeCard(raindrop: Raindrop, onClick: () -> Unit, style: CardStyle, modifier: Modifier) {
    Column(
        modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick),
    ) {
        if (style.cover) {
            Cover(
                url = raindrop.cover,
                domain = raindrop.domain,
                tint = CollectionTint.forCollection(raindrop.collection.id),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                letterSize = 44.sp,
                modifier = Modifier.sharedCover(raindrop.id, 18.dp).fillMaxWidth().aspectRatio(16f / 9f),
            )
        }
        CardText(raindrop, style, compact = false, Modifier.padding(horizontal = 16.dp, vertical = 14.dp), large = true)
    }
}

/**
 * One of two cards side by side: the cover on top, then the text. Each part keeps its space even
 * when a bookmark has nothing to put there, so the two cards in a row stay the same height.
 */
@Composable
private fun GridCard(raindrop: Raindrop, onClick: () -> Unit, style: CardStyle, modifier: Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick),
    ) {
        if (style.cover) {
            Cover(
                url = raindrop.cover,
                domain = raindrop.domain,
                tint = CollectionTint.forCollection(raindrop.collection.id),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                letterSize = 32.sp,
                modifier = Modifier.sharedCover(raindrop.id, 18.dp).fillMaxWidth().aspectRatio(16f / 10f),
            )
        }
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (style.meta) {
                MetaText(if (raindrop.important) "★ ${raindrop.domain}" else raindrop.domain)
            }
            if (style.title || !style.cover) {
                Text(
                    raindrop.title.ifBlank { raindrop.domain },
                    style = MaterialTheme.typography.titleSmall,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (style.excerpt) {
                Text(
                    raindrop.excerpt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (style.tags) {
                Box(Modifier.height(24.dp), contentAlignment = Alignment.CenterStart) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        maxLines = 1,
                    ) {
                        raindrop.tags.forEach { TagPill(it) }
                    }
                }
            }
        }
    }
}

/** The text side of a card: whichever of site and date, title, excerpt and tags are switched on. */
@Composable
private fun CardText(
    raindrop: Raindrop,
    style: CardStyle,
    compact: Boolean,
    modifier: Modifier,
    large: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp)) {
        if (style.meta) {
            MetaText(
                buildString {
                    if (raindrop.important) append("★ ")
                    append(raindrop.domain)
                    append(" · ")
                    append(metaTime(raindrop.created))
                },
            )
        }
        // With the title switched off, the link's own address still says what the bookmark is
        // when nothing else would.
        val title = when {
            style.title -> raindrop.title
            !style.meta && !style.excerpt && !style.cover -> raindrop.domain
            else -> null
        }
        if (title != null) {
            Text(
                title,
                style = when {
                    compact -> MaterialTheme.typography.titleSmall
                    large -> MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp)
                    else -> MaterialTheme.typography.titleMedium
                },
                maxLines = if (compact) 1 else if (large) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (style.excerpt && raindrop.excerpt.isNotBlank()) {
            Text(
                raindrop.excerpt,
                style = if (large) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (compact) 1 else if (large) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (style.tags && raindrop.tags.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = if (compact) 1.dp else 3.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                maxLines = 1,
            ) {
                raindrop.tags.forEach { TagPill(it) }
            }
        }
    }
}

/** The compact search result: small cover, title with the match marked, site and collection. */
@Composable
fun SearchResultRow(
    raindrop: Raindrop,
    query: String,
    collectionTitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val marker = LocalRaindropExtras.current.marker
    val title = remember(raindrop.title, query, marker) { markMatches(raindrop.title, query, marker) }
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(
                url = raindrop.cover,
                domain = raindrop.domain,
                tint = CollectionTint.forCollection(raindrop.collection.id),
                shape = RoundedCornerShape(12.dp),
                letterSize = 20.sp,
                modifier = Modifier.sharedCover(raindrop.id, 12.dp).size(50.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    // Named outright: the search page sits on no Surface to hand it down.
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                MetaText(listOfNotNull(raindrop.domain, collectionTitle).joinToString(" · "))
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Puts the marker behind every case-insensitive match of [query] in [text]. */
fun markMatches(text: String, query: String, marker: androidx.compose.ui.graphics.Color): AnnotatedString {
    val needle = query.trim()
    if (needle.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        var start = 0
        while (true) {
            val at = text.indexOf(needle, start, ignoreCase = true)
            if (at < 0) break
            append(text, start, at)
            withStyle(SpanStyle(background = marker)) { append(text, at, at + needle.length) }
            start = at + needle.length
        }
        append(text, start, text.length)
    }
}

/** A quiet stand-in row while the first page loads, so the screen keeps its shape. */
@Composable
private fun SkeletonRow() {
    val block = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth(0.35f).height(10.dp).clip(MaterialTheme.shapes.extraSmall).background(block))
            Box(Modifier.fillMaxWidth(0.85f).height(14.dp).clip(MaterialTheme.shapes.extraSmall).background(block))
            Box(Modifier.fillMaxWidth(0.7f).height(10.dp).clip(MaterialTheme.shapes.extraSmall).background(block))
        }
        Spacer(Modifier.size(78.dp).clip(MaterialTheme.shapes.medium).background(block))
    }
}
