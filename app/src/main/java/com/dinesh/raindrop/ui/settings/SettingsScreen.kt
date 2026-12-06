@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Cached
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.AppDependencies
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.model.User
import com.dinesh.raindrop.ui.common.formatBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsState(
    val user: User? = null,
    val cacheBytes: Long? = null,
    val clearing: Boolean = false,
)

class SettingsViewModel(private val deps: AppDependencies) : ViewModel() {
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val user = try {
                deps.repository.currentUser()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            _state.update { it.copy(user = user, cacheBytes = deps.cacheManager.sizeBytes()) }
        }
    }

    fun clearCache() {
        _state.update { it.copy(clearing = true) }
        viewModelScope.launch {
            deps.cacheManager.clear()
            _state.update { it.copy(clearing = false, cacheBytes = deps.cacheManager.sizeBytes()) }
        }
    }

    /** Forgets the token. Navigation watches the token and returns to sign-in. */
    fun signOut() = deps.tokenStore.clear()
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val deps = LocalAppDependencies.current
    val vm = viewModel { SettingsViewModel(deps) }
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmSignOut by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            SectionLabel("Account")
            val user = state.user
            ListItem(
                headlineContent = { Text(user?.fullName ?: "Loading…") },
                supportingContent = { user?.let { Text(it.email) } },
                leadingContent = {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            user?.fullName?.firstOrNull()?.uppercase() ?: "",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                },
                trailingContent = {
                    if (user?.pro == true) AssistChip(onClick = {}, label = { Text("Pro") })
                },
            )
            HorizontalDivider()

            SectionLabel("Storage")
            ListItem(
                headlineContent = { Text("Offline copy and images") },
                supportingContent = {
                    Text(state.cacheBytes?.let { formatBytes(it) } ?: "Checking…")
                },
                leadingContent = { Icon(Icons.Outlined.Cached, contentDescription = null) },
                trailingContent = {
                    TextButton(onClick = vm::clearCache, enabled = !state.clearing && (state.cacheBytes ?: 0) > 0) {
                        Text(if (state.clearing) "Clearing…" else "Clear")
                    }
                },
            )
            ListItem(
                headlineContent = { Text("Data source") },
                supportingContent = {
                    Text(if (deps.usingSampleData) "Sample data (demo mode)" else "Your Raindrop account")
                },
                leadingContent = { Icon(Icons.Outlined.Storage, contentDescription = null) },
            )
            HorizontalDivider()

            SectionLabel("About")
            ListItem(
                headlineContent = { Text("Version") },
                supportingContent = { Text(deps.appVersion) },
                leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
            )
            HorizontalDivider()

            ListItem(
                headlineContent = { Text("Sign out", color = MaterialTheme.colorScheme.error) },
                leadingContent = {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                modifier = Modifier.clickable { confirmSignOut = true },
            )
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("The app forgets your token and its offline copy. Your bookmarks stay in Raindrop.") },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; vm.signOut() }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}
