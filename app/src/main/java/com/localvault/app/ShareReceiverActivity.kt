package com.localvault.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.localvault.app.data.local.db.CommunityEntity
import com.localvault.app.data.local.db.DuplicatePostMatch
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.data.storage.OriginalDeleteResult
import com.localvault.app.data.storage.UrlMetadataParser
import com.localvault.app.di.AppContainer
import com.localvault.app.ui.components.ConfirmActionDialog
import com.localvault.app.ui.components.FlairChip
import com.localvault.app.ui.theme.AppThemePreset
import com.localvault.app.ui.theme.LocalVaultTheme
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Translucent ACTION_SEND / ACTION_SEND_MULTIPLE host providing write-only Quick-Save
 * without exposing existing vault content.
 */
class ShareReceiverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        super.onCreate(savedInstanceState)

        val payload = parseIncomingIntent(intent)
        if (payload == null) {
            Toast.makeText(this, "Unsupported shared content.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val appContainer = (application as LocalVaultApplication).appContainer

        setContent {
            val activePreset = remember {
                AppThemePreset.fromId(appContainer.securePreferences.themePresetId)
            }
            LocalVaultTheme(preset = activePreset) {
                QuickSaveOverlay(
                    payload = payload,
                    appContainer = appContainer,
                    onFinished = { finish() },
                )
            }
        }
    }

    private fun parseIncomingIntent(intent: Intent?): SharedPayload? {
        if (intent == null) return null
        val action = intent.action ?: return null
        val type = intent.type.orEmpty()
        val appContainer = (application as LocalVaultApplication).appContainer

        return when (action) {
            Intent.ACTION_SEND -> when {
                type.startsWith("video/") || type.startsWith("image/") || type.startsWith("audio/") -> {
                    val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    }
                    if (uri == null) return null
                    val item = buildMediaItem(uri, type, appContainer, intent.getStringExtra(Intent.EXTRA_SUBJECT))
                    SharedPayload.BatchMedia(items = listOf(item))
                }

                type.startsWith("text/") -> {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                    val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                    if (text.isNullOrBlank() && subject.isNullOrBlank()) return null
                    val parsed = UrlMetadataParser.parseSharedText(text, subject)
                    SharedPayload.TextOrLink(
                        postType = if (parsed.url != null) PostType.LINK else PostType.TEXT,
                        initialTitle = parsed.title,
                        url = parsed.url,
                        domainBadge = parsed.domainBadge,
                        bodyText = parsed.bodyText,
                    )
                }

                else -> null
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                val uris: ArrayList<Uri>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (uris.isNullOrEmpty()) return null
                val items = uris.mapNotNull { uri ->
                    val itemMime = runCatching { contentResolver.getType(uri) }.getOrNull() ?: type
                    if (itemMime.startsWith("video/") || itemMime.startsWith("image/") || itemMime.startsWith("audio/") ||
                        type.startsWith("video/") || type.startsWith("image/") || type.startsWith("audio/")
                    ) {
                        buildMediaItem(uri, itemMime.ifBlank { type }, appContainer, null)
                    } else {
                        null
                    }
                }
                if (items.isEmpty()) null else SharedPayload.BatchMedia(items = items)
            }

            else -> null
        }
    }

    private fun buildMediaItem(
        uri: Uri,
        mimeHint: String,
        appContainer: AppContainer,
        subject: String?,
    ): SharedMediaItem {
        val isVideo = mimeHint.startsWith("video/")
        val isAudio = mimeHint.startsWith("audio/")
        val rawName = appContainer.mediaStorageManager.queryDisplayName(uri)
        val cleanName = FormatUtils.sanitizeMediaTitle(rawName)
        val cleanSubject = subject?.trim()?.takeIf { it.isNotBlank() && !FormatUtils.isHashLikeFilename(it) }
        val suggested = cleanName.ifBlank { cleanSubject.orEmpty() }
        return SharedMediaItem(
            uri = uri,
            isVideo = isVideo,
            isAudio = isAudio,
            suggestedTitle = suggested,
        )
    }
}

private data class SharedMediaItem(
    val uri: Uri,
    val isVideo: Boolean,
    val isAudio: Boolean = false,
    val suggestedTitle: String,
)

private sealed class SharedPayload {
    data class BatchMedia(val items: List<SharedMediaItem>) : SharedPayload()
    data class TextOrLink(
        val postType: PostType,
        val initialTitle: String,
        val url: String?,
        val domainBadge: String?,
        val bodyText: String?,
    ) : SharedPayload()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun QuickSaveOverlay(
    payload: SharedPayload,
    appContainer: AppContainer,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = appContainer.vaultRepository

    val communities by repo.observeCommunities().collectAsState(initial = emptyList())
    var selectedCommunityId by remember { mutableStateOf<Long?>(null) }
    var selectedFlairId by remember { mutableStateOf<Long?>(null) }
    var title by remember {
        mutableStateOf(
            when (payload) {
                is SharedPayload.BatchMedia -> if (payload.items.size == 1) payload.items.first().suggestedTitle else ""
                is SharedPayload.TextOrLink -> payload.initialTitle
            },
        )
    }
    var saveAsSingleGallery by remember { mutableStateOf(true) }
    var deleteOriginal by remember { mutableStateOf(false) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var saveProgressCurrent by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var duplicateMatch by remember { mutableStateOf<DuplicatePostMatch?>(null) }

    LaunchedEffect(Unit) {
        selectedCommunityId = repo.getDefaultCommunityId()
    }

    val flairs by (selectedCommunityId?.let { repo.observeFlairsByCommunity(it) }
        ?: flowOf(emptyList()))
        .collectAsState(initial = emptyList())

    val selectedCommunity: CommunityEntity? = communities.firstOrNull { it.id == selectedCommunityId }
    val batchItems = (payload as? SharedPayload.BatchMedia)?.items
    val isBatch = batchItems != null && batchItems.size > 1
    val isAllImagesBatch = isBatch && batchItems.all { !it.isVideo && !it.isAudio }
    val isMedia = batchItems != null

    val headerIcon = when {
        batchItems != null -> when {
            batchItems.size > 1 -> Icons.Rounded.Collections
            batchItems.first().isVideo -> Icons.Rounded.VideoFile
            batchItems.first().isAudio -> Icons.Rounded.AudioFile
            else -> Icons.Rounded.Image
        }
        payload is SharedPayload.TextOrLink && payload.postType == PostType.LINK -> Icons.Rounded.Link
        else -> Icons.Rounded.NoteAlt
    }

    val headerTitle = when {
        batchItems != null -> when {
            batchItems.size > 1 -> "Save ${batchItems.size} Files to Local Vault"
            batchItems.first().isVideo -> "Save Video to Local Vault"
            batchItems.first().isAudio -> "Save Audio to Local Vault"
            else -> "Save Image to Local Vault"
        }
        payload is SharedPayload.TextOrLink && payload.postType == PostType.LINK -> "Save Link to Local Vault"
        else -> "Save Note to Local Vault"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.2f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
            ) {
                if (!isSaving) onFinished()
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                ) {},
            color = VaultSurface,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = headerIcon,
                            contentDescription = null,
                            tint = VaultPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = headerTitle, style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(onClick = { if (!isSaving) onFinished() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                if (payload is SharedPayload.TextOrLink && !payload.domainBadge.isNullOrBlank()) {
                    Text(
                        text = payload.domainBadge,
                        style = MaterialTheme.typography.labelLarge,
                        color = VaultPrimary,
                    )
                }

                if (isBatch) {
                    val videoCount = batchItems.count { it.isVideo }
                    val audioCount = batchItems.count { it.isAudio }
                    val imageCount = batchItems.size - videoCount - audioCount
                    val summaryParts = buildList {
                        if (videoCount > 0) add("$videoCount video(s)")
                        if (audioCount > 0) add("$audioCount audio file(s)")
                        if (imageCount > 0) add("$imageCount image(s)/GIF(s)")
                    }
                    Text(
                        text = summaryParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelLarge,
                        color = VaultPrimary,
                    )
                }

                // Multi-image toggle: 1 multi-photo carousel post vs separate posts
                if (isAllImagesBatch) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = saveAsSingleGallery,
                            onClick = { saveAsSingleGallery = true },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        ) {
                            Text("1 Multi-Photo Post")
                        }
                        SegmentedButton(
                            selected = !saveAsSingleGallery,
                            onClick = { saveAsSingleGallery = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        ) {
                            Text("Separate Posts")
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorMessage = null
                    },
                    label = {
                        Text(
                            when {
                                isAllImagesBatch && saveAsSingleGallery -> "Gallery title (optional)"
                                isBatch -> "Title prefix (optional)"
                                isMedia -> "Title (optional)"
                                else -> "Title"
                            },
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = !dropdownExpanded },
                ) {
                    OutlinedTextField(
                        value = selectedCommunity?.let { FormatUtils.formatCommunityName(it.name) } ?: "General",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Community") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                    ) {
                        communities.forEach { community ->
                            DropdownMenuItem(
                                text = { Text(FormatUtils.formatCommunityName(community.name)) },
                                onClick = {
                                    selectedCommunityId = community.id
                                    selectedFlairId = null
                                    dropdownExpanded = false
                                },
                            )
                        }
                    }
                }

                if (flairs.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Flair (optional)",
                            style = MaterialTheme.typography.labelMedium,
                            color = VaultTextSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            flairs.forEach { flair ->
                                FlairChip(
                                    label = flair.label,
                                    colorHex = flair.colorHex,
                                    selected = selectedFlairId == flair.id,
                                    onClick = {
                                        selectedFlairId = if (selectedFlairId == flair.id) null else flair.id
                                    },
                                )
                            }
                        }
                    }
                }

                if (isMedia) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deleteOriginal = !deleteOriginal },
                    ) {
                        Checkbox(
                            checked = deleteOriginal,
                            onCheckedChange = { deleteOriginal = it },
                        )
                        Column {
                            Text(
                                text = if (isBatch) {
                                    "Delete original files after saving"
                                } else {
                                    "Delete original file after saving"
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = "Only attempted after private copy succeeds.",
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultTextMuted,
                            )
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                val performSave: (Boolean) -> Unit = { allowDuplicate ->
                    scope.launch {
                        isSaving = true
                        errorMessage = null
                        duplicateMatch = null
                        try {
                            if (!allowDuplicate) {
                                val dup = when (payload) {
                                    is SharedPayload.BatchMedia -> repo.findDuplicateByUriHashes(payload.items.map { it.uri })
                                    is SharedPayload.TextOrLink -> if (payload.postType == PostType.LINK) {
                                        repo.findDuplicateByUrl(payload.url.orEmpty())
                                    } else {
                                        null
                                    }
                                }
                                if (dup != null) {
                                    duplicateMatch = dup
                                    isSaving = false
                                    return@launch
                                }
                            }

                            val communityId = selectedCommunityId ?: repo.getDefaultCommunityId()
                            when (payload) {
                                is SharedPayload.BatchMedia -> {
                                    val items = payload.items
                                    if (isAllImagesBatch && saveAsSingleGallery) {
                                        val outcome = repo.createGalleryPostFromUris(
                                            communityId = communityId,
                                            flairId = selectedFlairId,
                                            title = title,
                                            bodyText = null,
                                            sourceUris = items.map { it.uri },
                                            deleteOriginalAfterSave = deleteOriginal,
                                        )
                                        val msg = buildString {
                                            append("Saved ${outcome.savedCount}-photo post to Local Vault")
                                            if (outcome.deletedOriginals > 0) append(" • deleted ${outcome.deletedOriginals} original(s)")
                                            if (outcome.failedDeleteOriginals > 0) append(" • ${outcome.failedDeleteOriginals} not deletable")
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    } else {
                                        var savedCount = 0
                                        var deletedCount = 0
                                        var failedDeleteCount = 0
                                        val prefix = title.trim()

                                        items.forEachIndexed { index, item ->
                                            saveProgressCurrent = index + 1
                                            val resolvedTitle = when {
                                                !isBatch -> prefix.ifBlank { item.suggestedTitle }
                                                prefix.isNotBlank() -> "$prefix (${index + 1})"
                                                else -> item.suggestedTitle
                                            }
                                            val outcome = when {
                                                item.isVideo -> repo.createVideoPostFromUri(
                                                    communityId = communityId,
                                                    flairId = selectedFlairId,
                                                    title = resolvedTitle,
                                                    bodyText = null,
                                                    sourceUri = item.uri,
                                                    deleteOriginalAfterSave = deleteOriginal,
                                                )
                                                item.isAudio -> repo.createAudioPostFromUri(
                                                    communityId = communityId,
                                                    flairId = selectedFlairId,
                                                    title = resolvedTitle,
                                                    bodyText = null,
                                                    sourceUri = item.uri,
                                                    deleteOriginalAfterSave = deleteOriginal,
                                                )
                                                else -> repo.createImagePostFromUri(
                                                    communityId = communityId,
                                                    flairId = selectedFlairId,
                                                    title = resolvedTitle,
                                                    bodyText = null,
                                                    sourceUri = item.uri,
                                                    deleteOriginalAfterSave = deleteOriginal,
                                                )
                                            }
                                            savedCount++
                                            when (outcome.originalDeleteResult) {
                                                OriginalDeleteResult.Deleted -> deletedCount++
                                                OriginalDeleteResult.PermissionDenied,
                                                OriginalDeleteResult.Unsupported,
                                                -> failedDeleteCount++
                                                null -> Unit
                                            }
                                        }

                                        val msg = buildString {
                                            append("Saved $savedCount item(s) to Local Vault")
                                            if (deletedCount > 0) append(" • deleted $deletedCount original(s)")
                                            if (failedDeleteCount > 0) append(" • $failedDeleteCount original(s) not deletable")
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }

                                is SharedPayload.TextOrLink -> {
                                    if (payload.postType == PostType.LINK) {
                                        repo.createLinkPost(
                                            communityId = communityId,
                                            flairId = selectedFlairId,
                                            title = title,
                                            rawUrl = payload.url.orEmpty(),
                                            bodyText = payload.bodyText,
                                        )
                                        Toast.makeText(context, "Link saved to Local Vault", Toast.LENGTH_SHORT).show()
                                    } else {
                                        repo.createTextPost(
                                            communityId = communityId,
                                            flairId = selectedFlairId,
                                            title = title,
                                            bodyText = payload.bodyText.orEmpty(),
                                        )
                                        Toast.makeText(context, "Note saved to Local Vault", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                            onFinished()
                        } catch (error: Exception) {
                            errorMessage = error.message ?: "Failed to save."
                            isSaving = false
                        }
                    }
                }

                Button(
                    enabled = !isSaving && (isMedia || title.isNotBlank()),
                    onClick = { performSave(false) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = VaultBackground,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val label = when {
                            isAllImagesBatch && saveAsSingleGallery -> "Saving gallery…"
                            isBatch -> "Saving $saveProgressCurrent of ${batchItems.size}…"
                            else -> "Saving…"
                        }
                        Text(label)
                    } else {
                        val buttonText = when {
                            isAllImagesBatch && saveAsSingleGallery -> "Save Gallery (${batchItems.size})"
                            isBatch -> "Save All (${batchItems.size})"
                            else -> "Save"
                        }
                        Text(buttonText)
                    }
                }

                duplicateMatch?.let { match ->
                    ConfirmActionDialog(
                        title = "Already saved in ${FormatUtils.formatCommunityName(match.communityName)}",
                        message = "A matching post (\"${match.title}\") is already in ${FormatUtils.formatCommunityName(match.communityName)}. Save anyway?",
                        confirmText = "Save Anyway",
                        onConfirm = { performSave(true) },
                        onDismiss = { duplicateMatch = null },
                    )
                }
            }
        }
    }
}
