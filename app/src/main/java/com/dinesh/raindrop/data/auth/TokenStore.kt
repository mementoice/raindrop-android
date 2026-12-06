package com.dinesh.raindrop.data.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Holds the Raindrop access token. Today that is a pasted test token; OAuth will write here too. */
interface TokenStore {
    val token: StateFlow<String?>
    fun save(token: String)
    fun clear()
}

class InMemoryTokenStore(initial: String? = null) : TokenStore {
    private val state = MutableStateFlow(initial)
    override val token: StateFlow<String?> = state.asStateFlow()
    override fun save(token: String) { state.value = token }
    override fun clear() { state.value = null }
}
