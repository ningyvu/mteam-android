package com.ningyvu.mteam.util

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val dateTimePatterns = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
    )

    private val shortDateFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
    private val fullDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB", "PB")
        var value = bytes.toDouble()
        var unitIdx = 0
        while (value >= 1024.0 && unitIdx < units.lastIndex) {
            value /= 1024.0
            unitIdx++
        }
        return if (unitIdx == 0) {
            "${bytes} B"
        } else {
            String.format(Locale.US, "%.2f %s", value, units[unitIdx])
        }
    }

    fun formatBonus(value: Double): String {
        return when {
            value >= 1_000_000 -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
            value >= 10_000 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
            else -> String.format(Locale.US, "%.1f", value)
        }
    }

    fun formatShareRate(rate: Double): String {
        return if (rate < 0) "∞" else String.format(Locale.US, "%.2f", rate)
    }

    fun parseDateTime(raw: String?): LocalDateTime? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null

        // Epoch millis or seconds
        text.toLongOrNull()?.let { epoch ->
            val millis = if (epoch < 10_000_000_000L) epoch * 1000L else epoch
            return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
        }

        // ISO-8601 instant with Z or offset
        runCatching {
            return LocalDateTime.ofInstant(Instant.parse(text), ZoneId.systemDefault())
        }

        for (formatter in dateTimePatterns) {
            runCatching {
                return LocalDateTime.parse(text, formatter)
            }
        }
        return null
    }

    fun formatRelativeTime(raw: String?, now: LocalDateTime = LocalDateTime.now()): String {
        val parsed = parseDateTime(raw) ?: return raw.orEmpty()
        val duration = Duration.between(parsed, now)
        val seconds = duration.seconds
        return when {
            seconds < 0 -> parsed.format(shortDateFormatter)
            seconds < 60 -> "刚刚"
            seconds < 3600 -> "${seconds / 60}分钟前"
            seconds < 86400 -> "${seconds / 3600}小时前"
            seconds < 86400 * 7 -> "${seconds / 86400}天前"
            parsed.year == now.year -> parsed.format(shortDateFormatter)
            else -> parsed.format(fullDateFormatter)
        }
    }

    fun formatRemainingTime(raw: String?, now: LocalDateTime = LocalDateTime.now()): String? {
        val parsed = parseDateTime(raw) ?: return null
        val duration = Duration.between(now, parsed)
        val totalMinutes = duration.toMinutes()
        if (totalMinutes <= 0) return null
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60
        return when {
            days > 0 -> "剩${days}天${hours}时"
            hours > 0 -> "剩${hours}时${minutes}分"
            else -> "剩${abs(minutes)}分"
        }
    }

    fun buildTorrentFileName(name: String): String {
        val cleaned = name
            .replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_")
            .trim()
            .take(100)
            .ifBlank { "mteam_torrent_${System.currentTimeMillis()}" }
        return if (cleaned.endsWith(".torrent", ignoreCase = true)) cleaned else "$cleaned.torrent"
    }
}
