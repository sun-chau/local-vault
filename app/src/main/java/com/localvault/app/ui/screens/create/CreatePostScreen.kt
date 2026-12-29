package com.localvault.app.ui.screens.create

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Drafts
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localvault.app.data.local.db.CommunityEntity
import com.localvault.app.data.local.db.DuplicatePostMatch
import com.localvault.app.data.local.db.FlairEntity
import com.localvault.app.data.local.db.LinkDraftInput
import com.localvault.app.data.local.db.PostCardItem
import com.localvault.app.data.local.db.PostType
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.data.storage.MediaStorageManager
import com.localvault.app.data.storage.OriginalDeleteResult
import com.localvault.app.data.storage.UrlMetadataParser
import com.localvault.app.ui.components.ConfirmActionDialog
import com.localvault.app.ui.components.FlairChip
import com.localvault.app.ui.components.MarkdownAction
import com.localvault.app.ui.components.MarkdownOutlinedTextField
import com.localvault.app.ui.components.MarkdownToolbar
import com.localvault.app.ui.components.applyMarkdownAction
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultError
import com.localvault.app.ui.theme.VaultGreen
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CreatePostViewModel(
    private val repository: VaultRepository,
    private val mediaStorage: MediaStorageManager,
    val editPostId: Long?,
    private val preselectedCommunityId: Long?,
) : ViewModel() {
    val isEditMode: Boolean get() = editPostId != null

    val communities: StateFlow<List<CommunityEntity>> = repository.observeCommunities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val drafts: StateFlow<List<PostCardItem>> = repository.observeDrafts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _activeDraftId = MutableStateFlow<Long?>(null)
    val activeDraftId: StateFlow<Long?> = _activeDraftId.asStateFlow()

    private val _draftHasSavedVideo = MutableStateFlow(false)
    val draftHasSavedVideo: StateFlow<Boolean> = _draftHasSavedVideo.asStateFlow()

    private val _draftSavedImageCount = MutableStateFlow(0)
    val draftSavedImageCount: StateFlow<Int> = _draftSavedImageCount.asStateFlow()

    private val _selectedCommunityId = MutableStateFlow<Long?>(preselectedCommunityId)
    val selectedCommunityId: StateFlow<Long?> = _selectedCommunityId.asStateFlow()

    val flairs: StateFlow<List<FlairEntity>> = _selectedCommunityId
        .flatMapLatest { id ->
            if (id != null) repository.observeFlairsByCommunity(id) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _postType = MutableStateFlow(PostType.VIDEO)
    val postType: StateFlow<PostType> = _postType.asStateFlow()

    private val _selectedFlairId = MutableStateFlow<Long?>(null)
    val selectedFlairId: StateFlow<Long?> = _selectedFlairId.asStateFlow()

    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title.asStateFlow()

    private val _bodyTextValue = MutableStateFlow(TextFieldValue(""))
    val bodyTextValue: StateFlow<TextFieldValue> = _bodyTextValue.asStateFlow()

    private val _url = MutableStateFlow("")
    val url: StateFlow<String> = _url.asStateFlow()

    private val _linkItems = MutableStateFlow(listOf(LinkDraftInput("")))
    val linkItems: StateFlow<List<LinkDraftInput>> = _linkItems.asStateFlow()

    private val _selectedVideoUri = MutableStateFlow<Uri?>(null)
    val selectedVideoUri: StateFlow<Uri?> = _selectedVideoUri.asStateFlow()

    private val _selectedVideoName = MutableStateFlow<String?>(null)
    val selectedVideoName: StateFlow<String?> = _selectedVideoName.asStateFlow()

    private val _selectedAudioUri = MutableStateFlow<Uri?>(null)
    val selectedAudioUri: StateFlow<Uri?> = _selectedAudioUri.asStateFlow()

    private val _selectedAudioName = MutableStateFlow<String?>(null)
    val selectedAudioName: StateFlow<String?> = _selectedAudioName.asStateFlow()

    private val _selectedImageUris = MutableStateFlow<List<Pair<Uri, String>>>(emptyList())
    val selectedImageUris: StateFlow<List<Pair<Uri, String>>> = _selectedImageUris.asStateFlow()

    private val _deleteOriginal = MutableStateFlow(false)
    val deleteOriginal: StateFlow<Boolean> = _deleteOriginal.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _duplicateWarning = MutableStateFlow<DuplicatePostMatch?>(null)
    val duplicateWarning: StateFlow<DuplicatePostMatch?> = _duplicateWarning.asStateFlow()

    private var initialSnapshotTitle = ""
    private var initialSnapshotBody = ""
    private var initialSnapshotUrl = ""

    fun dismissDuplicateWarning() {
        _duplicateWarning.value = null
    }

    init {
        viewModelScope.launch {
            if (editPostId != null) {
                val existing = repository.getPostById(editPostId)
                if (existing != null) {
                    _postType.value = existing.postType
                    _selectedCommunityId.value = existing.communityId
                    _selectedFlairId.value = existing.flairId
                    _title.value = existing.title
                    val body = existing.bodyText.orEmpty()
                    _bodyTextValue.value = TextFieldValue(body, TextRange(body.length))
                    _url.value = existing.url.orEmpty()
                    if (existing.postType == PostType.LINK) {
                        val savedLinks = repository.getPostLinks(editPostId)
                        _linkItems.value = if (savedLinks.isNotEmpty()) {
                            savedLinks.map { LinkDraftInput(url = it.url, caption = it.caption.orEmpty()) }
                        } else if (!existing.url.isNullOrBlank()) {
                            listOf(LinkDraftInput(url = existing.url, caption = ""))
                        } else {
                            listOf(LinkDraftInput(""))
                        }
                    }
                    initialSnapshotTitle = existing.title
                    initialSnapshotBody = body
                    initialSnapshotUrl = existing.url.orEmpty()
                }
            } else if (preselectedCommunityId == null) {
                _selectedCommunityId.value = repository.getDefaultCommunityId()
            }
        }
    }

    fun hasUnsavedDraftContent(): Boolean {
        if (isEditMode) return false
        val hasNewMedia = _selectedVideoUri.value != null || _selectedImageUris.value.isNotEmpty()
        if (hasNewMedia) return true
        val titleChanged = _title.value != initialSnapshotTitle && _title.value.isNotBlank()
        val bodyChanged = _bodyTextValue.value.text != initialSnapshotBody && _bodyTextValue.value.text.isNotBlank()
        val urlChanged = (_url.value != initialSnapshotUrl && _url.value.isNotBlank()) ||
            _linkItems.value.any { it.url.isNotBlank() || it.caption.isNotBlank() }
        if (_activeDraftId.value != null) {
            return _title.value != initialSnapshotTitle ||
                _bodyTextValue.value.text != initialSnapshotBody ||
                _url.value != initialSnapshotUrl
        }
        return titleChanged || bodyChanged || urlChanged
    }

    fun resumeDraft(draft: PostCardItem) {
        if (isEditMode) return
        _activeDraftId.value = draft.id
        _postType.value = draft.postType
        _selectedCommunityId.value = draft.communityId
        _selectedFlairId.value = draft.flairId
        _title.value = draft.title
        val body = draft.bodyText.orEmpty()
        _bodyTextValue.value = TextFieldValue(body, TextRange(body.length))
        _url.value = draft.url.orEmpty()
        _selectedVideoUri.value = null
        _selectedVideoName.value = null
        _selectedImageUris.value = emptyList()
        _deleteOriginal.value = false
        _draftHasSavedVideo.value = draft.postType == PostType.VIDEO && !draft.localVideoPath.isNullOrBlank()
        _draftSavedImageCount.value = if (draft.postType == PostType.IMAGE) {
            draft.mediaCount.coerceAtLeast(if (!draft.localImagePath.isNullOrBlank()) 1 else 0)
        } else {
            0
        }
        initialSnapshotTitle = draft.title
        initialSnapshotBody = body
        initialSnapshotUrl = draft.url.orEmpty()
        _errorMessage.value = null
    }

    fun clearActiveDraft() {
        _activeDraftId.value = null
        _draftHasSavedVideo.value = false
        _draftSavedImageCount.value = 0
        _title.value = ""
        _bodyTextValue.value = TextFieldValue("")
        _url.value = ""
        _linkItems.value = listOf(LinkDraftInput(""))
        _selectedVideoUri.value = null
        _selectedVideoName.value = null
        _selectedImageUris.value = emptyList()
        _deleteOriginal.value = false
        initialSnapshotTitle = ""
        initialSnapshotBody = ""
        initialSnapshotUrl = ""
        _errorMessage.value = null
    }

    fun deleteDraft(draftId: Long) {
        viewModelScope.launch {
            repository.deletePost(draftId)
            if (_activeDraftId.value == draftId) {
                clearActiveDraft()
            }
        }
    }

    fun setPostType(type: PostType) {
        if (!isEditMode && _activeDraftId.value == null) {
            _postType.value = type
            _errorMessage.value = null
        }
    }

    fun selectCommunity(id: Long) {
        _selectedCommunityId.value = id
        _selectedFlairId.value = null
    }

    fun selectFlair(id: Long?) {
        _selectedFlairId.value = if (_selectedFlairId.value == id) null else id
    }

    fun setTitle(value: String) {
        _title.value = value
        _errorMessage.value = null
    }

    fun setBodyTextValue(value: TextFieldValue) {
        _bodyTextValue.value = value
    }

    fun applyMarkdown(action: MarkdownAction) {
        _bodyTextValue.value = applyMarkdownAction(_bodyTextValue.value, action)
    }

    fun setUrl(value: String) {
        _url.value = value
        _errorMessage.value = null
    }

    fun addLinkItem() {
        _linkItems.value = _linkItems.value + LinkDraftInput("")
    }

    fun updateLinkUrl(index: Int, newUrl: String) {
        val current = _linkItems.value.toMutableList()
        if (index in current.indices) {
            current[index] = current[index].copy(url = newUrl)
            _linkItems.value = current
            _url.value = current.firstOrNull { it.url.isNotBlank() }?.url.orEmpty()
            _errorMessage.value = null
        }
    }

    fun updateLinkCaption(index: Int, newCaption: String) {
        val current = _linkItems.value.toMutableList()
        if (index in current.indices) {
            current[index] = current[index].copy(caption = newCaption)
            _linkItems.value = current
        }
    }

    fun removeLinkItem(index: Int) {
        val current = _linkItems.value.toMutableList()
        if (current.size > 1 && index in current.indices) {
            current.removeAt(index)
            _linkItems.value = current
            _url.value = current.firstOrNull { it.url.isNotBlank() }?.url.orEmpty()
        }
    }

    fun setSelectedVideo(uri: Uri?) {
        _selectedVideoUri.value = uri
        _errorMessage.value = null
        if (uri != null) {
            val name = mediaStorage.queryDisplayName(uri)
            _selectedVideoName.value = name ?: "Selected video"
            if (_title.value.isBlank() && !name.isNullOrBlank()) {
                val clean = FormatUtils.sanitizeMediaTitle(name)
                if (clean.isNotBlank()) _title.value = clean
            }
        } else {
            _selectedVideoName.value = null
        }
    }

    fun setSelectedAudio(uri: Uri?) {
        _selectedAudioUri.value = uri
        _errorMessage.value = null
        if (uri != null) {
            val name = mediaStorage.queryDisplayName(uri)
            _selectedAudioName.value = name ?: "Selected audio"
            if (_title.value.isBlank() && !name.isNullOrBlank()) {
                val clean = FormatUtils.sanitizeMediaTitle(name)
                if (clean.isNotBlank()) _title.value = clean
            }
        } else {
            _selectedAudioName.value = null
        }
    }

    fun addSelectedImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _errorMessage.value = null
        val existing = _selectedImageUris.value.map { it.first }.toSet()
        val added = uris.filterNot { it in existing }.map { uri ->
            uri to (mediaStorage.queryDisplayName(uri) ?: "Image")
        }
        if (added.isNotEmpty()) {
            _selectedImageUris.value = _selectedImageUris.value + added
            if (_title.value.isBlank()) {
                val clean = FormatUtils.sanitizeMediaTitle(added.first().second)
                if (clean.isNotBlank()) _title.value = clean
            }
        }
    }

    fun removeSelectedImageAt(index: Int) {
        val current = _selectedImageUris.value
        if (index in current.indices) {
            _selectedImageUris.value = current.toMutableList().apply { removeAt(index) }
        }
    }

    fun clearSelectedImages() {
        _selectedImageUris.value = emptyList()
    }

    fun setDeleteOriginal(checked: Boolean) {
        _deleteOriginal.value = checked
    }

    fun saveDraft(onSaved: (message: String) -> Unit) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null
            try {
                val communityId = _selectedCommunityId.value ?: repository.getDefaultCommunityId()
                repository.saveDraft(
                    existingDraftId = _activeDraftId.value,
                    communityId = communityId,
                    flairId = _selectedFlairId.value,
                    postType = _postType.value,
                    title = _title.value,
                    bodyText = _bodyTextValue.value.text,
                    rawUrl = _url.value,
                    newVideoUri = _selectedVideoUri.value,
                    newImageUris = _selectedImageUris.value.map { it.first },
                )
                onSaved("Draft saved")
            } catch (error: Exception) {
                _errorMessage.value = error.message ?: "Unable to save draft."
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun save(allowDuplicate: Boolean = false, onSaved: (message: String?) -> Unit) {
        if (_isSaving.value) return
        viewModelScope.launch {
            val communityId = _selectedCommunityId.value ?: repository.getDefaultCommunityId()
            val cleanTitle = _title.value.trim()
            val bodyText = _bodyTextValue.value.text
            val titleRequired = _postType.value == PostType.LINK || _postType.value == PostType.TEXT
            if (titleRequired && cleanTitle.isBlank()) {
                _errorMessage.value = "Please enter a title."
                return@launch
            }

            _isSaving.value = true
            _errorMessage.value = null
            _duplicateWarning.value = null
            try {
                // Duplicate detection (only for new posts unless user explicitly confirmed "Save anyway")
                if (editPostId == null && !allowDuplicate) {
                    val duplicate = when (_postType.value) {
                        PostType.LINK -> repository.findDuplicateByUrls(
                            _linkItems.value.map { it.url }.filter { it.isNotBlank() },
                        )
                        PostType.VIDEO -> _selectedVideoUri.value?.let { repository.findDuplicateByUriHash(it) }
                        PostType.AUDIO -> _selectedAudioUri.value?.let { repository.findDuplicateByUriHash(it) }
                        PostType.IMAGE -> {
                            val uris = _selectedImageUris.value.map { it.first }
                            if (uris.isNotEmpty()) repository.findDuplicateByUriHashes(uris) else null
                        }
                        PostType.TEXT -> null
                    }
                    if (duplicate != null) {
                        _duplicateWarning.value = duplicate
                        _isSaving.value = false
                        return@launch
                    }
                }

                val currentDraftId = _activeDraftId.value
                if (editPostId != null) {
                    repository.updatePostDetails(
                        postId = editPostId,
                        communityId = communityId,
                        flairId = _selectedFlairId.value,
                        title = cleanTitle,
                        bodyText = bodyText,
                        rawUrl = _url.value,
                        links = if (_postType.value == PostType.LINK) _linkItems.value else null,
                    )
                    onSaved("Post updated")
                } else if (currentDraftId != null) {
                    repository.publishDraft(
                        draftId = currentDraftId,
                        communityId = communityId,
                        flairId = _selectedFlairId.value,
                        title = cleanTitle,
                        bodyText = bodyText,
                        rawUrl = _url.value,
                        newVideoUri = _selectedVideoUri.value,
                        newImageUris = _selectedImageUris.value.map { it.first },
                        deleteOriginalAfterSave = _deleteOriginal.value,
                    )
                    onSaved("Draft published to vault.")
                } else {
                    when (_postType.value) {
                        PostType.VIDEO -> {
                            val uri = _selectedVideoUri.value
                                ?: throw IllegalArgumentException("Please select a video file.")
                            val outcome = repository.createVideoPostFromUri(
                                communityId = communityId,
                                flairId = _selectedFlairId.value,
                                title = cleanTitle,
                                bodyText = bodyText,
                                sourceUri = uri,
                                deleteOriginalAfterSave = _deleteOriginal.value,
                            )
                            val msg = when (outcome.originalDeleteResult) {
                                OriginalDeleteResult.Deleted -> "Video saved & original deleted."
                                OriginalDeleteResult.PermissionDenied -> "Video saved, but source app denied deleting the original."
                                OriginalDeleteResult.Unsupported -> "Video saved, but original file could not be deleted by provider."
                                null -> "Video saved to vault."
                            }
                            onSaved(msg)
                        }

                        PostType.IMAGE -> {
                            val items = _selectedImageUris.value
                            if (items.isEmpty()) {
                                throw IllegalArgumentException("Please select at least one image or GIF.")
                            }
                            val outcome = repository.createGalleryPostFromUris(
                                communityId = communityId,
                                flairId = _selectedFlairId.value,
                                title = cleanTitle,
                                bodyText = bodyText,
                                sourceUris = items.map { it.first },
                                deleteOriginalAfterSave = _deleteOriginal.value,
                            )
                            val msg = buildString {
                                append(if (outcome.savedCount == 1) "Image saved to vault." else "Saved ${outcome.savedCount}-photo post.")
                                if (outcome.deletedOriginals > 0) append(" Deleted ${outcome.deletedOriginals} original(s).")
                                if (outcome.failedDeleteOriginals > 0) append(" ${outcome.failedDeleteOriginals} original(s) not deletable.")
                            }
                            onSaved(msg)
                        }

                        PostType.AUDIO -> {
                            val uri = _selectedAudioUri.value
                                ?: throw IllegalArgumentException("Please select an audio file (.mp3, .m4a, .wav, .ogg, .aac).")
                            val outcome = repository.createAudioPostFromUri(
                                communityId = communityId,
                                flairId = _selectedFlairId.value,
                                title = cleanTitle,
                                bodyText = bodyText,
                                sourceUri = uri,
                                deleteOriginalAfterSave = _deleteOriginal.value,
                            )
                            val msg = when (outcome.originalDeleteResult) {
                                OriginalDeleteResult.Deleted -> "Audio saved & original deleted."
                                OriginalDeleteResult.PermissionDenied -> "Audio saved, but source app denied deleting the original."
                                OriginalDeleteResult.Unsupported -> "Audio saved, but original file could not be deleted."
                                null -> "Audio saved to vault."
                            }
                            onSaved(msg)
                        }

                        PostType.LINK -> {
                            repository.createMultiLinkPost(
                                communityId = communityId,
                                flairId = _selectedFlairId.value,
                                title = cleanTitle,
                                links = _linkItems.value,
                                bodyText = bodyText,
                            )
                            val count = _linkItems.value.count { it.url.isNotBlank() }
                            onSaved(if (count > 1) "Saved $count links to vault." else "Link saved to vault.")
                        }

                        PostType.TEXT -> {
                            repository.createTextPost(
                                communityId = communityId,
                                flairId = _selectedFlairId.value,
                                title = cleanTitle,
                                bodyText = bodyText,
                            )
                            onSaved("Post saved to vault.")
                        }
                    }
                }
            } catch (error: Exception) {
                _errorMessage.value = error.message ?: "Unable to save post."
            } finally {
                _isSaving.value = false
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun CreatePostScreen(
    viewModel: CreatePostViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val communities by viewModel.communities.collectAsState()
    val drafts by viewModel.drafts.collectAsState()
    val activeDraftId by viewModel.activeDraftId.collectAsState()
    val draftHasSavedVideo by viewModel.draftHasSavedVideo.collectAsState()
    val draftSavedImageCount by viewModel.draftSavedImageCount.collectAsState()
    val selectedCommunityId by viewModel.selectedCommunityId.collectAsState()
    val flairs by viewModel.flairs.collectAsState()
    val selectedFlairId by viewModel.selectedFlairId.collectAsState()
    val postType by viewModel.postType.collectAsState()
    val title by viewModel.title.collectAsState()
    val bodyTextValue by viewModel.bodyTextValue.collectAsState()
    val url by viewModel.url.collectAsState()
    val linkItems by viewModel.linkItems.collectAsState()
    val videoUri by viewModel.selectedVideoUri.collectAsState()
    val videoName by viewModel.selectedVideoName.collectAsState()
    val audioUri by viewModel.selectedAudioUri.collectAsState()
    val audioName by viewModel.selectedAudioName.collectAsState()
    val selectedImages by viewModel.selectedImageUris.collectAsState()
    val deleteOriginal by viewModel.deleteOriginal.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val duplicateWarning by viewModel.duplicateWarning.collectAsState()

    var communityDropdownExpanded by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var isBodyFocused by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

    val handleBackAttempt = {
        if (!isSaving) {
            if (viewModel.hasUnsavedDraftContent()) {
                showDiscardDialog = true
            } else {
                onBack()
            }
        }
    }

    BackHandler(enabled = !isSaving) {
        handleBackAttempt()
    }

    // OpenDocument returns a document URI compatible with DocumentsContract.deleteDocument
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setSelectedVideo(uri)
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setSelectedAudio(uri)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.addSelectedImages(uris)
        }
    }

    LaunchedEffect(communities, selectedCommunityId) {
        if (selectedCommunityId == null && communities.isNotEmpty()) {
            viewModel.selectCommunity(communities.first().id)
        }
    }

    val selectedCommunity = communities.firstOrNull { it.id == selectedCommunityId }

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
                    IconButton(onClick = handleBackAttempt, enabled = !isSaving) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = when {
                            viewModel.isEditMode -> "Edit Post"
                            activeDraftId != null -> "Edit Draft"
                            else -> "Create Post"
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                actions = {
                    if (!viewModel.isEditMode && viewModel.hasUnsavedDraftContent()) {
                        TextButton(
                            enabled = !isSaving,
                            onClick = {
                                viewModel.saveDraft { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    onBack()
                                }
                            },
                        ) {
                            Text("Save Draft")
                        }
                    }
                },
            )
        },
        bottomBar = {
            AnimatedVisibility(
                visible = isBodyFocused,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                MarkdownToolbar(
                    onAction = viewModel::applyMarkdown,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Drafts selector bar (create mode only)
            if (!viewModel.isEditMode && drafts.isNotEmpty()) {
                Surface(
                    color = VaultSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, VaultBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Drafts,
                                    contentDescription = null,
                                    tint = VaultPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Drafts (${drafts.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = VaultTextPrimary,
                                )
                            }
                            if (activeDraftId != null) {
                                Text(
                                    text = "New Blank",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VaultPrimary,
                                    modifier = Modifier.clickable { viewModel.clearActiveDraft() },
                                )
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(drafts, key = { it.id }) { draft ->
                                val isSelected = activeDraftId == draft.id
                                val draftLabel = draft.title.ifBlank {
                                    draft.bodyText?.lineSequence()?.firstOrNull()?.take(20)?.ifBlank { null }
                                        ?: when (draft.postType) {
                                            PostType.VIDEO -> "Video Draft"
                                            PostType.IMAGE -> "Photo Draft"
                                            PostType.AUDIO -> "Audio Draft"
                                            PostType.LINK -> "Link Draft"
                                            PostType.TEXT -> "Untitled Draft"
                                        }
                                }
                                AssistChip(
                                    onClick = { viewModel.resumeDraft(draft) },
                                    label = {
                                        Text(
                                            text = draftLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Delete draft",
                                            tint = if (isSelected) VaultPrimary else VaultError,
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { viewModel.deleteDraft(draft.id) },
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = if (isSelected) VaultPrimary.copy(alpha = 0.18f) else VaultBackground,
                                        labelColor = if (isSelected) VaultPrimary else VaultTextPrimary,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            if (!viewModel.isEditMode && activeDraftId == null) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    PostType.entries.forEachIndexed { index, type ->
                        SegmentedButton(
                            selected = postType == type,
                            onClick = { viewModel.setPostType(type) },
                            shape = SegmentedButtonDefaults.itemShape(index, PostType.entries.size),
                        ) {
                            Text(
                                when (type) {
                                    PostType.VIDEO -> "Video"
                                    PostType.IMAGE -> "Image"
                                    PostType.AUDIO -> "Audio"
                                    PostType.LINK -> "Link"
                                    PostType.TEXT -> "Text"
                                },
                            )
                        }
                    }
                }
            }

            // Community dropdown
            ExposedDropdownMenuBox(
                expanded = communityDropdownExpanded,
                onExpandedChange = { communityDropdownExpanded = !communityDropdownExpanded },
            ) {
                OutlinedTextField(
                    value = selectedCommunity?.let { FormatUtils.formatCommunityName(it.name) } ?: "Select community",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Community") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = communityDropdownExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = communityDropdownExpanded,
                    onDismissRequest = { communityDropdownExpanded = false },
                ) {
                    communities.forEach { community ->
                        DropdownMenuItem(
                            text = { Text(FormatUtils.formatCommunityName(community.name)) },
                            onClick = {
                                viewModel.selectCommunity(community.id)
                                communityDropdownExpanded = false
                            },
                        )
                    }
                }
            }

            // Flair picker
            if (flairs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Flair (optional)",
                        style = MaterialTheme.typography.labelLarge,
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
                                onClick = { viewModel.selectFlair(flair.id) },
                            )
                        }
                    }
                }
            }

            // Title input
            val isMediaPost = postType == PostType.VIDEO || postType == PostType.IMAGE || postType == PostType.AUDIO
            OutlinedTextField(
                value = title,
                onValueChange = viewModel::setTitle,
                label = { Text(if (isMediaPost) "Title (optional)" else "Title *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Type-specific fields
            when (postType) {
                PostType.AUDIO -> {
                    if (!viewModel.isEditMode) {
                        Surface(
                            color = VaultSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, VaultBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        audioPickerLauncher.launch(
                                            arrayOf("audio/*", "audio/mpeg", "audio/mp4", "audio/wav", "audio/ogg", "audio/aac"),
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(
                                        imageVector = if (audioUri != null) Icons.Rounded.CheckCircle else Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        tint = if (audioUri != null) VaultGreen else VaultPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (audioUri != null) "Change Audio File" else "Pick Audio (.mp3, .m4a, .wav, .ogg, .aac)")
                                }
                                if (audioName != null) {
                                    Text(
                                        text = "Selected: $audioName",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = VaultTextSecondary,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.setDeleteOriginal(!deleteOriginal) },
                                    ) {
                                        Checkbox(
                                            checked = deleteOriginal,
                                            onCheckedChange = viewModel::setDeleteOriginal,
                                        )
                                        Column {
                                            Text(
                                                text = "Delete original file after saving",
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                            Text(
                                                text = "Only runs after secure copy succeeds.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VaultTextMuted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                PostType.VIDEO -> {
                    if (!viewModel.isEditMode) {
                        Surface(
                            color = VaultSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, VaultBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { videoPickerLauncher.launch(arrayOf("video/*")) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(
                                        imageVector = if (videoUri != null || draftHasSavedVideo) Icons.Rounded.CheckCircle else Icons.Rounded.VideoLibrary,
                                        contentDescription = null,
                                        tint = if (videoUri != null || draftHasSavedVideo) VaultGreen else VaultPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        when {
                                            videoUri != null -> "Change Video"
                                            draftHasSavedVideo -> "Replace Saved Draft Video"
                                            else -> "Pick Video from Device"
                                        },
                                    )
                                }
                                if (draftHasSavedVideo && videoUri == null) {
                                    Text(
                                        text = "Draft video is already saved privately in your vault.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = VaultGreen,
                                    )
                                }
                                if (videoName != null) {
                                    Text(
                                        text = "Selected: $videoName",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = VaultTextSecondary,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.setDeleteOriginal(!deleteOriginal) },
                                    ) {
                                        Checkbox(
                                            checked = deleteOriginal,
                                            onCheckedChange = viewModel::setDeleteOriginal,
                                        )
                                        Column {
                                            Text(
                                                text = "Delete original file after saving",
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                            Text(
                                                text = "Only runs after secure copy succeeds (if provider permits).",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VaultTextMuted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    MarkdownOutlinedTextField(
                        value = bodyTextValue,
                        onValueChange = viewModel::setBodyTextValue,
                        label = { Text("Notes (optional, Markdown supported)") },
                        minLines = 3,
                        maxLines = 200,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp, max = 220.dp),
                        onFocusChanged = { isBodyFocused = it },
                    )
                }

                PostType.IMAGE -> {
                    if (!viewModel.isEditMode) {
                        Surface(
                            color = VaultSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, VaultBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        imagePickerLauncher.launch(
                                            arrayOf("image/jpeg", "image/png", "image/webp", "image/gif", "image/*"),
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(
                                        imageVector = if (selectedImages.isNotEmpty() || draftSavedImageCount > 0) Icons.Rounded.CheckCircle else Icons.Rounded.Image,
                                        contentDescription = null,
                                        tint = if (selectedImages.isNotEmpty() || draftSavedImageCount > 0) VaultGreen else VaultPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        when {
                                            selectedImages.isNotEmpty() -> "Add More Images / GIFs (${selectedImages.size})"
                                            draftSavedImageCount > 0 -> "Add More Images ($draftSavedImageCount saved in draft)"
                                            else -> "Pick 1 or More Images / GIFs"
                                        },
                                    )
                                }
                                if (selectedImages.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${selectedImages.size} file(s) selected",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = VaultTextSecondary,
                                        )
                                        Text(
                                            text = "Clear all",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = VaultPrimary,
                                            modifier = Modifier.clickable { viewModel.clearSelectedImages() },
                                        )
                                    }
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        itemsIndexed(selectedImages) { index, (_, name) ->
                                            AssistChip(
                                                onClick = { viewModel.removeSelectedImageAt(index) },
                                                label = {
                                                    Text(
                                                        text = "${index + 1}. ${name.take(18)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                    )
                                                },
                                                trailingIcon = {
                                                    Icon(
                                                        Icons.Rounded.Close,
                                                        contentDescription = "Remove image",
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                },
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.setDeleteOriginal(!deleteOriginal) },
                                    ) {
                                        Checkbox(
                                            checked = deleteOriginal,
                                            onCheckedChange = viewModel::setDeleteOriginal,
                                        )
                                        Column {
                                            Text(
                                                text = if (selectedImages.size > 1) {
                                                    "Delete original files after saving"
                                                } else {
                                                    "Delete original file after saving"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                            Text(
                                                text = "Only runs after secure copy succeeds (if provider permits).",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VaultTextMuted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    MarkdownOutlinedTextField(
                        value = bodyTextValue,
                        onValueChange = viewModel::setBodyTextValue,
                        label = { Text("Notes (optional, Markdown supported)") },
                        minLines = 3,
                        maxLines = 200,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp, max = 220.dp),
                        onFocusChanged = { isBodyFocused = it },
                    )
                }

                PostType.LINK -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        linkItems.forEachIndexed { index, item ->
                            Surface(
                                color = VaultSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, VaultBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = if (linkItems.size > 1) "Link ${index + 1}" else "Link",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = VaultTextSecondary,
                                        )
                                        if (linkItems.size > 1) {
                                            IconButton(
                                                onClick = { viewModel.removeLinkItem(index) },
                                                modifier = Modifier.size(28.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove link",
                                                    tint = VaultError,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = item.url,
                                        onValueChange = { viewModel.updateLinkUrl(index, it) },
                                        label = { Text(if (index == 0) "URL *" else "URL") },
                                        placeholder = { Text("google.com or https://example.com") },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Uri,
                                            autoCorrectEnabled = false,
                                        ),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    val normalizedPreview = UrlMetadataParser.normalizeUrl(item.url)
                                    val previewDomain = UrlMetadataParser.extractDomain(item.url)
                                    if (!previewDomain.isNullOrBlank()) {
                                        Text(
                                            text = if (normalizedPreview != null &&
                                                !item.url.trim().startsWith("http://", ignoreCase = true) &&
                                                !item.url.trim().startsWith("https://", ignoreCase = true)
                                            ) {
                                                "Domain badge: $previewDomain • Will save as: $normalizedPreview"
                                            } else {
                                                "Domain badge: $previewDomain"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = VaultPrimary,
                                        )
                                    }
                                    OutlinedTextField(
                                        value = item.caption,
                                        onValueChange = { viewModel.updateLinkCaption(index, it) },
                                        label = { Text("Caption (optional)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = viewModel::addLinkItem,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Another Link")
                        }
                    }

                    MarkdownOutlinedTextField(
                        value = bodyTextValue,
                        onValueChange = viewModel::setBodyTextValue,
                        label = { Text("Notes (optional, Markdown supported)") },
                        minLines = 3,
                        maxLines = 200,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp, max = 220.dp),
                        onFocusChanged = { isBodyFocused = it },
                    )
                }

                PostType.TEXT -> {
                    MarkdownOutlinedTextField(
                        value = bodyTextValue,
                        onValueChange = viewModel::setBodyTextValue,
                        label = { Text("Body Text (Markdown supported)") },
                        minLines = 5,
                        maxLines = 500,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 280.dp),
                        onFocusChanged = { isBodyFocused = it },
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = {
                    viewModel.save(allowDuplicate = false) { message ->
                        if (!message.isNullOrBlank()) {
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        }
                        onBack()
                    }
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = VaultBackground,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Saving…")
                } else {
                    Text(
                        when {
                            viewModel.isEditMode -> "Save Changes"
                            activeDraftId != null -> "Publish Draft"
                            else -> "Save to Vault"
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = VaultSurface,
            title = { Text("Save draft before leaving?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "You have unsaved changes. Save them as a draft to finish later, or discard them.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VaultTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDialog = false
                        viewModel.saveDraft { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            onBack()
                        }
                    },
                ) {
                    Text("Save Draft")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            onBack()
                        },
                    ) {
                        Text("Discard", color = VaultError)
                    }
                    TextButton(onClick = { showDiscardDialog = false }) {
                        Text("Cancel")
                    }
                }
            },
        )
    }

    duplicateWarning?.let { match ->
        ConfirmActionDialog(
            title = "Already saved in ${FormatUtils.formatCommunityName(match.communityName)}",
            message = "A matching post (\"${match.title}\") is already in ${FormatUtils.formatCommunityName(match.communityName)}. Save anyway?",
            confirmText = "Save Anyway",
            onConfirm = {
                viewModel.save(allowDuplicate = true) { message ->
                    if (!message.isNullOrBlank()) {
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                    onBack()
                }
            },
            onDismiss = viewModel::dismissDuplicateWarning,
        )
    }
}
