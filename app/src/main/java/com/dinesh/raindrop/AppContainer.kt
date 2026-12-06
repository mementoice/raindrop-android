package com.dinesh.raindrop

import android.content.Context
import com.dinesh.raindrop.data.AppDependencies
import com.dinesh.raindrop.data.auth.SharedPrefsTokenStore
import com.dinesh.raindrop.data.sample.SampleRaindropRepository
import com.dinesh.raindrop.platform.AndroidCacheManager

/**
 * Builds the app's shared objects by hand; the app is small enough not to need a DI library.
 * To use the real API, swap SampleRaindropRepository for an API-backed RaindropRepository here
 * and set usingSampleData to false. Nothing else changes.
 */
class AppContainer(context: Context) {
    private val tokenStore = SharedPrefsTokenStore(context)

    val dependencies = AppDependencies(
        repository = SampleRaindropRepository(tokenStore),
        tokenStore = tokenStore,
        cacheManager = AndroidCacheManager(context),
        appVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "dev",
        usingSampleData = true,
    )
}

val Context.appDependencies: AppDependencies
    get() = (applicationContext as RaindropApplication).container.dependencies
