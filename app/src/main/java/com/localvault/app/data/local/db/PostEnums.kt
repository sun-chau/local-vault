package com.localvault.app.data.local.db

enum class PostType {
    VIDEO,
    IMAGE,
    LINK,
    TEXT,
}

enum class SortOrder(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    UNWATCHED_FIRST("Unwatched First"),
}
