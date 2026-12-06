package com.dinesh.raindrop.data.auth

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps the token in app-private preferences, which other apps can't read.
 * Before a release build, move this to a Keystore-backed store.
 */
class SharedPrefsTokenStore(context: Context) : TokenStore {
    private val prefs = context.getSharedPreferences("auth", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(prefs.getString(KEY, null))
    override val token: StateFlow<String?> = state.asStateFlow()

    override fun save(token: String) {
        prefs.edit { putString(KEY, token) }
        state.value = token
    }

    override fun clear() {
        prefs.edit { remove(KEY) }
        state.value = null
    }

    private companion object {
        const val KEY = "access_token"
    }
}
