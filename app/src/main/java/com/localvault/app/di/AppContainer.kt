package com.localvault.app.di

import android.content.Context
import com.localvault.app.data.local.db.LocalVaultDatabase
import com.localvault.app.data.repository.BackupRepository
import com.localvault.app.data.repository.VaultRepository
import com.localvault.app.data.security.AppLockManager
import com.localvault.app.data.security.SecurePreferences
import com.localvault.app.data.storage.MediaStorageManager
import com.localvault.app.data.storage.OriginalFileDeleter
import com.localvault.app.data.storage.ThumbnailGenerator
import com.localvault.app.ui.components.FeedVideoController
import com.localvault.app.ui.theme.AppThemePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _database = MutableStateFlow(LocalVaultDatabase.build(appContext))
    val databaseFlow: StateFlow<LocalVaultDatabase> = _database.asStateFlow()

    val securePreferences = SecurePreferences(appContext)
    val appLockManager = AppLockManager(appContext, securePreferences)

    private val _themePreset = MutableStateFlow(AppThemePreset.fromId(securePreferences.themePresetId))
    val themePreset: StateFlow<AppThemePreset> = _themePreset.asStateFlow()

    private val _pendingHashtagSearch = MutableStateFlow<String?>(null)
    val pendingHashtagSearch: StateFlow<String?> = _pendingHashtagSearch.asStateFlow()

    fun triggerHashtagSearch(tag: String) {
        _pendingHashtagSearch.value = tag
    }

    fun consumePendingHashtagSearch() {
        _pendingHashtagSearch.value = null
    }

    fun setThemePreset(preset: AppThemePreset) {
        securePreferences.themePresetId = preset.id
        _themePreset.value = preset
    }
    val thumbnailGenerator = ThumbnailGenerator(appContext)
    val mediaStorageManager = MediaStorageManager(appContext, thumbnailGenerator)
    val originalFileDeleter = OriginalFileDeleter(appContext)

    val vaultRepository = VaultRepository(
        databaseFlow = databaseFlow,
        isDecoyModeFlow = appLockManager.isDecoyMode,
        mediaStorage = mediaStorageManager,
        originalFileDeleter = originalFileDeleter,
        securePreferences = securePreferences,
    )

    val sharedVideoController = FeedVideoController(
        context = appContext,
        scope = appScope,
        onPersistProgress = { postId, positionMs, durationMs, completed ->
            appScope.launch {
                vaultRepository.savePlaybackProgress(postId, positionMs, durationMs, completed)
            }
        },
    )

    val backupRepository = BackupRepository(
        context = appContext,
        mediaStorage = mediaStorageManager,
        getDatabase = { _database.value },
        closeDatabase = { _database.value.close() },
        reloadDatabase = { _database.value = LocalVaultDatabase.build(appContext) },
    )
}
