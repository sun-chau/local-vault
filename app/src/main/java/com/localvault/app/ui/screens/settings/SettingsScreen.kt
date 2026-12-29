package com.localvault.app.ui.screens.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localvault.app.data.local.db.StorageBreakdown
import com.localvault.app.data.local.db.TrashAutoEmptyOption
import com.localvault.app.data.local.db.VaultInsights
import com.localvault.app.data.repository.BackupRepository
import com.localvault.app.data.repository.MergeImportSummary
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.security.AppDisguiseManager
import com.localvault.app.data.security.AppDisguiseOption
import com.localvault.app.data.security.AppLockManager
import com.localvault.app.data.security.LockTimeoutOption
import com.localvault.app.data.security.PinCrypto
import com.localvault.app.data.storage.FormatUtils
import com.localvault.app.data.storage.StorageUsageStats
import com.localvault.app.ui.components.ConfirmActionDialog
import com.localvault.app.ui.components.LocalThumbnailCache
import com.localvault.app.ui.theme.AppThemePreset
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextMuted
import com.localvault.app.ui.theme.VaultTextPrimary
import com.localvault.app.ui.theme.VaultTextSecondary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsViewModel(
    private val vaultRepository: VaultRepository,
    private val backupRepository: BackupRepository,
    val appLockManager: AppLockManager,
) : ViewModel() {
    private val _storageStats = MutableStateFlow(
        StorageUsageStats(
            videoBytes = 0L,
            videoCount = 0,
            imageBytes = 0L,
            imageCount = 0,
            thumbBytes = 0L,
            thumbCount = 0,
        ),
    )
    val storageStats: StateFlow<StorageUsageStats> = _storageStats.asStateFlow()

    private val _storageBreakdown = MutableStateFlow(StorageBreakdown(emptyList(), emptyList()))
    val storageBreakdown: StateFlow<StorageBreakdown> = _storageBreakdown.asStateFlow()

    private val _vaultInsights = MutableStateFlow(VaultInsights())
    val vaultInsights: StateFlow<VaultInsights> = _vaultInsights.asStateFlow()

    val trashedCount: StateFlow<Int> = MutableStateFlow(0).also { flow ->
        viewModelScope.launch {
            vaultRepository.observeTrashedPosts().collect { flow.value = it.size }
        }
    }

    private val _trashAutoEmptyOption = MutableStateFlow(vaultRepository.getTrashAutoEmptyOption())
    val trashAutoEmptyOption: StateFlow<TrashAutoEmptyOption> = _trashAutoEmptyOption.asStateFlow()

    fun setTrashAutoEmptyOption(option: TrashAutoEmptyOption, onPurged: (Int) -> Unit) {
        vaultRepository.setTrashAutoEmptyOption(option)
        _trashAutoEmptyOption.value = option
        if (option != TrashAutoEmptyOption.NEVER) {
            viewModelScope.launch {
                val removed = vaultRepository.purgeExpiredTrashIfEnabled()
                if (removed > 0) {
                    refreshStorage()
                    onPurged(removed)
                }
            }
        }
    }

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _busyMessage = MutableStateFlow<String?>(null)
    val busyMessage: StateFlow<String?> = _busyMessage.asStateFlow()

    fun refreshStorage() {
        viewModelScope.launch {
            _storageStats.value = vaultRepository.getStorageUsage()
            _storageBreakdown.value = vaultRepository.getStorageBreakdown()
            _vaultInsights.value = vaultRepository.getVaultInsights()
        }
    }

    fun cleanupOrphans(onDone: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Scanning vault storage…"
            try {
                val result = vaultRepository.cleanupOrphanedFiles()
                refreshStorage()
                val msg = if (result.deletedFiles == 0) {
                    "No orphaned files found."
                } else {
                    "Removed ${result.deletedFiles} orphaned file(s) (${FormatUtils.formatBytes(result.reclaimedBytes)} freed)."
                }
                onDone(msg)
            } catch (error: Exception) {
                onDone(error.message ?: "Cleanup failed.")
            } finally {
                _isBusy.value = false
                _busyMessage.value = null
            }
        }
    }

    fun exportVault(uri: Uri, password: String? = null, onDone: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = if (!password.isNullOrBlank()) "Encrypting & exporting backup…" else "Exporting backup archive…"
            try {
                val summary = backupRepository.exportVaultToZip(uri, password)
                val encTag = if (!password.isNullOrBlank()) " (AES-256 encrypted)" else ""
                onDone(
                    "Exported DB + ${summary.mediaFileCount} media file(s)$encTag (${FormatUtils.formatBytes(summary.totalBytes)}).",
                )
            } catch (error: Exception) {
                onDone("Export failed: ${error.message ?: "Unknown error"}")
            } finally {
                _isBusy.value = false
                _busyMessage.value = null
            }
        }
    }

    fun checkBackupEncrypted(uri: Uri, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            onResult(backupRepository.isBackupEncrypted(uri))
        }
    }

    fun mergeVault(uri: Uri, password: String? = null, onDone: (Result<MergeImportSummary>) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = if (!password.isNullOrBlank()) "Decrypting & merging backup…" else "Merging backup archive…"
            try {
                val summary = backupRepository.mergeVaultFromZip(uri, password)
                LocalThumbnailCache.clear()
                refreshStorage()
                onDone(Result.success(summary))
            } catch (error: Exception) {
                onDone(Result.failure(error))
            } finally {
                _isBusy.value = false
                _busyMessage.value = null
            }
        }
    }

    fun restoreVault(uri: Uri, password: String? = null, onDone: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = if (!password.isNullOrBlank()) "Decrypting & restoring backup…" else "Validating & restoring backup…"
            try {
                val summary = backupRepository.restoreVaultFromZip(uri, password)
                LocalThumbnailCache.clear()
                refreshStorage()
                onDone("Restored DB + ${summary.mediaFileCount} media file(s).")
            } catch (error: Exception) {
                onDone("Restore failed: ${error.message ?: "Invalid archive"}")
            } finally {
                _isBusy.value = false
                _busyMessage.value = null
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    themePreset: AppThemePreset = AppThemePreset.MIDNIGHT_SLATE,
    onSelectThemePreset: (AppThemePreset) -> Unit = {},
    onOpenTrash: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val isDecoyMode by viewModel.appLockManager.isDecoyMode.collectAsState()
    val hasDecoyPin by viewModel.appLockManager.hasDecoyPin.collectAsState()
    val expectedPinLength by viewModel.appLockManager.expectedPinLength.collectAsState()
    val biometricEnabled by viewModel.appLockManager.biometricEnabled.collectAsState()
    val lockTimeout by viewModel.appLockManager.lockTimeout.collectAsState()
    val lockOnScreenOff by viewModel.appLockManager.lockOnScreenOff.collectAsState()
    val canBio = remember { viewModel.appLockManager.canUseBiometric() }
    val storageStats by viewModel.storageStats.collectAsState()
    val storageBreakdown by viewModel.storageBreakdown.collectAsState()
    val vaultInsights by viewModel.vaultInsights.collectAsState()
    val trashedCount by viewModel.trashedCount.collectAsState()
    val trashAutoEmptyOption by viewModel.trashAutoEmptyOption.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val busyMessage by viewModel.busyMessage.collectAsState()

    var activeDisguise by remember { mutableStateOf(AppDisguiseManager.getActiveDisguise(context)) }
    var breakdownExpanded by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showDecoyPinDialog by remember { mutableStateOf(false) }
    var showDisguiseDialog by remember { mutableStateOf(false) }
    var showTimeoutDialog by remember { mutableStateOf(false) }
    var showTrashAutoEmptyDialog by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingImportPassword by remember { mutableStateOf<String?>(null) }
    var pendingEncryptedPromptUri by remember { mutableStateOf<Uri?>(null) }
    var pendingReplaceUri by remember { mutableStateOf<Uri?>(null) }
    var encryptExportBackup by remember { mutableStateOf(false) }
    var showExportPasswordDialog by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    var mergeResultSummary by remember { mutableStateOf<MergeImportSummary?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshStorage()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val pw = pendingExportPassword
        pendingExportPassword = null
        if (uri != null) {
            viewModel.exportVault(uri, pw) { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.checkBackupEncrypted(uri) { isEncrypted ->
                if (isEncrypted) {
                    pendingEncryptedPromptUri = uri
                } else {
                    pendingImportPassword = null
                    pendingImportUri = uri
                }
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
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !isBusy) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isBusy) {
                item {
                    Surface(
                        color = VaultSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, VaultPrimary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                color = VaultPrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = busyMessage ?: "Working…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = VaultTextPrimary,
                            )
                        }
                    }
                }
            }

            // Vault Insights Summary Card
            item {
                SettingsSectionCard(title = "Vault Insights") {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${vaultInsights.totalPosts} Total Post${if (vaultInsights.totalPosts == 1) "" else "s"}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = "${vaultInsights.completionPercent}% Watched",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = VaultPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { vaultInsights.completionPercent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = VaultPrimary,
                            trackColor = com.localvault.app.ui.theme.VaultSurfaceVariant,
                        )
                        Text(
                            text = "Videos: ${vaultInsights.videoCount} • Photos: ${vaultInsights.imageCount} • Audio: ${vaultInsights.audioCount} • Links: ${vaultInsights.linkCount} • Text: ${vaultInsights.textCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = VaultTextSecondary,
                        )
                        if (vaultInsights.topCommunities.isNotEmpty()) {
                            HorizontalDivider(color = VaultBorder.copy(alpha = 0.5f))
                            Text(
                                text = "Top Active Communities",
                                style = MaterialTheme.typography.labelMedium,
                                color = VaultTextSecondary,
                            )
                            vaultInsights.topCommunities.forEachIndexed { idx, (name, count) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${FormatUtils.formatCommunityName(name)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = "$count post${if (count == 1) "" else "s"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = VaultPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Appearance / Dark Theme Presets
            item {
                SettingsSectionCard(title = "Appearance") {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppThemePreset.entries.forEach { preset ->
                            val selected = preset == themePreset
                            Surface(
                                color = preset.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) VaultPrimary else preset.border,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectThemePreset(preset) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        // Mini swatch preview showing background + card + border
                                        Surface(
                                            color = preset.background,
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, preset.border),
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            androidx.compose.foundation.layout.Box(
                                                modifier = Modifier
                                                    .padding(4.dp)
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(preset.surface),
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = preset.label,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = VaultTextPrimary,
                                            )
                                            Text(
                                                text = preset.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VaultTextSecondary,
                                            )
                                        }
                                    }
                                    RadioButton(
                                        selected = selected,
                                        onClick = { onSelectThemePreset(preset) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Security Section
            item {
                SettingsSectionCard(title = "Security") {
                    SettingsRow(
                        icon = Icons.Rounded.Pin,
                        title = "Change PIN",
                        subtitle = "Update your 4–6 digit vault unlock PIN",
                        onClick = { showChangePinDialog = true },
                    )
                    HorizontalDivider(color = VaultBorder.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = if (canBio) VaultPrimary else VaultTextMuted,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Biometric Unlock", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (canBio) {
                                    "Use fingerprint or face to unlock"
                                } else {
                                    "No biometrics enrolled on this device"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = VaultTextSecondary,
                            )
                        }
                        Switch(
                            checked = biometricEnabled && canBio,
                            enabled = canBio,
                            onCheckedChange = { enabled ->
                                viewModel.appLockManager.setBiometricEnabled(enabled)
                            },
                        )
                    }
                    HorizontalDivider(color = VaultBorder.copy(alpha = 0.5f))
                    SettingsRow(
                        icon = Icons.Rounded.Timer,
                        title = "Auto-lock timeout",
                        subtitle = lockTimeout.label,
                        onClick = { showTimeoutDialog = true },
                    )
                    HorizontalDivider(color = VaultBorder.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.PhonelinkLock,
                            contentDescription = null,
                            tint = VaultPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Instant Lock on Screen Off", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Lock immediately whenever the screen turns off",
                                style = MaterialTheme.typography.bodyMedium,
                                color = VaultTextSecondary,
                            )
                        }
                        Switch(
                            checked = lockOnScreenOff,
                            onCheckedChange = { viewModel.appLockManager.setLockOnScreenOff(it) },
                        )
                    }
                    HorizontalDivider(color = VaultBorder.copy(alpha = 0.5f))
                    SettingsRow(
                        icon = Icons.Rounded.Lock,
                        title = "Lock Vault Now",
                        subtitle = "FLAG_SECURE is active to block screenshots & previews",
                        onClick = { viewModel.appLockManager.lockNow() },
                    )
                    if (!isDecoyMode) {
                        HorizontalDivider(color = VaultBorder.copy(alpha = 0.5f))
                        SettingsRow(
                            icon = Icons.Rounded.PersonOutline,
                            title = "Decoy / Guest PIN",
                            subtitle = if (hasDecoyPin) {
                                "Configured ($expectedPinLength digits) — opens guest-visible communities only"
                            } else {
                                "Optional separate PIN that opens only guest-visible communities"
                            },
                            onClick = { showDecoyPinDialog = true },
                        )
                        HorizontalDivider(color = VaultBorder.copy(alpha = 0.5f))
                        SettingsRow(
                            icon = Icons.Rounded.Apps,
                            title = "App Icon & Name Disguise",
                            subtitle = "Current: ${activeDisguise.label} (${activeDisguise.description})",
                            onClick = { showDisguiseDialog = true },
                        )
                    }
                }
            }

            // Storage Section
            item {
                SettingsSectionCard(title = "Private Storage") {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Storage,
                                contentDescription = null,
                                tint = VaultPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = FormatUtils.formatBytes(storageStats.totalBytes),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = "${storageStats.videoCount} video(s) (${FormatUtils.formatBytes(storageStats.videoBytes)}) • ${storageStats.imageCount} image(s)/GIF(s) (${FormatUtils.formatBytes(storageStats.imageBytes)}) • ${storageStats.audioCount} audio (${FormatUtils.formatBytes(storageStats.audioBytes)}) • ${storageStats.thumbCount} thumb(s) (${FormatUtils.formatBytes(storageStats.thumbBytes)}) • ${storageStats.avatarCount} avatar(s) • ${storageStats.bannerCount} banner(s)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VaultTextSecondary,
                                )
                            }
                        }

                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = {
                                viewModel.cleanupOrphans { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Clean Up Orphaned Files")
                        }

                        HorizontalDivider(color = VaultBorder.copy(alpha = 0.5f))

                        SettingsRow(
                            icon = Icons.Rounded.DeleteOutline,
                            title = "Recently Deleted",
                            subtitle = if (trashedCount == 0) {
                                "Trash is empty"
                            } else {
                                "$trashedCount item(s) waiting in Trash"
                            },
                            onClick = onOpenTrash,
                        )

                        HorizontalDivider(color = VaultBorder.copy(alpha = 0.5f))

                        SettingsRow(
                            icon = Icons.Rounded.Timer,
                            title = "Auto-Delete Trash",
                            subtitle = trashAutoEmptyOption.label,
                            onClick = { showTrashAutoEmptyDialog = true },
                        )

                        HorizontalDivider(color = VaultBorder.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { breakdownExpanded = !breakdownExpanded }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Storage Breakdown",
                                style = MaterialTheme.typography.titleSmall,
                                color = VaultPrimary,
                            )
                            Icon(
                                imageVector = if (breakdownExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (breakdownExpanded) "Collapse breakdown" else "Expand breakdown",
                                tint = VaultPrimary,
                            )
                        }

                        AnimatedVisibility(visible = breakdownExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (storageBreakdown.byCommunity.isNotEmpty()) {
                                    Text(
                                        text = "By Community",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = VaultTextSecondary,
                                    )
                                    storageBreakdown.byCommunity.forEach { item ->
                                        val dotColor = FormatUtils.parseColorOrDefault(item.colorHex)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                androidx.compose.foundation.layout.Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(dotColor),
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = FormatUtils.formatCommunityName(item.communityName),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Text(
                                                text = FormatUtils.formatBytes(item.bytes),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = VaultTextSecondary,
                                            )
                                        }
                                    }
                                }

                                if (storageBreakdown.largestFiles.isNotEmpty()) {
                                    HorizontalDivider(color = VaultBorder.copy(alpha = 0.4f))
                                    Text(
                                        text = "Top 5 Largest Files",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = VaultTextSecondary,
                                    )
                                    storageBreakdown.largestFiles.forEachIndexed { idx, fileItem ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${idx + 1}. ${fileItem.displayLabel}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                fileItem.communityName?.let { cname ->
                                                    Text(
                                                        text = FormatUtils.formatCommunityName(cname),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = VaultTextMuted,
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = FormatUtils.formatBytes(fileItem.sizeBytes),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = VaultPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Backup & Restore Section (hidden in Decoy Mode so guests cannot export real DB)
            if (!isDecoyMode) {
                item {
                    SettingsSectionCard(title = "Offline Backup & Restore (.zip)") {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Packages your Room database (WAL checkpointed) plus vault_videos/, vault_images/, vault_audio/, vault_thumbs/, vault_avatars/, and vault_banners/ into a single local archive. No cloud services are ever used.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = VaultTextSecondary,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { encryptExportBackup = !encryptExportBackup },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Encrypt backup with password",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "Uses AES-256-GCM + PBKDF2 offline encryption",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VaultTextSecondary,
                                    )
                                }
                                Switch(
                                    checked = encryptExportBackup,
                                    onCheckedChange = { encryptExportBackup = it },
                                )
                            }
                            Button(
                                enabled = !isBusy,
                                onClick = {
                                    if (encryptExportBackup) {
                                        showExportPasswordDialog = true
                                    } else {
                                        pendingExportPassword = null
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                        exportLauncher.launch("local_vault_backup_$stamp.zip")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Export Vault (.zip)")
                            }
                            OutlinedButton(
                                enabled = !isBusy,
                                onClick = {
                                    importLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Import / Restore Vault (.zip)")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTimeoutDialog) {
        AlertDialog(
            onDismissRequest = { showTimeoutDialog = false },
            containerColor = VaultSurface,
            title = { Text("Auto-lock timeout", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column {
                    LockTimeoutOption.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.appLockManager.setLockTimeout(option)
                                    showTimeoutDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = lockTimeout == option,
                                onClick = {
                                    viewModel.appLockManager.setLockTimeout(option)
                                    showTimeoutDialog = false
                                },
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(option.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimeoutDialog = false }) { Text("Close") }
            },
        )
    }

    if (showTrashAutoEmptyDialog) {
        AlertDialog(
            onDismissRequest = { showTrashAutoEmptyDialog = false },
            containerColor = VaultSurface,
            title = { Text("Auto-Delete Trash", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Permanently deletes trashed posts and their saved files automatically on app startup once expired.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VaultTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    TrashAutoEmptyOption.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setTrashAutoEmptyOption(option) { removed ->
                                        Toast.makeText(
                                            context,
                                            "Auto-deleted $removed expired item(s) from Trash.",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    showTrashAutoEmptyDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = trashAutoEmptyOption == option,
                                onClick = {
                                    viewModel.setTrashAutoEmptyOption(option) { removed ->
                                        Toast.makeText(
                                            context,
                                            "Auto-deleted $removed expired item(s) from Trash.",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    showTrashAutoEmptyDialog = false
                                },
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(option.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTrashAutoEmptyDialog = false }) { Text("Close") }
            },
        )
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            onDismiss = { showChangePinDialog = false },
            onSubmit = { current, next ->
                val ok = viewModel.appLockManager.changePin(current, next)
                if (ok) {
                    Toast.makeText(context, "PIN updated.", Toast.LENGTH_SHORT).show()
                    showChangePinDialog = false
                    null
                } else {
                    "Current PIN is incorrect."
                }
            },
        )
    }

    if (showDecoyPinDialog && !isDecoyMode) {
        DecoyPinDialog(
            requiredLength = expectedPinLength,
            hasExisting = hasDecoyPin,
            onDismiss = { showDecoyPinDialog = false },
            onSave = { decoyPin ->
                viewModel.appLockManager.setDecoyPin(decoyPin).fold(
                    onSuccess = {
                        Toast.makeText(context, "Decoy PIN saved.", Toast.LENGTH_SHORT).show()
                        showDecoyPinDialog = false
                        null
                    },
                    onFailure = { it.message ?: "Invalid Decoy PIN." },
                )
            },
            onDisable = {
                viewModel.appLockManager.clearDecoyPin()
                Toast.makeText(context, "Decoy PIN removed.", Toast.LENGTH_SHORT).show()
                showDecoyPinDialog = false
            },
        )
    }

    if (showDisguiseDialog && !isDecoyMode) {
        AlertDialog(
            onDismissRequest = { showDisguiseDialog = false },
            containerColor = VaultSurface,
            title = { Text("App Icon & Name Disguise", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Your launcher icon and name may take a few seconds to refresh after switching.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VaultTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    AppDisguiseOption.entries.forEach { option ->
                        val selectDisguise = {
                            AppDisguiseManager.applyDisguise(context, option)
                            activeDisguise = option
                            showDisguiseDialog = false
                            Toast.makeText(
                                context,
                                "App disguised as ${option.label}. Launcher will refresh shortly.",
                                Toast.LENGTH_LONG,
                            ).show()
                            viewModel.appLockManager.lockNow()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = selectDisguise)
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = activeDisguise == option,
                                onClick = selectDisguise,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(option.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    option.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VaultTextSecondary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDisguiseDialog = false }) { Text("Close") }
            },
        )
    }

    if (showExportPasswordDialog) {
        var pw by remember { mutableStateOf("") }
        var confirmPw by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showExportPasswordDialog = false },
            containerColor = VaultSurface,
            title = { Text("Encrypt Backup Password", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose a strong password to encrypt this .zip with AES-256-GCM. It cannot be recovered if forgotten.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VaultTextSecondary,
                    )
                    OutlinedTextField(
                        value = pw,
                        onValueChange = {
                            pw = it
                            err = null
                        },
                        label = { Text("Backup password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmPw,
                        onValueChange = {
                            confirmPw = it
                            err = null
                        },
                        label = { Text("Confirm password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!err.isNullOrBlank()) {
                        Text(err.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            pw.length < 4 -> err = "Password must be at least 4 characters."
                            pw != confirmPw -> err = "Passwords do not match."
                            else -> {
                                pendingExportPassword = pw
                                showExportPasswordDialog = false
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportLauncher.launch("local_vault_backup_enc_$stamp.zip")
                            }
                        }
                    },
                ) {
                    Text("Export Encrypted")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportPasswordDialog = false }) { Text("Cancel") }
            },
        )
    }

    pendingEncryptedPromptUri?.let { uri ->
        var pw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingEncryptedPromptUri = null },
            containerColor = VaultSurface,
            title = { Text("Encrypted Backup", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "This archive is encrypted with AES-256-GCM. Enter the backup password to unlock it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VaultTextSecondary,
                    )
                    OutlinedTextField(
                        value = pw,
                        onValueChange = { pw = it },
                        label = { Text("Backup password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pw.isNotBlank(),
                    onClick = {
                        pendingImportPassword = pw
                        pendingEncryptedPromptUri = null
                        pendingImportUri = uri
                    },
                ) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingEncryptedPromptUri = null }) { Text("Cancel") }
            },
        )
    }

    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            containerColor = VaultSurface,
            title = { Text("Import Backup (.zip)", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose how to import this archive:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VaultTextSecondary,
                    )
                    Text(
                        text = "• Merge with Existing (Recommended): Adds new communities & posts, skips duplicate files, merges new notes, and un-deletes matching posts from Trash.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VaultTextSecondary,
                    )
                    Text(
                        text = "• Replace All: Wipes your current vault database and replaces all media files with the archive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = com.localvault.app.ui.theme.VaultError,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pw = pendingImportPassword
                        pendingImportUri = null
                        viewModel.mergeVault(uri, pw) { result ->
                            result.onSuccess { summary ->
                                mergeResultSummary = summary
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    "Merge failed: ${err.message ?: "Invalid archive"}",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    },
                ) {
                    Text("Merge")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            pendingImportUri = null
                            pendingReplaceUri = uri
                        },
                    ) {
                        Text("Replace All", color = com.localvault.app.ui.theme.VaultError)
                    }
                    TextButton(onClick = { pendingImportUri = null }) {
                        Text("Cancel")
                    }
                }
            },
        )
    }

    pendingReplaceUri?.let { uri ->
        ConfirmActionDialog(
            title = "Replace entire vault?",
            message = "WARNING: This will permanently WIPE your current database, videos, images, audio, thumbnails, avatars, and banners and replace them with this archive. Your PIN and lock settings remain unchanged.",
            confirmText = "Wipe & Replace",
            isDestructive = true,
            onDismiss = { pendingReplaceUri = null },
            onConfirm = {
                val pw = pendingImportPassword
                pendingImportPassword = null
                pendingReplaceUri = null
                viewModel.restoreVault(uri, pw) { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            },
        )
    }

    mergeResultSummary?.let { summary ->
        AlertDialog(
            onDismissRequest = { mergeResultSummary = null },
            containerColor = VaultSurface,
            title = { Text("Merge Complete", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(summary.toDisplayMessage(), style = MaterialTheme.typography.bodyMedium)
                    if (summary.communitiesCreated > 0) {
                        Text(
                            text = "Created ${summary.communitiesCreated} new communit${if (summary.communitiesCreated == 1) "y" else "ies"}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = VaultTextSecondary,
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { mergeResultSummary = null }) { Text("Done") }
            },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(color = VaultPrimary),
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Surface(
            color = VaultSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, VaultBorder.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = VaultPrimary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VaultTextSecondary)
        }
    }
}

@Composable
private fun ChangePinDialog(
    onDismiss: () -> Unit,
    onSubmit: (currentPin: String, newPin: String) -> String?,
) {
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VaultSurface,
        title = { Text("Change PIN", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) currentPin = it },
                    label = { Text("Current PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) newPin = it },
                    label = { Text("New PIN (4–6 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                    label = { Text("Confirm new PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!error.isNullOrBlank()) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        !PinCrypto.isValidPin(newPin) -> error = "New PIN must be 4 to 6 digits."
                        newPin != confirmPin -> error = "New PINs do not match."
                        else -> error = onSubmit(currentPin, newPin)
                    }
                },
            ) {
                Text("Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun DecoyPinDialog(
    requiredLength: Int,
    hasExisting: Boolean,
    onDismiss: () -> Unit,
    onSave: (decoyPin: String) -> String?,
    onDisable: () -> Unit,
) {
    var decoyPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VaultSurface,
        title = { Text("Decoy / Guest PIN", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Must be $requiredLength digits (same length as your Real PIN) and different from it. Mark safe communities as \"Visible in Guest/Decoy Mode\" in Edit Community.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VaultTextSecondary,
                )
                OutlinedTextField(
                    value = decoyPin,
                    onValueChange = { if (it.length <= requiredLength && it.all(Char::isDigit)) decoyPin = it },
                    label = { Text("Decoy PIN ($requiredLength digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= requiredLength && it.all(Char::isDigit)) confirmPin = it },
                    label = { Text("Confirm Decoy PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!error.isNullOrBlank()) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (hasExisting) {
                    TextButton(onClick = onDisable) {
                        Text("Remove Decoy PIN", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        decoyPin.length != requiredLength -> error = "Enter exactly $requiredLength digits."
                        decoyPin != confirmPin -> error = "PINs do not match."
                        else -> error = onSave(decoyPin)
                    }
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
