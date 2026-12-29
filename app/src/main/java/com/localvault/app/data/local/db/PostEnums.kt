package com.localvault.app.data.local.db

enum class PostType {
    VIDEO,
    IMAGE,
    AUDIO,
    LINK,
    TEXT,
}

enum class SortOrder(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    UNWATCHED_FIRST("Unwatched First"),
}

enum class PlaybackMode(val label: String) {
    OFF("Off"),
    LOOP("Loop"),
    AUTO_NEXT("Auto-Next"),
}

enum class CommunitySortOrder(val label: String) {
    RECENT_ACTIVITY("Recent Activity"),
    MOST_POSTS("Most Posts"),
    ALPHABETICAL("Alphabetical A–Z"),
}

enum class TrashAutoEmptyOption(val days: Int, val label: String) {
    NEVER(0, "Never"),
    DAYS_7(7, "After 7 days"),
    DAYS_30(30, "After 30 days");

    companion object {
        fun fromDays(days: Int): TrashAutoEmptyOption =
            entries.firstOrNull { it.days == days } ?: NEVER
    }
}

enum class FeedDensity(val label: String) {
    CARD("Card"),
    CLASSIC("Classic"),
}

enum class ReaderFontScale(val label: String, val multiplier: Float) {
    SMALL("Small", 0.90f),
    NORMAL("Normal", 1.0f),
    LARGE("Large", 1.18f),
}

enum class ReaderLineSpacing(val label: String, val multiplier: Float) {
    COMPACT("Compact", 1.28f),
    NORMAL("Normal", 1.45f),
    RELAXED("Relaxed", 1.65f),
}
