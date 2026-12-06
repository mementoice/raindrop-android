package com.dinesh.raindrop.data

import androidx.compose.runtime.staticCompositionLocalOf
import com.dinesh.raindrop.data.auth.TokenStore

/** The app's shared objects, built once in AppContainer and handed to screens through [LocalAppDependencies]. */
class AppDependencies(
    val repository: RaindropRepository,
    val tokenStore: TokenStore,
    val cacheManager: CacheManager,
    val appVersion: String,
    /** True while the repository serves sample data instead of the API. */
    val usingSampleData: Boolean,
)

val LocalAppDependencies = staticCompositionLocalOf<AppDependencies> {
    error("AppDependencies not provided")
}
