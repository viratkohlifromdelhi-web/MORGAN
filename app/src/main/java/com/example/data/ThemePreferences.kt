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

enum class ThemeMode(val displayLabel: String) {
    DARK("Espresso Dark"),                 // Warm Editorial Dark (Default)
    LIGHT("Oat Paper Light"),              // Editorial Daylight
    MIDNIGHT_CARNIVAL("Midnight Carnival"),// Deep Slate-Teal, Mint & Doodle Wallpaper
    SYSTEM("System");

    fun next(): ThemeMode = when (this) {
        DARK -> LIGHT
        LIGHT -> MIDNIGHT_CARNIVAL
        MIDNIGHT_CARNIVAL -> DARK
        SYSTEM -> DARK
    }

    fun isCandyLight(systemDark: Boolean): Boolean = when (this) {
        DARK -> false
        LIGHT -> true
        MIDNIGHT_CARNIVAL -> false
        SYSTEM -> !systemDark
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

data class ThemeSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPalette: AccentPalette = AccentPalette.NOIR_GRADIENT,
    val oledPureBlack: Boolean = false,
    val chatWallpaper: ChatWallpaper = ChatWallpaper.CRIMSON_NOIR
)

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "morgan_theme_prefs")

class ThemePreferences(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val accentPaletteKey = stringPreferencesKey("accent_palette")
    private val oledPureBlackKey = booleanPreferencesKey("oled_pure_black")
    private val chatWallpaperKey = stringPreferencesKey("chat_wallpaper")

    val settingsFlow: Flow<ThemeSettings> = context.applicationContext.themeDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
        val mode = ThemeMode.entries.firstOrNull { it.name == prefs[themeModeKey] } ?: ThemeMode.DARK
        val accent = AccentPalette.entries.firstOrNull { it.name == prefs[accentPaletteKey] } ?: AccentPalette.NOIR_GRADIENT
        val oled = prefs[oledPureBlackKey] ?: false
        val wallpaper = ChatWallpaper.entries.firstOrNull { it.name == prefs[chatWallpaperKey] } ?: ChatWallpaper.CRIMSON_NOIR
        ThemeSettings(
            themeMode = mode,
            accentPalette = accent,
            oledPureBlack = oled,
            chatWallpaper = wallpaper
        )
    }

    val themeModeFlow: Flow<ThemeMode> = settingsFlow.map { it.themeMode }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[themeModeKey] = mode.name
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
}
