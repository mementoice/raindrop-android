@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.settings

import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.fillMaxSize
import com.dinesh.raindrop.ui.components.FrostedHeader
import com.dinesh.raindrop.ui.components.frostSource
import com.dinesh.raindrop.ui.components.rememberScreenFrost
import com.dinesh.raindrop.ui.common.pressHaptic
import com.dinesh.raindrop.ui.icons.Ph
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.dinesh.raindrop.data.settings.DarkMode
import com.dinesh.raindrop.data.settings.Palette
import com.dinesh.raindrop.ui.theme.isDark
import com.dinesh.raindrop.ui.theme.swatch
import com.dinesh.raindrop.ui.theme.wallpaperColoursAvailable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.dinesh.raindrop.ui.navigation.LocalFloatingBarClearance
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.dinesh.raindrop.ui.common.toggle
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
fun SettingsScreen(onBack: (() -> Unit)? = null) {
    val deps = LocalAppDependencies.current
    val vm = viewModel { SettingsViewModel(deps) }
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmSignOut by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val frost = rememberScreenFrost()

    Scaffold(
        topBar = {
            FrostedHeader(frost, lifted = scroll.canScrollBackward) {
                TopAppBar(
                    title = { Text("Settings") },
                    // The frosted glass behind is the bar's background.
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                    navigationIcon = {
                        // As a tab it has no back arrow; the floating bar moves between pages.
                        if (onBack != null) {
                            IconButton(onClick = onBack, modifier = Modifier.pressHaptic()) {
                                Icon(Ph.ArrowLeft, contentDescription = "Back")
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .frostSource(frost)
                .verticalScroll(scroll)
                .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
        ) {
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

            AppearanceSection()
            HorizontalDivider()

            SectionLabel("Storage")
            ListItem(
                headlineContent = { Text("Offline copy and images") },
                supportingContent = {
                    Text(state.cacheBytes?.let { formatBytes(it) } ?: "Checking…")
                },
                leadingContent = { Icon(Ph.ArrowsClockwise, contentDescription = null) },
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
                leadingContent = { Icon(Ph.Database, contentDescription = null) },
            )
            HorizontalDivider()

            SectionLabel("About")
            ListItem(
                headlineContent = { Text("Version") },
                supportingContent = { Text(deps.appVersion) },
                leadingContent = { Icon(Ph.Info, contentDescription = null) },
            )
            HorizontalDivider()

            ListItem(
                headlineContent = { Text("Sign out", color = MaterialTheme.colorScheme.error) },
                leadingContent = {
                    Icon(Ph.SignOut, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                modifier = Modifier.clickable { confirmSignOut = true },
            )
            // The last rows scroll clear of the floating bar.
            Spacer(Modifier.height(LocalFloatingBarClearance.current))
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

/** Colour palette, light or dark, and pure black. Changes show at once, everywhere. */
@Composable
private fun AppearanceSection() {
    val store = LocalAppDependencies.current.appearance
    val haptics = LocalHapticFeedback.current
    val appearance by store.appearance.collectAsStateWithLifecycle()
    val dark = appearance.isDark()
    val context = LocalContext.current

    SectionLabel("Appearance")
    ListItem(
        headlineContent = { Text("Colours") },
        supportingContent = { Text(appearance.palette.label) },
        leadingContent = { Icon(Ph.Palette, contentDescription = null) },
    )
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Palette.entries
            .filter { it != Palette.Wallpaper || wallpaperColoursAvailable }
            .forEach { palette ->
                val colour = palette.swatch(dark) ?: if (wallpaperColoursAvailable) {
                    (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary
                } else {
                    Color.Gray
                }
                val selected = palette == appearance.palette
                Column(
                    Modifier
                        .width(60.dp)
                        .selectable(selected = selected, role = Role.RadioButton) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            store.setPalette(palette)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .then(
                                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier,
                            )
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(colour),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                Ph.CheckFill,
                                contentDescription = null,
                                tint = if (colour.luminance() > 0.5f) Color.Black else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Text(
                        palette.label,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
    }

    SingleChoiceSegmentedButtonRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        DarkMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = appearance.mode == mode,
                onClick = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); store.setMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, DarkMode.entries.size),
            ) { Text(mode.label) }
        }
    }

    ListItem(
        headlineContent = { Text("Pure black") },
        supportingContent = { Text("A true black background in dark mode") },
        trailingContent = {
            Switch(checked = appearance.pureBlack, onCheckedChange = { haptics.toggle(it); store.setPureBlack(it) })
        },
        modifier = Modifier.clickable { haptics.toggle(!appearance.pureBlack); store.setPureBlack(!appearance.pureBlack) },
    )
}

