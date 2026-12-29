package com.localvault.app.ui.components

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.localvault.app.ui.theme.VaultSurfaceHighest
import com.localvault.app.ui.theme.VaultTextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

fun isGifMedia(file: File?, mimeType: String?): Boolean {
    if (mimeType.equals("image/gif", ignoreCase = true)) return true
    return file?.extension.equals("gif", ignoreCase = true)
}

/**
 * 100% offline image & animated GIF renderer using Android's native ImageDecoder (API 28+)
 * and downsampled BitmapFactory fallback — zero third-party network dependencies.
 */
@Composable
fun VaultMediaImage(
    file: File?,
    mimeType: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    showGifBadge: Boolean = false,
) {
    val isGif = remember(file?.absolutePath, mimeType) { isGifMedia(file, mimeType) }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (file == null || !file.exists()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(VaultSurfaceHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BrokenImage,
                    contentDescription = contentDescription,
                    tint = VaultTextMuted,
                    modifier = Modifier.size(34.dp),
                )
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            (isGif || mimeType.equals("image/webp", ignoreCase = true))
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    ImageView(ctx).apply {
                        scaleType = when (contentScale) {
                            ContentScale.Crop -> ImageView.ScaleType.CENTER_CROP
                            else -> ImageView.ScaleType.FIT_CENTER
                        }
                        adjustViewBounds = true
                    }
                },
                update = { view ->
                    val tag = "${file.absolutePath}:${file.lastModified()}"
                    if (view.tag != tag) {
                        view.tag = tag
                        runCatching {
                            val source = ImageDecoder.createSource(file)
                            val drawable = ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                                val maxDim = max(info.size.width, info.size.height)
                                if (maxDim > 1440) {
                                    val ratio = 1440f / maxDim.toFloat()
                                    decoder.setTargetSize(
                                        (info.size.width * ratio).toInt().coerceAtLeast(1),
                                        (info.size.height * ratio).toInt().coerceAtLeast(1),
                                    )
                                }
                            }
                            view.setImageDrawable(drawable)
                            if (drawable is AnimatedImageDrawable) {
                                drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                                drawable.start()
                            }
                        }
                    }
                },
                onRelease = { view ->
                    (view.drawable as? AnimatedImageDrawable)?.stop()
                    view.setImageDrawable(null)
                },
            )
        } else {
            val cacheKey = remember(file.absolutePath, file.lastModified()) {
                "full:${file.absolutePath}:${file.lastModified()}"
            }
            var bitmap by remember(cacheKey) {
                mutableStateOf<ImageBitmap?>(LocalThumbnailCache.get(cacheKey))
            }
            LaunchedEffect(cacheKey) {
                if (bitmap == null) {
                    val decoded = withContext(Dispatchers.IO) {
                        decodeDownsampledBitmap(file, maxDimensionPx = 1440)?.asImageBitmap()
                    }
                    if (decoded != null) {
                        LocalThumbnailCache.put(cacheKey, decoded)
                        bitmap = decoded
                    }
                }
            }
            val current = bitmap
            if (current != null) {
                Image(
                    bitmap = current,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(VaultSurfaceHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = contentDescription,
                        tint = VaultTextMuted,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }

        if (showGifBadge && isGif) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            ) {
                Text(
                    text = "GIF",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/**
 * Pinch-to-zoom & double-tap zoom container for Post Detail images / GIFs.
 */
@Composable
fun ZoomableMediaImage(
    file: File?,
    mimeType: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    onZoomChanged: ((Boolean) -> Unit)? = null,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale) {
        onZoomChanged?.invoke(scale > 1.05f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = nextScale
                    offset = if (nextScale > 1.05f) {
                        Offset(
                            x = (offset.x + pan.x).coerceIn(-600f * (nextScale - 1f), 600f * (nextScale - 1f)),
                            y = (offset.y + pan.y).coerceIn(-600f * (nextScale - 1f), 600f * (nextScale - 1f)),
                        )
                    } else {
                        Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        VaultMediaImage(
            file = file,
            mimeType = mimeType,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            showGifBadge = true,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )
    }
}

private fun decodeDownsampledBitmap(file: File, maxDimensionPx: Int): android.graphics.Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sampleSize = 1
        val maxDim = max(bounds.outWidth, bounds.outHeight)
        while (maxDim / sampleSize > maxDimensionPx) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()
}
