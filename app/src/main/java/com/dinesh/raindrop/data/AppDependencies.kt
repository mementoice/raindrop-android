package com.dinesh.raindrop.data

import androidx.compose.runtime.staticCompositionLocalOf
import com.dinesh.raindrop.data.auth.TokenStore
import com.dinesh.raindrop.data.auth.isDemo
import com.dinesh.raindrop.data.settings.AppearanceStore
import kotlinx.coroutines.CoroutineScope

/** The app's shared objects, built once in AppContainer and handed to screens through [LocalAppDependencies]. */
class AppDependencies(
    val repository: RaindropRepository,
    val tokenStore: TokenStore,
    val cacheManager: CacheManager,
    val appVersion: String,
    val appearance: AppearanceStore,
    /** Work that outlives a screen, such as saving a link shared from another app. */
    val backgroundScope: CoroutineScope,
) {
    /** True in demo mode, while the app shows sample data instead of an account. */
    val usingSampleData: Boolean get() = tokenStore.isDemo
}

val LocalAppDependencies = staticCompositionLocalOf<AppDependencies> {
    error("AppDependencies not provided")
}
