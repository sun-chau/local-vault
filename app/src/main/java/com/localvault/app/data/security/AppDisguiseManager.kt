package com.localvault.app.data.security

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class AppDisguiseOption(
    val aliasClassName: String,
    val label: String,
    val description: String,
) {
    DEFAULT(
        aliasClassName = "com.localvault.app.alias.DefaultAlias",
        label = "Local Vault",
        description = "Folder & bookmark icon",
    ),
    CALCULATOR(
        aliasClassName = "com.localvault.app.alias.CalculatorAlias",
        label = "Calculator",
        description = "Calculator icon & label",
    ),
    NOTES(
        aliasClassName = "com.localvault.app.alias.NotesAlias",
        label = "Quick Notes",
        description = "Notepad icon & label",
    ),
    FILES(
        aliasClassName = "com.localvault.app.alias.FilesAlias",
        label = "Files",
        description = "Plain folder icon & label",
    ),
}

object AppDisguiseManager {
    fun getActiveDisguise(context: Context): AppDisguiseOption {
        val pm = context.packageManager
        val pkg = context.packageName
        AppDisguiseOption.entries.forEach { option ->
            val state = pm.getComponentEnabledSetting(ComponentName(pkg, option.aliasClassName))
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return option
            }
        }
        return AppDisguiseOption.DEFAULT
    }

    /**
     * Enables the target alias FIRST before disabling all others so at least one
     * launcher entry is guaranteed to remain enabled at all times.
     */
    fun applyDisguise(context: Context, target: AppDisguiseOption) {
        val pm = context.packageManager
        val pkg = context.packageName

        // Step 1: enable the chosen alias first
        pm.setComponentEnabledSetting(
            ComponentName(pkg, target.aliasClassName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )

        // Step 2: disable every other alias
        AppDisguiseOption.entries
            .filter { it != target }
            .forEach { other ->
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, other.aliasClassName),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
    }
}
