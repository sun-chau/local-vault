package com.localvault.app.ui.screens.detail

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.localvault.app.data.local.db.CommunityEntity
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostLinkEntity
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.data.local.db.PostNoteEntity
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.local.db.ReaderFontScale
import com.localvault.app.data.local.db.ReaderLineSpacing
import com.localvault.app.data.local.db.SavedCollectionEntity
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.data.storage.UrlMetadataParser
import com.localvault.app.ui.components.BulkMoveCommunityDialog
import com.localvault.app.ui.components.CollectionPickerDialog
import com.localvault.app.ui.components.CommunityPill
import com.localvault.app.ui.components.ConfirmActionDialog
import com.localvault.app.ui.components.FeedVideoController
import com.localvault.app.ui.components.FlairChip
import com.localvault.app.ui.components.InlineAudioPlayerCard
import com.localvault.app.ui.components.InlineVideoPlayerBox
import com.localvault.app.ui.components.LocalThumbnailCache
import com.localvault.app.ui.components.MarkdownOutlinedTextField
import com.localvault.app.ui.components.MarkdownText
import com.localvault.app.ui.components.MarkdownTitleText
import com.localvault.app.ui.components.MarkdownToolbar
import com.localvault.app.ui.components.MediaCarousel
import com.localvault.app.ui.components.MediaInfoBottomSheet
import com.localvault.app.ui.components.VaultMediaExporter
import com.localvault.app.ui.components.ZoomableMediaImage
import com.localvault.app.ui.components.applyMarkdownAction
import com.localvault.app.ui.theme.VaultAmber
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultError
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultSurfaceVariant
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PostDetailViewModel(
    private val postId: Long,
    private val repository: VaultRepository,
) : ViewModel() {
    val post: StateFlow<PostCardItem?> = repository.observePostDetail(postId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val mediaItems: StateFlow<List<PostMediaEntity>> = repository.observePostMedia(postId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val links: StateFlow<List<PostLinkEntity>> = repository.observePostLinks(postId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val notes: StateFlow<List<PostNoteEntity>> = repository.observeNotes(postId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val communities: StateFlow<List<CommunityEntity>> = repository.observeCommunities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val collections: StateFlow<List<SavedCollectionEntity>> = repository.observeSavedCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val assignedCollectionIds: StateFlow<List<Long>> = repository.observeCollectionIdsForPost(postId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun createCollection(name: String, onCreated: (Long?) -> Unit) {
        viewModelScope.launch { onCreated(runCatching { repository.createSavedCollection(name) }.getOrNull()) }
    }

    fun setPostCollections(ids: Set<Long>) {
        viewModelScope.launch { repository.setPostCollections(postId, ids) }
    }

    private val _readerFontScale = kotlinx.coroutines.flow.MutableStateFlow(repository.getReaderFontScale())
    val readerFontScale: StateFlow<ReaderFontScale> = _readerFontScale

    private val _readerLineSpacing = kotlinx.coroutines.flow.MutableStateFlow(repository.getReaderLineSpacing())
    val readerLineSpacing: StateFlow<ReaderLineSpacing> = _readerLineSpacing

    private val _relatedPosts = kotlinx.coroutines.flow.MutableStateFlow<List<PostCardItem>>(emptyList())
    val relatedPosts: StateFlow<List<PostCardItem>> = _relatedPosts

    fun setReaderFontScale(scale: ReaderFontScale) {
        _readerFontScale.value = scale
        repository.setReaderFontScale(scale)
    }

    fun setReaderLineSpacing(spacing: ReaderLineSpacing) {
        _readerLineSpacing.value = spacing
        repository.setReaderLineSpacing(spacing)
    }

    fun refreshRelatedPosts() {
        viewModelScope.launch {
            _relatedPosts.value = repository.getRelatedPosts(postId, limit = 2)
        }
    }

    fun toggleWatched() {
        val current = post.value ?: return
        viewModelScope.launch { repository.setWatched(current.id, !current.isWatched) }
    }

    fun toggleBookmarked() {
        val current = post.value ?: return
        viewModelScope.launch { repository.setBookmarked(current.id, !current.isBookmarked) }
    }

    fun addNote(content: String, timestampMs: Long?, parentNoteId: Long? = null) {
        viewModelScope.launch {
            runCatching { repository.addNote(postId, content, timestampMs, parentNoteId) }
        }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch { repository.deleteNote(noteId) }
    }

    fun deletePost(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deletePost(postId)
            onDeleted()
        }
    }

    fun resolveMediaFile(relativePath: String?) = repository.resolveMediaFile(relativePath)

    fun setThumbnailAtTimestamp(timestampMs: Long, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val result = repository.updateVideoThumbnailFromTimestamp(postId, timestampMs)
            if (result.isSuccess) {
                LocalThumbnailCache.clear()
            }
            onResult(result)
        }
    }

    fun resetThumbnail(onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val result = repository.resetVideoThumbnail(postId)
            result.onSuccess { relPath ->
                repository.resolveMediaFile(relPath)?.let { LocalThumbnailCache.evictByPath(it.absolutePath) }
                    ?: LocalThumbnailCache.clear()
            }
            onResult(result)
        }
    }

    fun moveToCommunity(targetCommunityId: Long) {
        viewModelScope.launch { repository.movePostToCommunity(postId, targetCommunityId) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun PostDetailScreen(
    viewModel: PostDetailViewModel,
    sharedVideoController: FeedVideoController,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenCommunity: (Long) -> Unit = {},
    onOpenRelatedPost: (Long) -> Unit = {},
    onTrimVideo: ((Long) -> Unit)? = null,
    mediaExporter: VaultMediaExporter,
    onOpenFullscreen: (postId: Long, positionMs: Long, speed: Float, muted: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val post by viewModel.post.collectAsState()
    val mediaItems by viewModel.mediaItems.collectAsState()
    val links by viewModel.links.collectAsState()
    val notes by viewModel.notes.collectAsState()
    val communities by viewModel.communities.collectAsState()
    val collections by viewModel.collections.collectAsState()
    val assignedCollectionIds by viewModel.assignedCollectionIds.collectAsState()
    val readerFontScale by viewModel.readerFontScale.collectAsState()
    val readerLineSpacing by viewModel.readerLineSpacing.collectAsState()
    val relatedPosts by viewModel.relatedPosts.collectAsState()
    var showReaderMenu by remember { mutableStateOf(false) }

    LaunchedEffect(post?.id, notes.size) {
        viewModel.refreshRelatedPosts()
    }

    val effectiveMedia = remember(post, mediaItems) {
        val current = post
        if (mediaItems.isNotEmpty()) {
            mediaItems
        } else if (current?.postType == PostType.IMAGE && !current.localImagePath.isNullOrBlank()) {
            listOf(
                PostMediaEntity(
                    id = -current.id,
                    postId = current.id,
                    relativePath = current.localImagePath,
                    mimeType = current.mimeType,
                    sortOrder = 0,
                ),
            )
        } else {
            emptyList()
        }
    }
    val carouselState = rememberPagerState(pageCount = { effectiveMedia.size.coerceAtLeast(1) })
    var exportMenuExpanded by remember { mutableStateOf(false) }
    var videoMenuExpanded by remember { mutableStateOf(false) }
    var postMenuExpanded by remember { mutableStateOf(false) }
    var showMoveCommunityDialog by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showMediaInfo by remember { mutableStateOf(false) }

    val videoController = sharedVideoController
    val playbackState by videoController.state.collectAsState()

    var noteInput by remember { mutableStateOf(TextFieldValue("")) }
    var isNoteFocused by remember { mutableStateOf(false) }
    var attachedTimestampMs by remember { mutableStateOf<Long?>(null) }
    var replyingToNote by remember { mutableStateOf<PostNoteEntity?>(null) }
    var showDeletePostDialog by remember { mutableStateOf(false) }

    // Note: Do NOT stop playback on NavBackStackEntry ON_STOP (fires during Feed <-> Detail <-> Fullscreen transitions).
    // Real app backgrounding is handled by ProcessLifecycleOwner in LocalVaultApp.kt.

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding(),
        containerColor = VaultBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = VaultBackground,
                    titleContentColor = VaultTextPrimary,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = post?.let { FormatUtils.formatCommunityName(it.communityName) } ?: "Post",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    post?.let { current ->
                        if (current.postType == PostType.TEXT || !current.bodyText.isNullOrBlank() || notes.isNotEmpty()) {
                            Box {
                                IconButton(onClick = { showReaderMenu = true }) {
                                    Text(
                                        text = "Aa",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = VaultTextPrimary,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                }
                                DropdownMenu(
                                    expanded = showReaderMenu,
                                    onDismissRequest = { showReaderMenu = false },
                                ) {
                                    Text(
                                        text = "Font Size",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VaultTextMuted,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    )
                                    ReaderFontScale.entries.forEach { scale ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = scale.label,
                                                    color = if (readerFontScale == scale) VaultPrimary else VaultTextPrimary,
                                                    fontWeight = if (readerFontScale == scale) FontWeight.SemiBold else FontWeight.Normal,
                                                )
                                            },
                                            onClick = { viewModel.setReaderFontScale(scale) },
                                        )
                                    }
                                    HorizontalDivider(color = VaultBorder)
                                    Text(
                                        text = "Line Spacing",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VaultTextMuted,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    )
                                    ReaderLineSpacing.entries.forEach { spacing ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = spacing.label,
                                                    color = if (readerLineSpacing == spacing) VaultPrimary else VaultTextPrimary,
                                                    fontWeight = if (readerLineSpacing == spacing) FontWeight.SemiBold else FontWeight.Normal,
                                                )
                                            },
                                            onClick = { viewModel.setReaderLineSpacing(spacing) },
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(onClick = { showMediaInfo = true }) {
                            Icon(Icons.Rounded.Info, contentDescription = "Media info")
                        }
                        if (current.postType == PostType.IMAGE && effectiveMedia.size > 1) {
                            Box {
                                IconButton(onClick = { exportMenuExpanded = true }) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Save images")
                                }
                                DropdownMenu(
                                    expanded = exportMenuExpanded,
                                    onDismissRequest = { exportMenuExpanded = false },
                                ) {
                                    val pageIndex = carouselState.currentPage.coerceIn(0, effectiveMedia.lastIndex)
                                    DropdownMenuItem(
                                        text = { Text("Save Current Image (${pageIndex + 1}/${effectiveMedia.size})") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            exportMenuExpanded = false
                                            mediaExporter.saveMediaItem(current.title, effectiveMedia[pageIndex], pageIndex)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Save All as ZIP") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            exportMenuExpanded = false
                                            mediaExporter.saveGalleryZip(current.title, effectiveMedia)
                                        },
                                    )
                                }
                            }
                        } else if (current.postType == PostType.VIDEO) {
                            Box {
                                IconButton(onClick = { videoMenuExpanded = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Video options")
                                }
                                DropdownMenu(
                                    expanded = videoMenuExpanded,
                                    onDismissRequest = { videoMenuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Set Frame as Thumbnail") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            videoMenuExpanded = false
                                            val ts = if (playbackState.activePostId == current.id) {
                                                playbackState.positionMs
                                            } else {
                                                0L
                                            }
                                            viewModel.setThumbnailAtTimestamp(ts) { result ->
                                                result.onSuccess {
                                                    Toast.makeText(
                                                        context,
                                                        "Thumbnail updated at ${FormatUtils.formatDuration(ts)}",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(
                                                        context,
                                                        err.message ?: "Failed to update thumbnail.",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Reset Thumbnail") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            videoMenuExpanded = false
                                            viewModel.resetThumbnail { result ->
                                                result.onSuccess {
                                                    Toast.makeText(
                                                        context,
                                                        "Thumbnail reset to default.",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(
                                                        context,
                                                        err.message ?: "Failed to reset thumbnail.",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Add to Collection") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            postMenuExpanded = false
                                            showCollectionDialog = true
                                        },
                                    )
                                    if (current.postType == PostType.AUDIO) {
                                        DropdownMenuItem(
                                            text = { Text("Save to Device") },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            },
                                            onClick = {
                                                postMenuExpanded = false
                                                mediaExporter.saveSinglePost(current)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Move to Community") },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            videoMenuExpanded = false
                                            showMoveCommunityDialog = true
                                        },
                                    )
                                    if (onTrimVideo != null) {
                                        DropdownMenuItem(
                                            text = { Text("Trim / Compress Video") },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                                            },
                                            onClick = {
                                                videoMenuExpanded = false
                                                videoController.stopAndRelease()
                                                onTrimVideo(current.id)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Save to Device") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            videoMenuExpanded = false
                                            mediaExporter.saveSinglePost(current)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Media Info") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            videoMenuExpanded = false
                                            showMediaInfo = true
                                        },
                                    )
                                }
                            }
                        } else if (current.postType == PostType.IMAGE) {
                            IconButton(onClick = { mediaExporter.saveSinglePost(current) }) {
                                Icon(Icons.Rounded.Download, contentDescription = "Save to device")
                            }
                        }
                        if (current.postType != PostType.VIDEO) {
                            Box {
                                IconButton(onClick = { postMenuExpanded = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Post options")
                                }
                                DropdownMenu(
                                    expanded = postMenuExpanded,
                                    onDismissRequest = { postMenuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Add to Collection") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            postMenuExpanded = false
                                            showCollectionDialog = true
                                        },
                                    )
                                    if (current.postType == PostType.AUDIO) {
                                        DropdownMenuItem(
                                            text = { Text("Save to Device") },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            },
                                            onClick = {
                                                postMenuExpanded = false
                                                mediaExporter.saveSinglePost(current)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Move to Community") },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            postMenuExpanded = false
                                            showMoveCommunityDialog = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Media Info") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            postMenuExpanded = false
                                            showMediaInfo = true
                                        },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { onEdit(current.id) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit post")
                        }
                        IconButton(onClick = { showDeletePostDialog = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete post", tint = VaultError)
                        }
                    }
                },
            )
        },
        bottomBar = {
            // Sticky note composer bar
            val currentPost = post
            if (currentPost != null) {
                Surface(
                    color = VaultSurface,
                    border = BorderStroke(1.dp, VaultBorder),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AnimatedVisibility(
                            visible = isNoteFocused,
                            enter = expandVertically(),
                            exit = shrinkVertically(),
                        ) {
                            MarkdownToolbar(
                                onAction = { action ->
                                    noteInput = applyMarkdownAction(noteInput, action)
                                },
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                        replyingToNote?.let { target ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AssistChip(
                                    onClick = { replyingToNote = null },
                                    label = {
                                        Text(
                                            text = "Replying to: \"${target.content.replace('\n', ' ').take(32)}\"",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Reply,
                                            contentDescription = null,
                                            tint = VaultPrimary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Cancel reply",
                                            modifier = Modifier.size(14.dp),
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = VaultPrimary.copy(alpha = 0.14f),
                                        labelColor = VaultPrimary,
                                    ),
                                )
                            }
                        }

                        if ((currentPost.postType == PostType.VIDEO || currentPost.postType == PostType.AUDIO) && replyingToNote == null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val ts = attachedTimestampMs
                                if (ts != null) {
                                    AssistChip(
                                        onClick = { attachedTimestampMs = null },
                                        label = { Text("Timestamp [${FormatUtils.formatDuration(ts)}]") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Schedule,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = VaultPrimary,
                                            )
                                        },
                                        trailingIcon = {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Remove timestamp",
                                                modifier = Modifier.size(14.dp),
                                            )
                                        },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = VaultPrimary.copy(alpha = 0.16f),
                                            labelColor = VaultPrimary,
                                        ),
                                    )
                                } else {
                                    AssistChip(
                                        onClick = {
                                            val pos = if (playbackState.activePostId == currentPost.id) {
                                                playbackState.positionMs
                                            } else {
                                                0L
                                            }
                                            attachedTimestampMs = pos
                                        },
                                        label = {
                                            val labelPos = if (playbackState.activePostId == currentPost.id) {
                                                FormatUtils.formatDuration(playbackState.positionMs)
                                            } else {
                                                "00:00"
                                            }
                                            Text("+ Add Note at Current Time ($labelPos)")
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Schedule,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MarkdownOutlinedTextField(
                                value = noteInput,
                                onValueChange = { noteInput = it },
                                placeholder = {
                                    Text(if (replyingToNote != null) "Write a reply…" else "Write a personal note…")
                                },
                                maxLines = 4,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = VaultBackground,
                                    unfocusedContainerColor = VaultBackground,
                                    focusedBorderColor = VaultPrimary,
                                    unfocusedBorderColor = VaultBorder,
                                ),
                                extraBottomPaddingPx = 32f,
                                modifier = Modifier.weight(1f),
                                onFocusChanged = { isNoteFocused = it },
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                enabled = noteInput.text.isNotBlank(),
                                onClick = {
                                    val parentId = replyingToNote?.id
                                    viewModel.addNote(
                                        content = noteInput.text,
                                        timestampMs = if (parentId == null) attachedTimestampMs else null,
                                        parentNoteId = parentId,
                                    )
                                    noteInput = TextFieldValue("")
                                    attachedTimestampMs = null
                                    replyingToNote = null
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Add note",
                                    tint = if (noteInput.text.isNotBlank()) VaultPrimary else VaultTextMuted,
                                )
                            }
                        }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        val currentPost = post
        if (currentPost == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text("Post not found.", color = VaultTextSecondary)
            }
            return@Scaffold
        }

        val videoFile = remember(currentPost.localVideoPath, currentPost.postType) {
            if (currentPost.postType == PostType.VIDEO || currentPost.postType == PostType.AUDIO) {
                viewModel.resolveMediaFile(currentPost.localVideoPath)
            } else {
                null
            }
        }
        val imageFile = remember(currentPost.localImagePath) {
            if (currentPost.postType == PostType.IMAGE) viewModel.resolveMediaFile(currentPost.localImagePath) else null
        }
        val thumbFile = remember(currentPost.thumbnailPath) {
            if (currentPost.postType == PostType.VIDEO) viewModel.resolveMediaFile(currentPost.thumbnailPath) else null
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Column {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CommunityPill(
                            name = currentPost.communityName,
                            accentColorHex = currentPost.communityColorHex,
                            avatarFile = viewModel.resolveMediaFile(currentPost.communityAvatarPath),
                            onClick = {
                                if (playbackState.activePostId == currentPost.id) {
                                    videoController.stopAndRelease()
                                }
                                onOpenCommunity(currentPost.communityId)
                            },
                        )
                        if (!currentPost.flairLabel.isNullOrBlank()) {
                            FlairChip(
                                label = currentPost.flairLabel,
                                colorHex = currentPost.flairColorHex ?: "#5E9EFF",
                            )
                        }
                        Text(
                            text = "• ${FormatUtils.formatRelativeTime(currentPost.createdAt)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = VaultTextMuted,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }

                    if (currentPost.title.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        MarkdownTitleText(
                            text = currentPost.title,
                            style = MaterialTheme.typography.headlineMedium,
                        )
                    }
                }
            }

            item(key = "content") {
                when (currentPost.postType) {
                    PostType.VIDEO -> {
                        InlineVideoPlayerBox(
                            postId = currentPost.id,
                            thumbnailFile = thumbFile,
                            videoFile = videoFile,
                            durationMs = currentPost.videoDurationMs,
                            resumePositionMs = currentPost.lastPlaybackPositionMs,
                            showLoopToggle = true,
                            videoWidth = currentPost.videoWidth,
                            videoHeight = currentPost.videoHeight,
                            useDynamicAspect = true,
                            controller = videoController,
                            playbackState = playbackState,
                            onOpenFullscreen = { pos, speed, muted ->
                                onOpenFullscreen(currentPost.id, pos, speed, muted)
                            },
                        )
                        if (!currentPost.bodyText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            MarkdownText(
                                text = currentPost.bodyText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = VaultTextSecondary,
                            )
                        }
                    }

                    PostType.AUDIO -> {
                        InlineAudioPlayerCard(
                            postId = currentPost.id,
                            audioFile = videoFile,
                            durationMs = currentPost.videoDurationMs,
                            resumePositionMs = currentPost.lastPlaybackPositionMs,
                            mimeType = currentPost.mimeType,
                            controller = videoController,
                            playbackState = playbackState,
                        )
                        if (!currentPost.bodyText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            MarkdownText(
                                text = currentPost.bodyText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = VaultTextSecondary,
                            )
                        }
                    }

                    PostType.IMAGE -> {
                        if (effectiveMedia.size > 1) {
                            MediaCarousel(
                                mediaItems = effectiveMedia,
                                title = currentPost.title,
                                resolveFile = viewModel::resolveMediaFile,
                                pagerState = carouselState,
                                enableZoom = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 280.dp, max = 520.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Swipe horizontally for more • Pinch or double-tap to zoom",
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultTextMuted,
                            )
                        } else {
                            ZoomableMediaImage(
                                file = imageFile,
                                mimeType = currentPost.mimeType,
                                contentDescription = currentPost.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 240.dp, max = 520.dp),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Pinch or double-tap to zoom",
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultTextMuted,
                            )
                        }
                        if (!currentPost.bodyText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            MarkdownText(
                                text = currentPost.bodyText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = VaultTextSecondary,
                            )
                        }
                    }

                    PostType.LINK -> {
                        val effectiveLinks = remember(currentPost.id, links, currentPost.url, currentPost.domainBadge) {
                            if (links.isNotEmpty()) {
                                links
                            } else if (!currentPost.url.isNullOrBlank()) {
                                listOf(
                                    PostLinkEntity(
                                        id = -currentPost.id,
                                        postId = currentPost.id,
                                        url = currentPost.url,
                                        domainBadge = currentPost.domainBadge ?: UrlMetadataParser.extractDomain(currentPost.url),
                                        caption = null,
                                        sortOrder = 0,
                                    ),
                                )
                            } else {
                                emptyList()
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            effectiveLinks.forEach { linkItem ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            val url = linkItem.url
                                            if (UrlMetadataParser.isSafeHttpUrl(url)) {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                }.onFailure {
                                                    Toast.makeText(context, "No browser app found.", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                    color = VaultSurfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, VaultBorder),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.Link, contentDescription = null, tint = VaultPrimary)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = linkItem.domainBadge ?: "External link",
                                                style = MaterialTheme.typography.titleSmall.copy(color = VaultPrimary),
                                            )
                                            if (!linkItem.caption.isNullOrBlank()) {
                                                Text(
                                                    text = linkItem.caption,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = VaultTextPrimary,
                                                )
                                            }
                                            Text(
                                                text = linkItem.url,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VaultTextMuted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open", tint = VaultTextSecondary)
                                    }
                                }
                            }
                        }
                        if (!currentPost.bodyText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            MarkdownText(
                                text = currentPost.bodyText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = VaultTextSecondary,
                            )
                        }
                    }

                    PostType.TEXT -> {
                        if (!currentPost.bodyText.isNullOrBlank()) {
                            val baseBody = MaterialTheme.typography.bodyLarge
                            val readerStyle = baseBody.copy(
                                fontSize = baseBody.fontSize * readerFontScale.multiplier,
                                lineHeight = baseBody.fontSize * readerFontScale.multiplier * readerLineSpacing.multiplier,
                            )
                            Surface(
                                color = VaultSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, VaultBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                MarkdownText(
                                    text = currentPost.bodyText,
                                    style = readerStyle,
                                    color = VaultTextPrimary,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AssistChip(
                        onClick = viewModel::toggleWatched,
                        label = { Text(if (currentPost.isWatched) "Watched" else "Mark Watched") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (currentPost.isWatched) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = if (currentPost.isWatched) VaultGreen else VaultTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                    AssistChip(
                        onClick = viewModel::toggleBookmarked,
                        label = { Text(if (currentPost.isBookmarked) "Bookmarked" else "Bookmark") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (currentPost.isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = null,
                                tint = if (currentPost.isBookmarked) VaultAmber else VaultTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = VaultBorder)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Personal Notes (${notes.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = VaultTextSecondary,
                )
            }

            if (notes.isEmpty()) {
                item(key = "empty_notes") {
                    Text(
                        text = if (currentPost.postType == PostType.VIDEO) {
                            "No notes yet. Tap \"+ Add Note at Current Time\" below to pin thoughts to exact video moments."
                        } else {
                            "No personal notes yet. Add one below."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = VaultTextMuted,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            } else {
                val topLevelNotes = notes.filter { it.parentNoteId == null }
                val repliesByParent = notes.filter { it.parentNoteId != null }.groupBy { it.parentNoteId }

                items(topLevelNotes, key = { it.id }) { note ->
                    val replies = repliesByParent[note.id].orEmpty()
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NoteItemCard(
                            note = note,
                            isReply = false,
                            isVideoPost = currentPost.postType == PostType.VIDEO || currentPost.postType == PostType.AUDIO,
                            fontScale = readerFontScale,
                            lineSpacing = readerLineSpacing,
                            onTimestampClick = { ts ->
                                val targetFile = videoFile ?: return@NoteItemCard
                                if (playbackState.activePostId == currentPost.id && videoController.player != null) {
                                    videoController.seekTo(ts)
                                    if (!playbackState.isPlaying) {
                                        videoController.togglePlayPause()
                                    }
                                } else {
                                    videoController.playPost(
                                        postId = currentPost.id,
                                        videoFile = targetFile,
                                        fallbackDurationMs = currentPost.videoDurationMs,
                                        startPositionMs = ts,
                                    )
                                }
                            },
                            onReplyClick = {
                                attachedTimestampMs = null
                                replyingToNote = note
                            },
                            onDeleteClick = {
                                if (replyingToNote?.id == note.id) replyingToNote = null
                                viewModel.deleteNote(note.id)
                            },
                        )

                        if (replies.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                replies.forEach { reply ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Min),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .fillMaxHeight()
                                                .padding(vertical = 4.dp)
                                                .background(VaultPrimary.copy(alpha = 0.45f)),
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        NoteItemCard(
                                            note = reply,
                                            isReply = true,
                                            isVideoPost = false,
                                            fontScale = readerFontScale,
                                            lineSpacing = readerLineSpacing,
                                            onTimestampClick = {},
                                            onReplyClick = null,
                                            onDeleteClick = { viewModel.deleteNote(reply.id) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (relatedPosts.isNotEmpty()) {
                item(key = "related_header") {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = VaultBorder)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Related Posts",
                        style = MaterialTheme.typography.titleSmall,
                        color = VaultTextSecondary,
                    )
                }
                items(relatedPosts, key = { "rel_${it.id}" }) { rel ->
                    Surface(
                        color = VaultSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, VaultBorder.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (playbackState.activePostId != rel.id) videoController.stopAndRelease()
                                onOpenRelatedPost(rel.id)
                            },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                CommunityPill(
                                    name = rel.communityName,
                                    accentColorHex = rel.communityColorHex,
                                    avatarFile = viewModel.resolveMediaFile(rel.communityAvatarPath),
                                )
                                if (!rel.flairLabel.isNullOrBlank()) {
                                    FlairChip(label = rel.flairLabel, colorHex = rel.flairColorHex ?: "#5E9EFF")
                                }
                            }
                            val titleText = rel.title.ifBlank {
                                when (rel.postType) {
                                    PostType.VIDEO -> "Video Post"
                                    PostType.AUDIO -> "Audio Post"
                                    PostType.IMAGE -> "Photo Post"
                                    PostType.LINK -> rel.domainBadge ?: "Link Post"
                                    PostType.TEXT -> "Text Post"
                                }
                            }
                            MarkdownTitleText(
                                text = titleText,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCollectionDialog) {
        CollectionPickerDialog(
            collections = collections,
            initialSelectedIds = assignedCollectionIds.toSet(),
            onCreateCollection = { name, cb -> viewModel.createCollection(name, cb) },
            onSave = { selected ->
                viewModel.setPostCollections(selected)
                showCollectionDialog = false
                Toast.makeText(context, "Updated collections.", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showCollectionDialog = false },
        )
    }

    if (showMoveCommunityDialog) {
        post?.let { current ->
            BulkMoveCommunityDialog(
                communities = communities,
                selectedCount = 1,
                title = "Move to Community",
                currentCommunityId = current.communityId,
                onSelect = { targetCommunityId ->
                    viewModel.moveToCommunity(targetCommunityId)
                    showMoveCommunityDialog = false
                    Toast.makeText(context, "Moved post.", Toast.LENGTH_SHORT).show()
                },
                onDismiss = { showMoveCommunityDialog = false },
            )
        }
    }

    if (showMediaInfo) {
        post?.let { current ->
            MediaInfoBottomSheet(
                post = current,
                mediaItems = effectiveMedia,
                resolveMediaFile = viewModel::resolveMediaFile,
                onDismiss = { showMediaInfo = false },
            )
        }
    }

    if (showDeletePostDialog) {
        ConfirmActionDialog(
            title = "Move post to Trash?",
            message = "This moves the post to Recently Deleted. You can restore it or delete it permanently from Settings → Recently Deleted.",
            confirmText = "Move to Trash",
            isDestructive = true,
            onConfirm = {
                showDeletePostDialog = false
                videoController.stopAndRelease()
                viewModel.deletePost(onDeleted = onBack)
            },
            onDismiss = { showDeletePostDialog = false },
        )
    }
}

@Composable
private fun NoteItemCard(
    note: PostNoteEntity,
    isReply: Boolean,
    isVideoPost: Boolean,
    fontScale: ReaderFontScale = ReaderFontScale.NORMAL,
    lineSpacing: ReaderLineSpacing = ReaderLineSpacing.NORMAL,
    onTimestampClick: (Long) -> Unit,
    onReplyClick: (() -> Unit)?,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (isReply) VaultSurfaceVariant else VaultSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, VaultBorder.copy(alpha = if (isReply) 0.5f else 0.7f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (note.videoTimestampMs != null && isVideoPost) {
                        Surface(
                            color = VaultPrimary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onTimestampClick(note.videoTimestampMs) },
                        ) {
                            Text(
                                text = "[${FormatUtils.formatDuration(note.videoTimestampMs)}]",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = VaultPrimary,
                                    fontWeight = FontWeight.Bold,
                                ),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = FormatUtils.formatRelativeTime(note.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = VaultTextMuted,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isReply && onReplyClick != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onReplyClick)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Reply,
                                contentDescription = "Reply",
                                tint = VaultTextSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Reply",
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultTextSecondary,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete note",
                            tint = VaultTextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
            val baseNote = MaterialTheme.typography.bodyLarge
            MarkdownText(
                text = note.content,
                style = baseNote.copy(
                    fontSize = baseNote.fontSize * fontScale.multiplier,
                    lineHeight = baseNote.fontSize * fontScale.multiplier * lineSpacing.multiplier,
                ),
                color = VaultTextPrimary,
            )
        }
    }
}
