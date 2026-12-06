package com.dinesh.raindrop.ui.common

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "5 min ago", "3 h ago", "2 d ago", then a short date. */
fun relativeTime(iso: String, now: Instant = Instant.now()): String {
    val then = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val elapsed = Duration.between(then, now)
    return when {
        elapsed.toMinutes() < 1 -> "just now"
        elapsed.toMinutes() < 60 -> "${elapsed.toMinutes()} min ago"
        elapsed.toHours() < 24 -> "${elapsed.toHours()} h ago"
        elapsed.toDays() < 7 -> "${elapsed.toDays()} d ago"
        else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withZone(ZoneId.systemDefault())
            .format(then)
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}

private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

/** Splits text shared from another app into a link and a title, e.g. "Great read https://x.y/z". */
fun parseSharedText(text: String?, subject: String? = null): Pair<String?, String> {
    val raw = text.orEmpty()
    val link = URL_REGEX.find(raw)?.value?.trimEnd('.', ',', ')', ']')
    val leftover = if (link == null) raw else raw.replace(link, "")
    val title = subject?.takeIf { it.isNotBlank() } ?: leftover.trim().trim('-', '|', ':').trim()
    return link to title
}

fun isWebLink(text: String): Boolean = URL_REGEX.matchEntire(text.trim()) != null
