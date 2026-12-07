package com.dinesh.raindrop.data.settings

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** The accent colour family the app is drawn in. */
enum class Palette(val label: String) {
    Vermilion("Vermilion"),
    Ocean("Ocean"),
    Forest("Forest"),
    Plum("Plum"),
    Amber("Amber"),
    Graphite("Graphite"),

    /** Material You: colours taken from the wallpaper (Android 12 and later). */
    Wallpaper("Wallpaper"),
}

enum class DarkMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

data class Appearance(
    val palette: Palette = Palette.Vermilion,
    val mode: DarkMode = DarkMode.System,
    /** True black behind everything in dark mode, which saves power on OLED screens. */
    val pureBlack: Boolean = false,
)

/** Where the chosen look is kept. Screens read [appearance] and change it through the setters. */
interface AppearanceStore {
    val appearance: StateFlow<Appearance>
    fun setPalette(palette: Palette)
    fun setMode(mode: DarkMode)
    fun setPureBlack(on: Boolean)
}

/** An in-memory store, for previews and tests. */
class MemoryAppearanceStore(initial: Appearance = Appearance()) : AppearanceStore {
    private val state = MutableStateFlow(initial)
    override val appearance: StateFlow<Appearance> = state.asStateFlow()
    override fun setPalette(palette: Palette) = state.update { it.copy(palette = palette) }
    override fun setMode(mode: DarkMode) = state.update { it.copy(mode = mode) }
    override fun setPureBlack(on: Boolean) = state.update { it.copy(pureBlack = on) }
}

private val Context.appearanceStore by preferencesDataStore(
    name = "appearance",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Keeps the look in DataStore. Read once at startup, so the first frame is already in the chosen
 * colours, then updated in memory at once and written to disk behind.
 */
class DataStoreAppearanceStore(context: Context, private val scope: CoroutineScope) : AppearanceStore {
    private val store = context.applicationContext.appearanceStore
    private val writes = Dispatchers.IO.limitedParallelism(1)

    private val state = MutableStateFlow(
        runCatching {
            runBlocking(Dispatchers.IO) {
                val p = store.data.first()
                Appearance(
                    palette = p[PALETTE]?.let { name -> Palette.entries.firstOrNull { it.name == name } } ?: Palette.Vermilion,
                    mode = p[MODE]?.let { name -> DarkMode.entries.firstOrNull { it.name == name } } ?: DarkMode.System,
                    pureBlack = p[PURE_BLACK] ?: false,
                )
            }
        }.getOrDefault(Appearance()),
    )
    override val appearance: StateFlow<Appearance> = state.asStateFlow()

    override fun setPalette(palette: Palette) {
        state.update { it.copy(palette = palette) }
        scope.launch(writes) { runCatching { store.edit { it[PALETTE] = palette.name } } }
    }

    override fun setMode(mode: DarkMode) {
        state.update { it.copy(mode = mode) }
        scope.launch(writes) { runCatching { store.edit { it[MODE] = mode.name } } }
    }

    override fun setPureBlack(on: Boolean) {
        state.update { it.copy(pureBlack = on) }
        scope.launch(writes) { runCatching { store.edit { it[PURE_BLACK] = on } } }
    }

    private companion object {
        val PALETTE = stringPreferencesKey("palette")
        val MODE = stringPreferencesKey("mode")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
    }
}
