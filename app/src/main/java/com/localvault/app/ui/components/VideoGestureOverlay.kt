package com.localvault.app.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.theme.VaultPrimary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * YouTube-style interactive hairline progress bar:
 * - 3.dp rounded track (expands to 5.dp while scrubbing) inside a 32.dp tall touch hitbox.
 * - Pixel-accurate, vertically-centered thumb dot with subtle outer halo ring when visible/scrubbing.
 * - Floating preview timestamp bubble (`05:12 / 10:00`) clamped above the thumb during drag.
 * - Supports direct tap-to-seek and throttled (~45ms) drag-to-seek with haptic feedback.
 */
@Composable
fun HairlineVideoProgressBar(
    progress: Float,
    isScrubbing: Boolean,
    modifier: Modifier = Modifier,
    durationMs: Long = 0L,
    showThumb: Boolean = false,
    onSeekLive: ((Long) -> Unit)? = null,
    onSeekFinished: ((Long) -> Unit)? = null,
    onScrubbingChanged: ((Boolean) -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    var localDragging by remember { mutableStateOf(false) }
    var localFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    var barWidthPx by remember { mutableFloatStateOf(1f) }
    var bubbleWidthPx by remember { mutableFloatStateOf(0f) }
    var lastSeekUptimeMs by remember { mutableLongStateOf(0L) }

    val latestDuration by rememberUpdatedState(durationMs)
    val latestOnSeekLive by rememberUpdatedState(onSeekLive)
    val latestOnSeekFinished by rememberUpdatedState(onSeekFinished)
    val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)

    val activeScrub = isScrubbing || localDragging
    val barHeight by animateDpAsState(
        targetValue = if (activeScrub) 5.dp else 3.dp,
        label = "hairlineHeight",
    )
    val thumbSize by animateDpAsState(
        targetValue = if (activeScrub) 14.dp else 10.dp,
        label = "hairlineThumbSize",
    )

    val activeFraction = if (localDragging) localFraction else progress.coerceIn(0f, 1f)
    val interactive = durationMs > 0L && (onSeekLive != null || onSeekFinished != null)
    val previewMs = (activeFraction * durationMs.coerceAtLeast(1L)).toLong()
    val thumbVisible = showThumb || activeScrub

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (interactive) {
                    Modifier
                        .height(32.dp)
                        .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val dur = latestDuration
                                if (dur > 0L) {
                                    val fraction = (offset.x / barWidthPx).coerceIn(0f, 1f)
                                    val target = (fraction * dur).toLong()
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    latestOnSeekFinished?.invoke(target)
                                        ?: latestOnSeekLive?.invoke(target)
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    val dur = latestDuration
                                    if (dur > 0L) {
                                        localDragging = true
                                        localFraction = (offset.x / barWidthPx).coerceIn(0f, 1f)
                                        lastSeekUptimeMs = SystemClock.uptimeMillis()
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnScrubbingChanged?.invoke(true)
                                        latestOnSeekLive?.invoke((localFraction * dur).toLong())
                                    }
                                },
                                onDragEnd = {
                                    if (localDragging) {
                                        val dur = latestDuration
                                        val target = (localFraction * dur).toLong()
                                        localDragging = false
                                        latestOnSeekFinished?.invoke(target)
                                        latestOnScrubbingChanged?.invoke(false)
                                    }
                                },
                                onDragCancel = {
                                    if (localDragging) {
                                        localDragging = false
                                        latestOnScrubbingChanged?.invoke(false)
                                    }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    val dur = latestDuration
                                    if (localDragging && dur > 0L) {
                                        change.consume()
                                        localFraction = (localFraction + dragAmount / barWidthPx).coerceIn(0f, 1f)
                                        val now = SystemClock.uptimeMillis()
                                        if (now - lastSeekUptimeMs >= 45L) {
                                            lastSeekUptimeMs = now
                                            latestOnSeekLive?.invoke((localFraction * dur).toLong())
                                        }
                                    }
                                },
                            )
                        }
                } else {
                    Modifier.height(barHeight)
                },
            ),
        contentAlignment = Alignment.BottomStart,
    ) {
        // Floating preview timestamp bubble directly above thumb while dragging the bar
        if (interactive && localDragging && durationMs > 0L) {
            val bubbleGapPx = with(density) { 26.dp.toPx() }
            val desiredCenterX = activeFraction * barWidthPx
            val maxLeft = (barWidthPx - bubbleWidthPx - with(density) { 6.dp.toPx() }).coerceAtLeast(0f)
            val bubbleX = (desiredCenterX - bubbleWidthPx / 2f).coerceIn(with(density) { 6.dp.toPx() }, maxLeft)
            Surface(
                color = Color.Black.copy(alpha = 0.86f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .onSizeChanged { bubbleWidthPx = it.width.toFloat() }
                    .offset { IntOffset(bubbleX.roundToInt(), -bubbleGapPx.roundToInt()) },
            ) {
                Text(
                    text = "${FormatUtils.formatDuration(previewMs)} / ${FormatUtils.formatDuration(durationMs)}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }

        // Track + vertically-centered thumb inside a shared height container
        val rowHeight = if (thumbVisible) 18.dp else barHeight
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight),
            contentAlignment = Alignment.CenterStart,
        ) {
            // Background track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.28f)),
            ) {
                // Active played fill
                Box(
                    modifier = Modifier
                        .fillMaxWidth(activeFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(VaultPrimary),
                )
            }

            // Vertically centered thumb dot with halo ring positioned accurately in px
            if (thumbVisible) {
                val thumbPx = with(density) { thumbSize.toPx() }
                val haloSize = thumbSize + if (activeScrub) 8.dp else 4.dp
                val haloPx = with(density) { haloSize.toPx() }
                val centerX = (barWidthPx * activeFraction).coerceIn(thumbPx / 2f, (barWidthPx - thumbPx / 2f).coerceAtLeast(thumbPx / 2f))
                val haloOffsetX = (centerX - haloPx / 2f).roundToInt()

                Box(
                    modifier = Modifier
                        .offset { IntOffset(haloOffsetX, 0) }
                        .size(haloSize)
                        .background(VaultPrimary.copy(alpha = if (activeScrub) 0.32f else 0.16f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(thumbSize)
                            .background(VaultPrimary, CircleShape),
                    )
                }
            }
        }
    }
}

/**
 * Fluid YouTube-style gesture overlay supporting:
 * - Single tap: toggle controls
 * - Double-tap left/right: seek -10s / +10s with visual feedback pill
 * - Press-and-hold: temporary 2x playback speed (restores previous speed on release)
 * - Horizontal finger drag: live seek throttled ~50ms with floating timestamp badge (05:12 / 10:00)
 */
@Composable
fun VideoGestureOverlay(
    positionMs: Long,
    durationMs: Long,
    currentSpeed: Float,
    enabled: Boolean,
    onSingleTap: () -> Unit,
    onSeekLive: (Long) -> Unit,
    onSeekFinished: (Long) -> Unit,
    onTempSpeedChange: (Float) -> Unit,
    onScrubbingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestPositionMs by rememberUpdatedState(positionMs)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestSpeed by rememberUpdatedState(currentSpeed)
    val latestOnSingleTap by rememberUpdatedState(onSingleTap)
    val latestOnSeekLive by rememberUpdatedState(onSeekLive)
    val latestOnSeekFinished by rememberUpdatedState(onSeekFinished)
    val latestOnTempSpeedChange by rememberUpdatedState(onTempSpeedChange)
    val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)

    var widthPx by remember { mutableFloatStateOf(1f) }
    var isHolding2x by remember { mutableStateOf(false) }
    var savedSpeedBeforeHold by remember { mutableFloatStateOf(1f) }

    var doubleTapFeedback by remember { mutableStateOf<Int?>(null) } // -10 or +10
    var feedbackKey by remember { mutableLongStateOf(0L) }

    var isDragging by remember { mutableStateOf(false) }
    var dragStartPosMs by remember { mutableLongStateOf(0L) }
    var dragAccumulatedPx by remember { mutableFloatStateOf(0f) }
    var dragPreviewMs by remember { mutableLongStateOf(0L) }
    var lastLiveSeekElapsed by remember { mutableLongStateOf(0L) }

    LaunchedEffect(feedbackKey) {
        if (doubleTapFeedback != null) {
            delay(650L)
            doubleTapFeedback = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .then(
                if (!enabled) {
                    Modifier
                } else {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { latestOnSingleTap() },
                                onDoubleTap = { offset ->
                                    val dur = latestDurationMs.coerceAtLeast(0L)
                                    val delta = if (offset.x < widthPx / 2f) -10_000L else 10_000L
                                    val target = (latestPositionMs + delta)
                                        .coerceAtLeast(0L)
                                        .let { if (dur > 0L) it.coerceAtMost(dur) else it }
                                    latestOnSeekFinished(target)
                                    doubleTapFeedback = if (delta < 0L) -10 else 10
                                    feedbackKey = SystemClock.uptimeMillis()
                                },
                                onLongPress = {
                                    if (!isDragging) {
                                        savedSpeedBeforeHold = latestSpeed
                                        isHolding2x = true
                                        latestOnTempSpeedChange(2f)
                                    }
                                },
                                onPress = {
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        if (isHolding2x) {
                                            isHolding2x = false
                                            latestOnTempSpeedChange(savedSpeedBeforeHold)
                                        }
                                    }
                                },
                            )
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    val dur = latestDurationMs
                                    if (dur > 0L && !isHolding2x) {
                                        isDragging = true
                                        dragStartPosMs = latestPositionMs
                                        dragAccumulatedPx = 0f
                                        dragPreviewMs = latestPositionMs
                                        lastLiveSeekElapsed = 0L
                                        latestOnScrubbingChanged(true)
                                    }
                                },
                                onDragEnd = {
                                    if (isDragging) {
                                        isDragging = false
                                        latestOnSeekFinished(dragPreviewMs)
                                        latestOnScrubbingChanged(false)
                                    }
                                },
                                onDragCancel = {
                                    if (isDragging) {
                                        isDragging = false
                                        latestOnScrubbingChanged(false)
                                    }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    val dur = latestDurationMs
                                    if (isDragging && dur > 0L) {
                                        change.consume()
                                        dragAccumulatedPx += dragAmount
                                        // Full width drag scrubs up to min(90s, duration) smoothly
                                        val scrubRangeMs = minOf(dur.toFloat(), 90_000f)
                                        val deltaMs = ((dragAccumulatedPx / widthPx) * scrubRangeMs).toLong()
                                        val target = (dragStartPosMs + deltaMs).coerceIn(0L, dur)
                                        dragPreviewMs = target
                                        val now = SystemClock.uptimeMillis()
                                        if (now - lastLiveSeekElapsed >= 50L) {
                                            lastLiveSeekElapsed = now
                                            latestOnSeekLive(target)
                                        }
                                    }
                                },
                            )
                        }
                },
            ),
    ) {
        // Top "2x Speed" pill during press-and-hold
        AnimatedVisibility(
            visible = isHolding2x,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp),
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(999.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = VaultPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "2x Speed",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        }

        // Centered floating live scrub timestamp badge (05:12 / 10:00)
        AnimatedVisibility(
            visible = isDragging,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.80f),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = "${FormatUtils.formatDuration(dragPreviewMs)} / ${FormatUtils.formatDuration(durationMs.coerceAtLeast(1L))}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        // Double-tap -10s / +10s feedback pills
        AnimatedVisibility(
            visible = doubleTapFeedback == -10,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 22.dp),
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(999.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.FastRewind, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("-10s", style = MaterialTheme.typography.labelLarge.copy(color = Color.White))
                }
            }
        }

        AnimatedVisibility(
            visible = doubleTapFeedback == 10,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 22.dp),
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(999.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("+10s", style = MaterialTheme.typography.labelLarge.copy(color = Color.White))
                    Icon(Icons.Rounded.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
