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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val _database = MutableStateFlow(LocalVaultDatabase.build(appContext))
    val databaseFlow: StateFlow<LocalVaultDatabase> = _database.asStateFlow()

    val securePreferences = SecurePreferences(appContext)
    val appLockManager = AppLockManager(appContext, securePreferences)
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

    val backupRepository = BackupRepository(
        context = appContext,
        mediaStorage = mediaStorageManager,
        getDatabase = { _database.value },
        closeDatabase = { _database.value.close() },
        reloadDatabase = { _database.value = LocalVaultDatabase.build(appContext) },
    )
}
