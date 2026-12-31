package com.dinesh.raindrop.platform

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.util.TimeZone

/**
 * What changed in each version, from CHANGELOG.md at the repository's root. Each version is a
 * "## 1.2.0" heading followed by its changes as "- " lines. The file is bundled into the app as
 * an asset, and CI uses the same section as the GitHub release's notes.
 */
object ReleaseNotes {
    private const val PREFS = "release_notes"
    private const val SEEN = "seen_version"

    /** The changes listed under [version] in [changelog], or null when it has no section. */
    fun section(changelog: String, version: String): String? {
        val out = StringBuilder()
        var found = false
        for (line in changelog.lines()) {
            if (line.startsWith("## ")) {
                if (found) break
                found = line.removePrefix("## ").trim().removePrefix("v").substringBefore(' ') == version
            } else if (found) {
                out.appendLine(line)
            }
        }
        return out.toString().trim().takeIf { found && it.isNotEmpty() }
    }

    /** This build's own notes for [version]. */
    fun bundled(context: Context, version: String): String? = try {
        context.assets.open("CHANGELOG.md").bufferedReader().use { section(it.readText(), version) }
    } catch (_: IOException) {
        null
    }

    /**
     * The installed version's notes the first time this version starts after an update, then
     * null. A fresh install and development builds show nothing.
     */
    fun unseen(context: Context, installed: InstalledVersion): String? {
        if (installed.isDev) return null
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(SEEN, null) == installed.name) return null
        prefs.edit().putString(SEEN, installed.name).apply()
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (info.firstInstallTime == info.lastUpdateTime) return null
        return bundled(context, installed.name)
    }
}

private val link = Regex("""\[([^\]]+)]\([^)]*\)""")
private val url = Regex("""\s*(\bin\s+)?<?https?://\S+>?""")

/** A changelog line without Markdown marks or bare links. */
private fun plain(line: String): String =
    url.replace(link.replace(line, "$1"), "").replace("**", "").replace("`", "").trim()

/** Release notes as a list: "## " and "### " lines as small headings, "- " lines as bullets. */
@Composable
fun ReleaseNotesText(notes: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (raw in notes.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("**Full Changelog") || line.startsWith("<!--")) continue
            when {
                line.startsWith("#") -> Text(
                    plain(line.trimStart('#')),
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                line.startsWith("- ") || line.startsWith("* ") -> Row {
                    Text("•", Modifier.widthIn(min = 16.dp), style = MaterialTheme.typography.bodyMedium, color = colors.primary)
                    Text(plain(line.drop(2)), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                }
                else -> Text(plain(line), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}

/** "What's new in 1.2.0" with that version's notes. */
@Composable
fun WhatsNewDialog(version: String, notes: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What's new in $version") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) { ReleaseNotesText(notes) }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}

/** Shows the new version's notes once, the first time the app starts after an update. */
@Composable
fun WhatsNewAfterUpdate() {
    val context = LocalContext.current
    var shown by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(Unit) {
        val installed = AppUpdater.installed(context)
        ReleaseNotes.unseen(context, installed)?.let { shown = installed.name to it }
    }
    shown?.let { (version, notes) -> WhatsNewDialog(version, notes) { shown = null } }
}

/**
 * The notes under Check for updates: the coming version's when an update is available, otherwise
 * a button that opens the installed version's own notes.
 */
@Composable
fun UpdateNotes(state: UpdateState, installed: InstalledVersion, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val available = state as? UpdateState.Available
    if (available != null && available.notes != null) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                available.version?.let { "What's new in $it" } ?: "What's new",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ReleaseNotesText(available.notes)
        }
        return
    }
    if (installed.isDev) return
    val own = remember(installed.name) { ReleaseNotes.bundled(context, installed.name) } ?: return
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = modifier) { Text("What's new in ${installed.name}") }
    if (open) WhatsNewDialog(installed.name, own) { open = false }
}

/**
 * The popup for a new version: checks quietly when the app starts and, when a newer version is
 * out, shows it with its notes and Update / Later. Later hides that version until the next day.
 * After Update the popup shows the download, then the system installer takes over.
 */
@Composable
fun UpdatePopup() {
    val context = LocalContext.current
    val state by AppUpdater.state.collectAsState()
    val prefs = remember { context.getSharedPreferences("update_popup", Context.MODE_PRIVATE) }
    var updating by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { AppUpdater.checkQuietly(context) }
    LaunchedEffect(state, updating) {
        val failed = state as? UpdateState.Failed
        if (updating && failed != null) {
            Toast.makeText(context, failed.message, Toast.LENGTH_LONG).show()
            updating = false
        }
        if (updating && state !is UpdateState.Downloading && state !is UpdateState.Available) updating = false
    }
    val available = state as? UpdateState.Available
    val downloading = state as? UpdateState.Downloading
    val now = System.currentTimeMillis()
    val today = (now + TimeZone.getDefault().getOffset(now)) / 86_400_000L
    val laterKey = available?.let { "${it.version ?: "new"}|$today" }
    when {
        updating && downloading != null -> AlertDialog(
            onDismissRequest = {},
            title = { Text(downloading.version?.let { "Downloading $it" } ?: "Downloading the update") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LinearProgressIndicator(progress = { downloading.progress }, modifier = Modifier.fillMaxWidth())
                    Text("${(downloading.progress * 100).toInt()}%. The installer opens when it's done.",
                        style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = { updating = false; hidden = true }) { Text("Hide") } },
        )
        available != null && !updating && !hidden && prefs.getString("later", null) != laterKey -> AlertDialog(
            onDismissRequest = {
                prefs.edit().putString("later", laterKey).apply()
                hidden = true
            },
            title = { Text(available.version?.let { "Version $it is available" } ?: "A new version is available") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (available.sizeBytes > 0) Text("%.1f MB".format(available.sizeBytes / 1_000_000.0),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val notes = available.notes
                    if (notes != null) ReleaseNotesText(notes)
                    else Text("This version has fixes and improvements.", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { updating = true; AppUpdater.update(context) }) { Text("Update") }
            },
            dismissButton = {
                TextButton(onClick = {
                    prefs.edit().putString("later", laterKey).apply()
                    hidden = true
                }) { Text("Later") }
            },
        )
    }
}
