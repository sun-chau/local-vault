package com.localvault.app.data.storage

import java.net.URI

data class ParsedSharedText(
    val title: String,
    val url: String?,
    val domainBadge: String?,
    val bodyText: String?,
)

object UrlMetadataParser {
    private val URL_REGEX = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)
    private val BLOCKED_SCHEME_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""")
    private val TRAILING_PUNCTUATION = setOf('.', ',', ';', ':', ')', ']', '!', '?')

    fun extractFirstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = URL_REGEX.find(text)?.value ?: return null
        return match.trimEnd { it in TRAILING_PUNCTUATION }.takeIf { isSafeHttpUrl(it) }
    }

    fun extractDomain(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val normalized = normalizeUrl(url) ?: return null
        return runCatching {
            val host = URI(normalized).host?.lowercase()?.trim()
            if (host.isNullOrBlank()) null else host.removePrefix("www.").removePrefix("m.")
        }.getOrNull()
    }

    /**
     * Normalizes user-typed or shared URLs:
     * - Trims whitespace and encodes stray literal spaces.
     * - Auto-prepends "https://" when neither "http://" nor "https://" is present.
     * - Rejects non-HTTP schemes (e.g., javascript:, file:, data:, intent:).
     * - Requires a valid host (contains a dot or is localhost).
     */
    fun normalizeUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim().trim('\u200B', '\uFEFF')
        if (trimmed.isEmpty()) return null

        val hasHttpScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)

        val candidate = if (hasHttpScheme) {
            val schemeEnd = trimmed.indexOf("://")
            val scheme = trimmed.substring(0, schemeEnd).lowercase()
            "$scheme${trimmed.substring(schemeEnd)}"
        } else {
            // Check for explicit non-http scheme (avoiding false positives on host:port like localhost:8080)
            val schemeMatch = BLOCKED_SCHEME_REGEX.find(trimmed)
            if (schemeMatch != null) {
                val afterColon = trimmed.substring(schemeMatch.value.length)
                val looksLikePort = afterColon.isNotEmpty() && afterColon.takeWhile { it != '/' && it != '?' && it != '#' }.all { it.isDigit() }
                if (!looksLikePort) return null
            }
            "https://${trimmed.trimStart('/')}"
        }.replace(" ", "%20")

        if (!isSafeHttpUrl(candidate)) return null

        return runCatching {
            val uri = URI(candidate)
            val host = uri.host?.lowercase()?.trim().orEmpty()
            val validHost = host.isNotEmpty() &&
                !host.contains(' ') &&
                (host == "localhost" || host.contains('.')) &&
                !host.startsWith('.') &&
                !host.endsWith('.')
            if (validHost) candidate else null
        }.getOrNull()
    }

    fun isSafeHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return runCatching {
            val uri = URI(url.trim())
            val scheme = uri.scheme?.lowercase()
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun parseSharedText(sharedText: String?, subject: String?): ParsedSharedText {
        val cleanedText = sharedText?.trim().orEmpty()
        val cleanedSubject = subject?.trim()?.takeIf { it.isNotEmpty() }
        val rawMatch = URL_REGEX.find(cleanedText)?.value
        val url = rawMatch?.trimEnd { it in TRAILING_PUNCTUATION }?.takeIf { isSafeHttpUrl(it) }
        val domain = extractDomain(url)

        return if (rawMatch != null && url != null) {
            val remaining = cleanedText
                .replace(rawMatch, "")
                .trim()
                .trim('-', '|', '—', '–', ':')
                .trim()
            val title = when {
                !cleanedSubject.isNullOrBlank() -> cleanedSubject
                remaining.isNotBlank() -> remaining.lineSequence().first().take(160)
                !domain.isNullOrBlank() -> domain
                else -> "Saved Link"
            }
            val body = remaining.takeIf { it.isNotBlank() && it != title }
            ParsedSharedText(
                title = title,
                url = url,
                domainBadge = domain,
                bodyText = body,
            )
        } else {
            val firstLine = cleanedText.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
            val title = when {
                !cleanedSubject.isNullOrBlank() -> cleanedSubject
                !firstLine.isNullOrBlank() -> firstLine.take(120)
                else -> "Saved Note"
            }
            ParsedSharedText(
                title = title,
                url = null,
                domainBadge = null,
                bodyText = cleanedText.takeIf { it.isNotBlank() },
            )
        }
    }
}
