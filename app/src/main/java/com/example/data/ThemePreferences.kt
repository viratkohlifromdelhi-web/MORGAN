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
 * Modals, and Super Admin Console). Strictly limited to Espresso Dark (default) and Oat Paper Light.
 * Midnight Carnival is intentionally excluded from global App Theme.
 */
enum class ThemeMode(val displayLabel: String) {
    ESPRESSO_DARK("Espresso Dark"),
    OAT_LIGHT("Oat Paper Light");

    fun next(): ThemeMode = when (this) {
        ESPRESSO_DARK -> OAT_LIGHT
        OAT_LIGHT -> ESPRESSO_DARK
    }

    fun isCandyLight(systemDark: Boolean): Boolean = this == OAT_LIGHT

    companion object {
        fun fromStored(raw: String?): ThemeMode = when (raw?.trim()?.uppercase()) {
            "OAT_LIGHT", "LIGHT" -> OAT_LIGHT
            // Automatically snaps stale "MIDNIGHT_CARNIVAL" or legacy "DARK" back to ESPRESSO_DARK
            else -> ESPRESSO_DARK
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
        displayLabel = "Midnight Carnival",
        subtitle = "Ocean blue, neon mint & carnival art"
    ),
    ESPRESSO_DARK(
        displayLabel = "Espresso Dark",
        subtitle = "Warm charcoal & terracotta"
    ),
    OAT_LIGHT(
        displayLabel = "Oat Paper Light",
        subtitle = "Warm oat paper & deep matcha"
    );

    fun next(): MorganChatTheme = when (this) {
        MIDNIGHT_CARNIVAL -> ESPRESSO_DARK
        ESPRESSO_DARK -> OAT_LIGHT
        OAT_LIGHT -> MIDNIGHT_CARNIVAL
    }

    companion object {
        fun fromStored(raw: String?): MorganChatTheme = when (raw?.trim()?.uppercase()) {
            "ESPRESSO_DARK", "DARK" -> ESPRESSO_DARK
            "OAT_LIGHT", "LIGHT" -> OAT_LIGHT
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
    val themeMode: ThemeMode = ThemeMode.ESPRESSO_DARK,
    val chatTheme: MorganChatTheme = MorganChatTheme.MIDNIGHT_CARNIVAL,
    val accentPalette: AccentPalette = AccentPalette.NOIR_GRADIENT,
    val oledPureBlack: Boolean = false,
    val chatWallpaper: ChatWallpaper = ChatWallpaper.CLEAN_MINIMAL,
    val headerArtworkMode: String = HeaderArtworkModes.AUTO
)

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "morgan_theme_prefs")

class ThemePreferences(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode_v2")
    private val chatThemeKey = stringPreferencesKey("morgan_chat_theme")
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
            val accent = AccentPalette.entries.firstOrNull { it.name == prefs[accentPaletteKey] }
                ?: AccentPalette.NOIR_GRADIENT
            val oled = prefs[oledPureBlackKey] ?: false
            val wallpaper = ChatWallpaper.CLEAN_MINIMAL
            val headerMode = prefs[headerArtworkModeKey]?.takeIf { it.isNotBlank() } ?: HeaderArtworkModes.AUTO
            ThemeSettings(
                themeMode = appMode,
                chatTheme = chatMode,
                accentPalette = accent,
                oledPureBlack = oled,
                chatWallpaper = wallpaper,
                headerArtworkMode = headerMode
            )
        }

    val themeModeFlow: Flow<ThemeMode> = settingsFlow.map { it.themeMode }
    val chatThemeFlow: Flow<MorganChatTheme> = settingsFlow.map { it.chatTheme }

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
        }
    }

    suspend fun setChatTheme(chatTheme: MorganChatTheme) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[chatThemeKey] = chatTheme.name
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
