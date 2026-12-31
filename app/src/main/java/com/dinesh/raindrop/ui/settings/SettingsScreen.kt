@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.AppDependencies
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.model.User
import com.dinesh.raindrop.data.settings.DarkMode
import com.dinesh.raindrop.data.settings.Palette
import com.dinesh.raindrop.platform.AppUpdater
import com.dinesh.raindrop.platform.UpdateState
import com.dinesh.raindrop.platform.UpdateNotes
import com.dinesh.raindrop.platform.ui
import com.dinesh.raindrop.ui.common.formatBytes
import com.dinesh.raindrop.ui.common.toggle
import com.dinesh.raindrop.ui.components.FrostedHeader
import com.dinesh.raindrop.ui.components.ScreenTopBar
import com.dinesh.raindrop.ui.components.MetaText
import com.dinesh.raindrop.ui.components.frostSource
import com.dinesh.raindrop.ui.components.rememberScreenFrost
import com.dinesh.raindrop.ui.icons.Ph
import com.dinesh.raindrop.ui.navigation.LocalFloatingBarClearance
import com.dinesh.raindrop.ui.theme.isDark
import com.dinesh.raindrop.ui.theme.swatch
import com.dinesh.raindrop.ui.theme.wallpaperColoursAvailable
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
            FrostedHeader(frost) {
                // As a tab it has no back arrow; the floating bar moves between pages.
                ScreenTopBar(title = "Settings", scrolled = true, onBack = onBack, pinnedTitle = true)
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .frostSource(frost)
                .verticalScroll(scroll)
                .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
                .padding(horizontal = 16.dp),
        ) {
            ProfileCard(state.user, usingSampleData = deps.usingSampleData)

            AppearanceGroup()

            SettingsGroup("Storage") {
                Segment(0, 2) {
                    SettingsRow(
                        icon = Ph.ArrowsClockwise,
                        title = "Offline copy and images",
                        supporting = state.cacheBytes?.let { formatBytes(it) } ?: "Checking…",
                        trailing = {
                            FilledTonalButton(
                                onClick = vm::clearCache,
                                enabled = !state.clearing && (state.cacheBytes ?: 0) > 0,
                            ) { Text(if (state.clearing) "Clearing…" else "Clear") }
                        },
                    )
                }
                Segment(1, 2) {
                    SettingsRow(
                        icon = Ph.Database,
                        title = "Data source",
                        supporting = if (deps.usingSampleData) "Sample data (demo mode)" else "Your Raindrop account",
                    )
                }
            }

            SettingsGroup("About") {
                Segment(0, 2) {
                    SettingsRow(icon = Ph.Info, title = "Version", supporting = deps.appVersion)
                }
                Segment(1, 2) { UpdateRow() }
            }

            Button(
                onClick = { confirmSignOut = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier.fillMaxWidth().padding(top = 28.dp).heightIn(min = 56.dp),
            ) {
                Icon(Ph.SignOut, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Sign out", style = MaterialTheme.typography.titleSmall)
            }
            // The last rows scroll clear of the floating bar.
            Spacer(Modifier.height(LocalFloatingBarClearance.current + 8.dp))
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

/** Check for updates: finds the newest released version on GitHub, downloads it and opens the installer. */
@Composable
private fun UpdateRow() {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val state by AppUpdater.state.collectAsStateWithLifecycle()
    val installed = remember { AppUpdater.installed(context) }
    val ui = state.ui(installed)
    SettingsRow(
        icon = Ph.ArrowsClockwise,
        title = "Check for updates",
        supporting = ui.summary,
        trailing = {
            FilledTonalButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    ui.onClick(context)
                },
                enabled = ui.enabled,
            ) { Text(ui.button) }
        },
    )
    val downloading = state as? UpdateState.Downloading
    if (downloading != null) {
        LinearWavyProgressIndicator(
            progress = { downloading.progress },
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        )
    }
    UpdateNotes(state, installed, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
}

/** Who is signed in: the initial in a scalloped Expressive shape, name, email and plan. */
@Composable
private fun ProfileCard(user: User?, usingSampleData: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(colors.surfaceContainer)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(60.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                user?.fullName?.firstOrNull()?.uppercase() ?: "",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onPrimaryContainer,
            )
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(
                user?.fullName?.ifBlank { null } ?: if (user == null) "Loading…" else "Raindrop",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                user?.email ?: if (usingSampleData) "Sample data" else " ",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (user?.pro == true) {
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("PRO", style = MaterialTheme.typography.labelMedium, color = colors.onPrimary)
            }
        }
    }
}

/**
 * A titled group of settings drawn the Expressive way: separate tiles stacked with a hairline
 * gap, the outer corners of the group well rounded and the inner ones nearly square.
 */
@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    // The same small label in the machine type as the other screens' section labels, 20 from the edge.
    MetaText(title, modifier = Modifier.padding(start = 4.dp, top = 28.dp, bottom = 10.dp))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
}

/** One tile of a [SettingsGroup], shaped by where it sits in the group. */
@Composable
private fun Segment(index: Int, count: Int, content: @Composable ColumnScope.() -> Unit) {
    val outer = 24.dp
    val inner = 6.dp
    val shape = RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        content = content,
    )
}

/** An icon in a soft circle, a title, an optional line under it and an optional control. */
@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    supporting: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        trailing?.invoke()
    }
}

/** Light or dark, colour palette and pure black. Changes show at once, everywhere. */
@Composable
private fun AppearanceGroup() {
    val store = LocalAppDependencies.current.appearance
    val haptics = LocalHapticFeedback.current
    val appearance by store.appearance.collectAsStateWithLifecycle()
    val dark = appearance.isDark()
    val context = LocalContext.current

    SettingsGroup("Appearance") {
        Segment(0, 3) {
            SettingsRow(icon = if (dark) Ph.Moon else Ph.Sun, title = "Theme")
            // A connected button group: three toggle buttons that share one bar, the picked one
            // filled and rounded fully, the others squared where they meet.
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                DarkMode.entries.forEachIndexed { index, mode ->
                    ToggleButton(
                        checked = appearance.mode == mode,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            store.setMode(mode)
                        },
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            DarkMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                    ) {
                        Text(mode.label, maxLines = 1)
                    }
                }
            }
        }
        Segment(1, 3) {
            SettingsRow(icon = Ph.Palette, title = "Colours", supporting = appearance.palette.label)
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Palette.entries
                    .filter { it != Palette.Wallpaper || wallpaperColoursAvailable }
                    .forEach { palette ->
                        val colour = palette.swatch(dark) ?: if (wallpaperColoursAvailable) {
                            (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary
                        } else {
                            Color.Gray
                        }
                        Swatch(
                            colour = colour,
                            label = palette.label,
                            selected = palette == appearance.palette,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                store.setPalette(palette)
                            },
                        )
                    }
            }
        }
        Segment(2, 3) {
            SettingsRow(
                icon = Ph.Moon,
                title = "Pure black",
                supporting = "A true black background in dark mode",
                onClick = { haptics.toggle(!appearance.pureBlack); store.setPureBlack(!appearance.pureBlack) },
                trailing = {
                    Switch(
                        checked = appearance.pureBlack,
                        onCheckedChange = { haptics.toggle(it); store.setPureBlack(it) },
                    )
                },
            )
        }
    }
}

/** A palette: a circle of its colour that turns into a scalloped cookie with a tick when picked. */
@Composable
private fun Swatch(colour: Color, label: String, selected: Boolean, onClick: () -> Unit, size: Dp = 48.dp) {
    val spin by animateFloatAsState(
        if (selected) 45f else 0f,
        MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "swatch-spin",
    )
    Column(
        Modifier
            .width(60.dp)
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer { rotationZ = spin }
                .clip(if (selected) MaterialShapes.Cookie9Sided.toShape() else CircleShape)
                .background(colour),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    Ph.CheckFill,
                    contentDescription = null,
                    tint = if (colour.luminance() > 0.5f) Color.Black else Color.White,
                    modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = -spin },
                )
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
