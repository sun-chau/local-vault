package com.localvault.app.ui.screens.feed

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewHeadline
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.localvault.app.data.local.db.CommunityEntity
import com.localvault.app.data.local.db.FeedDensity
import com.localvault.app.data.local.db.FlairEntity
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostLinkEntity
import com.localvault.app.data.local.db.PostMediaEntity
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.local.db.SavedCollectionEntity
import com.localvault.app.data.local.db.SortOrder
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.security.SecurePreferences
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.components.BulkChangeFlairDialog
import com.localvault.app.ui.components.BulkMoveCommunityDialog
import com.localvault.app.ui.components.BulkSelectionTopBar
import com.localvault.app.ui.components.CollectionPickerDialog
import com.localvault.app.ui.components.CompactClassicPostRow
import com.localvault.app.ui.components.ConfirmActionDialog
import com.localvault.app.ui.components.EmptyVaultState
import com.localvault.app.ui.components.FeedVideoController
import com.localvault.app.ui.components.FlairChip
import com.localvault.app.ui.components.LocalThumbnailCache
import com.localvault.app.ui.components.MediaInfoBottomSheet
import com.localvault.app.ui.components.PostCard
import com.localvault.app.ui.components.PostTypeFilterPill
import com.localvault.app.ui.components.VaultMediaExporter
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultSurfaceVariant
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FeedFilterState(
    val searchQuery: String = "",
    val communityId: Long? = null,
    val flairId: Long? = null,
    val postType: PostType? = null,
    val sortOrder: SortOrder = SortOrder.NEWEST,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeFeedViewModel(
    private val repository: VaultRepository,
    private val securePreferences: SecurePreferences,
) : ViewModel() {
    val listState = LazyListState()

    private val _filter = MutableStateFlow(FeedFilterState())
    val filter: StateFlow<FeedFilterState> = _filter.asStateFlow()

    private val _recentSearches = MutableStateFlow(securePreferences.getRecentSearches())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private val _feedDensity = MutableStateFlow(repository.getFeedDensity())
    val feedDensity: StateFlow<FeedDensity> = _feedDensity.asStateFlow()

    fun toggleFeedDensity() {
        val next = if (_feedDensity.value == FeedDensity.CARD) FeedDensity.CLASSIC else FeedDensity.CARD
        _feedDensity.value = next
        repository.setFeedDensity(next)
    }

    val communities: StateFlow<List<CommunityEntity>> = repository.observeCommunities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val flairs: StateFlow<List<FlairEntity>> = _filter
        .flatMapLatest { state ->
            if (state.communityId != null) {
                repository.observeFlairsByCommunity(state.communityId)
            } else {
                repository.observeAllFlairs()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val posts: StateFlow<List<PostCardItem>> = _filter
        .flatMapLatest { state ->
            repository.observeFeed(
                searchQuery = state.searchQuery,
                communityId = state.communityId,
                flairId = state.flairId,
                onlyBookmarked = false,
                onlyUnwatched = false,
                sortOrder = state.sortOrder,
                postType = state.postType,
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

    fun setSearchQuery(query: String) {
        _filter.value = _filter.value.copy(searchQuery = query)
    }

    fun commitSearchQuery(query: String = _filter.value.searchQuery) {
        val cleaned = query.trim()
        if (cleaned.isNotEmpty()) {
            _recentSearches.value = securePreferences.addRecentSearch(cleaned)
        }
    }

    fun applyRecentSearch(query: String) {
        _filter.value = _filter.value.copy(searchQuery = query)
        _recentSearches.value = securePreferences.addRecentSearch(query)
    }

    fun clearRecentSearches() {
        securePreferences.clearRecentSearches()
        _recentSearches.value = emptyList()
    }

    fun selectCommunity(communityId: Long?) {
        _filter.value = _filter.value.copy(communityId = communityId, flairId = null)
    }

    fun selectFlair(flairId: Long?) {
        val current = _filter.value
        val next = if (current.flairId == flairId) null else flairId
        _filter.value = current.copy(flairId = next)
    }

    fun setSortOrder(order: SortOrder) {
        _filter.value = _filter.value.copy(sortOrder = order)
    }

    fun setPostType(type: PostType?) {
        _filter.value = _filter.value.copy(postType = type)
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
fun HomeFeedScreen(
    viewModel: HomeFeedViewModel,
    sharedVideoController: FeedVideoController,
    scrollToTopTrigger: Int = 0,
    pendingSearchTag: String? = null,
    onConsumePendingSearchTag: () -> Unit = {},
    onOpenPost: (Long) -> Unit,
    onEditPost: (Long) -> Unit,
    onTrimVideo: (Long) -> Unit = {},
    mediaExporter: VaultMediaExporter,
    onActiveCommunityChanged: (Long?) -> Unit,
    onOpenSwipePosts: (communityId: Long?, flairId: Long?, searchQuery: String, sortOrder: SortOrder) -> Unit,
    onOpenFullscreen: (postId: Long, positionMs: Long, speed: Float, muted: Boolean) -> Unit,
    onOpenCommunity: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onPanicLock: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = viewModel.listState
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val filter by viewModel.filter.collectAsState()
    val communities by viewModel.communities.collectAsState()
    val flairs by viewModel.flairs.collectAsState()
    val posts by viewModel.posts.collectAsState()
    val mediaMap by viewModel.mediaMap.collectAsState()
    val linksMap by viewModel.linksMap.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    val feedDensity by viewModel.feedDensity.collectAsState()
    val collections by viewModel.collections.collectAsState()

    val keyboardController = LocalSoftwareKeyboardController.current
    var searchExpanded by remember { mutableStateOf(filter.searchQuery.isNotEmpty()) }
    var searchFocused by remember { mutableStateOf(false) }
    var communityMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PostCardItem?>(null) }
    var pendingMediaInfo by remember { mutableStateOf<PostCardItem?>(null) }
    var pendingMovePost by remember { mutableStateOf<PostCardItem?>(null) }
    var pendingCollectionPost by remember { mutableStateOf<PostCardItem?>(null) }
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

    LaunchedEffect(filter.communityId) {
        onActiveCommunityChanged(filter.communityId)
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            listState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(pendingSearchTag) {
        val tag = pendingSearchTag?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        searchExpanded = true
        viewModel.applyRecentSearch(tag)
        listState.scrollToItem(0)
        onConsumePendingSearchTag()
    }

    // Note: Do NOT stop playback on NavBackStackEntry ON_STOP (which fires during navigation pushes/pops).
    // Real app backgrounding is handled by ProcessLifecycleOwner in LocalVaultApp.kt.

    // Automatically stop & release inline video when its card scrolls off-screen (only while this feed is visible)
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

    val selectedCommunity = communities.firstOrNull { it.id == filter.communityId }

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
                title = {
                    Text(
                        text = "Local Vault",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            videoController.stopAndRelease()
                            onOpenSwipePosts(
                                filter.communityId,
                                filter.flairId,
                                filter.searchQuery,
                                filter.sortOrder,
                            )
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SmartDisplay,
                            contentDescription = "Swipe Posts",
                        )
                    }

                    IconButton(
                        onClick = {
                            if (searchExpanded && filter.searchQuery.isNotEmpty()) {
                                viewModel.setSearchQuery("")
                            }
                            searchExpanded = !searchExpanded
                        },
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search",
                        )
                    }

                    IconButton(
                        onClick = {
                            videoController.stopAndRelease()
                            onPanicLock()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Panic lock vault",
                        )
                    }

                    IconButton(
                        onClick = {
                            videoController.stopAndRelease()
                            onOpenSettings()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                        )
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
            AnimatedVisibility(visible = searchExpanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = filter.searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        placeholder = { Text("Search titles, notes, or domains…") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (filter.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                viewModel.commitSearchQuery()
                                keyboardController?.hide()
                            },
                        ),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = VaultSurface,
                            unfocusedContainerColor = VaultSurface,
                            focusedBorderColor = VaultPrimary,
                            unfocusedBorderColor = VaultBorder,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .onFocusChanged { searchFocused = it.isFocused },
                    )

                    AnimatedVisibility(visible = (searchFocused || filter.searchQuery.isEmpty()) && recentSearches.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 2.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Recent Searches",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VaultTextSecondary,
                                )
                                TextButton(
                                    onClick = viewModel::clearRecentSearches,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text(
                                        text = "Clear History",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VaultPrimary,
                                    )
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(recentSearches, key = { "rs_$it" }) { query ->
                                    AssistChip(
                                        onClick = {
                                            viewModel.applyRecentSearch(query)
                                            keyboardController?.hide()
                                        },
                                        label = {
                                            Text(
                                                text = query,
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.History,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Single slim 40.dp filter strip: All ▾ community selector + active flair pills + Sort icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .background(VaultBackground)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    val accent = selectedCommunity?.let { FormatUtils.parseColorOrDefault(it.accentColorHex) } ?: VaultPrimary
                    Surface(
                        color = if (selectedCommunity != null) accent.copy(alpha = 0.24f) else VaultSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (selectedCommunity != null) accent.copy(alpha = 0.85f) else VaultBorder),
                        modifier = Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { communityMenuExpanded = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (selectedCommunity != null) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Groups,
                                    contentDescription = null,
                                    tint = VaultTextSecondary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = selectedCommunity?.let { FormatUtils.formatCommunityName(it.name) } ?: "r/All",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selectedCommunity != null) accent else VaultTextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = "Select community",
                                tint = if (selectedCommunity != null) accent else VaultTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = communityMenuExpanded,
                        onDismissRequest = { communityMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "All Communities",
                                    color = if (filter.communityId == null) VaultPrimary else VaultTextPrimary,
                                    fontWeight = if (filter.communityId == null) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                viewModel.selectCommunity(null)
                                communityMenuExpanded = false
                            },
                        )
                        communities.forEach { community ->
                            val cColor = FormatUtils.parseColorOrDefault(community.accentColorHex)
                            val isSelected = filter.communityId == community.id
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = FormatUtils.formatCommunityName(community.name),
                                        color = if (isSelected) cColor else VaultTextPrimary,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(cColor),
                                    )
                                },
                                trailingIcon = if (community.isPinned) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.PushPin,
                                            contentDescription = "Pinned",
                                            tint = VaultGreen,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    viewModel.selectCommunity(community.id)
                                    communityMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                PostTypeFilterPill(
                    selectedType = filter.postType,
                    onSelect = viewModel::setPostType,
                )

                Spacer(modifier = Modifier.width(6.dp))

                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(flairs, key = { "f_${it.id}" }) { flair ->
                        FlairChip(
                            label = flair.label,
                            colorHex = flair.colorHex,
                            selected = filter.flairId == flair.id,
                            onClick = { viewModel.selectFlair(flair.id) },
                        )
                    }
                }

                IconButton(
                    onClick = {
                        videoController.stopAndRelease()
                        viewModel.toggleFeedDensity()
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = if (feedDensity == FeedDensity.CLASSIC) Icons.Rounded.ViewAgenda else Icons.Rounded.ViewHeadline,
                        contentDescription = if (feedDensity == FeedDensity.CLASSIC) "Switch to Card view" else "Switch to Classic compact view",
                        tint = if (feedDensity == FeedDensity.CLASSIC) VaultPrimary else VaultTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort: ${filter.sortOrder.label}",
                            tint = if (filter.sortOrder != SortOrder.NEWEST) VaultPrimary else VaultTextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = order.label,
                                        color = if (filter.sortOrder == order) VaultPrimary else VaultTextPrimary,
                                    )
                                },
                                onClick = {
                                    viewModel.setSortOrder(order)
                                    sortMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = VaultSurfaceVariant)

            if (posts.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyVaultState(
                        icon = Icons.Rounded.VideoLibrary,
                        title = if (filter.searchQuery.isNotBlank() || filter.communityId != null || filter.flairId != null) {
                            "No matching posts"
                        } else {
                            "Your vault is empty"
                        },
                        subtitle = if (filter.searchQuery.isNotBlank() || filter.communityId != null || filter.flairId != null) {
                            "Try clearing filters or searching for something else."
                        } else {
                            "Tap + Create below to save a private video, photo, link, or note—or share directly from another app."
                        },
                    )
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                        if (feedDensity == FeedDensity.CLASSIC) {
                            CompactClassicPostRow(
                                post = post,
                                thumbnailFile = if (post.postType == PostType.VIDEO) {
                                    viewModel.resolveMediaFile(post.thumbnailPath)
                                } else {
                                    null
                                },
                                mediaItems = postMedia,
                                resolveMediaFile = viewModel::resolveMediaFile,
                                onOpenDetail = {
                                    if (selectionMode) {
                                        selectedIds = if (post.id in selectedIds) selectedIds - post.id else selectedIds + post.id
                                    } else {
                                        onOpenPost(post.id)
                                    }
                                },
                                onToggleWatched = { viewModel.toggleWatched(post) },
                                onToggleBookmarked = { viewModel.toggleBookmarked(post) },
                                onTogglePinned = { viewModel.togglePinned(post) },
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
                                onShowMediaInfo = { pendingMediaInfo = post },
                                onEdit = { onEditPost(post.id) },
                                onDelete = { pendingDelete = post },
                                onCommunityClick = { onOpenCommunity(post.communityId) },
                                selectionMode = selectionMode,
                                isSelected = post.id in selectedIds,
                                onLongClick = {
                                    selectedIds = if (post.id in selectedIds) selectedIds - post.id else selectedIds + post.id
                                },
                            )
                        } else {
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

                // Floating fast-scroll month/year date pill for Newest / Oldest feeds
                val showDatePill = listState.isScrollInProgress &&
                    (filter.sortOrder == SortOrder.NEWEST || filter.sortOrder == SortOrder.OLDEST) &&
                    posts.size > 4
                val firstVisiblePost = posts.getOrNull(listState.firstVisibleItemIndex)
                val datePillLabel = remember(firstVisiblePost?.createdAt) {
                    firstVisiblePost?.let {
                        java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.getDefault())
                            .format(java.util.Date(it.createdAt))
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = showDatePill && !datePillLabel.isNullOrBlank(),
                    enter = androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 12.dp),
                ) {
                    Surface(
                        color = VaultSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, VaultBorder),
                        shadowElevation = 4.dp,
                    ) {
                        Text(
                            text = datePillLabel.orEmpty(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = VaultPrimary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                }
            }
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
        val label = post.title.ifBlank { "This post" }.let { if (post.title.isNotBlank()) "\"$it\"" else it }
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
