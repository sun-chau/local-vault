package com.localvault.app.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostLinkEntity
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.data.storage.UrlMetadataParser
import com.localvault.app.ui.theme.VaultAmber
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultError
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultSurfaceVariant
import com.localvault.app.ui.theme.VaultTextBoxBackground
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import java.io.File

/**
 * Sleek Reddit-style edge-to-edge post card with 12.dp internal content padding,
 * single-line compact header, full-width media, 36.dp action row, and subtle 1.dp #20252F divider.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PostCard(
    post: PostCardItem,
    videoFile: File?,
    thumbnailFile: File?,
    mediaItems: List<PostMediaEntity>,
    links: List<PostLinkEntity> = emptyList(),
    resolveMediaFile: (String?) -> File?,
    videoController: FeedVideoController,
    playbackState: FeedPlaybackState,
    onOpenDetail: () -> Unit,
    onOpenFullscreen: (positionMs: Long, speed: Float, muted: Boolean) -> Unit,
    onToggleWatched: () -> Unit,
    onToggleBookmarked: () -> Unit,
    onTogglePinned: (() -> Unit)? = null,
    onTrimVideo: (() -> Unit)? = null,
    onResetThumbnail: (() -> Unit)? = null,
    onMoveToCommunity: (() -> Unit)? = null,
    onAddToCollection: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSaveToDevice: (() -> Unit)? = null,
    onSaveCurrentImage: ((media: PostMediaEntity, index: Int) -> Unit)? = null,
    onSaveAllImagesAsZip: ((items: List<PostMediaEntity>) -> Unit)? = null,
    onShowMediaInfo: (() -> Unit)? = null,
    onCommunityClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var textExpanded by remember(post.id) { mutableStateOf(false) }
    val carouselState = rememberPagerState(pageCount = { mediaItems.size.coerceAtLeast(1) })
    val isMultiPhoto = post.postType == PostType.IMAGE && mediaItems.size > 1
    val communityAvatarFile = remember(post.communityAvatarPath) {
        resolveMediaFile(post.communityAvatarPath)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selectionMode && isSelected) VaultPrimary.copy(alpha = 0.09f) else VaultBackground)
            .combinedClickable(
                onClick = onOpenDetail,
                onLongClick = onLongClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 2.dp),
        ) {
            // Compact single-line header: [Checkbox] r/Community • Flair • 2h
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onOpenDetail() },
                        modifier = Modifier
                            .size(24.dp)
                            .padding(end = 6.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                CommunityPill(
                    name = post.communityName,
                    accentColorHex = post.communityColorHex,
                    avatarFile = communityAvatarFile,
                    onClick = if (selectionMode) onOpenDetail else onCommunityClick,
                )
                if (!post.flairLabel.isNullOrBlank()) {
                    Text(
                        text = " • ",
                        style = MaterialTheme.typography.labelSmall,
                        color = VaultTextMuted,
                    )
                    FlairChip(
                        label = post.flairLabel,
                        colorHex = post.flairColorHex ?: "#5E9EFF",
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Text(
                    text = " • ${FormatUtils.formatRelativeTime(post.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = VaultTextMuted,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (post.isPinned) {
                    Surface(
                        color = VaultGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = VaultGreen,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Pinned",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = VaultGreen,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                    }
                }
            }

            if (post.title.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))

                // Title (supports inline Markdown without # headings)
                MarkdownTitleText(
                    text = post.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (post.isWatched) VaultTextSecondary else VaultTextPrimary,
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Content body by PostType (full card content width)
            when (post.postType) {
                PostType.VIDEO -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    InlineVideoPlayerBox(
                        postId = post.id,
                        thumbnailFile = thumbnailFile,
                        videoFile = videoFile,
                        durationMs = post.videoDurationMs,
                        resumePositionMs = post.lastPlaybackPositionMs,
                        videoWidth = post.videoWidth,
                        videoHeight = post.videoHeight,
                        useDynamicAspect = true,
                        controller = videoController,
                        playbackState = playbackState,
                        onOpenFullscreen = onOpenFullscreen,
                    )
                    if (!post.bodyText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = post.bodyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VaultTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                PostType.IMAGE -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (mediaItems.size > 1) {
                        MediaCarousel(
                            mediaItems = mediaItems,
                            title = post.title,
                            resolveFile = resolveMediaFile,
                            pagerState = carouselState,
                            contentScale = ContentScale.Crop,
                            enableZoom = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 210.dp, max = 400.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                    } else {
                        val singleItem = mediaItems.firstOrNull()
                        val file = remember(singleItem?.relativePath, post.localImagePath) {
                            resolveMediaFile(singleItem?.relativePath ?: post.localImagePath)
                        }
                        VaultMediaImage(
                            file = file,
                            mimeType = singleItem?.mimeType ?: post.mimeType,
                            contentDescription = post.title,
                            contentScale = ContentScale.Crop,
                            showGifBadge = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp, max = 400.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black),
                        )
                    }
                    if (!post.bodyText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = post.bodyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VaultTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                PostType.AUDIO -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    val audioFile = remember(post.localVideoPath) { resolveMediaFile(post.localVideoPath) }
                    InlineAudioPlayerCard(
                        postId = post.id,
                        audioFile = audioFile,
                        durationMs = post.videoDurationMs,
                        resumePositionMs = post.lastPlaybackPositionMs,
                        mimeType = post.mimeType,
                        controller = videoController,
                        playbackState = playbackState,
                    )
                    if (!post.bodyText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        MarkdownText(
                            text = post.bodyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VaultTextSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                PostType.LINK -> {
                    val effectiveLinks = remember(post.id, links, post.url, post.domainBadge) {
                        if (links.isNotEmpty()) {
                            links
                        } else if (!post.url.isNullOrBlank()) {
                            listOf(
                                PostLinkEntity(
                                    id = -post.id,
                                    postId = post.id,
                                    url = post.url,
                                    domainBadge = post.domainBadge ?: UrlMetadataParser.extractDomain(post.url),
                                    caption = null,
                                    sortOrder = 0,
                                ),
                            )
                        } else {
                            emptyList()
                        }
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        effectiveLinks.forEach { linkItem ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val targetUrl = linkItem.url
                                        if (!UrlMetadataParser.isSafeHttpUrl(targetUrl)) {
                                            Toast.makeText(context, "Invalid link URL.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl))
                                            runCatching { context.startActivity(intent) }
                                                .onFailure {
                                                    Toast.makeText(
                                                        context,
                                                        "No browser app found to open link.",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                        }
                                    },
                                color = VaultSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, VaultBorder.copy(alpha = 0.8f)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(VaultPrimary.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Link,
                                            contentDescription = null,
                                            tint = VaultPrimary,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = linkItem.domainBadge ?: "External link",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                color = VaultPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!linkItem.caption.isNullOrBlank()) {
                                            Text(
                                                text = linkItem.caption,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = VaultTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = linkItem.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = VaultTextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open link",
                                        tint = VaultTextSecondary,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (!post.bodyText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        MarkdownText(
                            text = post.bodyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VaultTextSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                PostType.TEXT -> {
                    if (!post.bodyText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(7.dp))
                        Surface(
                            color = VaultTextBoxBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, VaultSurfaceVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .animateContentSize()
                                .clickable { textExpanded = !textExpanded },
                        ) {
                            CollapsibleTextContainer(
                                expanded = textExpanded,
                                maxCollapsedHeight = 160.dp,
                                fadeColor = VaultTextBoxBackground,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                MarkdownText(
                                    text = post.bodyText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VaultTextSecondary,
                                    maxLines = Int.MAX_VALUE,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Action bar with strict 48.dp touch target for overflow menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CompactActionChip(
                        icon = if (post.isWatched) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                        label = if (post.isWatched) "Watched" else "Watch",
                        tint = if (post.isWatched) VaultGreen else VaultTextSecondary,
                        activeState = post.isWatched,
                        onClick = onToggleWatched,
                    )
                    CompactActionChip(
                        icon = if (post.isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                        label = if (post.isBookmarked) "Saved" else "Save",
                        tint = if (post.isBookmarked) VaultAmber else VaultTextSecondary,
                        activeState = post.isBookmarked,
                        onClick = onToggleBookmarked,
                    )
                    CompactActionChip(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        label = "${post.noteCount}",
                        tint = VaultTextSecondary,
                        onClick = onOpenDetail,
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Post options",
                            tint = VaultTextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (onTogglePinned != null) {
                            DropdownMenuItem(
                                text = { Text(if (post.isPinned) "Unpin" else "Pin to Top") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.PushPin,
                                        contentDescription = null,
                                        tint = if (post.isPinned) VaultGreen else VaultTextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePinned()
                                },
                            )
                        }
                        if (isMultiPhoto) {
                            val pageIndex = carouselState.currentPage.coerceIn(0, mediaItems.lastIndex)
                            val activeMedia = mediaItems[pageIndex]
                            if (onSaveCurrentImage != null) {
                                DropdownMenuItem(
                                    text = { Text("Save Current Image") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onSaveCurrentImage(activeMedia, pageIndex)
                                    },
                                )
                            }
                            if (onSaveAllImagesAsZip != null) {
                                DropdownMenuItem(
                                    text = { Text("Save All as ZIP") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onSaveAllImagesAsZip(mediaItems)
                                    },
                                )
                            }
                        } else if ((post.postType == PostType.VIDEO || post.postType == PostType.IMAGE || post.postType == PostType.AUDIO) && onSaveToDevice != null) {
                            DropdownMenuItem(
                                text = { Text("Save to Device") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    onSaveToDevice()
                                },
                            )
                        }
                        if (post.postType == PostType.VIDEO && onTrimVideo != null) {
                            DropdownMenuItem(
                                text = { Text("Trim Video") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    onTrimVideo()
                                },
                            )
                        }
                        if (post.postType == PostType.VIDEO && onResetThumbnail != null) {
                            DropdownMenuItem(
                                text = { Text("Reset Thumbnail") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    onResetThumbnail()
                                },
                            )
                        }
                        if (onAddToCollection != null) {
                            DropdownMenuItem(
                                text = { Text("Add to Collection") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    onAddToCollection()
                                },
                            )
                        }
                        if (onMoveToCommunity != null) {
                            DropdownMenuItem(
                                text = { Text("Move to Community") },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    onMoveToCommunity()
                                },
                            )
                        }
                        if (onShowMediaInfo != null) {
                            DropdownMenuItem(
                                text = { Text("Media Info") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    onShowMediaInfo()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = VaultError) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = VaultError,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }

        // Subtle 1.dp #20252F edge-to-edge separator
        HorizontalDivider(
            thickness = 1.dp,
            color = VaultSurfaceVariant,
        )
    }
}

/**
 * Caps multi-block Markdown (including tables, quotes, and `---` dividers) to a consistent
 * ~8-line height when collapsed, with a smooth bottom fade gradient ONLY when content overflows.
 */
@Composable
private fun CollapsibleTextContainer(
    expanded: Boolean,
    maxCollapsedHeight: Dp,
    fadeColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val maxCollapsedPx = with(density) { maxCollapsedHeight.roundToPx() }
    val fadeHeightPx = with(density) { 40.dp.toPx() }
    val overflowHolder = remember { object { var overflowing = false } }

    Layout(
        content = content,
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .drawWithContent {
                drawContent()
                if (!expanded && overflowHolder.overflowing) {
                    val topY = (size.height - fadeHeightPx).coerceAtLeast(0f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, fadeColor),
                            startY = topY,
                            endY = size.height,
                        ),
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, size.height - topY),
                    )
                }
            },
    ) { measurables, constraints ->
        val childConstraints = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val placeables = measurables.map { it.measure(childConstraints) }
        val fullHeight = placeables.maxOfOrNull { it.height } ?: 0
        val overflowing = fullHeight > maxCollapsedPx
        overflowHolder.overflowing = overflowing
        val layoutHeight = if (!expanded && overflowing) maxCollapsedPx else fullHeight
        layout(constraints.maxWidth, layoutHeight) {
            placeables.forEach { it.placeRelative(0, 0) }
        }
    }
}

/**
 * Compact Classic horizontal feed row: left column with tinted community pill, title, flair,
 * and actions; right side with a crisp 72.dp rounded thumbnail or type icon for rapid scanning.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactClassicPostRow(
    post: PostCardItem,
    thumbnailFile: File?,
    mediaItems: List<PostMediaEntity>,
    resolveMediaFile: (String?) -> File?,
    onOpenDetail: () -> Unit,
    onToggleWatched: () -> Unit,
    onToggleBookmarked: () -> Unit,
    onTogglePinned: (() -> Unit)? = null,
    onResetThumbnail: (() -> Unit)? = null,
    onMoveToCommunity: (() -> Unit)? = null,
    onAddToCollection: (() -> Unit)? = null,
    onShowMediaInfo: (() -> Unit)? = null,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCommunityClick: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val communityAvatarFile = remember(post.communityAvatarPath) {
        resolveMediaFile(post.communityAvatarPath)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selectionMode && isSelected) VaultPrimary.copy(alpha = 0.09f) else VaultBackground)
            .combinedClickable(
                onClick = onOpenDetail,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onOpenDetail() },
                    modifier = Modifier.size(24.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CommunityPill(
                        name = post.communityName,
                        accentColorHex = post.communityColorHex,
                        avatarFile = communityAvatarFile,
                        onClick = if (selectionMode) onOpenDetail else onCommunityClick,
                    )
                    if (!post.flairLabel.isNullOrBlank()) {
                        Text(" • ", style = MaterialTheme.typography.labelSmall, color = VaultTextMuted)
                        FlairChip(
                            label = post.flairLabel,
                            colorHex = post.flairColorHex ?: "#5E9EFF",
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Text(
                        text = " • ${FormatUtils.formatRelativeTime(post.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = VaultTextMuted,
                        maxLines = 1,
                    )
                    if (post.isPinned) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = VaultGreen,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }

                val displayTitle = when {
                    post.title.isNotBlank() -> post.title
                    post.postType == PostType.IMAGE && mediaItems.size > 1 -> "Gallery (${mediaItems.size})"
                    post.postType == PostType.LINK -> post.domainBadge ?: post.url.orEmpty()
                    else -> post.bodyText?.lineSequence()?.firstOrNull().orEmpty().ifBlank { "Untitled post" }
                }
                MarkdownTitleText(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (post.isWatched) VaultTextSecondary else VaultTextPrimary,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CompactActionChip(
                            icon = if (post.isWatched) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                            label = if (post.isWatched) "Watched" else "Watch",
                            tint = if (post.isWatched) VaultGreen else VaultTextSecondary,
                            activeState = post.isWatched,
                            onClick = onToggleWatched,
                        )
                        CompactActionChip(
                            icon = if (post.isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            label = "",
                            tint = if (post.isBookmarked) VaultAmber else VaultTextSecondary,
                            activeState = post.isBookmarked,
                            onClick = onToggleBookmarked,
                        )
                        CompactActionChip(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            label = "${post.noteCount}",
                            tint = VaultTextSecondary,
                            onClick = onOpenDetail,
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Post options",
                                tint = VaultTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            if (onTogglePinned != null) {
                                DropdownMenuItem(
                                    text = { Text(if (post.isPinned) "Unpin" else "Pin to Top") },
                                    leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onTogglePinned()
                                    },
                                )
                            }
                            if (post.postType == PostType.VIDEO && onResetThumbnail != null) {
                                DropdownMenuItem(
                                    text = { Text("Reset Thumbnail") },
                                    leadingIcon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onResetThumbnail()
                                    },
                                )
                            }
                            if (onAddToCollection != null) {
                                DropdownMenuItem(
                                    text = { Text("Add to Collection") },
                                    leadingIcon = { Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onAddToCollection()
                                    },
                                )
                            }
                            if (onMoveToCommunity != null) {
                                DropdownMenuItem(
                                    text = { Text("Move to Community") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onMoveToCommunity()
                                    },
                                )
                            }
                            if (onShowMediaInfo != null) {
                                DropdownMenuItem(
                                    text = { Text("Media Info") },
                                    leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onShowMediaInfo()
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Edit") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete", color = VaultError) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = VaultError, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }

            // Right-side 72.dp rounded thumbnail / type icon
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(VaultSurfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                when (post.postType) {
                    PostType.VIDEO -> {
                        LocalThumbnailImage(
                            file = thumbnailFile,
                            contentDescription = post.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(72.dp),
                        )
                        if (post.videoDurationMs > 0L) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp),
                            ) {
                                Text(
                                    text = FormatUtils.formatDuration(post.videoDurationMs),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }

                    PostType.IMAGE -> {
                        val firstMedia = mediaItems.firstOrNull()
                        val imgFile = remember(firstMedia?.relativePath, post.localImagePath) {
                            resolveMediaFile(firstMedia?.relativePath ?: post.localImagePath)
                        }
                        VaultMediaImage(
                            file = imgFile,
                            mimeType = firstMedia?.mimeType ?: post.mimeType,
                            contentDescription = post.title,
                            contentScale = ContentScale.Crop,
                            showGifBadge = false,
                            modifier = Modifier.size(72.dp),
                        )
                        if (mediaItems.size > 1) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp),
                            ) {
                                Text(
                                    text = "1/${mediaItems.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }

                    PostType.AUDIO -> {
                        Icon(
                            imageVector = Icons.Rounded.AudioFile,
                            contentDescription = "Audio",
                            tint = VaultPrimary,
                            modifier = Modifier.size(28.dp),
                        )
                        if (post.videoDurationMs > 0L) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp),
                            ) {
                                Text(
                                    text = FormatUtils.formatDuration(post.videoDurationMs),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }

                    PostType.LINK -> {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "Link",
                            tint = VaultPrimary,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    PostType.TEXT -> {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Article,
                            contentDescription = "Text",
                            tint = VaultTextSecondary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = VaultSurfaceVariant)
    }
}

@Composable
private fun CompactActionChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    activeState: Boolean? = null,
    onClick: () -> Unit,
) {
    var pulse by remember { mutableStateOf(false) }
    var lastState by remember { mutableStateOf(activeState) }
    LaunchedEffect(activeState) {
        if (activeState != null && lastState != null && activeState != lastState) {
            pulse = true
            delay(130L)
            pulse = false
        }
        lastState = activeState
    }
    val scale by animateFloatAsState(
        targetValue = if (pulse) 1.24f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "actionScale",
    )

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label.ifBlank { null },
            tint = tint,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
        if (label.isNotEmpty()) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = tint,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
    }
}
