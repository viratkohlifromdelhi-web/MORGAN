package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.Layout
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
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.GeistSansFontFamily
import com.example.ui.theme.MorganThemeDefaults
import java.net.URI
import kotlin.math.max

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

private val FENCED_CODE_REGEX = Regex("```([a-zA-Z0-9_+#.-]*)\\s*\\n?([\\s\\S]*?)```")
private val INLINE_TOKEN_REGEX = Regex(
    "(https?://[^\\s<>\"'\\)]+)|(`[^`\\n]+`)|(\\*\\*[^*\\n]+\\*\\*)|(~~[^~\\n]+~~)|(\\*[^*\\n]+\\*)|((?<![A-Za-z0-9_])@[A-Za-z0-9_]{2,24})"
)
private val URL_EXTRACT_REGEX = Regex("https?://[^\\s<>\"'\\)]+")

@Composable
fun MarkdownMessageContent(
    text: String,
    isOwnMessage: Boolean,
    textColor: Color,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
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
                    val annotated = remember(segment.raw, linkColor, inlineCodeBg, inlineCodeText) {
                        parseInlineMarkdown(
                            input = segment.raw,
                            linkColor = linkColor,
                            inlineCodeBg = inlineCodeBg,
                            inlineCodeText = inlineCodeText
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
    val annotated = remember(text, linkColor, inlineCodeBg, inlineCodeText) {
        parseInlineMarkdown(
            input = text,
            linkColor = linkColor,
            inlineCodeBg = inlineCodeBg,
            inlineCodeText = inlineCodeText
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
                    text = language.ifBlank { "code" }.lowercase(),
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
    val uriHandler = LocalUriHandler.current
    val (host, pathSnippet) = remember(url) { parseUrlDisplayParts(url) }
    val isLightBubble = textColor.luminance() < 0.5f

    val cardBg = when {
        isOwnMessage && isLightBubble -> Color.Black.copy(alpha = 0.06f)
        isOwnMessage -> Color.Black.copy(alpha = 0.20f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val cardBorder = when {
        isOwnMessage && isLightBubble -> Color.Black.copy(alpha = 0.14f)
        isOwnMessage -> Color.White.copy(alpha = 0.18f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val titleColor = when {
        isOwnMessage && isLightBubble -> textColor
        isOwnMessage -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val subtitleColor = when {
        isOwnMessage && isLightBubble -> textColor.copy(alpha = 0.72f)
        isOwnMessage -> Color.White.copy(alpha = 0.78f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { runCatching { uriHandler.openUri(url) } }
            .testTag("link_preview_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = null,
                tint = titleColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = host,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (pathSnippet.isNotBlank()) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = pathSnippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open link",
                tint = subtitleColor,
                modifier = Modifier.size(15.dp)
            )
        }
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
            '*', '`', '~', '@' -> return true
            ':' -> if (i >= 4 && i + 2 < input.length && input[i + 1] == '/' && input[i + 2] == '/') return true
        }
    }
    return false
}

private fun parseInlineMarkdown(
    input: String,
    linkColor: Color,
    inlineCodeBg: Color,
    inlineCodeText: Color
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
            token.startsWith("http://") || token.startsWith("https://") -> {
                val cleaned = token.trimEnd('.', ',', ';', '!', '?')
                val trailingPunct = token.removePrefix(cleaned)
                withLink(
                    LinkAnnotation.Url(
                        url = cleaned,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    )
                ) {
                    append(cleaned)
                }
                if (trailingPunct.isNotEmpty()) append(trailingPunct)
            }
            token.startsWith("`") && token.endsWith("`") && token.length >= 2 -> {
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
            token.startsWith("**") && token.endsWith("**") && token.length >= 4 -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(token.substring(2, token.length - 2))
                }
            }
            token.startsWith("~~") && token.endsWith("~~") && token.length >= 4 -> {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(token.substring(2, token.length - 2))
                }
            }
            token.startsWith("*") && token.endsWith("*") && token.length >= 2 -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(token.substring(1, token.length - 1))
                }
            }
            token.startsWith("@") && token.length >= 3 -> {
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
    if (!text.contains("http://") && !text.contains("https://")) return null
    val withoutCode = if (text.contains("```")) FENCED_CODE_REGEX.replace(text, " ") else text
    val raw = URL_EXTRACT_REGEX.find(withoutCode)?.value ?: return null
    return raw.trimEnd('.', ',', ';', '!', '?')
}

private fun parseUrlDisplayParts(url: String): Pair<String, String> {
    return try {
        val uri = URI(url)
        val host = (uri.host ?: url).removePrefix("www.")
        val path = listOfNotNull(
            uri.path?.takeIf { it.isNotBlank() && it != "/" },
            uri.query?.takeIf { it.isNotBlank() }?.let { "?$it" }
        ).joinToString("")
        host to path.ifBlank { url }
    } catch (_: Exception) {
        url.removePrefix("https://").removePrefix("http://").substringBefore("/") to url
    }
}
