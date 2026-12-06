@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.share

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dinesh.raindrop.MainActivity
import com.dinesh.raindrop.appDependencies
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.ui.add.AddBookmarkForm
import com.dinesh.raindrop.ui.add.rememberAddBookmarkViewModel
import com.dinesh.raindrop.ui.common.parseSharedText
import com.dinesh.raindrop.ui.theme.RaindropTheme

/**
 * Receives links from Android's share menu and shows the add form in a sheet over the app the
 * link came from. Saving closes the sheet and leaves the user where they were.
 */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val deps = appDependencies
        val (link, title) = sharedLinkAndTitle(intent)

        setContent {
            RaindropTheme {
                CompositionLocalProvider(LocalAppDependencies provides deps) {
                    val token by deps.tokenStore.token.collectAsStateWithLifecycle()
                    if (token.isNullOrBlank()) {
                        SignInFirstDialog(
                            onOpenApp = {
                                startActivity(
                                    Intent(this, MainActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                                finish()
                            },
                            onDismiss = ::finish,
                        )
                    } else {
                        ShareSheet(link = link.orEmpty(), title = title, onDone = ::finish)
                    }
                }
            }
        }
    }

    private fun sharedLinkAndTitle(intent: Intent?): Pair<String?, String> {
        if (intent?.action != Intent.ACTION_SEND) return null to ""
        return parseSharedText(
            text = intent.getStringExtra(Intent.EXTRA_TEXT),
            subject = intent.getStringExtra(Intent.EXTRA_SUBJECT),
        )
    }

    @Composable
    private fun ShareSheet(link: String, title: String, onDone: () -> Unit) {
        val vm = rememberAddBookmarkViewModel(link = link, title = title)
        val state by vm.state.collectAsStateWithLifecycle()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        LaunchedEffect(state.savedId) {
            if (state.savedId != null) {
                Toast.makeText(this@ShareActivity, "Saved to Raindrop", Toast.LENGTH_SHORT).show()
                onDone()
            }
        }

        ModalBottomSheet(onDismissRequest = onDone, sheetState = sheetState) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
                    .navigationBarsPadding()
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Save to Raindrop", style = MaterialTheme.typography.titleLarge)
                AddBookmarkForm(vm)
            }
        }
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
