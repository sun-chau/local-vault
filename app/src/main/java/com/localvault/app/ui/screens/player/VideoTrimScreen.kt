package com.localvault.app.ui.screens.player

import android.net.Uri
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private enum class TrimResolution(val label: String, val targetHeightPx: Int?) {
    ORIGINAL("Original", null),
    HD_720("720p", 720),
    SD_480("480p", 480),
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoTrimScreen(
    postId: Long,
    repository: VaultRepository,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var sourceFile by remember { mutableStateOf<File?>(null) }
    var sourceSizeBytes by remember { mutableLongStateOf(0L) }
    var sourceHeightPx by remember { mutableIntStateOf(0) }
    var selectedResolution by remember { mutableStateOf(TrimResolution.ORIGINAL) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var startMs by remember { mutableLongStateOf(0L) }
    var endMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var isReady by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var isTransforming by remember { mutableStateOf(false) }
    var transformProgress by remember { mutableFloatStateOf(0f) }
    var transformModeLabel by remember { mutableStateOf("") }
    var activeTransformer by remember { mutableStateOf<Transformer?>(null) }
    var activeTempFile by remember { mutableStateOf<File?>(null) }
    var progressTick by remember { mutableIntStateOf(0) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    LaunchedEffect(postId) {
        val post = repository.getPostById(postId)
        val file = repository.resolveMediaFile(post?.localVideoPath)
        if (post == null || file == null || !file.exists()) {
            loadError = "Video file not found."
            return@LaunchedEffect
        }
        sourceFile = file
        sourceSizeBytes = file.length().coerceAtLeast(0L)
        sourceHeightPx = minOf(post.videoWidth, post.videoHeight).takeIf { it > 0 } ?: 0
        val fallbackDur = post.videoDurationMs.coerceAtLeast(0L)
        if (fallbackDur > 0L) {
            durationMs = fallbackDur
            endMs = fallbackDur
        }
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        player.prepare()
    }

    DisposableEffect(player, lifecycleOwner) {
        val playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val actual = player.duration.takeIf { it > 0L } ?: durationMs
                    if (actual > 0L && !isReady) {
                        durationMs = actual
                        endMs = actual
                        isReady = true
                    }
                }
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player.pause()
            }
        }
        player.addListener(playerListener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            player.removeListener(playerListener)
            player.release()
            runCatching { activeTransformer?.cancel() }
            runCatching { activeTempFile?.delete() }
        }
    }

    // Keep preview looping cleanly inside [startMs, endMs]
    LaunchedEffect(player, isPlaying, startMs, endMs) {
        while (true) {
            val pos = player.currentPosition.coerceAtLeast(0L)
            positionMs = pos
            if (isPlaying && endMs > startMs && pos >= endMs) {
                player.seekTo(startMs)
            }
            delay(80L)
        }
    }

    // Poll Media3 Transformer progress
    LaunchedEffect(isTransforming, progressTick) {
        if (!isTransforming) return@LaunchedEffect
        val holder = ProgressHolder()
        while (isTransforming) {
            val t = activeTransformer ?: break
            val state = t.getProgress(holder)
            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                transformProgress = (holder.progress / 100f).coerceIn(0f, 1f)
            }
            delay(150L)
        }
    }

    val startTrim: (replaceExisting: Boolean) -> Unit = { replaceExisting ->
        val input = sourceFile
        if (input != null && !isTransforming && endMs - startMs >= 500L) {
            player.pause()
            val tempOut = File(context.cacheDir, "trim_${System.currentTimeMillis()}.mp4")
            activeTempFile = tempOut
            isTransforming = true
            transformProgress = 0f
            transformModeLabel = if (replaceExisting) "Processing & replacing video…" else "Creating processed copy…"

            val clippedItem = MediaItem.Builder()
                .setUri(Uri.fromFile(input))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs)
                        .build(),
                )
                .build()
            val targetHeight = selectedResolution.targetHeightPx
            val effects = if (targetHeight != null) {
                Effects(
                    emptyList(),
                    listOf(Presentation.createForHeight(targetHeight)),
                )
            } else {
                Effects.EMPTY
            }
            val editedMediaItem = EditedMediaItem.Builder(clippedItem)
                .setEffects(effects)
                .build()

            val transformer = Transformer.Builder(context)
                .addListener(
                    object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            scope.launch {
                                runCatching {
                                    if (replaceExisting) {
                                        repository.replaceTrimmedVideo(postId, tempOut)
                                    } else {
                                        repository.saveTrimmedVideoAsNewPost(postId, tempOut)
                                    }
                                }.onSuccess {
                                    Toast.makeText(
                                        context,
                                        if (replaceExisting) "Video trimmed & replaced." else "Saved trimmed video as new post.",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    isTransforming = false
                                    activeTransformer = null
                                    activeTempFile = null
                                    onDone()
                                }.onFailure { err ->
                                    runCatching { tempOut.delete() }
                                    isTransforming = false
                                    activeTransformer = null
                                    activeTempFile = null
                                    Toast.makeText(
                                        context,
                                        "Failed to save trimmed video: ${err.message}",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            runCatching { tempOut.delete() }
                            isTransforming = false
                            activeTransformer = null
                            activeTempFile = null
                            Toast.makeText(
                                context,
                                "Trim failed: ${exportException.message ?: "Unsupported codec"}",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                )
                .build()

            activeTransformer = transformer
            progressTick++
            transformer.start(editedMediaItem, tempOut.absolutePath)
        }
    }

    val safeTotalMs = durationMs.coerceAtLeast(1L)
    val selectedDurationMs = (endMs - startMs).coerceAtLeast(0L)
    val isTrimmed = startMs > 0L || endMs < durationMs
    val isRescaled = selectedResolution != TrimResolution.ORIGINAL
    val canTrim = isReady && !isTransforming && selectedDurationMs >= 500L && (isTrimmed || isRescaled)

    val estimatedOutputBytes = remember(sourceSizeBytes, selectedDurationMs, safeTotalMs, selectedResolution, sourceHeightPx) {
        if (sourceSizeBytes <= 0L) {
            0L
        } else {
            val timeRatio = (selectedDurationMs.toDouble() / safeTotalMs.toDouble()).coerceIn(0.0, 1.0)
            val targetH = selectedResolution.targetHeightPx
            val resRatio = when {
                targetH == null -> 1.0
                sourceHeightPx > targetH -> {
                    val scale = targetH.toDouble() / sourceHeightPx.toDouble()
                    (scale * scale).coerceIn(0.22, 0.92)
                }
                targetH == 720 -> 0.65
                targetH == 480 -> 0.40
                else -> 1.0
            }
            (sourceSizeBytes * timeRatio * resRatio).toLong().coerceAtLeast(1L)
        }
    }

    Scaffold(
        containerColor = VaultBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = VaultBackground,
                    titleContentColor = VaultTextPrimary,
                ),
                navigationIcon = {
                    IconButton(
                        enabled = !isTransforming,
                        onClick = onBack,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Trim Video", style = MaterialTheme.typography.titleLarge) },
            )
        },
    ) { innerPadding ->
        if (loadError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(loadError.orEmpty(), color = VaultTextSecondary)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Video preview area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Trim controls card
            Surface(
                color = VaultSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, VaultBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                enabled = isReady && !isTransforming,
                                onClick = {
                                    if (player.isPlaying) {
                                        player.pause()
                                    } else {
                                        if (player.currentPosition < startMs || player.currentPosition >= endMs) {
                                            player.seekTo(startMs)
                                        }
                                        player.play()
                                    }
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play preview",
                                    tint = VaultPrimary,
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = FormatUtils.formatDuration(positionMs),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = VaultTextPrimary,
                            )
                        }

                        Text(
                            text = "${FormatUtils.formatDuration(startMs)} → ${FormatUtils.formatDuration(endMs)}  •  ${FormatUtils.formatDuration(selectedDurationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = VaultPrimary,
                        )
                    }

                    RangeSlider(
                        value = startMs.toFloat().coerceIn(0f, safeTotalMs.toFloat())..
                            endMs.toFloat().coerceIn(0f, safeTotalMs.toFloat()),
                        onValueChange = { range ->
                            val newStart = range.start.toLong().coerceIn(0L, durationMs)
                            val newEnd = range.endInclusive.toLong().coerceIn(newStart, durationMs)
                            val movedStart = newStart != startMs
                            startMs = newStart
                            endMs = newEnd
                            if (movedStart) {
                                player.seekTo(newStart)
                            } else {
                                player.seekTo((newEnd - 250L).coerceAtLeast(newStart))
                            }
                        },
                        valueRange = 0f..safeTotalMs.toFloat(),
                        enabled = isReady && !isTransforming,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "00:00",
                            style = MaterialTheme.typography.labelSmall,
                            color = VaultTextSecondary,
                        )
                        Text(
                            text = "Offline trim • Media3 Transformer",
                            style = MaterialTheme.typography.labelSmall,
                            color = VaultTextSecondary,
                        )
                        Text(
                            text = FormatUtils.formatDuration(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = VaultTextSecondary,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrimResolution.entries.forEach { option ->
                                val selected = selectedResolution == option
                                FilterChip(
                                    selected = selected,
                                    enabled = isReady && !isTransforming,
                                    onClick = { selectedResolution = option },
                                    label = { Text(option.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = VaultPrimary.copy(alpha = 0.24f),
                                        selectedLabelColor = VaultPrimary,
                                    ),
                                )
                            }
                        }
                        if (estimatedOutputBytes > 0L) {
                            Text(
                                text = "Est. ~${FormatUtils.formatBytes(estimatedOutputBytes)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isRescaled || isTrimmed) VaultPrimary else VaultTextSecondary,
                            )
                        }
                    }
                    if (sourceSizeBytes > 0L && (isRescaled || isTrimmed)) {
                        Text(
                            text = "Original size: ${FormatUtils.formatBytes(sourceSizeBytes)} (estimate varies by codec/bitrate)",
                            style = MaterialTheme.typography.labelSmall,
                            color = VaultTextSecondary,
                        )
                    }
                }
            }

            if (isTransforming) {
                Surface(
                    color = VaultSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, VaultPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(transformModeLabel, style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = "${(transformProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = VaultPrimary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { transformProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = VaultPrimary,
                        )
                        TextButton(
                            onClick = {
                                runCatching { activeTransformer?.cancel() }
                                runCatching { activeTempFile?.delete() }
                                activeTransformer = null
                                activeTempFile = null
                                isTransforming = false
                                Toast.makeText(context, "Trim cancelled.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        enabled = canTrim,
                        onClick = { startTrim(false) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Icon(Icons.Rounded.SaveAs, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save New")
                    }
                    Button(
                        enabled = canTrim,
                        onClick = { startTrim(true) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Replace")
                    }
                }
            }
        }
    }
}
