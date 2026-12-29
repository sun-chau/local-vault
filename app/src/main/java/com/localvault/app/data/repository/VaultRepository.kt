package com.localvault.app.data.repository

import android.net.Uri
import com.localvault.app.data.local.db.CollectionPostCrossRef
import com.localvault.app.data.local.db.CommunityEntity
import com.localvault.app.data.local.db.CommunitySortOrder
import com.localvault.app.data.local.db.CommunityStorageItem
import com.localvault.app.data.local.db.CommunityWithStats
import com.localvault.app.data.local.db.DuplicatePostMatch
import com.localvault.app.data.local.db.FeedDensity
import com.localvault.app.data.local.db.FlairEntity
import com.localvault.app.data.local.db.LargeFileItem
import com.localvault.app.data.local.db.LinkDraftInput
import com.localvault.app.data.local.db.LocalVaultDatabase
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostEntity
import com.localvault.app.data.local.db.PostLinkEntity
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.data.local.db.PostNoteEntity
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.local.db.ReaderFontScale
import com.localvault.app.data.local.db.ReaderLineSpacing
import com.localvault.app.data.local.db.SavedCollectionEntity
import com.localvault.app.data.local.db.SavedCollectionWithStats
import com.localvault.app.data.local.db.SortOrder
import com.localvault.app.data.local.db.StorageBreakdown
import com.localvault.app.data.local.db.TrashAutoEmptyOption
import com.localvault.app.data.local.db.VaultInsights
import com.localvault.app.data.security.SecurePreferences
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.data.storage.ImportedImageFiles
import com.localvault.app.data.storage.MediaStorageManager
import com.localvault.app.data.storage.OriginalDeleteResult
import com.localvault.app.data.storage.OriginalFileDeleter
import com.localvault.app.data.storage.OrphanCleanupResult
import com.localvault.app.data.storage.StorageUsageStats
import com.localvault.app.data.storage.UrlMetadataParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

data class MediaSaveOutcome(
    val postId: Long,
    val originalDeleteResult: OriginalDeleteResult?,
)

data class GallerySaveOutcome(
    val postId: Long,
    val savedCount: Int,
    val deletedOriginals: Int,
    val failedDeleteOriginals: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
class VaultRepository(
    private val databaseFlow: StateFlow<LocalVaultDatabase>,
    private val isDecoyModeFlow: StateFlow<Boolean>,
    private val mediaStorage: MediaStorageManager,
    private val originalFileDeleter: OriginalFileDeleter,
    private val securePreferences: SecurePreferences,
) {
    private val db: LocalVaultDatabase get() = databaseFlow.value
    private val isDecoy: Boolean get() = isDecoyModeFlow.value

    private val dbAndMode = combine(databaseFlow, isDecoyModeFlow) { database, decoy ->
        database to decoy
    }

    fun observeCommunitiesWithStats(): Flow<List<CommunityWithStats>> =
        dbAndMode.flatMapLatest { (database, decoy) ->
            database.communityDao().observeCommunitiesWithStats(decoyOnly = decoy)
        }

    fun observeCommunities(): Flow<List<CommunityEntity>> =
        dbAndMode.flatMapLatest { (database, decoy) ->
            database.communityDao().observeAll(decoyOnly = decoy)
        }

    fun observeCommunity(communityId: Long): Flow<CommunityEntity?> =
        dbAndMode.flatMapLatest { (database, decoy) ->
            database.communityDao().observeById(communityId, decoyOnly = decoy)
        }

    fun observeFlairsByCommunity(communityId: Long): Flow<List<FlairEntity>> =
        databaseFlow.flatMapLatest { it.flairDao().observeByCommunity(communityId) }

    fun observeAllFlairs(): Flow<List<FlairEntity>> =
        dbAndMode.flatMapLatest { (database, decoy) ->
            database.flairDao().observeAll(decoyOnly = decoy)
        }

    fun observeFeed(
        searchQuery: String,
        communityId: Long?,
        flairId: Long?,
        onlyBookmarked: Boolean,
        onlyUnwatched: Boolean,
        sortOrder: SortOrder,
        postType: PostType? = null,
    ): Flow<List<PostCardItem>> {
        val cleaned = searchQuery.trim()
        return dbAndMode.flatMapLatest { (database, decoy) ->
            database.postDao().observeFeed(
                searchQuery = cleaned,
                communityId = communityId,
                flairId = flairId,
                postType = postType?.name,
                onlyBookmarked = onlyBookmarked,
                onlyUnwatched = onlyUnwatched,
                sortOrder = sortOrder.name,
                decoyOnly = decoy,
            )
        }
    }

    fun observeDrafts(): Flow<List<PostCardItem>> =
        dbAndMode.flatMapLatest { (database, decoy) ->
            database.postDao().observeDrafts(decoyOnly = decoy)
        }

    fun observeTrashedPosts(): Flow<List<PostCardItem>> =
        dbAndMode.flatMapLatest { (database, decoy) ->
            database.postDao().observeTrashed(decoyOnly = decoy)
        }

    fun observePostDetail(postId: Long): Flow<PostCardItem?> =
        dbAndMode.flatMapLatest { (database, decoy) ->
            database.postDao().observePostDetail(postId, decoyOnly = decoy)
        }

    fun observePostMedia(postId: Long): Flow<List<PostMediaEntity>> =
        databaseFlow.flatMapLatest { it.postMediaDao().observeByPost(postId) }

    fun observeAllPostMediaMap(): Flow<Map<Long, List<PostMediaEntity>>> =
        databaseFlow.flatMapLatest { database ->
            database.postMediaDao().observeAll().map { rows -> rows.groupBy { it.postId } }
        }

    fun observePostLinks(postId: Long): Flow<List<PostLinkEntity>> =
        databaseFlow.flatMapLatest { it.postLinkDao().observeByPost(postId) }

    fun observeAllPostLinksMap(): Flow<Map<Long, List<PostLinkEntity>>> =
        databaseFlow.flatMapLatest { database ->
            database.postLinkDao().observeAll().map { rows -> rows.groupBy { it.postId } }
        }

    suspend fun getPostLinks(postId: Long): List<PostLinkEntity> = withContext(Dispatchers.IO) {
        db.postLinkDao().getByPost(postId)
    }

    fun effectiveLinksList(post: PostCardItem, map: Map<Long, List<PostLinkEntity>>): List<PostLinkEntity> {
        val fromTable = map[post.id]
        if (!fromTable.isNullOrEmpty()) return fromTable
        val singleUrl = post.url
        return if (post.postType == PostType.LINK && !singleUrl.isNullOrBlank()) {
            listOf(
                PostLinkEntity(
                    id = -post.id,
                    postId = post.id,
                    url = singleUrl,
                    domainBadge = post.domainBadge ?: UrlMetadataParser.extractDomain(singleUrl),
                    caption = null,
                    sortOrder = 0,
                ),
            )
        } else {
            emptyList()
        }
    }

    fun observeNotes(postId: Long): Flow<List<PostNoteEntity>> =
        databaseFlow.flatMapLatest { it.postNoteDao().observeByPost(postId) }

    suspend fun getPostById(postId: Long): PostEntity? = withContext(Dispatchers.IO) {
        db.postDao().getById(postId)
    }

    suspend fun findDuplicateByUrl(rawUrl: String): DuplicatePostMatch? = withContext(Dispatchers.IO) {
        val normalized = UrlMetadataParser.normalizeUrl(rawUrl) ?: return@withContext null
        db.postLinkDao().findDuplicateByUrl(normalized, decoyOnly = isDecoy)
            ?: db.postDao().findDuplicateByUrl(normalized, decoyOnly = isDecoy)
    }

    suspend fun findDuplicateByUrls(rawUrls: List<String>): DuplicatePostMatch? = withContext(Dispatchers.IO) {
        for (raw in rawUrls) {
            val match = findDuplicateByUrl(raw)
            if (match != null) return@withContext match
        }
        null
    }

    suspend fun findDuplicateByUriHash(sourceUri: Uri): DuplicatePostMatch? = withContext(Dispatchers.IO) {
        val hash = mediaStorage.computeUriSha256(sourceUri) ?: return@withContext null
        db.postDao().findDuplicateByHash(hash, decoyOnly = isDecoy)
    }

    suspend fun findDuplicateByUriHashes(sourceUris: List<Uri>): DuplicatePostMatch? = withContext(Dispatchers.IO) {
        for (uri in sourceUris) {
            val match = findDuplicateByUriHash(uri)
            if (match != null) return@withContext match
        }
        null
    }

    suspend fun getDefaultCommunityId(): Long = withContext(Dispatchers.IO) {
        val visible = db.communityDao().getAll(decoyOnly = isDecoy)
        val lastId = securePreferences.lastUsedCommunityId
        val resolved = visible.firstOrNull { it.id == lastId }
            ?: visible.firstOrNull { it.name.equals(LocalVaultDatabase.DEFAULT_COMMUNITY_NAME, ignoreCase = true) }
            ?: visible.firstOrNull()
        if (resolved != null) {
            return@withContext resolved.id
        }
        // Only auto-seed when in full mode and zero communities exist at all
        if (!isDecoy && db.communityDao().count() == 0) {
            val createdId = db.communityDao().insert(
                CommunityEntity(
                    name = LocalVaultDatabase.DEFAULT_COMMUNITY_NAME,
                    description = "Default vault for videos, images, links, and personal notes.",
                    accentColorHex = LocalVaultDatabase.DEFAULT_COMMUNITY_COLOR,
                    isDecoyVisible = false,
                ),
            )
            securePreferences.lastUsedCommunityId = createdId
            return@withContext createdId
        }
        -1L
    }

    fun resolveMediaFile(relativePath: String?): File? = mediaStorage.resolveRelativePath(relativePath)

    fun effectiveMediaList(post: PostCardItem, map: Map<Long, List<PostMediaEntity>>): List<PostMediaEntity> {
        val fromTable = map[post.id]
        if (!fromTable.isNullOrEmpty()) return fromTable
        val cover = post.localImagePath
        return if (post.postType == PostType.IMAGE && !cover.isNullOrBlank()) {
            listOf(
                PostMediaEntity(
                    id = -post.id,
                    postId = post.id,
                    relativePath = cover,
                    mimeType = post.mimeType,
                    sortOrder = 0,
                ),
            )
        } else {
            emptyList()
        }
    }

    suspend fun exportPostMediaToUri(post: PostCardItem, destinationUri: Uri): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val relPath = when (post.postType) {
                    PostType.VIDEO, PostType.AUDIO -> post.localVideoPath
                    PostType.IMAGE -> post.localImagePath
                    else -> throw IllegalArgumentException("Only video, image, and audio posts can be exported.")
                }
                mediaStorage.exportRelativeFileToUri(relPath, destinationUri)
            }
        }

    suspend fun exportMediaItemToUri(media: PostMediaEntity, destinationUri: Uri): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching { mediaStorage.exportRelativeFileToUri(media.relativePath, destinationUri) }
        }

    suspend fun exportGalleryAsZipToUri(
        postTitle: String,
        mediaItems: List<PostMediaEntity>,
        destinationUri: Uri,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = mediaItems.mapIndexed { index, item ->
                val name = mediaStorage.buildExportFileName(
                    title = "${postTitle}_${index + 1}",
                    relativePath = item.relativePath,
                    isVideo = false,
                )
                item.relativePath to name
            }
            mediaStorage.exportMultipleRelativeFilesAsZip(entries, destinationUri)
        }
    }

    fun buildExportFileName(post: PostCardItem): String {
        val isVideo = post.postType == PostType.VIDEO
        val isAudio = post.postType == PostType.AUDIO
        val relPath = if (isVideo || isAudio) post.localVideoPath else post.localImagePath
        val baseTitle = post.title.ifBlank { if (isAudio) "local_vault_audio" else "" }
        return mediaStorage.buildExportFileName(baseTitle, relPath, isVideo)
    }

    fun buildMediaItemExportFileName(title: String, media: PostMediaEntity, index: Int): String =
        mediaStorage.buildExportFileName("${title}_${index + 1}", media.relativePath, isVideo = false)

    fun buildGalleryZipFileName(title: String): String = mediaStorage.buildGalleryZipFileName(title)

    fun resolveExportMimeType(post: PostCardItem): String {
        val isVideo = post.postType == PostType.VIDEO
        val isAudio = post.postType == PostType.AUDIO
        val relPath = if (isVideo || isAudio) post.localVideoPath else post.localImagePath
        return if (isAudio) {
            post.mimeType?.takeIf { it.isNotBlank() } ?: "audio/mpeg"
        } else {
            mediaStorage.resolveExportMimeType(relPath, post.mimeType, isVideo)
        }
    }

    fun resolveMediaItemMimeType(media: PostMediaEntity): String =
        mediaStorage.resolveExportMimeType(media.relativePath, media.mimeType, isVideo = false)

    suspend fun createCommunity(
        rawName: String,
        description: String,
        accentColorHex: String,
        isDecoyVisible: Boolean = isDecoy,
        avatarUri: Uri? = null,
        bannerUri: Uri? = null,
    ): Long = withContext(Dispatchers.IO) {
        val cleanName = FormatUtils.normalizeCommunityRawName(rawName)
        require(cleanName.isNotBlank()) { "Community name cannot be empty." }
        val avatarPath = avatarUri?.let { mediaStorage.importAvatar(it) }
        val bannerPath = bannerUri?.let { mediaStorage.importBanner(it) }
        val id = try {
            db.communityDao().insert(
                CommunityEntity(
                    name = cleanName,
                    description = description.trim(),
                    accentColorHex = accentColorHex,
                    avatarPath = avatarPath,
                    bannerPath = bannerPath,
                    isDecoyVisible = if (isDecoy) true else isDecoyVisible,
                ),
            )
        } catch (error: Exception) {
            if (avatarPath != null) mediaStorage.deleteRelativeFiles(avatarPath)
            if (bannerPath != null) mediaStorage.deleteRelativeFiles(bannerPath)
            throw error
        }
        securePreferences.lastUsedCommunityId = id
        id
    }

    suspend fun updateCommunity(
        community: CommunityEntity,
        rawName: String,
        description: String,
        accentColorHex: String,
        isDecoyVisible: Boolean,
        avatarUri: Uri? = null,
        removeAvatar: Boolean = false,
        bannerUri: Uri? = null,
        removeBanner: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val cleanName = FormatUtils.normalizeCommunityRawName(rawName)
        require(cleanName.isNotBlank()) { "Community name cannot be empty." }
        val oldAvatarPath = community.avatarPath
        val newAvatarPath = when {
            avatarUri != null -> mediaStorage.importAvatar(avatarUri)
            removeAvatar -> null
            else -> oldAvatarPath
        }
        val oldBannerPath = community.bannerPath
        val newBannerPath = when {
            bannerUri != null -> mediaStorage.importBanner(bannerUri)
            removeBanner -> null
            else -> oldBannerPath
        }
        try {
            db.communityDao().update(
                community.copy(
                    name = cleanName,
                    description = description.trim(),
                    accentColorHex = accentColorHex,
                    avatarPath = newAvatarPath,
                    bannerPath = newBannerPath,
                    isDecoyVisible = if (isDecoy) community.isDecoyVisible else isDecoyVisible,
                ),
            )
        } catch (error: Exception) {
            if (avatarUri != null && newAvatarPath != null) {
                mediaStorage.deleteRelativeFiles(newAvatarPath)
            }
            if (bannerUri != null && newBannerPath != null) {
                mediaStorage.deleteRelativeFiles(newBannerPath)
            }
            throw error
        }
        if (oldAvatarPath != null && oldAvatarPath != newAvatarPath) {
            mediaStorage.deleteRelativeFiles(oldAvatarPath)
        }
        if (oldBannerPath != null && oldBannerPath != newBannerPath) {
            mediaStorage.deleteRelativeFiles(oldBannerPath)
        }
    }

    suspend fun setCommunityPinned(communityId: Long, isPinned: Boolean) = withContext(Dispatchers.IO) {
        db.communityDao().setPinned(communityId, isPinned)
    }

    suspend fun deleteCommunity(communityId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val total = db.communityDao().count()
            require(total > 1) { "You must keep at least one community." }
            val existingCommunity = db.communityDao().getById(communityId)
            val communityAvatar = existingCommunity?.avatarPath
            val communityBanner = existingCommunity?.bannerPath
            val mediaPaths = db.postDao().getMediaPathsByCommunityId(communityId)
            val galleryPaths = db.postMediaDao().getRelativePathsByCommunityId(communityId)
            db.communityDao().deleteById(communityId)
            if (communityAvatar != null) {
                mediaStorage.deleteRelativeFiles(communityAvatar)
            }
            if (communityBanner != null) {
                mediaStorage.deleteRelativeFiles(communityBanner)
            }
            mediaPaths.forEach { paths ->
                mediaStorage.deleteRelativeFiles(
                    paths.localVideoPath,
                    paths.localImagePath,
                    paths.thumbnailPath,
                )
            }
            if (galleryPaths.isNotEmpty()) {
                mediaStorage.deleteRelativeFiles(*galleryPaths.toTypedArray())
            }
            if (securePreferences.lastUsedCommunityId == communityId) {
                val fallback = db.communityDao().getAll(decoyOnly = isDecoy).firstOrNull()?.id ?: -1L
                securePreferences.lastUsedCommunityId = fallback
            }
        }
    }

    suspend fun createFlair(communityId: Long, label: String, colorHex: String): Long =
        withContext(Dispatchers.IO) {
            val trimmed = label.trim()
            require(trimmed.isNotBlank()) { "Flair label cannot be empty." }
            db.flairDao().insert(
                FlairEntity(communityId = communityId, label = trimmed, colorHex = colorHex),
            )
        }

    suspend fun updateFlair(flair: FlairEntity, label: String, colorHex: String) =
        withContext(Dispatchers.IO) {
            val trimmed = label.trim()
            require(trimmed.isNotBlank()) { "Flair label cannot be empty." }
            db.flairDao().update(flair.copy(label = trimmed, colorHex = colorHex))
        }

    suspend fun deleteFlair(flairId: Long) = withContext(Dispatchers.IO) {
        db.flairDao().deleteById(flairId)
    }

    suspend fun createTextPost(
        communityId: Long,
        flairId: Long?,
        title: String,
        bodyText: String,
    ): Long = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotBlank()) { "Title is required." }
        val id = db.postDao().insert(
            PostEntity(
                communityId = communityId,
                flairId = flairId,
                title = cleanTitle,
                postType = PostType.TEXT,
                bodyText = bodyText.trim().takeIf { it.isNotEmpty() },
            ),
        )
        securePreferences.lastUsedCommunityId = communityId
        id
    }

    suspend fun createLinkPost(
        communityId: Long,
        flairId: Long?,
        title: String,
        rawUrl: String,
        bodyText: String?,
    ): Long = createMultiLinkPost(
        communityId = communityId,
        flairId = flairId,
        title = title,
        links = listOf(LinkDraftInput(url = rawUrl, caption = "")),
        bodyText = bodyText,
    )

    suspend fun createMultiLinkPost(
        communityId: Long,
        flairId: Long?,
        title: String,
        links: List<LinkDraftInput>,
        bodyText: String?,
    ): Long = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotBlank()) { "Title is required." }
        val normalizedLinks = normalizeLinkInputs(links)
        require(normalizedLinks.isNotEmpty()) { "Enter at least one valid http:// or https:// URL." }
        val primary = normalizedLinks.first()
        val id = db.postDao().insert(
            PostEntity(
                communityId = communityId,
                flairId = flairId,
                title = cleanTitle,
                postType = PostType.LINK,
                bodyText = bodyText?.trim()?.takeIf { it.isNotEmpty() },
                url = primary.first,
                domainBadge = primary.second,
            ),
        )
        db.postLinkDao().insertAll(
            normalizedLinks.mapIndexed { index, (url, domain, caption) ->
                PostLinkEntity(
                    postId = id,
                    url = url,
                    domainBadge = domain,
                    caption = caption,
                    sortOrder = index,
                )
            },
        )
        securePreferences.lastUsedCommunityId = communityId
        id
    }

    private fun normalizeLinkInputs(links: List<LinkDraftInput>): List<Triple<String, String?, String?>> {
        val nonBlank = links.filter { it.url.isNotBlank() }
        if (nonBlank.isEmpty()) return emptyList()
        return nonBlank.map { item ->
            val normalized = UrlMetadataParser.normalizeUrl(item.url)
                ?: throw IllegalArgumentException("Enter a valid http:// or https:// URL: ${item.url}")
            Triple(
                normalized,
                UrlMetadataParser.extractDomain(normalized),
                item.caption.trim().takeIf { it.isNotEmpty() },
            )
        }
    }

    suspend fun createAudioPostFromUri(
        communityId: Long,
        flairId: Long?,
        title: String,
        bodyText: String?,
        sourceUri: Uri,
        deleteOriginalAfterSave: Boolean,
    ): MediaSaveOutcome = withContext(Dispatchers.IO) {
        val imported = mediaStorage.importAudio(sourceUri)
        val resolvedTitle = title.trim().ifBlank {
            imported.suggestedTitle.orEmpty()
        }
        val postId = try {
            db.postDao().insert(
                PostEntity(
                    communityId = communityId,
                    flairId = flairId,
                    title = resolvedTitle,
                    postType = PostType.AUDIO,
                    bodyText = bodyText?.trim()?.takeIf { it.isNotEmpty() },
                    localVideoPath = imported.relativeAudioPath,
                    mimeType = imported.mimeType,
                    contentHash = imported.contentHash,
                    videoDurationMs = imported.durationMs,
                ),
            )
        } catch (error: Exception) {
            mediaStorage.deleteRelativeFiles(imported.relativeAudioPath)
            throw error
        }
        securePreferences.lastUsedCommunityId = communityId
        val deleteResult = if (deleteOriginalAfterSave) {
            originalFileDeleter.deleteOriginal(sourceUri)
        } else {
            null
        }
        MediaSaveOutcome(postId = postId, originalDeleteResult = deleteResult)
    }

    // --- Saved Collections (Instagram-style, Decoy-aware) ---

    fun observeSavedCollections(): Flow<List<SavedCollectionEntity>> =
        databaseFlow.flatMapLatest { it.savedCollectionDao().observeAll() }

    fun observeCollectionIdsForPost(postId: Long): Flow<List<Long>> =
        databaseFlow.flatMapLatest { it.savedCollectionDao().observeCollectionIdsForPost(postId) }

    fun observePostsInCollection(collectionId: Long): Flow<List<PostCardItem>> =
        combine(databaseFlow, isDecoyModeFlow) { dbInstance, decoyOnly -> dbInstance to decoyOnly }
            .flatMapLatest { (dbInstance, decoyOnly) ->
                dbInstance.savedCollectionDao().observePostsInCollection(collectionId, decoyOnly)
            }

    fun observeSavedCollectionsWithStats(): Flow<List<SavedCollectionWithStats>> =
        combine(databaseFlow, isDecoyModeFlow) { dbInstance, decoyOnly -> dbInstance to decoyOnly }
            .flatMapLatest { (dbInstance, decoyOnly) ->
                val dao = dbInstance.savedCollectionDao()
                combine(
                    dao.observeAll(),
                    dao.observeAllCrossRefs(),
                    dao.observeAllVisiblePostsForCovers(decoyOnly),
                    observeAllPostMediaMap(),
                ) { collections, refs, visiblePosts, mediaMap ->
                    val postsById = visiblePosts.associateBy { it.id }
                    val refsByCollection = refs.groupBy { it.collectionId }
                    collections.map { col ->
                        val members = refsByCollection[col.id]
                            .orEmpty()
                            .mapNotNull { postsById[it.postId] }
                            .sortedByDescending { it.createdAt }
                        val covers = members.mapNotNull { p ->
                            when (p.postType) {
                                PostType.VIDEO -> p.thumbnailPath
                                PostType.IMAGE -> mediaMap[p.id]?.firstOrNull()?.relativePath ?: p.localImagePath
                                else -> null
                            }?.takeIf { it.isNotBlank() }
                        }.take(4)
                        SavedCollectionWithStats(
                            id = col.id,
                            name = col.name,
                            createdAt = col.createdAt,
                            itemCount = members.size,
                            coverThumbPaths = covers,
                        )
                    }
                }
            }

    suspend fun createSavedCollection(rawName: String): Long = withContext(Dispatchers.IO) {
        val cleaned = rawName.trim()
        require(cleaned.isNotBlank()) { "Collection name cannot be empty." }
        db.savedCollectionDao().insert(SavedCollectionEntity(name = cleaned))
    }

    suspend fun deleteSavedCollection(collectionId: Long) = withContext(Dispatchers.IO) {
        db.savedCollectionDao().deleteById(collectionId)
    }

    suspend fun setPostCollections(postId: Long, collectionIds: Set<Long>) = withContext(Dispatchers.IO) {
        val dao = db.savedCollectionDao()
        dao.clearPostCollections(postId)
        collectionIds.forEach { colId ->
            dao.insertCrossRef(CollectionPostCrossRef(collectionId = colId, postId = postId))
        }
        if (collectionIds.isNotEmpty()) {
            db.postDao().setBookmarked(postId, true)
        }
    }

    suspend fun createVideoPostFromUri(
        communityId: Long,
        flairId: Long?,
        title: String,
        bodyText: String?,
        sourceUri: Uri,
        deleteOriginalAfterSave: Boolean,
    ): MediaSaveOutcome = withContext(Dispatchers.IO) {
        val imported = mediaStorage.importVideo(sourceUri)
        val resolvedTitle = title.trim().ifBlank { imported.suggestedTitle.orEmpty() }
        val postId = try {
            db.postDao().insert(
                PostEntity(
                    communityId = communityId,
                    flairId = flairId,
                    title = resolvedTitle,
                    postType = PostType.VIDEO,
                    bodyText = bodyText?.trim()?.takeIf { it.isNotEmpty() },
                    localVideoPath = imported.relativeVideoPath,
                    thumbnailPath = imported.relativeThumbnailPath,
                    mimeType = imported.mimeType,
                    contentHash = imported.contentHash,
                    videoDurationMs = imported.durationMs,
                    videoWidth = imported.width,
                    videoHeight = imported.height,
                ),
            )
        } catch (error: Exception) {
            mediaStorage.deleteRelativeFiles(imported.relativeVideoPath, imported.relativeThumbnailPath)
            throw error
        }

        securePreferences.lastUsedCommunityId = communityId
        val deleteResult = if (deleteOriginalAfterSave) {
            originalFileDeleter.deleteOriginal(sourceUri)
        } else {
            null
        }
        MediaSaveOutcome(postId = postId, originalDeleteResult = deleteResult)
    }

    suspend fun createImagePostFromUri(
        communityId: Long,
        flairId: Long?,
        title: String,
        bodyText: String?,
        sourceUri: Uri,
        deleteOriginalAfterSave: Boolean,
    ): MediaSaveOutcome = withContext(Dispatchers.IO) {
        val outcome = createGalleryPostFromUris(
            communityId = communityId,
            flairId = flairId,
            title = title,
            bodyText = bodyText,
            sourceUris = listOf(sourceUri),
            deleteOriginalAfterSave = deleteOriginalAfterSave,
        )
        val deleteResult = when {
            !deleteOriginalAfterSave -> null
            outcome.deletedOriginals > 0 -> OriginalDeleteResult.Deleted
            else -> OriginalDeleteResult.Unsupported
        }
        MediaSaveOutcome(postId = outcome.postId, originalDeleteResult = deleteResult)
    }

    suspend fun createGalleryPostFromUris(
        communityId: Long,
        flairId: Long?,
        title: String,
        bodyText: String?,
        sourceUris: List<Uri>,
        deleteOriginalAfterSave: Boolean,
    ): GallerySaveOutcome = withContext(Dispatchers.IO) {
        require(sourceUris.isNotEmpty()) { "Please select at least one image or GIF." }
        val importedItems = mutableListOf<ImportedImageFiles>()
        val postId: Long

        try {
            sourceUris.forEach { uri ->
                importedItems.add(mediaStorage.importImage(uri))
            }
            val cover = importedItems.first()
            val resolvedTitle = title.trim().ifBlank {
                when {
                    importedItems.size > 1 -> "Gallery (${importedItems.size})"
                    !cover.suggestedTitle.isNullOrBlank() -> cover.suggestedTitle
                    else -> ""
                }
            }

            postId = db.postDao().insert(
                PostEntity(
                    communityId = communityId,
                    flairId = flairId,
                    title = resolvedTitle,
                    postType = PostType.IMAGE,
                    bodyText = bodyText?.trim()?.takeIf { it.isNotEmpty() },
                    localImagePath = cover.relativeImagePath,
                    mimeType = cover.mimeType,
                    contentHash = cover.contentHash,
                ),
            )
            db.postMediaDao().insertAll(
                importedItems.mapIndexed { index, item ->
                    PostMediaEntity(
                        postId = postId,
                        relativePath = item.relativeImagePath,
                        mimeType = item.mimeType,
                        sortOrder = index,
                    )
                },
            )
        } catch (error: Exception) {
            mediaStorage.deleteRelativeFiles(*importedItems.map { it.relativeImagePath }.toTypedArray())
            throw error
        }

        securePreferences.lastUsedCommunityId = communityId
        var deletedCount = 0
        var failedCount = 0
        if (deleteOriginalAfterSave) {
            sourceUris.forEach { uri ->
                when (originalFileDeleter.deleteOriginal(uri)) {
                    OriginalDeleteResult.Deleted -> deletedCount++
                    OriginalDeleteResult.PermissionDenied,
                    OriginalDeleteResult.Unsupported,
                    -> failedCount++
                }
            }
        }
        GallerySaveOutcome(
            postId = postId,
            savedCount = importedItems.size,
            deletedOriginals = deletedCount,
            failedDeleteOriginals = failedCount,
        )
    }

    suspend fun updatePostDetails(
        postId: Long,
        communityId: Long,
        flairId: Long?,
        title: String,
        bodyText: String?,
        rawUrl: String?,
        links: List<LinkDraftInput>? = null,
    ) = withContext(Dispatchers.IO) {
        val existing = db.postDao().getById(postId)
            ?: throw IllegalArgumentException("Post not found.")
        val cleanTitle = title.trim()
        if (existing.postType == PostType.TEXT || existing.postType == PostType.LINK) {
            require(cleanTitle.isNotBlank()) { "Title is required." }
        }

        val updated = when (existing.postType) {
            PostType.LINK -> {
                val inputLinks = links ?: listOf(LinkDraftInput(rawUrl.orEmpty()))
                val normalizedLinks = normalizeLinkInputs(inputLinks)
                require(normalizedLinks.isNotEmpty()) { "Enter at least one valid http:// or https:// URL." }
                val primary = normalizedLinks.first()
                db.postLinkDao().deleteByPostId(postId)
                db.postLinkDao().insertAll(
                    normalizedLinks.mapIndexed { index, (url, domain, caption) ->
                        PostLinkEntity(
                            postId = postId,
                            url = url,
                            domainBadge = domain,
                            caption = caption,
                            sortOrder = index,
                        )
                    },
                )
                existing.copy(
                    communityId = communityId,
                    flairId = flairId,
                    title = cleanTitle,
                    bodyText = bodyText?.trim()?.takeIf { it.isNotEmpty() },
                    url = primary.first,
                    domainBadge = primary.second,
                )
            }
            PostType.VIDEO, PostType.IMAGE, PostType.AUDIO, PostType.TEXT -> {
                existing.copy(
                    communityId = communityId,
                    flairId = flairId,
                    title = cleanTitle,
                    bodyText = bodyText?.trim()?.takeIf { it.isNotEmpty() },
                )
            }
        }
        db.postDao().update(updated)
        securePreferences.lastUsedCommunityId = communityId
    }

    suspend fun saveDraft(
        existingDraftId: Long?,
        communityId: Long,
        flairId: Long?,
        postType: PostType,
        title: String,
        bodyText: String?,
        rawUrl: String?,
        newVideoUri: Uri?,
        newImageUris: List<Uri>,
    ): Long = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanBody = bodyText?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedUrl = if (postType == PostType.LINK && !rawUrl.isNullOrBlank()) {
            UrlMetadataParser.normalizeUrl(rawUrl)
        } else {
            null
        }
        val domain = if (postType == PostType.LINK && !rawUrl.isNullOrBlank()) {
            UrlMetadataParser.extractDomain(rawUrl)
        } else {
            null
        }
        val existing = existingDraftId?.let { db.postDao().getById(it) }

        if (existing != null && existing.isDraft) {
            var videoPath = existing.localVideoPath
            var thumbPath = existing.thumbnailPath
            var imagePath = existing.localImagePath
            var mime = existing.mimeType
            var hash = existing.contentHash
            var duration = existing.videoDurationMs
            var width = existing.videoWidth
            var height = existing.videoHeight
            val toDeleteOld = mutableListOf<String>()

            if (postType == PostType.VIDEO && newVideoUri != null) {
                val imported = mediaStorage.importVideo(newVideoUri)
                if (videoPath != null) toDeleteOld.add(videoPath)
                if (thumbPath != null) toDeleteOld.add(thumbPath)
                videoPath = imported.relativeVideoPath
                thumbPath = imported.relativeThumbnailPath
                mime = imported.mimeType
                hash = imported.contentHash
                duration = imported.durationMs
                width = imported.width
                height = imported.height
            }

            val importedImages = if (postType == PostType.IMAGE && newImageUris.isNotEmpty()) {
                newImageUris.map { mediaStorage.importImage(it) }
            } else {
                emptyList()
            }
            if (importedImages.isNotEmpty()) {
                val cover = importedImages.first()
                imagePath = cover.relativeImagePath
                mime = cover.mimeType
                hash = cover.contentHash
            }

            db.postDao().update(
                existing.copy(
                    communityId = communityId,
                    flairId = flairId,
                    postType = postType,
                    title = cleanTitle,
                    bodyText = cleanBody,
                    url = rawUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { normalizedUrl ?: it },
                    domainBadge = domain,
                    localVideoPath = videoPath,
                    localImagePath = imagePath,
                    thumbnailPath = thumbPath,
                    mimeType = mime,
                    contentHash = hash,
                    videoDurationMs = duration,
                    videoWidth = width,
                    videoHeight = height,
                    isDraft = true,
                    createdAt = System.currentTimeMillis(),
                ),
            )
            if (importedImages.isNotEmpty()) {
                val existingCount = db.postMediaDao().getByPost(existing.id).size
                db.postMediaDao().insertAll(
                    importedImages.mapIndexed { idx, img ->
                        PostMediaEntity(
                            postId = existing.id,
                            relativePath = img.relativeImagePath,
                            mimeType = img.mimeType,
                            sortOrder = existingCount + idx,
                        )
                    },
                )
            }
            if (toDeleteOld.isNotEmpty()) {
                mediaStorage.deleteRelativeFiles(*toDeleteOld.toTypedArray())
            }
            existing.id
        } else {
            val importedVideo = if (postType == PostType.VIDEO && newVideoUri != null) {
                mediaStorage.importVideo(newVideoUri)
            } else {
                null
            }
            val importedImages = if (postType == PostType.IMAGE && newImageUris.isNotEmpty()) {
                newImageUris.map { mediaStorage.importImage(it) }
            } else {
                emptyList()
            }
            val coverImg = importedImages.firstOrNull()
            val draftId = try {
                db.postDao().insert(
                    PostEntity(
                        communityId = communityId,
                        flairId = flairId,
                        title = cleanTitle,
                        postType = postType,
                        bodyText = cleanBody,
                        url = rawUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { normalizedUrl ?: it },
                        domainBadge = domain,
                        localVideoPath = importedVideo?.relativeVideoPath,
                        localImagePath = coverImg?.relativeImagePath,
                        thumbnailPath = importedVideo?.relativeThumbnailPath,
                        mimeType = importedVideo?.mimeType ?: coverImg?.mimeType,
                        contentHash = importedVideo?.contentHash ?: coverImg?.contentHash,
                        videoDurationMs = importedVideo?.durationMs ?: 0L,
                        videoWidth = importedVideo?.width ?: 0,
                        videoHeight = importedVideo?.height ?: 0,
                        isDraft = true,
                    ),
                )
            } catch (error: Exception) {
                mediaStorage.deleteRelativeFiles(
                    importedVideo?.relativeVideoPath,
                    importedVideo?.relativeThumbnailPath,
                    *importedImages.map { it.relativeImagePath }.toTypedArray(),
                )
                throw error
            }
            if (importedImages.isNotEmpty()) {
                db.postMediaDao().insertAll(
                    importedImages.mapIndexed { idx, img ->
                        PostMediaEntity(
                            postId = draftId,
                            relativePath = img.relativeImagePath,
                            mimeType = img.mimeType,
                            sortOrder = idx,
                        )
                    },
                )
            }
            draftId
        }
    }

    suspend fun publishDraft(
        draftId: Long,
        communityId: Long,
        flairId: Long?,
        title: String,
        bodyText: String?,
        rawUrl: String?,
        newVideoUri: Uri?,
        newImageUris: List<Uri>,
        deleteOriginalAfterSave: Boolean,
    ): Long = withContext(Dispatchers.IO) {
        val existing = db.postDao().getById(draftId)
            ?: throw IllegalArgumentException("Draft not found.")
        val cleanTitle = title.trim()
        if (existing.postType == PostType.TEXT || existing.postType == PostType.LINK) {
            require(cleanTitle.isNotBlank()) { "Title is required." }
        }

        val cleanBody = bodyText?.trim()?.takeIf { it.isNotEmpty() }
        var videoPath = existing.localVideoPath
        var thumbPath = existing.thumbnailPath
        var imagePath = existing.localImagePath
        var mime = existing.mimeType
        var hash = existing.contentHash
        var duration = existing.videoDurationMs
        var width = existing.videoWidth
        var height = existing.videoHeight
        val oldFiles = mutableListOf<String>()

        var normalizedUrl: String? = existing.url
        var domain: String? = existing.domainBadge

        when (existing.postType) {
            PostType.LINK -> {
                normalizedUrl = UrlMetadataParser.normalizeUrl(rawUrl.orEmpty())
                    ?: throw IllegalArgumentException("Enter a valid http:// or https:// URL.")
                domain = UrlMetadataParser.extractDomain(normalizedUrl)
            }
            PostType.VIDEO -> {
                if (newVideoUri != null) {
                    val imported = mediaStorage.importVideo(newVideoUri)
                    if (videoPath != null) oldFiles.add(videoPath)
                    if (thumbPath != null) oldFiles.add(thumbPath)
                    videoPath = imported.relativeVideoPath
                    thumbPath = imported.relativeThumbnailPath
                    mime = imported.mimeType
                    hash = imported.contentHash
                    duration = imported.durationMs
                    width = imported.width
                    height = imported.height
                } else if (videoPath.isNullOrBlank()) {
                    throw IllegalArgumentException("Please select a video file.")
                }
            }
            PostType.AUDIO -> {
                if (newVideoUri != null) {
                    val imported = mediaStorage.importAudio(newVideoUri)
                    if (videoPath != null) oldFiles.add(videoPath)
                    videoPath = imported.relativeAudioPath
                    mime = imported.mimeType
                    hash = imported.contentHash
                    duration = imported.durationMs
                } else if (videoPath.isNullOrBlank()) {
                    throw IllegalArgumentException("Please select an audio file.")
                }
            }
            PostType.IMAGE -> {
                val existingMedia = db.postMediaDao().getByPost(draftId)
                if (newImageUris.isNotEmpty()) {
                    val imported = newImageUris.map { mediaStorage.importImage(it) }
                    if (imagePath.isNullOrBlank()) {
                        val cover = imported.first()
                        imagePath = cover.relativeImagePath
                        mime = cover.mimeType
                        hash = cover.contentHash
                    }
                    db.postMediaDao().insertAll(
                        imported.mapIndexed { idx, img ->
                            PostMediaEntity(
                                postId = draftId,
                                relativePath = img.relativeImagePath,
                                mimeType = img.mimeType,
                                sortOrder = existingMedia.size + idx,
                            )
                        },
                    )
                } else if (imagePath.isNullOrBlank() && existingMedia.isEmpty()) {
                    throw IllegalArgumentException("Please select at least one image or GIF.")
                }
            }
            PostType.TEXT -> Unit
        }

        db.postDao().update(
            existing.copy(
                communityId = communityId,
                flairId = flairId,
                title = cleanTitle,
                bodyText = cleanBody,
                url = normalizedUrl,
                domainBadge = domain,
                localVideoPath = videoPath,
                localImagePath = imagePath,
                thumbnailPath = thumbPath,
                mimeType = mime,
                contentHash = hash,
                videoDurationMs = duration,
                videoWidth = width,
                videoHeight = height,
                isDraft = false,
                createdAt = System.currentTimeMillis(),
            ),
        )
        if (oldFiles.isNotEmpty()) {
            mediaStorage.deleteRelativeFiles(*oldFiles.toTypedArray())
        }
        if (deleteOriginalAfterSave) {
            if (existing.postType == PostType.VIDEO && newVideoUri != null) {
                originalFileDeleter.deleteOriginal(newVideoUri)
            } else if (existing.postType == PostType.IMAGE) {
                newImageUris.forEach { originalFileDeleter.deleteOriginal(it) }
            }
        }
        securePreferences.lastUsedCommunityId = communityId
        draftId
    }

    suspend fun setWatched(postId: Long, isWatched: Boolean) = withContext(Dispatchers.IO) {
        db.postDao().setWatched(postId, isWatched)
    }

    /**
     * Persists playback position on a VIDEO post.
     * - If playback completed (`completed == true`), resets position to 0 and marks watched.
     * - If playback reached >= 90% of duration, persists position and automatically marks watched.
     */
    suspend fun savePlaybackProgress(
        postId: Long,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val safePos = if (completed) 0L else positionMs.coerceAtLeast(0L)
        val crossedNinetyPercent = durationMs > 0L && positionMs >= (durationMs * 0.90)
        if (completed || crossedNinetyPercent) {
            db.postDao().setPlaybackProgressAndWatched(postId, safePos)
        } else {
            db.postDao().setLastPlaybackPosition(postId, safePos)
        }
    }

    suspend fun getStorageBreakdown(): StorageBreakdown = withContext(Dispatchers.IO) {
        val rows = db.postDao().getPostFileBreakdownRows(decoyOnly = isDecoy)
        val galleryPairs = db.postMediaDao().getAllPostMediaPairs().groupBy { it.postId }

        val communityTotals = linkedMapOf<Long, Triple<String, String, Long>>()
        val fileEntries = mutableListOf<LargeFileItem>()
        val seenPaths = mutableSetOf<String>()

        rows.forEach { row ->
            val paths = buildSet {
                row.localVideoPath?.takeIf { it.isNotBlank() }?.let(::add)
                row.localImagePath?.takeIf { it.isNotBlank() }?.let(::add)
                row.thumbnailPath?.takeIf { it.isNotBlank() }?.let(::add)
                galleryPairs[row.postId]?.forEach { add(it.relativePath) }
            }
            var postBytes = 0L
            paths.forEach { rel ->
                val f = mediaStorage.resolveRelativePath(rel)
                if (f != null && f.exists() && f.isFile) {
                    val sz = f.length()
                    postBytes += sz
                    if (seenPaths.add(rel)) {
                        val label = row.title.ifBlank { f.name }
                        fileEntries.add(
                            LargeFileItem(
                                displayLabel = label,
                                communityName = row.communityName,
                                sizeBytes = sz,
                                relativePath = rel,
                            ),
                        )
                    }
                }
            }
            val prev = communityTotals[row.communityId]
            communityTotals[row.communityId] = Triple(
                row.communityName,
                row.communityColorHex,
                (prev?.third ?: 0L) + postBytes,
            )
        }

        val byCommunity = communityTotals.entries
            .map { (id, info) ->
                CommunityStorageItem(
                    communityId = id,
                    communityName = info.first,
                    colorHex = info.second,
                    bytes = info.third,
                )
            }
            .sortedByDescending { it.bytes }

        StorageBreakdown(
            byCommunity = byCommunity,
            largestFiles = fileEntries.sortedByDescending { it.sizeBytes }.take(5),
        )
    }

    suspend fun setBookmarked(postId: Long, isBookmarked: Boolean) = withContext(Dispatchers.IO) {
        db.postDao().setBookmarked(postId, isBookmarked)
    }

    suspend fun setPinned(postId: Long, isPinned: Boolean) = withContext(Dispatchers.IO) {
        db.postDao().setPinned(postId, isPinned)
    }

    suspend fun updateVideoThumbnailFromTimestamp(postId: Long, timestampMs: Long): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existing = db.postDao().getById(postId)
                    ?: throw IllegalArgumentException("Post not found.")
                require(existing.postType == PostType.VIDEO) {
                    "Custom thumbnails are only available for video posts."
                }
                val newThumbPath = mediaStorage.captureThumbnailAtTimestamp(
                    relativeVideoPath = existing.localVideoPath,
                    timestampMs = timestampMs,
                )
                val oldThumbPath = existing.thumbnailPath
                try {
                    db.postDao().update(existing.copy(thumbnailPath = newThumbPath))
                } catch (error: Exception) {
                    mediaStorage.deleteRelativeFiles(newThumbPath)
                    throw error
                }
                if (!oldThumbPath.isNullOrBlank() && oldThumbPath != newThumbPath) {
                    mediaStorage.deleteRelativeFiles(oldThumbPath)
                }
                newThumbPath
            }
        }

    suspend fun resetVideoThumbnail(postId: Long): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = db.postDao().getById(postId)
                ?: throw IllegalArgumentException("Post not found.")
            require(existing.postType == PostType.VIDEO) {
                "Default thumbnails are only available for video posts."
            }
            val thumbPath = mediaStorage.resetVideoThumbnailToDefault(
                relativeVideoPath = existing.localVideoPath,
                existingThumbnailPath = existing.thumbnailPath,
            )
            if (existing.thumbnailPath != thumbPath) {
                db.postDao().update(existing.copy(thumbnailPath = thumbPath))
            }
            thumbPath
        }
    }

    suspend fun movePostToCommunity(postId: Long, targetCommunityId: Long) = withContext(Dispatchers.IO) {
        val existing = db.postDao().getById(postId) ?: return@withContext
        if (existing.communityId == targetCommunityId) return@withContext
        db.postDao().bulkMoveToCommunity(listOf(postId), targetCommunityId)
        securePreferences.lastUsedCommunityId = targetCommunityId
    }

    fun getTrashAutoEmptyOption(): TrashAutoEmptyOption =
        TrashAutoEmptyOption.fromDays(securePreferences.trashAutoEmptyDays)

    fun setTrashAutoEmptyOption(option: TrashAutoEmptyOption) {
        securePreferences.trashAutoEmptyDays = option.days
    }

    fun getCommunitySortOrder(): CommunitySortOrder = runCatching {
        CommunitySortOrder.valueOf(securePreferences.communitySortOrderName)
    }.getOrDefault(CommunitySortOrder.ALPHABETICAL)

    fun setCommunitySortOrder(order: CommunitySortOrder) {
        securePreferences.communitySortOrderName = order.name
    }

    fun getFeedDensity(): FeedDensity = runCatching {
        FeedDensity.valueOf(securePreferences.feedDensityName)
    }.getOrDefault(FeedDensity.CARD)

    fun setFeedDensity(density: FeedDensity) {
        securePreferences.feedDensityName = density.name
    }

    fun getReaderFontScale(): ReaderFontScale = runCatching {
        ReaderFontScale.valueOf(securePreferences.readerFontScaleName)
    }.getOrDefault(ReaderFontScale.NORMAL)

    fun setReaderFontScale(scale: ReaderFontScale) {
        securePreferences.readerFontScaleName = scale.name
    }

    fun getReaderLineSpacing(): ReaderLineSpacing = runCatching {
        ReaderLineSpacing.valueOf(securePreferences.readerLineSpacingName)
    }.getOrDefault(ReaderLineSpacing.NORMAL)

    fun setReaderLineSpacing(spacing: ReaderLineSpacing) {
        securePreferences.readerLineSpacingName = spacing.name
    }

    suspend fun getVaultInsights(): VaultInsights = withContext(Dispatchers.IO) {
        val visible = loadVisiblePostsSnapshot()
        val counts = visible.groupingBy { it.postType }.eachCount()
        val watchedCount = visible.count { it.isWatched }
        val topCommunities = visible
            .groupingBy { it.communityName }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(3)
            .map { it.key to it.value }
        VaultInsights(
            totalPosts = visible.size,
            videoCount = counts[PostType.VIDEO] ?: 0,
            imageCount = counts[PostType.IMAGE] ?: 0,
            audioCount = counts[PostType.AUDIO] ?: 0,
            linkCount = counts[PostType.LINK] ?: 0,
            textCount = counts[PostType.TEXT] ?: 0,
            watchedCount = watchedCount,
            topCommunities = topCommunities,
        )
    }

    suspend fun getRelatedPosts(postId: Long, limit: Int = 2): List<PostCardItem> = withContext(Dispatchers.IO) {
        val allVisible = loadVisiblePostsSnapshot()
        val current = allVisible.firstOrNull { it.id == postId } ?: return@withContext emptyList()
        val allIds = allVisible.map { it.id }
        val notesByPost = if (allIds.isNotEmpty()) {
            db.postNoteDao().getByPostIds(allIds).groupBy { it.postId }
        } else {
            emptyMap()
        }

        fun tagsFor(post: PostCardItem): Set<String> {
            val notesText = notesByPost[post.id]?.joinToString(" ") { it.content }.orEmpty()
            return com.localvault.app.ui.components.MarkdownFormatter.extractHashtags(
                "${post.title} ${post.bodyText.orEmpty()} $notesText",
            )
        }

        val currentTags = tagsFor(current)
        val candidates = allVisible.filter { it.id != postId }

        if (currentTags.isNotEmpty()) {
            val tagMatches = candidates
                .map { candidate ->
                    val overlap = currentTags.intersect(tagsFor(candidate)).size
                    candidate to overlap
                }
                .filter { it.second > 0 }
                .sortedWith(
                    compareByDescending<Pair<PostCardItem, Int>> { it.second }
                        .thenByDescending { it.first.communityId == current.communityId }
                        .thenByDescending { it.first.createdAt },
                )
                .map { it.first }
            if (tagMatches.size >= limit) return@withContext tagMatches.take(limit)
            val fallback = candidates
                .filter { c -> tagMatches.none { it.id == c.id } }
                .sortedWith(
                    compareByDescending<PostCardItem> { it.flairId != null && it.flairId == current.flairId }
                        .thenByDescending { it.communityId == current.communityId }
                        .thenByDescending { it.createdAt },
                )
            return@withContext (tagMatches + fallback).take(limit)
        }

        candidates
            .filter { it.communityId == current.communityId || (it.flairId != null && it.flairId == current.flairId) }
            .sortedWith(
                compareByDescending<PostCardItem> { it.flairId != null && it.flairId == current.flairId }
                    .thenByDescending { it.communityId == current.communityId }
                    .thenByDescending { it.createdAt },
            )
            .take(limit)
    }

    private suspend fun loadVisiblePostsSnapshot(): List<PostCardItem> {
        return db.savedCollectionDao().observeAllVisiblePostsForCovers(decoyOnly = isDecoy).first()
    }

    suspend fun purgeExpiredTrashIfEnabled(): Int = withContext(Dispatchers.IO) {
        val days = securePreferences.trashAutoEmptyDays
        if (days <= 0) return@withContext 0
        val cutoffEpochMs = System.currentTimeMillis() - (days.toLong() * 86_400_000L)
        val expiredIds = db.postDao().getExpiredTrashedPostIds(cutoffEpochMs)
        expiredIds.forEach { permanentlyDeletePost(it) }
        expiredIds.size
    }

    suspend fun bulkMoveToCommunity(postIds: Set<Long>, communityId: Long) = withContext(Dispatchers.IO) {
        if (postIds.isEmpty()) return@withContext
        val toMove = postIds.mapNotNull { id ->
            val post = db.postDao().getById(id)
            if (post != null && post.communityId != communityId) id else null
        }
        if (toMove.isNotEmpty()) {
            db.postDao().bulkMoveToCommunity(toMove, communityId)
        }
        securePreferences.lastUsedCommunityId = communityId
    }

    suspend fun bulkSetFlair(postIds: Set<Long>, flairId: Long?) = withContext(Dispatchers.IO) {
        if (postIds.isEmpty()) return@withContext
        db.postDao().bulkSetFlair(postIds.toList(), flairId)
    }

    suspend fun bulkSetWatched(postIds: Set<Long>, isWatched: Boolean) = withContext(Dispatchers.IO) {
        if (postIds.isEmpty()) return@withContext
        db.postDao().bulkSetWatched(postIds.toList(), isWatched)
    }

    suspend fun bulkSetBookmarked(postIds: Set<Long>, isBookmarked: Boolean) = withContext(Dispatchers.IO) {
        if (postIds.isEmpty()) return@withContext
        db.postDao().bulkSetBookmarked(postIds.toList(), isBookmarked)
    }

    suspend fun bulkDeletePosts(postIds: Set<Long>) = withContext(Dispatchers.IO) {
        if (postIds.isEmpty()) return@withContext
        db.postDao().bulkSoftDelete(postIds.toList(), System.currentTimeMillis())
    }

    suspend fun replaceTrimmedVideo(postId: Long, tempTrimmedFile: File) = withContext(Dispatchers.IO) {
        val existing = db.postDao().getById(postId)
            ?: throw IllegalArgumentException("Post not found.")
        val imported = mediaStorage.finalizeTrimmedVideo(tempTrimmedFile)
        val oldVideo = existing.localVideoPath
        val oldThumb = existing.thumbnailPath
        try {
            db.postDao().update(
                existing.copy(
                    localVideoPath = imported.relativeVideoPath,
                    thumbnailPath = imported.relativeThumbnailPath,
                    mimeType = imported.mimeType,
                    contentHash = imported.contentHash,
                    videoDurationMs = imported.durationMs,
                    videoWidth = imported.width,
                    videoHeight = imported.height,
                ),
            )
        } catch (error: Exception) {
            mediaStorage.deleteRelativeFiles(imported.relativeVideoPath, imported.relativeThumbnailPath)
            throw error
        }
        mediaStorage.deleteRelativeFiles(oldVideo, oldThumb)
    }

    suspend fun saveTrimmedVideoAsNewPost(sourcePostId: Long, tempTrimmedFile: File): Long =
        withContext(Dispatchers.IO) {
            val source = db.postDao().getById(sourcePostId)
                ?: throw IllegalArgumentException("Post not found.")
            val imported = mediaStorage.finalizeTrimmedVideo(tempTrimmedFile)
            val newTitle = if (source.title.isNotBlank()) "${source.title} (Trimmed)" else ""
            try {
                db.postDao().insert(
                    PostEntity(
                        communityId = source.communityId,
                        flairId = source.flairId,
                        title = newTitle,
                        postType = PostType.VIDEO,
                        bodyText = source.bodyText,
                        localVideoPath = imported.relativeVideoPath,
                        thumbnailPath = imported.relativeThumbnailPath,
                        mimeType = imported.mimeType,
                        contentHash = imported.contentHash,
                        videoDurationMs = imported.durationMs,
                        videoWidth = imported.width,
                        videoHeight = imported.height,
                    ),
                )
            } catch (error: Exception) {
                mediaStorage.deleteRelativeFiles(imported.relativeVideoPath, imported.relativeThumbnailPath)
                throw error
            }
        }

    /**
     * Moves a published post to Trash (soft-delete). Drafts are permanently deleted immediately
     * so abandoned drafts never clutter Trash.
     */
    suspend fun deletePost(postId: Long) = withContext(Dispatchers.IO) {
        val existing = db.postDao().getById(postId) ?: return@withContext
        if (existing.isDraft) {
            permanentlyDeletePost(postId)
        } else {
            db.postDao().softDeleteById(postId, System.currentTimeMillis())
        }
    }

    suspend fun restorePost(postId: Long) = withContext(Dispatchers.IO) {
        db.postDao().restoreFromTrash(postId)
    }

    suspend fun permanentlyDeletePost(postId: Long) = withContext(Dispatchers.IO) {
        val paths = db.postDao().getMediaPathsByPostId(postId)
        val galleryPaths = db.postMediaDao().getByPost(postId).map { it.relativePath }
        db.postDao().deleteById(postId)
        if (paths != null) {
            mediaStorage.deleteRelativeFiles(
                paths.localVideoPath,
                paths.localImagePath,
                paths.thumbnailPath,
            )
        }
        if (galleryPaths.isNotEmpty()) {
            mediaStorage.deleteRelativeFiles(*galleryPaths.toTypedArray())
        }
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val ids = db.postDao().getTrashedPostIds(decoyOnly = isDecoy)
        ids.forEach { permanentlyDeletePost(it) }
        ids.size
    }

    suspend fun addNote(
        postId: Long,
        content: String,
        videoTimestampMs: Long?,
        parentNoteId: Long? = null,
    ): Long = withContext(Dispatchers.IO) {
        val trimmed = content.trim()
        require(trimmed.isNotBlank()) { "Note cannot be empty." }
        db.postNoteDao().insert(
            PostNoteEntity(
                postId = postId,
                parentNoteId = parentNoteId,
                content = trimmed,
                videoTimestampMs = videoTimestampMs?.coerceAtLeast(0L),
            ),
        )
    }

    suspend fun deleteNote(noteId: Long) = withContext(Dispatchers.IO) {
        db.postNoteDao().deleteById(noteId)
    }

    suspend fun getStorageUsage(): StorageUsageStats = mediaStorage.getStorageUsage()

    suspend fun cleanupOrphanedFiles(): OrphanCleanupResult = withContext(Dispatchers.IO) {
        val postRefs = db.postDao().getAllReferencedMediaPaths()
            .flatMap { listOfNotNull(it.localVideoPath, it.localImagePath, it.thumbnailPath) }
        val galleryRefs = db.postMediaDao().getAllRelativePaths()
        val avatarRefs = db.communityDao().getAllAvatarPaths()
        val bannerRefs = db.communityDao().getAllBannerPaths()
        mediaStorage.cleanupOrphanedFiles((postRefs + galleryRefs + avatarRefs + bannerRefs).toSet())
    }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (db.communityDao().count() == 0) {
            getDefaultCommunityId()
        }
    }
}
