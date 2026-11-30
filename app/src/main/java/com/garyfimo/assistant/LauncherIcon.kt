package com.garyfimo.assistant

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.garyfimo.assistant.ui.AvatarList

/**
 * Swaps the home-screen launcher icon to match the ESP32's current avatar.
 *
 * Each avatar has its own <activity-alias> in AndroidManifest.xml carrying the LAUNCHER
 * intent-filter and its own icon resources. Exactly one alias is enabled at a time; the
 * launcher reads whichever is currently enabled. The target alias is enabled BEFORE the
 * others are disabled so there is never a moment with zero launchable components.
 */
object LauncherIcon {
    /** Must match the <activity-alias android:name="..."> values in AndroidManifest.xml. */
    private const val ALIAS_PREFIX = "com.garyfimo.assistant.Launcher."

    /** Must match the alias that ships with android:enabled="true" in the manifest. */
    private const val DEFAULT_AVATAR_ID = "chicken"

    fun setAvatar(context: Context, avatarId: String) {
        val known = AvatarList.map { it.id }
        if (avatarId !in known) return
        val pm = context.packageManager
        val pkg = context.packageName

        val target = ComponentName(pkg, ALIAS_PREFIX + avatarId)
        if (!isEnabled(pm, target, isManifestDefault(avatarId))) {
            pm.setComponentEnabledSetting(
                target,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        for (id in known) {
            if (id == avatarId) continue
            val other = ComponentName(pkg, ALIAS_PREFIX + id)
            if (isEnabled(pm, other, isManifestDefault(id))) {
                pm.setComponentEnabledSetting(
                    other,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    private fun isManifestDefault(id: String) = id == DEFAULT_AVATAR_ID

    private fun isEnabled(pm: PackageManager, component: ComponentName, manifestDefault: Boolean) =
        when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            else -> manifestDefault
        }
}
