package com.localvault.app.ui.screens.communities

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localvault.app.data.local.db.CommunityEntity
import com.localvault.app.data.local.db.CommunitySortOrder
import com.localvault.app.data.local.db.CommunityWithStats
import com.localvault.app.data.repository.BackupRepository
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.components.ColorPickerRow
import com.localvault.app.ui.components.ConfirmActionDialog
import com.localvault.app.ui.components.EmptyVaultState
import com.localvault.app.ui.components.VaultMediaImage
import com.localvault.app.ui.theme.PresetAccentColors
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultError
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class CommunitiesViewModel(
    private val repository: VaultRepository,
    private val backupRepository: BackupRepository,
) : ViewModel() {
    private val _sortOrder = MutableStateFlow(repository.getCommunitySortOrder())
    val sortOrder: StateFlow<CommunitySortOrder> = _sortOrder.asStateFlow()

    val communities: StateFlow<List<CommunityWithStats>> = combine(
        repository.observeCommunitiesWithStats(),
        _sortOrder,
    ) { list, order ->
        val comparator = when (order) {
            CommunitySortOrder.RECENT_ACTIVITY ->
                compareByDescending<CommunityWithStats> { it.isPinned }
                    .thenByDescending { it.lastActivityAt }
                    .thenBy { it.name.lowercase() }
            CommunitySortOrder.MOST_POSTS ->
                compareByDescending<CommunityWithStats> { it.isPinned }
                    .thenByDescending { it.postCount }
                    .thenBy { it.name.lowercase() }
            CommunitySortOrder.ALPHABETICAL ->
                compareByDescending<CommunityWithStats> { it.isPinned }
                    .thenBy { it.name.lowercase() }
        }
        list.sortedWith(comparator)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setSortOrder(order: CommunitySortOrder) {
        _sortOrder.value = order
        repository.setCommunitySortOrder(order)
    }

    fun resolveMediaFile(relativePath: String?): File? = repository.resolveMediaFile(relativePath)

    fun createCommunity(
        name: String,
        description: String,
        accentColorHex: String,
        isDecoyVisible: Boolean,
        avatarUri: Uri?,
        bannerUri: Uri?,
        onResult: (Result<Long>) -> Unit,
    ) {
        viewModelScope.launch {
            val result = runCatching {
                repository.createCommunity(name, description, accentColorHex, isDecoyVisible, avatarUri, bannerUri)
            }
            onResult(result)
        }
    }

    fun updateCommunity(
        stats: CommunityWithStats,
        name: String,
        description: String,
        accentColorHex: String,
        isDecoyVisible: Boolean,
        avatarUri: Uri?,
        removeAvatar: Boolean,
        bannerUri: Uri?,
        removeBanner: Boolean,
        onResult: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            val entity = CommunityEntity(
                id = stats.id,
                name = stats.name,
                description = stats.description,
                accentColorHex = stats.accentColorHex,
                avatarPath = stats.avatarPath,
                bannerPath = stats.bannerPath,
                isDecoyVisible = stats.isDecoyVisible,
                isPinned = stats.isPinned,
                createdAt = stats.createdAt,
            )
            val result = runCatching {
                repository.updateCommunity(
                    entity,
                    name,
                    description,
                    accentColorHex,
                    isDecoyVisible,
                    avatarUri,
                    removeAvatar,
                    bannerUri,
                    removeBanner,
                )
            }
            onResult(result)
        }
    }

    fun togglePinned(community: CommunityWithStats) {
        viewModelScope.launch {
            repository.setCommunityPinned(community.id, !community.isPinned)
        }
    }

    fun exportCommunity(communityId: Long, destinationUri: Uri, onDone: (String) -> Unit) {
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

    fun deleteCommunity(communityId: Long, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            onResult(repository.deleteCommunity(communityId))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunitiesScreen(
    viewModel: CommunitiesViewModel,
    isDecoyMode: Boolean,
    onOpenCommunity: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val communities by viewModel.communities.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingCommunity by remember { mutableStateOf<CommunityWithStats?>(null) }
    var deletingCommunity by remember { mutableStateOf<CommunityWithStats?>(null) }
    var pendingExportCommunity by remember { mutableStateOf<CommunityWithStats?>(null) }

    val exportCommunityLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val target = pendingExportCommunity
        pendingExportCommunity = null
        if (uri != null && target != null) {
            Toast.makeText(context, "Exporting ${FormatUtils.formatCommunityName(target.name)}…", Toast.LENGTH_SHORT).show()
            viewModel.exportCommunity(target.id, uri) { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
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
                title = { Text("Communities", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    Box {
                        IconButton(onClick = { sortMenuExpanded = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = "Sort communities (${sortOrder.label})",
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                        ) {
                            CommunitySortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = order.label,
                                            color = if (sortOrder == order) VaultPrimary else VaultTextPrimary,
                                            fontWeight = if (sortOrder == order) FontWeight.SemiBold else FontWeight.Normal,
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
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = VaultPrimary,
                contentColor = VaultBackground,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New Community")
            }
        },
    ) { innerPadding ->
        if (communities.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyVaultState(
                    icon = Icons.Rounded.FolderCopy,
                    title = "No communities yet",
                    subtitle = "Organize your videos, links, and notes into private communities.",
                    actionLabel = "New Community",
                    onAction = { showCreateDialog = true },
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(communities, key = { it.id }) { community ->
                    CommunityRowCard(
                        community = community,
                        avatarFile = viewModel.resolveMediaFile(community.avatarPath),
                        onClick = { onOpenCommunity(community.id) },
                        onTogglePin = { viewModel.togglePinned(community) },
                        onExport = {
                            pendingExportCommunity = community
                            val safeName = community.name.replace(Regex("[^a-zA-Z0-9_-]+"), "_").ifBlank { "community" }
                            exportCommunityLauncher.launch("local_vault_${safeName}.zip")
                        },
                        onEdit = { editingCommunity = community },
                        onDelete = { deletingCommunity = community },
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CommunityEditorDialog(
            title = "New Community",
            initialName = "",
            initialDescription = "",
            initialColorHex = PresetAccentColors.first(),
            initialAvatarFile = null,
            initialBannerFile = null,
            initialDecoyVisible = false,
            showDecoyToggle = !isDecoyMode,
            confirmLabel = "Create",
            onDismiss = { showCreateDialog = false },
            onSave = { name, desc, color, decoyVisible, avatarUri, _, bannerUri, _ ->
                viewModel.createCommunity(name, desc, color, decoyVisible, avatarUri, bannerUri) { result ->
                    result.onSuccess { showCreateDialog = false }
                        .onFailure {
                            Toast.makeText(
                                context,
                                it.message ?: "Community name may already exist.",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                }
            },
        )
    }

    editingCommunity?.let { target ->
        CommunityEditorDialog(
            title = "Edit Community",
            initialName = target.name,
            initialDescription = target.description,
            initialColorHex = target.accentColorHex,
            initialAvatarFile = viewModel.resolveMediaFile(target.avatarPath),
            initialBannerFile = viewModel.resolveMediaFile(target.bannerPath),
            initialDecoyVisible = target.isDecoyVisible,
            showDecoyToggle = !isDecoyMode,
            confirmLabel = "Save",
            onDismiss = { editingCommunity = null },
            onSave = { name, desc, color, decoyVisible, avatarUri, removeAvatar, bannerUri, removeBanner ->
                viewModel.updateCommunity(
                    target,
                    name,
                    desc,
                    color,
                    decoyVisible,
                    avatarUri,
                    removeAvatar,
                    bannerUri,
                    removeBanner,
                ) { result ->
                    result.onSuccess { editingCommunity = null }
                        .onFailure {
                            Toast.makeText(
                                context,
                                it.message ?: "Unable to update community.",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                }
            },
        )
    }

    deletingCommunity?.let { target ->
        ConfirmActionDialog(
            title = "Delete ${FormatUtils.formatCommunityName(target.name)}?",
            message = "This will permanently delete ${target.postCount} post(s), their flairs, notes, and any saved video/thumbnail files inside this community.",
            confirmText = "Delete",
            isDestructive = true,
            onDismiss = { deletingCommunity = null },
            onConfirm = {
                viewModel.deleteCommunity(target.id) { result ->
                    result.onFailure {
                        Toast.makeText(context, it.message ?: "Cannot delete community.", Toast.LENGTH_SHORT).show()
                    }
                    deletingCommunity = null
                }
            },
        )
    }
}

@Composable
private fun CommunityRowCard(
    community: CommunityWithStats,
    avatarFile: File?,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onExport: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val accent = FormatUtils.parseColorOrDefault(community.accentColorHex)
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = VaultSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, VaultBorder.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (avatarFile != null && avatarFile.exists()) {
                VaultMediaImage(
                    file = avatarFile,
                    mimeType = null,
                    contentDescription = community.name,
                    contentScale = ContentScale.Crop,
                    showGifBadge = false,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.18f)),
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
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = FormatUtils.formatCommunityName(community.name),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (community.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = VaultGreen,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                if (community.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = community.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = VaultTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                val createdLabel = remember(community.createdAt) {
                    java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault())
                        .format(java.util.Date(community.createdAt))
                }
                Text(
                    text = "${community.postCount} post${if (community.postCount == 1) "" else "s"} • ${community.unwatchedCount} unwatched • Created $createdLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = VaultTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Community actions",
                        tint = VaultTextSecondary,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (community.isPinned) "Unpin Community" else "Pin Community") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = if (community.isPinned) VaultGreen else VaultTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onTogglePin()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Export Community (.zip)") },
                        leadingIcon = { Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            menuExpanded = false
                            onExport()
                        },
                    )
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
                        leadingIcon = {
                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = VaultError, modifier = Modifier.size(18.dp))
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
}

@Composable
fun CommunityEditorDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    initialColorHex: String,
    initialAvatarFile: File? = null,
    initialBannerFile: File? = null,
    initialDecoyVisible: Boolean = false,
    showDecoyToggle: Boolean = false,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        description: String,
        colorHex: String,
        isDecoyVisible: Boolean,
        avatarUri: Uri?,
        removeAvatar: Boolean,
        bannerUri: Uri?,
        removeBanner: Boolean,
    ) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    var colorHex by remember { mutableStateOf(initialColorHex) }
    var isDecoyVisible by remember { mutableStateOf(initialDecoyVisible) }
    var selectedAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var removeAvatar by remember { mutableStateOf(false) }
    var selectedBannerUri by remember { mutableStateOf<Uri?>(null) }
    var removeBanner by remember { mutableStateOf(false) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            selectedAvatarUri = uri
            removeAvatar = false
        }
    }

    val bannerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            selectedBannerUri = uri
            removeBanner = false
        }
    }

    val accent = FormatUtils.parseColorOrDefault(colorHex)
    val hasExistingAvatar = initialAvatarFile != null && initialAvatarFile.exists() && !removeAvatar
    val hasExistingBanner = initialBannerFile != null && initialBannerFile.exists() && !removeBanner

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VaultSurface,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Banner picker preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    accent.copy(alpha = 0.42f),
                                    accent.copy(alpha = 0.14f),
                                    VaultBackground,
                                ),
                            ),
                        )
                        .clickable {
                            bannerPickerLauncher.launch(arrayOf("image/jpeg", "image/png", "image/webp", "image/*"))
                        },
                ) {
                    if (hasExistingBanner && selectedBannerUri == null) {
                        VaultMediaImage(
                            file = initialBannerFile,
                            mimeType = null,
                            contentDescription = "Community banner",
                            contentScale = ContentScale.Crop,
                            showGifBadge = false,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.36f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when {
                                    selectedBannerUri != null -> "New banner chosen"
                                    hasExistingBanner -> "Tap to change banner"
                                    else -> "Add Banner (optional)"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            if (selectedBannerUri != null || hasExistingBanner) {
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = VaultError,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .clickable {
                                            selectedBannerUri = null
                                            removeBanner = true
                                        }
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }

                // Avatar picker row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (hasExistingAvatar && selectedAvatarUri == null) {
                        VaultMediaImage(
                            file = initialAvatarFile,
                            mimeType = null,
                            contentDescription = "Community avatar",
                            contentScale = ContentScale.Crop,
                            showGifBadge = false,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddAPhoto,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                avatarPickerLauncher.launch(arrayOf("image/jpeg", "image/png", "image/webp", "image/*"))
                            },
                        ) {
                            Text(
                                when {
                                    selectedAvatarUri != null -> "New photo chosen"
                                    hasExistingAvatar -> "Change Avatar"
                                    else -> "Pick Avatar"
                                },
                            )
                        }
                        if (selectedAvatarUri != null || hasExistingAvatar) {
                            Text(
                                text = "Remove avatar",
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultError,
                                modifier = Modifier.clickable {
                                    selectedAvatarUri = null
                                    removeAvatar = true
                                },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    prefix = { Text("r/") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Accent Color",
                        style = MaterialTheme.typography.labelLarge,
                        color = VaultTextSecondary,
                    )
                    ColorPickerRow(selectedHex = colorHex, onSelect = { colorHex = it })
                }
                if (showDecoyToggle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Visible in Decoy / Guest Mode",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = "Show this community when unlocked with the Decoy PIN.",
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultTextSecondary,
                            )
                        }
                        Switch(
                            checked = isDecoyVisible,
                            onCheckedChange = { isDecoyVisible = it },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = FormatUtils.normalizeCommunityRawName(name).isNotBlank(),
                onClick = {
                    onSave(
                        name,
                        description,
                        colorHex,
                        isDecoyVisible,
                        selectedAvatarUri,
                        removeAvatar,
                        selectedBannerUri,
                        removeBanner,
                    )
                },
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
