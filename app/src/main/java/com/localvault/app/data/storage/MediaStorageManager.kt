package com.localvault.app.data.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private data class CopiedStreamInfo(
    val bytesCopied: Long,
    val sha256Hex: String,
)

data class ImportedVideoFiles(
    val relativeVideoPath: String,
    val relativeThumbnailPath: String?,
    val mimeType: String,
    val contentHash: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val suggestedTitle: String?,
)

data class ImportedImageFiles(
    val relativeImagePath: String,
    val mimeType: String,
    val contentHash: String,
    val sizeBytes: Long,
    val suggestedTitle: String?,
)

data class ImportedAudioFiles(
    val relativeAudioPath: String,
    val mimeType: String,
    val contentHash: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val suggestedTitle: String?,
)

data class StorageUsageStats(
    val videoBytes: Long,
    val videoCount: Int,
    val imageBytes: Long,
    val imageCount: Int,
    val audioBytes: Long = 0L,
    val audioCount: Int = 0,
    val thumbBytes: Long,
    val thumbCount: Int,
    val avatarBytes: Long = 0L,
    val avatarCount: Int = 0,
    val bannerBytes: Long = 0L,
    val bannerCount: Int = 0,
) {
    val totalBytes: Long get() = videoBytes + imageBytes + audioBytes + thumbBytes + avatarBytes + bannerBytes
}

data class OrphanCleanupResult(
    val deletedFiles: Int,
    val reclaimedBytes: Long,
)

class MediaStorageManager(
    private val context: Context,
    private val thumbnailGenerator: ThumbnailGenerator,
) {
    val filesRoot: File get() = context.filesDir
    val videosDir: File get() = File(filesRoot, VIDEOS_DIR_NAME)
    val imagesDir: File get() = File(filesRoot, IMAGES_DIR_NAME)
    val audioDir: File get() = File(filesRoot, AUDIO_DIR_NAME)
    val thumbsDir: File get() = File(filesRoot, THUMBS_DIR_NAME)
    val avatarsDir: File get() = File(filesRoot, AVATARS_DIR_NAME)
    val bannersDir: File get() = File(filesRoot, BANNERS_DIR_NAME)
    val tempBackupDir: File get() = File(filesRoot, TEMP_BACKUP_DIR_NAME)

    init {
        ensureDirectories()
    }

    fun ensureDirectories() {
        listOf(videosDir, imagesDir, audioDir, thumbsDir, avatarsDir, bannersDir).forEach { dir ->
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val nomedia = File(dir, ".nomedia")
            if (!nomedia.exists()) {
                runCatching { nomedia.createNewFile() }
            }
        }
    }

    fun resolveRelativePath(relativePath: String?): File? {
        if (relativePath.isNullOrBlank()) return null
        return runCatching {
            val rootCanonical = filesRoot.canonicalPath + File.separator
            val candidate = File(filesRoot, relativePath)
            val candidateCanonical = candidate.canonicalPath
            if (candidateCanonical.startsWith(rootCanonical)) candidate else null
        }.getOrNull()
    }

    suspend fun importVideo(sourceUri: Uri): ImportedVideoFiles = withContext(Dispatchers.IO) {
        ensureDirectories()
        val displayName = queryDisplayName(sourceUri)
        val mimeType = resolveMimeType(sourceUri, displayName, fallback = "video/mp4")
        val extension = resolveExtension(displayName, mimeType, fallback = "mp4")
        val uuid = UUID.randomUUID().toString()
        val relativeVideoPath = "$VIDEOS_DIR_NAME/$uuid.$extension"
        val relativeThumbPath = "$THUMBS_DIR_NAME/$uuid.jpg"
        val destVideo = File(filesRoot, relativeVideoPath)
        val destThumb = File(filesRoot, relativeThumbPath)

        try {
            val copied = copyUriToFile(sourceUri, destVideo)
            val meta = thumbnailGenerator.extractMetadataAndThumbnail(destVideo, destThumb)
            val suggestedTitle = suggestTitle(displayName)

            ImportedVideoFiles(
                relativeVideoPath = relativeVideoPath,
                relativeThumbnailPath = if (meta.thumbnailCreated) relativeThumbPath else null,
                mimeType = mimeType,
                contentHash = copied.sha256Hex,
                durationMs = meta.durationMs,
                width = meta.width,
                height = meta.height,
                sizeBytes = copied.bytesCopied,
                suggestedTitle = suggestedTitle,
            )
        } catch (error: Exception) {
            runCatching { if (destVideo.exists()) destVideo.delete() }
            runCatching { if (destThumb.exists()) destThumb.delete() }
            throw error
        }
    }

    suspend fun importImage(sourceUri: Uri): ImportedImageFiles = withContext(Dispatchers.IO) {
        ensureDirectories()
        val displayName = queryDisplayName(sourceUri)
        val mimeType = resolveMimeType(sourceUri, displayName, fallback = "image/jpeg")
        val extension = resolveExtension(displayName, mimeType, fallback = "jpg")
        val uuid = UUID.randomUUID().toString()
        val relativeImagePath = "$IMAGES_DIR_NAME/$uuid.$extension"
        val destImage = File(filesRoot, relativeImagePath)

        try {
            val copied = copyUriToFile(sourceUri, destImage)
            ImportedImageFiles(
                relativeImagePath = relativeImagePath,
                mimeType = mimeType,
                contentHash = copied.sha256Hex,
                sizeBytes = copied.bytesCopied,
                suggestedTitle = suggestTitle(displayName),
            )
        } catch (error: Exception) {
            runCatching { if (destImage.exists()) destImage.delete() }
            throw error
        }
    }

    suspend fun importAudio(sourceUri: Uri): ImportedAudioFiles = withContext(Dispatchers.IO) {
        ensureDirectories()
        val displayName = queryDisplayName(sourceUri)
        val mimeType = resolveMimeType(sourceUri, displayName, fallback = "audio/mpeg")
        val extension = resolveExtension(displayName, mimeType, fallback = "mp3")
        val uuid = UUID.randomUUID().toString()
        val relativeAudioPath = "$AUDIO_DIR_NAME/$uuid.$extension"
        val destAudio = File(filesRoot, relativeAudioPath)

        try {
            val copied = copyUriToFile(sourceUri, destAudio)
            val durationMs = extractAudioDurationMs(destAudio)
            ImportedAudioFiles(
                relativeAudioPath = relativeAudioPath,
                mimeType = mimeType,
                contentHash = copied.sha256Hex,
                durationMs = durationMs,
                sizeBytes = copied.bytesCopied,
                suggestedTitle = suggestTitle(displayName),
            )
        } catch (error: Exception) {
            runCatching { if (destAudio.exists()) destAudio.delete() }
            throw error
        }
    }

    private fun extractAudioDurationMs(audioFile: File): Long {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(audioFile.absolutePath)
            retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L) ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun importAvatar(sourceUri: Uri): String = withContext(Dispatchers.IO) {
        ensureDirectories()
        val displayName = queryDisplayName(sourceUri)
        val mimeType = resolveMimeType(sourceUri, displayName, fallback = "image/jpeg")
        val extension = resolveExtension(displayName, mimeType, fallback = "jpg")
        val uuid = UUID.randomUUID().toString()
        val relativeAvatarPath = "$AVATARS_DIR_NAME/$uuid.$extension"
        val destAvatar = File(filesRoot, relativeAvatarPath)
        try {
            copyUriToFile(sourceUri, destAvatar)
            relativeAvatarPath
        } catch (error: Exception) {
            runCatching { if (destAvatar.exists()) destAvatar.delete() }
            throw error
        }
    }

    suspend fun importBanner(sourceUri: Uri): String = withContext(Dispatchers.IO) {
        ensureDirectories()
        val displayName = queryDisplayName(sourceUri)
        val mimeType = resolveMimeType(sourceUri, displayName, fallback = "image/jpeg")
        val extension = resolveExtension(displayName, mimeType, fallback = "jpg")
        val uuid = UUID.randomUUID().toString()
        val relativeBannerPath = "$BANNERS_DIR_NAME/$uuid.$extension"
        val destBanner = File(filesRoot, relativeBannerPath)
        try {
            copyUriToFile(sourceUri, destBanner)
            relativeBannerPath
        } catch (error: Exception) {
            runCatching { if (destBanner.exists()) destBanner.delete() }
            throw error
        }
    }

    suspend fun exportRelativeFileToUri(
        relativePath: String?,
        destinationUri: Uri,
    ): Long = withContext(Dispatchers.IO) {
        val sourceFile = resolveRelativePath(relativePath)
            ?: throw IOException("Media file path is invalid.")
        if (!sourceFile.exists() || !sourceFile.isFile) {
            throw IOException("Saved media file no longer exists.")
        }
        val outStream = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IOException("Unable to open destination file for writing.")
        var total = 0L
        FileInputStream(sourceFile).use { input ->
            outStream.use { output ->
                val buffer = ByteArray(DEFAULT_COPY_BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    total += read
                }
                output.flush()
            }
        }
        total
    }

    suspend fun exportMultipleRelativeFilesAsZip(
        entries: List<Pair<String, String>>,
        destinationUri: Uri,
    ): Long = withContext(Dispatchers.IO) {
        if (entries.isEmpty()) {
            throw IOException("No media files to export.")
        }
        val outStream = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IOException("Unable to open destination ZIP file for writing.")
        var total = 0L
        val usedNames = mutableSetOf<String>()
        ZipOutputStream(BufferedOutputStream(outStream)).use { zip ->
            entries.forEach { (relativePath, desiredName) ->
                val file = resolveRelativePath(relativePath) ?: return@forEach
                if (!file.exists() || !file.isFile) return@forEach
                val uniqueName = ensureUniqueZipName(desiredName, usedNames)
                zip.putNextEntry(ZipEntry(uniqueName))
                FileInputStream(file).use { input ->
                    val buffer = ByteArray(DEFAULT_COPY_BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        zip.write(buffer, 0, read)
                        total += read
                    }
                }
                zip.closeEntry()
            }
            zip.finish()
        }
        total
    }

    fun buildGalleryZipFileName(title: String): String {
        val safeBase = title
            .trim()
            .replace(Regex("""[^a-zA-Z0-9._ -]+"""), "_")
            .trim('_', ' ')
            .take(64)
            .ifBlank { "local_vault_gallery" }
        return if (safeBase.lowercase().endsWith(".zip")) safeBase else "$safeBase.zip"
    }

    private fun ensureUniqueZipName(name: String, usedNames: MutableSet<String>): String {
        if (usedNames.add(name)) return name
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var counter = 2
        while (true) {
            val candidate = if (ext.isNotEmpty()) "${base}_$counter.$ext" else "${base}_$counter"
            if (usedNames.add(candidate)) return candidate
            counter++
        }
    }

    suspend fun deleteRelativeFiles(vararg relativePaths: String?) = withContext(Dispatchers.IO) {
        relativePaths.forEach { rel ->
            val file = resolveRelativePath(rel) ?: return@forEach
            if (file.exists() && file.isFile) {
                runCatching { file.delete() }
            }
        }
    }

    suspend fun getStorageUsage(): StorageUsageStats = withContext(Dispatchers.IO) {
        ensureDirectories()
        val videoFiles = videosDir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }.orEmpty()
        val imageFiles = imagesDir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }.orEmpty()
        val audioFiles = audioDir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }.orEmpty()
        val thumbFiles = thumbsDir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }.orEmpty()
        val avatarFiles = avatarsDir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }.orEmpty()
        val bannerFiles = bannersDir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }.orEmpty()
        StorageUsageStats(
            videoBytes = videoFiles.sumOf { it.length() },
            videoCount = videoFiles.size,
            imageBytes = imageFiles.sumOf { it.length() },
            imageCount = imageFiles.size,
            audioBytes = audioFiles.sumOf { it.length() },
            audioCount = audioFiles.size,
            thumbBytes = thumbFiles.sumOf { it.length() },
            thumbCount = thumbFiles.size,
            avatarBytes = avatarFiles.sumOf { it.length() },
            avatarCount = avatarFiles.size,
            bannerBytes = bannerFiles.sumOf { it.length() },
            bannerCount = bannerFiles.size,
        )
    }

    suspend fun cleanupOrphanedFiles(referencedRelativePaths: Set<String>): OrphanCleanupResult =
        withContext(Dispatchers.IO) {
            ensureDirectories()
            val normalizedRefs = referencedRelativePaths
                .map { it.replace('\\', '/') }
                .toSet()
            var deleted = 0
            var reclaimed = 0L

            listOf(
                VIDEOS_DIR_NAME to videosDir,
                IMAGES_DIR_NAME to imagesDir,
                AUDIO_DIR_NAME to audioDir,
                THUMBS_DIR_NAME to thumbsDir,
                AVATARS_DIR_NAME to avatarsDir,
                BANNERS_DIR_NAME to bannersDir,
            ).forEach { (prefix, dir) ->
                dir.listFiles()
                    ?.filter { it.isFile && it.name != ".nomedia" }
                    ?.forEach { file ->
                        val relPath = "$prefix/${file.name}"
                        if (relPath !in normalizedRefs) {
                            val size = file.length()
                            if (runCatching { file.delete() }.getOrDefault(false)) {
                                deleted++
                                reclaimed += size
                            }
                        }
                    }
            }
            OrphanCleanupResult(deletedFiles = deleted, reclaimedBytes = reclaimed)
        }

    fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    fun resolveExportMimeType(relativePath: String?, storedMimeType: String?, isVideo: Boolean): String {
        if (!storedMimeType.isNullOrBlank()) return storedMimeType
        val ext = relativePath?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val fromExt = if (ext.isNotEmpty()) MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) else null
        return fromExt ?: if (isVideo) "video/mp4" else "image/jpeg"
    }

    fun buildExportFileName(title: String, relativePath: String?, isVideo: Boolean): String {
        val ext = relativePath
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.filter { it.isLetterOrDigit() }
            ?.takeIf { it.length in 2..5 }
            ?: if (isVideo) "mp4" else "jpg"
        val safeBase = title
            .trim()
            .replace(Regex("""[^a-zA-Z0-9._ -]+"""), "_")
            .trim('_', ' ')
            .take(64)
            .ifBlank { if (isVideo) "local_vault_video" else "local_vault_image" }
        return if (safeBase.lowercase().endsWith(".$ext")) safeBase else "$safeBase.$ext"
    }

    suspend fun computeUriSha256(sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(sourceUri)?.use { inStream ->
                val buffer = ByteArray(DEFAULT_COPY_BUFFER_BYTES)
                while (true) {
                    val read = inStream.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            } ?: return@runCatching null
            digest.digest().toHexStringLower()
        }.getOrNull()
    }

    suspend fun finalizeTrimmedVideo(tempVideoFile: File): ImportedVideoFiles = withContext(Dispatchers.IO) {
        ensureDirectories()
        val uuid = UUID.randomUUID().toString()
        val relativeVideoPath = "$VIDEOS_DIR_NAME/$uuid.mp4"
        val relativeThumbPath = "$THUMBS_DIR_NAME/$uuid.jpg"
        val destVideo = File(filesRoot, relativeVideoPath)
        val destThumb = File(filesRoot, relativeThumbPath)
        try {
            if (!tempVideoFile.renameTo(destVideo)) {
                tempVideoFile.copyTo(destVideo, overwrite = true)
                tempVideoFile.delete()
            }
            val meta = thumbnailGenerator.extractMetadataAndThumbnail(destVideo, destThumb)
            val hash = computeFileSha256(destVideo).orEmpty()
            ImportedVideoFiles(
                relativeVideoPath = relativeVideoPath,
                relativeThumbnailPath = if (meta.thumbnailCreated) relativeThumbPath else null,
                mimeType = "video/mp4",
                contentHash = hash,
                durationMs = meta.durationMs,
                width = meta.width,
                height = meta.height,
                sizeBytes = destVideo.length(),
                suggestedTitle = null,
            )
        } catch (error: Exception) {
            runCatching { if (destVideo.exists()) destVideo.delete() }
            runCatching { if (destThumb.exists()) destThumb.delete() }
            throw error
        }
    }

    suspend fun captureThumbnailAtTimestamp(
        relativeVideoPath: String?,
        timestampMs: Long,
    ): String = withContext(Dispatchers.IO) {
        ensureDirectories()
        val videoFile = resolveRelativePath(relativeVideoPath)
            ?: throw IOException("Video file path is invalid.")
        if (!videoFile.exists() || !videoFile.isFile) {
            throw IOException("Saved video file no longer exists.")
        }
        val uuid = UUID.randomUUID().toString()
        val relativeThumbPath = "$THUMBS_DIR_NAME/$uuid.jpg"
        val destThumb = File(filesRoot, relativeThumbPath)
        val ok = thumbnailGenerator.extractFrameAtTimestamp(videoFile, destThumb, timestampMs)
        if (!ok) {
            runCatching { if (destThumb.exists()) destThumb.delete() }
            throw IOException("Unable to extract video frame at this timestamp.")
        }
        relativeThumbPath
    }

    /**
     * Regenerates the default thumbnail (min(1s, duration/4)) for a stored video,
     * overwriting its existing vault_thumbs/<uuid>.jpg (or creating one if missing).
     */
    suspend fun resetVideoThumbnailToDefault(
        relativeVideoPath: String?,
        existingThumbnailPath: String?,
    ): String = withContext(Dispatchers.IO) {
        ensureDirectories()
        val videoFile = resolveRelativePath(relativeVideoPath)
            ?: throw IOException("Video file path is invalid.")
        if (!videoFile.exists() || !videoFile.isFile) {
            throw IOException("Saved video file no longer exists.")
        }
        val relativeThumbPath = existingThumbnailPath
            ?.takeIf { it.isNotBlank() && resolveRelativePath(it) != null }
            ?: "$THUMBS_DIR_NAME/${UUID.randomUUID()}.jpg"
        val destThumb = resolveRelativePath(relativeThumbPath)
            ?: throw IOException("Thumbnail path is invalid.")
        val previousMtime = if (destThumb.exists()) destThumb.lastModified() else 0L
        val meta = thumbnailGenerator.extractMetadataAndThumbnail(videoFile, destThumb)
        if (!meta.thumbnailCreated) {
            throw IOException("Unable to regenerate default video thumbnail.")
        }
        val bumpedMtime = maxOf(System.currentTimeMillis(), previousMtime + 1L)
        runCatching { destThumb.setLastModified(bumpedMtime) }
        relativeThumbPath
    }

    private fun computeFileSha256(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { inStream ->
            val buffer = ByteArray(DEFAULT_COPY_BUFFER_BYTES)
            while (true) {
                val read = inStream.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().toHexStringLower()
    }.getOrNull()

    private fun copyUriToFile(sourceUri: Uri, destFile: File): CopiedStreamInfo {
        var bytesCopied = 0L
        val digest = MessageDigest.getInstance("SHA-256")
        val input = context.contentResolver.openInputStream(sourceUri)
            ?: throw IOException("Unable to open selected media stream.")
        input.use { inStream ->
            FileOutputStream(destFile).use { outStream ->
                val buffer = ByteArray(DEFAULT_COPY_BUFFER_BYTES)
                while (true) {
                    val read = inStream.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                    outStream.write(buffer, 0, read)
                    bytesCopied += read
                }
                outStream.flush()
                outStream.fd.sync()
            }
        }
        if (bytesCopied <= 0L || !destFile.exists() || destFile.length() <= 0L) {
            throw IOException("Imported media file is empty.")
        }
        return CopiedStreamInfo(
            bytesCopied = bytesCopied,
            sha256Hex = digest.digest().toHexStringLower(),
        )
    }

    private fun ByteArray.toHexStringLower(): String {
        val chars = CharArray(size * 2)
        val hex = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }

    private fun suggestTitle(displayName: String?): String? {
        return FormatUtils.sanitizeMediaTitle(displayName).takeIf { it.isNotBlank() }
    }

    private fun resolveMimeType(uri: Uri, displayName: String?, fallback: String): String {
        val fromResolver = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!fromResolver.isNullOrBlank() && fromResolver != "application/octet-stream") {
            return fromResolver
        }
        val ext = displayName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        if (ext.isNotEmpty()) {
            val fromExt = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (!fromExt.isNullOrBlank()) return fromExt
        }
        return fallback
    }

    private fun resolveExtension(displayName: String?, mimeType: String, fallback: String): String {
        val fromName = displayName
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.filter { it.isLetterOrDigit() }
            ?.takeIf { it.length in 2..5 }
        if (fromName != null) return fromName

        val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?.lowercase()
            ?.filter { it.isLetterOrDigit() }
            ?.takeIf { it.length in 2..5 }
        return fromMime ?: fallback
    }

    companion object {
        const val VIDEOS_DIR_NAME = "vault_videos"
        const val IMAGES_DIR_NAME = "vault_images"
        const val AUDIO_DIR_NAME = "vault_audio"
        const val THUMBS_DIR_NAME = "vault_thumbs"
        const val AVATARS_DIR_NAME = "vault_avatars"
        const val BANNERS_DIR_NAME = "vault_banners"
        const val TEMP_BACKUP_DIR_NAME = "temp_backup"
        private const val DEFAULT_COPY_BUFFER_BYTES = 64 * 1024
    }
}
