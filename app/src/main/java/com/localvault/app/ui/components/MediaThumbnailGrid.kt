package com.localvault.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import java.io.File

/**
 * Clean 2-column thumbnail grid for fast visual browsing across CommunityDetailScreen and SavedScreen.
 * Shows duration badges on videos, 1/N badges on multi-photo galleries, and supports long-press multi-select.
 */
@Composable
fun MediaThumbnailGrid(
    posts: List<PostCardItem>,
    mediaMap: Map<Long, List<PostMediaEntity>>,
    effectiveMediaList: (PostCardItem, Map<Long, List<PostMediaEntity>>) -> List<PostMediaEntity>,
    resolveMediaFile: (String?) -> File?,
    selectionMode: Boolean,
    selectedIds: Set<Long>,
    onPostClick: (PostCardItem) -> Unit,
    onPostLongClick: (PostCardItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(posts, key = { it.id }) { post ->
            val postMedia = remember(post.id, mediaMap) {
                effectiveMediaList(post, mediaMap)
            }
            MediaGridTile(
                post = post,
                mediaItems = postMedia,
                resolveMediaFile = resolveMediaFile,
                selectionMode = selectionMode,
                isSelected = post.id in selectedIds,
                onClick = { onPostClick(post) },
                onLongClick = { onPostLongClick(post) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGridTile(
    post: PostCardItem,
    mediaItems: List<PostMediaEntity>,
    resolveMediaFile: (String?) -> File?,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val borderColor = if (selectionMode && isSelected) VaultPrimary else VaultBorder.copy(alpha = 0.7f)
    Surface(
        color = VaultSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (selectionMode && isSelected) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.92f)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (post.postType) {
                PostType.VIDEO -> {
                    val thumbFile = remember(post.thumbnailPath) {
                        resolveMediaFile(post.thumbnailPath)
                    }
                    LocalThumbnailImage(
                        file = thumbFile,
                        contentDescription = post.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Play hint icon center
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(34.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.52f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Video",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                PostType.IMAGE -> {
                    val cover = mediaItems.firstOrNull()
                    val file = remember(cover?.relativePath, post.localImagePath) {
                        resolveMediaFile(cover?.relativePath ?: post.localImagePath)
                    }
                    VaultMediaImage(
                        file = file,
                        mimeType = cover?.mimeType ?: post.mimeType,
                        contentDescription = post.title,
                        contentScale = ContentScale.Crop,
                        showGifBadge = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                PostType.LINK -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = VaultPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = post.domainBadge ?: "External Link",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = VaultPrimary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (post.title.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = post.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = VaultTextPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                PostType.TEXT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Article,
                            contentDescription = null,
                            tint = VaultTextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        if (post.title.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = post.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = VaultTextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!post.bodyText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = post.bodyText,
                                style = MaterialTheme.typography.bodySmall,
                                color = VaultTextSecondary,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Top-left status / checkbox badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.55f)),
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onClick() },
                            modifier = Modifier.size(26.dp),
                        )
                    }
                } else {
                    if (post.isPinned) {
                        GridBadgePill(
                            backgroundColor = VaultGreen.copy(alpha = 0.85f),
                        ) {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = Color.Black,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                    if (post.isWatched) {
                        GridBadgePill(
                            backgroundColor = Color.Black.copy(alpha = 0.65f),
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Watched",
                                tint = VaultGreen,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }

            // Top-right media badge: duration for VIDEO, 1/N for multi-photo IMAGE
            if (post.postType == PostType.VIDEO && post.videoDurationMs > 0L) {
                GridBadgePill(
                    backgroundColor = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    Text(
                        text = FormatUtils.formatDuration(post.videoDurationMs),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            } else if (post.postType == PostType.IMAGE && mediaItems.size > 1) {
                GridBadgePill(
                    backgroundColor = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Collections,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp),
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "1/${mediaItems.size}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }

            // Bottom gradient title overlay on visual media tiles
            if ((post.postType == PostType.VIDEO || post.postType == PostType.IMAGE) && post.title.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                            ),
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = post.title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun GridBadgePill(
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(backgroundColor)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
