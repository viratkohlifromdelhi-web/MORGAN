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
        subtitle = "Ceramic matte light, dot-matrix & red signals"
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
            // Unknown or unset values default cleanly to White Nothing OS (ceramic matte light).
            else -> NOTHING_LIGHT
        }
    }
}

/**
 * Scoped Chat Conversation Window Theme ONLY (top chat bar, message feed, wallpaper, bubbles,
 * reply bar, and bottom composer). Defaults strictly to White Nothing OS (`NOTHING_LIGHT`).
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
        subtitle = "Ceramic matte paper, dot-matrix & red signals"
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
            else -> NOTHING_LIGHT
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
    val themeMode: ThemeMode = ThemeMode.NOTHING_LIGHT,
    val chatTheme: MorganChatTheme = MorganChatTheme.NOTHING_LIGHT,
    val chatThemeOverridesGlobal: Boolean = false,
    val accentPalette: AccentPalette = AccentPalette.NOIR_GRADIENT,
    val oledPureBlack: Boolean = false,
    val chatWallpaper: ChatWallpaper = ChatWallpaper.CLEAN_MINIMAL,
    val headerArtworkMode: String = HeaderArtworkModes.AUTO,
    val showGlyphStrip: Boolean = true,
    val glyphAutoCycle: Boolean = true,
    val glyphGreetingOnOpen: Boolean = true,
    val glyphAutoSwitchMode: Boolean = true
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

internal data class ThemeMigrationDecision(
    val markWhiteMigrated: Boolean,
    val updatedThemeMode: String? = null,
    val updatedChatTheme: String? = null,
    val clearChatOverride: Boolean = false
)

/**
 * Pure idempotent migration decision for upgrading installs to the White Nothing OS factory default.
 * Once [alreadyMigratedWhite] is true, any explicit user theme selection (including Dark Nothing OS)
 * is strictly preserved.
 */
internal fun computeWhiteDefaultMigration(
    rawGlobal: String?,
    rawChat: String?,
    alreadyMigratedWhite: Boolean
): ThemeMigrationDecision {
    val trimmedGlobal = rawGlobal?.trim()
    val isKnownGlobal = trimmedGlobal != null &&
        ThemeMode.entries.any { it.name.equals(trimmedGlobal, ignoreCase = true) }
    var updatedGlobal: String? = null
    var updatedChat: String? = null
    var clearOverride = false

    if (!alreadyMigratedWhite) {
        val wasOldFactoryDefault = trimmedGlobal == null ||
            trimmedGlobal.equals("NOTHING", ignoreCase = true) ||
            trimmedGlobal.equals("DOOMSDAY", ignoreCase = true) ||
            trimmedGlobal.equals("MIDNIGHT_CARNIVAL", ignoreCase = true) ||
            trimmedGlobal.equals("DARK", ignoreCase = true) ||
            !isKnownGlobal
        if (wasOldFactoryDefault) {
            updatedGlobal = ThemeMode.NOTHING_LIGHT.name
            updatedChat = MorganChatTheme.NOTHING_LIGHT.name
            clearOverride = true
        }
    } else if (trimmedGlobal == null ||
        trimmedGlobal.equals("MIDNIGHT_CARNIVAL", ignoreCase = true) ||
        trimmedGlobal.equals("DARK", ignoreCase = true) ||
        !isKnownGlobal
    ) {
        updatedGlobal = ThemeMode.fromStored(trimmedGlobal).name
    }

    if (rawChat == null && updatedChat == null) {
        updatedChat = MorganChatTheme.NOTHING_LIGHT.name
    }

    return ThemeMigrationDecision(
        markWhiteMigrated = !alreadyMigratedWhite,
        updatedThemeMode = updatedGlobal,
        updatedChatTheme = updatedChat,
        clearChatOverride = clearOverride
    )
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
    private val migratedDefaultToNothingWhiteKey = booleanPreferencesKey("migrated_default_to_nothing_white_v1")
    private val showGlyphStripKey = booleanPreferencesKey("show_glyph_strip_v1")
    private val glyphAutoCycleKey = booleanPreferencesKey("glyph_auto_cycle_v1")
    private val glyphGreetingOnOpenKey = booleanPreferencesKey("glyph_greeting_on_open_v1")
    private val glyphAutoSwitchModeKey = booleanPreferencesKey("glyph_auto_switch_mode_v1")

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
            val greetingOnOpen = prefs[glyphGreetingOnOpenKey] ?: true
            val autoSwitchMode = prefs[glyphAutoSwitchModeKey] ?: true
            ThemeSettings(
                themeMode = appMode,
                chatTheme = chatMode,
                chatThemeOverridesGlobal = overridesGlobal,
                accentPalette = accent,
                oledPureBlack = oled,
                chatWallpaper = wallpaper,
                headerArtworkMode = headerMode,
                showGlyphStrip = showGlyph,
                glyphAutoCycle = autoCycleGlyph,
                glyphGreetingOnOpen = greetingOnOpen,
                glyphAutoSwitchMode = autoSwitchMode
            )
        }

    val themeModeFlow: Flow<ThemeMode> = settingsFlow.map { it.themeMode }
    val chatThemeFlow: Flow<MorganChatTheme> = settingsFlow.map { it.effectiveChatTheme }

    /**
     * One-time idempotent migration: moves unset or old factory defaults (`NOTHING`, `DOOMSDAY`,
     * `MIDNIGHT_CARNIVAL`, `DARK`, unknown) to White Nothing OS (`NOTHING_LIGHT`) once per install,
     * and thereafter strictly preserves any explicit user theme selection including Dark Nothing OS.
     */
    suspend fun migrateStaleGlobalThemeIfNeeded() {
        context.applicationContext.themeDataStore.edit { prefs ->
            val alreadyMigratedWhite = prefs[migratedDefaultToNothingWhiteKey] ?: false
            val decision = computeWhiteDefaultMigration(
                rawGlobal = prefs[themeModeKey],
                rawChat = prefs[chatThemeKey],
                alreadyMigratedWhite = alreadyMigratedWhite
            )
            if (decision.markWhiteMigrated) {
                prefs[migratedDefaultToNothingKey] = true
                prefs[migratedDefaultToNothingWhiteKey] = true
            }
            decision.updatedThemeMode?.let { prefs[themeModeKey] = it }
            decision.updatedChatTheme?.let { prefs[chatThemeKey] = it }
            if (decision.clearChatOverride) {
                prefs[chatThemeOverridesGlobalKey] = false
            }
        }
    }

    suspend fun resetToDefaultNothingOs() {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[themeModeKey] = ThemeMode.NOTHING_LIGHT.name
            prefs[chatThemeKey] = MorganChatTheme.NOTHING_LIGHT.name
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

    suspend fun setGlyphGreetingOnOpen(enabled: Boolean) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[glyphGreetingOnOpenKey] = enabled
        }
    }

    suspend fun setGlyphAutoSwitchMode(enabled: Boolean) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[glyphAutoSwitchModeKey] = enabled
        }
    }
}
