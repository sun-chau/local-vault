package com.localvault.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private fun buildDarkColorScheme(preset: AppThemePreset) = darkColorScheme(
    primary = VaultPrimary,
    onPrimary = VaultOnPrimary,
    primaryContainer = VaultPrimaryContainer,
    onPrimaryContainer = VaultOnPrimaryContainer,
    secondary = VaultSecondary,
    onSecondary = VaultOnSecondary,
    secondaryContainer = VaultSecondaryContainer,
    onSecondaryContainer = VaultOnSecondaryContainer,
    tertiary = VaultTertiary,
    onTertiary = VaultOnTertiary,
    background = preset.background,
    onBackground = VaultTextPrimary,
    surface = preset.surface,
    onSurface = VaultTextPrimary,
    surfaceVariant = preset.surfaceVariant,
    onSurfaceVariant = VaultTextSecondary,
    surfaceContainerLowest = preset.background,
    surfaceContainerLow = preset.surface,
    surfaceContainer = preset.surface,
    surfaceContainerHigh = preset.surfaceVariant,
    surfaceContainerHighest = preset.surfaceHighest,
    outline = preset.border,
    outlineVariant = preset.surfaceVariant,
    error = VaultError,
    onError = VaultOnError,
    errorContainer = VaultErrorContainer,
    onErrorContainer = VaultOnErrorContainer,
)

private val VaultShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun LocalVaultTheme(
    preset: AppThemePreset = AppThemePreset.MIDNIGHT_SLATE,
    content: @Composable () -> Unit,
) {
    applyVaultThemePreset(preset)
    MaterialTheme(
        colorScheme = buildDarkColorScheme(preset),
        typography = VaultTypography,
        shapes = VaultShapes,
        content = content,
    )
}
