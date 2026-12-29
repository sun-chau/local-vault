package com.localvault.app.data.storage

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class VideoMetadataResult(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val thumbnailCreated: Boolean,
)

class ThumbnailGenerator(private val context: Context) {
    private val maxDimensionPx = 720
    private val jpegQuality = 80

    suspend fun extractMetadataAndThumbnail(
        videoFile: File,
        thumbnailFile: File,
    ): VideoMetadataResult = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var videoWidth = 0
        var videoHeight = 0
        var thumbSaved = false
        try {
            retriever.setDataSource(videoFile.absolutePath)
            durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L

            val rawWidth = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
                ?.coerceAtLeast(0)
                ?: 0
            val rawHeight = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
                ?.coerceAtLeast(0)
                ?: 0
            val rotation = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull()
                ?: 0

            if (rawWidth > 0 && rawHeight > 0) {
                if (rotation == 90 || rotation == 270) {
                    videoWidth = rawHeight
                    videoHeight = rawWidth
                } else {
                    videoWidth = rawWidth
                    videoHeight = rawHeight
                }
            }

            val durationUs = durationMs * 1000L
            val targetTimeUs = if (durationUs > 0L) {
                minOf(1_000_000L, durationUs / 4L)
            } else {
                0L
            }

            val rawFrame = retriever.getFrameAtTime(
                targetTimeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)

            if (rawFrame != null) {
                if (videoWidth <= 0 || videoHeight <= 0) {
                    videoWidth = rawFrame.width
                    videoHeight = rawFrame.height
                }
                val scaled = scaleDownIfNeeded(rawFrame, maxDimensionPx)
                try {
                    thumbnailFile.parentFile?.mkdirs()
                    FileOutputStream(thumbnailFile).use { out ->
                        thumbSaved = scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
                        out.flush()
                    }
                } finally {
                    if (scaled !== rawFrame) {
                        scaled.recycle()
                    }
                    rawFrame.recycle()
                }
            }
        } catch (_: Exception) {
            if (thumbnailFile.exists()) {
                thumbnailFile.delete()
            }
            thumbSaved = false
        } finally {
            runCatching { retriever.release() }
        }

        VideoMetadataResult(
            durationMs = durationMs,
            width = videoWidth,
            height = videoHeight,
            thumbnailCreated = thumbSaved && thumbnailFile.exists() && thumbnailFile.length() > 0L,
        )
    }

    suspend fun extractFrameAtTimestamp(
        videoFile: File,
        thumbnailFile: File,
        timestampMs: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var thumbSaved = false
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val timeUs = timestampMs.coerceAtLeast(0L) * 1000L
            val rawFrame = retriever.getFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST,
            ) ?: retriever.getFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)

            if (rawFrame != null) {
                val scaled = scaleDownIfNeeded(rawFrame, maxDimensionPx)
                try {
                    thumbnailFile.parentFile?.mkdirs()
                    FileOutputStream(thumbnailFile).use { out ->
                        thumbSaved = scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
                        out.flush()
                    }
                } finally {
                    if (scaled !== rawFrame) {
                        scaled.recycle()
                    }
                    rawFrame.recycle()
                }
            }
        } catch (_: Exception) {
            if (thumbnailFile.exists()) {
                thumbnailFile.delete()
            }
            thumbSaved = false
        } finally {
            runCatching { retriever.release() }
        }
        thumbSaved && thumbnailFile.exists() && thumbnailFile.length() > 0L
    }

    private fun scaleDownIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxDim || largest <= 0) return source
        val scale = maxDim.toFloat() / largest.toFloat()
        val width = (source.width * scale).roundToInt().coerceAtLeast(1)
        val height = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }
}
