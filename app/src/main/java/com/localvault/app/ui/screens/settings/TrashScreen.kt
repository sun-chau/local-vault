package com.localvault.app.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.components.ConfirmActionDialog
import com.localvault.app.ui.components.EmptyVaultState
import com.localvault.app.ui.components.LocalThumbnailImage
import com.localvault.app.ui.components.VaultMediaImage
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultError
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultSurfaceVariant
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TrashViewModel(
    private val repository: VaultRepository,
) : ViewModel() {
    val trashedPosts: StateFlow<List<PostCardItem>> = repository.observeTrashedPosts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun restore(postId: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.restorePost(postId)
            onDone()
        }
    }

    fun deletePermanently(postId: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.permanentlyDeletePost(postId)
            onDone()
        }
    }

    fun emptyTrash(onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val count = repository.emptyTrash()
            onDone(count)
        }
    }

    fun resolveMediaFile(relativePath: String?) = repository.resolveMediaFile(relativePath)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    viewModel: TrashViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val trashed by viewModel.trashedPosts.collectAsState()
    var pendingPermanentDelete by remember { mutableStateOf<PostCardItem?>(null) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }

    Scaffold(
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
                title = { Text("Recently Deleted", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    if (trashed.isNotEmpty()) {
                        TextButton(onClick = { showEmptyTrashDialog = true }) {
                            Text("Empty Trash", color = VaultError)
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (trashed.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyVaultState(
                    icon = Icons.Rounded.DeleteForever,
                    title = "Trash is empty",
                    subtitle = "Deleted posts wait here safely until you restore them or delete them permanently.",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(trashed, key = { it.id }) { post ->
                    Surface(
                        color = VaultSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, VaultBorder.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(VaultSurfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                when (post.postType) {
                                    PostType.VIDEO -> {
                                        val thumb = remember(post.thumbnailPath) {
                                            viewModel.resolveMediaFile(post.thumbnailPath)
                                        }
                                        LocalThumbnailImage(
                                            file = thumb,
                                            contentDescription = post.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    PostType.IMAGE -> {
                                        val img = remember(post.localImagePath) {
                                            viewModel.resolveMediaFile(post.localImagePath)
                                        }
                                        VaultMediaImage(
                                            file = img,
                                            mimeType = post.mimeType,
                                            contentDescription = post.title,
                                            contentScale = ContentScale.Crop,
                                            showGifBadge = false,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    PostType.AUDIO -> Icon(
                                        Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        tint = VaultPrimary,
                                    )
                                    PostType.LINK -> Icon(
                                        Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = VaultPrimary,
                                    )
                                    PostType.TEXT -> Icon(
                                        Icons.AutoMirrored.Rounded.Article,
                                        contentDescription = null,
                                        tint = VaultTextSecondary,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = post.title.ifBlank {
                                        when (post.postType) {
                                            PostType.VIDEO -> "Untitled Video"
                                            PostType.IMAGE -> "Untitled Photo"
                                            PostType.AUDIO -> "Untitled Audio"
                                            PostType.LINK -> post.domainBadge ?: "Link Post"
                                            PostType.TEXT -> "Untitled Text"
                                        }
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = VaultTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${FormatUtils.formatCommunityName(post.communityName)} • Deleted ${FormatUtils.formatRelativeTime(post.deletedAt ?: post.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VaultTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            IconButton(
                                onClick = {
                                    viewModel.restore(post.id) {
                                        Toast.makeText(context, "Post restored.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.RestoreFromTrash,
                                    contentDescription = "Restore post",
                                    tint = VaultPrimary,
                                )
                            }
                            IconButton(
                                onClick = { pendingPermanentDelete = post },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteForever,
                                    contentDescription = "Delete permanently",
                                    tint = VaultError,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingPermanentDelete?.let { post ->
        ConfirmActionDialog(
            title = "Delete permanently?",
            message = "This will permanently erase this post and delete its saved video/image/thumbnail files from device storage. This cannot be undone.",
            confirmText = "Delete Permanently",
            isDestructive = true,
            onConfirm = {
                viewModel.deletePermanently(post.id) {
                    Toast.makeText(context, "Permanently deleted.", Toast.LENGTH_SHORT).show()
                }
                pendingPermanentDelete = null
            },
            onDismiss = { pendingPermanentDelete = null },
        )
    }

    if (showEmptyTrashDialog) {
        ConfirmActionDialog(
            title = "Empty Trash?",
            message = "All ${trashed.size} item(s) in Trash and their saved media files will be permanently erased. This cannot be undone.",
            confirmText = "Empty Trash",
            isDestructive = true,
            onConfirm = {
                showEmptyTrashDialog = false
                viewModel.emptyTrash { count ->
                    Toast.makeText(context, "Permanently erased $count item(s).", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showEmptyTrashDialog = false },
        )
    }
}
