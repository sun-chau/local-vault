package com.localvault.app.data.storage

import androidx.compose.ui.graphics.Color
import java.util.Locale
import java.util.concurrent.TimeUnit

object FormatUtils {
    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "00:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatRelativeTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diff = (nowMs - timestampMs).coerceAtLeast(0L)
        val seconds = TimeUnit.MILLISECONDS.toSeconds(diff)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
        val hours = TimeUnit.MILLISECONDS.toHours(diff)
        val days = TimeUnit.MILLISECONDS.toDays(diff)
        return when {
            seconds < 45 -> "just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days < 7 -> "${days}d ago"
            days < 30 -> "${days / 7}w ago"
            days < 365 -> "${days / 30}mo ago"
            else -> "${days / 365}y ago"
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun parseColorOrDefault(hex: String?, default: Color = Color(0xFF5E9EFF)): Color {
        if (hex.isNullOrBlank()) return default
        return runCatching {
            Color(android.graphics.Color.parseColor(hex.trim()))
        }.getOrDefault(default)
    }

    fun formatCommunityName(raw: String): String {
        val cleaned = raw.trim().removePrefix("r/").removePrefix("R/").trim()
        return if (cleaned.isEmpty()) "" else "r/$cleaned"
    }

    fun normalizeCommunityRawName(raw: String): String {
        return raw.trim().removePrefix("r/").removePrefix("R/").trim()
    }

    private val UUID_REGEX = Regex(
        """^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$""",
    )
    private val HEX_HASH_REGEX = Regex("""^[0-9a-fA-F]{16,}$""")
    private val LONG_RANDOM_TOKEN_REGEX = Regex("""^[A-Za-z0-9_-]{20,}$""")
    private val PURE_DIGITS_LONG_REGEX = Regex("""^\d{10,}$""")

    /**
     * Returns true when a filename stem looks like a raw hash, UUID, or opaque generated ID
     * (e.g., "92ee1578d1b49910a3b2c4d5" or "550e8400-e29b-41d4-a716-446655440000").
     */
    fun isHashLikeFilename(stem: String): Boolean {
        val cleaned = stem.trim()
        if (cleaned.isEmpty()) return true
        if (cleaned.contains(' ')) return false
        if (UUID_REGEX.matches(cleaned)) return true
        if (HEX_HASH_REGEX.matches(cleaned)) return true
        if (PURE_DIGITS_LONG_REGEX.matches(cleaned)) return true
        if (LONG_RANDOM_TOKEN_REGEX.matches(cleaned)) {
            val digitCount = cleaned.count { it.isDigit() }
            if (digitCount >= 4) return true
        }
        return false
    }

    /**
     * Converts a raw filename into a clean optional post title, returning empty string
     * for hash/UUID-like generated names so feeds stay clutter-free.
     */
    fun sanitizeMediaTitle(displayName: String?): String {
        if (displayName.isNullOrBlank()) return ""
        val stem = displayName.substringBeforeLast('.').trim()
        if (isHashLikeFilename(stem)) return ""
        val readable = stem.replace('_', ' ').replace(Regex("""\s+"""), " ").trim()
        return if (isHashLikeFilename(readable)) "" else readable
    }
}
