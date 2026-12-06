@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.dinesh.raindrop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.ui.common.PagedBookmarks
import com.dinesh.raindrop.ui.common.metaTime
import com.dinesh.raindrop.ui.motion.sharedCover
import com.dinesh.raindrop.ui.theme.CollectionTint
import com.dinesh.raindrop.ui.theme.LocalRaindropExtras

private const val ROW = "bookmark"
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
    header: LazyListScope.() -> Unit = {},
    empty: @Composable () -> Unit = {
        EmptyState("No bookmarks here yet", icon = Icons.Outlined.BookmarkBorder)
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

    PullToRefreshBox(
        isRefreshing = state.isRefreshing && state.loaded,
        onRefresh = {
            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            onRefresh()
        },
        modifier = modifier.fillMaxSize(),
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
                else -> items(state.items, key = { it.id }, contentType = { ROW }) { raindrop ->
                    row(raindrop)
                }
            }
            if (state.isLoadingMore) {
                item(key = "more", contentType = STATUS) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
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

/** The list row: site and date, title, a two-line excerpt and tags, with the cover on the right. */
@Composable
fun BookmarkRow(
    raindrop: Raindrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
) {
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                MetaText(
                    buildString {
                        if (raindrop.important) append("★ ")
                        append(raindrop.domain)
                        append(" · ")
                        append(metaTime(raindrop.created))
                    },
                )
                Text(
                    raindrop.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (raindrop.excerpt.isNotBlank()) {
                    Text(
                        raindrop.excerpt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (raindrop.tags.isNotEmpty()) {
                    FlowRow(
                        Modifier.padding(top = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        maxLines = 1,
                    ) {
                        raindrop.tags.forEach { TagPill(it) }
                    }
                }
            }
            Cover(
                url = raindrop.cover,
                domain = raindrop.domain,
                tint = CollectionTint.forCollection(raindrop.collection.id),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.sharedCover(raindrop.id, 14.dp).size(78.dp),
            )
        }
        if (showDivider) {
            HorizontalDivider(
                Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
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
