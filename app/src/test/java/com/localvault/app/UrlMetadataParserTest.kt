package com.localvault.app

import com.localvault.app.data.storage.UrlMetadataParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlMetadataParserTest {
    @Test
    fun `extracts url and title from shared text`() {
        val parsed = UrlMetadataParser.parseSharedText(
            sharedText = "Great Kotlin talk - https://www.youtube.com/watch?v=abc123.",
            subject = null,
        )
        assertEquals("https://www.youtube.com/watch?v=abc123", parsed.url)
        assertEquals("youtube.com", parsed.domainBadge)
        assertEquals("Great Kotlin talk", parsed.title)
    }

    @Test
    fun `prefers subject over remaining text when present`() {
        val parsed = UrlMetadataParser.parseSharedText(
            sharedText = "Read later https://m.reddit.com/r/androiddev/comments/123",
            subject = "Compose Performance Guide",
        )
        assertEquals("Compose Performance Guide", parsed.title)
        assertEquals("reddit.com", parsed.domainBadge)
    }

    @Test
    fun `auto prepends https for bare domains and rejects unsafe schemes`() {
        assertEquals("https://google.com", UrlMetadataParser.normalizeUrl("google.com"))
        assertEquals("https://reddit.com/r/androiddev", UrlMetadataParser.normalizeUrl("  reddit.com/r/androiddev  "))
        assertEquals("https://www.youtube.com/watch?v=1", UrlMetadataParser.normalizeUrl("www.youtube.com/watch?v=1"))
        assertEquals("https://localhost:8080/test", UrlMetadataParser.normalizeUrl("localhost:8080/test"))
        assertEquals("http://example.com/path", UrlMetadataParser.normalizeUrl("HTTP://example.com/path"))
        assertEquals("https://example.com/a%20b", UrlMetadataParser.normalizeUrl("example.com/a b"))
        assertEquals("google.com", UrlMetadataParser.extractDomain("google.com"))

        assertFalse(UrlMetadataParser.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(UrlMetadataParser.isSafeHttpUrl("file:///etc/passwd"))
        assertTrue(UrlMetadataParser.isSafeHttpUrl("https://example.com/path"))
        assertNull(UrlMetadataParser.normalizeUrl("javascript:void(0)"))
        assertNull(UrlMetadataParser.normalizeUrl("file:///etc/passwd"))
        assertNull(UrlMetadataParser.normalizeUrl("not a domain"))
    }

    @Test
    fun `handles plain text share without url`() {
        val parsed = UrlMetadataParser.parseSharedText(
            sharedText = "Quick offline thought\nSecond line details",
            subject = null,
        )
        assertNull(parsed.url)
        assertNull(parsed.domainBadge)
        assertEquals("Quick offline thought", parsed.title)
        assertEquals("Quick offline thought\nSecond line details", parsed.bodyText)
    }
}
