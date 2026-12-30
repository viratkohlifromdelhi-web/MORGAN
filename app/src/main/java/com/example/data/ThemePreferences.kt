package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

enum class SurfaceStyle(
    val displayLabel: String,
    val subtitle: String = ""
) {
    OLED_MATTE("OLED Matte", "Deep pure black & hairline tiles"),
    LUCENT_FROSTED("Lucent Frosted", "Translucent tinted glass layers"),
    HARDWARE_GRID("Hardware Grid", "Exposed technical dot-matrix");

    companion object {
        fun fromStored(raw: String?): SurfaceStyle =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: OLED_MATTE
    }
}

enum class AccentMode(
    val displayLabel: String,
    val subtitle: String = ""
) {
    NOTHING_RED("Nothing Red", "Signature #D71921 live signal"),
    MONO_PURE("Mono Pure", "Zero-chroma graphite & white"),
    WALLPAPER_ADAPTIVE("Adaptive", "Wallpaper-aware accent tint"),
    SIGNAL_AMBER("Signal Amber", "Warm industrial #F59E0B"),
    CYBER_MINT("Cyber Mint", "Crisp telemetry #2DD4BF"),
    INDUSTRIAL_BLUE("Industrial Blue", "Precision cobalt #3B82F6");

    companion object {
        fun fromStored(raw: String?): AccentMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NOTHING_RED
    }
}

enum class DisplayFontPreset(
    val displayLabel: String,
    val subtitle: String = ""
) {
    DOT_MATRIX("Dot-Matrix", "Doto hardware display"),
    MICROGRAPHICS("Micrographics", "Geist Mono technical readouts"),
    CLEAN_GEIST("Clean Geist", "Minimal geometric sans"),
    GOOEY_PLAYFUL("Gooey Playful", "Bold rounded display numerals");

    companion object {
        fun fromStored(raw: String?): DisplayFontPreset =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: DOT_MATRIX
    }
}

enum class TextureIntensity(
    val displayLabel: String,
    val subtitle: String = ""
) {
    OFF("Off", "Flat zero-grain canvas"),
    SUBTLE("Subtle", "Whisper micro-dot texture"),
    TACTILE("Tactile", "Crisp machined paper & grid");

    companion object {
        fun fromStored(raw: String?): TextureIntensity =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SUBTLE
    }
}

enum class BubbleStyle(
    val displayLabel: String,
    val subtitle: String = ""
) {
    COMPACT_HARDWARE("Hardware", "Crisp bevel & compact radius"),
    ROUNDED_PILL("Rounded Pill", "Soft full-radius chat pills"),
    EDITORIAL_MINIMAL("Editorial", "Quiet minimal hairline bubbles");

    companion object {
        fun fromStored(raw: String?): BubbleStyle =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: COMPACT_HARDWARE
    }
}

enum class GlyphPatternPreset(
    val displayLabel: String,
    val subtitle: String = ""
) {
    AUTO("Auto", "Reacts to live calls & alerts"),
    MINIMAL_DOT("Minimal Dot", "Single calm hardware pulse"),
    MATRIX_WAVE("Matrix Wave", "Subtle dot-matrix shimmer"),
    OFF("Off", "Static monochrome strip");

    companion object {
        fun fromStored(raw: String?): GlyphPatternPreset =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
    }
}

object ChatBackdropIds {
    const val THEME_DEFAULT = "theme_default"
    const val BLUEPRINT = "blueprint"
    const val LINEN = "linen"
    const val TOPO = "topo"
    const val ARCADE_GRID = "arcade_grid"
    const val AURORA = "aurora"
    const val CUSTOM_PHOTO = "custom_photo"

    val all: List<String> = listOf(
        THEME_DEFAULT,
        BLUEPRINT,
        LINEN,
        TOPO,
        ARCADE_GRID,
        AURORA,
        CUSTOM_PHOTO
    )
}

@Immutable
data class AppearanceStudioPrefs(
    val surfaceStyle: SurfaceStyle = SurfaceStyle.OLED_MATTE,
    val accentMode: AccentMode = AccentMode.NOTHING_RED,
    val displayFontPreset: DisplayFontPreset = DisplayFontPreset.DOT_MATRIX,
    val textureIntensity: TextureIntensity = TextureIntensity.SUBTLE,
    val chatBackdropId: String = ChatBackdropIds.THEME_DEFAULT,
    val customPhotoUri: String = "",
    val customPhotoDim: Float = 0.55f,
    val perChatBackdrops: Map<String, String> = emptyMap(),
    val bubbleStyle: BubbleStyle = BubbleStyle.COMPACT_HARDWARE,
    val glyphPattern: GlyphPatternPreset = GlyphPatternPreset.AUTO,
    val glyphIntensity: Float = 0.85f
) {
    fun resolveBackdropForChat(chatId: String?): String =
        chatId?.let { perChatBackdrops[it] }?.takeIf { it.isNotBlank() } ?: chatBackdropId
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
    val glyphAutoSwitchMode: Boolean = true,
    val appearanceStudio: AppearanceStudioPrefs = AppearanceStudioPrefs()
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

internal fun encodeBackdropMap(map: Map<String, String>): String {
    if (map.isEmpty()) return ""
    fun esc(s: String): String = s.replace("%", "%25").replace("=", "%3D").replace("\n", "%0A")
    return map.entries.joinToString("\n") { (k, v) -> "${esc(k)}=${esc(v)}" }
}

internal fun decodeBackdropMap(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    fun unesc(s: String): String = s.replace("%0A", "\n").replace("%3D", "=").replace("%25", "%")
    val out = LinkedHashMap<String, String>()
    raw.split('\n').forEach { line ->
        val idx = line.indexOf('=')
        if (idx > 0) {
            val k = unesc(line.substring(0, idx))
            val v = unesc(line.substring(idx + 1))
            if (k.isNotBlank() && v.isNotBlank()) {
                out[k] = v
            }
        }
    }
    return out
}

class ThemePreferences(private val context: Context) {
    companion object {
        private val _liveAppearanceStudioFlow = MutableStateFlow(AppearanceStudioPrefs())
        val liveAppearanceStudioFlow: StateFlow<AppearanceStudioPrefs> =
            _liveAppearanceStudioFlow.asStateFlow()
    }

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

    // Appearance Studio keys
    private val studioSurfaceStyleKey = stringPreferencesKey("studio_surface_style_v1")
    private val studioAccentModeKey = stringPreferencesKey("studio_accent_mode_v1")
    private val studioDisplayFontKey = stringPreferencesKey("studio_display_font_v1")
    private val studioTextureIntensityKey = stringPreferencesKey("studio_texture_intensity_v1")
    private val studioChatBackdropIdKey = stringPreferencesKey("studio_chat_backdrop_id_v1")
    private val studioCustomPhotoUriKey = stringPreferencesKey("studio_custom_photo_uri_v1")
    private val studioCustomPhotoDimKey = floatPreferencesKey("studio_custom_photo_dim_v1")
    private val studioPerChatBackdropsKey = stringPreferencesKey("studio_per_chat_backdrops_v1")
    private val studioBubbleStyleKey = stringPreferencesKey("studio_bubble_style_v1")
    private val studioGlyphPatternKey = stringPreferencesKey("studio_glyph_pattern_v1")
    private val studioGlyphIntensityKey = floatPreferencesKey("studio_glyph_intensity_v1")

    private fun readAppearanceStudio(prefs: Preferences): AppearanceStudioPrefs = AppearanceStudioPrefs(
        surfaceStyle = SurfaceStyle.fromStored(prefs[studioSurfaceStyleKey]),
        accentMode = AccentMode.fromStored(prefs[studioAccentModeKey]),
        displayFontPreset = DisplayFontPreset.fromStored(prefs[studioDisplayFontKey]),
        textureIntensity = TextureIntensity.fromStored(prefs[studioTextureIntensityKey]),
        chatBackdropId = prefs[studioChatBackdropIdKey]?.takeIf { it.isNotBlank() }
            ?: ChatBackdropIds.THEME_DEFAULT,
        customPhotoUri = prefs[studioCustomPhotoUriKey].orEmpty(),
        customPhotoDim = (prefs[studioCustomPhotoDimKey] ?: 0.55f).coerceIn(0f, 1f),
        perChatBackdrops = decodeBackdropMap(prefs[studioPerChatBackdropsKey]),
        bubbleStyle = BubbleStyle.fromStored(prefs[studioBubbleStyleKey]),
        glyphPattern = GlyphPatternPreset.fromStored(prefs[studioGlyphPatternKey]),
        glyphIntensity = (prefs[studioGlyphIntensityKey] ?: 0.85f).coerceIn(0f, 1f)
    )

    private fun writeAppearanceStudio(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        studio: AppearanceStudioPrefs
    ) {
        prefs[studioSurfaceStyleKey] = studio.surfaceStyle.name
        prefs[studioAccentModeKey] = studio.accentMode.name
        prefs[studioDisplayFontKey] = studio.displayFontPreset.name
        prefs[studioTextureIntensityKey] = studio.textureIntensity.name
        prefs[studioChatBackdropIdKey] = studio.chatBackdropId.ifBlank { ChatBackdropIds.THEME_DEFAULT }
        prefs[studioCustomPhotoUriKey] = studio.customPhotoUri
        prefs[studioCustomPhotoDimKey] = studio.customPhotoDim.coerceIn(0f, 1f)
        prefs[studioPerChatBackdropsKey] = encodeBackdropMap(studio.perChatBackdrops)
        prefs[studioBubbleStyleKey] = studio.bubbleStyle.name
        prefs[studioGlyphPatternKey] = studio.glyphPattern.name
        prefs[studioGlyphIntensityKey] = studio.glyphIntensity.coerceIn(0f, 1f)
    }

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
            val studio = readAppearanceStudio(prefs)
            _liveAppearanceStudioFlow.value = studio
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
                glyphAutoSwitchMode = autoSwitchMode,
                appearanceStudio = studio
            )
        }

    val themeModeFlow: Flow<ThemeMode> = settingsFlow.map { it.themeMode }
    val chatThemeFlow: Flow<MorganChatTheme> = settingsFlow.map { it.effectiveChatTheme }
    val appearanceStudioFlow: Flow<AppearanceStudioPrefs> = settingsFlow.map { it.appearanceStudio }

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

    suspend fun updateAppearanceStudio(transform: (AppearanceStudioPrefs) -> AppearanceStudioPrefs) {
        context.applicationContext.themeDataStore.edit { prefs ->
            val updated = transform(readAppearanceStudio(prefs))
            writeAppearanceStudio(prefs, updated)
            _liveAppearanceStudioFlow.value = updated
        }
    }

    suspend fun updateAppearanceStudio(prefs: AppearanceStudioPrefs) {
        context.applicationContext.themeDataStore.edit { store ->
            writeAppearanceStudio(store, prefs)
            _liveAppearanceStudioFlow.value = prefs
        }
    }

    suspend fun setPerChatBackdrop(chatId: String, backdropId: String?) {
        if (chatId.isBlank()) return
        context.applicationContext.themeDataStore.edit { prefs ->
            val current = readAppearanceStudio(prefs)
            val nextMap = current.perChatBackdrops.toMutableMap()
            if (backdropId.isNullOrBlank()) {
                nextMap.remove(chatId)
            } else {
                nextMap[chatId] = backdropId
            }
            val updated = current.copy(perChatBackdrops = nextMap.toMap())
            writeAppearanceStudio(prefs, updated)
            _liveAppearanceStudioFlow.value = updated
        }
    }

    suspend fun resetAppearanceStudioToNothingDefault() {
        val defaults = AppearanceStudioPrefs()
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[themeModeKey] = ThemeMode.NOTHING.name
            prefs[chatThemeKey] = MorganChatTheme.NOTHING.name
            prefs[chatThemeOverridesGlobalKey] = false
            prefs[oledPureBlackKey] = true
            prefs[headerArtworkModeKey] = HeaderArtworkModes.AUTO
            prefs[showGlyphStripKey] = true
            prefs[glyphAutoCycleKey] = true
            writeAppearanceStudio(prefs, defaults)
            _liveAppearanceStudioFlow.value = defaults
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
