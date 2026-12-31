package com.dinesh.raindrop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.platform.CrashGuard
import com.dinesh.raindrop.platform.CustomTabsUriHandler
import com.dinesh.raindrop.platform.WhatsNewAfterUpdate
import com.dinesh.raindrop.platform.UpdatePopup
import com.dinesh.raindrop.ui.recovery.RecoveryScreen
import kotlinx.coroutines.launch
import com.dinesh.raindrop.ui.navigation.RaindropNavHost
import com.dinesh.raindrop.ui.theme.RaindropActivityTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val deps = appDependencies
        setContent {
            RaindropActivityTheme(deps.appearance) {
                CompositionLocalProvider(
                    LocalAppDependencies provides deps,
                    LocalUriHandler provides CustomTabsUriHandler(this),
                ) {
                    // After a crash, offer a way out before loading anything that might crash again.
                    var crash by remember { mutableStateOf(CrashGuard.pending(this@MainActivity)) }
                    val scope = rememberCoroutineScope()
                    val report = crash
                    if (report != null) {
                        RecoveryScreen(
                            report = report,
                            onTryAgain = {
                                scope.launch {
                                    // The offline copy may hold whatever tripped the app; Raindrop has it all.
                                    runCatching { deps.cacheManager.clear() }
                                    CrashGuard.dismiss(this@MainActivity)
                                    crash = null
                                }
                            },
                            onSignOut = {
                                // Clearing the token also clears the offline copy (see AppContainer).
                                deps.tokenStore.clear()
                                CrashGuard.dismiss(this@MainActivity)
                                crash = null
                            },
                        )
                    } else {
                        RaindropNavHost()
                        WhatsNewAfterUpdate()
                        UpdatePopup()
                    }
                }
            }
        }
    }
}
