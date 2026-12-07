package com.dinesh.raindrop.ui.theme

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dinesh.raindrop.data.settings.AppearanceStore

/**
 * The app theme with the look chosen in Settings, and status bar icons that match it, also when
 * the app is set to light or dark against the phone's own setting.
 */
@Composable
fun ComponentActivity.RaindropActivityTheme(store: AppearanceStore, content: @Composable () -> Unit) {
    val appearance by store.appearance.collectAsStateWithLifecycle()
    val dark = appearance.isDark()
    LaunchedEffect(dark) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(LightScrim, DarkScrim) { dark },
        )
    }
    RaindropTheme(appearance, content)
}

// The scrims enableEdgeToEdge uses by default, for three-button navigation.
private val LightScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DarkScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
