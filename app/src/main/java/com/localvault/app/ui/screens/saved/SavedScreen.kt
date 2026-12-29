package com.localvault.app.ui.screens.saved

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.localvault.app.data.local.db.CommunityEntity
import com.localvault.app.data.local.db.FlairEntity
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostLinkEntity
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.local.db.SortOrder
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.ui.components.BulkChangeFlairDialog
import com.localvault.app.ui.components.BulkMoveCommunityDialog
import com.localvault.app.ui.components.BulkSelectionTopBar
import com.localvault.app.ui.components.ConfirmActionDialog
import com.localvault.app.ui.components.EmptyVaultState
import com.localvault.app.ui.components.FeedVideoController
import com.localvault.app.ui.components.LocalThumbnailCache
import com.localvault.app.ui.components.MediaInfoBottomSheet
import com.localvault.app.ui.components.MediaThumbnailGrid
import com.localvault.app.ui.components.PostCard
import com.localvault.app.ui.components.VaultMediaExporter
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultTextPrimary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class SavedViewModel(
    private val repository: VaultRepository,
) : ViewModel() {
    val listState = LazyListState()
    val gridState = LazyStaggeredGridState()

    private val _isGridView = MutableStateFlow(false)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    fun toggleGridView() {
        _isGridView.value = !_isGridView.value
    }

    private val _onlyUnwatched = MutableStateFlow(true)
    val onlyUnwatched: StateFlow<Boolean> = _onlyUnwatched.asStateFlow()

    val posts: StateFlow<List<PostCardItem>> = _onlyUnwatched
        .flatMapLatest { unwatched ->
            repository.observeFeed(
                searchQuery = "",
                communityId = null,
                flairId = null,
                onlyBookmarked = true,
                onlyUnwatched = unwatched,
                sortOrder = SortOrder.NEWEST,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allUnwatchedPosts: StateFlow<List<PostCardItem>> = repository.observeFeed(
        searchQuery = "",
        communityId = null,
        flairId = null,
        onlyBookmarked = false,
        onlyUnwatched = true,
        sortOrder = SortOrder.NEWEST,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mediaMap: StateFlow<Map<Long, List<PostMediaEntity>>> = repository.observeAllPostMediaMap()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val linksMap: StateFlow<Map<Long, List<PostLinkEntity>>> = repository.observeAllPostLinksMap()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val communities: StateFlow<List<CommunityEntity>> = repository.observeCommunities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val flairs: StateFlow<List<FlairEntity>> = repository.observeAllFlairs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun effectiveMediaList(post: PostCardItem, map: Map<Long, List<PostMediaEntity>>): List<PostMediaEntity> =
        repository.effectiveMediaList(post, map)

    fun effectiveLinksList(post: PostCardItem, map: Map<Long, List<PostLinkEntity>>): List<PostLinkEntity> =
        repository.effectiveLinksList(post, map)

    fun setOnlyUnwatched(onlyUnwatched: Boolean) {
        _onlyUnwatched.value = onlyUnwatched
    }

    fun toggleWatched(post: PostCardItem) {
        viewModelScope.launch { repository.setWatched(post.id, !post.isWatched) }
    }

    fun toggleBookmarked(post: PostCardItem) {
        viewModelScope.launch { repository.setBookmarked(post.id, !post.isBookmarked) }
    }

    fun togglePinned(post: PostCardItem) {
        viewModelScope.launch { repository.setPinned(post.id, !post.isPinned) }
    }

    fun deletePost(postId: Long) {
        viewModelScope.launch { repository.deletePost(postId) }
    }

    fun bulkMoveToCommunity(postIds: Set<Long>, communityId: Long) {
        viewModelScope.launch { repository.bulkMoveToCommunity(postIds, communityId) }
    }

    fun movePostToCommunity(postId: Long, communityId: Long) {
        viewModelScope.launch { repository.movePostToCommunity(postId, communityId) }
    }

    fun resetVideoThumbnail(postId: Long, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val result = repository.resetVideoThumbnail(postId)
            result.onSuccess { relPath ->
                repository.resolveMediaFile(relPath)?.let { LocalThumbnailCache.evictByPath(it.absolutePath) }
                    ?: LocalThumbnailCache.clear()
            }
            onResult(result)
        }
    }

    fun bulkSetFlair(postIds: Set<Long>, flairId: Long?) {
        viewModelScope.launch { repository.bulkSetFlair(postIds, flairId) }
    }

    fun bulkSetWatched(postIds: Set<Long>, isWatched: Boolean) {
        viewModelScope.launch { repository.bulkSetWatched(postIds, isWatched) }
    }

    fun bulkSetBookmarked(postIds: Set<Long>, isBookmarked: Boolean) {
        viewModelScope.launch { repository.bulkSetBookmarked(postIds, isBookmarked) }
    }

    fun bulkDeletePosts(postIds: Set<Long>) {
        viewModelScope.launch { repository.bulkDeletePosts(postIds) }
    }

    fun resolveMediaFile(relativePath: String?) = repository.resolveMediaFile(relativePath)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(
    viewModel: SavedViewModel,
    sharedVideoController: FeedVideoController,
    scrollToTopTrigger: Int = 0,
    onOpenPost: (Long) -> Unit,
    onEditPost: (Long) -> Unit,
    onTrimVideo: (Long) -> Unit = {},
    mediaExporter: VaultMediaExporter,
    onOpenFullscreen: (postId: Long, positionMs: Long, speed: Float, muted: Boolean) -> Unit,
    onOpenCommunity: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = viewModel.listState
    val gridState = viewModel.gridState
    val isGridView by viewModel.isGridView.collectAsState()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val onlyUnwatched by viewModel.onlyUnwatched.collectAsState()
    val posts by viewModel.posts.collectAsState()
    val allUnwatchedPosts by viewModel.allUnwatchedPosts.collectAsState()
    val mediaMap by viewModel.mediaMap.collectAsState()
    val linksMap by viewModel.linksMap.collectAsState()
    val communities by viewModel.communities.collectAsState()
    val flairs by viewModel.flairs.collectAsState()
    var pendingDelete by remember { mutableStateOf<PostCardItem?>(null) }
    var pendingMediaInfo by remember { mutableStateOf<PostCardItem?>(null) }
    var pendingMovePost by remember { mutableStateOf<PostCardItem?>(null) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showBulkMoveDialog by remember { mutableStateOf(false) }
    var showBulkFlairDialog by remember { mutableStateOf(false) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    val selectionMode = selectedIds.isNotEmpty()

    BackHandler(enabled = selectionMode) {
        selectedIds = emptySet()
    }

    val videoController = sharedVideoController
    val playbackState by videoController.state.collectAsState()

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            listState.animateScrollToItem(0)
        }
    }

    // Note: Do NOT stop playback on NavBackStackEntry ON_STOP (fires during navigation pushes/pops).
    // Real app backgrounding is handled by ProcessLifecycleOwner in LocalVaultApp.kt.

    LaunchedEffect(listState, playbackState.activePostId, lifecycleOwner) {
        val activeId = playbackState.activePostId ?: return@LaunchedEffect
        snapshotFlow {
            val isVisibleScreen = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            val visible = listState.layoutInfo.visibleItemsInfo
            !isVisibleScreen || visible.isEmpty() || visible.any { it.key == activeId }
        }
            .distinctUntilChanged()
            .collect { isVisible ->
                if (!isVisible) {
                    videoController.stopAndRelease()
                }
            }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = VaultBackground,
        topBar = {
            if (selectionMode) {
                BulkSelectionTopBar(
                    selectedCount = selectedIds.size,
                    allSelected = posts.isNotEmpty() && selectedIds.size == posts.size,
                    onClose = { selectedIds = emptySet() },
                    onSelectAllToggle = {
                        selectedIds = if (selectedIds.size == posts.size) emptySet() else posts.map { it.id }.toSet()
                    },
                    onMoveToCommunity = { showBulkMoveDialog = true },
                    onChangeFlair = { showBulkFlairDialog = true },
                    onMarkWatched = { watched ->
                        viewModel.bulkSetWatched(selectedIds, watched)
                        selectedIds = emptySet()
                    },
                    onSetBookmarked = { bookmarked ->
                        viewModel.bulkSetBookmarked(selectedIds, bookmarked)
                        selectedIds = emptySet()
                    },
                    onDeleteSelected = { showBulkDeleteDialog = true },
                )
            } else {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = VaultBackground,
                    scrolledContainerColor = com.localvault.app.ui.theme.VaultSurface,
                    titleContentColor = VaultTextPrimary,
                ),
                title = { Text("Watch Later", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(
                        onClick = {
                            videoController.stopAndRelease()
                            viewModel.toggleGridView()
                        },
                    ) {
                        Icon(
                            imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view",
                        )
                    }
                    IconButton(
                        onClick = {
                            val bookmarkedUnwatched = posts.filter { !it.isWatched }.randomOrNull()
                            if (bookmarkedUnwatched != null) {
                                videoController.stopAndRelease()
                                onOpenPost(bookmarkedUnwatched.id)
                            } else {
                                val vaultUnwatched = allUnwatchedPosts.randomOrNull()
                                if (vaultUnwatched != null) {
                                    videoController.stopAndRelease()
                                    onOpenPost(vaultUnwatched.id)
                                    onShowMessage("Opened random unwatched post")
                                } else {
                                    onShowMessage("All caught up!")
                                }
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Pick random unwatched post")
                    }
                    IconButton(
                        onClick = {
                            videoController.stopAndRelease()
                            onOpenSettings()
                        },
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                },
            )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = onlyUnwatched,
                        onClick = { viewModel.setOnlyUnwatched(true) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) {
                        Text("Unwatched")
                    }
                    SegmentedButton(
                        selected = !onlyUnwatched,
                        onClick = { viewModel.setOnlyUnwatched(false) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) {
                        Text("All Saved")
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = com.localvault.app.ui.theme.VaultSurfaceVariant)

            if (posts.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyVaultState(
                        icon = Icons.Rounded.Bookmarks,
                        title = if (onlyUnwatched) "All caught up!" else "No saved posts yet",
                        subtitle = if (onlyUnwatched) {
                            "No unwatched bookmarked posts remain. Switch to \"All Saved\" to review watched items."
                        } else {
                            "Bookmark any post from your feed to keep it in your Watch Later queue."
                        },
                    )
                }
            } else if (isGridView) {
                MediaThumbnailGrid(
                    posts = posts,
                    mediaMap = mediaMap,
                    effectiveMediaList = viewModel::effectiveMediaList,
                    resolveMediaFile = viewModel::resolveMediaFile,
                    selectionMode = selectionMode,
                    selectedIds = selectedIds,
                    gridState = gridState,
                    onPostClick = { post ->
                        if (selectionMode) {
                            selectedIds = if (post.id in selectedIds) selectedIds - post.id else selectedIds + post.id
                        } else {
                            videoController.stopAndRelease()
                            onOpenPost(post.id)
                        }
                    },
                    onPostLongClick = { post ->
                        videoController.stopAndRelease()
                        selectedIds = if (post.id in selectedIds) selectedIds - post.id else selectedIds + post.id
                    },
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    items(posts, key = { it.id }) { post ->
                        val postMedia = remember(post.id, mediaMap) {
                            viewModel.effectiveMediaList(post, mediaMap)
                        }
                        val postLinks = remember(post.id, linksMap) {
                            viewModel.effectiveLinksList(post, linksMap)
                        }
                        PostCard(
                            post = post,
                            videoFile = if (post.postType == PostType.VIDEO) {
                                viewModel.resolveMediaFile(post.localVideoPath)
                            } else {
                                null
                            },
                            thumbnailFile = if (post.postType == PostType.VIDEO) {
                                viewModel.resolveMediaFile(post.thumbnailPath)
                            } else {
                                null
                            },
                            mediaItems = postMedia,
                            links = postLinks,
                            resolveMediaFile = viewModel::resolveMediaFile,
                            videoController = videoController,
                            playbackState = playbackState,
                            onOpenDetail = {
                                if (selectionMode) {
                                    selectedIds = if (post.id in selectedIds) selectedIds - post.id else selectedIds + post.id
                                } else {
                                    if (playbackState.activePostId != post.id) {
                                        videoController.stopAndRelease()
                                    }
                                    onOpenPost(post.id)
                                }
                            },
                            onOpenFullscreen = { pos, speed, muted ->
                                onOpenFullscreen(post.id, pos, speed, muted)
                            },
                            onToggleWatched = { viewModel.toggleWatched(post) },
                            onToggleBookmarked = { viewModel.toggleBookmarked(post) },
                            onTogglePinned = { viewModel.togglePinned(post) },
                            onTrimVideo = {
                                videoController.stopAndRelease()
                                onTrimVideo(post.id)
                            },
                            onResetThumbnail = {
                                viewModel.resetVideoThumbnail(post.id) { result ->
                                    result.onSuccess {
                                        Toast.makeText(context, "Thumbnail reset to default.", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Failed to reset thumbnail.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onMoveToCommunity = { pendingMovePost = post },
                            selectionMode = selectionMode,
                            isSelected = post.id in selectedIds,
                            onLongClick = {
                                videoController.stopAndRelease()
                                selectedIds = if (post.id in selectedIds) selectedIds - post.id else selectedIds + post.id
                            },
                            onEdit = {
                                videoController.stopAndRelease()
                                onEditPost(post.id)
                            },
                            onDelete = { pendingDelete = post },
                            onSaveToDevice = { mediaExporter.saveSinglePost(post) },
                            onSaveCurrentImage = { media, index ->
                                mediaExporter.saveMediaItem(post.title, media, index)
                            },
                            onSaveAllImagesAsZip = { items ->
                                mediaExporter.saveGalleryZip(post.title, items)
                            },
                            onShowMediaInfo = { pendingMediaInfo = post },
                            onCommunityClick = {
                                videoController.stopAndRelease()
                                onOpenCommunity(post.communityId)
                            },
                        )
                    }
                }
            }
        }
    }

    pendingMovePost?.let { post ->
        BulkMoveCommunityDialog(
            communities = communities,
            selectedCount = 1,
            title = "Move to Community",
            currentCommunityId = post.communityId,
            onSelect = { targetCommunityId ->
                viewModel.movePostToCommunity(post.id, targetCommunityId)
                pendingMovePost = null
                Toast.makeText(context, "Moved post.", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingMovePost = null },
        )
    }

    pendingMediaInfo?.let { post ->
        val postMedia = remember(post.id, mediaMap) {
            viewModel.effectiveMediaList(post, mediaMap)
        }
        MediaInfoBottomSheet(
            post = post,
            mediaItems = postMedia,
            resolveMediaFile = viewModel::resolveMediaFile,
            onDismiss = { pendingMediaInfo = null },
        )
    }

    pendingDelete?.let { post ->
        val label = if (post.title.isNotBlank()) "\"${post.title}\"" else "This post"
        ConfirmActionDialog(
            title = "Move post to Trash?",
            message = "$label will be moved to Recently Deleted. You can restore it or delete it permanently from Settings → Recently Deleted.",
            confirmText = "Move to Trash",
            isDestructive = true,
            onConfirm = {
                if (playbackState.activePostId == post.id) {
                    videoController.stopAndRelease()
                }
                viewModel.deletePost(post.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }

    if (showBulkMoveDialog) {
        BulkMoveCommunityDialog(
            communities = communities,
            selectedCount = selectedIds.size,
            onSelect = { targetCommunityId ->
                viewModel.bulkMoveToCommunity(selectedIds, targetCommunityId)
                selectedIds = emptySet()
                showBulkMoveDialog = false
            },
            onDismiss = { showBulkMoveDialog = false },
        )
    }

    if (showBulkFlairDialog) {
        val selectedPosts = posts.filter { it.id in selectedIds }
        val commonCommunityId = selectedPosts.map { it.communityId }.distinct().singleOrNull()
        val flairChoices = if (commonCommunityId != null) {
            flairs.filter { it.communityId == commonCommunityId }
        } else {
            flairs
        }
        BulkChangeFlairDialog(
            flairs = flairChoices,
            selectedCount = selectedIds.size,
            onSelect = { flairId ->
                viewModel.bulkSetFlair(selectedIds, flairId)
                selectedIds = emptySet()
                showBulkFlairDialog = false
            },
            onDismiss = { showBulkFlairDialog = false },
        )
    }

    if (showBulkDeleteDialog) {
        ConfirmActionDialog(
            title = "Move ${selectedIds.size} post(s) to Trash?",
            message = "Selected posts will be moved to Recently Deleted. You can restore them or permanently erase them from Settings → Recently Deleted.",
            confirmText = "Move to Trash",
            isDestructive = true,
            onConfirm = {
                if (playbackState.activePostId in selectedIds) {
                    videoController.stopAndRelease()
                }
                viewModel.bulkDeletePosts(selectedIds)
                selectedIds = emptySet()
                showBulkDeleteDialog = false
            },
            onDismiss = { showBulkDeleteDialog = false },
        )
    }
}
