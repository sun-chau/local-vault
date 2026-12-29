package com.localvault.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import com.localvault.app.data.security.LockState
import com.localvault.app.ui.navigation.LocalVaultApp
import com.localvault.app.ui.screens.lock.LockScreen
import com.localvault.app.ui.screens.lock.PinSetupScreen
import com.localvault.app.ui.theme.LocalVaultTheme
import com.localvault.app.ui.theme.VaultBackground

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as LocalVaultApplication).appContainer

        setContent {
            val themePreset by appContainer.themePreset.collectAsState()
            LocalVaultTheme(preset = themePreset) {
                val lockState by appContainer.appLockManager.lockState.collectAsState()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(VaultBackground),
                ) {
                    Crossfade(
                        targetState = lockState,
                        animationSpec = tween(durationMillis = 220),
                        label = "lockStateTransition",
                    ) { state ->
                        when (state) {
                            LockState.NEEDS_SETUP -> PinSetupScreen(appContainer.appLockManager)
                            LockState.LOCKED -> LockScreen(appContainer.appLockManager)
                            LockState.UNLOCKED -> LocalVaultApp(appContainer)
                        }
                    }
                }
            }
        }
    }
}
