@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.NewRaindrop
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.ui.common.isWebLink
import com.dinesh.raindrop.ui.components.CollectionPickerField
import com.dinesh.raindrop.ui.components.TagEditor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddBookmarkState(
    val draft: NewRaindrop,
    val collections: List<Collection> = emptyList(),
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
        AddBookmarkState(NewRaindrop(link = link, title = title, collectionId = collectionId)),
    )
    val state: StateFlow<AddBookmarkState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val collections = runCatching { repository.collections() }.getOrDefault(emptyList())
            _state.update { it.copy(collections = collections) }
        }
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

/** The form on its own, shared by the full screen here and the share sheet over other apps. */
@Composable
fun AddBookmarkForm(vm: AddBookmarkViewModel, modifier: Modifier = Modifier) {
    val state by vm.state.collectAsStateWithLifecycle()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = state.draft.link,
            onValueChange = { v -> vm.edit { it.copy(link = v) } },
            label = { Text("Link") },
            singleLine = true,
            isError = state.error != null,
            supportingText = state.error?.let { message -> @Composable { Text(message) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.draft.title,
            onValueChange = { v -> vm.edit { it.copy(title = v) } },
            label = { Text("Title") },
            placeholder = { Text("Leave empty to use the page's own title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        CollectionPickerField(
            collections = state.collections,
            selectedId = state.draft.collectionId,
            onSelect = { c -> vm.edit { it.copy(collectionId = c) } },
        )
        TagEditor(tags = state.draft.tags, onTagsChange = { t -> vm.edit { it.copy(tags = t) } })
        OutlinedTextField(
            value = state.draft.note,
            onValueChange = { v -> vm.edit { it.copy(note = v) } },
            label = { Text("Note") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = vm::save,
            enabled = !state.saving && state.draft.link.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Save")
        }
    }
}

@Composable
fun AddBookmarkScreen(
    initialLink: String,
    collectionId: Long,
    onClose: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val vm = rememberAddBookmarkViewModel(link = initialLink, collectionId = collectionId)
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.savedId) { state.savedId?.let(onSaved) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add bookmark") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
                },
            )
        },
    ) { padding ->
        AddBookmarkForm(
            vm,
            Modifier
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        )
    }
}
