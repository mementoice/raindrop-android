package com.dinesh.raindrop.share

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.dinesh.raindrop.MainActivity
import com.dinesh.raindrop.appDependencies
import com.dinesh.raindrop.data.model.NewRaindrop
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.ui.common.isWebLink
import com.dinesh.raindrop.ui.common.parseSharedText
import com.dinesh.raindrop.ui.theme.RaindropActivityTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Receives links from Android's share menu and saves them straight to Unsorted, with nothing to
 * fill in: a toast says it's saving, the activity closes at once so the other app stays in front,
 * and a second toast says when it's saved. Signed out, it asks to open the app and sign in first.
 */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val deps = appDependencies

        if (deps.tokenStore.token.value.isNullOrBlank()) {
            setContent {
                RaindropActivityTheme(deps.appearance, paintWindow = false) {
                    SignInFirstDialog(
                        onOpenApp = {
                            startActivity(
                                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                            finish()
                        },
                        onDismiss = ::finish,
                    )
                }
            }
            return
        }

        // A rotation or a process restart re-creates the activity; the link was handled the first time.
        if (savedInstanceState == null) save(sharedLinkAndTitle(intent))
        finish()
    }

    private fun save(shared: Pair<String?, String>) {
        val (link, title) = shared
        val app = applicationContext
        if (link == null || !isWebLink(link)) {
            toast(app, "There's no link to save in what you shared")
            return
        }
        toast(app, "Saving to Unsorted…")
        val deps = appDependencies
        deps.backgroundScope.launch {
            val message = try {
                deps.repository.create(
                    NewRaindrop(link = link.trim(), title = title.trim(), collectionId = SystemCollection.UNSORTED),
                )
                "Saved to Unsorted"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Couldn't save the link: ${e.message ?: "no connection"}"
            }
            withContext(Dispatchers.Main) { toast(app, message) }
        }
    }

    private fun toast(context: Context, text: String) =
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    private fun sharedLinkAndTitle(intent: Intent?): Pair<String?, String> {
        if (intent?.action != Intent.ACTION_SEND) return null to ""
        return parseSharedText(
            text = intent.getStringExtra(Intent.EXTRA_TEXT),
            subject = intent.getStringExtra(Intent.EXTRA_SUBJECT),
        )
    }

    @Composable
    private fun SignInFirstDialog(onOpenApp: () -> Unit, onDismiss: () -> Unit) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Sign in first") },
            text = { Text("Open the app and sign in, then share the link again.") },
            confirmButton = { TextButton(onClick = onOpenApp) { Text("Open app") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    }
}
