@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.detail

import com.dinesh.raindrop.ui.components.FrostedHeader
import com.dinesh.raindrop.ui.components.frostSource
import com.dinesh.raindrop.ui.components.rememberScreenFrost
import com.dinesh.raindrop.ui.common.pressHaptic
import com.dinesh.raindrop.ui.icons.Ph
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedToggleButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.dinesh.raindrop.ui.common.fullDate
import com.dinesh.raindrop.ui.components.Loading
import com.dinesh.raindrop.ui.components.CollectionPickerField
import com.dinesh.raindrop.ui.components.Cover
import com.dinesh.raindrop.ui.components.MetaText
import com.dinesh.raindrop.ui.components.ScreenTopBar
import com.dinesh.raindrop.ui.components.TagEditor
import com.dinesh.raindrop.ui.motion.sharedCover
import com.dinesh.raindrop.ui.theme.CollectionTint
import com.dinesh.raindrop.ui.theme.LocalRaindropExtras
import com.dinesh.raindrop.ui.theme.QuoteStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The fields the user can edit, kept apart from the saved bookmark so the screen knows what changed. */
@Immutable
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

@Immutable
data class DetailState(
    val saved: Raindrop? = null,
    val edits: BookmarkEdits? = null,
    val collections: List<Collection> = emptyList(),
    val saving: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    /** Bumps on each successful save, so the screen can confirm it with a haptic once. */
    val savedCount: Int = 0,
    val closed: Boolean = false,
) {
    val inTrash: Boolean get() = saved?.removed == true
    val dirty: Boolean get() = saved != null && edits != null && edits != BookmarkEdits.of(saved)
}

class BookmarkDetailViewModel(
    private val repository: RaindropRepository,
    private val id: Long,
) : ViewModel() {
    // Start from the copy the list already showed, so the screen and its cover are there at once.
    private val _state = MutableStateFlow(
        repository.peek(id)?.let { DetailState(saved = it, edits = BookmarkEdits.of(it)) } ?: DetailState(),
    )
    val state: StateFlow<DetailState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val raindrop = repository.raindrop(id)
                val collections = repository.collections()
                _state.update { s ->
                    // Keep anything typed while the fresh copy loaded.
                    val untouched = s.saved == null || s.edits == BookmarkEdits.of(s.saved)
                    s.copy(
                        saved = raindrop,
                        edits = if (untouched) BookmarkEdits.of(raindrop) else s.edits,
                        collections = collections,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Couldn't load this bookmark") }
            }
        }
    }

    fun edit(transform: (BookmarkEdits) -> BookmarkEdits) =
        _state.update { s -> s.copy(edits = s.edits?.let(transform)) }

    fun discard() = _state.update { s -> s.copy(edits = s.saved?.let(BookmarkEdits::of)) }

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
                        savedCount = it.savedCount + 1,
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
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    val scroll = rememberScrollState()
    val scrolled by remember { derivedStateOf { scroll.value > 420 } }
    var editing by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(state.closed) { if (state.closed) onBack() }
    LaunchedEffect(state.savedCount) {
        if (state.savedCount > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            editing = false
            snackbar.showSnackbar("Saved")
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
            snackbar.showSnackbar(it)
            vm.messageShown()
        }
    }

    val frost = rememberScreenFrost()
    val lifted by remember { derivedStateOf { scroll.value > 0 } }

    Scaffold(
        topBar = {
            FrostedHeader(frost, lifted = lifted) {
                ScreenTopBar(
                    title = state.saved?.title.orEmpty(),
                    scrolled = scrolled,
                    onBack = onBack,
                    actions = {
                        val saved = state.saved ?: return@ScreenTopBar
                        IconButton(modifier = Modifier.pressHaptic(), onClick = {
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_SUBJECT, saved.title)
                                .putExtra(Intent.EXTRA_TEXT, saved.link)
                            context.startActivity(Intent.createChooser(send, null))
                        }) {
                            Icon(Ph.ShareNetwork, contentDescription = "Share")
                        }
                        Box {
                            IconButton(onClick = { menu = true }, modifier = Modifier.pressHaptic()) {
                                Icon(Ph.DotsThreeVertical, contentDescription = "More")
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (state.inTrash) "Delete for good" else "Move to Trash") },
                                    leadingIcon = {
                                        Icon(if (state.inTrash) Ph.TrashSimple else Ph.Trash, null)
                                    },
                                    onClick = { menu = false; confirmDelete = true },
                                )
                            }
                        }
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            AnimatedVisibility(
                visible = state.dirty,
                enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } +
                    fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } +
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            ) {
                SaveBar(saving = state.saving, onDiscard = { vm.discard(); editing = false }, onSave = vm::save)
            }
        },
    ) { padding ->
        val saved = state.saved
        val edits = state.edits
        if (saved == null || edits == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.error != null) Text(state.error!!) else Loading()
            }
            return@Scaffold
        }

        Column(
            Modifier
                .fillMaxSize()
                // The page scrolls on up behind the frosted header; it starts just below it.
                .frostSource(frost)
                .verticalScroll(scroll)
                .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Cover(
                url = saved.cover,
                domain = saved.domain,
                tint = CollectionTint.forCollection(saved.collection.id),
                shape = RoundedCornerShape(16.dp),
                letterSize = 64.sp,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .sharedCover(saved.id, 16.dp)
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f),
            )
            Spacer(Modifier.height(18.dp))
            MetaText("${saved.domain} · saved ${fullDate(saved.created)}")
            Spacer(Modifier.height(8.dp))
            if (editing) {
                OutlinedTextField(
                    value = edits.title,
                    onValueChange = { v -> vm.edit { it.copy(title = v) } },
                    label = { Text("Title") },
                    textStyle = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(saved.title, style = MaterialTheme.typography.headlineSmall)
            }
            if (saved.excerpt.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    saved.excerpt,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Expressive buttons: the corners tighten while pressed, on the theme's spring.
                Button(
                    onClick = { uriHandler.openUri(saved.link) },
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = PaddingValues(horizontal = 22.dp),
                    modifier = Modifier.height(44.dp),
                ) {
                    Icon(Ph.ArrowSquareOut, null, Modifier.size(18.dp))
                    Text("Open page", Modifier.padding(start = 8.dp))
                }
                // A toggle: round while reading, squared off while editing.
                OutlinedToggleButton(
                    checked = editing,
                    onCheckedChange = {
                        haptics.performHapticFeedback(if (editing) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                        editing = it
                    },
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.height(44.dp),
                ) {
                    Icon(Ph.PencilSimple, null, Modifier.size(18.dp))
                    Text(if (editing) "Done" else "Edit", Modifier.padding(start = 8.dp))
                }
            }

            Section("Collection") {
                CollectionPickerField(
                    collections = state.collections,
                    selectedId = edits.collectionId,
                    onSelect = { c -> vm.edit { it.copy(collectionId = c) } },
                )
            }
            Section("Tags") {
                TagEditor(tags = edits.tags, onTagsChange = { t -> vm.edit { it.copy(tags = t) } })
            }
            Section("Note") {
                when {
                    editing -> OutlinedTextField(
                        value = edits.note,
                        onValueChange = { v -> vm.edit { it.copy(note = v) } },
                        placeholder = { Text("Add a note") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    saved.note.isBlank() -> Text(
                        "No note yet. Tap Edit to add one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> Text(saved.note, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (saved.highlights.isNotEmpty()) {
                Section("Highlights · ${saved.highlights.size}") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        saved.highlights.forEach { Quote(it) }
                    }
                }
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
                TextButton(onClick = {
                    confirmDelete = false
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    vm.delete()
                }) {
                    Text(if (state.inTrash) "Delete" else "Move to Trash")
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(label: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(24.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(16.dp))
    MetaText(label)
    Spacer(Modifier.height(10.dp))
    content()
}

/** A highlight as a quote, marked the way it was in the page, with its note under it. */
@Composable
private fun Quote(highlight: Highlight) {
    val marker = LocalRaindropExtras.current.marker
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            buildAnnotatedString { withStyle(SpanStyle(background = marker)) { append(highlight.text) } },
            style = QuoteStyle,
        )
        if (highlight.note.isNotBlank()) {
            Text(
                highlight.note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SaveBar(saving: Boolean, onDiscard: () -> Unit, onSave: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Unsaved changes",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDiscard, enabled = !saving) { Text("Discard") }
            Spacer(Modifier.size(6.dp))
            Button(
                onClick = onSave,
                shapes = ButtonDefaults.shapes(),
                enabled = !saving,
                colors = ButtonDefaults.buttonColors(),
                modifier = Modifier.height(44.dp),
            ) { Text(if (saving) "Saving…" else "Save") }
        }
    }
}
