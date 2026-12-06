@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.Highlight
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.Ref
import com.dinesh.raindrop.ui.common.relativeTime
import com.dinesh.raindrop.ui.components.CollectionPickerField
import com.dinesh.raindrop.ui.components.CoverImage
import com.dinesh.raindrop.ui.components.TagEditor
import com.dinesh.raindrop.ui.theme.HighlightColors
import com.dinesh.raindrop.ui.theme.MonoStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The fields the user can edit, kept apart from the saved bookmark so the screen knows what changed. */
data class BookmarkEdits(
    val title: String,
    val note: String,
    val tags: List<String>,
    val collectionId: Long,
) {
    companion object {
        fun of(r: Raindrop) = BookmarkEdits(r.title, r.note, r.tags, r.collection.id)
    }
}

data class DetailState(
    val saved: Raindrop? = null,
    val edits: BookmarkEdits? = null,
    val collections: List<Collection> = emptyList(),
    val saving: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val closed: Boolean = false,
) {
    val inTrash: Boolean get() = saved?.removed == true
    val dirty: Boolean get() = saved != null && edits != null && edits != BookmarkEdits.of(saved)
}

class BookmarkDetailViewModel(
    private val repository: RaindropRepository,
    private val id: Long,
) : ViewModel() {
    private val _state = MutableStateFlow(DetailState())
    val state: StateFlow<DetailState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val raindrop = repository.raindrop(id)
                val collections = repository.collections()
                _state.value = DetailState(raindrop, BookmarkEdits.of(raindrop), collections)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Couldn't load this bookmark") }
            }
        }
    }

    fun edit(transform: (BookmarkEdits) -> BookmarkEdits) =
        _state.update { s -> s.copy(edits = s.edits?.let(transform)) }

    fun save() {
        val s = _state.value
        val saved = s.saved ?: return
        val edits = s.edits ?: return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val updated = repository.update(
                    saved.copy(
                        title = edits.title.trim().ifEmpty { saved.domain },
                        note = edits.note,
                        tags = edits.tags,
                        collection = Ref(edits.collectionId),
                    ),
                )
                _state.update {
                    it.copy(
                        saved = updated,
                        edits = BookmarkEdits.of(updated),
                        saving = false,
                        message = "Saved",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, message = e.message ?: "Couldn't save") }
            }
        }
    }

    fun delete() {
        viewModelScope.launch {
            try {
                repository.delete(id)
                _state.update { it.copy(closed = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = e.message ?: "Couldn't delete") }
            }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

@Composable
fun BookmarkDetailScreen(id: Long, onBack: () -> Unit) {
    val deps = LocalAppDependencies.current
    val vm = viewModel(key = "detail-$id") { BookmarkDetailViewModel(deps.repository, id) }
    val state by vm.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(state.closed) { if (state.closed) onBack() }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    state.saved?.let { saved ->
                        IconButton(onClick = { uriHandler.openUri(saved.link) }) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open in browser")
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(
                                if (state.inTrash) Icons.Outlined.DeleteForever else Icons.Outlined.Delete,
                                contentDescription = if (state.inTrash) "Delete for good" else "Move to Trash",
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (state.dirty) {
                Box(Modifier.fillMaxWidth().padding(16.dp).imePadding()) {
                    Button(onClick = vm::save, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.saving) "Saving…" else "Save changes")
                    }
                }
            }
        },
    ) { padding ->
        val saved = state.saved
        val edits = state.edits
        if (saved == null || edits == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.error != null) Text(state.error!!) else CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CoverImage(
                url = saved.cover,
                type = saved.type,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    saved.link,
                    style = MonoStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${saved.type.label} · saved ${relativeTime(saved.created)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(onClick = { uriHandler.openUri(saved.link) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                Text("Open page", Modifier.padding(start = 8.dp))
            }
            if (saved.excerpt.isNotBlank()) {
                Text(saved.excerpt, style = MaterialTheme.typography.bodyMedium)
            }

            OutlinedTextField(
                value = edits.title,
                onValueChange = { v -> vm.edit { it.copy(title = v) } },
                label = { Text("Title") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = edits.note,
                onValueChange = { v -> vm.edit { it.copy(note = v) } },
                label = { Text("Note") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            TagEditor(tags = edits.tags, onTagsChange = { t -> vm.edit { it.copy(tags = t) } })
            CollectionPickerField(
                collections = state.collections,
                selectedId = edits.collectionId,
                onSelect = { c -> vm.edit { it.copy(collectionId = c) } },
            )

            if (saved.highlights.isNotEmpty()) {
                Text("Highlights", style = MaterialTheme.typography.titleMedium)
                saved.highlights.forEach { HighlightCard(it) }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (state.inTrash) "Delete for good?" else "Move to Trash?") },
            text = {
                Text(
                    if (state.inTrash) "This bookmark and its highlights will be gone, and it can't be undone."
                    else "You can restore it from Trash by moving it to a collection.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete() }) {
                    Text(if (state.inTrash) "Delete" else "Move to Trash")
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun HighlightCard(highlight: Highlight) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(HighlightColors.of(highlight.color)),
            )
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(highlight.text, style = MaterialTheme.typography.bodyMedium)
                if (highlight.note.isNotBlank()) {
                    Text(
                        highlight.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
