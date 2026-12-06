package com.dinesh.raindrop.data.auth

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.authStore by preferencesDataStore(
    name = "auth",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Keeps the token in DataStore, in the app's private storage, which other apps can't read and
 * which is left out of backups (allowBackup is off). The token is never logged.
 *
 * Screens read [token] as a StateFlow, so saving updates it at once and writes to disk behind.
 */
class DataStoreTokenStore(context: Context, private val scope: CoroutineScope) : TokenStore {
    private val store = context.applicationContext.authStore

    // One small read at startup, so the first screen already knows whether to show sign-in.
    private val state = MutableStateFlow(runBlocking(Dispatchers.IO) { store.data.first()[KEY] })
    override val token: StateFlow<String?> = state.asStateFlow()

    // Writes run one at a time, in the order they were asked for.
    private val writes = Dispatchers.IO.limitedParallelism(1)

    override fun save(token: String) {
        state.value = token
        scope.launch(writes) { store.edit { it[KEY] = token } }
    }

    override fun clear() {
        state.value = null
        scope.launch(writes) { store.edit { it.remove(KEY) } }
    }

    private companion object {
        val KEY = stringPreferencesKey("access_token")
    }
}
