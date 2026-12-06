package com.dinesh.raindrop.ui.common

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * The short date used in mono metadata: "2H AGO", "YESTERDAY", "3 DEC", or "3 DEC 2025" for
 * another year. Callers set it in capitals.
 */
fun metaTime(iso: String, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val then = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val elapsed = Duration.between(then, now)
    val thenDay = then.atZone(zone).toLocalDate()
    val today = now.atZone(zone).toLocalDate()
    return when {
        elapsed.toMinutes() < 1 -> "just now"
        elapsed.toMinutes() < 60 -> "${elapsed.toMinutes()} min ago"
        elapsed.toHours() < 24 && thenDay == today -> "${elapsed.toHours()}h ago"
        ChronoUnit.DAYS.between(thenDay, today) == 1L -> "yesterday"
        thenDay.year == today.year -> DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()).format(thenDay)
        else -> fullDate(iso, zone)
    }
}

/** "3 Dec 2026". */
fun fullDate(iso: String, zone: ZoneId = ZoneId.systemDefault()): String {
    val then = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    return DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()).format(then.atZone(zone))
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

/** "example.com" from "https://www.example.com/a/b?c", for showing a link before it is saved. */
fun domainOf(link: String): String =
    link.trim().substringAfter("://", link.trim()).substringBefore('/').substringBefore('?').removePrefix("www.")
