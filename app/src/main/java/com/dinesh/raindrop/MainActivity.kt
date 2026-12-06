package com.dinesh.raindrop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.platform.CustomTabsUriHandler
import com.dinesh.raindrop.ui.navigation.RaindropNavHost
import com.dinesh.raindrop.ui.theme.RaindropTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val deps = appDependencies
        setContent {
            RaindropTheme {
                CompositionLocalProvider(
                    LocalAppDependencies provides deps,
                    LocalUriHandler provides CustomTabsUriHandler(this),
                ) {
                    RaindropNavHost()
                }
            }
        }
    }
}
