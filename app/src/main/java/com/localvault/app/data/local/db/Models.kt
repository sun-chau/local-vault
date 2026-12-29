package com.localvault.app.data.local.db

data class PostCardItem(
    val id: Long,
    val communityId: Long,
    val communityName: String,
    val communityColorHex: String,
    val communityAvatarPath: String? = null,
    val flairId: Long?,
    val flairLabel: String?,
    val flairColorHex: String?,
    val title: String,
    val postType: PostType,
    val bodyText: String?,
    val url: String?,
    val domainBadge: String?,
    val localVideoPath: String?,
    val localImagePath: String?,
    val thumbnailPath: String?,
    val mimeType: String?,
    val contentHash: String?,
    val videoDurationMs: Long,
    val videoWidth: Int,
    val videoHeight: Int,
    val lastPlaybackPositionMs: Long = 0L,
    val isWatched: Boolean,
    val isBookmarked: Boolean,
    val isPinned: Boolean,
    val isDraft: Boolean = false,
    val deletedAt: Long? = null,
    val createdAt: Long,
    val noteCount: Int,
    val mediaCount: Int,
)

data class CommunityWithStats(
    val id: Long,
    val name: String,
    val description: String,
    val accentColorHex: String,
    val avatarPath: String? = null,
    val bannerPath: String? = null,
    val isDecoyVisible: Boolean,
    val isPinned: Boolean = false,
    val createdAt: Long,
    val postCount: Int,
    val unwatchedCount: Int,
    val lastActivityAt: Long = 0L,
)

data class MediaPaths(
    val localVideoPath: String?,
    val localImagePath: String?,
    val thumbnailPath: String?,
)

data class DuplicatePostMatch(
    val postId: Long,
    val title: String,
    val communityName: String,
)

data class PostFileBreakdownRow(
    val postId: Long,
    val communityId: Long,
    val communityName: String,
    val communityColorHex: String,
    val title: String,
    val localVideoPath: String?,
    val localImagePath: String?,
    val thumbnailPath: String?,
)

data class CommunityStorageItem(
    val communityId: Long,
    val communityName: String,
    val colorHex: String,
    val bytes: Long,
)

data class LargeFileItem(
    val displayLabel: String,
    val communityName: String?,
    val sizeBytes: Long,
    val relativePath: String,
)

data class StorageBreakdown(
    val byCommunity: List<CommunityStorageItem>,
    val largestFiles: List<LargeFileItem>,
)

data class PostMediaPathPair(
    val postId: Long,
    val relativePath: String,
)

data class LinkDraftInput(
    val url: String,
    val caption: String = "",
)

data class SavedCollectionWithStats(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val itemCount: Int,
    val coverThumbPaths: List<String> = emptyList(),
)

data class VaultInsights(
    val totalPosts: Int = 0,
    val videoCount: Int = 0,
    val imageCount: Int = 0,
    val audioCount: Int = 0,
    val linkCount: Int = 0,
    val textCount: Int = 0,
    val watchedCount: Int = 0,
    val topCommunities: List<Pair<String, Int>> = emptyList(),
) {
    val completionPercent: Int
        get() = if (totalPosts <= 0) 0 else ((watchedCount * 100f) / totalPosts).toInt().coerceIn(0, 100)
}
