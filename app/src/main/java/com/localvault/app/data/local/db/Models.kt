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
    val isWatched: Boolean,
    val isBookmarked: Boolean,
    val isPinned: Boolean,
    val isDraft: Boolean = false,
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
    val isDecoyVisible: Boolean,
    val createdAt: Long,
    val postCount: Int,
    val unwatchedCount: Int,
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
