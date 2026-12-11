package com.example.util

import android.content.Context

/**
 * Private SharedPreferences store for Financial Radar dismissals,
 * smart radar notification toggle, and 24-hour notification rate-limiting.
 * Stores only normalized keys and timestamps (0 PII).
 */
object RadarDismissStore {

    private const val PREFS_NAME = "finsay_financial_radar_prefs"
    private const val KEY_DISMISSED_SET = "dismissed_radar_keys"
    private const val KEY_LAST_NOTIFY_MS = "last_radar_notify_ms"
    private const val KEY_RADAR_NOTIFICATIONS_ENABLED = "radar_notifications_enabled"
    private const val MIN_NOTIFY_INTERVAL_MS = 24L * 60L * 60L * 1000L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDismissedKeys(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_DISMISSED_SET, emptySet()).orEmpty().toSet()

    fun dismissKey(context: Context, key: String): Set<String> {
        if (key.isBlank()) return getDismissedKeys(context)
        val current = getDismissedKeys(context).toMutableSet()
        current.add(key)
        prefs(context).edit().putStringSet(KEY_DISMISSED_SET, current).apply()
        return current
    }

    fun clearAllDismissed(context: Context) {
        prefs(context).edit().remove(KEY_DISMISSED_SET).apply()
    }

    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun isRadarNotificationsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RADAR_NOTIFICATIONS_ENABLED, false)

    fun setRadarNotificationsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_RADAR_NOTIFICATIONS_ENABLED, enabled).apply()
    }

    fun canSendNotificationNow(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val last = prefs(context).getLong(KEY_LAST_NOTIFY_MS, 0L)
        return (nowMillis - last) >= MIN_NOTIFY_INTERVAL_MS
    }

    fun recordNotificationSent(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_NOTIFY_MS, nowMillis).apply()
    }
}
