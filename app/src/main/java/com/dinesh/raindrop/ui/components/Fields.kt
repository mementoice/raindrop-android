@file:OptIn(ExperimentalLayoutApi::class)

package com.dinesh.raindrop.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.SystemCollection

/**
 * Tags as removable chips, with a field that adds a tag on Done or on a comma.
 * Tags are stored without the leading #.
 */
@Composable
fun TagEditor(
    tags: List<String>,
    onTagsChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var input by rememberSaveable { mutableStateOf("") }
    fun commit(raw: String) {
        val new = raw.split(',')
            .map { it.trim().removePrefix("#").trim() }
            .filter { it.isNotEmpty() && tags.none { t -> t.equals(it, ignoreCase = true) } }
            .distinctBy { it.lowercase() }
        if (new.isNotEmpty()) onTagsChange(tags + new)
        input = ""
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = { value ->
                if (value.endsWith(',')) {
                    commit(value)
                } else {
                    input = value
                }
            },
            label = { Text("Tags") },
            placeholder = { Text("Add a tag") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit(input) }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tags.forEach { tag ->
                    InputChip(
                        selected = false,
                        onClick = { onTagsChange(tags - tag) },
                        label = { Text("#$tag") },
                        trailingIcon = {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove $tag", Modifier.size(16.dp))
                        },
                    )
                }
            }
        }
    }
}

/** A read-only field showing the chosen collection; tapping it opens a picker with the whole tree. */
@Composable
fun CollectionPickerField(
    collections: List<Collection>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val tree = remember(collections) { collections.toTree() }
    val selectedTitle = SystemCollection.titleOf(selectedId)
        ?: collections.firstOrNull { it.id == selectedId }?.title
        ?: "Unsorted"

    Column(modifier) {
        Text(
            "Collection",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ListItem(
            headlineContent = { Text(selectedTitle) },
            leadingContent = {
                Icon(if (selectedId == SystemCollection.UNSORTED) Icons.Outlined.Inbox else Icons.Outlined.Folder, null)
            },
            trailingContent = { Icon(Icons.Outlined.UnfoldMore, contentDescription = "Change collection") },
            modifier = Modifier.clickable { open = true },
        )
    }

    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Move to collection") },
            text = {
                LazyColumn {
                    item {
                        PickerRow("Unsorted", depth = 0, selected = selectedId == SystemCollection.UNSORTED) {
                            onSelect(SystemCollection.UNSORTED); open = false
                        }
                    }
                    items(tree, key = { it.collection.id }) { node ->
                        PickerRow(node.collection.title, node.depth, selected = node.collection.id == selectedId) {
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
private fun PickerRow(title: String, depth: Int, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        leadingContent = {
            Row {
                Spacer(Modifier.width((depth * 16).dp))
                RadioButton(selected = selected, onClick = null)
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
