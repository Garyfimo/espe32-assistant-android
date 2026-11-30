package com.garyfimo.assistant

import android.content.Context

/** What the app remembers between launches: which device it is paired with and whether setup finished. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("assistant", Context.MODE_PRIVATE)

    var deviceAddress: String?
        get() = sp.getString("device_address", null)
        set(v) { sp.edit().apply { if (v == null) remove("device_address") else putString("device_address", v) }.apply() }

    var deviceName: String?
        get() = sp.getString("device_name", null)
        set(v) { sp.edit().apply { if (v == null) remove("device_name") else putString("device_name", v) }.apply() }

    /** True once the device has joined WiFi at least once; after that the app opens straight on Home. */
    var setupComplete: Boolean
        get() = sp.getBoolean("setup_complete", false)
        set(v) { sp.edit().putBoolean("setup_complete", v).apply() }

    /**
     * Avatar the launcher icon should show. Written as soon as the device announces a new avatar,
     * but only applied to the live PackageManager state while the activity is backgrounded, so
     * swapping the alias never finishes the foreground task.
     */
    var pendingAvatarIcon: String?
        get() = sp.getString("pending_avatar_icon", null)
        set(v) { sp.edit().apply { if (v == null) remove("pending_avatar_icon") else putString("pending_avatar_icon", v) }.apply() }

    fun clear() { sp.edit().clear().apply() }
}
