package com.example.ui.components

import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GifItem

enum class KineticStickerCategory(val label: String, val iconEmoji: String) {
    TRENDING("Trending", "🔥"),
    LUDO_BANTER("Ludo Banter", "🎲"),
    HYPE_LOVE("Hype & Love", "💖"),
    FUNNY_SAVAGE("Funny / Savage", "💀")
}

enum class KineticMotion {
    BOUNCE,
    PULSE,
    WIGGLE,
    FLOAT,
    SHIMMER_POP
}

@Immutable
data class KineticSticker(
    val id: String,
    val emoji: String,
    val headline: String,
    val subtitle: String,
    val category: KineticStickerCategory,
    val startColorHex: Long,
    val endColorHex: Long,
    val motion: KineticMotion,
    val tags: List<String> = emptyList()
) {
    val stickerUrl: String
        get() = "sticker://$id"

    fun toGifItem(): GifItem = GifItem(
        id = id,
        title = headline,
        url = stickerUrl,
        tags = tags + listOf(headline.lowercase(), subtitle.lowercase(), category.label.lowercase()),
        emojiBadge = emoji
    )
}

object KineticStickerPack {

    const val STICKER_SCHEME = "sticker://"

    /**
     * 40 curated animated kinetic reaction cards across 4 zero-key categories.
     */
    val all: List<KineticSticker> = listOf(
        // --- 1. TRENDING REACTIONS (10) ---
        KineticSticker(
            id = "gg_crown",
            emoji = "👑",
            headline = "GG!",
            subtitle = "PURE CLASS",
            category = KineticStickerCategory.TRENDING,
            startColorHex = 0xFF7B4BFF,
            endColorHex = 0xFFFF3D9A,
            motion = KineticMotion.BOUNCE,
            tags = listOf("gg", "win", "good game", "crown", "king")
        ),
        KineticSticker(
            id = "no_way_skull",
            emoji = "💀",
            headline = "NO WAY",
            subtitle = "ACTUALLY WILD",
            category = KineticStickerCategory.TRENDING,
            startColorHex = 0xFF1E1E2E,
            endColorHex = 0xFF5A31F4,
            motion = KineticMotion.WIGGLE,
            tags = listOf("no way", "dead", "skull", "shock", "omg", "lol")
        ),
        KineticSticker(
            id = "clutch_fire",
            emoji = "🔥",
            headline = "CLUTCH!",
            subtitle = "INSANE PLAY",
            category = KineticStickerCategory.TRENDING,
            startColorHex = 0xFFFF5500,
            endColorHex = 0xFFFFB800,
            motion = KineticMotion.PULSE,
            tags = listOf("clutch", "fire", "lit", "hot", "awesome")
        ),
        KineticSticker(
            id = "sheesh_bolt",
            emoji = "⚡",
            headline = "SHEESH",
            subtitle = "NEXT LEVEL",
            category = KineticStickerCategory.TRENDING,
            startColorHex = 0xFF00B4D8,
            endColorHex = 0xFF6C63FF,
            motion = KineticMotion.SHIMMER_POP,
            tags = listOf("sheesh", "fast", "electric", "cool", "wow")
        ),
        KineticSticker(
            id = "omw_rocket",
            emoji = "🚀",
            headline = "ON MY WAY",
            subtitle = "INCOMING",
            category = KineticStickerCategory.TRENDING,
            startColorHex = 0xFF0F2027,
            endColorHex = 0xFF2C5364,
            motion = KineticMotion.FLOAT,
            tags = listOf("omw", "rocket", "coming", "fast", "ship")
        ),
        KineticSticker(
            id = "lets_go_party",
            emoji = "🎉",
            headline = "LET'S GO!",
            subtitle = "HYPE MODE",
            category = KineticStickerCategory.TRENDING,
            startColorHex = 0xFFE91E63,
            endColorHex = 0xFFFF9800,
            motion = KineticMotion.BOUNCE,
            tags = listOf("lets go", "party", "celebrate", "yay", "win")
        ),
        KineticSticker(
            id = "mind_blown",
            emoji = "🤯",
            headline = "MIND BLOWN",
            subtitle = "WHAT?!",
            category = KineticStickerCategory.TRENDING,
            startColorHex = 0xFF6A11CB,
            endColorHex = 0xFF2575FC,
            motion = KineticMotion.PULSE,
            tags = listOf("mindblown", "shock", "crazy", "wow", "genius")
        ),
        KineticSticker(
            id = "big_facts",
            emoji = "💯",
            headline = "BIG FACTS",
            subtitle = "NO CAP",
            category = KineticStickerCategory.TRENDING,
            startColorHex = 0xFFD90429,
            endColorHex = 0xFFEF233C,
            motion = KineticMotion.SHIMMER_POP,
            tags = listOf("facts", "100", "true", "agree", "real")
        ),
        KineticSticker(
            id = "say_less",
            emoji = "🫡",
            headline = "SAY LESS",
            subtitle = "GOT YOU",
            category = KineticStickerCategory.TRENDING,
            startColorHex = 0xFF00875A,
            endColorHex = 0xFF00C896,
            motion = KineticMotion.FLOAT,
            tags = listOf("ok", "salute", "say less", "got it", "yes")
        ),
        KineticSticker(
            id = "vibe_check",
            emoji = "✨",
            headline = "PURE VIBE",
            subtitle = "IMMACULATE",
            category = KineticStickerCategory.TRENDING,
            startColorHex = 0xFF8E2DE2,
            endColorHex = 0xFF4A00E0,
            motion = KineticMotion.SHIMMER_POP,
            tags = listOf("vibe", "chill", "sparkle", "aesthetic", "nice")
        ),

        // --- 2. LUDO BANTER (10) ---
        KineticSticker(
            id = "six_again",
            emoji = "😭",
            headline = "6 AGAIN?!",
            subtitle = "HOW EVEN",
            category = KineticStickerCategory.LUDO_BANTER,
            startColorHex = 0xFFE53935,
            endColorHex = 0xFFFF7043,
            motion = KineticMotion.WIGGLE,
            tags = listOf("ludo", "6", "six", "dice", "lucky", "unfair")
        ),
        KineticSticker(
            id = "roll_six",
            emoji = "🎲",
            headline = "ROLL A 6!",
            subtitle = "LUCKY DICE",
            category = KineticStickerCategory.LUDO_BANTER,
            startColorHex = 0xFF2962FF,
            endColorHex = 0xFF00B0FF,
            motion = KineticMotion.BOUNCE,
            tags = listOf("ludo", "roll", "dice", "six", "luck")
        ),
        KineticSticker(
            id = "captured_boom",
            emoji = "💥",
            headline = "CAPTURED!",
            subtitle = "BACK TO BASE",
            category = KineticStickerCategory.LUDO_BANTER,
            startColorHex = 0xFFFF1744,
            endColorHex = 0xFFFF9100,
            motion = KineticMotion.PULSE,
            tags = listOf("ludo", "cut", "capture", "boom", "savage")
        ),
        KineticSticker(
            id = "why_me_cry",
            emoji = "🥺",
            headline = "WHY ME?!",
            subtitle = "SO CLOSE",
            category = KineticStickerCategory.LUDO_BANTER,
            startColorHex = 0xFF3949AB,
            endColorHex = 0xFF5E35B1,
            motion = KineticMotion.WIGGLE,
            tags = listOf("ludo", "why", "cry", "sad", "mercy")
        ),
        KineticSticker(
            id = "safe_star",
            emoji = "⭐",
            headline = "SAFE STAR!",
            subtitle = "UNTOUCHABLE",
            category = KineticStickerCategory.LUDO_BANTER,
            startColorHex = 0xFFFFA000,
            endColorHex = 0xFFFFD600,
            motion = KineticMotion.SHIMMER_POP,
            tags = listOf("ludo", "safe", "star", "shield")
        ),
        KineticSticker(
            id = "hurry_up",
            emoji = "⏱️",
            headline = "HURRY UP!",
            subtitle = "YOUR TURN",
            category = KineticStickerCategory.LUDO_BANTER,
            startColorHex = 0xFFFF6D00,
            endColorHex = 0xFFFF3D00,
            motion = KineticMotion.WIGGLE,
            tags = listOf("ludo", "hurry", "fast", "turn", "timer")
        ),
        KineticSticker(
            id = "triple_six",
            emoji = "😱",
            headline = "3× SIXES!",
            subtitle = "CURSED ROLL",
            category = KineticStickerCategory.LUDO_BANTER,
            startColorHex = 0xFF4A148C,
            endColorHex = 0xFFD500F9,
            motion = KineticMotion.PULSE,
            tags = listOf("ludo", "triple", "six", "penalty")
        ),
        KineticSticker(
            id = "home_run",
            emoji = "🏠",
            headline = "HOME SAFE!",
            subtitle = "BONUS ROLL",
            category = KineticStickerCategory.LUDO_BANTER,
            startColorHex = 0xFF00C853,
            endColorHex = 0xFF64DD17,
            motion = KineticMotion.BOUNCE,
            tags = listOf("ludo", "home", "win", "goal", "finish")
        ),
        KineticSticker(
            id = "rematch_trophy",
            emoji = "🏆",
            headline = "REMATCH!",
            subtitle = "RUN IT BACK",
            category = KineticStickerCategory.LUDO_BANTER,
            startColorHex = 0xFFF57F17,
            endColorHex = 0xFFFFAB00,
            motion = KineticMotion.FLOAT,
            tags = listOf("ludo", "rematch", "again", "trophy", "champ")
        ),
        KineticSticker(
            id = "dice_rigged",
            emoji = "🕵️",
            headline = "SUS DICE!",
            subtitle = "CHECK THAT",
            category = KineticStickerCategory.LUDO_BANTER,
            startColorHex = 0xFF263238,
            endColorHex = 0xFF546E7A,
            motion = KineticMotion.WIGGLE,
            tags = listOf("ludo", "sus", "rigged", "dice", "funny")
        ),

        // --- 3. HYPE & LOVE (10) ---
        KineticSticker(
            id = "love_this",
            emoji = "💖",
            headline = "LOVE THIS!",
            subtitle = "BIG HEART",
            category = KineticStickerCategory.HYPE_LOVE,
            startColorHex = 0xFFFF2E93,
            endColorHex = 0xFFFF758C,
            motion = KineticMotion.PULSE,
            tags = listOf("love", "heart", "sweet", "cute", "thanks")
        ),
        KineticSticker(
            id = "you_got_this",
            emoji = "💪",
            headline = "GOT THIS!",
            subtitle = "UNSTOPPABLE",
            category = KineticStickerCategory.HYPE_LOVE,
            startColorHex = 0xFF00B894,
            endColorHex = 0xFF00CEC9,
            motion = KineticMotion.BOUNCE,
            tags = listOf("hype", "strong", "support", "go", "motivate")
        ),
        KineticSticker(
            id = "main_character",
            emoji = "🌟",
            headline = "STAR VIBES",
            subtitle = "MAIN ENERGY",
            category = KineticStickerCategory.HYPE_LOVE,
            startColorHex = 0xFF833AB4,
            endColorHex = 0xFFFD1D1D,
            motion = KineticMotion.SHIMMER_POP,
            tags = listOf("star", "shine", "icon", "queen", "king")
        ),
        KineticSticker(
            id = "sending_hugs",
            emoji = "🫂",
            headline = "BIG HUG!",
            subtitle = "ALWAYS HERE",
            category = KineticStickerCategory.HYPE_LOVE,
            startColorHex = 0xFFFF6B6B,
            endColorHex = 0xFFFFA07A,
            motion = KineticMotion.FLOAT,
            tags = listOf("hug", "care", "warm", "friend", "love")
        ),
        KineticSticker(
            id = "chef_kiss",
            emoji = "🤌",
            headline = "PERFECTION",
            subtitle = "CHEF'S KISS",
            category = KineticStickerCategory.HYPE_LOVE,
            startColorHex = 0xFFD97706,
            endColorHex = 0xFFF59E0B,
            motion = KineticMotion.BOUNCE,
            tags = listOf("perfect", "chef", "kiss", "nice", "art")
        ),
        KineticSticker(
            id = "thank_you",
            emoji = "🙏",
            headline = "THANK YOU!",
            subtitle = "APPRECIATE IT",
            category = KineticStickerCategory.HYPE_LOVE,
            startColorHex = 0xFF6366F1,
            endColorHex = 0xFFA855F7,
            motion = KineticMotion.FLOAT,
            tags = listOf("thanks", "grateful", "please", "appreciate")
        ),
        KineticSticker(
            id = "applause_clap",
            emoji = "👏",
            headline = "BRAVO!",
            subtitle = "WELL PLAYED",
            category = KineticStickerCategory.HYPE_LOVE,
            startColorHex = 0xFF0EA5E9,
            endColorHex = 0xFF2563EB,
            motion = KineticMotion.BOUNCE,
            tags = listOf("clap", "bravo", "congrats", "nice", "good")
        ),
        KineticSticker(
            id = "coffee_vibe",
            emoji = "☕",
            headline = "COFFEE TIME",
            subtitle = "FRESH BREW",
            category = KineticStickerCategory.HYPE_LOVE,
            startColorHex = 0xFF6F4E37,
            endColorHex = 0xFFA67B5B,
            motion = KineticMotion.FLOAT,
            tags = listOf("coffee", "morning", "tea", "chill", "break")
        ),
        KineticSticker(
            id = "hey_wave",
            emoji = "👋",
            headline = "HEY THERE!",
            subtitle = "WHAT'S GOOD",
            category = KineticStickerCategory.HYPE_LOVE,
            startColorHex = 0xFF10B981,
            endColorHex = 0xFF34D399,
            motion = KineticMotion.WIGGLE,
            tags = listOf("hi", "hello", "hey", "wave", "greet")
        ),
        KineticSticker(
            id = "miss_you",
            emoji = "🫶",
            headline = "ALL LOVE",
            subtitle = "BEST CREW",
            category = KineticStickerCategory.HYPE_LOVE,
            startColorHex = 0xFFEC4899,
            endColorHex = 0xFF8B5CF6,
            motion = KineticMotion.PULSE,
            tags = listOf("love", "hands", "heart", "friends", "crew")
        ),

        // --- 4. FUNNY / SAVAGE (10) ---
        KineticSticker(
            id = "cooked_pan",
            emoji = "🍳",
            headline = "COOKED!",
            subtitle = "DONE FOR",
            category = KineticStickerCategory.FUNNY_SAVAGE,
            startColorHex = 0xFFEA580C,
            endColorHex = 0xFFDC2626,
            motion = KineticMotion.WIGGLE,
            tags = listOf("cooked", "roast", "savage", "done", "funny")
        ),
        KineticSticker(
            id = "rip_tomb",
            emoji = "🪦",
            headline = "R.I.P.",
            subtitle = "GONE TOO SOON",
            category = KineticStickerCategory.FUNNY_SAVAGE,
            startColorHex = 0xFF334155,
            endColorHex = 0xFF0F172A,
            motion = KineticMotion.FLOAT,
            tags = listOf("rip", "dead", "savage", "oof", "funny")
        ),
        KineticSticker(
            id = "crying_lol",
            emoji = "😂",
            headline = "LMAOOO",
            subtitle = "CAN'T BREATHE",
            category = KineticStickerCategory.FUNNY_SAVAGE,
            startColorHex = 0xFFF59E0B,
            endColorHex = 0xFFEF4444,
            motion = KineticMotion.BOUNCE,
            tags = listOf("lol", "lmao", "haha", "laugh", "funny")
        ),
        KineticSticker(
            id = "side_eye",
            emoji = "😒",
            headline = "SIDE EYE",
            subtitle = "BE SERIOUS",
            category = KineticStickerCategory.FUNNY_SAVAGE,
            startColorHex = 0xFF475569,
            endColorHex = 0xFF1E293B,
            motion = KineticMotion.WIGGLE,
            tags = listOf("side eye", "bruh", "really", "sus", "savage")
        ),
        KineticSticker(
            id = "emotional_dmg",
            emoji = "💔",
            headline = "EMOTIONAL",
            subtitle = "DAMAGE!",
            category = KineticStickerCategory.FUNNY_SAVAGE,
            startColorHex = 0xFFBE123C,
            endColorHex = 0xFF881337,
            motion = KineticMotion.PULSE,
            tags = listOf("emotional", "damage", "hurt", "oof", "savage")
        ),
        KineticSticker(
            id = "hold_up",
            emoji = "🤨",
            headline = "HOLD UP!",
            subtitle = "EXPLAIN THAT",
            category = KineticStickerCategory.FUNNY_SAVAGE,
            startColorHex = 0xFF7C3AED,
            endColorHex = 0xFF4C1D95,
            motion = KineticMotion.WIGGLE,
            tags = listOf("wait", "hold up", "sus", "what", "hmm")
        ),
        KineticSticker(
            id = "mic_drop",
            emoji = "🎤",
            headline = "MIC DROP!",
            subtitle = "CASE CLOSED",
            category = KineticStickerCategory.FUNNY_SAVAGE,
            startColorHex = 0xFF111827,
            endColorHex = 0xFF4F46E5,
            motion = KineticMotion.BOUNCE,
            tags = listOf("mic drop", "boom", "savage", "win", "boss")
        ),
        KineticSticker(
            id = "skill_issue",
            emoji = "🤡",
            headline = "SKILL ISSUE",
            subtitle = "TRY AGAIN",
            category = KineticStickerCategory.FUNNY_SAVAGE,
            startColorHex = 0xFFDB2777,
            endColorHex = 0xFF9333EA,
            motion = KineticMotion.WIGGLE,
            tags = listOf("skill issue", "clown", "roast", "savage", "ludo")
        ),
        KineticSticker(
            id = "popcorn_tea",
            emoji = "🍿",
            headline = "SPILL TEA",
            subtitle = "I'M WATCHING",
            category = KineticStickerCategory.FUNNY_SAVAGE,
            startColorHex = 0xFFCA8A04,
            endColorHex = 0xFFEA580C,
            motion = KineticMotion.FLOAT,
            tags = listOf("popcorn", "drama", "tea", "watching", "funny")
        ),
        KineticSticker(
            id = "nah_bro",
            emoji = "🙅",
            headline = "NAH BRO",
            subtitle = "NOT TODAY",
            category = KineticStickerCategory.FUNNY_SAVAGE,
            startColorHex = 0xFF991B1B,
            endColorHex = 0xFFB91C1C,
            motion = KineticMotion.PULSE,
            tags = listOf("nah", "nope", "no", "denied", "savage")
        )
    )

    private val byId: Map<String, KineticSticker> = all.associateBy { it.id }

    private val legacyAliases: Map<String, String> = mapOf(
        "celebrate" to "lets_go_party",
        "coffee" to "coffee_vibe",
        "fire" to "clutch_fire",
        "laugh" to "crying_lol",
        "thumbs" to "say_less",
        "heart" to "love_this",
        "think" to "hold_up",
        "rocket" to "omw_rocket",
        "clap" to "applause_clap",
        "wave" to "hey_wave",
        "mindblown" to "mind_blown",
        "chill" to "vibe_check"
    )

    fun byCategory(category: KineticStickerCategory): List<KineticSticker> =
        all.filter { it.category == category }

    fun search(query: String, category: KineticStickerCategory? = null): List<KineticSticker> {
        val pool = if (category != null) byCategory(category) else all
        val clean = query.trim().lowercase()
        if (clean.isEmpty()) return pool
        return pool.filter { s ->
            s.headline.lowercase().contains(clean) ||
                s.subtitle.lowercase().contains(clean) ||
                s.tags.any { it.contains(clean) } ||
                s.emoji.contains(clean)
        }
    }

    fun resolveByUrl(url: String?): KineticSticker? {
        if (url.isNullOrBlank()) return null
        if (!url.startsWith(STICKER_SCHEME)) return null
        val rawId = url.removePrefix(STICKER_SCHEME).substringBefore("|").trim()
        return byId[rawId] ?: legacyAliases[rawId]?.let { byId[it] }
    }

    fun isStickerWireText(text: String): Boolean = text.startsWith(STICKER_SCHEME)
}

/**
 * Rich animated kinetic sticker card rendered purely with Compose animations + Canvas sparkles.
 * Works 100% offline & keyless at 60/120 fps in chat bubbles, the GIF/Sticker picker, and Ludo HUD.
 */
@Composable
fun KineticStickerCard(
    sticker: KineticSticker,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "kinetic_${sticker.id}")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (sticker.motion) {
                    KineticMotion.BOUNCE -> 900
                    KineticMotion.PULSE -> 1050
                    KineticMotion.WIGGLE -> 780
                    KineticMotion.FLOAT -> 1400
                    KineticMotion.SHIMMER_POP -> 1250
                },
                easing = if (sticker.motion == KineticMotion.SHIMMER_POP) LinearEasing else EaseInOutSine
            ),
            repeatMode = if (sticker.motion == KineticMotion.SHIMMER_POP) RepeatMode.Restart else RepeatMode.Reverse
        ),
        label = "kinetic_phase"
    )


    val startColor = Color(sticker.startColorHex)
    val endColor = Color(sticker.endColorHex)
    val cornerRadius = if (compact) 16.dp else 20.dp

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
        shadowElevation = if (compact) 2.dp else 6.dp,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(cornerRadius))
                .background(Brush.linearGradient(listOf(startColor, endColor)))
        ) {
            // Subtle kinetic sparkle/glow backdrop on Canvas
            Canvas(modifier = Modifier.matchParentSize()) {
                val shimmerX = size.width * (0.15f + 0.7f * phase.value)
                drawCircle(
                    color = Color.White.copy(alpha = 0.13f),
                    radius = size.minDimension * 0.42f,
                    center = Offset(shimmerX, size.height * 0.24f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.minDimension * 0.26f,
                    center = Offset(size.width - shimmerX * 0.6f, size.height * 0.82f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (compact) 8.dp else 16.dp,
                        vertical = if (compact) 10.dp else 14.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = sticker.emoji,
                    fontSize = if (compact) 30.sp else 44.sp,
                    modifier = Modifier.graphicsLayer {
                        val p = phase.value
                        val emojiScale = when (sticker.motion) {
                            KineticMotion.PULSE -> 0.94f + p * 0.18f
                            KineticMotion.BOUNCE -> 0.96f + p * 0.10f
                            KineticMotion.SHIMMER_POP -> 0.97f + kotlin.math.sin(p * Math.PI).toFloat() * 0.12f
                            else -> 1f
                        }
                        val emojiTranslationY = when (sticker.motion) {
                            KineticMotion.BOUNCE -> -p * (if (compact) 6f else 10f)
                            KineticMotion.FLOAT -> (p - 0.5f) * (if (compact) 6f else 10f)
                            else -> 0f
                        }
                        val emojiRotation = when (sticker.motion) {
                            KineticMotion.WIGGLE -> (p - 0.5f) * 18f
                            KineticMotion.FLOAT -> (p - 0.5f) * 6f
                            else -> 0f
                        }
                        scaleX = emojiScale
                        scaleY = emojiScale
                        translationY = emojiTranslationY
                        rotationZ = emojiRotation
                    }
                )
                Spacer(modifier = Modifier.height(if (compact) 4.dp else 6.dp))
                Text(
                    text = sticker.headline,
                    style = if (compact) {
                        MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.4.sp
                        )
                    } else {
                        MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.6.sp
                        )
                    },
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!compact) {
                    Text(
                        text = sticker.subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp
                        ),
                        color = Color.White.copy(alpha = 0.82f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Compact horizontal badge variant used inside Ludo live chat rows and HUD floating banter toasts.
 */
@Composable
fun KineticStickerMiniPill(
    sticker: KineticSticker,
    modifier: Modifier = Modifier
) {
    val startColor = Color(sticker.startColorHex)
    val endColor = Color(sticker.endColorHex)
    val transition = rememberInfiniteTransition(label = "mini_${sticker.id}")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mini_pulse"
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
        shadowElevation = 4.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(startColor, endColor)))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = sticker.emoji,
                fontSize = 17.sp,
                modifier = Modifier.graphicsLayer {
                    scaleX = pulse
                    scaleY = pulse
                }
            )
            Text(
                text = sticker.headline,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.4.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
