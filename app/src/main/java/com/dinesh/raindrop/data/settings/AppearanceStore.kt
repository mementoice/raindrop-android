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

/** How big each bookmark is drawn in a collection's list. */
enum class CardSize(val label: String) {
    /** One line per bookmark with a small cover, to see many at once. */
    Compact("Compact"),

    /** Text beside a square cover: the default. */
    Comfortable("Regular"),

    /** A wide cover above the text, like a card. */
    Large("Large"),

    /** Two cards side by side, each with its cover on top. */
    Grid("Grid"),
}

/** What a bookmark card in a collection's list shows. */
data class CardStyle(
    val size: CardSize = CardSize.Comfortable,
    val title: Boolean = true,
    val excerpt: Boolean = true,
    val cover: Boolean = true,
    /** The site and the date saved. */
    val meta: Boolean = true,
    val tags: Boolean = true,
)

data class Appearance(
    val palette: Palette = Palette.Vermilion,
    val mode: DarkMode = DarkMode.System,
    /** True black behind everything in dark mode, which saves power on OLED screens. */
    val pureBlack: Boolean = false,
    val cards: CardStyle = CardStyle(),
)

/** Where the chosen look is kept. Screens read [appearance] and change it through the setters. */
interface AppearanceStore {
    val appearance: StateFlow<Appearance>
    fun setPalette(palette: Palette)
    fun setMode(mode: DarkMode)
    fun setPureBlack(on: Boolean)
    fun setCards(cards: CardStyle)
}

/** An in-memory store, for previews and tests. */
class MemoryAppearanceStore(initial: Appearance = Appearance()) : AppearanceStore {
    private val state = MutableStateFlow(initial)
    override val appearance: StateFlow<Appearance> = state.asStateFlow()
    override fun setPalette(palette: Palette) = state.update { it.copy(palette = palette) }
    override fun setMode(mode: DarkMode) = state.update { it.copy(mode = mode) }
    override fun setPureBlack(on: Boolean) = state.update { it.copy(pureBlack = on) }
    override fun setCards(cards: CardStyle) = state.update { it.copy(cards = cards) }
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
                    cards = CardStyle(
                        size = p[CARD_SIZE]?.let { name -> CardSize.entries.firstOrNull { it.name == name } } ?: CardSize.Comfortable,
                        title = p[CARD_TITLE] ?: true,
                        excerpt = p[CARD_EXCERPT] ?: true,
                        cover = p[CARD_COVER] ?: true,
                        meta = p[CARD_META] ?: true,
                        tags = p[CARD_TAGS] ?: true,
                    ),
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

    override fun setCards(cards: CardStyle) {
        state.update { it.copy(cards = cards) }
        scope.launch(writes) {
            runCatching {
                store.edit {
                    it[CARD_SIZE] = cards.size.name
                    it[CARD_TITLE] = cards.title
                    it[CARD_EXCERPT] = cards.excerpt
                    it[CARD_COVER] = cards.cover
                    it[CARD_META] = cards.meta
                    it[CARD_TAGS] = cards.tags
                }
            }
        }
    }

    private companion object {
        val CARD_SIZE = stringPreferencesKey("card_size")
        val CARD_TITLE = booleanPreferencesKey("card_title")
        val CARD_EXCERPT = booleanPreferencesKey("card_excerpt")
        val CARD_COVER = booleanPreferencesKey("card_cover")
        val CARD_META = booleanPreferencesKey("card_meta")
        val CARD_TAGS = booleanPreferencesKey("card_tags")
        val PALETTE = stringPreferencesKey("palette")
        val MODE = stringPreferencesKey("mode")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
    }
}
