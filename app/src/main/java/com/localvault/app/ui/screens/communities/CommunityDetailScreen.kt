package com.localvault.app.ui.screens.communities

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.localvault.app.data.local.db.SavedCollectionEntity
import com.localvault.app.data.local.db.SortOrder
import com.localvault.app.data.repository.BackupRepository
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.components.BulkChangeFlairDialog
import com.localvault.app.ui.components.BulkMoveCommunityDialog
import com.localvault.app.ui.components.BulkSelectionTopBar
import com.localvault.app.ui.components.CollectionPickerDialog
import com.localvault.app.ui.components.ColorPickerRow
import com.localvault.app.ui.components.ConfirmActionDialog
import com.localvault.app.ui.components.EmptyVaultState
import com.localvault.app.ui.components.FeedVideoController
import com.localvault.app.ui.components.FlairChip
import com.localvault.app.ui.components.LocalThumbnailCache
import com.localvault.app.ui.components.MediaInfoBottomSheet
import com.localvault.app.ui.components.MediaThumbnailGrid
import com.localvault.app.ui.components.PostCard
import com.localvault.app.ui.components.PostTypeFilterPill
import com.localvault.app.ui.components.VaultMediaExporter
import com.localvault.app.ui.components.VaultMediaImage
import com.localvault.app.ui.theme.PresetAccentColors
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultError
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CommunityDetailViewModel(
    private val communityId: Long,
    private val repository: VaultRepository,
    private val backupRepository: BackupRepository,
) : ViewModel() {
    val listState = LazyListState()
    val gridState = LazyStaggeredGridState()

    private val _isGridView = MutableStateFlow(false)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    fun toggleGridView() {
        _isGridView.value = !_isGridView.value
    }

    val community: StateFlow<CommunityEntity?> = repository.observeCommunity(communityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val flairs: StateFlow<List<FlairEntity>> = repository.observeFlairsByCommunity(communityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val communities: StateFlow<List<CommunityEntity>> = repository.observeCommunities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedFlairId = MutableStateFlow<Long?>(null)
    val selectedFlairId: StateFlow<Long?> = _selectedFlairId.asStateFlow()

    private val _selectedPostType = MutableStateFlow<PostType?>(null)
    val selectedPostType: StateFlow<PostType?> = _selectedPostType.asStateFlow()

    val posts: StateFlow<List<PostCardItem>> = combine(_selectedFlairId, _selectedPostType) { flairId, postType ->
        flairId to postType
    }
        .flatMapLatest { (flairId, postType) ->
            repository.observeFeed(
                searchQuery = "",
                communityId = communityId,
                flairId = flairId,
                onlyBookmarked = false,
                onlyUnwatched = false,
                sortOrder = SortOrder.NEWEST,
                postType = postType,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mediaMap: StateFlow<Map<Long, List<PostMediaEntity>>> = repository.observeAllPostMediaMap()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val linksMap: StateFlow<Map<Long, List<PostLinkEntity>>> = repository.observeAllPostLinksMap()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val collections: StateFlow<List<SavedCollectionEntity>> = repository.observeSavedCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun observeCollectionIdsForPost(postId: Long) = repository.observeCollectionIdsForPost(postId)

    fun createCollection(name: String, onCreated: (Long?) -> Unit) {
        viewModelScope.launch { onCreated(runCatching { repository.createSavedCollection(name) }.getOrNull()) }
    }

    fun setPostCollections(postId: Long, ids: Set<Long>) {
        viewModelScope.launch { repository.setPostCollections(postId, ids) }
    }

    fun effectiveMediaList(post: PostCardItem, map: Map<Long, List<PostMediaEntity>>): List<PostMediaEntity> =
        repository.effectiveMediaList(post, map)

    fun effectiveLinksList(post: PostCardItem, map: Map<Long, List<PostLinkEntity>>): List<PostLinkEntity> =
        repository.effectiveLinksList(post, map)

    fun selectFlair(flairId: Long?) {
        _selectedFlairId.value = if (_selectedFlairId.value == flairId) null else flairId
    }

    fun selectPostType(type: PostType?) {
        _selectedPostType.value = type
    }

    fun bulkMoveToCommunity(postIds: Set<Long>, targetCommunityId: Long) {
        viewModelScope.launch { repository.bulkMoveToCommunity(postIds, targetCommunityId) }
    }

    fun movePostToCommunity(postId: Long, targetCommunityId: Long) {
        viewModelScope.launch { repository.movePostToCommunity(postId, targetCommunityId) }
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

    fun addFlair(label: String, colorHex: String, onResult: (Result<Long>) -> Unit) {
        viewModelScope.launch {
            onResult(runCatching { repository.createFlair(communityId, label, colorHex) })
        }
    }

    fun updateFlair(flair: FlairEntity, label: String, colorHex: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            onResult(runCatching { repository.updateFlair(flair, label, colorHex) })
        }
    }

    fun deleteFlair(flairId: Long) {
        viewModelScope.launch {
            if (_selectedFlairId.value == flairId) {
                _selectedFlairId.value = null
            }
            repository.deleteFlair(flairId)
        }
    }

    fun updateCommunity(
        name: String,
        desc: String,
        colorHex: String,
        isDecoyVisible: Boolean,
        avatarUri: Uri?,
        removeAvatar: Boolean,
        bannerUri: Uri?,
        removeBanner: Boolean,
        onResult: (Result<Unit>) -> Unit,
    ) {
        val current = community.value ?: return
        viewModelScope.launch {
            onResult(
                runCatching {
                    repository.updateCommunity(
                        current,
                        name,
                        desc,
                        colorHex,
                        isDecoyVisible,
                        avatarUri,
                        removeAvatar,
                        bannerUri,
                        removeBanner,
                    )
                },
            )
        }
    }

    fun toggleCommunityPinned() {
        val current = community.value ?: return
        viewModelScope.launch {
            repository.setCommunityPinned(current.id, !current.isPinned)
        }
    }

    fun exportCommunity(destinationUri: Uri, onDone: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { backupRepository.exportCommunityToZip(communityId, destinationUri) }
                .onSuccess { summary ->
                    onDone("Exported community + ${summary.mediaFileCount} media file(s) (${FormatUtils.formatBytes(summary.totalBytes)}).")
                }
                .onFailure { err ->
                    onDone("Export failed: ${err.message ?: "Unknown error"}")
                }
        }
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

    fun resolveMediaFile(relativePath: String?) = repository.resolveMediaFile(relativePath)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityDetailScreen(
    viewModel: CommunityDetailViewModel,
    sharedVideoController: FeedVideoController,
    isDecoyMode: Boolean,
    onBack: () -> Unit,
    onOpenPost: (Long) -> Unit,
    onEditPost: (Long) -> Unit,
    onTrimVideo: (Long) -> Unit = {},
    mediaExporter: VaultMediaExporter,
    onOpenSwipePosts: (communityId: Long, flairId: Long?) -> Unit,
    onOpenFullscreen: (postId: Long, positionMs: Long, speed: Float, muted: Boolean) -> Unit,
    onPanicLock: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = viewModel.listState
    val gridState = viewModel.gridState
    val isGridView by viewModel.isGridView.collectAsState()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val community by viewModel.community.collectAsState()
    val allCommunities by viewModel.communities.collectAsState()
    val flairs by viewModel.flairs.collectAsState()
    val selectedFlairId by viewModel.selectedFlairId.collectAsState()
    val selectedPostType by viewModel.selectedPostType.collectAsState()
    val posts by viewModel.posts.collectAsState()
    val mediaMap by viewModel.mediaMap.collectAsState()
    val linksMap by viewModel.linksMap.collectAsState()
    val collections by viewModel.collections.collectAsState()

    var showFlairsDialog by remember { mutableStateOf(false) }
    var showEditCommunityDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var pendingDeletePost by remember { mutableStateOf<PostCardItem?>(null) }
    var pendingMediaInfo by remember { mutableStateOf<PostCardItem?>(null) }
    var pendingMovePost by remember { mutableStateOf<PostCardItem?>(null) }
    var pendingCollectionPost by remember { mutableStateOf<PostCardItem?>(null) }

    val exportCommunityLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            Toast.makeText(context, "Exporting community…", Toast.LENGTH_SHORT).show()
            viewModel.exportCommunity(uri) { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }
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
                if (!isVisible) videoController.stopAndRelease()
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
                    scrolledContainerColor = VaultSurface,
                    titleContentColor = VaultTextPrimary,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    val avatarFile = remember(community?.avatarPath) {
                        viewModel.resolveMediaFile(community?.avatarPath)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (avatarFile != null && avatarFile.exists()) {
                            VaultMediaImage(
                                file = avatarFile,
                                mimeType = null,
                                contentDescription = community?.name,
                                contentScale = ContentScale.Crop,
                                showGifBadge = false,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape),
                            )
                        }
                        Text(
                            text = community?.let { FormatUtils.formatCommunityName(it.name) } ?: "Community",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                },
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
                            val pool = posts.filter { !it.isWatched }.ifEmpty { posts }
                            val chosen = pool.randomOrNull()
                            if (chosen != null) {
                                if (playbackState.activePostId != chosen.id) {
                                    videoController.stopAndRelease()
                                }
                                onOpenPost(chosen.id)
                            } else {
                                Toast.makeText(context, "No posts in this community yet.", Toast.LENGTH_SHORT).show()
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Open random post")
                    }
                    community?.let { current ->
                        IconButton(
                            onClick = {
                                videoController.stopAndRelease()
                                onOpenSwipePosts(current.id, selectedFlairId)
                            },
                        ) {
                            Icon(Icons.Rounded.SmartDisplay, contentDescription = "Swipe Posts")
                        }
                    }
                    IconButton(
                        onClick = {
                            videoController.stopAndRelease()
                            onPanicLock()
                        },
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Panic lock vault")
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Community options")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            community?.let { current ->
                                DropdownMenuItem(
                                    text = { Text(if (current.isPinned) "Unpin Community" else "Pin Community") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.PushPin,
                                            contentDescription = null,
                                            tint = if (current.isPinned) VaultGreen else VaultTextSecondary,
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        viewModel.toggleCommunityPinned()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Export Community (.zip)") },
                                    leadingIcon = { Icon(Icons.Rounded.Upload, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        val safeName = current.name.replace(Regex("[^a-zA-Z0-9_-]+"), "_").ifBlank { "community" }
                                        exportCommunityLauncher.launch("local_vault_${safeName}.zip")
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Manage Flairs") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showFlairsDialog = true
                                },
                            )
                            if (community != null) {
                                DropdownMenuItem(
                                    text = { Text("Edit Community") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        showEditCommunityDialog = true
                                    },
                                )
                            }
                        }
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
            community?.let { current ->
                val bannerFile = remember(current.bannerPath) {
                    viewModel.resolveMediaFile(current.bannerPath)
                }
                val avatarFile = remember(current.avatarPath) {
                    viewModel.resolveMediaFile(current.avatarPath)
                }
                val accent = FormatUtils.parseColorOrDefault(current.accentColorHex)
                val collapseFraction = scrollBehavior.state.collapsedFraction.coerceIn(0f, 1f)
                val bannerHeight = 120.dp * (1f - collapseFraction)
                val unwatchedCount = posts.count { !it.isWatched }

                if (bannerHeight > 1.dp) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bannerHeight)
                            .clipToBounds()
                            .graphicsLayer { alpha = (1f - collapseFraction * 1.25f).coerceIn(0f, 1f) },
                    ) {
                        if (bannerFile != null && bannerFile.exists()) {
                            VaultMediaImage(
                                file = bannerFile,
                                mimeType = null,
                                contentDescription = "${current.name} banner",
                                contentScale = ContentScale.Crop,
                                showGifBadge = false,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                accent.copy(alpha = 0.42f),
                                                accent.copy(alpha = 0.16f),
                                                VaultBackground,
                                            ),
                                        ),
                                    ),
                            )
                        }

                        // Smooth dark bottom scrim behind DP, title, and stats
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.12f),
                                            Color.Black.copy(alpha = 0.48f),
                                            VaultBackground.copy(alpha = 0.94f),
                                        ),
                                    ),
                                ),
                        )

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (avatarFile != null && avatarFile.exists()) {
                                VaultMediaImage(
                                    file = avatarFile,
                                    mimeType = null,
                                    contentDescription = current.name,
                                    contentScale = ContentScale.Crop,
                                    showGifBadge = false,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.24f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "r/",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            color = accent,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = FormatUtils.formatCommunityName(current.name),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (current.description.isNotBlank()) {
                                    Text(
                                        text = current.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = VaultTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                val createdLabel = remember(current.createdAt) {
                                    java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault())
                                        .format(java.util.Date(current.createdAt))
                                }
                                Text(
                                    text = "${posts.size} post${if (posts.size == 1) "" else "s"} • $unwatchedCount unwatched • Created $createdLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VaultTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PostTypeFilterPill(
                    selectedType = selectedPostType,
                    onSelect = viewModel::selectPostType,
                )
                if (flairs.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items(flairs, key = { it.id }) { flair ->
                            FlairChip(
                                label = flair.label,
                                colorHex = flair.colorHex,
                                selected = selectedFlairId == flair.id,
                                onClick = { viewModel.selectFlair(flair.id) },
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = com.localvault.app.ui.theme.VaultSurfaceVariant)

            if (posts.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyVaultState(
                        icon = Icons.Rounded.Inbox,
                        title = "No posts here yet",
                        subtitle = "Tap + Create below to save a video, photo, link, or note into this community.",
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
                            onAddToCollection = { pendingCollectionPost = post },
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
                            onDelete = { pendingDeletePost = post },
                            onSaveToDevice = { mediaExporter.saveSinglePost(post) },
                            onSaveCurrentImage = { media, index ->
                                mediaExporter.saveMediaItem(post.title, media, index)
                            },
                            onSaveAllImagesAsZip = { items ->
                                mediaExporter.saveGalleryZip(post.title, items)
                            },
                            onShowMediaInfo = { pendingMediaInfo = post },
                        )
                    }
                }
            }
        }
    }

    if (showFlairsDialog) {
        ManageFlairsDialog(
            flairs = flairs,
            onDismiss = { showFlairsDialog = false },
            onAdd = { label, color ->
                viewModel.addFlair(label, color) { result ->
                    result.onFailure {
                        Toast.makeText(context, it.message ?: "Flair already exists.", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDelete = { viewModel.deleteFlair(it.id) },
        )
    }

    if (showEditCommunityDialog) {
        community?.let { current ->
            CommunityEditorDialog(
                title = "Edit Community",
                initialName = current.name,
                initialDescription = current.description,
                initialColorHex = current.accentColorHex,
                initialAvatarFile = viewModel.resolveMediaFile(current.avatarPath),
                initialBannerFile = viewModel.resolveMediaFile(current.bannerPath),
                initialDecoyVisible = current.isDecoyVisible,
                showDecoyToggle = !isDecoyMode,
                confirmLabel = "Save",
                onDismiss = { showEditCommunityDialog = false },
                onSave = { name, desc, color, decoyVisible, avatarUri, removeAvatar, bannerUri, removeBanner ->
                    viewModel.updateCommunity(
                        name,
                        desc,
                        color,
                        decoyVisible,
                        avatarUri,
                        removeAvatar,
                        bannerUri,
                        removeBanner,
                    ) { result ->
                        result.onSuccess { showEditCommunityDialog = false }
                            .onFailure {
                                Toast.makeText(context, it.message ?: "Unable to update.", Toast.LENGTH_SHORT).show()
                            }
                    }
                },
            )
        }
    }

    pendingCollectionPost?.let { post ->
        val assignedIds by remember(post.id) { viewModel.observeCollectionIdsForPost(post.id) }
            .collectAsState(initial = emptyList())
        CollectionPickerDialog(
            collections = collections,
            initialSelectedIds = assignedIds.toSet(),
            onCreateCollection = { name, cb -> viewModel.createCollection(name, cb) },
            onSave = { selected ->
                viewModel.setPostCollections(post.id, selected)
                pendingCollectionPost = null
                Toast.makeText(context, "Updated collections.", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingCollectionPost = null },
        )
    }

    pendingMovePost?.let { post ->
        BulkMoveCommunityDialog(
            communities = allCommunities,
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

    pendingDeletePost?.let { post ->
        val label = if (post.title.isNotBlank()) "\"${post.title}\"" else "this post"
        ConfirmActionDialog(
            title = "Move post to Trash?",
            message = "This moves $label to Recently Deleted. You can restore it or delete it permanently from Settings → Recently Deleted.",
            confirmText = "Move to Trash",
            isDestructive = true,
            onConfirm = {
                if (playbackState.activePostId == post.id) videoController.stopAndRelease()
                viewModel.deletePost(post.id)
                pendingDeletePost = null
            },
            onDismiss = { pendingDeletePost = null },
        )
    }

    if (showBulkMoveDialog) {
        BulkMoveCommunityDialog(
            communities = allCommunities,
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
        BulkChangeFlairDialog(
            flairs = flairs,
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
                if (playbackState.activePostId in selectedIds) videoController.stopAndRelease()
                viewModel.bulkDeletePosts(selectedIds)
                selectedIds = emptySet()
                showBulkDeleteDialog = false
            },
            onDismiss = { showBulkDeleteDialog = false },
        )
    }
}

@Composable
private fun ManageFlairsDialog(
    flairs: List<FlairEntity>,
    onDismiss: () -> Unit,
    onAdd: (label: String, colorHex: String) -> Unit,
    onDelete: (FlairEntity) -> Unit,
) {
    var newLabel by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(PresetAccentColors[1]) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VaultSurface,
        title = { Text("Manage Flairs", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = newLabel,
                    onValueChange = { newLabel = it },
                    label = { Text("New flair label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ColorPickerRow(selectedHex = selectedColor, onSelect = { selectedColor = it })
                Button(
                    enabled = newLabel.isNotBlank(),
                    onClick = {
                        onAdd(newLabel, selectedColor)
                        newLabel = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Flair")
                }

                if (flairs.isNotEmpty()) {
                    HorizontalDivider(color = VaultBorder)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        flairs.forEach { flair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                FlairChip(label = flair.label, colorHex = flair.colorHex)
                                IconButton(
                                    onClick = { onDelete(flair) },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete flair",
                                        tint = VaultError,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "No flairs created yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VaultTextSecondary,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}
