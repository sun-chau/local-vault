package com.localvault.app.data.repository

import android.content.Context
import android.net.Uri
import com.localvault.app.data.local.db.LocalVaultDatabase
import com.localvault.app.data.storage.MediaStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSummary(
    val mediaFileCount: Int,
    val totalBytes: Long,
)

class BackupRepository(
    private val context: Context,
    private val mediaStorage: MediaStorageManager,
    private val getDatabase: () -> LocalVaultDatabase,
    private val closeDatabase: () -> Unit,
    private val reloadDatabase: () -> Unit,
) {
    suspend fun exportVaultToZip(destinationUri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        mediaStorage.ensureDirectories()
        val db = getDatabase()
        checkpointDatabase(db)

        val dbFile = context.getDatabasePath(LocalVaultDatabase.DATABASE_NAME)
        if (!dbFile.exists() || dbFile.length() == 0L) {
            throw IOException("Database file not found for backup.")
        }

        val videoFiles = mediaStorage.videosDir.listFiles()
            ?.filter { it.isFile && it.name != ".nomedia" }
            .orEmpty()
        val imageFiles = mediaStorage.imagesDir.listFiles()
            ?.filter { it.isFile && it.name != ".nomedia" }
            .orEmpty()
        val thumbFiles = mediaStorage.thumbsDir.listFiles()
            ?.filter { it.isFile && it.name != ".nomedia" }
            .orEmpty()
        val avatarFiles = mediaStorage.avatarsDir.listFiles()
            ?.filter { it.isFile && it.name != ".nomedia" }
            .orEmpty()

        val manifestJson = JSONObject().apply {
            put("app", "LocalVault")
            put("schemaVersion", 7)
            put("createdAt", System.currentTimeMillis())
            put("videoCount", videoFiles.size)
            put("imageCount", imageFiles.size)
            put("thumbCount", thumbFiles.size)
            put("avatarCount", avatarFiles.size)
        }.toString()

        var totalBytes = 0L
        val outStream = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IOException("Unable to open destination backup file.")

        ZipOutputStream(BufferedOutputStream(outStream)).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            val manifestBytes = manifestJson.toByteArray(Charsets.UTF_8)
            zip.write(manifestBytes)
            zip.closeEntry()
            totalBytes += manifestBytes.size

            totalBytes += writeFileToZip(zip, dbFile, DB_ENTRY)

            videoFiles.forEach { file ->
                totalBytes += writeFileToZip(zip, file, "${MediaStorageManager.VIDEOS_DIR_NAME}/${file.name}")
            }
            imageFiles.forEach { file ->
                totalBytes += writeFileToZip(zip, file, "${MediaStorageManager.IMAGES_DIR_NAME}/${file.name}")
            }
            thumbFiles.forEach { file ->
                totalBytes += writeFileToZip(zip, file, "${MediaStorageManager.THUMBS_DIR_NAME}/${file.name}")
            }
            avatarFiles.forEach { file ->
                totalBytes += writeFileToZip(zip, file, "${MediaStorageManager.AVATARS_DIR_NAME}/${file.name}")
            }
            zip.finish()
        }

        BackupSummary(
            mediaFileCount = videoFiles.size + imageFiles.size + thumbFiles.size + avatarFiles.size,
            totalBytes = totalBytes,
        )
    }

    suspend fun restoreVaultFromZip(sourceUri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val stagingRoot = File(mediaStorage.tempBackupDir, "restore_${System.currentTimeMillis()}")
        val stagedVideos = File(stagingRoot, MediaStorageManager.VIDEOS_DIR_NAME)
        val stagedImages = File(stagingRoot, MediaStorageManager.IMAGES_DIR_NAME)
        val stagedThumbs = File(stagingRoot, MediaStorageManager.THUMBS_DIR_NAME)
        val stagedAvatars = File(stagingRoot, MediaStorageManager.AVATARS_DIR_NAME)
        val stagedDb = File(stagingRoot, DB_ENTRY)

        try {
            if (stagingRoot.exists()) stagingRoot.deleteRecursively()
            stagedVideos.mkdirs()
            stagedImages.mkdirs()
            stagedThumbs.mkdirs()
            stagedAvatars.mkdirs()

            val inStream = context.contentResolver.openInputStream(sourceUri)
                ?: throw IOException("Unable to open selected backup archive.")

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
                            normalizedName.startsWith("${MediaStorageManager.THUMBS_DIR_NAME}/") ||
                            normalizedName.startsWith("${MediaStorageManager.AVATARS_DIR_NAME}/") -> mediaCount++
                    }
                }
            }

            if (!hasDbEntry || !stagedDb.exists()) {
                throw IOException("Invalid backup: missing $DB_ENTRY.")
            }
            if (!hasValidSqliteHeader(stagedDb)) {
                throw IOException("Invalid backup: database file is corrupted or not SQLite.")
            }

            closeDatabase()

            val dbFile = context.getDatabasePath(LocalVaultDatabase.DATABASE_NAME)
            dbFile.parentFile?.mkdirs()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            File(dbFile.path + "-journal").delete()

            stagedDb.copyTo(dbFile, overwrite = true)
            replaceDirectoryContents(stagedVideos, mediaStorage.videosDir)
            replaceDirectoryContents(stagedImages, mediaStorage.imagesDir)
            replaceDirectoryContents(stagedThumbs, mediaStorage.thumbsDir)
            replaceDirectoryContents(stagedAvatars, mediaStorage.avatarsDir)
            mediaStorage.ensureDirectories()
            reloadDatabase()

            BackupSummary(
                mediaFileCount = mediaCount,
                totalBytes = totalBytes,
            )
        } finally {
            runCatching { stagingRoot.deleteRecursively() }
            runCatching {
                if (mediaStorage.tempBackupDir.exists() && mediaStorage.tempBackupDir.list().isNullOrEmpty()) {
                    mediaStorage.tempBackupDir.delete()
                }
            }
        }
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
            (name.startsWith("${MediaStorageManager.THUMBS_DIR_NAME}/") && leaf.isNotBlank() && !leaf.contains('/')) ||
            (name.startsWith("${MediaStorageManager.AVATARS_DIR_NAME}/") && leaf.isNotBlank() && !leaf.contains('/'))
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

    companion object {
        private const val MANIFEST_ENTRY = "manifest.json"
        private const val DB_ENTRY = LocalVaultDatabase.DATABASE_NAME
        private const val BUFFER_SIZE = 64 * 1024
        private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    }
}
