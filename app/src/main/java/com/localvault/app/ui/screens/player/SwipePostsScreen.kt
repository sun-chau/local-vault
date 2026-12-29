package com.localvault.app.ui.screens.player

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.localvault.app.data.local.db.PlaybackMode
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.local.db.SortOrder
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.data.storage.UrlMetadataParser
import com.localvault.app.ui.components.ActivePlaybackRegistry
import com.localvault.app.ui.components.CommunityPill
import com.localvault.app.ui.components.EmptyVaultState
import com.localvault.app.ui.components.FlairChip
import com.localvault.app.ui.components.HairlineVideoProgressBar
import com.localvault.app.ui.components.LocalThumbnailImage
import com.localvault.app.ui.components.MarkdownText
import com.localvault.app.ui.components.MarkdownTitleText
import com.localvault.app.ui.components.MediaCarousel
import com.localvault.app.ui.components.PlaybackSpeedOptions
import com.localvault.app.ui.components.VaultMediaExporter
import com.localvault.app.ui.components.VideoGestureOverlay
import com.localvault.app.ui.components.ZoomableMediaImage
import com.localvault.app.ui.components.formatSpeedLabel
import com.localvault.app.ui.theme.VaultAmber
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultSurfaceVariant
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class SwipeTypeFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    PHOTOS("Photos"),
    LINKS_TEXT("Links/Text"),
}

/**
 * Universal vertical swipe feed across ALL post types (Videos, Single/Multi Photos, Links, Text),
 * respecting active community/flair/search/sort filters with quick type filter chips at the top.
 */
@OptIn(UnstableApi::class)
@Composable
fun SwipePostsScreen(
    communityId: Long?,
    flairId: Long?,
    searchQuery: String,
    sortOrder: SortOrder,
    repository: VaultRepository,
    mediaExporter: VaultMediaExporter,
    onBack: () -> Unit,
    onOpenPost: (Long) -> Unit,
    onOpenFullscreen: (postId: Long, positionMs: Long, speed: Float, muted: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val allMatchingPosts by repository.observeFeed(
        searchQuery = searchQuery,
        communityId = communityId,
        flairId = flairId,
        onlyBookmarked = false,
        onlyUnwatched = false,
        sortOrder = sortOrder,
    ).collectAsState(initial = emptyList())

    val mediaMap by repository.observeAllPostMediaMap().collectAsState(initial = emptyMap())
    var typeFilter by remember { mutableStateOf(SwipeTypeFilter.ALL) }

    val posts = remember(allMatchingPosts, typeFilter) {
        when (typeFilter) {
            SwipeTypeFilter.ALL -> allMatchingPosts
            SwipeTypeFilter.VIDEOS -> allMatchingPosts.filter { it.postType == PostType.VIDEO }
            SwipeTypeFilter.PHOTOS -> allMatchingPosts.filter { it.postType == PostType.IMAGE }
            SwipeTypeFilter.LINKS_TEXT -> allMatchingPosts.filter {
                it.postType == PostType.LINK || it.postType == PostType.TEXT
            }
        }
    }

    var isMuted by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var playbackMode by remember { mutableStateOf(PlaybackMode.LOOP) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var autoAdvanceToken by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        ActivePlaybackRegistry.stopAll()
    }

    val player = remember {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 1f
            setPlaybackSpeed(1f)
        }
    }

    val pagerState = rememberPagerState(pageCount = { posts.size })
    val settledIndex = if (posts.isNotEmpty()) pagerState.settledPage.coerceIn(0, posts.lastIndex) else 0
    val activePost = posts.getOrNull(settledIndex)

    LaunchedEffect(playbackMode) {
        player.repeatMode = if (playbackMode == PlaybackMode.LOOP) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
    }

    LaunchedEffect(autoAdvanceToken) {
        if (autoAdvanceToken > 0L && playbackMode == PlaybackMode.AUTO_NEXT && settledIndex < posts.lastIndex) {
            pagerState.animateScrollToPage(settledIndex + 1)
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val d = player.duration
                if (d > 0L) durationMs = d
                if (playbackState == Player.STATE_ENDED) {
                    val finishedPost = activePost
                    if (finishedPost != null) {
                        scope.launch {
                            repository.savePlaybackProgress(finishedPost.id, 0L, d.coerceAtLeast(finishedPost.videoDurationMs), completed = true)
                        }
                    }
                    if (playbackMode == PlaybackMode.AUTO_NEXT) {
                        autoAdvanceToken++
                    }
                }
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player.pause()
            }
        }
        player.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, activePost?.id) {
        var lastSave = 0L
        while (isActive) {
            val pos = player.currentPosition.coerceAtLeast(0L)
            positionMs = pos
            val dur = player.duration.takeIf { it > 0L } ?: durationMs
            if (dur > 0L) durationMs = dur
            val now = System.currentTimeMillis()
            val cur = activePost
            if (cur != null && cur.postType == PostType.VIDEO && isPlaying && now - lastSave >= 3_000L) {
                lastSave = now
                repository.savePlaybackProgress(cur.id, pos, dur, completed = false)
            }
            delay(200L)
        }
    }

    // Scroll back to top and stop video whenever quick type filter changes
    LaunchedEffect(typeFilter) {
        player.stop()
        player.clearMediaItems()
        positionMs = 0L
        durationMs = 0L
        isPlaying = false
        if (posts.isNotEmpty()) {
            pagerState.scrollToPage(0)
        }
    }

    // Load video when settled on a VIDEO post; stop/clear player on any other post type!
    LaunchedEffect(activePost?.id, activePost?.postType) {
        player.stop()
        player.clearMediaItems()
        positionMs = 0L
        durationMs = 0L
        isPlaying = false

        if (activePost?.postType == PostType.VIDEO) {
            durationMs = activePost.videoDurationMs
            val file = repository.resolveMediaFile(activePost.localVideoPath)
            if (file != null && file.exists()) {
                player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                player.volume = if (isMuted) 0f else 1f
                player.setPlaybackSpeed(playbackSpeed)
                player.repeatMode = if (playbackMode == PlaybackMode.LOOP) {
                    Player.REPEAT_MODE_ONE
                } else {
                    Player.REPEAT_MODE_OFF
                }
                if (activePost.lastPlaybackPositionMs > 0L) {
                    player.seekTo(activePost.lastPlaybackPositionMs)
                }
                player.prepare()
                player.playWhenReady = true
            }
        }
    }

    // Immediately pause audio the instant user begins dragging vertically
    LaunchedEffect(pagerState.currentPage, settledIndex) {
        if (pagerState.currentPage != settledIndex) {
            player.pause()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VaultBackground),
    ) {
        if (posts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 110.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyVaultState(
                    icon = Icons.Rounded.DynamicFeed,
                    title = "No matching posts",
                    subtitle = "Try switching the filter chip above or saving more posts to your vault.",
                )
            }
        } else {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 0,
            ) { page ->
                val post = posts[page]
                val isCurrentPage = page == settledIndex
                val postMedia = remember(post.id, mediaMap) { repository.effectiveMediaList(post, mediaMap) }
                val carouselState = rememberPagerState(pageCount = { postMedia.size.coerceAtLeast(1) })
                var exportMenuExpanded by remember { mutableStateOf(false) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (post.postType == PostType.VIDEO || post.postType == PostType.IMAGE) Color.Black else VaultBackground),
                ) {
                    when (post.postType) {
                        PostType.VIDEO -> {
                            val thumbFile = remember(post.thumbnailPath) { repository.resolveMediaFile(post.thumbnailPath) }
                            if (isCurrentPage) {
                                AndroidView(
                                    modifier = Modifier.fillMaxSize(),
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            useController = false
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                            layoutParams = ViewGroup.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                            )
                                            this.player = player
                                        }
                                    },
                                    update = { view ->
                                        if (view.player !== player) view.player = player
                                    },
                                    onRelease = { view -> view.player = null },
                                )
                            } else {
                                LocalThumbnailImage(
                                    file = thumbFile,
                                    contentDescription = post.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            VideoGestureOverlay(
                                positionMs = positionMs,
                                durationMs = durationMs.coerceAtLeast(post.videoDurationMs).coerceAtLeast(1L),
                                currentSpeed = playbackSpeed,
                                enabled = isCurrentPage,
                                onSingleTap = {
                                    if (player.isPlaying) player.pause() else player.play()
                                },
                                onSeekLive = { target ->
                                    player.seekTo(target)
                                    positionMs = target
                                },
                                onSeekFinished = { target ->
                                    player.seekTo(target)
                                    positionMs = target
                                    scope.launch {
                                        repository.savePlaybackProgress(
                                            post.id,
                                            target,
                                            durationMs.coerceAtLeast(post.videoDurationMs),
                                            completed = false,
                                        )
                                    }
                                },
                                onTempSpeedChange = { speed -> player.setPlaybackSpeed(speed) },
                                onScrubbingChanged = { scrubbing -> isScrubbing = scrubbing },
                            )

                            if (isCurrentPage && !isPlaying) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .clickable { player.play() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play",
                                        tint = Color.White,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                        }

                        PostType.IMAGE -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 104.dp, bottom = 116.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (postMedia.size > 1) {
                                    MediaCarousel(
                                        mediaItems = postMedia,
                                        title = post.title,
                                        resolveFile = repository::resolveMediaFile,
                                        pagerState = carouselState,
                                        enableZoom = true,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    val single = postMedia.firstOrNull()
                                    val file = remember(single?.relativePath, post.localImagePath) {
                                        repository.resolveMediaFile(single?.relativePath ?: post.localImagePath)
                                    }
                                    ZoomableMediaImage(
                                        file = file,
                                        mimeType = single?.mimeType ?: post.mimeType,
                                        contentDescription = post.title,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }

                        PostType.LINK -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .safeDrawingPadding()
                                    .padding(start = 18.dp, end = 72.dp, top = 110.dp, bottom = 118.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    color = VaultSurface,
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, VaultBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Surface(
                                            color = VaultPrimary.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Link,
                                                    contentDescription = null,
                                                    tint = VaultPrimary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = post.domainBadge ?: "External link",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        color = VaultPrimary,
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                )
                                            }
                                        }

                                        MarkdownTitleText(
                                            text = post.title,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = VaultTextPrimary,
                                        )

                                        if (!post.url.isNullOrBlank()) {
                                            Text(
                                                text = post.url,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VaultTextMuted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                val url = post.url
                                                if (UrlMetadataParser.isSafeHttpUrl(url)) {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                    }.onFailure {
                                                        Toast.makeText(context, "No browser app found.", Toast.LENGTH_SHORT).show()
                                                    }
                                                } else {
                                                    Toast.makeText(context, "Invalid link URL.", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Open in Browser")
                                        }

                                        if (!post.bodyText.isNullOrBlank()) {
                                            Surface(
                                                color = VaultSurfaceVariant,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                MarkdownText(
                                                    text = post.bodyText,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = VaultTextSecondary,
                                                    modifier = Modifier.padding(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        PostType.AUDIO -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .safeDrawingPadding()
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    color = VaultSurface,
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, VaultBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = post.title.ifBlank { "Audio Clip" },
                                            style = MaterialTheme.typography.titleLarge,
                                            color = VaultTextPrimary,
                                        )
                                        if (post.videoDurationMs > 0L) {
                                            Text(
                                                text = FormatUtils.formatDuration(post.videoDurationMs),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = VaultPrimary,
                                            )
                                        }
                                        Text(
                                            text = "Tap the note button to open the full audio player.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = VaultTextSecondary,
                                        )
                                    }
                                }
                            }
                        }

                        PostType.TEXT -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .safeDrawingPadding()
                                    .padding(start = 18.dp, end = 72.dp, top = 110.dp, bottom = 118.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    color = VaultSurface,
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, VaultBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        MarkdownTitleText(
                                            text = post.title,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = VaultTextPrimary,
                                        )
                                        if (!post.bodyText.isNullOrBlank()) {
                                            MarkdownText(
                                                text = post.bodyText,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = VaultTextSecondary,
                                            )
                                        } else {
                                            Text(
                                                text = "No body text saved for this post.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = VaultTextMuted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom gradient scrim for readable overlay on media posts
                    if (post.postType == PostType.VIDEO || post.postType == PostType.IMAGE) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                                    ),
                                ),
                        )
                    }

                    // Right-side quick action rail
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .safeDrawingPadding()
                            .padding(end = 10.dp, bottom = 74.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        SwipeRailButton(
                            icon = if (post.isWatched) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                            label = if (post.isWatched) "Watched" else "Watch",
                            tint = if (post.isWatched) VaultGreen else Color.White,
                            onClick = { scope.launch { repository.setWatched(post.id, !post.isWatched) } },
                        )
                        SwipeRailButton(
                            icon = if (post.isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            label = if (post.isBookmarked) "Saved" else "Save",
                            tint = if (post.isBookmarked) VaultAmber else Color.White,
                            onClick = { scope.launch { repository.setBookmarked(post.id, !post.isBookmarked) } },
                        )
                        SwipeRailButton(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            label = "${post.noteCount}",
                            tint = Color.White,
                            onClick = {
                                player.pause()
                                onOpenPost(post.id)
                            },
                        )

                        if (post.postType == PostType.VIDEO) {
                            SwipeRailButton(
                                icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                label = if (isMuted) "Muted" else "Sound",
                                tint = Color.White,
                                onClick = {
                                    isMuted = !isMuted
                                    player.volume = if (isMuted) 0f else 1f
                                },
                            )
                            Box {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { speedMenuExpanded = true },
                                ) {
                                    Text(
                                        text = formatSpeedLabel(playbackSpeed),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                                                playbackSpeed = option
                                                player.setPlaybackSpeed(option)
                                                speedMenuExpanded = false
                                            },
                                        )
                                    }
                                }
                            }
                            SwipeRailButton(
                                icon = Icons.Rounded.Download,
                                label = "Export",
                                tint = Color.White,
                                onClick = { mediaExporter.saveSinglePost(post) },
                            )
                            SwipeRailButton(
                                icon = Icons.Rounded.Fullscreen,
                                label = "Full",
                                tint = Color.White,
                                onClick = {
                                    val pos = if (isCurrentPage) positionMs else 0L
                                    player.pause()
                                    onOpenFullscreen(post.id, pos, playbackSpeed, isMuted)
                                },
                            )
                        } else if (post.postType == PostType.IMAGE) {
                            if (postMedia.size > 1) {
                                Box {
                                    SwipeRailButton(
                                        icon = Icons.Rounded.Download,
                                        label = "Export",
                                        tint = Color.White,
                                        onClick = { exportMenuExpanded = true },
                                    )
                                    DropdownMenu(
                                        expanded = exportMenuExpanded,
                                        onDismissRequest = { exportMenuExpanded = false },
                                    ) {
                                        val idx = carouselState.currentPage.coerceIn(0, postMedia.lastIndex)
                                        DropdownMenuItem(
                                            text = { Text("Save Current Image (${idx + 1}/${postMedia.size})") },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            },
                                            onClick = {
                                                exportMenuExpanded = false
                                                mediaExporter.saveMediaItem(post.title, postMedia[idx], idx)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Save All as ZIP") },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                                            },
                                            onClick = {
                                                exportMenuExpanded = false
                                                mediaExporter.saveGalleryZip(post.title, postMedia)
                                            },
                                        )
                                    }
                                }
                            } else {
                                SwipeRailButton(
                                    icon = Icons.Rounded.Download,
                                    label = "Export",
                                    tint = Color.White,
                                    onClick = { mediaExporter.saveSinglePost(post) },
                                )
                            }
                        }
                    }

                    // Bottom metadata + optional video seek bar
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .safeDrawingPadding()
                            .padding(start = 14.dp, end = 74.dp, bottom = 14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CommunityPill(
                                name = post.communityName,
                                accentColorHex = post.communityColorHex,
                                avatarFile = repository.resolveMediaFile(post.communityAvatarPath),
                            )
                            if (!post.flairLabel.isNullOrBlank()) {
                                FlairChip(label = post.flairLabel, colorHex = post.flairColorHex ?: "#5E9EFF")
                            }
                        }
                        if (post.title.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            MarkdownTitleText(
                                text = post.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (post.postType == PostType.VIDEO && isCurrentPage) {
                            val safeDuration = durationMs.coerceAtLeast(post.videoDurationMs).coerceAtLeast(1L)
                            val progress = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${FormatUtils.formatDuration(positionMs)} / ${FormatUtils.formatDuration(safeDuration)}",
                                style = MaterialTheme.typography.labelSmall.copy(color = Color.White.copy(alpha = 0.85f)),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            HairlineVideoProgressBar(
                                progress = progress,
                                isScrubbing = isScrubbing,
                                durationMs = safeDuration,
                                showThumb = true,
                                onSeekLive = { target ->
                                    player.seekTo(target)
                                    positionMs = target
                                },
                                onSeekFinished = { target ->
                                    player.seekTo(target)
                                    positionMs = target
                                    scope.launch {
                                        repository.savePlaybackProgress(post.id, target, safeDuration, completed = false)
                                    }
                                },
                                onScrubbingChanged = { scrubbing -> isScrubbing = scrubbing },
                            )
                        }
                    }
                }
            }
        }

        // Top overlay header + quick filter chip bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.82f), Color.Black.copy(alpha = 0.45f), Color.Transparent),
                    ),
                )
                .safeDrawingPadding()
                .padding(bottom = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            player.pause()
                            onBack()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = "Swipe Posts",
                        style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(end = 10.dp),
                ) {
                    // Compact Playback Mode cycle chip: Loop / Auto-Next / Off
                    Surface(
                        color = if (playbackMode != PlaybackMode.OFF) VaultPrimary.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                playbackMode = when (playbackMode) {
                                    PlaybackMode.LOOP -> PlaybackMode.AUTO_NEXT
                                    PlaybackMode.AUTO_NEXT -> PlaybackMode.OFF
                                    PlaybackMode.OFF -> PlaybackMode.LOOP
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val modeIcon = when (playbackMode) {
                                PlaybackMode.LOOP -> Icons.Rounded.RepeatOne
                                PlaybackMode.AUTO_NEXT -> Icons.Rounded.SkipNext
                                PlaybackMode.OFF -> Icons.Rounded.PlayArrow
                            }
                            Icon(
                                imageVector = modeIcon,
                                contentDescription = "Playback mode",
                                tint = if (playbackMode != PlaybackMode.OFF) VaultPrimary else Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = playbackMode.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (playbackMode != PlaybackMode.OFF) VaultPrimary else Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                    }

                    if (posts.isNotEmpty()) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = "${settledIndex + 1} / ${posts.size}",
                                style = MaterialTheme.typography.labelMedium.copy(color = Color.White),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SwipeTypeFilter.entries) { filter ->
                    FilterChip(
                        selected = typeFilter == filter,
                        onClick = { typeFilter = filter },
                        label = { Text(filter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.Black.copy(alpha = 0.42f),
                            labelColor = Color.White.copy(alpha = 0.9f),
                            selectedContainerColor = VaultPrimary.copy(alpha = 0.28f),
                            selectedLabelColor = VaultPrimary,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeRailButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.52f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = Color.White),
        )
    }
}
