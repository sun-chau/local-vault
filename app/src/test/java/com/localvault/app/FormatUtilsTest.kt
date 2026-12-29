package com.localvault.app

import com.localvault.app.data.storage.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatUtilsTest {
    @Test
    fun `formats durations accurately`() {
        assertEquals("00:00", FormatUtils.formatDuration(0))
        assertEquals("02:14", FormatUtils.formatDuration(134_000))
        assertEquals("1:05:09", FormatUtils.formatDuration(3_909_000))
    }

    @Test
    fun `formats relative times`() {
        val now = 1_000_000_000L
        assertEquals("just now", FormatUtils.formatRelativeTime(now - 10_000, now))
        assertEquals("5m ago", FormatUtils.formatRelativeTime(now - 5 * 60_000L, now))
        assertEquals("2h ago", FormatUtils.formatRelativeTime(now - 2 * 3_600_000L, now))
        assertEquals("3d ago", FormatUtils.formatRelativeTime(now - 3 * 86_400_000L, now))
    }

    @Test
    fun `formats community names consistently`() {
        assertEquals("r/WatchLater", FormatUtils.formatCommunityName("WatchLater"))
        assertEquals("r/WatchLater", FormatUtils.formatCommunityName("r/WatchLater"))
        assertEquals("WatchLater", FormatUtils.normalizeCommunityRawName("r/WatchLater"))
    }

    @Test
    fun `filters hash and uuid filenames while keeping human titles`() {
        assertEquals("", FormatUtils.sanitizeMediaTitle("92ee1578d1b49910c3a4b5d6.jpg"))
        assertEquals("", FormatUtils.sanitizeMediaTitle("550e8400-e29b-41d4-a716-446655440000.mp4"))
        assertEquals("", FormatUtils.sanitizeMediaTitle("A1B2C3D4E5F6G7H8123456.png"))
        assertEquals("", FormatUtils.sanitizeMediaTitle("1735241234567.jpg"))
        assertEquals("Summer Trip Clip", FormatUtils.sanitizeMediaTitle("Summer_Trip_Clip.mp4"))
        assertEquals("Recipe Notes", FormatUtils.sanitizeMediaTitle("Recipe Notes.png"))
    }
}
