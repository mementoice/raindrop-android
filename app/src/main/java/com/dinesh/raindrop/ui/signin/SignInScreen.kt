package com.dinesh.raindrop.ui.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinesh.raindrop.data.AuthException
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.RaindropRepository
import com.dinesh.raindrop.data.auth.DEMO_TOKEN
import com.dinesh.raindrop.data.auth.TokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SignInState(
    val busy: Boolean = false,
    val error: String? = null,
    val signedIn: Boolean = false,
)

class SignInViewModel(
    private val repository: RaindropRepository,
    private val tokenStore: TokenStore,
) : ViewModel() {
    private val _state = MutableStateFlow(SignInState())
    val state: StateFlow<SignInState> = _state.asStateFlow()

    /** Stores the token, then checks it by asking for the account it belongs to. */
    fun signIn(token: String) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(error = "Paste your token first") }
            return
        }
        if (trimmed == DEMO_TOKEN) {
            _state.update { it.copy(error = "That isn't a Raindrop token") }
            return
        }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            tokenStore.save(trimmed)
            try {
                repository.currentUser()
                _state.update { it.copy(busy = false, signedIn = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                tokenStore.clear()
                val message = if (e is AuthException) "Raindrop didn't accept that token" else e.message
                _state.update { it.copy(busy = false, error = message ?: "Couldn't sign in") }
            }
        }
    }

    /** Demo mode: the app runs on built-in sample data, with no account. */
    fun tryDemo() {
        tokenStore.save(DEMO_TOKEN)
        _state.update { it.copy(signedIn = true) }
    }
}

@Composable
fun SignInScreen(onSignedIn: () -> Unit) {
    val deps = LocalAppDependencies.current
    val vm = viewModel { SignInViewModel(deps.repository, deps.tokenStore) }
    val state by vm.state.collectAsStateWithLifecycle()
    var token by rememberSaveable { mutableStateOf("") }
    var reveal by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.signedIn) { if (state.signedIn) onSignedIn() }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Sign in to Raindrop", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Paste a test token from your Raindrop account. On app.raindrop.io, open Settings, " +
                    "then Integrations, create an app, open it, and copy its Test token. " +
                    "It stays on this phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("Test token") },
                singleLine = true,
                isError = state.error != null,
                supportingText = state.error?.let { message -> @Composable { Text(message) } },
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { vm.signIn(token) }),
                trailingIcon = {
                    IconButton(onClick = { reveal = !reveal }) {
                        Icon(
                            if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (reveal) "Hide token" else "Show token",
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { vm.signIn(token) },
                shapes = ButtonDefaults.shapes(),
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.busy) {
                    LoadingIndicator(Modifier.size(26.dp), color = LocalContentColor.current)
                } else {
                    Text("Sign in")
                }
            }
            TextButton(
                onClick = vm::tryDemo,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Try with sample data")
            }
        }
    }
}
