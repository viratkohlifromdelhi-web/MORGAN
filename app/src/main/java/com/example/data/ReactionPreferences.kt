package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.BreakIterator

/**
 * Persists user-customized 6-slot emoji reaction panels for both Chat long-press menus
 * and in-game quick reaction trays. Defaults exactly match the original built-in panels.
 */
object ReactionPreferences {

    private const val PREFS_NAME = "morgan_reaction_prefs"
    private const val KEY_CHAT_EMOJIS = "custom_chat_emojis"
    private const val KEY_GAME_EMOJIS = "custom_game_emojis"
    private const val SEPARATOR = "\u001F"
    const val SLOT_COUNT = 6

    val DEFAULT_CHAT_EMOJIS: List<String> = listOf("❤️", "😂", "🔥", "😮", "😢", "🙏")
    val DEFAULT_GAME_EMOJIS: List<String> = listOf("🙏", "🔥", "💀", "😂", "😤", "👏")

    val CURATED_EMOJI_GROUPS: List<Pair<String, List<String>>> = listOf(
        "Favorites" to listOf(
            "❤️", "😂", "🔥", "😮", "😢", "🙏",
            "👍", "👎", "😍", "🥺", "😭", "🥰"
        ),
        "Game & Hype" to listOf(
            "💀", "😤", "👏", "🎉", "🏆", "⚡",
            "💥", "👑", "🎯", "🎲", "💣", "🤡"
        ),
        "Moods & Vibes" to listOf(
            "🤣", "😎", "🤯", "😱", "🤔", "🙄",
            "😏", "🫡", "🥲", "😡", "🥶", "🫣"
        ),
        "Bonus & Sports" to listOf(
            "✨", "💯", "🙌", "🤝", "💔", "👀",
            "⚽", "🧤", "🚀", "🍿", "🫶", "😈"
        )
    )

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _chatEmojis = MutableStateFlow(DEFAULT_CHAT_EMOJIS)
    val chatEmojis: StateFlow<List<String>> = _chatEmojis.asStateFlow()

    private val _gameEmojis = MutableStateFlow(DEFAULT_GAME_EMOJIS)
    val gameEmojis: StateFlow<List<String>> = _gameEmojis.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = runCatching {
                context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }.getOrNull() ?: return
            prefs = sp
            _chatEmojis.value = decodeOrDefault(sp.getString(KEY_CHAT_EMOJIS, null), DEFAULT_CHAT_EMOJIS)
            _gameEmojis.value = decodeOrDefault(sp.getString(KEY_GAME_EMOJIS, null), DEFAULT_GAME_EMOJIS)
        }
    }

    fun setChatEmojiAt(index: Int, rawEmoji: String, context: Context? = null) {
        context?.let(::init)
        val clean = firstGrapheme(rawEmoji) ?: return
        if (index !in 0 until SLOT_COUNT) return
        val next = _chatEmojis.value.toMutableList().apply { this[index] = clean }
        _chatEmojis.value = next
        persist(KEY_CHAT_EMOJIS, next)
    }

    fun setGameEmojiAt(index: Int, rawEmoji: String, context: Context? = null) {
        context?.let(::init)
        val clean = firstGrapheme(rawEmoji) ?: return
        if (index !in 0 until SLOT_COUNT) return
        val next = _gameEmojis.value.toMutableList().apply { this[index] = clean }
        _gameEmojis.value = next
        persist(KEY_GAME_EMOJIS, next)
    }

    fun resetChatEmojis(context: Context? = null) {
        context?.let(::init)
        _chatEmojis.value = DEFAULT_CHAT_EMOJIS
        persist(KEY_CHAT_EMOJIS, DEFAULT_CHAT_EMOJIS)
    }

    fun resetGameEmojis(context: Context? = null) {
        context?.let(::init)
        _gameEmojis.value = DEFAULT_GAME_EMOJIS
        persist(KEY_GAME_EMOJIS, DEFAULT_GAME_EMOJIS)
    }

    /**
     * Extracts the first visible Unicode grapheme cluster so compound emojis (❤️, 🫶, skin tones)
     * stay intact while preventing users from pasting multi-word strings into reaction slots.
     */
    fun firstGrapheme(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val iter = BreakIterator.getCharacterInstance()
        iter.setText(trimmed)
        val start = iter.first()
        val end = iter.next()
        if (start == BreakIterator.DONE || end == BreakIterator.DONE) return null
        return trimmed.substring(start, end).takeIf { it.isNotBlank() }
    }

    private fun decodeOrDefault(raw: String?, fallback: List<String>): List<String> {
        if (raw.isNullOrBlank()) return fallback
        val parsed = raw.split(SEPARATOR).mapNotNull { firstGrapheme(it) }
        return if (parsed.size == SLOT_COUNT) parsed else fallback
    }

    private fun persist(key: String, emojis: List<String>) {
        prefs?.edit()?.putString(key, emojis.joinToString(SEPARATOR))?.apply()
    }
}
