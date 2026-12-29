package com.localvault.app.data.security

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.ceil

enum class LockState {
    NEEDS_SETUP,
    LOCKED,
    UNLOCKED,
}

class AppLockManager(
    private val context: Context,
    private val securePreferences: SecurePreferences,
) : DefaultLifecycleObserver {

    private val _lockState = MutableStateFlow(
        if (securePreferences.hasPinConfigured()) LockState.LOCKED else LockState.NEEDS_SETUP,
    )
    val lockState: StateFlow<LockState> = _lockState.asStateFlow()

    private val _isDecoyMode = MutableStateFlow(false)
    val isDecoyMode: StateFlow<Boolean> = _isDecoyMode.asStateFlow()

    private val _hasDecoyPin = MutableStateFlow(securePreferences.hasDecoyPinConfigured())
    val hasDecoyPin: StateFlow<Boolean> = _hasDecoyPin.asStateFlow()

    private val _biometricEnabled = MutableStateFlow(securePreferences.isBiometricEnabled)
    val biometricEnabled: StateFlow<Boolean> = _biometricEnabled.asStateFlow()

    private val _lockTimeout = MutableStateFlow(
        LockTimeoutOption.fromSeconds(securePreferences.lockTimeoutSeconds),
    )
    val lockTimeout: StateFlow<LockTimeoutOption> = _lockTimeout.asStateFlow()

    private val _lockOnScreenOff = MutableStateFlow(securePreferences.lockOnScreenOff)
    val lockOnScreenOff: StateFlow<Boolean> = _lockOnScreenOff.asStateFlow()

    private val _expectedPinLength = MutableStateFlow(securePreferences.getPinLength())
    val expectedPinLength: StateFlow<Int> = _expectedPinLength.asStateFlow()

    private val _failedAttempts = MutableStateFlow(securePreferences.failedAttempts)
    val failedAttempts: StateFlow<Int> = _failedAttempts.asStateFlow()

    private val _cooldownRemainingSeconds = MutableStateFlow(computeRemainingCooldownSeconds())
    val cooldownRemainingSeconds: StateFlow<Int> = _cooldownRemainingSeconds.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var cooldownJob: Job? = null
    private var screenOffReceiverRegistered = false
    private var lastBackgroundedElapsedMs: Long? = null

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && _lockOnScreenOff.value) {
                lockNow()
            }
        }
    }

    init {
        if (_cooldownRemainingSeconds.value > 0) {
            startCooldownTicker()
        }
    }

    fun attachToProcessLifecycle() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        registerScreenOffReceiver()
    }

    private fun registerScreenOffReceiver() {
        if (screenOffReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.registerReceiver(
                    context.applicationContext,
                    screenOffReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            } else {
                context.applicationContext.registerReceiver(screenOffReceiver, filter)
            }
            screenOffReceiverRegistered = true
        }
    }

    private fun computeRemainingCooldownSeconds(): Int {
        val remainingMs = securePreferences.cooldownUntilEpochMs - System.currentTimeMillis()
        return if (remainingMs > 0L) ceil(remainingMs / 1000.0).toInt().coerceAtLeast(1) else 0
    }

    private fun startCooldownTicker() {
        cooldownJob?.cancel()
        cooldownJob = scope.launch {
            while (true) {
                val remaining = computeRemainingCooldownSeconds()
                _cooldownRemainingSeconds.value = remaining
                if (remaining <= 0) {
                    securePreferences.cooldownUntilEpochMs = 0L
                    securePreferences.failedAttempts = 0
                    _failedAttempts.value = 0
                    break
                }
                delay(500L)
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        if (securePreferences.hasPinConfigured() && _lockState.value == LockState.UNLOCKED) {
            lastBackgroundedElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        if (!securePreferences.hasPinConfigured()) {
            _isDecoyMode.value = false
            _lockState.value = LockState.NEEDS_SETUP
            return
        }
        val backgroundedAt = lastBackgroundedElapsedMs ?: return
        lastBackgroundedElapsedMs = null
        val elapsedSeconds = (SystemClock.elapsedRealtime() - backgroundedAt) / 1000L
        val timeoutSeconds = securePreferences.lockTimeoutSeconds
        if (elapsedSeconds >= timeoutSeconds) {
            _isDecoyMode.value = false
            _lockState.value = LockState.LOCKED
        }
    }

    fun canUseBiometric(): Boolean {
        val manager = BiometricManager.from(context)
        val result = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK,
        )
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun setupPin(pin: String, enableBiometric: Boolean): Boolean {
        if (!PinCrypto.isValidPin(pin)) return false
        val record = PinCrypto.hashPin(pin)
        securePreferences.savePin(record)
        securePreferences.clearDecoyPin()
        val bio = enableBiometric && canUseBiometric()
        securePreferences.isBiometricEnabled = bio
        _biometricEnabled.value = bio
        _expectedPinLength.value = record.pinLength
        _hasDecoyPin.value = false
        _isDecoyMode.value = false
        _failedAttempts.value = 0
        lastBackgroundedElapsedMs = null
        _lockState.value = LockState.UNLOCKED
        return true
    }

    fun changePin(currentPin: String, newPin: String): Boolean {
        if (!verifyPin(currentPin)) return false
        if (!PinCrypto.isValidPin(newPin)) return false
        val oldLength = securePreferences.getPinLength()
        val record = PinCrypto.hashPin(newPin)
        securePreferences.savePin(record)
        // Clear decoy PIN if length changed or collides with the new real PIN
        if (oldLength != record.pinLength || verifyDecoyPin(newPin)) {
            securePreferences.clearDecoyPin()
            _hasDecoyPin.value = false
        }
        _expectedPinLength.value = record.pinLength
        _failedAttempts.value = 0
        return true
    }

    fun setDecoyPin(decoyPin: String): Result<Unit> = runCatching {
        val requiredLength = securePreferences.getPinLength()
        require(PinCrypto.isValidPin(decoyPin) && decoyPin.length == requiredLength) {
            "Decoy PIN must match your Real PIN length ($requiredLength digits)."
        }
        require(!verifyPin(decoyPin)) {
            "Decoy PIN must be different from your Real PIN."
        }
        val record = PinCrypto.hashPin(decoyPin)
        securePreferences.saveDecoyPin(record)
        _hasDecoyPin.value = true
    }

    fun clearDecoyPin() {
        securePreferences.clearDecoyPin()
        _hasDecoyPin.value = false
    }

    fun verifyPin(candidatePin: String): Boolean {
        val hash = securePreferences.getPinHash() ?: return false
        val salt = securePreferences.getPinSalt() ?: return false
        return PinCrypto.verifyPin(candidatePin, hash, salt)
    }

    private fun verifyDecoyPin(candidatePin: String): Boolean {
        val hash = securePreferences.getDecoyPinHash() ?: return false
        val salt = securePreferences.getDecoyPinSalt() ?: return false
        return PinCrypto.verifyPin(candidatePin, hash, salt)
    }

    fun unlockWithPin(candidatePin: String): Boolean {
        if (computeRemainingCooldownSeconds() > 0) {
            _cooldownRemainingSeconds.value = computeRemainingCooldownSeconds()
            return false
        }
        return when {
            verifyPin(candidatePin) -> {
                clearFailedAttemptsAndCooldown()
                lastBackgroundedElapsedMs = null
                _isDecoyMode.value = false
                _lockState.value = LockState.UNLOCKED
                true
            }
            verifyDecoyPin(candidatePin) -> {
                clearFailedAttemptsAndCooldown()
                lastBackgroundedElapsedMs = null
                _isDecoyMode.value = true
                _lockState.value = LockState.UNLOCKED
                true
            }
            else -> {
                val attempts = securePreferences.failedAttempts + 1
                securePreferences.failedAttempts = attempts
                _failedAttempts.value = attempts
                if (attempts >= MAX_WRONG_PIN_ATTEMPTS) {
                    securePreferences.cooldownUntilEpochMs = System.currentTimeMillis() + COOLDOWN_DURATION_MS
                    _cooldownRemainingSeconds.value = (COOLDOWN_DURATION_MS / 1000L).toInt()
                    startCooldownTicker()
                }
                false
            }
        }
    }

    private fun clearFailedAttemptsAndCooldown() {
        cooldownJob?.cancel()
        securePreferences.failedAttempts = 0
        securePreferences.cooldownUntilEpochMs = 0L
        _failedAttempts.value = 0
        _cooldownRemainingSeconds.value = 0
    }

    fun unlockWithBiometric() {
        if (!securePreferences.hasPinConfigured()) return
        clearFailedAttemptsAndCooldown()
        lastBackgroundedElapsedMs = null
        _isDecoyMode.value = false
        _lockState.value = LockState.UNLOCKED
    }

    fun lockNow() {
        if (securePreferences.hasPinConfigured()) {
            _isDecoyMode.value = false
            lastBackgroundedElapsedMs = null
            _lockState.value = LockState.LOCKED
        }
    }

    fun setBiometricEnabled(enabled: Boolean): Boolean {
        if (enabled && !canUseBiometric()) return false
        securePreferences.isBiometricEnabled = enabled
        _biometricEnabled.value = enabled
        return true
    }

    fun setLockTimeout(option: LockTimeoutOption) {
        securePreferences.lockTimeoutSeconds = option.seconds
        _lockTimeout.value = option
    }

    fun setLockOnScreenOff(enabled: Boolean) {
        securePreferences.lockOnScreenOff = enabled
        _lockOnScreenOff.value = enabled
    }

    companion object {
        const val MAX_WRONG_PIN_ATTEMPTS = 5
        const val COOLDOWN_DURATION_MS = 30_000L
    }
}
