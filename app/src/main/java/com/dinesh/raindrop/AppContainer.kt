package com.dinesh.raindrop

import android.content.Context
import com.dinesh.raindrop.data.AppDependencies
import com.dinesh.raindrop.data.SessionRepository
import com.dinesh.raindrop.data.api.ApiRaindropRepository
import com.dinesh.raindrop.data.api.RaindropApi
import com.dinesh.raindrop.data.auth.DataStoreTokenStore
import com.dinesh.raindrop.data.auth.isDemo
import com.dinesh.raindrop.data.cache.CacheDatabase
import com.dinesh.raindrop.data.cache.RaindropCache
import com.dinesh.raindrop.data.sample.SampleRaindropRepository
import com.dinesh.raindrop.data.settings.DataStoreAppearanceStore
import com.dinesh.raindrop.platform.AndroidCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Builds the app's shared objects by hand; the app is small enough not to need a DI library.
 * A real token talks to the Raindrop API; demo mode serves the built-in sample data.
 */
class AppContainer(context: Context) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tokenStore = DataStoreTokenStore(context, appScope)

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val api = RaindropApi(
        client = http,
        token = { tokenStore.token.value },
        // Raindrop refused the token: forget it, and navigation returns to sign-in.
        onUnauthorized = { if (!tokenStore.isDemo) tokenStore.clear() },
        baseUrl = BuildConfig.API_BASE.toHttpUrl(),
    )

    // Opened lazily by Room on first use, off the main thread.
    private val cache = RaindropCache(CacheDatabase.open(context))
    private val account = ApiRaindropRepository(api, cache)

    val dependencies = AppDependencies(
        repository = SessionRepository(
            scope = appScope,
            tokenStore = tokenStore,
            account = account,
            demo = SampleRaindropRepository(tokenStore),
        ),
        tokenStore = tokenStore,
        cacheManager = AndroidCacheManager(context, cache),
        appVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "dev",
        appearance = DataStoreAppearanceStore(context, appScope),
        backgroundScope = appScope,
    )

    init {
        // Earlier builds kept a sample-data token in SharedPreferences; it means nothing to the API.
        appScope.launch(Dispatchers.IO) { context.applicationContext.deleteSharedPreferences("auth") }
        // Signing out forgets the account's cached bookmarks.
        appScope.launch {
            tokenStore.token.drop(1).collect { if (it == null) account.forget() }
        }
    }
}

val Context.appDependencies: AppDependencies
    get() = (applicationContext as RaindropApplication).container.dependencies
