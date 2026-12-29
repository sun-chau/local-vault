package com.localvault.app.ui.screens.lock

import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.localvault.app.data.security.AppLockManager
import com.localvault.app.data.security.PinCrypto
import com.localvault.app.ui.components.NumericPinPad
import com.localvault.app.ui.components.PinDotsRow
import com.localvault.app.ui.theme.VaultBackground
import com.localvault.app.ui.theme.VaultError
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextSecondary

@Composable
fun PinSetupScreen(
    appLockManager: AppLockManager,
) {
    val canBio = remember { appLockManager.canUseBiometric() }
    var targetLength by remember { mutableIntStateOf(4) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isConfirmStep by remember { mutableStateOf(false) }
    var enableBiometric by remember { mutableStateOf(canBio) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val activeInput = if (isConfirmStep) confirmPin else firstPin

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VaultBackground)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(VaultPrimary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = VaultPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (isConfirmStep) "Confirm your PIN" else "Create Vault PIN",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isConfirmStep) {
                    "Re-enter your $targetLength-digit PIN to finish setup."
                } else {
                    "Stored locally with salted PBKDF2 hashing inside EncryptedSharedPreferences."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = VaultTextSecondary,
                textAlign = TextAlign.Center,
            )

            if (!isConfirmStep) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(4, 5, 6).forEach { length ->
                        FilterChip(
                            selected = targetLength == length,
                            onClick = {
                                targetLength = length
                                firstPin = ""
                                errorMessage = null
                            },
                            label = { Text("$length digits") },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            PinDotsRow(
                enteredLength = activeInput.length,
                dotCount = targetLength,
                isError = errorMessage != null,
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = errorMessage ?: " ",
                style = MaterialTheme.typography.bodyMedium,
                color = VaultError,
                textAlign = TextAlign.Center,
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (canBio) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = VaultPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Enable Biometric unlock",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Switch(
                        checked = enableBiometric,
                        onCheckedChange = { enableBiometric = it },
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            NumericPinPad(
                onDigit = { digit ->
                    errorMessage = null
                    if (!isConfirmStep) {
                        if (firstPin.length < targetLength) {
                            firstPin += digit
                            if (firstPin.length == targetLength) {
                                isConfirmStep = true
                            }
                        }
                    } else {
                        if (confirmPin.length < targetLength) {
                            confirmPin += digit
                            if (confirmPin.length == targetLength) {
                                if (confirmPin == firstPin) {
                                    appLockManager.setupPin(firstPin, enableBiometric)
                                } else {
                                    errorMessage = "PINs do not match. Try again."
                                    confirmPin = ""
                                }
                            }
                        }
                    }
                },
                onBackspace = {
                    errorMessage = null
                    if (!isConfirmStep) {
                        if (firstPin.isNotEmpty()) firstPin = firstPin.dropLast(1)
                    } else {
                        if (confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1)
                    }
                },
            )

            if (isConfirmStep) {
                TextButton(
                    onClick = {
                        isConfirmStep = false
                        firstPin = ""
                        confirmPin = ""
                        errorMessage = null
                    },
                ) {
                    Text("Change PIN length / start over")
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
fun LockScreen(
    appLockManager: AppLockManager,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricEnabled by appLockManager.biometricEnabled.collectAsState()
    val expectedLength by appLockManager.expectedPinLength.collectAsState()
    val cooldownSeconds by appLockManager.cooldownRemainingSeconds.collectAsState()
    val failedAttempts by appLockManager.failedAttempts.collectAsState()
    val canBio = remember { appLockManager.canUseBiometric() }
    val showBiometric = biometricEnabled && canBio && activity != null
    val isInCooldown = cooldownSeconds > 0

    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val triggerBiometric: () -> Unit = remember(activity) {
        {
            if (activity != null && showBiometric) {
                val executor = ContextCompat.getMainExecutor(activity)
                val prompt = BiometricPrompt(
                    activity,
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            appLockManager.unlockWithBiometric()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            // User can seamlessly fall back to PIN
                        }
                    },
                )
                val info = BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Unlock Local Vault")
                    .setSubtitle("Verify your identity to access your private vault")
                    .setNegativeButtonText("Use PIN")
                    .build()
                prompt.authenticate(info)
            }
        }
    }

    LaunchedEffect(showBiometric) {
        if (showBiometric) {
            triggerBiometric()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VaultBackground)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(28.dp))
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(VaultSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = VaultPrimary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Local Vault",
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Enter your PIN to unlock",
                style = MaterialTheme.typography.bodyMedium,
                color = VaultTextSecondary,
            )
            Spacer(modifier = Modifier.height(28.dp))
            PinDotsRow(
                enteredLength = enteredPin.length,
                dotCount = expectedLength.coerceIn(PinCrypto.MIN_PIN_LENGTH, PinCrypto.MAX_PIN_LENGTH),
                isError = errorMessage != null || isInCooldown,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = when {
                    isInCooldown -> "Too many wrong PIN attempts. Try again in ${cooldownSeconds}s."
                    errorMessage != null -> errorMessage.orEmpty()
                    else -> " "
                },
                style = MaterialTheme.typography.bodyMedium,
                color = VaultError,
                textAlign = TextAlign.Center,
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NumericPinPad(
                enabled = !isInCooldown,
                onDigit = { digit ->
                    if (isInCooldown) return@NumericPinPad
                    errorMessage = null
                    if (enteredPin.length < expectedLength) {
                        enteredPin += digit
                        if (enteredPin.length == expectedLength) {
                            val ok = appLockManager.unlockWithPin(enteredPin)
                            if (!ok) {
                                val nextRemaining = (AppLockManager.MAX_WRONG_PIN_ATTEMPTS - (failedAttempts + 1))
                                errorMessage = if (nextRemaining > 0) {
                                    "Incorrect PIN ($nextRemaining attempt${if (nextRemaining == 1) "" else "s"} left)."
                                } else {
                                    "Too many wrong PIN attempts."
                                }
                                enteredPin = ""
                            }
                        }
                    }
                },
                onBackspace = {
                    errorMessage = null
                    if (enteredPin.isNotEmpty()) {
                        enteredPin = enteredPin.dropLast(1)
                    }
                },
                showBiometricButton = showBiometric,
                onBiometricClick = triggerBiometric,
            )
            if (showBiometric) {
                Button(
                    onClick = triggerBiometric,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Use Biometrics")
                }
            }
        }
    }
}
