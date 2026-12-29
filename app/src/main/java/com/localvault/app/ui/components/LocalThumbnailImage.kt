package com.localvault.app.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.localvault.app.ui.theme.VaultSurfaceHighest
import com.localvault.app.ui.theme.VaultTextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

object LocalThumbnailCache {
    private const val MAX_CACHE_BYTES = 24 * 1024 * 1024
    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return (value.width * value.height * 4).coerceAtLeast(1)
        }
    }

    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }

    fun evictByPath(absolutePath: String) {
        val keysToRemove = cache.snapshot().keys.filter { it.startsWith("$absolutePath:") }
        keysToRemove.forEach { cache.remove(it) }
        _version.value = _version.value + 1L
    }

    fun clear() {
        cache.evictAll()
        _version.value = _version.value + 1L
    }
}

@Composable
fun LocalThumbnailImage(
    file: File?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val cacheVersion by LocalThumbnailCache.version.collectAsState()
    val cacheKey = remember(file?.absolutePath, file?.lastModified(), cacheVersion) {
        if (file != null && file.exists()) "${file.absolutePath}:${file.lastModified()}:$cacheVersion" else null
    }
    var bitmap by remember(cacheKey) {
        mutableStateOf(cacheKey?.let { LocalThumbnailCache.get(it) })
    }

    LaunchedEffect(cacheKey) {
        if (cacheKey != null && bitmap == null && file != null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                }.getOrNull()
            }
            if (loaded != null) {
                LocalThumbnailCache.put(cacheKey, loaded)
                bitmap = loaded
            }
        }
    }

    val currentBitmap = bitmap
    if (currentBitmap != null) {
        Image(
            bitmap = currentBitmap,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
        )
    } else {
        Box(
            modifier = modifier.background(VaultSurfaceHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.VideoFile,
                contentDescription = contentDescription,
                tint = VaultTextMuted,
                modifier = Modifier.size(36.dp),
            )
        }
    }
}
