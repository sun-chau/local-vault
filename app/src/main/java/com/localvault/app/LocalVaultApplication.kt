package com.localvault.app

import android.app.Application
import com.localvault.app.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LocalVaultApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
        appContainer.appLockManager.attachToProcessLifecycle()
        appScope.launch {
            appContainer.vaultRepository.ensureSeeded()
            appContainer.vaultRepository.purgeExpiredTrashIfEnabled()
        }
    }
}
