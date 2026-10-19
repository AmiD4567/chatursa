package com.chatursa.app.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.delay

/**
 * Подсветка `@упоминаний` в тексте сообщения. Раньше упоминания отображались
 * обычным текстом, хотя сервер шлёт отдельное событие `user_mentioned`.
 */
object Mentions {

    private val MENTION = Regex("(?<![\\w@])@([A-Za-z0-9_.-]{1,64})")

    fun hasMention(text: String): Boolean = MENTION.containsMatchIn(text)

    fun mentionedUsernames(text: String): List<String> =
        MENTION.findAll(text).map { it.groupValues[1] }.toList()

    /** Диапазоны символов и имя пользователя, для подсветки при отрисовке. */
    fun findRanges(text: String): List<Pair<IntRange, String>> =
        MENTION.findAll(text).map { m -> m.range to m.groupValues[1] }.toList()

    fun annotate(text: String, currentUsername: String?, accent: Color): AnnotatedString =
        buildAnnotatedString {
            var cursor = 0
            MENTION.findAll(text).forEach { m ->
                append(text.substring(cursor, m.range.first))
                val isMe = currentUsername != null && m.groupValues[1].equals(currentUsername, true)
                withStyle(
                    SpanStyle(
                        color = accent,
                        fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                        textDecoration = if (isMe) TextDecoration.Underline else TextDecoration.None
                    )
                ) {
                    append(m.value)
                }
                cursor = m.range.last + 1
            }
            if (cursor < text.length) append(text.substring(cursor))
        }
}

/** Человекочитаемый обратный отсчёт до самоуничтожения. */
@Composable
fun rememberSelfDestructCountdown(expiresAt: String?, now: () -> Long): Pair<Long, String>? {
    if (expiresAt.isNullOrBlank()) return null

    var tick by remember(expiresAt) { mutableLongStateOf(now()) }

    LaunchedEffect(expiresAt) {
        while (true) {
            delay(1000)
            tick = now()
        }
    }

    val remainingMs = parseIsoMillis(expiresAt) - tick
    if (remainingMs <= 0) return null

    val totalSeconds = remainingMs / 1000
    val label = if (totalSeconds >= 3600) {
        "⌛ ${totalSeconds / 3600} ч ${(totalSeconds % 3600) / 60} м"
    } else if (totalSeconds >= 60) {
        "⌛ ${totalSeconds / 60} м ${totalSeconds % 60} с"
    } else {
        "⌛ $totalSeconds с"
    }

    return remainingMs to label
}

private val ISO_PATTERNS = listOf(
    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
    "yyyy-MM-dd'T'HH:mm:ss'Z'",
    "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
    "yyyy-MM-dd'T'HH:mm:ssXXX"
)

fun parseIsoMillis(raw: String): Long {
    val normalized = raw.replace(" ", "T")
    for (p in ISO_PATTERNS) {
        val parsed = runCatching {
            java.text.SimpleDateFormat(p, java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
                isLenient = false
            }.parse(normalized)?.time
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return 0L
}

/** Пресеты самоуничтожения — те же значения, что в веб-версии. */
data class SelfDestructOption(val label: String, val seconds: Int)

val SelfDestructOptions = listOf(
    SelfDestructOption("Выключено", 0),
    SelfDestructOption("5 секунд", 5),
    SelfDestructOption("30 секунд", 30),
    SelfDestructOption("1 минута", 60),
    SelfDestructOption("5 минут", 300),
    SelfDestructOption("1 час", 3600),
    SelfDestructOption("24 часа", 86400)
)