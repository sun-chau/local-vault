package com.localvault.app.ui.components

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.webkit.MimeTypeMap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MediaSpecsInfo(
    val resolutionLabel: String?,
    val fileSizeLabel: String?,
    val durationLabel: String?,
    val mimeType: String?,
    val sha256: String?,
    val dateAdded: String,
    val itemCount: Int = 1,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaInfoBottomSheet(
    post: PostCardItem,
    mediaItems: List<PostMediaEntity>,
    resolveMediaFile: (String?) -> File?,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var specs by remember(post.id) { mutableStateOf<MediaSpecsInfo?>(null) }

    LaunchedEffect(post.id, mediaItems) {
        specs = withContext(Dispatchers.IO) {
            extractMediaSpecs(post, mediaItems, resolveMediaFile)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = VaultSurface,
        contentColor = VaultTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = VaultPrimary,
                    modifier = Modifier.size(22.dp),
                )
                Column {
                    Text(
                        text = if (post.postType == PostType.VIDEO || post.postType == PostType.IMAGE || post.postType == PostType.AUDIO) {
                            "Media Info"
                        } else {
                            "Post Info"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = when (post.postType) {
                            PostType.VIDEO -> "Offline video metadata"
                            PostType.AUDIO -> "Offline audio metadata"
                            PostType.IMAGE -> if (mediaItems.size > 1) "Gallery (${mediaItems.size} items)" else "Offline image metadata"
                            PostType.LINK -> "Saved link metadata"
                            PostType.TEXT -> "Saved text post metadata"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = VaultTextMuted,
                    )
                }
            }

            HorizontalDivider(color = VaultBorder)

            val loaded = specs
            if (loaded == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = VaultPrimary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Reading local metadata…", color = VaultTextSecondary)
                }
            } else {
                Surface(
                    color = VaultBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!loaded.resolutionLabel.isNullOrBlank()) {
                            InfoRow(
                                icon = Icons.Rounded.HighQuality,
                                label = "Resolution",
                                value = loaded.resolutionLabel,
                            )
                        }
                        if (!loaded.fileSizeLabel.isNullOrBlank()) {
                            InfoRow(
                                icon = Icons.Rounded.Storage,
                                label = if (loaded.itemCount > 1) "Total File Size" else "File Size",
                                value = loaded.fileSizeLabel,
                            )
                        }
                        if (!loaded.durationLabel.isNullOrBlank()) {
                            InfoRow(
                                icon = Icons.Rounded.Schedule,
                                label = "Duration",
                                value = loaded.durationLabel,
                            )
                        }
                        if (!loaded.mimeType.isNullOrBlank()) {
                            InfoRow(
                                icon = Icons.Rounded.Description,
                                label = "MIME Type",
                                value = loaded.mimeType,
                            )
                        }
                        InfoRow(
                            icon = Icons.Rounded.CalendarToday,
                            label = "Date Added",
                            value = loaded.dateAdded,
                        )
                        if (!loaded.sha256.isNullOrBlank()) {
                            HorizontalDivider(color = VaultBorder.copy(alpha = 0.6f))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fingerprint,
                                        contentDescription = null,
                                        tint = VaultTextMuted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "SHA-256 Fingerprint",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = VaultTextSecondary,
                                    )
                                }
                                SelectionContainer {
                                    Text(
                                        text = loaded.sha256,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            color = VaultTextPrimary,
                                        ),
                                        modifier = Modifier.padding(start = 24.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun InfoRow(
    icon: ImageVector,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = VaultTextMuted,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = VaultTextSecondary,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        SelectionContainer {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = VaultTextPrimary,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

private fun extractMediaSpecs(
    post: PostCardItem,
    mediaItems: List<PostMediaEntity>,
    resolveMediaFile: (String?) -> File?,
): MediaSpecsInfo {
    val dateFormat = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
    val dateAdded = dateFormat.format(Date(post.createdAt))

    when (post.postType) {
        PostType.VIDEO -> {
            val file = resolveMediaFile(post.localVideoPath)
            var width = post.videoWidth
            var height = post.videoHeight
            var durationMs = post.videoDurationMs
            var mime: String? = post.mimeType
            var sizeBytes = 0L

            if (file != null && file.exists()) {
                sizeBytes = file.length()
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    val metaMime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                    if (!metaMime.isNullOrBlank()) mime = metaMime
                    if (durationMs <= 0L) {
                        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L
                    }
                    if (width <= 0 || height <= 0) {
                        val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                        val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                        val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                        if (rot == 90 || rot == 270) {
                            width = rawH
                            height = rawW
                        } else {
                            width = rawW
                            height = rawH
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    runCatching { retriever.release() }
                }
                if (mime.isNullOrBlank()) {
                    mime = guessMimeFromFile(file)
                }
            }

            val sha256 = post.contentHash?.takeIf { it.isNotBlank() }
                ?: file?.takeIf { it.exists() }?.let { computeFileSha256(it) }

            return MediaSpecsInfo(
                resolutionLabel = formatResolutionLabel(width, height),
                fileSizeLabel = if (sizeBytes > 0L) FormatUtils.formatBytes(sizeBytes) else null,
                durationLabel = if (durationMs > 0L) FormatUtils.formatDuration(durationMs) else null,
                mimeType = mime,
                sha256 = sha256,
                dateAdded = dateAdded,
            )
        }

        PostType.IMAGE -> {
            val allFiles = if (mediaItems.isNotEmpty()) {
                mediaItems.mapNotNull { resolveMediaFile(it.relativePath) }.filter { it.exists() }
            } else {
                listOfNotNull(resolveMediaFile(post.localImagePath)).filter { it.exists() }
            }
            val primaryFile = allFiles.firstOrNull()
            val totalBytes = allFiles.sumOf { it.length() }
            var width = 0
            var height = 0
            if (primaryFile != null) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(primaryFile.absolutePath, opts)
                    width = opts.outWidth
                    height = opts.outHeight
                }
            }
            val mime = mediaItems.firstOrNull()?.mimeType?.takeIf { it.isNotBlank() }
                ?: post.mimeType?.takeIf { it.isNotBlank() }
                ?: primaryFile?.let { guessMimeFromFile(it) }

            val sha256 = post.contentHash?.takeIf { it.isNotBlank() }
                ?: primaryFile?.let { computeFileSha256(it) }

            val resolutionText = formatResolutionLabel(width, height)?.let {
                if (allFiles.size > 1) "$it (Image 1)" else it
            }

            return MediaSpecsInfo(
                resolutionLabel = resolutionText,
                fileSizeLabel = if (totalBytes > 0L) FormatUtils.formatBytes(totalBytes) else null,
                durationLabel = null,
                mimeType = mime,
                sha256 = sha256,
                dateAdded = dateAdded,
                itemCount = allFiles.size.coerceAtLeast(1),
            )
        }

        PostType.AUDIO -> {
            val file = resolveMediaFile(post.localVideoPath)
            val sizeBytes = file?.takeIf { it.exists() }?.length() ?: 0L
            val durationMs = post.videoDurationMs
            val mime = post.mimeType?.takeIf { it.isNotBlank() }
                ?: file?.let { guessMimeFromFile(it) }
                ?: "audio/mpeg"
            val sha256 = post.contentHash?.takeIf { it.isNotBlank() }
                ?: file?.takeIf { it.exists() }?.let { computeFileSha256(it) }
            return MediaSpecsInfo(
                resolutionLabel = null,
                fileSizeLabel = if (sizeBytes > 0L) FormatUtils.formatBytes(sizeBytes) else null,
                durationLabel = if (durationMs > 0L) FormatUtils.formatDuration(durationMs) else null,
                mimeType = mime,
                sha256 = sha256,
                dateAdded = dateAdded,
            )
        }

        PostType.LINK -> {
            return MediaSpecsInfo(
                resolutionLabel = null,
                fileSizeLabel = null,
                durationLabel = null,
                mimeType = "text/uri-list",
                sha256 = post.contentHash?.takeIf { it.isNotBlank() },
                dateAdded = dateAdded,
            )
        }

        PostType.TEXT -> {
            val bytes = post.bodyText?.toByteArray(Charsets.UTF_8)?.size?.toLong() ?: 0L
            return MediaSpecsInfo(
                resolutionLabel = null,
                fileSizeLabel = if (bytes > 0L) FormatUtils.formatBytes(bytes) else null,
                durationLabel = null,
                mimeType = "text/markdown",
                sha256 = post.contentHash?.takeIf { it.isNotBlank() },
                dateAdded = dateAdded,
            )
        }
    }
}

private fun formatResolutionLabel(width: Int, height: Int): String? {
    if (width <= 0 || height <= 0) return null
    val shortSide = minOf(width, height)
    val orientation = when {
        height > width -> "Portrait"
        width > height -> "Landscape"
        else -> "Square"
    }
    val tier = when {
        shortSide >= 2160 -> "4K"
        shortSide >= 1440 -> "1440p"
        shortSide >= 1080 -> "1080p"
        shortSide >= 720 -> "720p"
        shortSide >= 480 -> "480p"
        else -> null
    }
    val tag = when {
        tier != null && height > width -> "$tier $orientation"
        tier != null -> tier
        else -> orientation
    }
    return "$width × $height ($tag)"
}

private fun guessMimeFromFile(file: File): String? {
    val ext = file.extension.lowercase(Locale.ROOT)
    if (ext.isBlank()) return null
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
}

private fun computeFileSha256(file: File): String? = runCatching {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(16 * 1024)
    FileInputStream(file).use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) }
}.getOrNull()
