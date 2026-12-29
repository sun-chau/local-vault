package com.localvault.app.data.repository

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.localvault.app.data.local.db.CommunityEntity
import com.localvault.app.data.local.db.FlairEntity
import com.localvault.app.data.local.db.LocalVaultDatabase
import com.localvault.app.data.local.db.PostEntity
import com.localvault.app.data.local.db.PostLinkEntity
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.data.local.db.PostNoteEntity
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.security.BackupCrypto
import com.localvault.app.data.storage.MediaStorageManager
import com.localvault.app.data.storage.UrlMetadataParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSummary(
    val mediaFileCount: Int,
    val totalBytes: Long,
)

data class MergeImportSummary(
    val postsImported: Int,
    val notesMerged: Int,
    val duplicatesSkipped: Int,
    val communitiesCreated: Int,
) {
    fun toDisplayMessage(): String =
        "Imported $postsImported new post${if (postsImported == 1) "" else "s"} • Merged $notesMerged note${if (notesMerged == 1) "" else "s"} • Skipped $duplicatesSkipped duplicate${if (duplicatesSkipped == 1) "" else "s"}"
}

class BackupRepository(
    private val context: Context,
    private val mediaStorage: MediaStorageManager,
    private val getDatabase: () -> LocalVaultDatabase,
    private val closeDatabase: () -> Unit,
    private val reloadDatabase: () -> Unit,
) {
    suspend fun exportVaultToZip(
        destinationUri: Uri,
        password: String? = null,
    ): BackupSummary = withContext(Dispatchers.IO) {
        mediaStorage.ensureDirectories()
        val db = getDatabase()
        checkpointDatabase(db)

        val dbFile = context.getDatabasePath(LocalVaultDatabase.DATABASE_NAME)
        if (!dbFile.exists() || dbFile.length() == 0L) {
            throw IOException("Database file not found for backup.")
        }

        val videoFiles = listDirFiles(mediaStorage.videosDir)
        val imageFiles = listDirFiles(mediaStorage.imagesDir)
        val audioFiles = listDirFiles(mediaStorage.audioDir)
        val thumbFiles = listDirFiles(mediaStorage.thumbsDir)
        val avatarFiles = listDirFiles(mediaStorage.avatarsDir)
        val bannerFiles = listDirFiles(mediaStorage.bannersDir)

        val manifestJson = JSONObject().apply {
            put("app", "LocalVault")
            put("scope", "full")
            put("schemaVersion", 11)
            put("encrypted", !password.isNullOrBlank())
            put("createdAt", System.currentTimeMillis())
            put("videoCount", videoFiles.size)
            put("imageCount", imageFiles.size)
            put("audioCount", audioFiles.size)
            put("thumbCount", thumbFiles.size)
            put("avatarCount", avatarFiles.size)
            put("bannerCount", bannerFiles.size)
        }.toString()

        val writePlainArchive: (ZipOutputStream) -> Long = { zip ->
            var bytes = 0L
            bytes += writeStringToZip(zip, manifestJson, MANIFEST_ENTRY)
            bytes += writeFileToZip(zip, dbFile, DB_ENTRY)

            videoFiles.forEach { file ->
                bytes += writeFileToZip(zip, file, "${MediaStorageManager.VIDEOS_DIR_NAME}/${file.name}")
            }
            imageFiles.forEach { file ->
                bytes += writeFileToZip(zip, file, "${MediaStorageManager.IMAGES_DIR_NAME}/${file.name}")
            }
            audioFiles.forEach { file ->
                bytes += writeFileToZip(zip, file, "${MediaStorageManager.AUDIO_DIR_NAME}/${file.name}")
            }
            thumbFiles.forEach { file ->
                bytes += writeFileToZip(zip, file, "${MediaStorageManager.THUMBS_DIR_NAME}/${file.name}")
            }
            avatarFiles.forEach { file ->
                bytes += writeFileToZip(zip, file, "${MediaStorageManager.AVATARS_DIR_NAME}/${file.name}")
            }
            bannerFiles.forEach { file ->
                bytes += writeFileToZip(zip, file, "${MediaStorageManager.BANNERS_DIR_NAME}/${file.name}")
            }
            zip.finish()
            bytes
        }

        val totalBytes = writePossiblyEncryptedZip(destinationUri, password, writePlainArchive)

        BackupSummary(
            mediaFileCount = videoFiles.size + imageFiles.size + audioFiles.size + thumbFiles.size + avatarFiles.size + bannerFiles.size,
            totalBytes = totalBytes,
        )
    }

    /** Checks whether a backup .zip contains the encrypted.flag marker. */
    suspend fun isBackupEncrypted(sourceUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val inStream = context.contentResolver.openInputStream(sourceUri) ?: return@withContext false
        runCatching {
            ZipInputStream(BufferedInputStream(inStream)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.replace('\\', '/').trimStart('/')
                    if (name == BackupCrypto.ENCRYPTED_FLAG_ENTRY) return@use true
                    zip.closeEntry()
                }
                false
            }
        }.getOrDefault(false)
    }

    private fun writePossiblyEncryptedZip(
        destinationUri: Uri,
        password: String?,
        writePlainArchive: (ZipOutputStream) -> Long,
    ): Long {
        val outStream = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IOException("Unable to open destination backup file.")

        if (password.isNullOrBlank()) {
            return ZipOutputStream(BufferedOutputStream(outStream)).use { zip ->
                writePlainArchive(zip)
            }
        }

        // Write inner plain .zip to a temp file, stream-encrypt it with AES-256-GCM into outer .zip
        val tempPlainZip = File(mediaStorage.tempBackupDir, "plain_${System.currentTimeMillis()}.zip")
        try {
            tempPlainZip.parentFile?.mkdirs()
            FileOutputStream(tempPlainZip).use { fos ->
                ZipOutputStream(BufferedOutputStream(fos)).use { zip ->
                    writePlainArchive(zip)
                }
            }
            var totalBytes = 0L
            ZipOutputStream(BufferedOutputStream(outStream)).use { outerZip ->
                totalBytes += writeStringToZip(outerZip, "AES-256-GCM", BackupCrypto.ENCRYPTED_FLAG_ENTRY)
                val encEntry = ZipEntry(BackupCrypto.ENCRYPTED_PAYLOAD_ENTRY)
                outerZip.putNextEntry(encEntry)
                FileInputStream(tempPlainZip).use { plainIn ->
                    // Do not close outerZip inside encryptStream
                    val noCloseOut = object : java.io.FilterOutputStream(outerZip) {
                        override fun close() {
                            out.flush()
                        }
                    }
                    BackupCrypto.encryptStream(plainIn, noCloseOut, password)
                }
                outerZip.closeEntry()
                totalBytes += encEntry.size.coerceAtLeast(0L)
                outerZip.finish()
            }
            return maxOf(totalBytes, tempPlainZip.length())
        } finally {
            runCatching { tempPlainZip.delete() }
            cleanupEmptyTempBackupDir()
        }
    }

    /**
     * Exports a single community (its flairs, non-draft/non-trashed posts, post_media, notes,
     * and ONLY referenced media files) into a portable .zip compatible with Merge/Replace import.
     */
    suspend fun exportCommunityToZip(
        communityId: Long,
        destinationUri: Uri,
        password: String? = null,
    ): BackupSummary =
        withContext(Dispatchers.IO) {
            mediaStorage.ensureDirectories()
            val db = getDatabase()
            val community = db.communityDao().getById(communityId)
                ?: throw IOException("Community not found.")
            val flairs = db.flairDao().getByCommunity(communityId)
            val posts = db.postDao().getActiveByCommunity(communityId)
            val postIds = posts.map { it.id }
            val mediaRows = if (postIds.isNotEmpty()) {
                postIds.flatMap { db.postMediaDao().getByPost(it) }
            } else {
                emptyList()
            }
            val linkRows = if (postIds.isNotEmpty()) {
                db.postLinkDao().getByPostIds(postIds)
            } else {
                emptyList()
            }
            val noteRows = if (postIds.isNotEmpty()) {
                db.postNoteDao().getByPostIds(postIds)
            } else {
                emptyList()
            }

            val stagingDir = File(mediaStorage.tempBackupDir, "export_comm_${System.currentTimeMillis()}")
            val tempDbFile = File(stagingDir, DB_ENTRY)
            try {
                stagingDir.mkdirs()
                writeSingleCommunityDatabase(tempDbFile, community, flairs, posts, mediaRows, linkRows, noteRows)

                val referencedRelPaths = buildSet {
                    community.avatarPath?.takeIf { it.isNotBlank() }?.let(::add)
                    community.bannerPath?.takeIf { it.isNotBlank() }?.let(::add)
                    posts.forEach { p ->
                        p.localVideoPath?.takeIf { it.isNotBlank() }?.let(::add)
                        p.localImagePath?.takeIf { it.isNotBlank() }?.let(::add)
                        p.thumbnailPath?.takeIf { it.isNotBlank() }?.let(::add)
                    }
                    mediaRows.forEach { m ->
                        if (m.relativePath.isNotBlank()) add(m.relativePath)
                    }
                }

                val existingFiles = referencedRelPaths.mapNotNull { rel ->
                    val file = mediaStorage.resolveRelativePath(rel)
                    if (file != null && file.exists() && file.isFile) rel to file else null
                }

                val manifestJson = JSONObject().apply {
                    put("app", "LocalVault")
                    put("scope", "community")
                    put("communityName", community.name)
                    put("schemaVersion", 11)
                    put("encrypted", !password.isNullOrBlank())
                    put("createdAt", System.currentTimeMillis())
                    put("postCount", posts.size)
                    put("mediaCount", existingFiles.size)
                }.toString()

                val totalBytes = writePossiblyEncryptedZip(destinationUri, password) { zip ->
                    var bytes = 0L
                    bytes += writeStringToZip(zip, manifestJson, MANIFEST_ENTRY)
                    bytes += writeFileToZip(zip, tempDbFile, DB_ENTRY)
                    existingFiles.forEach { (rel, file) ->
                        bytes += writeFileToZip(zip, file, rel.replace('\\', '/'))
                    }
                    zip.finish()
                    bytes
                }

                BackupSummary(
                    mediaFileCount = existingFiles.size,
                    totalBytes = totalBytes,
                )
            } finally {
                runCatching { stagingDir.deleteRecursively() }
                cleanupEmptyTempBackupDir()
            }
        }

    /**
     * Non-destructive smart merge import:
     * - Opens staged backup DB read-only
     * - Matches communities by case-insensitive name (creating any new ones)
     * - Detects duplicate posts via contentHash (VIDEO/IMAGE), normalized URL (LINK), or exact title + bodyText (TEXT)
     * - On duplicate: skips cloning post & media, merges non-duplicate notes, preserves watched/bookmarked/pinned,
     *   and un-deletes the existing post if it was in Trash.
     */
    suspend fun mergeVaultFromZip(
        sourceUri: Uri,
        password: String? = null,
    ): MergeImportSummary = withContext(Dispatchers.IO) {
        val stagingRoot = File(mediaStorage.tempBackupDir, "merge_${System.currentTimeMillis()}")
        val stagedDb = File(stagingRoot, DB_ENTRY)
        var backupDb: SQLiteDatabase? = null

        try {
            extractArchiveToStaging(sourceUri, stagingRoot, stagedDb, password)
            backupDb = SQLiteDatabase.openDatabase(stagedDb.path, null, SQLiteDatabase.OPEN_READONLY)

            val localDb = getDatabase()
            var communitiesCreated = 0
            var postsImported = 0
            var notesMerged = 0
            var duplicatesSkipped = 0

            // 1. Merge communities (case-insensitive by name)
            val localCommunities = localDb.communityDao().getAll(decoyOnly = false).toMutableList()
            val communityIdMap = mutableMapOf<Long, Long>()
            val backupCommCols = getTableColumns(backupDb, "communities")

            backupDb.rawQuery("SELECT * FROM communities", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val oldId = cursor.getLongOrDefault(backupCommCols, "id", 0L)
                    val name = cursor.getStringOrNull(backupCommCols, "name")?.trim().orEmpty()
                    if (name.isEmpty()) continue
                    val existing = localCommunities.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    if (existing != null) {
                        communityIdMap[oldId] = existing.id
                    } else {
                        val oldAvatarRel = cursor.getStringOrNull(backupCommCols, "avatarPath")
                        val copiedAvatar = copyStagedMediaIfExists(stagingRoot, oldAvatarRel, MediaStorageManager.AVATARS_DIR_NAME)
                        val oldBannerRel = cursor.getStringOrNull(backupCommCols, "bannerPath")
                        val copiedBanner = copyStagedMediaIfExists(stagingRoot, oldBannerRel, MediaStorageManager.BANNERS_DIR_NAME)
                        val newEntity = CommunityEntity(
                            name = name,
                            description = cursor.getStringOrNull(backupCommCols, "description").orEmpty(),
                            accentColorHex = cursor.getStringOrNull(backupCommCols, "accentColorHex")
                                ?: LocalVaultDatabase.DEFAULT_COMMUNITY_COLOR,
                            avatarPath = copiedAvatar,
                            bannerPath = copiedBanner,
                            isDecoyVisible = cursor.getIntOrDefault(backupCommCols, "isDecoyVisible", 0) == 1,
                            isPinned = cursor.getIntOrDefault(backupCommCols, "isPinned", 0) == 1,
                            createdAt = cursor.getLongOrDefault(backupCommCols, "createdAt", System.currentTimeMillis()),
                        )
                        val newId = localDb.communityDao().insert(newEntity)
                        localCommunities.add(newEntity.copy(id = newId))
                        communityIdMap[oldId] = newId
                        communitiesCreated++
                    }
                }
            }

            // 2. Merge flairs per mapped community
            val flairIdMap = mutableMapOf<Long, Long>()
            if (tableExists(backupDb, "flairs")) {
                val backupFlairCols = getTableColumns(backupDb, "flairs")
                val localFlairsByComm = localDb.flairDao().getAll().groupBy { it.communityId }
                    .mapValues { it.value.toMutableList() }
                    .toMutableMap()

                backupDb.rawQuery("SELECT * FROM flairs", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val oldFlairId = cursor.getLongOrDefault(backupFlairCols, "id", 0L)
                        val oldCommId = cursor.getLongOrDefault(backupFlairCols, "communityId", 0L)
                        val newCommId = communityIdMap[oldCommId] ?: continue
                        val label = cursor.getStringOrNull(backupFlairCols, "label")?.trim().orEmpty()
                        if (label.isEmpty()) continue
                        val list = localFlairsByComm.getOrPut(newCommId) { mutableListOf() }
                        val existingFlair = list.firstOrNull { it.label.equals(label, ignoreCase = true) }
                        if (existingFlair != null) {
                            flairIdMap[oldFlairId] = existingFlair.id
                        } else {
                            val newFlair = FlairEntity(
                                communityId = newCommId,
                                label = label,
                                colorHex = cursor.getStringOrNull(backupFlairCols, "colorHex") ?: "#5E9EFF",
                            )
                            val newId = localDb.flairDao().insert(newFlair)
                            list.add(newFlair.copy(id = newId))
                            flairIdMap[oldFlairId] = newId
                        }
                    }
                }
            }

            // Preload backup post_media & post_notes grouped by backup postId
            val backupMediaByPost = mutableMapOf<Long, MutableList<PostMediaEntity>>()
            if (tableExists(backupDb, "post_media")) {
                val cols = getTableColumns(backupDb, "post_media")
                backupDb.rawQuery("SELECT * FROM post_media ORDER BY sortOrder ASC, id ASC", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val postId = cursor.getLongOrDefault(cols, "postId", 0L)
                        val relPath = cursor.getStringOrNull(cols, "relativePath") ?: continue
                        backupMediaByPost.getOrPut(postId) { mutableListOf() }.add(
                            PostMediaEntity(
                                id = cursor.getLongOrDefault(cols, "id", 0L),
                                postId = postId,
                                relativePath = relPath,
                                mimeType = cursor.getStringOrNull(cols, "mimeType"),
                                sortOrder = cursor.getIntOrDefault(cols, "sortOrder", 0),
                            ),
                        )
                    }
                }
            }

            val backupLinksByPost = mutableMapOf<Long, MutableList<PostLinkEntity>>()
            if (tableExists(backupDb, "post_links")) {
                val cols = getTableColumns(backupDb, "post_links")
                backupDb.rawQuery("SELECT * FROM post_links ORDER BY sortOrder ASC, id ASC", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val postId = cursor.getLongOrDefault(cols, "postId", 0L)
                        val linkUrl = cursor.getStringOrNull(cols, "url") ?: continue
                        backupLinksByPost.getOrPut(postId) { mutableListOf() }.add(
                            PostLinkEntity(
                                id = cursor.getLongOrDefault(cols, "id", 0L),
                                postId = postId,
                                url = linkUrl,
                                domainBadge = cursor.getStringOrNull(cols, "domainBadge"),
                                caption = cursor.getStringOrNull(cols, "caption"),
                                sortOrder = cursor.getIntOrDefault(cols, "sortOrder", 0),
                            ),
                        )
                    }
                }
            }

            val backupNotesByPost = mutableMapOf<Long, MutableList<PostNoteEntity>>()
            if (tableExists(backupDb, "post_notes")) {
                val cols = getTableColumns(backupDb, "post_notes")
                backupDb.rawQuery("SELECT * FROM post_notes ORDER BY createdAt ASC, id ASC", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val postId = cursor.getLongOrDefault(cols, "postId", 0L)
                        val content = cursor.getStringOrNull(cols, "content") ?: continue
                        backupNotesByPost.getOrPut(postId) { mutableListOf() }.add(
                            PostNoteEntity(
                                id = cursor.getLongOrDefault(cols, "id", 0L),
                                postId = postId,
                                parentNoteId = cursor.getLongOrNull(cols, "parentNoteId"),
                                content = content,
                                videoTimestampMs = cursor.getLongOrNull(cols, "videoTimestampMs"),
                                createdAt = cursor.getLongOrDefault(cols, "createdAt", System.currentTimeMillis()),
                            ),
                        )
                    }
                }
            }

            // Build lookup indices over ALL local posts (including Trash so duplicates un-delete!)
            val localPosts = localDb.postDao().getAll()
            val localLinks = localDb.postLinkDao().getAll()
            val localPostById = localPosts.associateBy { it.id }
            val byHash = mutableMapOf<String, PostEntity>()
            val byUrl = mutableMapOf<String, PostEntity>()
            val byTextKey = mutableMapOf<String, PostEntity>()

            localPosts.forEach { p ->
                if (!p.isDraft) {
                    p.contentHash?.takeIf { it.isNotBlank() }?.let { byHash.putIfAbsent(it, p) }
                    if (p.postType == PostType.LINK && !p.url.isNullOrBlank()) {
                        UrlMetadataParser.normalizeUrl(p.url)?.let { byUrl.putIfAbsent(it, p) }
                    }
                    if (p.postType == PostType.TEXT) {
                        byTextKey.putIfAbsent(textDuplicateKey(p.title, p.bodyText), p)
                    }
                }
            }
            localLinks.forEach { l ->
                val parent = localPostById[l.postId]
                if (parent != null && !parent.isDraft) {
                    UrlMetadataParser.normalizeUrl(l.url)?.let { byUrl.putIfAbsent(it, parent) }
                }
            }

            // 3. Merge posts
            val postCols = getTableColumns(backupDb, "posts")
            backupDb.rawQuery("SELECT * FROM posts ORDER BY createdAt ASC, id ASC", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val isDraft = cursor.getIntOrDefault(postCols, "isDraft", 0) == 1
                    val deletedAt = cursor.getLongOrNull(postCols, "deletedAt")
                    if (isDraft || deletedAt != null) continue

                    val oldPostId = cursor.getLongOrDefault(postCols, "id", 0L)
                    val oldCommId = cursor.getLongOrDefault(postCols, "communityId", 0L)
                    val targetCommId = communityIdMap[oldCommId] ?: continue
                    val oldFlairId = cursor.getLongOrNull(postCols, "flairId")
                    val targetFlairId = oldFlairId?.let { flairIdMap[it] }

                    val typeStr = cursor.getStringOrNull(postCols, "postType") ?: PostType.TEXT.name
                    val postType = runCatching { PostType.valueOf(typeStr) }.getOrDefault(PostType.TEXT)
                    val title = cursor.getStringOrNull(postCols, "title").orEmpty()
                    val bodyText = cursor.getStringOrNull(postCols, "bodyText")
                    val rawUrl = cursor.getStringOrNull(postCols, "url")
                    val normalizedUrl = if (postType == PostType.LINK && !rawUrl.isNullOrBlank()) {
                        UrlMetadataParser.normalizeUrl(rawUrl)
                    } else {
                        null
                    }
                    val contentHash = cursor.getStringOrNull(postCols, "contentHash")?.takeIf { it.isNotBlank() }
                    val isWatched = cursor.getIntOrDefault(postCols, "isWatched", 0) == 1
                    val isBookmarked = cursor.getIntOrDefault(postCols, "isBookmarked", 0) == 1
                    val isPinned = cursor.getIntOrDefault(postCols, "isPinned", 0) == 1

                    val incomingLinks = backupLinksByPost[oldPostId].orEmpty()
                    val duplicateMatch: PostEntity? = when (postType) {
                        PostType.VIDEO, PostType.IMAGE, PostType.AUDIO -> contentHash?.let { byHash[it] }
                        PostType.LINK -> {
                            normalizedUrl?.let { byUrl[it] }
                                ?: incomingLinks.firstNotNullOfOrNull { link ->
                                    UrlMetadataParser.normalizeUrl(link.url)?.let { byUrl[it] }
                                }
                        }
                        PostType.TEXT -> byTextKey[textDuplicateKey(title, bodyText)]
                    }

                    val incomingNotes = backupNotesByPost[oldPostId].orEmpty()

                    if (duplicateMatch != null) {
                        duplicatesSkipped++
                        // Preserve watched / bookmarked / pinned if set in either copy; un-delete from Trash!
                        val updated = duplicateMatch.copy(
                            isWatched = duplicateMatch.isWatched || isWatched,
                            isBookmarked = duplicateMatch.isBookmarked || isBookmarked,
                            isPinned = duplicateMatch.isPinned || isPinned,
                            deletedAt = null,
                        )
                        if (updated != duplicateMatch) {
                            localDb.postDao().update(updated)
                            contentHash?.let { byHash[it] = updated }
                            normalizedUrl?.let { byUrl[it] = updated }
                            if (postType == PostType.TEXT) {
                                byTextKey[textDuplicateKey(updated.title, updated.bodyText)] = updated
                            }
                        }
                        notesMerged += mergeNotesIntoPost(localDb, duplicateMatch.id, incomingNotes)
                    } else {
                        val oldVideo = cursor.getStringOrNull(postCols, "localVideoPath")
                        val oldImage = cursor.getStringOrNull(postCols, "localImagePath")
                        val oldThumb = cursor.getStringOrNull(postCols, "thumbnailPath")

                        val newVideo = copyStagedMediaIfExists(stagingRoot, oldVideo, MediaStorageManager.VIDEOS_DIR_NAME)
                        val newThumb = copyStagedMediaIfExists(stagingRoot, oldThumb, MediaStorageManager.THUMBS_DIR_NAME)

                        val incomingGallery = backupMediaByPost[oldPostId].orEmpty()
                        val copiedGallery = mutableListOf<Triple<String, String?, Int>>()
                        incomingGallery.forEachIndexed { idx, item ->
                            val copied = copyStagedMediaIfExists(stagingRoot, item.relativePath, MediaStorageManager.IMAGES_DIR_NAME)
                            if (copied != null) {
                                copiedGallery.add(Triple(copied, item.mimeType, item.sortOrder.takeIf { it >= 0 } ?: idx))
                            }
                        }
                        val newImage = copiedGallery.firstOrNull()?.first
                            ?: copyStagedMediaIfExists(stagingRoot, oldImage, MediaStorageManager.IMAGES_DIR_NAME)

                        val newPost = PostEntity(
                            communityId = targetCommId,
                            flairId = targetFlairId,
                            title = title,
                            postType = postType,
                            bodyText = bodyText,
                            url = normalizedUrl ?: rawUrl,
                            domainBadge = cursor.getStringOrNull(postCols, "domainBadge")
                                ?: normalizedUrl?.let { UrlMetadataParser.extractDomain(it) },
                            localVideoPath = newVideo,
                            localImagePath = newImage,
                            thumbnailPath = newThumb,
                            mimeType = cursor.getStringOrNull(postCols, "mimeType"),
                            contentHash = contentHash,
                            videoDurationMs = cursor.getLongOrDefault(postCols, "videoDurationMs", 0L),
                            videoWidth = cursor.getIntOrDefault(postCols, "videoWidth", 0),
                            videoHeight = cursor.getIntOrDefault(postCols, "videoHeight", 0),
                            lastPlaybackPositionMs = cursor.getLongOrDefault(postCols, "lastPlaybackPositionMs", 0L),
                            isWatched = isWatched,
                            isBookmarked = isBookmarked,
                            isPinned = isPinned,
                            isDraft = false,
                            deletedAt = null,
                            createdAt = cursor.getLongOrDefault(postCols, "createdAt", System.currentTimeMillis()),
                        )
                        val newPostId = localDb.postDao().insert(newPost)
                        val inserted = newPost.copy(id = newPostId)
                        contentHash?.let { byHash.putIfAbsent(it, inserted) }
                        normalizedUrl?.let { byUrl.putIfAbsent(it, inserted) }
                        if (postType == PostType.TEXT) {
                            byTextKey.putIfAbsent(textDuplicateKey(title, bodyText), inserted)
                        }

                        if (copiedGallery.isNotEmpty()) {
                            localDb.postMediaDao().insertAll(
                                copiedGallery.map { (path, mime, order) ->
                                    PostMediaEntity(
                                        postId = newPostId,
                                        relativePath = path,
                                        mimeType = mime,
                                        sortOrder = order,
                                    )
                                },
                            )
                        }
                        if (incomingLinks.isNotEmpty()) {
                            localDb.postLinkDao().insertAll(
                                incomingLinks.mapIndexed { idx, link ->
                                    val norm = UrlMetadataParser.normalizeUrl(link.url) ?: link.url
                                    byUrl.putIfAbsent(norm, inserted)
                                    PostLinkEntity(
                                        postId = newPostId,
                                        url = norm,
                                        domainBadge = link.domainBadge ?: UrlMetadataParser.extractDomain(norm),
                                        caption = link.caption,
                                        sortOrder = idx,
                                    )
                                },
                            )
                        } else if (postType == PostType.LINK && !newPost.url.isNullOrBlank()) {
                            localDb.postLinkDao().insertAll(
                                listOf(
                                    PostLinkEntity(
                                        postId = newPostId,
                                        url = newPost.url,
                                        domainBadge = newPost.domainBadge,
                                        caption = null,
                                        sortOrder = 0,
                                    ),
                                ),
                            )
                        }
                        notesMerged += mergeNotesIntoPost(localDb, newPostId, incomingNotes)
                        postsImported++
                    }
                }
            }

            MergeImportSummary(
                postsImported = postsImported,
                notesMerged = notesMerged,
                duplicatesSkipped = duplicatesSkipped,
                communitiesCreated = communitiesCreated,
            )
        } finally {
            runCatching { backupDb?.close() }
            runCatching { stagingRoot.deleteRecursively() }
            cleanupEmptyTempBackupDir()
        }
    }

    suspend fun restoreVaultFromZip(
        sourceUri: Uri,
        password: String? = null,
    ): BackupSummary = withContext(Dispatchers.IO) {
        val stagingRoot = File(mediaStorage.tempBackupDir, "restore_${System.currentTimeMillis()}")
        val stagedVideos = File(stagingRoot, MediaStorageManager.VIDEOS_DIR_NAME)
        val stagedImages = File(stagingRoot, MediaStorageManager.IMAGES_DIR_NAME)
        val stagedAudio = File(stagingRoot, MediaStorageManager.AUDIO_DIR_NAME)
        val stagedThumbs = File(stagingRoot, MediaStorageManager.THUMBS_DIR_NAME)
        val stagedAvatars = File(stagingRoot, MediaStorageManager.AVATARS_DIR_NAME)
        val stagedBanners = File(stagingRoot, MediaStorageManager.BANNERS_DIR_NAME)
        val stagedDb = File(stagingRoot, DB_ENTRY)

        try {
            val (mediaCount, totalBytes) = extractArchiveToStaging(sourceUri, stagingRoot, stagedDb, password)

            closeDatabase()

            val dbFile = context.getDatabasePath(LocalVaultDatabase.DATABASE_NAME)
            dbFile.parentFile?.mkdirs()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            File(dbFile.path + "-journal").delete()

            stagedDb.copyTo(dbFile, overwrite = true)
            replaceDirectoryContents(stagedVideos, mediaStorage.videosDir)
            replaceDirectoryContents(stagedImages, mediaStorage.imagesDir)
            replaceDirectoryContents(stagedAudio, mediaStorage.audioDir)
            replaceDirectoryContents(stagedThumbs, mediaStorage.thumbsDir)
            replaceDirectoryContents(stagedAvatars, mediaStorage.avatarsDir)
            replaceDirectoryContents(stagedBanners, mediaStorage.bannersDir)
            mediaStorage.ensureDirectories()
            reloadDatabase()

            BackupSummary(
                mediaFileCount = mediaCount,
                totalBytes = totalBytes,
            )
        } finally {
            runCatching { stagingRoot.deleteRecursively() }
            cleanupEmptyTempBackupDir()
        }
    }

    private suspend fun mergeNotesIntoPost(
        localDb: LocalVaultDatabase,
        targetPostId: Long,
        incomingNotes: List<PostNoteEntity>,
    ): Int {
        if (incomingNotes.isEmpty()) return 0
        val existingNotes = localDb.postNoteDao().getByPost(targetPostId)
        val existingKeys = existingNotes.map { noteDuplicateKey(it.content, it.videoTimestampMs) }.toMutableSet()
        val existingByKey = existingNotes.associateBy { noteDuplicateKey(it.content, it.videoTimestampMs) }.toMutableMap()
        val oldToNewNoteId = mutableMapOf<Long, Long>()
        var added = 0

        // Pass 1: top-level notes
        incomingNotes.filter { it.parentNoteId == null }.forEach { note ->
            val key = noteDuplicateKey(note.content, note.videoTimestampMs)
            val already = existingByKey[key]
            if (already != null) {
                oldToNewNoteId[note.id] = already.id
            } else if (existingKeys.add(key)) {
                val newId = localDb.postNoteDao().insert(
                    PostNoteEntity(
                        postId = targetPostId,
                        parentNoteId = null,
                        content = note.content,
                        videoTimestampMs = note.videoTimestampMs,
                        createdAt = note.createdAt,
                    ),
                )
                oldToNewNoteId[note.id] = newId
                added++
            }
        }
        // Pass 2: replies
        incomingNotes.filter { it.parentNoteId != null }.forEach { note ->
            val key = noteDuplicateKey(note.content, note.videoTimestampMs)
            if (existingKeys.add(key)) {
                val mappedParent = note.parentNoteId?.let { oldToNewNoteId[it] }
                val newId = localDb.postNoteDao().insert(
                    PostNoteEntity(
                        postId = targetPostId,
                        parentNoteId = mappedParent,
                        content = note.content,
                        videoTimestampMs = note.videoTimestampMs,
                        createdAt = note.createdAt,
                    ),
                )
                oldToNewNoteId[note.id] = newId
                added++
            }
        }
        return added
    }

    private fun copyStagedMediaIfExists(
        stagingRoot: File,
        relativePath: String?,
        targetDirName: String,
    ): String? {
        if (relativePath.isNullOrBlank()) return null
        val normalized = relativePath.replace('\\', '/').trimStart('/')
        val stagedFile = File(stagingRoot, normalized)
        val stagingCanonical = stagingRoot.canonicalPath + File.separator
        if (!stagedFile.canonicalPath.startsWith(stagingCanonical) || !stagedFile.exists() || !stagedFile.isFile) {
            return null
        }
        val destDir = when (targetDirName) {
            MediaStorageManager.VIDEOS_DIR_NAME -> mediaStorage.videosDir
            MediaStorageManager.IMAGES_DIR_NAME -> mediaStorage.imagesDir
            MediaStorageManager.AUDIO_DIR_NAME -> mediaStorage.audioDir
            MediaStorageManager.THUMBS_DIR_NAME -> mediaStorage.thumbsDir
            MediaStorageManager.AVATARS_DIR_NAME -> mediaStorage.avatarsDir
            MediaStorageManager.BANNERS_DIR_NAME -> mediaStorage.bannersDir
            else -> return null
        }
        destDir.mkdirs()
        var targetName = stagedFile.name
        if (File(destDir, targetName).exists()) {
            val ext = targetName.substringAfterLast('.', "")
            targetName = if (ext.isNotEmpty()) "${UUID.randomUUID()}.$ext" else UUID.randomUUID().toString()
        }
        val destFile = File(destDir, targetName)
        stagedFile.copyTo(destFile, overwrite = false)
        return "$targetDirName/$targetName"
    }

    private fun writeSingleCommunityDatabase(
        destDbFile: File,
        community: CommunityEntity,
        flairs: List<FlairEntity>,
        posts: List<PostEntity>,
        mediaRows: List<PostMediaEntity>,
        linkRows: List<PostLinkEntity>,
        noteRows: List<PostNoteEntity>,
    ) {
        val db = SQLiteDatabase.openOrCreateDatabase(destDbFile, null)
        try {
            db.execSQL(
                """
                CREATE TABLE communities (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    description TEXT NOT NULL,
                    accentColorHex TEXT NOT NULL,
                    avatarPath TEXT,
                    bannerPath TEXT,
                    isDecoyVisible INTEGER NOT NULL DEFAULT 0,
                    isPinned INTEGER NOT NULL DEFAULT 0,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE flairs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    communityId INTEGER NOT NULL,
                    label TEXT NOT NULL,
                    colorHex TEXT NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE posts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    communityId INTEGER NOT NULL,
                    flairId INTEGER,
                    title TEXT NOT NULL,
                    postType TEXT NOT NULL,
                    bodyText TEXT,
                    url TEXT,
                    domainBadge TEXT,
                    localVideoPath TEXT,
                    localImagePath TEXT,
                    thumbnailPath TEXT,
                    mimeType TEXT,
                    contentHash TEXT,
                    videoDurationMs INTEGER NOT NULL DEFAULT 0,
                    videoWidth INTEGER NOT NULL DEFAULT 0,
                    videoHeight INTEGER NOT NULL DEFAULT 0,
                    lastPlaybackPositionMs INTEGER NOT NULL DEFAULT 0,
                    isWatched INTEGER NOT NULL DEFAULT 0,
                    isBookmarked INTEGER NOT NULL DEFAULT 0,
                    isPinned INTEGER NOT NULL DEFAULT 0,
                    isDraft INTEGER NOT NULL DEFAULT 0,
                    deletedAt INTEGER,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE post_media (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    postId INTEGER NOT NULL,
                    relativePath TEXT NOT NULL,
                    mimeType TEXT,
                    sortOrder INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE post_links (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    postId INTEGER NOT NULL,
                    url TEXT NOT NULL,
                    domainBadge TEXT,
                    caption TEXT,
                    sortOrder INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE post_notes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    postId INTEGER NOT NULL,
                    parentNoteId INTEGER,
                    content TEXT NOT NULL,
                    videoTimestampMs INTEGER,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent(),
            )

            db.beginTransaction()
            try {
                db.insertOrThrow(
                    "communities",
                    null,
                    ContentValues().apply {
                        put("id", community.id)
                        put("name", community.name)
                        put("description", community.description)
                        put("accentColorHex", community.accentColorHex)
                        put("avatarPath", community.avatarPath)
                        put("bannerPath", community.bannerPath)
                        put("isDecoyVisible", if (community.isDecoyVisible) 1 else 0)
                        put("isPinned", if (community.isPinned) 1 else 0)
                        put("createdAt", community.createdAt)
                    },
                )
                flairs.forEach { f ->
                    db.insertOrThrow(
                        "flairs",
                        null,
                        ContentValues().apply {
                            put("id", f.id)
                            put("communityId", f.communityId)
                            put("label", f.label)
                            put("colorHex", f.colorHex)
                        },
                    )
                }
                posts.forEach { p ->
                    db.insertOrThrow(
                        "posts",
                        null,
                        ContentValues().apply {
                            put("id", p.id)
                            put("communityId", p.communityId)
                            put("flairId", p.flairId)
                            put("title", p.title)
                            put("postType", p.postType.name)
                            put("bodyText", p.bodyText)
                            put("url", p.url)
                            put("domainBadge", p.domainBadge)
                            put("localVideoPath", p.localVideoPath)
                            put("localImagePath", p.localImagePath)
                            put("thumbnailPath", p.thumbnailPath)
                            put("mimeType", p.mimeType)
                            put("contentHash", p.contentHash)
                            put("videoDurationMs", p.videoDurationMs)
                            put("videoWidth", p.videoWidth)
                            put("videoHeight", p.videoHeight)
                            put("lastPlaybackPositionMs", p.lastPlaybackPositionMs)
                            put("isWatched", if (p.isWatched) 1 else 0)
                            put("isBookmarked", if (p.isBookmarked) 1 else 0)
                            put("isPinned", if (p.isPinned) 1 else 0)
                            put("isDraft", 0)
                            putNull("deletedAt")
                            put("createdAt", p.createdAt)
                        },
                    )
                }
                mediaRows.forEach { m ->
                    db.insertOrThrow(
                        "post_media",
                        null,
                        ContentValues().apply {
                            put("id", m.id)
                            put("postId", m.postId)
                            put("relativePath", m.relativePath)
                            put("mimeType", m.mimeType)
                            put("sortOrder", m.sortOrder)
                        },
                    )
                }
                linkRows.forEach { l ->
                    db.insertOrThrow(
                        "post_links",
                        null,
                        ContentValues().apply {
                            put("id", l.id)
                            put("postId", l.postId)
                            put("url", l.url)
                            put("domainBadge", l.domainBadge)
                            put("caption", l.caption)
                            put("sortOrder", l.sortOrder)
                        },
                    )
                }
                noteRows.forEach { n ->
                    db.insertOrThrow(
                        "post_notes",
                        null,
                        ContentValues().apply {
                            put("id", n.id)
                            put("postId", n.postId)
                            put("parentNoteId", n.parentNoteId)
                            put("content", n.content)
                            put("videoTimestampMs", n.videoTimestampMs)
                            put("createdAt", n.createdAt)
                        },
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            db.version = 9
        } finally {
            db.close()
        }
    }

    private fun extractArchiveToStaging(
        sourceUri: Uri,
        stagingRoot: File,
        stagedDb: File,
        password: String? = null,
    ): Pair<Int, Long> {
        if (stagingRoot.exists()) stagingRoot.deleteRecursively()
        listOf(
            MediaStorageManager.VIDEOS_DIR_NAME,
            MediaStorageManager.IMAGES_DIR_NAME,
            MediaStorageManager.AUDIO_DIR_NAME,
            MediaStorageManager.THUMBS_DIR_NAME,
            MediaStorageManager.AVATARS_DIR_NAME,
            MediaStorageManager.BANNERS_DIR_NAME,
        ).forEach { File(stagingRoot, it).mkdirs() }

        // Detect whether outer archive is AES-256 encrypted
        var isEncrypted = false
        val probeStream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IOException("Unable to open selected backup archive.")
        ZipInputStream(BufferedInputStream(probeStream)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/').trimStart('/')
                if (name == BackupCrypto.ENCRYPTED_FLAG_ENTRY) {
                    isEncrypted = true
                    break
                }
                zip.closeEntry()
            }
        }

        if (isEncrypted) {
            if (password.isNullOrBlank()) {
                throw SecurityException("Password required for encrypted backup.")
            }
            val tempDecryptedZip = File(stagingRoot, "_decrypted_inner.zip")
            try {
                val encIn = context.contentResolver.openInputStream(sourceUri)
                    ?: throw IOException("Unable to open encrypted backup archive.")
                var foundPayload = false
                ZipInputStream(BufferedInputStream(encIn)).use { outerZip ->
                    while (true) {
                        val entry = outerZip.nextEntry ?: break
                        val name = entry.name.replace('\\', '/').trimStart('/')
                        if (name == BackupCrypto.ENCRYPTED_PAYLOAD_ENTRY) {
                            foundPayload = true
                            FileOutputStream(tempDecryptedZip).use { plainOut ->
                                BackupCrypto.decryptStream(outerZip, plainOut, password)
                            }
                            break
                        }
                        outerZip.closeEntry()
                    }
                }
                if (!foundPayload || !tempDecryptedZip.exists()) {
                    throw IOException("Invalid encrypted backup: missing payload.")
                }
                return FileInputStream(tempDecryptedZip).use { plainIn ->
                    extractPlainZipStream(plainIn, stagingRoot, stagedDb)
                }
            } catch (e: javax.crypto.AEADBadTagException) {
                throw SecurityException("Incorrect backup password or corrupted archive.")
            } finally {
                runCatching { tempDecryptedZip.delete() }
            }
        }

        val inStream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IOException("Unable to open selected backup archive.")
        return inStream.use { extractPlainZipStream(it, stagingRoot, stagedDb) }
    }

    private fun extractPlainZipStream(
        inStream: java.io.InputStream,
        stagingRoot: File,
        stagedDb: File,
    ): Pair<Int, Long> {
        val stagingCanonical = stagingRoot.canonicalPath + File.separator
        var mediaCount = 0
        var totalBytes = 0L
        var hasDbEntry = false

        ZipInputStream(BufferedInputStream(inStream)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) {
                    zip.closeEntry()
                    continue
                }
                val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                if (!isAllowedEntry(normalizedName)) {
                    zip.closeEntry()
                    continue
                }
                val targetFile = File(stagingRoot, normalizedName)
                if (!targetFile.canonicalPath.startsWith(stagingCanonical)) {
                    throw SecurityException("Invalid path detected inside backup archive.")
                }
                targetFile.parentFile?.mkdirs()
                FileOutputStream(targetFile).use { out ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        totalBytes += read
                    }
                    out.flush()
                }
                zip.closeEntry()

                when {
                    normalizedName == DB_ENTRY -> hasDbEntry = true
                    normalizedName.startsWith("${MediaStorageManager.VIDEOS_DIR_NAME}/") ||
                        normalizedName.startsWith("${MediaStorageManager.IMAGES_DIR_NAME}/") ||
                        normalizedName.startsWith("${MediaStorageManager.AUDIO_DIR_NAME}/") ||
                        normalizedName.startsWith("${MediaStorageManager.THUMBS_DIR_NAME}/") ||
                        normalizedName.startsWith("${MediaStorageManager.AVATARS_DIR_NAME}/") ||
                        normalizedName.startsWith("${MediaStorageManager.BANNERS_DIR_NAME}/") -> mediaCount++
                }
            }
        }

        if (!hasDbEntry || !stagedDb.exists()) {
            throw IOException("Invalid backup: missing $DB_ENTRY.")
        }
        if (!hasValidSqliteHeader(stagedDb)) {
            throw IOException("Invalid backup: database file is corrupted or not SQLite.")
        }
        return mediaCount to totalBytes
    }

    private fun listDirFiles(dir: File): List<File> =
        dir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }.orEmpty()

    private fun textDuplicateKey(title: String, bodyText: String?): String =
        "$title\u0000${bodyText.orEmpty()}"

    private fun noteDuplicateKey(content: String, timestampMs: Long?): String =
        "${content.trim()}|${timestampMs ?: -1L}"

    private fun tableExists(db: SQLiteDatabase, tableName: String): Boolean {
        return db.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type='table' AND name=? LIMIT 1",
            arrayOf(tableName),
        ).use { it.moveToFirst() }
    }

    private fun getTableColumns(db: SQLiteDatabase, tableName: String): Set<String> {
        val cols = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info($tableName)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) cols.add(cursor.getString(nameIdx))
            }
        }
        return cols
    }

    private fun Cursor.getStringOrNull(cols: Set<String>, name: String): String? {
        if (name !in cols) return null
        val idx = getColumnIndex(name)
        return if (idx >= 0 && !isNull(idx)) getString(idx) else null
    }

    private fun Cursor.getLongOrNull(cols: Set<String>, name: String): Long? {
        if (name !in cols) return null
        val idx = getColumnIndex(name)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else null
    }

    private fun Cursor.getLongOrDefault(cols: Set<String>, name: String, default: Long): Long =
        getLongOrNull(cols, name) ?: default

    private fun Cursor.getIntOrDefault(cols: Set<String>, name: String, default: Int): Int {
        if (name !in cols) return default
        val idx = getColumnIndex(name)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else default
    }

    private fun checkpointDatabase(db: LocalVaultDatabase) {
        runCatching {
            val cursor = db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)")
            cursor.use {
                if (it.moveToFirst()) {
                    // Consumed to complete checkpoint
                }
            }
        }
    }

    private fun writeStringToZip(zip: ZipOutputStream, content: String, entryName: String): Long {
        zip.putNextEntry(ZipEntry(entryName))
        val bytes = content.toByteArray(Charsets.UTF_8)
        zip.write(bytes)
        zip.closeEntry()
        return bytes.size.toLong()
    }

    private fun writeFileToZip(zip: ZipOutputStream, file: File, entryName: String): Long {
        zip.putNextEntry(ZipEntry(entryName))
        var bytes = 0L
        FileInputStream(file).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                zip.write(buffer, 0, read)
                bytes += read
            }
        }
        zip.closeEntry()
        return bytes
    }

    private fun isAllowedEntry(name: String): Boolean {
        if (name.contains("..")) return false
        val leaf = name.substringAfter('/')
        return name == MANIFEST_ENTRY ||
            name == DB_ENTRY ||
            (name.startsWith("${MediaStorageManager.VIDEOS_DIR_NAME}/") && leaf.isNotBlank() && !leaf.contains('/')) ||
            (name.startsWith("${MediaStorageManager.IMAGES_DIR_NAME}/") && leaf.isNotBlank() && !leaf.contains('/')) ||
            (name.startsWith("${MediaStorageManager.AUDIO_DIR_NAME}/") && leaf.isNotBlank() && !leaf.contains('/')) ||
            (name.startsWith("${MediaStorageManager.THUMBS_DIR_NAME}/") && leaf.isNotBlank() && !leaf.contains('/')) ||
            (name.startsWith("${MediaStorageManager.AVATARS_DIR_NAME}/") && leaf.isNotBlank() && !leaf.contains('/')) ||
            (name.startsWith("${MediaStorageManager.BANNERS_DIR_NAME}/") && leaf.isNotBlank() && !leaf.contains('/'))
    }

    private fun hasValidSqliteHeader(file: File): Boolean {
        if (file.length() < SQLITE_HEADER.size) return false
        return runCatching {
            val header = ByteArray(SQLITE_HEADER.size)
            FileInputStream(file).use { it.read(header) } == SQLITE_HEADER.size &&
                header.contentEquals(SQLITE_HEADER)
        }.getOrDefault(false)
    }

    private fun replaceDirectoryContents(sourceDir: File, targetDir: File) {
        if (targetDir.exists()) {
            targetDir.listFiles()?.forEach { file ->
                if (file.name != ".nomedia") {
                    file.deleteRecursively()
                }
            }
        } else {
            targetDir.mkdirs()
        }
        sourceDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name != ".nomedia") {
                file.copyTo(File(targetDir, file.name), overwrite = true)
            }
        }
    }

    private fun cleanupEmptyTempBackupDir() {
        runCatching {
            if (mediaStorage.tempBackupDir.exists() && mediaStorage.tempBackupDir.list().isNullOrEmpty()) {
                mediaStorage.tempBackupDir.delete()
            }
        }
    }

    companion object {
        private const val MANIFEST_ENTRY = "manifest.json"
        private const val DB_ENTRY = LocalVaultDatabase.DATABASE_NAME
        private const val BUFFER_SIZE = 64 * 1024
        private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    }
}
