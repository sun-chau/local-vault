package com.localvault.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localvault.app.data.local.db.CommunityEntity
import com.localvault.app.data.local.db.FlairEntity
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.ui.theme.VaultAmber
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultError
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary

@Composable
fun PostTypeFilterPill(
    selectedType: PostType?,
    onSelect: (PostType?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val isActive = selectedType != null
    val label = when (selectedType) {
        null -> "Type: All"
        PostType.VIDEO -> "Type: Videos"
        PostType.IMAGE -> "Type: Photos"
        PostType.AUDIO -> "Type: Audio"
        PostType.LINK -> "Type: Links"
        PostType.TEXT -> "Type: Text"
    }
    val typeIcon = when (selectedType) {
        null -> Icons.Rounded.FilterList
        PostType.VIDEO -> Icons.Rounded.VideoLibrary
        PostType.IMAGE -> Icons.Rounded.Image
        PostType.AUDIO -> Icons.Rounded.AudioFile
        PostType.LINK -> Icons.Rounded.Link
        PostType.TEXT -> Icons.AutoMirrored.Rounded.Article
    }

    Box(modifier = modifier) {
        Surface(
            color = if (isActive) VaultPrimary.copy(alpha = 0.24f) else VaultSurface,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(
                1.dp,
                if (isActive) VaultPrimary.copy(alpha = 0.85f) else VaultBorder,
            ),
            modifier = Modifier
                .height(28.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable { expanded = true },
        ) {
            Row(
                modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = typeIcon,
                    contentDescription = null,
                    tint = if (isActive) VaultPrimary else VaultTextSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (isActive) VaultPrimary else VaultTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = "Filter by post type",
                    tint = if (isActive) VaultPrimary else VaultTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            val options = listOf<Pair<PostType?, String>>(
                null to "All Types",
                PostType.VIDEO to "Videos",
                PostType.IMAGE to "Photos",
                PostType.AUDIO to "Audio",
                PostType.LINK to "Links",
                PostType.TEXT to "Text",
            )
            options.forEach { (type, text) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = text,
                            color = if (selectedType == type) VaultPrimary else VaultTextPrimary,
                            fontWeight = if (selectedType == type) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        onSelect(type)
                        expanded = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulkSelectionTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onSelectAllToggle: () -> Unit,
    onMoveToCommunity: () -> Unit,
    onChangeFlair: () -> Unit,
    onMarkWatched: (Boolean) -> Unit,
    onSetBookmarked: (Boolean) -> Unit,
    onDeleteSelected: () -> Unit,
) {
    var overflowExpanded by remember { mutableStateOf(false) }

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = VaultSurface,
            titleContentColor = VaultTextPrimary,
        ),
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Exit selection mode")
            }
        },
        title = {
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        },
        actions = {
            IconButton(onClick = onSelectAllToggle) {
                Icon(
                    imageVector = Icons.Rounded.SelectAll,
                    contentDescription = if (allSelected) "Deselect all" else "Select all",
                    tint = if (allSelected) VaultPrimary else VaultTextPrimary,
                )
            }
            IconButton(onClick = onMoveToCommunity) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
                    contentDescription = "Move to community",
                )
            }
            IconButton(onClick = onChangeFlair) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Label,
                    contentDescription = "Change flair",
                )
            }
            IconButton(onClick = onDeleteSelected) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete selected",
                    tint = VaultError,
                )
            }
            Box {
                IconButton(onClick = { overflowExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More bulk actions")
                }
                DropdownMenu(
                    expanded = overflowExpanded,
                    onDismissRequest = { overflowExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Mark Watched") },
                        leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VaultGreen, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            overflowExpanded = false
                            onMarkWatched(true)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Mark Unwatched") },
                        leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VaultTextSecondary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            overflowExpanded = false
                            onMarkWatched(false)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Bookmark Selected") },
                        leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = VaultAmber, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            overflowExpanded = false
                            onSetBookmarked(true)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Remove Bookmark") },
                        leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = VaultTextSecondary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            overflowExpanded = false
                            onSetBookmarked(false)
                        },
                    )
                }
            }
        },
    )
}

@Composable
fun BulkMoveCommunityDialog(
    communities: List<CommunityEntity>,
    selectedCount: Int,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Move $selectedCount post(s) to…",
    currentCommunityId: Long? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VaultSurface,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                communities.forEach { community ->
                    val accent = FormatUtils.parseColorOrDefault(community.accentColorHex)
                    val isCurrent = currentCommunityId != null && community.id == currentCommunityId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isCurrent) { onSelect(community.id) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = FormatUtils.formatCommunityName(community.name),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = if (isCurrent) VaultTextSecondary else VaultTextPrimary,
                                fontWeight = if (isCurrent) FontWeight.Normal else FontWeight.Medium,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        if (isCurrent) {
                            Text(
                                text = "Current",
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultTextSecondary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun BulkChangeFlairDialog(
    flairs: List<FlairEntity>,
    selectedCount: Int,
    onSelect: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VaultSurface,
        title = { Text("Change flair ($selectedCount post(s))", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onSelect(null) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Remove Flair", color = VaultTextSecondary)
                }
                if (flairs.isEmpty()) {
                    Text(
                        text = "No flairs exist for the selected community yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VaultTextSecondary,
                    )
                } else {
                    flairs.forEach { flair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelect(flair.id) }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FlairChip(label = flair.label, colorHex = flair.colorHex)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
