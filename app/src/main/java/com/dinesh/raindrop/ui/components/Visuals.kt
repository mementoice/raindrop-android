package com.dinesh.raindrop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.dinesh.raindrop.data.model.BookmarkType
import com.dinesh.raindrop.ui.theme.CollectionTint
import com.dinesh.raindrop.ui.theme.MetaStyle
import com.dinesh.raindrop.ui.theme.Newsreader
import java.util.Locale

val BookmarkType.icon: ImageVector
    get() = when (this) {
        BookmarkType.Link -> Icons.Outlined.Link
        BookmarkType.Article -> Icons.AutoMirrored.Outlined.Article
        BookmarkType.Image -> Icons.Outlined.Image
        BookmarkType.Video -> Icons.Outlined.Movie
        BookmarkType.Document -> Icons.Outlined.Description
        BookmarkType.Audio -> Icons.Outlined.Audiotrack
    }

/**
 * A bookmark's cover. Under the picture sits a typographic cover, the first letter of the site in
 * Newsreader on the collection's tint, which shows while the picture loads and when there is none,
 * so a row never flashes empty. A hairline keeps dark covers off dark surfaces.
 */
@Composable
fun Cover(
    url: String?,
    domain: String,
    tint: CollectionTint,
    shape: Shape,
    modifier: Modifier = Modifier,
    letterSize: TextUnit = 30.sp,
) {
    val container = tint.container
    val content = tint.content
    val hairline = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier
            .clip(shape)
            .background(container)
            .border(1.dp, hairline, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            domain.firstOrNull { it.isLetterOrDigit() }?.uppercase(Locale.getDefault()) ?: "·",
            style = TextStyle(fontFamily = Newsreader, fontSize = letterSize, lineHeight = letterSize),
            color = content,
        )
        if (!url.isNullOrBlank()) {
            val context = LocalContext.current
            // One request per url, so recomposing a row doesn't build a new request.
            val request = remember(url) {
                ImageRequest.Builder(context).data(url).crossfade(180).build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The small tinted badge with a folder that stands for a collection. Each tint has its own
 * Material Expressive shape, so a collection is known by its shape as well as its colour.
 */
@Composable
fun CollectionTile(
    tint: CollectionTint,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    icon: ImageVector = Icons.Outlined.Folder,
) {
    val shape = tint.badgeShape()
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(tint.container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint.content, modifier = Modifier.size(size * 0.5f))
    }
}

/** Machine text in mono capitals: domains, dates, counts. */
@Composable
fun MetaText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MetaStyle,
    maxLines: Int = 1,
) {
    Text(
        text.uppercase(Locale.getDefault()),
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** A read-only tag in a row: mono, on a quiet chip. */
@Composable
fun TagPill(tag: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(22.dp)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "#$tag",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(36.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        if (message != null) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        action?.invoke()
    }
}

@Composable
private fun CollectionTint.badgeShape(): Shape = when (this) {
    CollectionTint.Teal -> MaterialShapes.Cookie6Sided
    CollectionTint.Slate -> MaterialShapes.Clover4Leaf
    CollectionTint.Green -> MaterialShapes.Sunny
    CollectionTint.Plum -> MaterialShapes.Cookie4Sided
    CollectionTint.Ember -> MaterialShapes.SoftBurst
}.toShape()
