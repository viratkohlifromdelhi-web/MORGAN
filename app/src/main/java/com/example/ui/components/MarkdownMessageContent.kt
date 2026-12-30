package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.example.data.MorganHttpClient
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganThemeDefaults
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.URLDecoder
import java.nio.charset.Charset
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

val ChatMessageBodyStyle = TextStyle(
    fontFamily = GeistSansFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 15.5.sp,
    lineHeight = 21.sp,
    letterSpacing = 0.sp
)

fun canRenderInlineTimestamp(text: String): Boolean =
    !text.contains("```") && !text.contains('\n') && extractFirstUrl(text) == null

private sealed interface MarkdownSegment {
    data class Paragraph(val raw: String) : MarkdownSegment
    data class CodeBlock(val language: String, val code: String) : MarkdownSegment
}

private data class LinkPreviewMetadata(
    val url: String,
    val host: String,
    val siteName: String,
    val title: String,
    val description: String?,
    val imageUrl: String?,
    val isYouTube: Boolean = false,
    val isFallback: Boolean = false
)

private data class CachedLinkPreview(
    val metadata: LinkPreviewMetadata,
    val cachedAtMs: Long,
    val ttlMs: Long
) {
    fun isFresh(nowMs: Long): Boolean = (nowMs - cachedAtMs) < ttlMs
}

private const val LINK_PREVIEW_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
private const val LINK_PREVIEW_MAX_HTML_BYTES = 192 * 1024
private const val LINK_PREVIEW_MAX_JSON_BYTES = 32 * 1024
private const val LINK_PREVIEW_MAX_REDIRECTS = 5
private const val LINK_PREVIEW_CACHE_SIZE = 96
private const val LINK_PREVIEW_SUCCESS_TTL_MS = 6L * 60L * 60L * 1000L
private const val LINK_PREVIEW_FALLBACK_TTL_MS = 10L * 60L * 1000L

private val FENCED_CODE_REGEX = Regex("```([a-zA-Z0-9_+#.-]*)\\s*\\n?([\\s\\S]*?)```")
private val INLINE_CODE_REGEX = Regex("`[^`\\n]+`")
private const val URL_CANDIDATE_PATTERN =
    "https?://[^\\s<>\"']+" +
        "|(?<![A-Za-z0-9_@./-])www\\.[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+(?:/[^\\s<>\"']*)?(?:\\?[^\\s<>\"']*)?(?:#[^\\s<>\"']*)?" +
        "|(?<![A-Za-z0-9_@./-])(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+(?:[A-Za-z]{2,24})(?:[/:?#][^\\s<>\"']*)?"

private val URL_EXTRACT_REGEX = Regex(URL_CANDIDATE_PATTERN)
private val INLINE_TOKEN_REGEX = Regex(
    "(`[^`\\n]+`)|($URL_CANDIDATE_PATTERN)|(\\*\\*[^*\\n]+\\*\\*)|(~~[^~\\n]+~~)|(\\*[^*\\n]+\\*)|((?<![A-Za-z0-9_])@[A-Za-z0-9_]{2,24})"
)

private val CLASSIC_WEB_TLDS = setOf("com", "org", "net", "edu", "gov", "dev", "app", "xyz", "info")
private val SHORT_TECH_TLDS = setOf("io", "ai", "so", "tv", "gg", "be", "ly", "fm", "sh")
private val EXTENDED_PATH_TLDS = setOf(
    "co", "in", "uk", "us", "de", "fr", "jp", "me", "cc", "to", "it", "nl", "es", "ca", "au",
    "ch", "se", "no", "ru", "br", "mx", "rs", "site", "blog", "cloud", "tech", "store", "news",
    "live", "link", "page", "wiki", "music", "video", "shop", "design", "space", "social", "media",
    "studio", "club", "fun", "world", "pro", "digital", "network", "systems", "agency", "academy",
    "support", "help", "today", "works", "tools", "code", "chat", "games", "stream", "press", "guide"
)
private val POPULAR_SHORT_DOMAINS = setOf(
    "t.co", "bit.ly", "goo.gl", "x.co", "fb.me", "g.co", "youtu.be", "lnkd.in", "amzn.to",
    "rb.gy", "tinyurl.com", "is.gd", "git.io", "wa.me", "t.me"
)
private val YOUTUBE_HOSTS = setOf(
    "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be", "www.youtu.be"
)
private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,15}$")
private val TRACKING_QUERY_PARAMS = setOf(
    "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
    "fbclid", "gclid", "igshid", "si", "ref", "ref_src"
)

private val HTML_STRIP_NOISE_REGEX = Regex(
    "<!--[\\s\\S]*?-->|<script\\b[^>]*>[\\s\\S]*?</script>|<style\\b[^>]*>[\\s\\S]*?</style>",
    setOf(RegexOption.IGNORE_CASE)
)
private val META_TAG_REGEX = Regex("<meta\\s+([^>]*?)/?>", setOf(RegexOption.IGNORE_CASE))
private val HTML_ATTR_REGEX = Regex(
    "([A-Za-z_:][A-Za-z0-9_.:-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))"
)
private val HTML_TITLE_REGEX = Regex("<title\\b[^>]*>([\\s\\S]*?)</title>", setOf(RegexOption.IGNORE_CASE))
private val META_CHARSET_REGEX = Regex(
    "<meta\\b[^>]*charset\\s*=\\s*[\"']?\\s*([A-Za-z0-9._-]+)",
    setOf(RegexOption.IGNORE_CASE)
)
private val HTML_ENTITY_REGEX = Regex("&(#x[0-9A-Fa-f]+|#[0-9]+|[A-Za-z]+);")
private val WHITESPACE_REGEX = Regex("\\s+")
private val IPV4_LITERAL_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

private val BLOCKED_TITLE_MARKERS = listOf(
    "just a moment",
    "attention required",
    "access denied",
    "403 forbidden",
    "404 not found",
    "checking your browser",
    "robot or human",
    "enable javascript",
    "please wait...",
    "ddos protection",
    "attention required! | cloudflare"
)

private object LinkPreviewRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheLock = Any()
    private val cache = LruCache<String, CachedLinkPreview>(LINK_PREVIEW_CACHE_SIZE)
    private val inFlight = ConcurrentHashMap<String, Deferred<LinkPreviewMetadata>>()

    private val client: OkHttpClient by lazy {
        MorganHttpClient.base.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun getCached(url: String): LinkPreviewMetadata? = synchronized(cacheLock) {
        val entry = cache.get(url) ?: return@synchronized null
        if (entry.isFresh(System.currentTimeMillis())) entry.metadata else null
    }

    fun buildFallback(url: String): LinkPreviewMetadata = buildFallbackMetadata(url)

    suspend fun fetch(url: String): LinkPreviewMetadata {
        getCached(url)?.let { return it }

        val existing = inFlight[url]
        if (existing != null) {
            return runCatching { existing.await() }.getOrElse { buildFallbackMetadata(url) }
        }

        val deferred = scope.async {
            try {
                val fetched = fetchInternal(url)
                val ttl = if (fetched.isFallback) LINK_PREVIEW_FALLBACK_TTL_MS else LINK_PREVIEW_SUCCESS_TTL_MS
                synchronized(cacheLock) {
                    cache.put(
                        url,
                        CachedLinkPreview(
                            metadata = fetched,
                            cachedAtMs = System.currentTimeMillis(),
                            ttlMs = ttl
                        )
                    )
                }
                fetched
            } finally {
                inFlight.remove(url)
            }
        }
        val raced = inFlight.putIfAbsent(url, deferred)
        if (raced != null) {
            deferred.cancel()
            return runCatching { raced.await() }.getOrElse { buildFallbackMetadata(url) }
        }
        return runCatching { deferred.await() }.getOrElse { buildFallbackMetadata(url) }
    }

    private fun fetchInternal(rawUrl: String): LinkPreviewMetadata {
        val fallback = buildFallbackMetadata(rawUrl)
        val initialHttpUrl = rawUrl.toHttpUrlOrNull() ?: return fallback
        if (!isPublicHttpUrl(initialHttpUrl, resolveDns = true)) return fallback

        val ytId = extractYouTubeVideoId(initialHttpUrl)
        if (ytId != null) {
            fetchYouTubeOEmbed(rawUrl, ytId)?.let { return it }
            return fallback.copy(
                siteName = "YouTube",
                title = fallback.title.ifBlank { "YouTube video" },
                imageUrl = "https://i.ytimg.com/vi/$ytId/hqdefault.jpg",
                isYouTube = true,
                isFallback = true
            )
        }

        var currentUrl = initialHttpUrl
        repeat(LINK_PREVIEW_MAX_REDIRECTS + 1) { hop ->
            if (!isPublicHttpUrl(currentUrl, resolveDns = hop > 0)) {
                return fallback
            }
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", LINK_PREVIEW_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            val response = runCatching { client.newCall(request).execute() }.getOrNull() ?: return fallback
            response.use { res ->
                if (res.isRedirect) {
                    val location = res.header("Location")?.trim().orEmpty()
                    if (location.isBlank() || hop == LINK_PREVIEW_MAX_REDIRECTS) return fallback
                    currentUrl = currentUrl.resolve(location) ?: return fallback
                    return@repeat
                }
                if (!res.isSuccessful) return fallback

                val body = res.body ?: return fallback
                val contentTypeHeader = res.header("Content-Type").orEmpty()
                val mime = contentTypeHeader.substringBefore(';').trim().lowercase(Locale.US)

                if (mime.startsWith("image/")) {
                    val resolvedImage = if (mime == "image/svg+xml") null else currentUrl.toString()
                    return fallback.copy(
                        imageUrl = resolvedImage,
                        isFallback = resolvedImage == null
                    )
                }
                val isTextual = mime.isEmpty() ||
                    mime == "text/html" ||
                    mime == "application/xhtml+xml" ||
                    mime == "text/plain"
                if (!isTextual) return fallback

                val rawBytes = readCappedHeadBytes(body.byteStream(), LINK_PREVIEW_MAX_HTML_BYTES)
                if (rawBytes.isEmpty()) return fallback

                val charset = detectCharset(contentTypeHeader, rawBytes)
                val html = runCatching { String(rawBytes, charset) }.getOrElse {
                    String(rawBytes, Charsets.UTF_8)
                }
                return parseHtmlMetadata(
                    originalUrl = rawUrl,
                    finalUrl = currentUrl,
                    html = html,
                    fallback = fallback
                )
            }
        }
        return fallback
    }

    private fun fetchYouTubeOEmbed(originalUrl: String, videoId: String): LinkPreviewMetadata? {
        val oEmbedUrl = "https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$videoId&format=json"
            .toHttpUrlOrNull() ?: return null
        val request = Request.Builder()
            .url(oEmbedUrl)
            .header("User-Agent", LINK_PREVIEW_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val stream = res.body?.byteStream() ?: return@use null
                val bytes = readCappedBytes(stream, LINK_PREVIEW_MAX_JSON_BYTES)
                val json = JSONObject(String(bytes, Charsets.UTF_8))
                val title = json.optString("title").trim().takeIf { it.isNotBlank() } ?: return@use null
                val author = json.optString("author_name").trim().takeIf { it.isNotBlank() }
                val rawThumb = json.optString("thumbnail_url").trim().takeIf { it.isNotBlank() }
                val safeThumb = resolveSafeImageUrl(oEmbedUrl, rawThumb)
                    ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                LinkPreviewMetadata(
                    url = originalUrl,
                    host = "youtube.com",
                    siteName = "YouTube",
                    title = title,
                    description = author,
                    imageUrl = safeThumb,
                    isYouTube = true,
                    isFallback = false
                )
            }
        }.getOrNull()
    }

    private fun readCappedBytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buffer.size, maxBytes - total)
            val count = input.read(buffer, 0, toRead)
            if (count <= 0) break
            out.write(buffer, 0, count)
            total += count
        }
        return out.toByteArray()
    }

    private fun readCappedHeadBytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(maxBytes, 32 * 1024))
        val buffer = ByteArray(8 * 1024)
        var tail = ""
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buffer.size, maxBytes - total)
            val count = input.read(buffer, 0, toRead)
            if (count <= 0) break
            out.write(buffer, 0, count)
            total += count
            val chunkAscii = String(buffer, 0, count, Charsets.ISO_8859_1)
            val combined = (tail + chunkAscii).lowercase(Locale.US)
            if (total >= 2048 && combined.contains("</head>")) {
                break
            }
            tail = combined.takeLast(16)
        }
        return out.toByteArray()
    }

    private fun detectCharset(contentTypeHeader: String, bytes: ByteArray): Charset {
        val headerCharset = Regex("charset\\s*=\\s*[\"']?([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE)
            .find(contentTypeHeader)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
        if (!headerCharset.isNullOrBlank()) {
            runCatching { return Charset.forName(headerCharset) }
        }
        val probeLen = minOf(bytes.size, 4096)
        val probe = String(bytes, 0, probeLen, Charsets.ISO_8859_1)
        val metaCharset = META_CHARSET_REGEX.find(probe)?.groupValues?.getOrNull(1)?.trim()
        if (!metaCharset.isNullOrBlank()) {
            runCatching { return Charset.forName(metaCharset) }
        }
        return Charsets.UTF_8
    }

    private fun parseHtmlMetadata(
        originalUrl: String,
        finalUrl: HttpUrl,
        html: String,
        fallback: LinkPreviewMetadata
    ): LinkPreviewMetadata {
        val headEndIdx = html.indexOf("</head>", ignoreCase = true)
        val scopeHtml = if (headEndIdx > 0) html.substring(0, headEndIdx) else html
        val cleaned = HTML_STRIP_NOISE_REGEX.replace(scopeHtml, " ")

        val metaByKey = LinkedHashMap<String, String>()
        for (match in META_TAG_REGEX.findAll(cleaned)) {
            val attrsRaw = match.groupValues[1]
            var key: String? = null
            var content: String? = null
            for (attr in HTML_ATTR_REGEX.findAll(attrsRaw)) {
                val attrName = attr.groupValues[1].lowercase(Locale.US)
                val attrVal = attr.groupValues[2].ifEmpty {
                    attr.groupValues[3].ifEmpty { attr.groupValues[4] }
                }
                when (attrName) {
                    "property", "name", "itemprop" -> if (key == null) key = attrVal.trim().lowercase(Locale.US)
                    "content" -> if (content == null) content = attrVal
                }
            }
            if (!key.isNullOrBlank() && !content.isNullOrBlank() && key !in metaByKey) {
                metaByKey[key] = cleanExtractedText(content)
            }
        }

        val rawTagTitle = HTML_TITLE_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.let(::cleanExtractedText)
        val candidateTitle = sequenceOf(
            metaByKey["og:title"],
            metaByKey["twitter:title"],
            rawTagTitle
        ).firstOrNull { !it.isNullOrBlank() && !isBlockedBoilerplateTitle(it) }

        val candidateDescription = sequenceOf(
            metaByKey["og:description"],
            metaByKey["twitter:description"],
            metaByKey["description"]
        ).firstOrNull { !it.isNullOrBlank() && it != candidateTitle }

        val rawImage = sequenceOf(
            metaByKey["og:image:secure_url"],
            metaByKey["og:image"],
            metaByKey["og:image:url"],
            metaByKey["twitter:image:src"],
            metaByKey["twitter:image"]
        ).firstOrNull { !it.isNullOrBlank() }

        val resolvedImage = resolveSafeImageUrl(finalUrl, rawImage)
        val siteName = metaByKey["og:site_name"]
            ?.takeIf { it.isNotBlank() && it.length <= 40 }
            ?: fallback.siteName

        val hasRichSignal = candidateTitle != null || resolvedImage != null || candidateDescription != null
        return LinkPreviewMetadata(
            url = originalUrl,
            host = fallback.host,
            siteName = siteName,
            title = (candidateTitle ?: fallback.title).take(160),
            description = candidateDescription?.take(220) ?: if (hasRichSignal) null else fallback.description,
            imageUrl = resolvedImage,
            isYouTube = fallback.isYouTube,
            isFallback = !hasRichSignal
        )
    }

    private fun isBlockedBoilerplateTitle(title: String): Boolean {
        val low = title.trim().lowercase(Locale.US)
        if (low.length <= 1) return true
        return BLOCKED_TITLE_MARKERS.any { low.contains(it) }
    }

    private fun resolveSafeImageUrl(baseUrl: HttpUrl, rawImage: String?): String? {
        val trimmed = rawImage?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("data:") || lower.startsWith("javascript:") || lower.startsWith("file:")) {
            return null
        }
        val resolved = baseUrl.resolve(trimmed) ?: return null
        if (resolved.scheme != "http" && resolved.scheme != "https") return null
        if (isPrivateHostLiteral(resolved.host)) return null
        val pathLower = resolved.encodedPath.lowercase(Locale.US)
        if (pathLower.endsWith(".svg")) return null
        return resolved.toString()
    }
}

@Composable
fun MarkdownMessageContent(
    text: String,
    isOwnMessage: Boolean,
    textColor: Color,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val segments = remember(text) { splitMarkdownSegments(text) }
    val firstUrl = remember(text) { extractFirstUrl(text) }
    val isLightBubble = textColor.luminance() < 0.5f
    val linkColor = when {
        isOwnMessage && isLightBubble -> Color(0xFF4F46E5)
        isOwnMessage -> Color(0xFFFFF4C2)
        else -> MaterialTheme.colorScheme.primary
    }
    val inlineCodeBg = when {
        isOwnMessage && isLightBubble -> Color.Black.copy(alpha = 0.08f)
        isOwnMessage -> Color.Black.copy(alpha = 0.24f)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val inlineCodeText = if (isOwnMessage) {
        textColor
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        segments.forEach { segment ->
            when (segment) {
                is MarkdownSegment.Paragraph -> {
                    val annotated = remember(segment.raw, linkColor, inlineCodeBg, inlineCodeText, context, uriHandler) {
                        parseInlineMarkdown(
                            input = segment.raw,
                            linkColor = linkColor,
                            inlineCodeBg = inlineCodeBg,
                            inlineCodeText = inlineCodeText,
                            onOpenUrl = { url -> openLinkSafely(context, uriHandler, url) }
                        )
                    }
                    val bubbleStyle = ChatMessageBodyStyle.copy(
                        fontFamily = MorganThemeDefaults.chatColors.bubbleFontFamily
                    )
                    Text(
                        text = annotated,
                        style = bubbleStyle,
                        color = textColor
                    )
                }

                is MarkdownSegment.CodeBlock -> {
                    CodeBlockCard(
                        language = segment.language,
                        code = segment.code,
                        isOwnMessage = isOwnMessage,
                        onCopyCode = onCopyCode
                    )
                }
            }
        }

        if (firstUrl != null) {
            LinkPreviewCard(
                url = firstUrl,
                isOwnMessage = isOwnMessage,
                textColor = textColor
            )
        }
    }
}

/**
 * Places timestamp + ticks inline on the same baseline to the right of short single-line
 * messages (~34–38dp total bubble height), wrapping cleanly below only when text spans
 * multiple lines or would exceed the available bubble width.
 */
@Composable
fun InlineChatTextWithMeta(
    text: String,
    isOwnMessage: Boolean,
    textColor: Color,
    metaContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val isLightBubble = textColor.luminance() < 0.5f
    val linkColor = when {
        isOwnMessage && isLightBubble -> Color(0xFF4F46E5)
        isOwnMessage -> Color(0xFFE0DCFF)
        else -> MaterialTheme.colorScheme.primary
    }
    val inlineCodeBg = when {
        isOwnMessage && isLightBubble -> Color.Black.copy(alpha = 0.08f)
        isOwnMessage -> Color.Black.copy(alpha = 0.22f)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val inlineCodeText = if (isOwnMessage) textColor else MaterialTheme.colorScheme.onSurface
    val annotated = remember(text, linkColor, inlineCodeBg, inlineCodeText, context, uriHandler) {
        parseInlineMarkdown(
            input = text,
            linkColor = linkColor,
            inlineCodeBg = inlineCodeBg,
            inlineCodeText = inlineCodeText,
            onOpenUrl = { url -> openLinkSafely(context, uriHandler, url) }
        )
    }

    val bubbleStyle = ChatMessageBodyStyle.copy(
        fontFamily = MorganThemeDefaults.chatColors.bubbleFontFamily
    )
    val fontScale = LocalDensity.current.fontScale

    Layout(
        modifier = modifier,
        content = {
            Text(
                text = annotated,
                style = bubbleStyle,
                color = textColor
            )
            metaContent()
        }
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val textPlaceable = measurables[0].measure(loose)
        val metaPlaceable = measurables[1].measure(loose)
        val inlineGapPx = 8.dp.roundToPx()
        val stackedGapPx = 2.dp.roundToPx()
        val singleLineMaxHeightPx = (30.dp * fontScale).roundToPx()

        val fitsInline = textPlaceable.height <= singleLineMaxHeightPx &&
            (textPlaceable.width + inlineGapPx + metaPlaceable.width) <= constraints.maxWidth

        if (fitsInline) {
            val totalWidth = (textPlaceable.width + inlineGapPx + metaPlaceable.width)
                .coerceIn(constraints.minWidth, constraints.maxWidth)
            val totalHeight = max(textPlaceable.height, metaPlaceable.height)
            layout(totalWidth, totalHeight) {
                textPlaceable.placeRelative(0, (totalHeight - textPlaceable.height) / 2)
                metaPlaceable.placeRelative(
                    x = totalWidth - metaPlaceable.width,
                    y = totalHeight - metaPlaceable.height
                )
            }
        } else {
            val totalWidth = max(textPlaceable.width, metaPlaceable.width)
                .coerceIn(constraints.minWidth, constraints.maxWidth)
            val totalHeight = textPlaceable.height + stackedGapPx + metaPlaceable.height
            layout(totalWidth, totalHeight) {
                textPlaceable.placeRelative(0, 0)
                metaPlaceable.placeRelative(
                    x = totalWidth - metaPlaceable.width,
                    y = textPlaceable.height + stackedGapPx
                )
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    isOwnMessage: Boolean,
    onCopyCode: (String) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val containerColor = if (isOwnMessage) {
        Color(0xFF072921)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val headerColor = if (isOwnMessage) {
        Color(0xFF9ACBB8)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val codeTextColor = if (isOwnMessage) {
        Color(0xFFF3F8F5)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (isOwnMessage) {
        Color.White.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = if (isOwnMessage) 0.18f else 0.05f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.ifBlank { "code" }.lowercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = GeistMonoFontFamily),
                    color = headerColor
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            clipboardManager.setText(AnnotatedString(code))
                            onCopyCode(code)
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("copy_code_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Copy code",
                        tint = headerColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Copy",
                        style = MaterialTheme.typography.labelSmall,
                        color = headerColor
                    )
                }
            }
            Text(
                text = code,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = GeistMonoFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                ),
                color = codeTextColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun LinkPreviewCard(
    url: String,
    isOwnMessage: Boolean,
    textColor: Color
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val chatColors = MorganThemeDefaults.chatColors
    val isDarkBubble = textColor.luminance() >= 0.5f

    val fallbackMeta = remember(url) { LinkPreviewRepository.buildFallback(url) }
    var metadata by remember(url) {
        mutableStateOf(LinkPreviewRepository.getCached(url) ?: fallbackMeta)
    }
    var imageFailed by remember(url, metadata.imageUrl) { mutableStateOf(false) }

    LaunchedEffect(url) {
        val cached = LinkPreviewRepository.getCached(url)
        if (cached != null) {
            metadata = cached
            return@LaunchedEffect
        }
        metadata = LinkPreviewRepository.fetch(url)
    }

    val cardBg = when {
        chatColors.isNothing && !chatColors.isNoirDark && isDarkBubble -> Color.White.copy(alpha = 0.08f)
        chatColors.isNothing && !chatColors.isNoirDark -> Color(0xFFF3F3F0)
        chatColors.isNothing && chatColors.isNoirDark -> Color.White.copy(alpha = 0.06f)
        isOwnMessage && isDarkBubble -> Color.Black.copy(alpha = 0.22f)
        isOwnMessage -> Color.Black.copy(alpha = 0.055f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val cardBorder = when {
        chatColors.isNothing && !chatColors.isNoirDark && isDarkBubble -> Color.White.copy(alpha = 0.16f)
        chatColors.isNothing && !chatColors.isNoirDark -> chatColors.hairlineBorder
        chatColors.isNothing && chatColors.isNoirDark -> chatColors.hairlineBorder
        isOwnMessage && isDarkBubble -> Color.White.copy(alpha = 0.18f)
        isOwnMessage -> Color.Black.copy(alpha = 0.13f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val titleColor = when {
        chatColors.isNothing && !chatColors.isNoirDark && isDarkBubble -> Color.White
        chatColors.isNothing && !chatColors.isNoirDark -> Color(0xFF111113)
        chatColors.isNothing && chatColors.isNoirDark -> Color(0xFFF4F4F6)
        isOwnMessage && isDarkBubble -> Color.White
        isOwnMessage -> textColor
        else -> MaterialTheme.colorScheme.onSurface
    }
    val subtitleColor = when {
        chatColors.isNothing && !chatColors.isNoirDark && isDarkBubble -> Color(0xFFC4C4CC)
        chatColors.isNothing && !chatColors.isNoirDark -> Color(0xFF55555D)
        chatColors.isNothing && chatColors.isNoirDark -> Color(0xFFA4A4B0)
        isOwnMessage && isDarkBubble -> Color.White.copy(alpha = 0.78f)
        isOwnMessage -> textColor.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val eyebrowColor = when {
        chatColors.isNothing && !chatColors.isNoirDark && isDarkBubble -> Color(0xFFFF6E73)
        chatColors.isNothing -> chatColors.displayAccent
        else -> subtitleColor
    }
    val thumbBg = when {
        isDarkBubble -> Color.White.copy(alpha = 0.09f)
        else -> Color.Black.copy(alpha = 0.06f)
    }

    val activeImageUrl = metadata.imageUrl?.takeIf { it.isNotBlank() && !imageFailed }
    val hasRichText = !metadata.isFallback || !metadata.description.isNullOrBlank()
    val eyebrowLabel = remember(metadata.siteName, metadata.host, metadata.title, metadata.isFallback) {
        val cleanSite = metadata.siteName.trim()
        val label = if (cleanSite.isNotBlank()) cleanSite else metadata.host
        if (metadata.isFallback && metadata.title.equals(label, ignoreCase = true)) {
            "LINK"
        } else {
            label.uppercase(Locale.US).take(26)
        }
    }
    val imageRequest = remember(context, activeImageUrl) {
        activeImageUrl?.let { img ->
            ImageRequest.Builder(context)
                .data(img)
                .setHeader("User-Agent", LINK_PREVIEW_USER_AGENT)
                .crossfade(true)
                .scale(Scale.FILL)
                .size(216, 216)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { openLinkSafely(context, uriHandler, metadata.url) }
            .testTag("link_preview_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (activeImageUrl != null || hasRichText) 9.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (imageRequest != null) {
                Box(
                    modifier = Modifier
                        .size(if (hasRichText) 68.dp else 54.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(thumbBg),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = metadata.title,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (metadata.isYouTube) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.66f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(thumbBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            metadata.isYouTube -> Icons.Rounded.PlayArrow
                            metadata.isFallback -> Icons.Rounded.Link
                            else -> Icons.Rounded.Public
                        },
                        contentDescription = null,
                        tint = if (metadata.isYouTube && chatColors.isNothing) eyebrowColor else titleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = eyebrowLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = GeistMonoFontFamily,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        letterSpacing = 0.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = eyebrowColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metadata.title,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = GeistSansFontFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val desc = metadata.description?.takeIf { it.isNotBlank() }
                if (desc != null) {
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = GeistSansFontFamily,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp
                        ),
                        color = subtitleColor,
                        maxLines = if (imageRequest != null) 1 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open link",
                tint = subtitleColor.copy(alpha = 0.85f),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

private fun openLinkSafely(context: Context, uriHandler: UriHandler, rawUrl: String) {
    val safeUrl = normalizeExternalUrl(rawUrl) ?: return
    val launched = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
    if (!launched) {
        runCatching { uriHandler.openUri(safeUrl) }
    }
}

private fun splitMarkdownSegments(raw: String): List<MarkdownSegment> {
    if (!raw.contains("```")) {
        return listOf(MarkdownSegment.Paragraph(raw))
    }
    val result = mutableListOf<MarkdownSegment>()
    var cursor = 0
    for (match in FENCED_CODE_REGEX.findAll(raw)) {
        if (match.range.first > cursor) {
            val before = raw.substring(cursor, match.range.first).trim('\n')
            if (before.isNotBlank()) {
                result.add(MarkdownSegment.Paragraph(before))
            }
        }
        val lang = match.groupValues[1].trim()
        val code = match.groupValues[2].trimEnd('\n')
        result.add(MarkdownSegment.CodeBlock(language = lang, code = code))
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
        val trailing = raw.substring(cursor).trim('\n')
        if (trailing.isNotBlank()) {
            result.add(MarkdownSegment.Paragraph(trailing))
        }
    }
    return if (result.isEmpty()) listOf(MarkdownSegment.Paragraph(raw)) else result
}

private fun hasInlineMarkdownCandidate(input: String): Boolean {
    for (i in input.indices) {
        when (input[i]) {
            '*', '`', '~', '@', '.' -> return true
            ':' -> if (i >= 4 && i + 2 < input.length && input[i + 1] == '/' && input[i + 2] == '/') return true
        }
    }
    return false
}

private fun parseInlineMarkdown(
    input: String,
    linkColor: Color,
    inlineCodeBg: Color,
    inlineCodeText: Color,
    onOpenUrl: (String) -> Unit
): AnnotatedString {
    if (!hasInlineMarkdownCandidate(input)) {
        return AnnotatedString(input)
    }
    return buildAnnotatedString {
        var cursor = 0
        for (match in INLINE_TOKEN_REGEX.findAll(input)) {
            if (match.range.first > cursor) {
                append(input.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                match.groupValues[1].isNotEmpty() -> {
                    withStyle(
                        SpanStyle(
                            fontFamily = GeistMonoFontFamily,
                            background = inlineCodeBg,
                            color = inlineCodeText,
                            fontSize = 13.5.sp
                        )
                    ) {
                        append(" ${token.substring(1, token.length - 1)} ")
                    }
                }
                match.groupValues[2].isNotEmpty() -> {
                    val trimmedDisplay = trimUrlTrailingPunctuation(token)
                    val normalizedUrl = normalizeLinkCandidate(trimmedDisplay)
                    if (normalizedUrl != null) {
                        val trailingPunct = token.removePrefix(trimmedDisplay)
                        withLink(
                            LinkAnnotation.Url(
                                url = normalizedUrl,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.Medium
                                    )
                                ),
                                linkInteractionListener = { onOpenUrl(normalizedUrl) }
                            )
                        ) {
                            append(trimmedDisplay)
                        }
                        if (trailingPunct.isNotEmpty()) append(trailingPunct)
                    } else {
                        append(token)
                    }
                }
                match.groupValues[3].isNotEmpty() -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(token.substring(2, token.length - 2))
                    }
                }
                match.groupValues[4].isNotEmpty() -> {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(token.substring(2, token.length - 2))
                    }
                }
                match.groupValues[5].isNotEmpty() -> {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(token.substring(1, token.length - 1))
                    }
                }
                match.groupValues[6].isNotEmpty() -> {
                    withStyle(
                        SpanStyle(
                            color = linkColor,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append(token)
                    }
                }
                else -> append(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < input.length) {
            append(input.substring(cursor))
        }
    }
}

private fun extractFirstUrl(text: String): String? {
    val withoutFenced = if (text.contains("```")) FENCED_CODE_REGEX.replace(text, " ") else text
    val withoutCode = if (withoutFenced.contains('`')) INLINE_CODE_REGEX.replace(withoutFenced, " ") else withoutFenced
    if (!withoutCode.contains('.') && !withoutCode.contains("://")) return null
    for (match in URL_EXTRACT_REGEX.findAll(withoutCode)) {
        val cleaned = trimUrlTrailingPunctuation(match.value)
        val normalized = normalizeLinkCandidate(cleaned)
        if (normalized != null) return normalized
    }
    return null
}

private fun trimUrlTrailingPunctuation(raw: String): String {
    var end = raw.length
    while (end > 0) {
        val ch = raw[end - 1]
        when {
            ch == '.' || ch == ',' || ch == ':' || ch == ';' || ch == '!' || ch == '?' || ch == '"' || ch == '\'' -> end--
            ch == ')' && countChar(raw, end, ')') > countChar(raw, end, '(') -> end--
            ch == ']' && countChar(raw, end, ']') > countChar(raw, end, '[') -> end--
            else -> break
        }
    }
    return raw.substring(0, end)
}

private fun countChar(s: String, endExclusive: Int, target: Char): Int {
    var count = 0
    for (i in 0 until endExclusive) {
        if (s[i] == target) count++
    }
    return count
}

private fun normalizeExternalUrl(raw: String): String? {
    val trimmed = raw.trim()
    val httpUrl = trimmed.toHttpUrlOrNull() ?: return null
    if (httpUrl.scheme != "http" && httpUrl.scheme != "https") return null
    return httpUrl.toString()
}

private fun normalizeLinkCandidate(raw: String): String? {
    val cleaned = raw.trim()
    if (cleaned.isEmpty()) return null
    val lower = cleaned.lowercase(Locale.US)
    if (lower.startsWith("http://") || lower.startsWith("https://")) {
        val parsed = cleaned.toHttpUrlOrNull() ?: return null
        if (parsed.host.isBlank() || (!parsed.host.contains('.') && !parsed.host.startsWith("["))) {
            return null
        }
        return parsed.toString()
    }
    if (lower.startsWith("www.")) {
        val candidate = "https://$cleaned"
        val parsed = candidate.toHttpUrlOrNull() ?: return null
        return if (parsed.host.count { it == '.' } >= 2) parsed.toString() else null
    }

    val hostPortEnd = cleaned.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) cleaned.length else it }
    val hostPort = cleaned.substring(0, hostPortEnd)
    val hasPathOrQuery = hostPortEnd < cleaned.length
    val colonIdx = hostPort.indexOf(':')
    val host: String
    if (colonIdx >= 0) {
        host = hostPort.substring(0, colonIdx)
        val portStr = hostPort.substring(colonIdx + 1)
        if (portStr.isEmpty() || !portStr.all { it.isDigit() }) return null
    } else {
        host = hostPort
    }
    val hostLow = host.lowercase(Locale.US)
    val labels = hostLow.split('.')
    if (labels.size < 2 || labels.any { it.isEmpty() }) return null
    val tld = labels.last()
    val accepted = when {
        hostLow in POPULAR_SHORT_DOMAINS -> true
        tld in CLASSIC_WEB_TLDS -> labels.size >= 3 || hasPathOrQuery || labels[0].length >= 2 || hostLow == "x.com"
        tld in SHORT_TECH_TLDS -> hasPathOrQuery || labels.size >= 3 || labels[0].length >= 4
        tld in EXTENDED_PATH_TLDS -> hasPathOrQuery || labels.size >= 3
        else -> false
    }
    if (!accepted) return null
    val parsed = "https://$cleaned".toHttpUrlOrNull() ?: return null
    return parsed.toString()
}

private fun isPublicHttpUrl(httpUrl: HttpUrl, resolveDns: Boolean): Boolean {
    if (httpUrl.scheme != "http" && httpUrl.scheme != "https") return false
    val host = httpUrl.host.trim().lowercase(Locale.US)
    if (host.isBlank() || isPrivateHostLiteral(host)) return false
    if (!resolveDns) return true
    return runCatching {
        val addresses = InetAddress.getAllByName(host)
        addresses.isNotEmpty() && addresses.none(::isPrivateIpAddress)
    }.getOrDefault(false)
}

private fun isPrivateHostLiteral(rawHost: String): Boolean {
    val host = rawHost.trim().lowercase(Locale.US).removePrefix("[").removeSuffix("]")
    if (host.isBlank()) return true
    if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") ||
        host == "0.0.0.0" || host == "::1" || host == "::"
    ) {
        return true
    }
    IPV4_LITERAL_REGEX.matchEntire(host)?.let { m ->
        val a = m.groupValues[1].toIntOrNull() ?: return true
        val b = m.groupValues[2].toIntOrNull() ?: return true
        if (a > 255 || b > 255) return true
        return a == 0 || a == 10 || a == 127 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 100 && b in 64..127)
    }
    if (host.contains(':')) {
        return runCatching { isPrivateIpAddress(InetAddress.getByName(host)) }.getOrDefault(true)
    }
    return false
}

private fun isPrivateIpAddress(addr: InetAddress): Boolean {
    if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
        addr.isSiteLocalAddress || addr.isMulticastAddress
    ) {
        return true
    }
    val bytes = addr.address
    if (bytes.size == 4) {
        val a = bytes[0].toInt() and 0xFF
        val b = bytes[1].toInt() and 0xFF
        if (a == 100 && b in 64..127) return true
    } else if (bytes.size == 16) {
        val first = bytes[0].toInt() and 0xFF
        if ((first and 0xFE) == 0xFC) return true // IPv6 ULA fc00::/7
    }
    return false
}

private fun extractYouTubeVideoId(httpUrl: HttpUrl): String? {
    val host = httpUrl.host.lowercase(Locale.US)
    if (host !in YOUTUBE_HOSTS) return null
    val segments = httpUrl.pathSegments.filter { it.isNotBlank() }
    val rawId = when {
        host.endsWith("youtu.be") -> segments.firstOrNull()
        segments.firstOrNull() == "watch" -> httpUrl.queryParameter("v")
        segments.firstOrNull() in setOf("shorts", "embed", "live") -> segments.getOrNull(1)
        else -> null
    }?.trim()
    return rawId?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
}

private fun buildFallbackMetadata(rawUrl: String): LinkPreviewMetadata {
    val httpUrl = rawUrl.toHttpUrlOrNull()
    val host = (httpUrl?.host ?: rawUrl.removePrefix("https://").removePrefix("http://").substringBefore('/'))
        .lowercase(Locale.US)
        .removePrefix("www.")
        .removePrefix("m.")
    val segments = httpUrl?.pathSegments?.filter { it.isNotBlank() }.orEmpty()
    val ytId = httpUrl?.let(::extractYouTubeVideoId)

    if (ytId != null) {
        return LinkPreviewMetadata(
            url = rawUrl,
            host = "youtube.com",
            siteName = "YouTube",
            title = "YouTube video",
            description = "youtu.be/$ytId",
            imageUrl = "https://i.ytimg.com/vi/$ytId/hqdefault.jpg",
            isYouTube = true,
            isFallback = true
        )
    }
    if (host == "github.com" && segments.size >= 2) {
        val repo = "${segments[0]}/${segments[1]}"
        val desc = when {
            segments.size >= 4 && segments[2] == "issues" -> "Issue #${segments[3]} · github.com"
            segments.size >= 4 && segments[2] == "pull" -> "Pull Request #${segments[3]} · github.com"
            else -> "GitHub repository"
        }
        return LinkPreviewMetadata(
            url = rawUrl,
            host = host,
            siteName = "GitHub",
            title = repo,
            description = desc,
            imageUrl = null,
            isFallback = true
        )
    }
    if ((host == "x.com" || host == "twitter.com") && segments.isNotEmpty()) {
        val user = segments[0].removePrefix("@")
        val isPost = segments.size >= 3 && segments[1] == "status"
        return LinkPreviewMetadata(
            url = rawUrl,
            host = host,
            siteName = "X",
            title = if (isPost) "@$user on X" else "@$user",
            description = if (isPost) "Post · $host" else host,
            imageUrl = null,
            isFallback = true
        )
    }
    if ((host == "reddit.com" || host.endsWith(".reddit.com")) && segments.size >= 2 && segments[0] == "r") {
        val sub = "r/${segments[1]}"
        val postTitle = segments.getOrNull(4)?.let(::humanizeSlug)
        return LinkPreviewMetadata(
            url = rawUrl,
            host = "reddit.com",
            siteName = "Reddit",
            title = postTitle ?: sub,
            description = if (postTitle != null) sub else "reddit.com",
            imageUrl = null,
            isFallback = true
        )
    }

    val cleanPath = segments.joinToString("/") { decodeUrlComponent(it) }.takeIf { it.isNotBlank() }
    val cleanQuery = httpUrl?.queryParameterNames
        ?.filterNot { it.lowercase(Locale.US) in TRACKING_QUERY_PARAMS }
        ?.takeIf { it.isNotEmpty() }
        ?.joinToString("&") { k -> "$k=${httpUrl.queryParameter(k).orEmpty()}" }
    val snippet = listOfNotNull(
        cleanPath,
        cleanQuery?.takeIf { it.length <= 48 }?.let { "?$it" }
    ).joinToString("").takeIf { it.isNotBlank() }

    val prettyTitle = segments.lastOrNull()?.let(::humanizeSlug)?.takeIf { it.length >= 3 } ?: host
    val desc = snippet?.takeIf { it != prettyTitle && it != host }
    return LinkPreviewMetadata(
        url = rawUrl,
        host = host,
        siteName = host,
        title = prettyTitle.take(120),
        description = desc?.take(120),
        imageUrl = null,
        isFallback = true
    )
}

private fun decodeUrlComponent(value: String): String =
    runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

private fun humanizeSlug(rawSegment: String): String {
    val decoded = decodeUrlComponent(rawSegment)
        .replace(Regex("\\.(html?|php|aspx?)$", RegexOption.IGNORE_CASE), "")
        .replace('-', ' ')
        .replace('_', ' ')
    return WHITESPACE_REGEX.replace(decoded, " ").trim()
}

private fun cleanExtractedText(raw: String): String {
    val decoded = decodeHtmlEntities(raw)
    return WHITESPACE_REGEX.replace(decoded, " ").trim()
}

private fun decodeHtmlEntities(input: String): String {
    if (!input.contains('&')) return input
    return HTML_ENTITY_REGEX.replace(input) { match ->
        val token = match.groupValues[1]
        when {
            token.startsWith("#x", ignoreCase = true) -> {
                val cp = token.substring(2).toIntOrNull(16)
                if (cp != null && cp in 1..0x10FFFF) String(Character.toChars(cp)) else match.value
            }
            token.startsWith("#") -> {
                val cp = token.substring(1).toIntOrNull(10)
                if (cp != null && cp in 1..0x10FFFF) String(Character.toChars(cp)) else match.value
            }
            else -> when (token) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                "nbsp" -> " "
                "ndash" -> "\u2013"
                "mdash" -> "\u2014"
                "lsquo" -> "\u2018"
                "rsquo" -> "\u2019"
                "ldquo" -> "\u201C"
                "rdquo" -> "\u201D"
                "hellip" -> "\u2026"
                "copy" -> "\u00A9"
                "reg" -> "\u00AE"
                "trade" -> "\u2122"
                "middot" -> "\u00B7"
                "bull" -> "\u2022"
                else -> match.value
            }
        }
    }
}
