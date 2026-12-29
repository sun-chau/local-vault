package com.localvault.app.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "communities",
    indices = [Index(value = ["name"], unique = true)],
)
data class CommunityEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val description: String = "",
    val accentColorHex: String = "#5E9EFF",
    val avatarPath: String? = null,
    val bannerPath: String? = null,
    val isDecoyVisible: Boolean = false,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "flairs",
    foreignKeys = [
        ForeignKey(
            entity = CommunityEntity::class,
            parentColumns = ["id"],
            childColumns = ["communityId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["communityId"]),
        Index(value = ["communityId", "label"], unique = true),
    ],
)
data class FlairEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val communityId: Long,
    val label: String,
    val colorHex: String = "#5E9EFF",
)

@Entity(
    tableName = "posts",
    foreignKeys = [
        ForeignKey(
            entity = CommunityEntity::class,
            parentColumns = ["id"],
            childColumns = ["communityId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = FlairEntity::class,
            parentColumns = ["id"],
            childColumns = ["flairId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["communityId"]),
        Index(value = ["flairId"]),
        Index(value = ["createdAt"]),
        Index(value = ["isBookmarked"]),
        Index(value = ["isDraft"]),
        Index(value = ["deletedAt"]),
        Index(value = ["contentHash"]),
    ],
)
data class PostEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val communityId: Long,
    val flairId: Long? = null,
    val title: String,
    val postType: PostType,
    val bodyText: String? = null,
    val url: String? = null,
    val domainBadge: String? = null,
    val localVideoPath: String? = null,
    val localImagePath: String? = null,
    val thumbnailPath: String? = null,
    val mimeType: String? = null,
    val contentHash: String? = null,
    val videoDurationMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val lastPlaybackPositionMs: Long = 0L,
    val isWatched: Boolean = false,
    val isBookmarked: Boolean = false,
    val isPinned: Boolean = false,
    val isDraft: Boolean = false,
    val deletedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "post_media",
    foreignKeys = [
        ForeignKey(
            entity = PostEntity::class,
            parentColumns = ["id"],
            childColumns = ["postId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["postId"])],
)
data class PostMediaEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val postId: Long,
    val relativePath: String,
    val mimeType: String? = null,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "post_links",
    foreignKeys = [
        ForeignKey(
            entity = PostEntity::class,
            parentColumns = ["id"],
            childColumns = ["postId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["postId"]),
        Index(value = ["url"]),
    ],
)
data class PostLinkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val postId: Long,
    val url: String,
    val domainBadge: String? = null,
    val caption: String? = null,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "post_notes",
    foreignKeys = [
        ForeignKey(
            entity = PostEntity::class,
            parentColumns = ["id"],
            childColumns = ["postId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PostNoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentNoteId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["postId"]),
        Index(value = ["parentNoteId"]),
    ],
)
data class PostNoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val postId: Long,
    val parentNoteId: Long? = null,
    val content: String,
    val videoTimestampMs: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "saved_collections",
    indices = [Index(value = ["name"], unique = true)],
)
data class SavedCollectionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "collection_post_cross_ref",
    primaryKeys = ["collectionId", "postId"],
    foreignKeys = [
        ForeignKey(
            entity = SavedCollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PostEntity::class,
            parentColumns = ["id"],
            childColumns = ["postId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["collectionId"]),
        Index(value = ["postId"]),
    ],
)
data class CollectionPostCrossRef(
    val collectionId: Long,
    val postId: Long,
)
