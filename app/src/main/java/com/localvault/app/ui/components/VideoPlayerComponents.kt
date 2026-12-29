package com.localvault.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.LayoutInflater
import android.view.TextureView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.localvault.app.R
import com.localvault.app.data.local.db.PlaybackMode
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.theme.VaultPrimary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.ref.WeakReference

/**
 * Tracks the currently active inline [FeedVideoController] across screens so starting a new
 * video, switching tabs, or backgrounding immediately stops and releases audio while preserving
 * seamless Feed <-> PostDetail <-> Back handoff when using the shared controller.
 */
object ActivePlaybackRegistry {
    private var currentRef: WeakReference<FeedVideoController>? = null

    fun setActive(controller: FeedVideoController) {
        val existing = currentRef?.get()
        if (existing != null && existing !== controller) {
            existing.stopAndRelease()
        }
        currentRef = WeakReference(controller)
    }

    fun clearIfMatches(controller: FeedVideoController) {
        if (currentRef?.get() === controller) {
            currentRef = null
        }
    }

    fun stopAll() {
        val existing = currentRef?.get()
        currentRef = null
        existing?.stopAndRelease()
    }
}

val PlaybackSpeedOptions = listOf(1f, 1.25f, 1.5f, 2f)

fun formatSpeedLabel(speed: Float): String {
    return when (speed) {
        1f -> "1x"
        1.25f -> "1.25x"
        1.5f -> "1.5x"
        2f -> "2x"
        else -> "${speed}x"
    }
}

data class FeedPlaybackState(
    val activePostId: Long? = null,
    val isPlaying: Boolean = false,
    val isMuted: Boolean = false,
    val playbackSpeed: Float = 1f,
    val playbackMode: PlaybackMode = PlaybackMode.OFF,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isBuffering: Boolean = false,
    val hasError: Boolean = false,
)

class FeedVideoController(
    context: Context,
    private val scope: CoroutineScope,
    private val onPersistProgress: ((postId: Long, positionMs: Long, durationMs: Long, completed: Boolean) -> Unit)? = null,
) {
    private val appContext = context.applicationContext
    private var exoPlayer: ExoPlayer? = null
    private var progressJob: Job? = null
    private var lastPersistedAtMs: Long = 0L

    private val _state = MutableStateFlow(FeedPlaybackState())
    val state: StateFlow<FeedPlaybackState> = _state.asStateFlow()

    val player: ExoPlayer? get() = exoPlayer

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying)
            if (isPlaying) {
                startProgressPolling()
            } else {
                stopProgressPolling()
                persistCurrent(completed = false)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val p = exoPlayer
            val dur = p?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
            _state.value = _state.value.copy(
                isBuffering = playbackState == Player.STATE_BUFFERING,
                durationMs = dur,
            )
            if (playbackState == Player.STATE_ENDED) {
                persistCurrent(completed = true)
                p?.seekTo(0L)
                p?.pause()
                _state.value = _state.value.copy(positionMs = 0L, isPlaying = false)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(hasError = true, isPlaying = false, isBuffering = false)
        }
    }

    private fun ensurePlayer(): ExoPlayer {
        val existing = exoPlayer
        if (existing != null) return existing
        return ExoPlayer.Builder(appContext).build().also { p ->
            p.addListener(playerListener)
            p.volume = if (_state.value.isMuted) 0f else 1f
            p.setPlaybackSpeed(_state.value.playbackSpeed)
            p.repeatMode = if (_state.value.playbackMode == PlaybackMode.LOOP) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
            exoPlayer = p
        }
    }

    fun playPost(
        postId: Long,
        videoFile: File,
        fallbackDurationMs: Long,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
    ) {
        if (!videoFile.exists()) {
            _state.value = _state.value.copy(activePostId = postId, hasError = true, isPlaying = false)
            return
        }
        val current = _state.value
        if (current.activePostId == postId && exoPlayer != null && !current.hasError) {
            if (startPositionMs > 0L && kotlin.math.abs(current.positionMs - startPositionMs) > 1_000L) {
                seekTo(startPositionMs)
            }
            if (autoPlay && !current.isPlaying) {
                exoPlayer?.play()
            } else if (!autoPlay) {
                togglePlayPause()
            }
            return
        }

        // Persist previous video's position before switching
        persistCurrent(completed = false)

        val p = ensurePlayer()
        ActivePlaybackRegistry.setActive(this)
        p.stop()
        p.clearMediaItems()
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(videoFile)))
        p.volume = if (current.isMuted) 0f else 1f
        p.setPlaybackSpeed(current.playbackSpeed)
        p.repeatMode = if (current.playbackMode == PlaybackMode.LOOP) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
        val safeStart = startPositionMs.coerceAtLeast(0L)
        if (safeStart > 0L) {
            p.seekTo(safeStart)
        }
        p.prepare()
        p.playWhenReady = autoPlay
        lastPersistedAtMs = System.currentTimeMillis()
        _state.value = current.copy(
            activePostId = postId,
            positionMs = safeStart,
            durationMs = fallbackDurationMs,
            isBuffering = true,
            hasError = false,
        )
    }

    fun togglePlayPause() {
        val p = exoPlayer ?: return
        if (p.isPlaying) {
            p.pause()
        } else {
            p.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val p = exoPlayer ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        p.seekTo(clamped)
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun toggleMute() {
        val nextMuted = !_state.value.isMuted
        exoPlayer?.volume = if (nextMuted) 0f else 1f
        _state.value = _state.value.copy(isMuted = nextMuted)
    }

    fun setSpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed)
        _state.value = _state.value.copy(playbackSpeed = speed)
    }

    /** Temporarily applies playback speed (e.g. hold-to-2x) without overwriting the saved preference. */
    fun setTemporarySpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed)
    }

    fun toggleLoopMode() {
        val nextMode = if (_state.value.playbackMode == PlaybackMode.LOOP) {
            PlaybackMode.OFF
        } else {
            PlaybackMode.LOOP
        }
        exoPlayer?.repeatMode = if (nextMode == PlaybackMode.LOOP) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
        _state.value = _state.value.copy(playbackMode = nextMode)
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        exoPlayer?.repeatMode = if (mode == PlaybackMode.LOOP) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
        _state.value = _state.value.copy(playbackMode = mode)
    }

    fun persistCurrent(completed: Boolean) {
        val current = _state.value
        val postId = current.activePostId ?: return
        val pos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: current.positionMs
        val dur = exoPlayer?.duration?.takeIf { it > 0L } ?: current.durationMs
        if (dur > 0L || completed || pos > 0L) {
            onPersistProgress?.invoke(postId, pos, dur, completed)
            lastPersistedAtMs = System.currentTimeMillis()
        }
    }

    fun stopAndRelease() {
        persistCurrent(completed = false)
        stopProgressPolling()
        ActivePlaybackRegistry.clearIfMatches(this)
        exoPlayer?.pause()
        exoPlayer?.removeListener(playerListener)
        exoPlayer?.release()
        exoPlayer = null
        _state.value = _state.value.copy(
            activePostId = null,
            isPlaying = false,
            positionMs = 0L,
            durationMs = 0L,
            isBuffering = false,
            hasError = false,
        )
    }

    private fun startProgressPolling() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val p = exoPlayer
                if (p != null) {
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    val dur = p.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.value = _state.value.copy(
                        positionMs = pos,
                        durationMs = dur,
                    )
                    val now = System.currentTimeMillis()
                    if (now - lastPersistedAtMs >= 3_000L) {
                        persistCurrent(completed = false)
                    }
                }
                delay(200L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }
}

@OptIn(UnstableApi::class)
@Composable
fun InlineVideoPlayerBox(
    postId: Long,
    thumbnailFile: File?,
    videoFile: File?,
    durationMs: Long,
    controller: FeedVideoController,
    playbackState: FeedPlaybackState,
    onOpenFullscreen: (positionMs: Long, speed: Float, muted: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    resumePositionMs: Long = 0L,
    showLoopToggle: Boolean = false,
    videoWidth: Int = 0,
    videoHeight: Int = 0,
    useDynamicAspect: Boolean = false,
) {
    val isActive = playbackState.activePostId == postId
    var controlsVisible by remember(isActive) { mutableStateOf(true) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }

    // Dynamically match video aspect ratio (clamped 3:4 portrait to 16:9 landscape),
    // falling back to thumbnail dimensions for pre-v4 videos when metadata is missing.
    var fallbackAspectRatio by remember(thumbnailFile?.absolutePath, videoWidth, videoHeight) {
        mutableFloatStateOf(
            if (videoWidth > 0 && videoHeight > 0) {
                (videoWidth.toFloat() / videoHeight.toFloat()).coerceIn(0.75f, 1.77f)
            } else {
                16f / 9f
            },
        )
    }

    LaunchedEffect(useDynamicAspect, videoWidth, videoHeight, thumbnailFile?.absolutePath) {
        if (useDynamicAspect && (videoWidth <= 0 || videoHeight <= 0) && thumbnailFile != null && thumbnailFile.exists()) {
            val ratio = withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(thumbnailFile.absolutePath, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        (opts.outWidth.toFloat() / opts.outHeight.toFloat()).coerceIn(0.75f, 1.77f)
                    } else {
                        null
                    }
                }.getOrNull()
            }
            if (ratio != null) {
                fallbackAspectRatio = ratio
            }
        }
    }

    val effectiveAspectRatio = if (useDynamicAspect) fallbackAspectRatio else 16f / 9f

    // Auto-hide overlay buttons after 2.5 seconds of active playback
    LaunchedEffect(controlsVisible, playbackState.isPlaying, isActive, speedMenuExpanded, isScrubbing) {
        if (isActive && controlsVisible && playbackState.isPlaying && !speedMenuExpanded && !isScrubbing) {
            delay(2_500L)
            controlsVisible = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(effectiveAspectRatio)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (!isActive || controller.player == null) {
            LocalThumbnailImage(
                file = thumbnailFile,
                contentDescription = "Video thumbnail",
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        if (videoFile != null) {
                            controller.playPost(postId, videoFile, durationMs, startPositionMs = resumePositionMs)
                        }
                    },
                contentScale = ContentScale.Crop,
            )

            // Center Play button (56.dp >= 48.dp)
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .clickable {
                        if (videoFile != null) {
                            controller.playPost(postId, videoFile, durationMs, startPositionMs = resumePositionMs)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play video",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }

            // Duration badge (and hairline resume bar if partially watched)
            if (durationMs > 0L) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = if (resumePositionMs > 1_000L) {
                            "${FormatUtils.formatDuration(resumePositionMs)} / ${FormatUtils.formatDuration(durationMs)}"
                        } else {
                            FormatUtils.formatDuration(durationMs)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                if (resumePositionMs > 0L) {
                    HairlineVideoProgressBar(
                        progress = (resumePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                        isScrubbing = false,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        } else {
            val activePlayer = controller.player
            val effectiveDuration = playbackState.durationMs.coerceAtLeast(durationMs).coerceAtLeast(1L)
            val progress = (playbackState.positionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)

            var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

            // Cleanly bind TextureView surface once its SurfaceTexture is ready so NavHost crossfades never flash black
            LaunchedEffect(activePlayer, playerViewRef) {
                val view = playerViewRef ?: return@LaunchedEffect
                if (view.player !== activePlayer) {
                    view.player = activePlayer
                }
                val tv = view.videoSurfaceView as? TextureView
                if (tv != null && tv.isAvailable && activePlayer != null) {
                    activePlayer.setVideoTextureView(tv)
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.vault_player_view, null, false) as PlayerView).apply {
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        resizeMode = if (useDynamicAspect) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        player = activePlayer
                        playerViewRef = this
                    }
                },
                update = { view ->
                    playerViewRef = view
                    if (view.player !== activePlayer) {
                        view.player = activePlayer
                    }
                },
                onRelease = { view ->
                    if (playerViewRef === view) {
                        playerViewRef = null
                    }
                    // Safely detach only this view's TextureView from its own player so a newly entered screen keeps its surface
                    val exitingPlayer = view.player as? ExoPlayer
                    val tv = view.videoSurfaceView as? TextureView
                    if (tv != null && exitingPlayer != null && controller.player === exitingPlayer) {
                        runCatching { exitingPlayer.clearVideoTextureView(tv) }
                    }
                    view.player = null
                },
            )

            // Fluid YouTube-style gesture layer (single tap, double-tap ±10s, hold 2x, live drag scrub)
            VideoGestureOverlay(
                positionMs = playbackState.positionMs,
                durationMs = effectiveDuration,
                currentSpeed = playbackState.playbackSpeed,
                enabled = !playbackState.hasError,
                onSingleTap = { controlsVisible = !controlsVisible },
                onSeekLive = { target -> controller.seekTo(target) },
                onSeekFinished = { target ->
                    controller.seekTo(target)
                    controller.persistCurrent(completed = false)
                },
                onTempSpeedChange = { speed -> controller.setTemporarySpeed(speed) },
                onScrubbingChanged = { scrubbing -> isScrubbing = scrubbing },
            )

            if (playbackState.isBuffering) {
                CircularProgressIndicator(
                    color = VaultPrimary,
                    modifier = Modifier.size(34.dp),
                    strokeWidth = 3.dp,
                )
            }

            if (playbackState.hasError) {
                Text(
                    text = "Unable to play this video file.",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            // Minimalist overlay controls with strict 48.dp x 48.dp touch targets and 8.dp spacing
            AnimatedVisibility(
                visible = controlsVisible && !playbackState.hasError && !isScrubbing,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Subtle bottom scrim for readable controls
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)),
                                ),
                            ),
                    )

                    // Center Play/Pause (56.dp >= 48.dp)
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f))
                            .clickable { controller.togglePlayPause() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }

                    // Bottom bar: timestamp + 48.dp touch-target buttons spaced 8.dp apart
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${FormatUtils.formatDuration(playbackState.positionMs)} / ${FormatUtils.formatDuration(effectiveDuration)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                            ),
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (showLoopToggle) {
                                val loopActive = playbackState.playbackMode == PlaybackMode.LOOP
                                IconButton(
                                    onClick = { controller.toggleLoopMode() },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RepeatOne,
                                        contentDescription = if (loopActive) "Loop on" else "Loop off",
                                        tint = if (loopActive) VaultPrimary else Color.White,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }

                            IconButton(
                                onClick = { controller.toggleMute() },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = if (playbackState.isMuted) {
                                        Icons.AutoMirrored.Rounded.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    },
                                    contentDescription = if (playbackState.isMuted) "Unmute" else "Mute",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .widthIn(min = 48.dp)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { speedMenuExpanded = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = formatSpeedLabel(playbackState.playbackSpeed),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = speedMenuExpanded,
                                    onDismissRequest = { speedMenuExpanded = false },
                                ) {
                                    PlaybackSpeedOptions.forEach { speed ->
                                        DropdownMenuItem(
                                            text = { Text(formatSpeedLabel(speed)) },
                                            onClick = {
                                                controller.setSpeed(speed)
                                                speedMenuExpanded = false
                                            },
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = {
                                    val pos = playbackState.positionMs
                                    val speed = playbackState.playbackSpeed
                                    val muted = playbackState.isMuted
                                    controller.persistCurrent(completed = false)
                                    onOpenFullscreen(pos, speed, muted)
                                },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Sleek interactive 3.dp hairline progress bar inside 32.dp tap+drag touch hitbox
            HairlineVideoProgressBar(
                progress = progress,
                isScrubbing = isScrubbing,
                durationMs = effectiveDuration,
                showThumb = controlsVisible,
                onSeekLive = { target -> controller.seekTo(target) },
                onSeekFinished = { target ->
                    controller.seekTo(target)
                    controller.persistCurrent(completed = false)
                    controlsVisible = true
                },
                onScrubbingChanged = { scrubbing -> isScrubbing = scrubbing },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
