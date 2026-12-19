package com.example.util

import android.content.SharedPreferences

/**
 * Pure Kotlin policy & isolated key-value storage helper for per-account / guest
 * app brand color persistence.
 *
 * Security & Isolation Guarantees:
 * - Signed-in users store their color in Firestore (/users/{uid}.appBrandColorArgb)
 *   and cache it locally under a strict per-UID key (never shared with other accounts or Guest).
 * - Guest Mode stores its color strictly locally under [PREF_GUEST_BRAND_COLOR_ARGB].
 * - Logged-out screens (Auth / Sign In / Sign Up / Guest selector) ALWAYS resolve to
 *   [DEFAULT_BRAND_COLOR_ARGB] (0L = classic Finsay green).
 * - Sign-out removes the previous user's local color key & legacy global key while
 *   resetting active state to [DEFAULT_BRAND_COLOR_ARGB].
 */
object AppBrandColorPolicy {
    const val DEFAULT_BRAND_COLOR_ARGB: Long = 0L
    const val MAX_UNSIGNED_ARGB: Long = 0xFFFFFFFFL
    const val MIN_OPAQUE_ARGB: Long = 0xFF000000L

    const val PREF_GUEST_BRAND_COLOR_ARGB: String = "guest_app_brand_color_argb"
    const val PREF_LEGACY_GLOBAL_BRAND_COLOR_ARGB: String = "app_brand_color_argb"
    private const val USER_COLOR_KEY_PREFIX: String = "user_app_brand_color_argb_"

    fun userColorPrefKey(uid: String): String {
        val clean = uid.trim()
        require(clean.isNotEmpty()) { "User UID must not be blank" }
        return "$USER_COLOR_KEY_PREFIX$clean"
    }

    /**
     * Validates an ARGB color value: accepts 0L (default green) or any opaque 32-bit
     * unsigned ARGB color (0xFF000000..0xFFFFFFFF). Any invalid/corrupted value falls
     * back safely to [DEFAULT_BRAND_COLOR_ARGB].
     */
    fun sanitize(rawArgb: Long?): Long {
        if (rawArgb == null || rawArgb == DEFAULT_BRAND_COLOR_ARGB) return DEFAULT_BRAND_COLOR_ARGB
        return if (rawArgb in MIN_OPAQUE_ARGB..MAX_UNSIGNED_ARGB) {
            rawArgb
        } else {
            DEFAULT_BRAND_COLOR_ARGB
        }
    }

    /**
     * Resolves the effective theme brand color for the current UI state.
     * Any logged-out / auth entry screen ALWAYS returns [DEFAULT_BRAND_COLOR_ARGB].
     */
    fun resolveThemeBrandColor(
        hasSignedInUser: Boolean,
        isGuestModeActive: Boolean,
        isShowingAuthScreen: Boolean,
        activeBrandColorArgb: Long
    ): Long {
        if (isShowingAuthScreen) return DEFAULT_BRAND_COLOR_ARGB
        if (!hasSignedInUser && !isGuestModeActive) return DEFAULT_BRAND_COLOR_ARGB
        return sanitize(activeBrandColorArgb)
    }

    /**
     * Minimal key-value abstraction so isolation logic can be exhaustively verified
     * in Pure JVM unit tests without Robolectric.
     */
    interface LongKeyValueStore {
        fun getLong(key: String, defaultValue: Long): Long
        fun putLong(key: String, value: Long)
        fun remove(key: String)
    }

    class SharedPreferencesStore(
        private val prefs: SharedPreferences
    ) : LongKeyValueStore {
        override fun getLong(key: String, defaultValue: Long): Long = prefs.getLong(key, defaultValue)
        override fun putLong(key: String, value: Long) {
            prefs.edit().putLong(key, value).apply()
        }
        override fun remove(key: String) {
            prefs.edit().remove(key).apply()
        }
    }

    fun loadUserColor(store: LongKeyValueStore, uid: String): Long {
        val clean = uid.trim()
        if (clean.isEmpty()) return DEFAULT_BRAND_COLOR_ARGB
        return sanitize(store.getLong(userColorPrefKey(clean), DEFAULT_BRAND_COLOR_ARGB))
    }

    fun saveUserColor(store: LongKeyValueStore, uid: String, argb: Long): Long {
        val cleanUid = uid.trim()
        val sanitized = sanitize(argb)
        if (cleanUid.isEmpty()) return DEFAULT_BRAND_COLOR_ARGB
        store.putLong(userColorPrefKey(cleanUid), sanitized)
        store.remove(PREF_LEGACY_GLOBAL_BRAND_COLOR_ARGB)
        return sanitized
    }

    fun clearUserColor(store: LongKeyValueStore, uid: String?) {
        val cleanUid = uid?.trim().orEmpty()
        if (cleanUid.isNotEmpty()) {
            store.remove(userColorPrefKey(cleanUid))
        }
        store.remove(PREF_LEGACY_GLOBAL_BRAND_COLOR_ARGB)
    }

    fun loadGuestColor(store: LongKeyValueStore): Long {
        return sanitize(store.getLong(PREF_GUEST_BRAND_COLOR_ARGB, DEFAULT_BRAND_COLOR_ARGB))
    }

    fun saveGuestColor(store: LongKeyValueStore, argb: Long): Long {
        val sanitized = sanitize(argb)
        store.putLong(PREF_GUEST_BRAND_COLOR_ARGB, sanitized)
        store.remove(PREF_LEGACY_GLOBAL_BRAND_COLOR_ARGB)
        return sanitized
    }

    fun clearGuestColor(store: LongKeyValueStore) {
        store.remove(PREF_GUEST_BRAND_COLOR_ARGB)
        store.remove(PREF_LEGACY_GLOBAL_BRAND_COLOR_ARGB)
    }

    /**
     * Resolves initial startup brand color strictly based on current auth/guest session.
     * Never reads the legacy global key across sessions.
     */
    fun resolveStartupColor(
        store: LongKeyValueStore,
        signedInUid: String?,
        isGuestModeActive: Boolean
    ): Long {
        return when {
            !signedInUid.isNullOrBlank() -> loadUserColor(store, signedInUid)
            isGuestModeActive -> loadGuestColor(store)
            else -> DEFAULT_BRAND_COLOR_ARGB
        }
    }

    // Convenience SharedPreferences wrappers
    fun loadUserColor(prefs: SharedPreferences, uid: String): Long =
        loadUserColor(SharedPreferencesStore(prefs), uid)

    fun saveUserColor(prefs: SharedPreferences, uid: String, argb: Long): Long =
        saveUserColor(SharedPreferencesStore(prefs), uid, argb)

    fun clearUserColor(prefs: SharedPreferences, uid: String?) =
        clearUserColor(SharedPreferencesStore(prefs), uid)

    fun loadGuestColor(prefs: SharedPreferences): Long =
        loadGuestColor(SharedPreferencesStore(prefs))

    fun saveGuestColor(prefs: SharedPreferences, argb: Long): Long =
        saveGuestColor(SharedPreferencesStore(prefs), argb)

    fun resolveStartupColor(
        prefs: SharedPreferences,
        signedInUid: String?,
        isGuestModeActive: Boolean
    ): Long = resolveStartupColor(SharedPreferencesStore(prefs), signedInUid, isGuestModeActive)
}
