package com.localvault.app.data.security

enum class LockTimeoutOption(val seconds: Long, val label: String) {
    IMMEDIATE(0L, "Immediately"),
    SECONDS_30(30L, "30 seconds"),
    MINUTE_1(60L, "1 minute"),
    MINUTES_5(300L, "5 minutes"),
    MINUTES_15(900L, "15 minutes");

    companion object {
        fun fromSeconds(seconds: Long): LockTimeoutOption {
            return entries.firstOrNull { it.seconds == seconds } ?: MINUTE_1
        }
    }
}
