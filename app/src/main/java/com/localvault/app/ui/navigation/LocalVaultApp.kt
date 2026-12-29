package com.localvault.app.ui.navigation

import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.localvault.app.data.local.db.SortOrder
import com.localvault.app.di.AppContainer
import com.localvault.app.ui.components.ActivePlaybackRegistry
import com.localvault.app.ui.components.LocalHashtagClickHandler
import com.localvault.app.ui.components.rememberMediaExporter
import com.localvault.app.ui.screens.communities.CommunitiesScreen
import com.localvault.app.ui.screens.communities.CommunitiesViewModel
import com.localvault.app.ui.screens.communities.CommunityDetailScreen
import com.localvault.app.ui.screens.communities.CommunityDetailViewModel
import com.localvault.app.ui.screens.create.CreatePostScreen
import com.localvault.app.ui.screens.create.CreatePostViewModel
import com.localvault.app.ui.screens.detail.PostDetailScreen
import com.localvault.app.ui.screens.detail.PostDetailViewModel
import com.localvault.app.ui.screens.feed.HomeFeedScreen
import com.localvault.app.ui.screens.feed.HomeFeedViewModel
import com.localvault.app.ui.screens.player.FullscreenPlayerScreen
import com.localvault.app.ui.screens.player.SwipePostsScreen
import com.localvault.app.ui.screens.player.VideoTrimScreen
import com.localvault.app.ui.screens.saved.SavedScreen
import com.localvault.app.ui.screens.saved.SavedViewModel
import com.localvault.app.ui.screens.settings.SettingsScreen
import com.localvault.app.ui.screens.settings.SettingsViewModel
import com.localvault.app.ui.screens.settings.TrashScreen
import com.localvault.app.ui.screens.settings.TrashViewModel
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultSurfaceVariant
import com.localvault.app.ui.theme.VaultTextMuted

private enum class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    COMMUNITIES("communities", "Communities", Icons.Rounded.FolderCopy, Icons.Outlined.FolderCopy),
    SAVED("saved", "Saved", Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks),
}

private object Routes {
    const val COMMUNITY_DETAIL = "community/{communityId}"
    const val POST_DETAIL = "post/{postId}"
    const val CREATE_POST = "create?editPostId={editPostId}&communityId={communityId}"
    const val FULLSCREEN = "fullscreen/{postId}/{positionMs}/{speed}/{muted}"
    const val TRIM_VIDEO = "trim_video/{postId}"
    const val SWIPE_POSTS = "swipe_posts?communityId={communityId}&flairId={flairId}&query={query}&sort={sort}"
    const val SETTINGS = "settings"
    const val TRASH = "trash"

    fun communityDetail(id: Long) = "community/$id"
    fun postDetail(id: Long) = "post/$id"
    fun createPost(editPostId: Long = -1L, communityId: Long = -1L) =
        "create?editPostId=$editPostId&communityId=$communityId"
    fun fullscreen(postId: Long, positionMs: Long, speed: Float, muted: Boolean) =
        "fullscreen/$postId/$positionMs/$speed/$muted"
    fun trimVideo(postId: Long) = "trim_video/$postId"
    fun swipePosts(
        communityId: Long? = null,
        flairId: Long? = null,
        searchQuery: String = "",
        sortOrder: SortOrder = SortOrder.NEWEST,
    ) = "swipe_posts?communityId=${communityId ?: -1L}&flairId=${flairId ?: -1L}&query=${Uri.encode(searchQuery)}&sort=${sortOrder.name}"
}

private fun <T : ViewModel> simpleFactory(creator: () -> T): ViewModelProvider.Factory {
    return object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
    }
}

@Composable
fun LocalVaultApp(appContainer: AppContainer) {
    val context = LocalContext.current
    val activity = context as? Activity
    val navController = rememberNavController()
    val mediaExporter = rememberMediaExporter(appContainer.vaultRepository)
    val isDecoyMode by appContainer.appLockManager.isDecoyMode.collectAsState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val activeHomeCommunityId = remember { mutableLongStateOf(-1L) }
    val homeScrollToTopSignal = remember { mutableIntStateOf(0) }
    val savedScrollToTopSignal = remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val appScope = rememberCoroutineScope()
    val showSnackbarMessage: (String) -> Unit = { message ->
        appScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    val showBottomBar = BottomTab.entries.any { it.route == currentRoute } ||
        currentRoute == Routes.COMMUNITY_DETAIL

    // Resolve community pre-selection for the center "+ Create" bar button
    val createCommunityId = when (currentRoute) {
        Routes.COMMUNITY_DETAIL -> backStackEntry?.arguments?.getLong("communityId") ?: -1L
        BottomTab.HOME.route -> activeHomeCommunityId.longValue
        else -> -1L
    }

    // Keep shared video player alive across seamless Feed <-> PostDetail <-> Back handoff;
    // stop and persist immediately when navigating elsewhere or backgrounding the app.
    DisposableEffect(navController) {
        val navListener = NavController.OnDestinationChangedListener { _, destination, _ ->
            val route = destination.route
            val isPlaybackHandoffRoute = route == BottomTab.HOME.route ||
                route == BottomTab.SAVED.route ||
                route == Routes.COMMUNITY_DETAIL ||
                route == Routes.POST_DETAIL ||
                route == Routes.FULLSCREEN
            if (!isPlaybackHandoffRoute) {
                ActivePlaybackRegistry.stopAll()
            }
        }
        val processObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                ActivePlaybackRegistry.stopAll()
            }
        }
        navController.addOnDestinationChangedListener(navListener)
        ProcessLifecycleOwner.get().lifecycle.addObserver(processObserver)
        onDispose {
            navController.removeOnDestinationChangedListener(navListener)
            ProcessLifecycleOwner.get().lifecycle.removeObserver(processObserver)
            if (activity?.isChangingConfigurations != true) {
                ActivePlaybackRegistry.stopAll()
            }
        }
    }

    val navigateToTab: (BottomTab) -> Unit = { tab ->
        if (currentRoute == tab.route) {
            when (tab) {
                BottomTab.HOME -> homeScrollToTopSignal.intValue++
                BottomTab.SAVED -> savedScrollToTopSignal.intValue++
                BottomTab.COMMUNITIES -> Unit
            }
        } else {
            ActivePlaybackRegistry.stopAll()
            if (tab == BottomTab.HOME) {
                // Always pop directly back to Home without saving/restoring child routes (e.g. community/{id}) on top of it
                val popped = navController.popBackStack(BottomTab.HOME.route, inclusive = false)
                if (!popped) {
                    navController.navigate(BottomTab.HOME.route) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                navController.navigate(tab.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    val onGlobalHashtagClick: (String) -> Unit = { tag ->
        ActivePlaybackRegistry.stopAll()
        appContainer.triggerHashtagSearch(tag)
        val popped = navController.popBackStack(BottomTab.HOME.route, inclusive = false)
        if (!popped) {
            navController.navigate(BottomTab.HOME.route) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    CompositionLocalProvider(LocalHashtagClickHandler provides onGlobalHashtagClick) {
    Scaffold(
        containerColor = VaultBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                CompactBottomBar(
                    currentRoute = currentRoute,
                    onTabSelected = navigateToTab,
                    onCreateClick = {
                        ActivePlaybackRegistry.stopAll()
                        navController.navigate(Routes.createPost(communityId = createCommunityId))
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = BottomTab.HOME.route,
            modifier = Modifier.padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else 0.dp),
        ) {
            composable(BottomTab.HOME.route) {
                val vm: HomeFeedViewModel = viewModel(
                    factory = simpleFactory {
                        HomeFeedViewModel(
                            repository = appContainer.vaultRepository,
                            securePreferences = appContainer.securePreferences,
                        )
                    },
                )
                val pendingTag by appContainer.pendingHashtagSearch.collectAsState()
                HomeFeedScreen(
                    viewModel = vm,
                    sharedVideoController = appContainer.sharedVideoController,
                    scrollToTopTrigger = homeScrollToTopSignal.intValue,
                    pendingSearchTag = pendingTag,
                    onConsumePendingSearchTag = { appContainer.consumePendingHashtagSearch() },
                    onOpenPost = { id -> navController.navigate(Routes.postDetail(id)) },
                    onEditPost = { id -> navController.navigate(Routes.createPost(editPostId = id)) },
                    onTrimVideo = { id -> navController.navigate(Routes.trimVideo(id)) },
                    mediaExporter = mediaExporter,
                    onActiveCommunityChanged = { id -> activeHomeCommunityId.longValue = id ?: -1L },
                    onOpenSwipePosts = { communityId, flairId, query, sortOrder ->
                        navController.navigate(Routes.swipePosts(communityId, flairId, query, sortOrder))
                    },
                    onOpenFullscreen = { postId, pos, speed, muted ->
                        navController.navigate(Routes.fullscreen(postId, pos, speed, muted))
                    },
                    onOpenCommunity = { id -> navController.navigate(Routes.communityDetail(id)) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onPanicLock = {
                        ActivePlaybackRegistry.stopAll()
                        appContainer.appLockManager.lockNow()
                    },
                )
            }

            composable(BottomTab.COMMUNITIES.route) {
                val vm: CommunitiesViewModel = viewModel(
                    factory = simpleFactory {
                        CommunitiesViewModel(appContainer.vaultRepository, appContainer.backupRepository)
                    },
                )
                CommunitiesScreen(
                    viewModel = vm,
                    isDecoyMode = isDecoyMode,
                    onOpenCommunity = { id -> navController.navigate(Routes.communityDetail(id)) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                )
            }

            composable(BottomTab.SAVED.route) {
                val vm: SavedViewModel = viewModel(
                    factory = simpleFactory { SavedViewModel(appContainer.vaultRepository) },
                )
                SavedScreen(
                    viewModel = vm,
                    sharedVideoController = appContainer.sharedVideoController,
                    scrollToTopTrigger = savedScrollToTopSignal.intValue,
                    onOpenPost = { id -> navController.navigate(Routes.postDetail(id)) },
                    onEditPost = { id -> navController.navigate(Routes.createPost(editPostId = id)) },
                    onTrimVideo = { id -> navController.navigate(Routes.trimVideo(id)) },
                    mediaExporter = mediaExporter,
                    onOpenFullscreen = { postId, pos, speed, muted ->
                        navController.navigate(Routes.fullscreen(postId, pos, speed, muted))
                    },
                    onOpenCommunity = { id -> navController.navigate(Routes.communityDetail(id)) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onShowMessage = showSnackbarMessage,
                )
            }

            composable(
                route = Routes.COMMUNITY_DETAIL,
                arguments = listOf(navArgument("communityId") { type = NavType.LongType }),
            ) { entry ->
                val communityId = entry.arguments?.getLong("communityId") ?: return@composable
                val vm: CommunityDetailViewModel = viewModel(
                    key = "community_$communityId",
                    factory = simpleFactory {
                        CommunityDetailViewModel(
                            communityId,
                            appContainer.vaultRepository,
                            appContainer.backupRepository,
                        )
                    },
                )
                CommunityDetailScreen(
                    viewModel = vm,
                    sharedVideoController = appContainer.sharedVideoController,
                    isDecoyMode = isDecoyMode,
                    onBack = { navController.popBackStack() },
                    onOpenPost = { id -> navController.navigate(Routes.postDetail(id)) },
                    onEditPost = { id -> navController.navigate(Routes.createPost(editPostId = id)) },
                    onTrimVideo = { id -> navController.navigate(Routes.trimVideo(id)) },
                    mediaExporter = mediaExporter,
                    onOpenSwipePosts = { id, flairId ->
                        navController.navigate(Routes.swipePosts(communityId = id, flairId = flairId))
                    },
                    onOpenFullscreen = { postId, pos, speed, muted ->
                        navController.navigate(Routes.fullscreen(postId, pos, speed, muted))
                    },
                    onPanicLock = {
                        ActivePlaybackRegistry.stopAll()
                        appContainer.appLockManager.lockNow()
                    },
                )
            }

            composable(
                route = Routes.POST_DETAIL,
                arguments = listOf(navArgument("postId") { type = NavType.LongType }),
            ) { entry ->
                val postId = entry.arguments?.getLong("postId") ?: return@composable
                val vm: PostDetailViewModel = viewModel(
                    key = "post_$postId",
                    factory = simpleFactory {
                        PostDetailViewModel(postId, appContainer.vaultRepository)
                    },
                )
                PostDetailScreen(
                    viewModel = vm,
                    sharedVideoController = appContainer.sharedVideoController,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.createPost(editPostId = id)) },
                    onOpenCommunity = { id -> navController.navigate(Routes.communityDetail(id)) },
                    onOpenRelatedPost = { id -> navController.navigate(Routes.postDetail(id)) },
                    onTrimVideo = { id -> navController.navigate(Routes.trimVideo(id)) },
                    mediaExporter = mediaExporter,
                    onOpenFullscreen = { id, pos, speed, muted ->
                        navController.navigate(Routes.fullscreen(id, pos, speed, muted))
                    },
                )
            }

            composable(
                route = Routes.CREATE_POST,
                arguments = listOf(
                    navArgument("editPostId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument("communityId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                ),
            ) { entry ->
                val editId = entry.arguments?.getLong("editPostId")?.takeIf { it > 0L }
                val communityId = entry.arguments?.getLong("communityId")?.takeIf { it > 0L }
                val vm: CreatePostViewModel = viewModel(
                    key = "create_${editId ?: -1}_${communityId ?: -1}",
                    factory = simpleFactory {
                        CreatePostViewModel(
                            repository = appContainer.vaultRepository,
                            mediaStorage = appContainer.mediaStorageManager,
                            editPostId = editId,
                            preselectedCommunityId = communityId,
                        )
                    },
                )
                CreatePostScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = Routes.FULLSCREEN,
                arguments = listOf(
                    navArgument("postId") { type = NavType.LongType },
                    navArgument("positionMs") { type = NavType.LongType },
                    navArgument("speed") { type = NavType.FloatType },
                    navArgument("muted") { type = NavType.BoolType },
                ),
            ) { entry ->
                val postId = entry.arguments?.getLong("postId") ?: return@composable
                val pos = entry.arguments?.getLong("positionMs") ?: 0L
                val speed = entry.arguments?.getFloat("speed") ?: 1f
                val muted = entry.arguments?.getBoolean("muted") ?: false
                FullscreenPlayerScreen(
                    postId = postId,
                    startPositionMs = pos,
                    initialSpeed = speed,
                    initialMuted = muted,
                    repository = appContainer.vaultRepository,
                    sharedVideoController = appContainer.sharedVideoController,
                    onExit = { navController.popBackStack() },
                )
            }

            composable(
                route = Routes.TRIM_VIDEO,
                arguments = listOf(navArgument("postId") { type = NavType.LongType }),
            ) { entry ->
                val postId = entry.arguments?.getLong("postId") ?: return@composable
                VideoTrimScreen(
                    postId = postId,
                    repository = appContainer.vaultRepository,
                    onDone = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = Routes.SWIPE_POSTS,
                arguments = listOf(
                    navArgument("communityId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument("flairId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument("query") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("sort") {
                        type = NavType.StringType
                        defaultValue = SortOrder.NEWEST.name
                    },
                ),
            ) { entry ->
                val communityId = entry.arguments?.getLong("communityId")?.takeIf { it > 0L }
                val flairId = entry.arguments?.getLong("flairId")?.takeIf { it > 0L }
                val query = entry.arguments?.getString("query").orEmpty()
                val sort = runCatching {
                    SortOrder.valueOf(entry.arguments?.getString("sort") ?: SortOrder.NEWEST.name)
                }.getOrDefault(SortOrder.NEWEST)

                SwipePostsScreen(
                    communityId = communityId,
                    flairId = flairId,
                    searchQuery = query,
                    sortOrder = sort,
                    repository = appContainer.vaultRepository,
                    mediaExporter = mediaExporter,
                    onBack = { navController.popBackStack() },
                    onOpenPost = { id -> navController.navigate(Routes.postDetail(id)) },
                    onOpenFullscreen = { postId, pos, speed, muted ->
                        navController.navigate(Routes.fullscreen(postId, pos, speed, muted))
                    },
                )
            }

            composable(Routes.SETTINGS) {
                val vm: SettingsViewModel = viewModel(
                    factory = simpleFactory {
                        SettingsViewModel(
                            vaultRepository = appContainer.vaultRepository,
                            backupRepository = appContainer.backupRepository,
                            appLockManager = appContainer.appLockManager,
                        )
                    },
                )
                val currentThemePreset by appContainer.themePreset.collectAsState()
                SettingsScreen(
                    viewModel = vm,
                    themePreset = currentThemePreset,
                    onSelectThemePreset = { appContainer.setThemePreset(it) },
                    onOpenTrash = { navController.navigate(Routes.TRASH) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.TRASH) {
                val vm: TrashViewModel = viewModel(
                    factory = simpleFactory { TrashViewModel(appContainer.vaultRepository) },
                )
                TrashScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
    }
}

/**
 * Compact 58.dp 4-item bottom navigation bar with subtle hairline top divider:
 * Home | Communities | + Create (highlighted pill) | Saved
 */
@Composable
private fun CompactBottomBar(
    currentRoute: String?,
    onTabSelected: (BottomTab) -> Unit,
    onCreateClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(VaultSurface)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(thickness = 1.dp, color = VaultSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            CompactNavItem(
                tab = BottomTab.HOME,
                selected = currentRoute == BottomTab.HOME.route,
                onClick = { onTabSelected(BottomTab.HOME) },
                modifier = Modifier.weight(1f),
            )
            CompactNavItem(
                tab = BottomTab.COMMUNITIES,
                selected = currentRoute == BottomTab.COMMUNITIES.route || currentRoute == Routes.COMMUNITY_DETAIL,
                onClick = { onTabSelected(BottomTab.COMMUNITIES) },
                modifier = Modifier.weight(1f),
            )

            // Highlighted "+ Create" center action pill
            Box(
                modifier = Modifier
                    .weight(1.1f)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = VaultPrimary,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onCreateClick),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Create post",
                            tint = VaultBackground,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Create",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = VaultBackground,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            CompactNavItem(
                tab = BottomTab.SAVED,
                selected = currentRoute == BottomTab.SAVED.route,
                onClick = { onTabSelected(BottomTab.SAVED) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CompactNavItem(
    tab: BottomTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (selected) VaultPrimary else VaultTextMuted
    Column(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = tint,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 10.sp,
            ),
            maxLines = 1,
        )
    }
}
