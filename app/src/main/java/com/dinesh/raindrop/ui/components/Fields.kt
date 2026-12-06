@file:OptIn(ExperimentalLayoutApi::class)

package com.dinesh.raindrop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.ui.theme.CollectionTint

/** A dashed outline, for chips that add something rather than show it. */
fun Modifier.dashedBorder(color: Color, radius: Dp = 8.dp): Modifier = drawBehind {
    val stroke = 1.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

/**
 * An outlined frame with its label sitting on the border, like an outlined text field, for
 * content a text field can't hold (chips, a collection). [labelBackground] must match what the
 * frame sits on, so the border line stops behind the label.
 */
@Composable
fun FieldFrame(
    label: String,
    labelBackground: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) { content() }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 16.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 10.dp)
                .background(labelBackground)
                .padding(horizontal = 4.dp),
        )
    }
}

/**
 * Tags as removable chips followed by an "Add tag" field; a comma or Done adds what was typed.
 * Tags are stored without the leading #. With [labelBackground] set it draws as an outlined field
 * (the add sheet); without, as a bare row of chips (the detail screen).
 */
@Composable
fun TagEditor(
    tags: List<String>,
    onTagsChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    labelBackground: Color? = null,
    suggestions: List<String> = emptyList(),
) {
    val haptics = LocalHapticFeedback.current
    var input by rememberSaveable { mutableStateOf("") }
    fun commit(raw: String) {
        val new = raw.split(',')
            .map { it.trim().removePrefix("#").trim() }
            .filter { it.isNotEmpty() && tags.none { t -> t.equals(it, ignoreCase = true) } }
            .distinctBy { it.lowercase() }
        if (new.isNotEmpty()) {
            haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
            onTagsChange(tags + new)
        }
        input = ""
    }
    val framed = labelBackground != null
    val chips = @Composable {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            tags.forEach { tag ->
                TagChip(tag, filled = framed, onRemove = {
                    haptics.performHapticFeedback(HapticFeedbackType.ToggleOff)
                    onTagsChange(tags - tag)
                })
            }
            TagInput(
                value = input,
                onValueChange = { value -> if (value.endsWith(',')) commit(value) else input = value },
                onDone = { commit(input) },
                dashed = !framed,
            )
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (labelBackground != null) FieldFrame("Tags", labelBackground) { chips() } else chips()
        val fresh = suggestions.filter { s -> tags.none { it.equals(s, ignoreCase = true) } }
        if (fresh.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetaText("Suggested")
                fresh.take(3).forEach { suggestion ->
                    AddChip(suggestion) {
                        haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
                        onTagsChange(tags + suggestion)
                    }
                }
            }
        }
    }
}

@Composable
private fun TagChip(tag: String, filled: Boolean, onRemove: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .height(if (filled) 28.dp else 32.dp)
            .clip(shape)
            .then(
                if (filled) Modifier.background(colors.secondaryContainer)
                else Modifier.border(1.dp, colors.outlineVariant, shape),
            )
            .clickable(onClickLabel = "Remove $tag", onClick = onRemove)
            .padding(start = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            tag,
            style = MaterialTheme.typography.labelMedium,
            color = if (filled) colors.onSecondaryContainer else colors.onSurfaceVariant,
        )
        Icon(
            Icons.Outlined.Close,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
    }
}

/** A dashed chip with a +, which adds its label when tapped. */
@Composable
fun AddChip(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .height(32.dp)
            .clip(MaterialTheme.shapes.small)
            .dashedBorder(MaterialTheme.colorScheme.outlineVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TagInput(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit, dashed: Boolean) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelMedium.copy(color = colors.onSurface, fontSize = 13.sp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.widthIn(min = 72.dp),
        decorationBox = { field ->
            Row(
                Modifier
                    .height(32.dp)
                    .then(if (dashed) Modifier.dashedBorder(colors.outlineVariant).padding(horizontal = 10.dp) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (dashed) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
                }
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text("Add tag", style = style.copy(color = colors.onSurfaceVariant))
                    }
                    field()
                }
            }
        },
    )
}

/** "Parent / Child" for a collection, or the system collection's own name. */
fun collectionPath(collections: List<Collection>, id: Long): String {
    SystemCollection.titleOf(id)?.let { return it }
    val byId = collections.associateBy { it.id }
    val names = generateSequence(byId[id]) { c -> c.parent?.let { byId[it.id] } }
        .take(4)
        .map { it.title }
        .toList()
        .asReversed()
    return names.joinToString(" / ").ifEmpty { "Unsorted" }
}

/**
 * The chosen collection with its tint; tapping it opens a picker with the whole tree.
 * With [labelBackground] set it draws as an outlined field (the add sheet); without, as a plain
 * row (the detail screen).
 */
@Composable
fun CollectionPickerField(
    collections: List<Collection>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
    labelBackground: Color? = null,
) {
    var open by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val path = remember(collections, selectedId) { collectionPath(collections, selectedId) }
    val tint = CollectionTint.forCollection(selectedId)
    val isUnsorted = selectedId == SystemCollection.UNSORTED

    @Composable
    fun Selected(tileSize: Dp, trailing: @Composable () -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (isUnsorted) {
                CollectionTile(tint, size = tileSize, icon = Icons.Outlined.Inbox)
            } else {
                CollectionTile(tint, size = tileSize)
            }
            Text(
                path,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            trailing()
        }
    }

    if (labelBackground != null) {
        FieldFrame("Collection", labelBackground, modifier, onClick = { open = true }) {
            Selected(24.dp) {
                Icon(Icons.Outlined.UnfoldMore, contentDescription = "Change collection", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else {
        Box(modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open = true }.padding(vertical = 4.dp)) {
            Selected(26.dp) {
                Icon(Icons.Outlined.ChevronRight, contentDescription = "Change collection", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (open) {
        val tree = remember(collections) { collections.toTree() }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Move to collection") },
            text = {
                LazyColumn {
                    item(key = "unsorted") {
                        PickerRow("Unsorted", SystemCollection.UNSORTED, depth = 0, selected = isUnsorted) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(SystemCollection.UNSORTED); open = false
                        }
                    }
                    items(tree, key = { it.collection.id }, contentType = { "collection" }) { node ->
                        PickerRow(node.collection.title, node.collection.id, node.depth, selected = node.collection.id == selectedId) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(node.collection.id); open = false
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PickerRow(title: String, id: Long, depth: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(start = (depth * 18).dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (id == SystemCollection.UNSORTED) {
            CollectionTile(CollectionTint.forCollection(id), size = 28.dp, icon = Icons.Outlined.Inbox)
        } else {
            CollectionTile(CollectionTint.forCollection(id), size = 28.dp)
        }
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
        } else {
            Spacer(Modifier.width(24.dp))
        }
    }
}
