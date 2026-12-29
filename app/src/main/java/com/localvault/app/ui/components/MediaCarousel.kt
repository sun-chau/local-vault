package com.localvault.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.ui.theme.VaultPrimary
import java.io.File

/**
 * Reddit-style horizontal media carousel with top-right "1 / N" counter badge and bottom dots.
 * Supports smooth pinch-to-zoom on the active page when [enableZoom] is true (automatically
 * locking horizontal paging while zoomed in so dragging pans the zoomed image instead).
 */
@Composable
fun MediaCarousel(
    mediaItems: List<PostMediaEntity>,
    title: String,
    resolveFile: (String?) -> File?,
    pagerState: PagerState,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    enableZoom: Boolean = false,
) {
    if (mediaItems.isEmpty()) return

    var isCurrentPageZoomed by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        isCurrentPageZoomed = false
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = !enableZoom || !isCurrentPageZoomed,
        ) { page ->
            val media = mediaItems[page]
            val file = remember(media.relativePath) { resolveFile(media.relativePath) }

            if (enableZoom) {
                ZoomableCarouselPage(
                    file = file,
                    mimeType = media.mimeType,
                    contentDescription = "$title (${page + 1}/${mediaItems.size})",
                    onZoomChanged = { zoomed ->
                        if (page == pagerState.currentPage) {
                            isCurrentPageZoomed = zoomed
                        }
                    },
                )
            } else {
                VaultMediaImage(
                    file = file,
                    mimeType = media.mimeType,
                    contentDescription = "$title (${page + 1}/${mediaItems.size})",
                    contentScale = contentScale,
                    showGifBadge = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (mediaItems.size > 1) {
            // Top-right 1 / N counter badge
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            ) {
                Text(
                    text = "${pagerState.currentPage + 1} / ${mediaItems.size}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }

            // Bottom pagination dots (cap visible window cleanly for huge galleries)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.48f))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val maxDots = 9
                val total = mediaItems.size
                val start = if (total <= maxDots) 0 else (pagerState.currentPage - maxDots / 2).coerceIn(0, total - maxDots)
                val end = minOf(total, start + maxDots)
                for (index in start until end) {
                    val active = index == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .size(if (active) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (active) VaultPrimary else Color.White.copy(alpha = 0.55f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomableCarouselPage(
    file: File?,
    mimeType: String?,
    contentDescription: String?,
    onZoomChanged: (Boolean) -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale) {
        onZoomChanged(scale > 1.05f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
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
            // Only consume drag/pinch when multi-finger pinching OR already zoomed in,
            // so single-finger horizontal swipes pass straight through to HorizontalPager!
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val zoomFactor = event.calculateZoom()
                            if (zoomFactor != 1f) {
                                val nextScale = (scale * zoomFactor).coerceIn(1f, 4f)
                                scale = nextScale
                                if (nextScale <= 1.05f) offset = Offset.Zero
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
            }
            .then(
                if (scale > 1.05f) {
                    Modifier.pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = nextScale
                            offset = if (nextScale > 1.05f) {
                                Offset(
                                    x = (offset.x + pan.x).coerceIn(-650f * (nextScale - 1f), 650f * (nextScale - 1f)),
                                    y = (offset.y + pan.y).coerceIn(-650f * (nextScale - 1f), 650f * (nextScale - 1f)),
                                )
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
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
