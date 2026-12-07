@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.bookmarks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.dinesh.raindrop.data.settings.CardSize
import com.dinesh.raindrop.data.settings.CardStyle
import com.dinesh.raindrop.ui.common.toggle
import com.dinesh.raindrop.ui.components.MetaText

/**
 * How bookmarks look in a collection's list: the card size, and which parts each card shows.
 * Changes apply at once, to every collection, and are kept for next time.
 */
@Composable
fun CardOptionsSheet(style: CardStyle, onChange: (CardStyle) -> Unit, onDismiss: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val background = MaterialTheme.colorScheme.surfaceContainerLow
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = background,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
        ) {
            Text(
                "Card options",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            )

            MetaText("CARD SIZE", Modifier.padding(start = 24.dp, top = 8.dp))
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                CardSize.entries.forEachIndexed { index, size ->
                    SegmentedButton(
                        selected = style.size == size,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onChange(style.copy(size = size))
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, CardSize.entries.size),
                        // Four choices fit across a phone only without the tick.
                        icon = {},
                    ) { Text(size.label, maxLines = 1) }
                }
            }

            MetaText("SHOW ON EACH CARD", Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp))
            // A card needs a title or a cover, so the last of the two can't be switched off.
            Toggle("Title", style.title, enabled = style.cover || !style.title, background) {
                onChange(style.copy(title = it))
            }
            Toggle("Description", style.excerpt, enabled = true, background) { onChange(style.copy(excerpt = it)) }
            Toggle("Cover image", style.cover, enabled = style.title || !style.cover, background) {
                onChange(style.copy(cover = it))
            }
            Toggle("Site and date", style.meta, enabled = true, background) { onChange(style.copy(meta = it)) }
            Toggle("Tags", style.tags, enabled = true, background) { onChange(style.copy(tags = it)) }
        }
    }
}

@Composable
private fun Toggle(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    background: androidx.compose.ui.graphics.Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val change = { on: Boolean ->
        haptics.toggle(on)
        onCheckedChange(on)
    }
    ListItem(
        headlineContent = { Text(label) },
        trailingContent = { Switch(checked = checked, onCheckedChange = change, enabled = enabled) },
        colors = ListItemDefaults.colors(containerColor = background),
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .clickable(enabled = enabled) { change(!checked) },
    )
}
