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
        displayLabel = "Nothing OS",
        fullTitle = "Nothing OS",
        subtitle = "Pure OLED black, dot-matrix & red dots"
    ),
    OAT_LIGHT(
        displayLabel = "Rice Paper",
        fullTitle = "Rice Paper",
        subtitle = "Ivory, cinnabar and cobalt"
    );

    fun next(): ThemeMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    fun isCandyLight(systemDark: Boolean): Boolean = this == OAT_LIGHT

    companion object {
        fun fromStored(raw: String?): ThemeMode = when (raw?.trim()?.uppercase()) {
            "ESPRESSO_DARK", "NOIR", "DARK" -> ESPRESSO_DARK
            "DOOMSDAY" -> DOOMSDAY
            "NARUTO" -> NARUTO
            "DUNE" -> DUNE
            "LOTR" -> LOTR
            "INCEPTION" -> INCEPTION
            "NOTHING" -> NOTHING
            "OAT_LIGHT", "LIGHT" -> OAT_LIGHT
            // Unknown or stale stored values safely resolve to the default Doomsday theme.
            else -> DOOMSDAY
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
        displayLabel = "Nothing OS",
        subtitle = "Pure OLED black, dot-matrix & red dots"
    );

    val isLight: Boolean
        get() = this == OAT_LIGHT || this == MATCHA_PAPER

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
            "NOTHING" -> NOTHING
            else -> MIDNIGHT_CARNIVAL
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
    val themeMode: ThemeMode = ThemeMode.DOOMSDAY,
    val chatTheme: MorganChatTheme = MorganChatTheme.MIDNIGHT_CARNIVAL,
    val chatThemeOverridesGlobal: Boolean = false,
    val accentPalette: AccentPalette = AccentPalette.NOIR_GRADIENT,
    val oledPureBlack: Boolean = false,
    val chatWallpaper: ChatWallpaper = ChatWallpaper.CLEAN_MINIMAL,
    val headerArtworkMode: String = HeaderArtworkModes.AUTO
) {
    /**
     * Resolves the active chat conversation theme. When Nothing OS is selected as the global app
     * theme, chats automatically inherit [MorganChatTheme.NOTHING] unless the user explicitly
     * picked a different chat theme override.
     */
    val effectiveChatTheme: MorganChatTheme
        get() = if (themeMode == ThemeMode.NOTHING && !chatThemeOverridesGlobal) {
            MorganChatTheme.NOTHING
        } else {
            chatTheme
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
            ThemeSettings(
                themeMode = appMode,
                chatTheme = chatMode,
                chatThemeOverridesGlobal = overridesGlobal,
                accentPalette = accent,
                oledPureBlack = oled,
                chatWallpaper = wallpaper,
                headerArtworkMode = headerMode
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
            if (rawGlobal == null ||
                rawGlobal.equals("MIDNIGHT_CARNIVAL", ignoreCase = true) ||
                rawGlobal.equals("DARK", ignoreCase = true) ||
                ThemeMode.entries.none { it.name == rawGlobal }
            ) {
                prefs[themeModeKey] = ThemeMode.fromStored(rawGlobal).name
            }
            if (prefs[chatThemeKey] == null) {
                prefs[chatThemeKey] = MorganChatTheme.MIDNIGHT_CARNIVAL.name
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[themeModeKey] = mode.name
            if (mode == ThemeMode.NOTHING) {
                // Auto-apply Nothing OS to chats while preserving the user's standalone chat theme
                // so switching back to another app theme restores it cleanly.
                prefs[chatThemeOverridesGlobalKey] = false
            }
        }
    }

    suspend fun setChatTheme(chatTheme: MorganChatTheme) {
        context.applicationContext.themeDataStore.edit { prefs ->
            val activeGlobal = ThemeMode.fromStored(prefs[themeModeKey])
            if (activeGlobal == ThemeMode.NOTHING) {
                if (chatTheme == MorganChatTheme.NOTHING) {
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
}
