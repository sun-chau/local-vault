package com.localvault.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

enum class AppThemePreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val background: Color,
    val textBoxBackground: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceHighest: Color,
    val border: Color,
) {
    MIDNIGHT_SLATE(
        id = "midnight_slate",
        label = "Midnight Slate",
        subtitle = "Default cool dark slate (#0E1014)",
        background = Color(0xFF0E1014),
        textBoxBackground = Color(0xFF090B0E),
        surface = Color(0xFF161920),
        surfaceVariant = Color(0xFF20252F),
        surfaceHighest = Color(0xFF29303D),
        border = Color(0xFF2B3240),
    ),
    AMOLED_BLACK(
        id = "amoled_black",
        label = "AMOLED Pure Black",
        subtitle = "True #000000 with hairline borders",
        background = Color(0xFF000000),
        textBoxBackground = Color(0xFF08090B),
        surface = Color(0xFF111214),
        surfaceVariant = Color(0xFF1A1D22),
        surfaceHighest = Color(0xFF232730),
        border = Color(0xFF1F2229),
    ),
    WARM_CHARCOAL(
        id = "warm_charcoal",
        label = "Warm Charcoal",
        subtitle = "Easy-on-the-eyes warm dark (#141210)",
        background = Color(0xFF141210),
        textBoxBackground = Color(0xFF0D0B09),
        surface = Color(0xFF1E1B18),
        surfaceVariant = Color(0xFF27231F),
        surfaceHighest = Color(0xFF322D28),
        border = Color(0xFF2E2924),
    );

    companion object {
        fun fromId(id: String?): AppThemePreset =
            entries.firstOrNull { it.id == id } ?: MIDNIGHT_SLATE
    }
}

var VaultBackground by mutableStateOf(AppThemePreset.MIDNIGHT_SLATE.background)
    private set
var VaultTextBoxBackground by mutableStateOf(AppThemePreset.MIDNIGHT_SLATE.textBoxBackground)
    private set
var VaultSurface by mutableStateOf(AppThemePreset.MIDNIGHT_SLATE.surface)
    private set
var VaultSurfaceVariant by mutableStateOf(AppThemePreset.MIDNIGHT_SLATE.surfaceVariant)
    private set
var VaultSurfaceHighest by mutableStateOf(AppThemePreset.MIDNIGHT_SLATE.surfaceHighest)
    private set
var VaultBorder by mutableStateOf(AppThemePreset.MIDNIGHT_SLATE.border)
    private set

fun applyVaultThemePreset(preset: AppThemePreset) {
    VaultBackground = preset.background
    VaultTextBoxBackground = preset.textBoxBackground
    VaultSurface = preset.surface
    VaultSurfaceVariant = preset.surfaceVariant
    VaultSurfaceHighest = preset.surfaceHighest
    VaultBorder = preset.border
}

val VaultPrimary = Color(0xFF5E9EFF)
val VaultOnPrimary = Color(0xFF061B38)
val VaultPrimaryContainer = Color(0xFF1A345B)
val VaultOnPrimaryContainer = Color(0xFFD6E6FF)

val VaultSecondary = Color(0xFF94A3B8)
val VaultOnSecondary = Color(0xFF111827)
val VaultSecondaryContainer = Color(0xFF252C38)
val VaultOnSecondaryContainer = Color(0xFFE2E8F0)

val VaultTertiary = Color(0xFF34D399)
val VaultOnTertiary = Color(0xFF052E1E)

val VaultError = Color(0xFFF87171)
val VaultOnError = Color(0xFF450A0A)
val VaultErrorContainer = Color(0xFF4B1D1D)
val VaultOnErrorContainer = Color(0xFFFEE2E2)

val VaultTextPrimary = Color(0xFFF1F5F9)
val VaultTextSecondary = Color(0xFF94A3B8)
val VaultTextMuted = Color(0xFF64748B)

val VaultAmber = Color(0xFFFBBF24)
val VaultGreen = Color(0xFF34D399)

val PresetAccentColors = listOf(
    "#5E9EFF", // Blue
    "#34D399", // Emerald
    "#FBBF24", // Amber
    "#F87171", // Coral
    "#A78BFA", // Violet
    "#FB7185", // Rose
    "#38BDF8", // Sky
    "#FB923C", // Orange
    "#4ADE80", // Green
    "#94A3B8", // Slate
)
