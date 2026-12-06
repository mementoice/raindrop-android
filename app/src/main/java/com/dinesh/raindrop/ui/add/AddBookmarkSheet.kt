@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.NewRaindrop
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.ui.common.domainOf
import com.dinesh.raindrop.ui.common.isWebLink
import com.dinesh.raindrop.ui.components.CollectionPickerField
import com.dinesh.raindrop.ui.components.Cover
import com.dinesh.raindrop.ui.components.MetaText
import com.dinesh.raindrop.ui.components.TagEditor
import com.dinesh.raindrop.ui.theme.CollectionTint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class AddBookmarkState(
    val draft: NewRaindrop,
    /** Whether to show a link field: only when nothing valid came in with the sheet. */
    val askForLink: Boolean,
    val collections: List<Collection> = emptyList(),
    val suggestedTags: List<String> = emptyList(),
    val saving: Boolean = false,
    val error: String? = null,
    val savedId: Long? = null,
) {
    val linkValid: Boolean get() = isWebLink(draft.link)
}

class AddBookmarkViewModel(
    private val repository: RaindropRepository,
    link: String,
    title: String,
    collectionId: Long,
) : ViewModel() {
    private val _state = MutableStateFlow(
        AddBookmarkState(
            draft = NewRaindrop(link = link, title = title, collectionId = collectionId),
            askForLink = !isWebLink(link),
        ),
    )
    val state: StateFlow<AddBookmarkState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val collections = runCatching { repository.collections() }.getOrDefault(emptyList())
            _state.update { it.copy(collections = collections) }
        }
        viewModelScope.launch {
            val suggestions = runCatching { suggestTags(link) }.getOrDefault(emptyList())
            _state.update { it.copy(suggestedTags = suggestions) }
        }
    }

    /** Tags already used on the same site, most used first; otherwise the most used tags overall. */
    private suspend fun suggestTags(link: String): List<String> {
        val domain = domainOf(link)
        if (domain.isNotEmpty() && isWebLink(link)) {
            val sameSite = repository.raindrops(RaindropQuery(text = domain), page = 0, perPage = 50).items
                .filter { it.domain.equals(domain, ignoreCase = true) }
                .flatMap { it.tags }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key }
            if (sameSite.isNotEmpty()) return sameSite.take(5)
        }
        return repository.tags().take(5).map { it.name }
    }

    fun edit(transform: (NewRaindrop) -> NewRaindrop) =
        _state.update { it.copy(draft = transform(it.draft), error = null) }

    fun save() {
        val s = _state.value
        if (!s.linkValid) {
            _state.update { it.copy(error = "Enter a link that starts with http:// or https://") }
            return
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                val created = repository.create(s.draft.copy(link = s.draft.link.trim(), title = s.draft.title.trim()))
                _state.update { it.copy(saving = false, savedId = created.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = e.message ?: "Couldn't save the bookmark") }
            }
        }
    }
}

@Composable
fun rememberAddBookmarkViewModel(
    link: String,
    title: String = "",
    collectionId: Long = SystemCollection.UNSORTED,
): AddBookmarkViewModel {
    val deps = LocalAppDependencies.current
    return viewModel { AddBookmarkViewModel(deps.repository, link, title, collectionId) }
}

/**
 * The add form: a preview of the link, then collection, tags and note, and one button that says
 * where it will go. Shared by the sheet in the app and the sheet over other apps.
 * [background] is the colour the form sits on, so outlined labels can cut their border cleanly.
 */
@Composable
fun AddBookmarkForm(vm: AddBookmarkViewModel, background: Color, modifier: Modifier = Modifier) {
    val state by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val draft = state.draft
    val domain = domainOf(draft.link)
    val destination = remember(state.collections, draft.collectionId) {
        SystemCollection.titleOf(draft.collectionId)
            ?: state.collections.firstOrNull { it.id == draft.collectionId }?.title
            ?: "Unsorted"
    }

    LaunchedEffect(state.savedId, state.error) {
        when {
            state.savedId != null -> haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            state.error != null -> haptics.performHapticFeedback(HapticFeedbackType.Reject)
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Save link", style = MaterialTheme.typography.titleLarge)

        if (state.linkValid) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Cover(
                    url = null,
                    domain = domain,
                    tint = CollectionTint.forCollection(draft.collectionId),
                    shape = RoundedCornerShape(12.dp),
                    letterSize = 24.sp,
                    modifier = Modifier.size(56.dp),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        draft.title.ifBlank { domain },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    MetaText(domain)
                }
            }
        }

        if (state.askForLink) {
            OutlinedTextField(
                value = draft.link,
                onValueChange = { v -> vm.edit { it.copy(link = v) } },
                label = { Text("Link") },
                singleLine = true,
                isError = state.error != null,
                supportingText = state.error?.let { message -> @Composable { Text(message) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (state.error != null) {
            Text(state.error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        CollectionPickerField(
            collections = state.collections,
            selectedId = draft.collectionId,
            onSelect = { c -> vm.edit { it.copy(collectionId = c) } },
            labelBackground = background,
        )
        TagEditor(
            tags = draft.tags,
            onTagsChange = { t -> vm.edit { it.copy(tags = t) } },
            labelBackground = background,
            suggestions = state.suggestedTags,
        )
        OutlinedTextField(
            value = draft.note,
            onValueChange = { v -> vm.edit { it.copy(note = v) } },
            label = { Text("Note") },
            minLines = 2,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = vm::save,
            enabled = !state.saving && draft.link.isNotBlank(),
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (state.saving) {
                LoadingIndicator(Modifier.size(30.dp), color = LocalContentColor.current)
            } else {
                Text("Save to $destination", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A ViewModel store that lives as long as the sheet does, so each opening starts a fresh draft. */
@Composable
private fun rememberSheetViewModelStoreOwner(): ViewModelStoreOwner {
    val owner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    return owner
}

/**
 * Adding a bookmark from inside the app: a sheet over the current screen rather than a new
 * screen, so the list stays in place underneath and updates when the bookmark is saved.
 */
@Composable
fun AddBookmarkSheet(
    link: String,
    collectionId: Long,
    onDismiss: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val background = MaterialTheme.colorScheme.surfaceContainerLow
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = background) {
        CompositionLocalProvider(LocalViewModelStoreOwner provides rememberSheetViewModelStoreOwner()) {
            val vm = rememberAddBookmarkViewModel(link = link, collectionId = collectionId)
            val state by vm.state.collectAsStateWithLifecycle()
            LaunchedEffect(state.savedId) {
                val id = state.savedId ?: return@LaunchedEffect
                scope.launch {
                    sheetState.hide()
                    onSaved(id)
                }
            }
            AddBookmarkForm(
                vm,
                background,
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp)
                    .navigationBarsPadding()
                    .imePadding(),
            )
        }
    }
}
