package com.example.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

object LauncherIconManager {

    private const val PREFS_NAME = "gigatak_ui_prefs"
    private const val KEY_SWITCH_PENDING = "launcher_icon_switch_pending"
    private const val KEY_NEW_ICON_ACTIVE = "launcher_icon_switched_to_new"

    private const val ALIAS_OLD_ICON = "com.example.MainActivityOldIcon"
    private const val ALIAS_NEW_ICON = "com.example.MainActivityNewIcon"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isNewIconActive(context: Context): Boolean {
        val pm = context.packageManager
        val newComponent = ComponentName(context.packageName, ALIAS_NEW_ICON)
        val state = runCatching { pm.getComponentEnabledSetting(newComponent) }
            .getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return true
        return prefs(context).getBoolean(KEY_NEW_ICON_ACTIVE, false)
    }

    /**
     * Records that the user has seen the logo-transition intro. The actual
     * launcher alias flip runs safely in [applyPendingIconSwitch] when the user
     * leaves the app (onStop) so Android does not disturb the active session.
     */
    fun markIntroSeenForIconSwitch(context: Context) {
        if (isNewIconActive(context)) return
        prefs(context).edit()
            .putBoolean(KEY_SWITCH_PENDING, true)
            .apply()
    }

    /**
     * Switches the home-screen launcher icon from the old shield icon to the
     * new red Gigatak icon. Always enables the new alias BEFORE disabling the
     * old one so the app never disappears from the launcher.
     */
    fun applyPendingIconSwitch(context: Context) {
        val appContext = context.applicationContext
        val p = prefs(appContext)
        val switchPending = p.getBoolean(KEY_SWITCH_PENDING, false)
        val alreadySwitched = p.getBoolean(KEY_NEW_ICON_ACTIVE, false)
        if (!switchPending || alreadySwitched) return

        val pm = appContext.packageManager
        val oldAlias = ComponentName(appContext.packageName, ALIAS_OLD_ICON)
        val newAlias = ComponentName(appContext.packageName, ALIAS_NEW_ICON)

        try {
            pm.setComponentEnabledSetting(
                newAlias,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                oldAlias,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            p.edit()
                .putBoolean(KEY_SWITCH_PENDING, false)
                .putBoolean(KEY_NEW_ICON_ACTIVE, true)
                .apply()
        } catch (_: Exception) {
            // Keep pending flag so it retries on the next lifecycle stop/launch.
        }
    }
}
