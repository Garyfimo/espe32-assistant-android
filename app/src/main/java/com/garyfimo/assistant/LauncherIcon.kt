package com.garyfimo.assistant

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.garyfimo.assistant.ui.AvatarList

/**
 * Swaps the home-screen launcher icon to match the ESP32's current avatar.
 *
 * Each avatar has its own <activity-alias> in AndroidManifest.xml. Exactly one alias is enabled
 * at a time; the launcher reads whichever is currently enabled. [request] records which alias
 * the launcher should show; [applyPending] performs the actual PackageManager swap and MUST be
 * called from a moment when the activity is no longer foreground (e.g. Activity.onStop) -
 * otherwise disabling the currently-enabled alias finishes the running task even with
 * DONT_KILL_APP, since Android treats the task's root ComponentName as invalid.
 */
object LauncherIcon {
    /** Must match the <activity-alias android:name="..."> values in AndroidManifest.xml. */
    private const val ALIAS_PREFIX = "com.garyfimo.assistant.Launcher."

    /** Must match the alias that ships with android:enabled="true" in the manifest. */
    private const val DEFAULT_AVATAR_ID = "chicken"

    /** Record the desired avatar; harmless to call from the foreground. */
    fun request(context: Context, avatarId: String) {
        if (avatarId !in AvatarList.map { it.id }) return
        Prefs(context).pendingAvatarIcon = avatarId
    }

    /** Apply any pending change to the live PackageManager state. Safe only off foreground. */
    fun applyPending(context: Context) {
        val pending = Prefs(context).pendingAvatarIcon ?: return
        val known = AvatarList.map { it.id }
        if (pending !in known) return

        val pm = context.packageManager
        val pkg = context.packageName
        val target = ComponentName(pkg, ALIAS_PREFIX + pending)
        if (!isEnabled(pm, target, isManifestDefault(pending))) {
            pm.setComponentEnabledSetting(
                target,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        for (id in known) {
            if (id == pending) continue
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
