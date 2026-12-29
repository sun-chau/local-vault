package com.localvault.app.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.localvault.app.data.local.db.CommunitySortOrder
import com.localvault.app.data.local.db.FeedDensity
import com.localvault.app.data.local.db.ReaderFontScale
import com.localvault.app.data.local.db.ReaderLineSpacing
import org.json.JSONArray

class SecurePreferences(context: Context) {
    private val prefs: SharedPreferences = run {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun hasPinConfigured(): Boolean {
        return !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank() &&
            !prefs.getString(KEY_PIN_SALT, null).isNullOrBlank()
    }

    fun savePin(record: PinHashRecord) {
        prefs.edit()
            .putString(KEY_PIN_HASH, record.hashBase64)
            .putString(KEY_PIN_SALT, record.saltBase64)
            .putInt(KEY_PIN_LENGTH, record.pinLength)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .apply()
    }

    fun getPinHash(): String? = prefs.getString(KEY_PIN_HASH, null)

    fun getPinSalt(): String? = prefs.getString(KEY_PIN_SALT, null)

    fun getPinLength(): Int = prefs.getInt(KEY_PIN_LENGTH, PinCrypto.MIN_PIN_LENGTH)

    fun hasDecoyPinConfigured(): Boolean {
        return !prefs.getString(KEY_DECOY_PIN_HASH, null).isNullOrBlank() &&
            !prefs.getString(KEY_DECOY_PIN_SALT, null).isNullOrBlank()
    }

    fun saveDecoyPin(record: PinHashRecord) {
        prefs.edit()
            .putString(KEY_DECOY_PIN_HASH, record.hashBase64)
            .putString(KEY_DECOY_PIN_SALT, record.saltBase64)
            .apply()
    }

    fun clearDecoyPin() {
        prefs.edit()
            .remove(KEY_DECOY_PIN_HASH)
            .remove(KEY_DECOY_PIN_SALT)
            .apply()
    }

    fun getDecoyPinHash(): String? = prefs.getString(KEY_DECOY_PIN_HASH, null)

    fun getDecoyPinSalt(): String? = prefs.getString(KEY_DECOY_PIN_SALT, null)

    var isBiometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, value).apply()
        }

    var lockTimeoutSeconds: Long
        get() = prefs.getLong(KEY_LOCK_TIMEOUT_SECONDS, LockTimeoutOption.MINUTE_1.seconds)
        set(value) {
            prefs.edit().putLong(KEY_LOCK_TIMEOUT_SECONDS, value).apply()
        }

    var lockOnScreenOff: Boolean
        get() = prefs.getBoolean(KEY_LOCK_ON_SCREEN_OFF, false)
        set(value) {
            prefs.edit().putBoolean(KEY_LOCK_ON_SCREEN_OFF, value).apply()
        }

    var cooldownUntilEpochMs: Long
        get() = prefs.getLong(KEY_COOLDOWN_UNTIL_MS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_COOLDOWN_UNTIL_MS, value).apply()
        }

    var lastUsedCommunityId: Long
        get() = prefs.getLong(KEY_LAST_COMMUNITY_ID, -1L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_COMMUNITY_ID, value).apply()
        }

    var trashAutoEmptyDays: Int
        get() = prefs.getInt(KEY_TRASH_AUTO_EMPTY_DAYS, 0)
        set(value) {
            prefs.edit().putInt(KEY_TRASH_AUTO_EMPTY_DAYS, value).apply()
        }

    var communitySortOrderName: String
        get() = prefs.getString(KEY_COMMUNITY_SORT_ORDER, CommunitySortOrder.ALPHABETICAL.name)
            ?: CommunitySortOrder.ALPHABETICAL.name
        set(value) {
            prefs.edit().putString(KEY_COMMUNITY_SORT_ORDER, value).apply()
        }

    var themePresetId: String
        get() = prefs.getString(KEY_THEME_PRESET_ID, "midnight_slate") ?: "midnight_slate"
        set(value) {
            prefs.edit().putString(KEY_THEME_PRESET_ID, value).apply()
        }

    var feedDensityName: String
        get() = prefs.getString(KEY_FEED_DENSITY, FeedDensity.CARD.name) ?: FeedDensity.CARD.name
        set(value) {
            prefs.edit().putString(KEY_FEED_DENSITY, value).apply()
        }

    var readerFontScaleName: String
        get() = prefs.getString(KEY_READER_FONT_SCALE, ReaderFontScale.NORMAL.name) ?: ReaderFontScale.NORMAL.name
        set(value) {
            prefs.edit().putString(KEY_READER_FONT_SCALE, value).apply()
        }

    var readerLineSpacingName: String
        get() = prefs.getString(KEY_READER_LINE_SPACING, ReaderLineSpacing.NORMAL.name) ?: ReaderLineSpacing.NORMAL.name
        set(value) {
            prefs.edit().putString(KEY_READER_LINE_SPACING, value).apply()
        }

    var failedAttempts: Int
        get() = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
        set(value) {
            prefs.edit().putInt(KEY_FAILED_ATTEMPTS, value).apply()
        }

    fun getRecentSearches(): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }.take(MAX_RECENT_SEARCHES)
        }.getOrDefault(emptyList())
    }

    fun addRecentSearch(query: String): List<String> {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return getRecentSearches()
        val updated = buildList {
            add(cleaned)
            getRecentSearches()
                .filterNot { it.equals(cleaned, ignoreCase = true) }
                .forEach { add(it) }
        }.take(MAX_RECENT_SEARCHES)
        val array = JSONArray().apply { updated.forEach { put(it) } }
        prefs.edit().putString(KEY_RECENT_SEARCHES, array.toString()).apply()
        return updated
    }

    fun clearRecentSearches() {
        prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
    }

    companion object {
        private const val PREFS_FILE_NAME = "local_vault_secure_prefs"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_LENGTH = "pin_length"
        private const val KEY_DECOY_PIN_HASH = "decoy_pin_hash"
        private const val KEY_DECOY_PIN_SALT = "decoy_pin_salt"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_LOCK_TIMEOUT_SECONDS = "lock_timeout_seconds"
        private const val KEY_LOCK_ON_SCREEN_OFF = "lock_on_screen_off"
        private const val KEY_COOLDOWN_UNTIL_MS = "pin_cooldown_until_ms"
        private const val KEY_LAST_COMMUNITY_ID = "last_used_community_id"
        private const val KEY_TRASH_AUTO_EMPTY_DAYS = "trash_auto_empty_days"
        private const val KEY_COMMUNITY_SORT_ORDER = "community_sort_order"
        private const val KEY_THEME_PRESET_ID = "theme_preset_id"
        private const val KEY_FEED_DENSITY = "feed_density"
        private const val KEY_READER_FONT_SCALE = "reader_font_scale"
        private const val KEY_READER_LINE_SPACING = "reader_line_spacing"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
        private const val MAX_RECENT_SEARCHES = 8
    }
}
