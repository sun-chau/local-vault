package com.localvault.app.ui.components

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.data.repository.VaultRepository
import kotlinx.coroutines.launch

/**
 * Unified SAF exporter supporting:
 * - Single video/image export ("Save to Device")
 * - Single page export from a multi-photo post ("Save Current Image")
 * - Full gallery archive export ("Save All as ZIP")
 */
class VaultMediaExporter(
    private val launchSinglePost: (PostCardItem) -> Unit,
    private val launchMediaItem: (title: String, media: PostMediaEntity, index: Int) -> Unit,
    private val launchGalleryZip: (title: String, mediaItems: List<PostMediaEntity>) -> Unit,
) {
    fun saveSinglePost(post: PostCardItem) = launchSinglePost(post)
    fun saveMediaItem(title: String, media: PostMediaEntity, index: Int) = launchMediaItem(title, media, index)
    fun saveGalleryZip(title: String, mediaItems: List<PostMediaEntity>) = launchGalleryZip(title, mediaItems)
}

private sealed class PendingExportRequest {
    data class SinglePost(val post: PostCardItem) : PendingExportRequest()
    data class MediaItem(val title: String, val media: PostMediaEntity, val index: Int) : PendingExportRequest()
    data class GalleryZip(val title: String, val mediaItems: List<PostMediaEntity>) : PendingExportRequest()
}

@Composable
fun rememberMediaExporter(
    repository: VaultRepository,
): VaultMediaExporter {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingRequest by remember { mutableStateOf<PendingExportRequest?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val req = pendingRequest
        pendingRequest = null
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null && req != null) {
            scope.launch {
                val exportResult = when (req) {
                    is PendingExportRequest.SinglePost -> repository.exportPostMediaToUri(req.post, uri)
                    is PendingExportRequest.MediaItem -> repository.exportMediaItemToUri(req.media, uri)
                    is PendingExportRequest.GalleryZip -> repository.exportGalleryAsZipToUri(req.title, req.mediaItems, uri)
                }
                exportResult
                    .onSuccess {
                        val msg = when (req) {
                            is PendingExportRequest.GalleryZip -> "Saved ${req.mediaItems.size} images as ZIP."
                            else -> "Saved to device."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { error ->
                        Toast.makeText(
                            context,
                            "Export failed: ${error.message ?: "Unknown error"}",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
            }
        }
    }

    fun launchSaf(request: PendingExportRequest, mimeType: String, fileName: String) {
        pendingRequest = request
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, fileName)
        }
        runCatching { launcher.launch(intent) }
            .onFailure {
                pendingRequest = null
                Toast.makeText(context, "Unable to open file picker.", Toast.LENGTH_SHORT).show()
            }
    }

    return remember(repository) {
        VaultMediaExporter(
            launchSinglePost = { post ->
                launchSaf(
                    request = PendingExportRequest.SinglePost(post),
                    mimeType = repository.resolveExportMimeType(post),
                    fileName = repository.buildExportFileName(post),
                )
            },
            launchMediaItem = { title, media, index ->
                launchSaf(
                    request = PendingExportRequest.MediaItem(title, media, index),
                    mimeType = repository.resolveMediaItemMimeType(media),
                    fileName = repository.buildMediaItemExportFileName(title, media, index),
                )
            },
            launchGalleryZip = { title, items ->
                launchSaf(
                    request = PendingExportRequest.GalleryZip(title, items),
                    mimeType = "application/zip",
                    fileName = repository.buildGalleryZipFileName(title),
                )
            },
        )
    }
}
