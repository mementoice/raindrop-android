package com.dinesh.raindrop.ui.theme

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dinesh.raindrop.data.settings.AppearanceStore

/**
 * The app theme with the look chosen in Settings, and status bar icons that match it, also when
 * the app is set to light or dark against the phone's own setting.
 */
@Composable
fun ComponentActivity.RaindropActivityTheme(
    store: AppearanceStore,
    paintWindow: Boolean = true,
    content: @Composable () -> Unit,
) {
    val appearance by store.appearance.collectAsStateWithLifecycle()
    val dark = appearance.isDark()
    LaunchedEffect(dark) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
            // In dark mode nothing is drawn behind the system navigation either, so no see-through
            // band shows under the floating nav bar. Light mode keeps the usual light scrim.
            navigationBarStyle = if (dark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.auto(LightScrim, DarkScrim) { false }
            },
        )
    }
    RaindropTheme(appearance) {
        if (paintWindow) {
            // The window behind Compose follows the app's own light or dark choice too, so no
            // edge of the phone's theme shows during a transition or before the first frame.
            val background = MaterialTheme.colorScheme.background
            LaunchedEffect(background) { window.setBackgroundDrawable(ColorDrawable(background.toArgb())) }
        }
        content()
    }
}

// The scrims enableEdgeToEdge uses by default, for three-button navigation.
private val LightScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DarkScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
