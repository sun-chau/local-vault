package com.localvault.app.ui.screens.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.media.MediaMetadataRetriever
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.localvault.app.R
import com.localvault.app.data.local.db.PlaybackMode
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.components.FeedVideoController
import com.localvault.app.ui.components.HairlineVideoProgressBar
import com.localvault.app.ui.components.PlaybackSpeedOptions
import com.localvault.app.ui.components.VideoGestureOverlay
import com.localvault.app.ui.components.formatSpeedLabel
import com.localvault.app.ui.theme.VaultPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(UnstableApi::class)
@Composable
fun FullscreenPlayerScreen(
    postId: Long,
    startPositionMs: Long,
    initialSpeed: Float,
    initialMuted: Boolean,
    repository: VaultRepository,
    sharedVideoController: FeedVideoController,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    val playbackState by sharedVideoController.state.collectAsState()
    var title by remember { mutableStateOf("") }
    var controlsVisible by remember { mutableStateOf(true) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var targetOrientation by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(postId) {
        val post = repository.getPostById(postId)
        title = post?.title.orEmpty()
        val file = repository.resolveMediaFile(post?.localVideoPath)
        if (file != null && file.exists()) {
            targetOrientation = detectVideoOrientation(file)
            // Seamless handoff: reuse the live playing ExoPlayer if already active on this post!
            if (sharedVideoController.state.value.activePostId != postId || sharedVideoController.player == null) {
                sharedVideoController.setSpeed(initialSpeed)
                if (sharedVideoController.state.value.isMuted != initialMuted) {
                    sharedVideoController.toggleMute()
                }
                sharedVideoController.playPost(
                    postId = postId,
                    videoFile = file,
                    fallbackDurationMs = post?.videoDurationMs ?: 0L,
                    startPositionMs = startPositionMs.takeIf { it > 0L } ?: (post?.lastPlaybackPositionMs ?: 0L),
                    autoPlay = true,
                )
            }
        }
    }

    LaunchedEffect(activity, targetOrientation) {
        val orientation = targetOrientation ?: return@LaunchedEffect
        activity?.requestedOrientation = orientation
    }

    // Listen for natural video size changes to stay orientation-aware
    DisposableEffect(sharedVideoController.player) {
        val p = sharedVideoController.player
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    @Suppress("DEPRECATION")
                    val rotation = videoSize.unappliedRotationDegrees
                    val (w, h) = if (rotation == 90 || rotation == 270) {
                        videoSize.height to videoSize.width
                    } else {
                        videoSize.width to videoSize.height
                    }
                    val desired = if (h > w) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                    if (targetOrientation != desired) {
                        targetOrientation = desired
                    }
                }
            }
        }
        p?.addListener(listener)
        onDispose { p?.removeListener(listener) }
    }

    // Hide system bars while in fullscreen and restore UNSPECIFIED orientation on exit
    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Note: Do NOT stop playback on NavBackStackEntry ON_STOP (which fires during navigation & exit transitions).
    // Real app backgrounding is handled by ProcessLifecycleOwner in LocalVaultApp.kt.

    // Auto-hide controls after 2.5 seconds of active playback
    LaunchedEffect(controlsVisible, playbackState.isPlaying, speedMenuExpanded, isScrubbing) {
        if (controlsVisible && playbackState.isPlaying && !speedMenuExpanded && !isScrubbing) {
            delay(2_500L)
            controlsVisible = false
        }
    }

    val activePlayer = sharedVideoController.player
    val safeDuration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = (playbackState.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (activePlayer != null) {
            var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

            // Bind TextureView surface cleanly once ready (avoiding forced view.player = null resets)
            LaunchedEffect(activePlayer, playerViewRef) {
                val view = playerViewRef ?: return@LaunchedEffect
                if (view.player !== activePlayer) {
                    view.player = activePlayer
                }
                val tv = view.videoSurfaceView as? TextureView
                if (tv != null && tv.isAvailable) {
                    activePlayer.setVideoTextureView(tv)
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.vault_player_view, null, false) as PlayerView).apply {
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        this.player = activePlayer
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
                    val exitingPlayer = view.player as? ExoPlayer
                    val tv = view.videoSurfaceView as? TextureView
                    if (tv != null && exitingPlayer != null && sharedVideoController.player === exitingPlayer) {
                        runCatching { exitingPlayer.clearVideoTextureView(tv) }
                    }
                    view.player = null
                },
            )
        }

        // Fluid YouTube-style gesture overlay
        VideoGestureOverlay(
            positionMs = playbackState.positionMs,
            durationMs = safeDuration,
            currentSpeed = playbackState.playbackSpeed,
            enabled = activePlayer != null,
            onSingleTap = { controlsVisible = !controlsVisible },
            onSeekLive = { target -> sharedVideoController.seekTo(target) },
            onSeekFinished = { target ->
                sharedVideoController.seekTo(target)
                sharedVideoController.persistCurrent(completed = false)
            },
            onTempSpeedChange = { speed -> sharedVideoController.setTemporarySpeed(speed) },
            onScrubbingChanged = { scrubbing -> isScrubbing = scrubbing },
        )

        AnimatedVisibility(
            visible = controlsVisible && !isScrubbing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.22f))
                    .safeDrawingPadding(),
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent),
                            ),
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onExit,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Exit fullscreen",
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Center Play/Pause
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.58f))
                        .clickable { sharedVideoController.togglePlayPause() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp),
                    )
                }

                // Bottom controls with strict 48.dp touch targets and 8.dp spacing
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f)),
                            ),
                        )
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${FormatUtils.formatDuration(playbackState.positionMs)} / ${FormatUtils.formatDuration(safeDuration)}",
                        style = MaterialTheme.typography.labelLarge.copy(color = Color.White),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val loopActive = playbackState.playbackMode == PlaybackMode.LOOP
                        IconButton(
                            onClick = { sharedVideoController.toggleLoopMode() },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RepeatOne,
                                contentDescription = if (loopActive) "Loop on" else "Loop off",
                                tint = if (loopActive) VaultPrimary else Color.White,
                            )
                        }

                        IconButton(
                            onClick = { sharedVideoController.toggleMute() },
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
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = speedMenuExpanded,
                                onDismissRequest = { speedMenuExpanded = false },
                            ) {
                                PlaybackSpeedOptions.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(formatSpeedLabel(option)) },
                                        onClick = {
                                            sharedVideoController.setSpeed(option)
                                            speedMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = onExit,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = "Exit fullscreen",
                                tint = Color.White,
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
            durationMs = safeDuration,
            showThumb = controlsVisible,
            onSeekLive = { target -> sharedVideoController.seekTo(target) },
            onSeekFinished = { target ->
                sharedVideoController.seekTo(target)
                sharedVideoController.persistCurrent(completed = false)
                controlsVisible = true
            },
            onScrubbingChanged = { scrubbing -> isScrubbing = scrubbing },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding(),
        )
    }
}

private suspend fun detectVideoOrientation(videoFile: File): Int? = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(videoFile.absolutePath)
        val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull() ?: 0
        val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull() ?: 0
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            ?.toIntOrNull() ?: 0
        if (rawWidth <= 0 || rawHeight <= 0) return@withContext null

        val (width, height) = if (rotation == 90 || rotation == 270) {
            rawHeight to rawWidth
        } else {
            rawWidth to rawHeight
        }
        if (height > width) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}
