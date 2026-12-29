package com.localvault.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultSurfaceVariant
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import java.io.File

/**
 * Sleek inline Audio Player Card powered by the shared [FeedVideoController] ExoPlayer:
 * Play/Pause, HairlineVideoProgressBar seek, duration readout, and 1x–2x speed selector.
 */
@Composable
fun InlineAudioPlayerCard(
    postId: Long,
    audioFile: File?,
    durationMs: Long,
    resumePositionMs: Long,
    mimeType: String?,
    controller: FeedVideoController,
    playbackState: FeedPlaybackState,
    modifier: Modifier = Modifier,
) {
    val isActive = playbackState.activePostId == postId
    val isPlaying = isActive && playbackState.isPlaying
    val effectiveDuration = if (isActive) {
        playbackState.durationMs.coerceAtLeast(durationMs).coerceAtLeast(1L)
    } else {
        durationMs.coerceAtLeast(1L)
    }
    val currentPosition = if (isActive) playbackState.positionMs else resumePositionMs.coerceAtMost(effectiveDuration)
    val progress = (currentPosition.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
    var speedExpanded by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }

    Surface(
        color = VaultSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isActive) VaultPrimary.copy(alpha = 0.5f) else VaultBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (isPlaying) VaultPrimary else VaultPrimary.copy(alpha = 0.16f))
                        .clickable(enabled = audioFile != null && audioFile.exists()) {
                            if (audioFile != null) {
                                if (isActive && controller.player != null) {
                                    controller.togglePlayPause()
                                } else {
                                    controller.playPost(
                                        postId = postId,
                                        videoFile = audioFile,
                                        fallbackDurationMs = durationMs,
                                        startPositionMs = resumePositionMs,
                                        autoPlay = true,
                                    )
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause audio" else "Play audio",
                        tint = if (isPlaying) VaultSurface else VaultPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AudioFile,
                            contentDescription = null,
                            tint = VaultPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isPlaying) "Playing" else mimeType?.substringAfter('/')?.uppercase() ?: "AUDIO",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = VaultTextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${FormatUtils.formatDuration(currentPosition)} / ${FormatUtils.formatDuration(effectiveDuration)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) VaultTextSecondary else VaultTextMuted,
                    )
                }

                Box {
                    Surface(
                        color = VaultSurfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { speedExpanded = true },
                    ) {
                        Text(
                            text = formatSpeedLabel(playbackState.playbackSpeed),
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = VaultTextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = speedExpanded,
                        onDismissRequest = { speedExpanded = false },
                    ) {
                        PlaybackSpeedOptions.forEach { speed ->
                            DropdownMenuItem(
                                text = { Text(formatSpeedLabel(speed)) },
                                onClick = {
                                    controller.setSpeed(speed)
                                    speedExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            HairlineVideoProgressBar(
                progress = progress,
                isScrubbing = isScrubbing,
                durationMs = effectiveDuration,
                showThumb = true,
                onSeekLive = { target ->
                    if (isActive) {
                        controller.seekTo(target)
                    } else if (audioFile != null) {
                        controller.playPost(postId, audioFile, durationMs, startPositionMs = target, autoPlay = false)
                    }
                },
                onSeekFinished = { target ->
                    if (isActive) {
                        controller.seekTo(target)
                        controller.persistCurrent(completed = false)
                    } else if (audioFile != null) {
                        controller.playPost(postId, audioFile, durationMs, startPositionMs = target, autoPlay = true)
                    }
                },
                onScrubbingChanged = { scrubbing -> isScrubbing = scrubbing },
            )
        }
    }
}
