package com.chatursa.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatursa.app.ui.theme.Purple500

/**
 * Инлайновый markdown для чата: `**жирный**`, `*курсив*`, `~~зачёркнутый~~`,
 * `` `код` ``, ```блок кода```, ссылки.
 *
 * Общий CommonMark-рендерер намеренно не используется: в пузыре чата полный
 * markdown не нужен, а разбор своими силами даёт контроль над цветом внутри
 * пузыря и не тянет зависимость в путь отрисовки сообщений.
 * Эмодзи и маркеры стикеров не разбираются и остаются как есть.
 */
object InlineMarkdown {

    data class Segment(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val strike: Boolean = false,
        val code: Boolean = false,
        val url: String? = null
    )

    sealed interface Block {
        data class Inline(val segments: List<Segment>) : Block
        data class Code(val text: String) : Block
    }

    private val CODE_BLOCK = Regex("```[a-zA-Z0-9+#.-]*\\r?\\n(.*?)```", RegexOption.DOT_MATCHES_ALL)
    private val INLINE_CODE = Regex("`([^`\n]{1,200})`")
    private val BOLD = Regex("\\*\\*(.+?)\\*\\*", RegexOption.DOT_MATCHES_ALL)
    private val ITALIC_STAR = Regex("(?<!\\*)\\*([^*\n]{1,200}?)\\*(?!\\*)")
    private val STRIKE = Regex("~~(.+?)~~", RegexOption.DOT_MATCHES_ALL)
    private val BARE_URL = Regex("(?:https?://|www\\.)[^\\s<>\"()]{2,300}")
    private const val TRAILING_PUNCTUATION = ".,;:!?\"'"

    fun parse(text: String): List<Block> {
        if (text.isEmpty()) return emptyList()
        val blocks = mutableListOf<Block>()
        var cursor = 0

        CODE_BLOCK.findAll(text).forEach { m ->
            if (m.range.first > cursor) blocks += Block.Inline(parseInline(text.substring(cursor, m.range.first)))
            blocks += Block.Code(m.groupValues[1].trim('\n'))
            cursor = m.range.last + 1
        }
        if (cursor < text.length) blocks += Block.Inline(parseInline(text.substring(cursor)))

        return blocks.filter { block ->
            block !is Block.Inline || block.segments.any { it.text.isNotEmpty() }
        }
    }

    private fun parseInline(text: String): List<Segment> {
        val out = mutableListOf<Segment>()
        var rest = text

        while (rest.isNotEmpty()) {
            val code = INLINE_CODE.find(rest)
            val bold = BOLD.find(rest)
            val strike = STRIKE.find(rest)
            val italic = ITALIC_STAR.find(rest)

            val m = listOfNotNull(code, bold, strike, italic).minByOrNull { it.range.first }
            if (m == null) {
                out += parseLinks(rest)
                break
            }
            if (m.range.first > 0) out += parseLinks(rest.substring(0, m.range.first))
            val group = m.groupValues[1]
            out += when (m) {
                code -> Segment(group, code = true)
                bold -> Segment(group, bold = true)
                strike -> Segment(group, strike = true)
                else -> Segment(group, italic = true)
            }
            rest = rest.substring(m.range.last + 1)
        }
        return out
    }

    private fun parseLinks(text: String): List<Segment> {
        val out = mutableListOf<Segment>()
        var cursor = 0
        BARE_URL.findAll(text).forEach { m ->
            if (m.range.first > cursor) out += Segment(text.substring(cursor, m.range.first))
            val raw = trimTrailingPunctuation(m.value)
            if (raw.isNotEmpty()) {
                out += Segment(
                    text = raw,
                    url = if (raw.startsWith("www.")) "https://$raw" else raw
                )
            }
            // Отрезанная пунктуация должна остаться в тексте, поэтому курсор
            // двигаем на длину результата, а не на конец исходного совпадения.
            cursor = m.range.first + raw.length
        }
        if (cursor < text.length) out += Segment(text.substring(cursor))
        return out
    }

    /** «см. https://example.com/a.» — точка и запятая не часть адреса. */
    private fun trimTrailingPunctuation(url: String): String {
        var end = url.length
        while (end > 0 && TRAILING_PUNCTUATION.contains(url[end - 1])) end--
        if (end == url.length) return url
        val trimmed = url.substring(0, end)
        // Не срезаем точку, если она часть домена верхнего уровня или пути.
        return if (trimmed.isEmpty() || trimmed.last() == '/' || trimmed.last() == '-') url else trimmed
    }

    fun hasMarkdown(text: String): Boolean =
        BOLD.containsMatchIn(text) || STRIKE.containsMatchIn(text) ||
            INLINE_CODE.containsMatchIn(text) || CODE_BLOCK.containsMatchIn(text)
}

@Composable
fun MarkdownText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    currentUsername: String? = null,
    onLinkClick: (String) -> Unit = {}
) {
    val blocks = remember(text) { InlineMarkdown.parse(text) }
    val mentions = remember(text) { Mentions.hasMention(text) }
    if (blocks.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        blocks.forEach { block ->
            when (block) {
                is InlineMarkdown.Block.Inline -> {
                    val annotated = remember(block.segments, color, currentUsername, mentions) {
                        buildInlineAnnotatedString(block.segments, color, currentUsername, mentions)
                    }
                    Text(
                        text = annotated,
                        color = color,
                        fontSize = 15.sp,
                        lineHeight = 20.sp
                    )
                }

                is InlineMarkdown.Block.Code -> CodeBlockText(block.text, color)
            }
        }
    }
}

private fun buildInlineAnnotatedString(
    segments: List<InlineMarkdown.Segment>,
    color: Color,
    currentUsername: String?,
    highlightMentions: Boolean
): AnnotatedString = buildAnnotatedString {
    segments.forEach { seg ->
        val url = seg.url
        if (url != null) {
            pushLink(
                LinkAnnotation.Url(
                    url = url,
                    styles = TextLinkStyles(
                        SpanStyle(color = Purple500, textDecoration = TextDecoration.Underline)
                    )
                )
            )
            withStyle(seg.style()) { append(seg.text) }
            pop()
            return@forEach
        }

        if (!highlightMentions || !Mentions.hasMention(seg.text)) {
            withStyle(seg.style()) { append(seg.text) }
            return@forEach
        }

        var cursor = 0
        Mentions.findRanges(seg.text).forEach { (range, username) ->
            append(seg.text.substring(cursor, range.first))
            val isMe = currentUsername != null && username.equals(currentUsername, true)
            withStyle(
                SpanStyle(
                    color = Purple500,
                    fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                    textDecoration = if (isMe) TextDecoration.Underline else TextDecoration.None
                )
            ) {
                append(seg.text.substring(range.first, range.last + 1))
            }
            cursor = range.last + 1
        }
        if (cursor < seg.text.length) withStyle(seg.style()) { append(seg.text.substring(cursor)) }
    }
}

private fun InlineMarkdown.Segment.style(): SpanStyle = SpanStyle(
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    fontFamily = if (code) FontFamily.Monospace else null,
    color = if (strike) Color(0x8AFFFFFF) else Color.Unspecified,
    textDecoration = if (strike) TextDecoration.LineThrough else TextDecoration.None
)

@Composable
private fun CodeBlockText(code: String, color: Color) {
    Text(
        text = code,
        color = color,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier
            .padding(vertical = 2.dp)
            .fillMaxWidth()
            .background(color.copy(alpha = 0.10f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    )
}