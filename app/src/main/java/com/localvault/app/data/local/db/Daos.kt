package com.localvault.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CommunityDao {
    @Query(
        """
        SELECT
            c.id,
            c.name,
            c.description,
            c.accentColorHex,
            c.avatarPath,
            c.bannerPath,
            c.isDecoyVisible,
            c.isPinned,
            c.createdAt,
            COUNT(p.id) AS postCount,
            COALESCE(SUM(CASE WHEN p.id IS NOT NULL AND p.isWatched = 0 THEN 1 ELSE 0 END), 0) AS unwatchedCount,
            COALESCE(MAX(p.createdAt), c.createdAt) AS lastActivityAt
        FROM communities c
        LEFT JOIN posts p ON p.communityId = c.id AND p.isDraft = 0 AND p.deletedAt IS NULL
        WHERE (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        GROUP BY c.id
        ORDER BY c.isPinned DESC, c.name COLLATE NOCASE ASC
        """,
    )
    fun observeCommunitiesWithStats(decoyOnly: Boolean): Flow<List<CommunityWithStats>>

    @Query(
        """
        SELECT * FROM communities
        WHERE (:decoyOnly = 0 OR isDecoyVisible = 1)
        ORDER BY isPinned DESC, name COLLATE NOCASE ASC
        """,
    )
    fun observeAll(decoyOnly: Boolean): Flow<List<CommunityEntity>>

    @Query(
        """
        SELECT * FROM communities
        WHERE (:decoyOnly = 0 OR isDecoyVisible = 1)
        ORDER BY isPinned DESC, name COLLATE NOCASE ASC
        """,
    )
    suspend fun getAll(decoyOnly: Boolean): List<CommunityEntity>

    @Query("UPDATE communities SET isPinned = :isPinned WHERE id = :id")
    suspend fun setPinned(id: Long, isPinned: Boolean)

    @Query(
        """
        SELECT * FROM communities
        WHERE id = :id AND (:decoyOnly = 0 OR isDecoyVisible = 1)
        LIMIT 1
        """,
    )
    fun observeById(id: Long, decoyOnly: Boolean): Flow<CommunityEntity?>

    @Query("SELECT * FROM communities WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CommunityEntity?

    @Query("SELECT COUNT(*) FROM communities")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(community: CommunityEntity): Long

    @Update
    suspend fun update(community: CommunityEntity)

    @Query("SELECT avatarPath FROM communities WHERE avatarPath IS NOT NULL AND avatarPath != ''")
    suspend fun getAllAvatarPaths(): List<String>

    @Query("SELECT bannerPath FROM communities WHERE bannerPath IS NOT NULL AND bannerPath != ''")
    suspend fun getAllBannerPaths(): List<String>

    @Query("DELETE FROM communities WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface FlairDao {
    @Query("SELECT * FROM flairs WHERE communityId = :communityId ORDER BY label COLLATE NOCASE ASC")
    fun observeByCommunity(communityId: Long): Flow<List<FlairEntity>>

    @Query("SELECT * FROM flairs WHERE communityId = :communityId ORDER BY label COLLATE NOCASE ASC")
    suspend fun getByCommunity(communityId: Long): List<FlairEntity>

    @Query("SELECT * FROM flairs ORDER BY id ASC")
    suspend fun getAll(): List<FlairEntity>

    @Query(
        """
        SELECT f.* FROM flairs f
        INNER JOIN communities c ON c.id = f.communityId
        WHERE (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        ORDER BY f.label COLLATE NOCASE ASC
        """,
    )
    fun observeAll(decoyOnly: Boolean): Flow<List<FlairEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(flair: FlairEntity): Long

    @Update
    suspend fun update(flair: FlairEntity)

    @Query("DELETE FROM flairs WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PostDao {
    @Query(
        """
        SELECT
            p.id,
            p.communityId,
            c.name AS communityName,
            c.accentColorHex AS communityColorHex,
            c.avatarPath AS communityAvatarPath,
            p.flairId,
            f.label AS flairLabel,
            f.colorHex AS flairColorHex,
            p.title,
            p.postType,
            p.bodyText,
            p.url,
            p.domainBadge,
            p.localVideoPath,
            p.localImagePath,
            p.thumbnailPath,
            p.mimeType,
            p.contentHash,
            p.videoDurationMs,
            p.videoWidth,
            p.videoHeight,
            p.lastPlaybackPositionMs,
            p.isWatched,
            p.isBookmarked,
            p.isPinned,
            p.isDraft,
            p.deletedAt,
            p.createdAt,
            (SELECT COUNT(*) FROM post_notes n WHERE n.postId = p.id) AS noteCount,
            (SELECT COUNT(*) FROM post_media m WHERE m.postId = p.id) AS mediaCount
        FROM posts p
        INNER JOIN communities c ON c.id = p.communityId
        LEFT JOIN flairs f ON f.id = p.flairId
        WHERE (:decoyOnly = 0 OR c.isDecoyVisible = 1)
          AND p.isDraft = 0
          AND p.deletedAt IS NULL
          AND (:communityId IS NULL OR p.communityId = :communityId)
          AND (:flairId IS NULL OR p.flairId = :flairId)
          AND (:postType IS NULL OR p.postType = :postType)
          AND (:onlyBookmarked = 0 OR p.isBookmarked = 1)
          AND (:onlyUnwatched = 0 OR p.isWatched = 0)
          AND (
              :searchQuery = ''
              OR p.title LIKE '%' || :searchQuery || '%'
              OR COALESCE(p.bodyText, '') LIKE '%' || :searchQuery || '%'
              OR COALESCE(p.domainBadge, '') LIKE '%' || :searchQuery || '%'
              OR EXISTS (
                  SELECT 1 FROM post_notes n
                  WHERE n.postId = p.id AND n.content LIKE '%' || :searchQuery || '%'
              )
          )
        ORDER BY
            p.isPinned DESC,
            CASE WHEN :sortOrder = 'UNWATCHED_FIRST' THEN p.isWatched ELSE 0 END ASC,
            CASE WHEN :sortOrder = 'OLDEST' THEN p.createdAt ELSE 0 END ASC,
            CASE WHEN :sortOrder != 'OLDEST' THEN p.createdAt ELSE 0 END DESC,
            p.id DESC
        """,
    )
    fun observeFeed(
        searchQuery: String,
        communityId: Long?,
        flairId: Long?,
        postType: String?,
        onlyBookmarked: Boolean,
        onlyUnwatched: Boolean,
        sortOrder: String,
        decoyOnly: Boolean,
    ): Flow<List<PostCardItem>>

    @Query(
        """
        SELECT
            p.id,
            p.communityId,
            c.name AS communityName,
            c.accentColorHex AS communityColorHex,
            c.avatarPath AS communityAvatarPath,
            p.flairId,
            f.label AS flairLabel,
            f.colorHex AS flairColorHex,
            p.title,
            p.postType,
            p.bodyText,
            p.url,
            p.domainBadge,
            p.localVideoPath,
            p.localImagePath,
            p.thumbnailPath,
            p.mimeType,
            p.contentHash,
            p.videoDurationMs,
            p.videoWidth,
            p.videoHeight,
            p.lastPlaybackPositionMs,
            p.isWatched,
            p.isBookmarked,
            p.isPinned,
            p.isDraft,
            p.deletedAt,
            p.createdAt,
            (SELECT COUNT(*) FROM post_notes n WHERE n.postId = p.id) AS noteCount,
            (SELECT COUNT(*) FROM post_media m WHERE m.postId = p.id) AS mediaCount
        FROM posts p
        INNER JOIN communities c ON c.id = p.communityId
        LEFT JOIN flairs f ON f.id = p.flairId
        WHERE p.id = :postId
          AND (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        LIMIT 1
        """,
    )
    fun observePostDetail(postId: Long, decoyOnly: Boolean): Flow<PostCardItem?>

    @Query(
        """
        SELECT
            p.id,
            p.communityId,
            c.name AS communityName,
            c.accentColorHex AS communityColorHex,
            c.avatarPath AS communityAvatarPath,
            p.flairId,
            f.label AS flairLabel,
            f.colorHex AS flairColorHex,
            p.title,
            p.postType,
            p.bodyText,
            p.url,
            p.domainBadge,
            p.localVideoPath,
            p.localImagePath,
            p.thumbnailPath,
            p.mimeType,
            p.contentHash,
            p.videoDurationMs,
            p.videoWidth,
            p.videoHeight,
            p.lastPlaybackPositionMs,
            p.isWatched,
            p.isBookmarked,
            p.isPinned,
            p.isDraft,
            p.deletedAt,
            p.createdAt,
            (SELECT COUNT(*) FROM post_notes n WHERE n.postId = p.id) AS noteCount,
            (SELECT COUNT(*) FROM post_media m WHERE m.postId = p.id) AS mediaCount
        FROM posts p
        INNER JOIN communities c ON c.id = p.communityId
        LEFT JOIN flairs f ON f.id = p.flairId
        WHERE p.isDraft = 1
          AND p.deletedAt IS NULL
          AND (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        ORDER BY p.createdAt DESC, p.id DESC
        """,
    )
    fun observeDrafts(decoyOnly: Boolean): Flow<List<PostCardItem>>

    @Query(
        """
        SELECT
            p.id,
            p.communityId,
            c.name AS communityName,
            c.accentColorHex AS communityColorHex,
            c.avatarPath AS communityAvatarPath,
            p.flairId,
            f.label AS flairLabel,
            f.colorHex AS flairColorHex,
            p.title,
            p.postType,
            p.bodyText,
            p.url,
            p.domainBadge,
            p.localVideoPath,
            p.localImagePath,
            p.thumbnailPath,
            p.mimeType,
            p.contentHash,
            p.videoDurationMs,
            p.videoWidth,
            p.videoHeight,
            p.lastPlaybackPositionMs,
            p.isWatched,
            p.isBookmarked,
            p.isPinned,
            p.isDraft,
            p.deletedAt,
            p.createdAt,
            (SELECT COUNT(*) FROM post_notes n WHERE n.postId = p.id) AS noteCount,
            (SELECT COUNT(*) FROM post_media m WHERE m.postId = p.id) AS mediaCount
        FROM posts p
        INNER JOIN communities c ON c.id = p.communityId
        LEFT JOIN flairs f ON f.id = p.flairId
        WHERE p.deletedAt IS NOT NULL
          AND (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        ORDER BY p.deletedAt DESC, p.id DESC
        """,
    )
    fun observeTrashed(decoyOnly: Boolean): Flow<List<PostCardItem>>

    @Query(
        """
        SELECT p.id FROM posts p
        INNER JOIN communities c ON c.id = p.communityId
        WHERE p.deletedAt IS NOT NULL
          AND (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        """,
    )
    suspend fun getTrashedPostIds(decoyOnly: Boolean): List<Long>

    @Query(
        """
        SELECT id FROM posts
        WHERE deletedAt IS NOT NULL AND deletedAt <= :cutoffEpochMs
        """,
    )
    suspend fun getExpiredTrashedPostIds(cutoffEpochMs: Long): List<Long>

    @Query("SELECT * FROM posts")
    suspend fun getAll(): List<PostEntity>

    @Query("SELECT * FROM posts WHERE communityId = :communityId AND isDraft = 0 AND deletedAt IS NULL")
    suspend fun getActiveByCommunity(communityId: Long): List<PostEntity>

    @Query("UPDATE posts SET deletedAt = :deletedAt WHERE id = :postId")
    suspend fun softDeleteById(postId: Long, deletedAt: Long)

    @Query("UPDATE posts SET deletedAt = :deletedAt WHERE id IN (:postIds)")
    suspend fun bulkSoftDelete(postIds: List<Long>, deletedAt: Long)

    @Query("UPDATE posts SET deletedAt = NULL WHERE id = :postId")
    suspend fun restoreFromTrash(postId: Long)

    @Query(
        """
        SELECT p.id AS postId, p.title AS title, c.name AS communityName
        FROM posts p
        INNER JOIN communities c ON c.id = p.communityId
        WHERE p.url = :normalizedUrl
          AND p.isDraft = 0
          AND p.deletedAt IS NULL
          AND (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        LIMIT 1
        """,
    )
    suspend fun findDuplicateByUrl(normalizedUrl: String, decoyOnly: Boolean): DuplicatePostMatch?

    @Query(
        """
        SELECT p.id AS postId, p.title AS title, c.name AS communityName
        FROM posts p
        INNER JOIN communities c ON c.id = p.communityId
        WHERE p.contentHash = :contentHash
          AND p.isDraft = 0
          AND p.deletedAt IS NULL
          AND (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        LIMIT 1
        """,
    )
    suspend fun findDuplicateByHash(contentHash: String, decoyOnly: Boolean): DuplicatePostMatch?

    @Query("SELECT * FROM posts WHERE id = :postId LIMIT 1")
    suspend fun getById(postId: Long): PostEntity?

    @Query("SELECT localVideoPath, localImagePath, thumbnailPath FROM posts WHERE id = :postId LIMIT 1")
    suspend fun getMediaPathsByPostId(postId: Long): MediaPaths?

    @Query("SELECT localVideoPath, localImagePath, thumbnailPath FROM posts WHERE communityId = :communityId")
    suspend fun getMediaPathsByCommunityId(communityId: Long): List<MediaPaths>

    @Query(
        """
        SELECT localVideoPath, localImagePath, thumbnailPath FROM posts
        WHERE localVideoPath IS NOT NULL OR localImagePath IS NOT NULL OR thumbnailPath IS NOT NULL
        """,
    )
    suspend fun getAllReferencedMediaPaths(): List<MediaPaths>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(post: PostEntity): Long

    @Update
    suspend fun update(post: PostEntity)

    @Query("UPDATE posts SET isWatched = :isWatched WHERE id = :postId")
    suspend fun setWatched(postId: Long, isWatched: Boolean)

    @Query("UPDATE posts SET lastPlaybackPositionMs = :positionMs WHERE id = :postId")
    suspend fun setLastPlaybackPosition(postId: Long, positionMs: Long)

    @Query("UPDATE posts SET lastPlaybackPositionMs = :positionMs, isWatched = 1 WHERE id = :postId")
    suspend fun setPlaybackProgressAndWatched(postId: Long, positionMs: Long)

    @Query(
        """
        SELECT
            p.id AS postId,
            p.communityId,
            c.name AS communityName,
            c.accentColorHex AS communityColorHex,
            p.title,
            p.localVideoPath,
            p.localImagePath,
            p.thumbnailPath
        FROM posts p
        INNER JOIN communities c ON c.id = p.communityId
        WHERE p.deletedAt IS NULL
          AND (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        """,
    )
    suspend fun getPostFileBreakdownRows(decoyOnly: Boolean): List<PostFileBreakdownRow>

    @Query("UPDATE posts SET isBookmarked = :isBookmarked WHERE id = :postId")
    suspend fun setBookmarked(postId: Long, isBookmarked: Boolean)

    @Query("UPDATE posts SET isPinned = :isPinned WHERE id = :postId")
    suspend fun setPinned(postId: Long, isPinned: Boolean)

    @Query("UPDATE posts SET communityId = :communityId, flairId = NULL WHERE id IN (:postIds)")
    suspend fun bulkMoveToCommunity(postIds: List<Long>, communityId: Long)

    @Query("UPDATE posts SET flairId = :flairId WHERE id IN (:postIds)")
    suspend fun bulkSetFlair(postIds: List<Long>, flairId: Long?)

    @Query("UPDATE posts SET isWatched = :isWatched WHERE id IN (:postIds)")
    suspend fun bulkSetWatched(postIds: List<Long>, isWatched: Boolean)

    @Query("UPDATE posts SET isBookmarked = :isBookmarked WHERE id IN (:postIds)")
    suspend fun bulkSetBookmarked(postIds: List<Long>, isBookmarked: Boolean)

    @Query("DELETE FROM posts WHERE id = :postId")
    suspend fun deleteById(postId: Long)
}

@Dao
interface PostMediaDao {
    @Query("SELECT * FROM post_media WHERE postId = :postId ORDER BY sortOrder ASC, id ASC")
    fun observeByPost(postId: Long): Flow<List<PostMediaEntity>>

    @Query("SELECT * FROM post_media ORDER BY postId ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<PostMediaEntity>>

    @Query("SELECT * FROM post_media WHERE postId = :postId ORDER BY sortOrder ASC, id ASC")
    suspend fun getByPost(postId: Long): List<PostMediaEntity>

    @Query(
        """
        SELECT m.relativePath FROM post_media m
        INNER JOIN posts p ON p.id = m.postId
        WHERE p.communityId = :communityId
        """,
    )
    suspend fun getRelativePathsByCommunityId(communityId: Long): List<String>

    @Query("SELECT postId, relativePath FROM post_media")
    suspend fun getAllPostMediaPairs(): List<PostMediaPathPair>

    @Query("SELECT relativePath FROM post_media")
    suspend fun getAllRelativePaths(): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<PostMediaEntity>)

    @Query("DELETE FROM post_media WHERE postId = :postId")
    suspend fun deleteByPostId(postId: Long)
}

@Dao
interface PostLinkDao {
    @Query("SELECT * FROM post_links WHERE postId = :postId ORDER BY sortOrder ASC, id ASC")
    fun observeByPost(postId: Long): Flow<List<PostLinkEntity>>

    @Query("SELECT * FROM post_links ORDER BY postId ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<PostLinkEntity>>

    @Query("SELECT * FROM post_links WHERE postId = :postId ORDER BY sortOrder ASC, id ASC")
    suspend fun getByPost(postId: Long): List<PostLinkEntity>

    @Query("SELECT * FROM post_links WHERE postId IN (:postIds) ORDER BY postId ASC, sortOrder ASC, id ASC")
    suspend fun getByPostIds(postIds: List<Long>): List<PostLinkEntity>

    @Query("SELECT * FROM post_links ORDER BY postId ASC, sortOrder ASC, id ASC")
    suspend fun getAll(): List<PostLinkEntity>

    @Query(
        """
        SELECT p.id AS postId, p.title AS title, c.name AS communityName
        FROM post_links l
        INNER JOIN posts p ON p.id = l.postId
        INNER JOIN communities c ON c.id = p.communityId
        WHERE l.url = :normalizedUrl
          AND p.isDraft = 0
          AND p.deletedAt IS NULL
          AND (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        LIMIT 1
        """,
    )
    suspend fun findDuplicateByUrl(normalizedUrl: String, decoyOnly: Boolean): DuplicatePostMatch?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<PostLinkEntity>)

    @Query("DELETE FROM post_links WHERE postId = :postId")
    suspend fun deleteByPostId(postId: Long)
}

@Dao
interface PostNoteDao {
    @Query("SELECT * FROM post_notes WHERE postId = :postId ORDER BY createdAt ASC, id ASC")
    fun observeByPost(postId: Long): Flow<List<PostNoteEntity>>

    @Query("SELECT * FROM post_notes WHERE postId = :postId ORDER BY createdAt ASC, id ASC")
    suspend fun getByPost(postId: Long): List<PostNoteEntity>

    @Query("SELECT * FROM post_notes WHERE postId IN (:postIds) ORDER BY createdAt ASC, id ASC")
    suspend fun getByPostIds(postIds: List<Long>): List<PostNoteEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(note: PostNoteEntity): Long

    @Update
    suspend fun update(note: PostNoteEntity)

    @Query("DELETE FROM post_notes WHERE id = :noteId")
    suspend fun deleteById(noteId: Long)
}

@Dao
interface SavedCollectionDao {
    @Query("SELECT * FROM saved_collections ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<SavedCollectionEntity>>

    @Query("SELECT * FROM saved_collections ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<SavedCollectionEntity>

    @Query("SELECT collectionId FROM collection_post_cross_ref WHERE postId = :postId")
    fun observeCollectionIdsForPost(postId: Long): Flow<List<Long>>

    @Query("SELECT collectionId FROM collection_post_cross_ref WHERE postId = :postId")
    suspend fun getCollectionIdsForPost(postId: Long): List<Long>

    @Query("SELECT * FROM collection_post_cross_ref")
    fun observeAllCrossRefs(): Flow<List<CollectionPostCrossRef>>

    @Query(
        """
        SELECT
            p.id,
            p.communityId,
            c.name AS communityName,
            c.accentColorHex AS communityColorHex,
            c.avatarPath AS communityAvatarPath,
            p.flairId,
            f.label AS flairLabel,
            f.colorHex AS flairColorHex,
            p.title,
            p.postType,
            p.bodyText,
            p.url,
            p.domainBadge,
            p.localVideoPath,
            p.localImagePath,
            p.thumbnailPath,
            p.mimeType,
            p.contentHash,
            p.videoDurationMs,
            p.videoWidth,
            p.videoHeight,
            p.lastPlaybackPositionMs,
            p.isWatched,
            p.isBookmarked,
            p.isPinned,
            p.isDraft,
            p.deletedAt,
            p.createdAt,
            (SELECT COUNT(*) FROM post_notes n WHERE n.postId = p.id) AS noteCount,
            (SELECT COUNT(*) FROM post_media m WHERE m.postId = p.id) AS mediaCount
        FROM posts p
        INNER JOIN collection_post_cross_ref ref ON ref.postId = p.id
        INNER JOIN communities c ON c.id = p.communityId
        LEFT JOIN flairs f ON f.id = p.flairId
        WHERE ref.collectionId = :collectionId
          AND p.isDraft = 0
          AND p.deletedAt IS NULL
          AND (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        ORDER BY p.isPinned DESC, p.createdAt DESC, p.id DESC
        """,
    )
    fun observePostsInCollection(collectionId: Long, decoyOnly: Boolean): Flow<List<PostCardItem>>

    @Query(
        """
        SELECT
            p.id,
            p.communityId,
            c.name AS communityName,
            c.accentColorHex AS communityColorHex,
            c.avatarPath AS communityAvatarPath,
            p.flairId,
            f.label AS flairLabel,
            f.colorHex AS flairColorHex,
            p.title,
            p.postType,
            p.bodyText,
            p.url,
            p.domainBadge,
            p.localVideoPath,
            p.localImagePath,
            p.thumbnailPath,
            p.mimeType,
            p.contentHash,
            p.videoDurationMs,
            p.videoWidth,
            p.videoHeight,
            p.lastPlaybackPositionMs,
            p.isWatched,
            p.isBookmarked,
            p.isPinned,
            p.isDraft,
            p.deletedAt,
            p.createdAt,
            (SELECT COUNT(*) FROM post_notes n WHERE n.postId = p.id) AS noteCount,
            (SELECT COUNT(*) FROM post_media m WHERE m.postId = p.id) AS mediaCount
        FROM posts p
        INNER JOIN communities c ON c.id = p.communityId
        LEFT JOIN flairs f ON f.id = p.flairId
        WHERE p.isDraft = 0
          AND p.deletedAt IS NULL
          AND (:decoyOnly = 0 OR c.isDecoyVisible = 1)
        ORDER BY p.createdAt DESC, p.id DESC
        """,
    )
    fun observeAllVisiblePostsForCovers(decoyOnly: Boolean): Flow<List<PostCardItem>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(collection: SavedCollectionEntity): Long

    @Query("DELETE FROM saved_collections WHERE id = :collectionId")
    suspend fun deleteById(collectionId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(crossRef: CollectionPostCrossRef)

    @Query("DELETE FROM collection_post_cross_ref WHERE postId = :postId")
    suspend fun clearPostCollections(postId: Long)

    @Query("DELETE FROM collection_post_cross_ref WHERE collectionId = :collectionId AND postId = :postId")
    suspend fun removePostFromCollection(collectionId: Long, postId: Long)
}
