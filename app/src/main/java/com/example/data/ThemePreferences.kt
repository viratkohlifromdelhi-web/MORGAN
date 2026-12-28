package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/**
 * Global App Theme (Home, World, Groups, Profile, Games Hub, Waiting Rooms, All 4 Games,
 * Modals, and Super Admin Console). The stored dark key is retained for existing installs.
 * Midnight Carnival is intentionally excluded from global App Theme.
 */
enum class ThemeMode(
    val displayLabel: String,
    val fullTitle: String = displayLabel,
    val subtitle: String = "",
    val isCinematic: Boolean = false
) {
    ESPRESSO_DARK(
        displayLabel = "Ran",
        fullTitle = "Ran",
        subtitle = "Ink, vermilion and gold"
    ),
    DOOMSDAY(
        displayLabel = "Doomsday",
        fullTitle = "Avengers: Doomsday",
        subtitle = "Latverian emerald, graphite & silver",
        isCinematic = true
    ),
    NARUTO(
        displayLabel = "Naruto",
        fullTitle = "Naruto",
        subtitle = "Konoha flame orange & chakra cyan",
        isCinematic = true
    ),
    DUNE(
        displayLabel = "Dune",
        fullTitle = "Dune",
        subtitle = "Arrakis dunes, amber sun & Fremen blue",
        isCinematic = true
    ),
    LOTR(
        displayLabel = "LOTR",
        fullTitle = "Lord of the Rings",
        subtitle = "One Ring gold & Rivendell pine",
        isCinematic = true
    ),
    INCEPTION(
        displayLabel = "Inception",
        fullTitle = "Inception",
        subtitle = "Limbo slate blue & totem brass",
        isCinematic = true
    ),
    NOTHING(
        displayLabel = "Nothing Dark",
        fullTitle = "Nothing OS Dark",
        subtitle = "Extra dark OLED, dot-matrix & red signals"
    ),
    NOTHING_LIGHT(
        displayLabel = "Nothing Light",
        fullTitle = "Nothing OS Light",
        subtitle = "Matte ceramic hardware, dot-matrix & red signals"
    ),
    OAT_LIGHT(
        displayLabel = "Rice Paper",
        fullTitle = "Rice Paper",
        subtitle = "Ivory, cinnabar and cobalt"
    );

    val isNothingFamily: Boolean
        get() = this == NOTHING || this == NOTHING_LIGHT

    fun next(): ThemeMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    fun isCandyLight(systemDark: Boolean): Boolean = this == OAT_LIGHT || this == NOTHING_LIGHT

    companion object {
        fun fromStored(raw: String?): ThemeMode = when (raw?.trim()?.uppercase()) {
            "ESPRESSO_DARK", "NOIR", "DARK" -> ESPRESSO_DARK
            "DOOMSDAY" -> DOOMSDAY
            "NARUTO" -> NARUTO
            "DUNE" -> DUNE
            "LOTR" -> LOTR
            "INCEPTION" -> INCEPTION
            "NOTHING", "NOTHING_DARK", "NOTHING_OS" -> NOTHING
            "NOTHING_LIGHT" -> NOTHING_LIGHT
            "OAT_LIGHT", "LIGHT" -> OAT_LIGHT
            // Unknown or unset values default cleanly to Nothing OS Dark.
            else -> NOTHING
        }
    }
}

/**
 * Scoped Chat Conversation Window Theme ONLY (top chat bar, message feed, wallpaper, bubbles,
 * reply bar, and bottom composer). Defaults strictly to Midnight Carnival.
 */
enum class MorganChatTheme(
    val displayLabel: String,
    val subtitle: String
) {
    MIDNIGHT_CARNIVAL(
        displayLabel = "Golden Valley",
        subtitle = "Indigo mountains and golden light"
    ),
    ESPRESSO_DARK(
        displayLabel = "Storm Ink",
        subtitle = "Ink and vermilion"
    ),
    OAT_LIGHT(
        displayLabel = "Rice Paper",
        subtitle = "Ivory and cinnabar"
    ),
    SAKURA_DUSK(
        displayLabel = "Sakura Dusk",
        subtitle = "Twilight plum and soft blossom rose"
    ),
    MATCHA_PAPER(
        displayLabel = "Matcha Studio",
        subtitle = "Warm sage paper and forest ink"
    ),
    OCEAN_ABYSS(
        displayLabel = "Ocean Abyss",
        subtitle = "Deep sea glass and midnight teal"
    ),
    AMBER_VINYL(
        displayLabel = "Amber Vinyl",
        subtitle = "Warm espresso walnut and honey gold"
    ),
    NOTHING(
        displayLabel = "Nothing Dark",
        subtitle = "Extra dark OLED, dot-matrix & red signals"
    ),
    NOTHING_LIGHT(
        displayLabel = "Nothing Light",
        subtitle = "Matte ceramic paper, dot-matrix & red signals"
    );

    val isLight: Boolean
        get() = this == OAT_LIGHT || this == MATCHA_PAPER || this == NOTHING_LIGHT

    fun next(): MorganChatTheme = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromStored(raw: String?): MorganChatTheme = when (raw?.trim()?.uppercase()) {
            "MIDNIGHT_CARNIVAL" -> MIDNIGHT_CARNIVAL
            "ESPRESSO_DARK", "DARK" -> ESPRESSO_DARK
            "OAT_LIGHT", "LIGHT" -> OAT_LIGHT
            "SAKURA_DUSK" -> SAKURA_DUSK
            "MATCHA_PAPER" -> MATCHA_PAPER
            "OCEAN_ABYSS" -> OCEAN_ABYSS
            "AMBER_VINYL" -> AMBER_VINYL
            "NOTHING", "NOTHING_DARK", "NOTHING_OS" -> NOTHING
            "NOTHING_LIGHT" -> NOTHING_LIGHT
            else -> NOTHING
        }
    }
}

enum class AccentPalette(val label: String) {
    NOIR_GRADIENT("Signature"),
    EMERALD("Emerald"),
    OCEAN("Ocean"),
    ROSE("Rose"),
    VIOLET("Violet"),
    DYNAMIC("Dynamic")
}

enum class ChatWallpaper(val label: String) {
    CRIMSON_NOIR("Crimson Noir"),
    MIDNIGHT_INK("Midnight Ink"),
    VIOLET_HAZE("Violet Haze"),
    CLEAN_MINIMAL("Clean");

    fun next(): ChatWallpaper {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

object HeaderArtworkModes {
    const val AUTO = "AUTO"
    const val DEFAULT_ANIMATED = "DEFAULT"
    const val PHOTO_PREFIX = "PHOTO:"
    const val ASSET_PREFIX = "ASSET:"

    fun photoKey(index: Int): String = "$PHOTO_PREFIX$index"
    fun assetKey(fileName: String): String = "$ASSET_PREFIX$fileName"
}

data class ThemeSettings(
    val themeMode: ThemeMode = ThemeMode.NOTHING,
    val chatTheme: MorganChatTheme = MorganChatTheme.NOTHING,
    val chatThemeOverridesGlobal: Boolean = false,
    val accentPalette: AccentPalette = AccentPalette.NOIR_GRADIENT,
    val oledPureBlack: Boolean = true,
    val chatWallpaper: ChatWallpaper = ChatWallpaper.CLEAN_MINIMAL,
    val headerArtworkMode: String = HeaderArtworkModes.AUTO,
    val showGlyphStrip: Boolean = true,
    val glyphAutoCycle: Boolean = true
) {
    /**
     * Resolves the active chat conversation theme. When Nothing OS Dark or Light is selected
     * globally, chats automatically inherit the matching Nothing OS chat theme unless the user
     * explicitly picked a standalone override.
     */
    val effectiveChatTheme: MorganChatTheme
        get() = when {
            themeMode == ThemeMode.NOTHING && !chatThemeOverridesGlobal -> MorganChatTheme.NOTHING
            themeMode == ThemeMode.NOTHING_LIGHT && !chatThemeOverridesGlobal -> MorganChatTheme.NOTHING_LIGHT
            else -> chatTheme
        }
}

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "morgan_theme_prefs")

class ThemePreferences(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode_v2")
    private val chatThemeKey = stringPreferencesKey("morgan_chat_theme")
    private val chatThemeOverridesGlobalKey = booleanPreferencesKey("chat_theme_overrides_global_v1")
    private val accentPaletteKey = stringPreferencesKey("accent_palette")
    private val oledPureBlackKey = booleanPreferencesKey("oled_pure_black")
    private val chatWallpaperKey = stringPreferencesKey("chat_wallpaper")
    private val headerArtworkModeKey = stringPreferencesKey("header_artwork_mode_v1")
    private val migratedDefaultToNothingKey = booleanPreferencesKey("migrated_default_to_nothing_v1")
    private val showGlyphStripKey = booleanPreferencesKey("show_glyph_strip_v1")
    private val glyphAutoCycleKey = booleanPreferencesKey("glyph_auto_cycle_v1")

    val settingsFlow: Flow<ThemeSettings> = context.applicationContext.themeDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            val rawGlobal = prefs[themeModeKey]
            val appMode = ThemeMode.fromStored(rawGlobal)
            val chatMode = MorganChatTheme.fromStored(prefs[chatThemeKey])
            val overridesGlobal = prefs[chatThemeOverridesGlobalKey] ?: false
            val accent = AccentPalette.entries.firstOrNull { it.name == prefs[accentPaletteKey] }
                ?: AccentPalette.NOIR_GRADIENT
            val oled = prefs[oledPureBlackKey] ?: false
            val wallpaper = ChatWallpaper.CLEAN_MINIMAL
            val headerMode = prefs[headerArtworkModeKey]?.takeIf { it.isNotBlank() } ?: HeaderArtworkModes.AUTO
            val showGlyph = prefs[showGlyphStripKey] ?: true
            val autoCycleGlyph = prefs[glyphAutoCycleKey] ?: true
            ThemeSettings(
                themeMode = appMode,
                chatTheme = chatMode,
                chatThemeOverridesGlobal = overridesGlobal,
                accentPalette = accent,
                oledPureBlack = oled,
                chatWallpaper = wallpaper,
                headerArtworkMode = headerMode,
                showGlyphStrip = showGlyph,
                glyphAutoCycle = autoCycleGlyph
            )
        }

    val themeModeFlow: Flow<ThemeMode> = settingsFlow.map { it.themeMode }
    val chatThemeFlow: Flow<MorganChatTheme> = settingsFlow.map { it.effectiveChatTheme }

    /**
     * One-time automatic migration: phones that previously saved "MIDNIGHT_CARNIVAL" or legacy
     * "DARK" in the global theme key are immediately reset & persisted to ESPRESSO_DARK while
     * preserving MIDNIGHT_CARNIVAL as the default scoped Chat Window theme.
     */
    suspend fun migrateStaleGlobalThemeIfNeeded() {
        context.applicationContext.themeDataStore.edit { prefs ->
            val rawGlobal = prefs[themeModeKey]
            val migratedNothing = prefs[migratedDefaultToNothingKey] ?: false
            if (!migratedNothing) {
                prefs[migratedDefaultToNothingKey] = true
                // One-time idempotent migration: move unset or legacy factory defaults to Nothing OS Dark.
                val wasFactoryDefault = rawGlobal == null ||
                    rawGlobal.equals("DOOMSDAY", ignoreCase = true) ||
                    rawGlobal.equals("MIDNIGHT_CARNIVAL", ignoreCase = true) ||
                    rawGlobal.equals("DARK", ignoreCase = true) ||
                    ThemeMode.entries.none { it.name == rawGlobal }
                if (wasFactoryDefault) {
                    prefs[themeModeKey] = ThemeMode.NOTHING.name
                    prefs[chatThemeKey] = MorganChatTheme.NOTHING.name
                    prefs[chatThemeOverridesGlobalKey] = false
                }
            } else if (rawGlobal == null ||
                rawGlobal.equals("MIDNIGHT_CARNIVAL", ignoreCase = true) ||
                rawGlobal.equals("DARK", ignoreCase = true) ||
                ThemeMode.entries.none { it.name == rawGlobal }
            ) {
                prefs[themeModeKey] = ThemeMode.fromStored(rawGlobal).name
            }
            if (prefs[chatThemeKey] == null) {
                prefs[chatThemeKey] = MorganChatTheme.NOTHING.name
            }
        }
    }

    suspend fun resetToDefaultNothingOs() {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[themeModeKey] = ThemeMode.NOTHING.name
            prefs[chatThemeKey] = MorganChatTheme.NOTHING.name
            prefs[chatThemeOverridesGlobalKey] = false
            prefs[headerArtworkModeKey] = HeaderArtworkModes.AUTO
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[themeModeKey] = mode.name
            if (mode.isNothingFamily) {
                // Auto-apply matching Nothing OS theme to chats while preserving any standalone choice.
                prefs[chatThemeOverridesGlobalKey] = false
            }
        }
    }

    suspend fun setChatTheme(chatTheme: MorganChatTheme) {
        context.applicationContext.themeDataStore.edit { prefs ->
            val activeGlobal = ThemeMode.fromStored(prefs[themeModeKey])
            if (activeGlobal.isNothingFamily) {
                val syncedChat = if (activeGlobal == ThemeMode.NOTHING_LIGHT) {
                    MorganChatTheme.NOTHING_LIGHT
                } else {
                    MorganChatTheme.NOTHING
                }
                if (chatTheme == syncedChat) {
                    prefs[chatThemeOverridesGlobalKey] = false
                } else {
                    prefs[chatThemeKey] = chatTheme.name
                    prefs[chatThemeOverridesGlobalKey] = true
                }
            } else {
                prefs[chatThemeKey] = chatTheme.name
                prefs[chatThemeOverridesGlobalKey] = false
            }
        }
    }

    suspend fun clearChatThemeOverride() {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[chatThemeOverridesGlobalKey] = false
        }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[accentPaletteKey] = palette.name
        }
    }

    suspend fun setOledPureBlack(enabled: Boolean) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[oledPureBlackKey] = enabled
        }
    }

    suspend fun setChatWallpaper(wallpaper: ChatWallpaper) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[chatWallpaperKey] = wallpaper.name
        }
    }

    suspend fun setHeaderArtworkMode(mode: String) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[headerArtworkModeKey] = mode.ifBlank { HeaderArtworkModes.AUTO }
        }
    }

    suspend fun setShowGlyphStrip(enabled: Boolean) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[showGlyphStripKey] = enabled
        }
    }

    suspend fun setGlyphAutoCycle(enabled: Boolean) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[glyphAutoCycleKey] = enabled
        }
    }
}
