package com.example

import com.example.data.model.mapUserProfileFromFields
import com.example.util.AppBrandColorPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppBrandColorPolicyTest {

    private class InMemoryLongStore : AppBrandColorPolicy.LongKeyValueStore {
        private val map = linkedMapOf<String, Long>()

        override fun getLong(key: String, defaultValue: Long): Long = map[key] ?: defaultValue

        override fun putLong(key: String, value: Long) {
            map[key] = value
        }

        override fun remove(key: String) {
            map.remove(key)
        }

        fun contains(key: String): Boolean = map.containsKey(key)
    }

    @Test
    fun sanitize_acceptsValidOpaqueArgbAndDefaultZero_rejectsInvalidValues() {
        assertEquals(0L, AppBrandColorPolicy.sanitize(0L))
        assertEquals(0xFF2563EBL, AppBrandColorPolicy.sanitize(0xFF2563EBL))
        assertEquals(0xFFFFFFFFL, AppBrandColorPolicy.sanitize(0xFFFFFFFFL))
        assertEquals(0xFF000000L, AppBrandColorPolicy.sanitize(0xFF000000L))

        // Negative, translucent (< 0xFF000000), or > 32-bit unsigned ARGB must collapse to default green (0L)
        assertEquals(0L, AppBrandColorPolicy.sanitize(-1L))
        assertEquals(0L, AppBrandColorPolicy.sanitize(12345L))
        assertEquals(0L, AppBrandColorPolicy.sanitize(0x7F2563EBL))
        assertEquals(0L, AppBrandColorPolicy.sanitize(0x1_0000_0000L))
    }

    @Test
    fun accountA_accountB_and_guest_areStrictlyIsolated_withZeroLeakage() {
        val store = InMemoryLongStore()
        val colorA = 0xFF2563EBL // Cobalt Blue
        val colorB = 0xFFE11D48L // Rose Red
        val colorGuest = 0xFF7C3AEDL // Violet

        // Account A saves custom color
        AppBrandColorPolicy.saveUserColor(store, "uid_account_a", colorA)
        assertEquals(colorA, AppBrandColorPolicy.loadUserColor(store, "uid_account_a"))

        // Account B has never chosen a color -> must see default green (0L), NEVER Account A's color
        assertEquals(AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB, AppBrandColorPolicy.loadUserColor(store, "uid_account_b"))

        // Guest has never chosen a color -> must see default green (0L), NEVER Account A's color
        assertEquals(AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB, AppBrandColorPolicy.loadGuestColor(store))

        // Account B & Guest each pick distinct colors
        AppBrandColorPolicy.saveUserColor(store, "uid_account_b", colorB)
        AppBrandColorPolicy.saveGuestColor(store, colorGuest)

        assertEquals(colorA, AppBrandColorPolicy.loadUserColor(store, "uid_account_a"))
        assertEquals(colorB, AppBrandColorPolicy.loadUserColor(store, "uid_account_b"))
        assertEquals(colorGuest, AppBrandColorPolicy.loadGuestColor(store))

        // Signing out Account A clears Account A's cached local color without touching Guest or Account B
        AppBrandColorPolicy.clearUserColor(store, "uid_account_a")
        assertEquals(AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB, AppBrandColorPolicy.loadUserColor(store, "uid_account_a"))
        assertEquals(colorB, AppBrandColorPolicy.loadUserColor(store, "uid_account_b"))
        assertEquals(colorGuest, AppBrandColorPolicy.loadGuestColor(store))
    }

    @Test
    fun legacyGlobalKey_isNeverLeakedToNewAccountsOrGuest_andCleanedOnSaveAndClear() {
        val store = InMemoryLongStore()
        val legacyColor = 0xFFEA580CL
        store.putLong(AppBrandColorPolicy.PREF_LEGACY_GLOBAL_BRAND_COLOR_ARGB, legacyColor)

        // Startup with no active user & no guest mode MUST always be default green (0L)
        assertEquals(
            AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB,
            AppBrandColorPolicy.resolveStartupColor(store, signedInUid = null, isGuestModeActive = false)
        )
        // Startup for a new user without per-UID entry MUST NOT read legacy global key
        assertEquals(
            AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB,
            AppBrandColorPolicy.resolveStartupColor(store, signedInUid = "uid_new", isGuestModeActive = false)
        )
        // Startup for Guest without guest key MUST NOT read legacy global key
        assertEquals(
            AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB,
            AppBrandColorPolicy.resolveStartupColor(store, signedInUid = null, isGuestModeActive = true)
        )

        // Saving or clearing scrubs the legacy global key
        AppBrandColorPolicy.saveUserColor(store, "uid_new", 0xFF0EA5E9L)
        assertFalse(store.contains(AppBrandColorPolicy.PREF_LEGACY_GLOBAL_BRAND_COLOR_ARGB))
        assertEquals(
            0xFF0EA5E9L,
            AppBrandColorPolicy.resolveStartupColor(store, signedInUid = "uid_new", isGuestModeActive = false)
        )
    }

    @Test
    fun resolveThemeBrandColor_alwaysForcesDefaultGreenOnAuthAndLoggedOutScreens() {
        val customPurple = 0xFF8B5CF6L

        // Signed-in user in main app -> uses custom color
        assertEquals(
            customPurple,
            AppBrandColorPolicy.resolveThemeBrandColor(
                hasSignedInUser = true,
                isGuestModeActive = false,
                isShowingAuthScreen = false,
                activeBrandColorArgb = customPurple
            )
        )

        // Guest user in main app -> uses guest custom color
        assertEquals(
            customPurple,
            AppBrandColorPolicy.resolveThemeBrandColor(
                hasSignedInUser = false,
                isGuestModeActive = true,
                isShowingAuthScreen = false,
                activeBrandColorArgb = customPurple
            )
        )

        // Auth screen open (even if Guest is active or previous user had color) -> ALWAYS default green (0L)
        assertEquals(
            AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB,
            AppBrandColorPolicy.resolveThemeBrandColor(
                hasSignedInUser = false,
                isGuestModeActive = true,
                isShowingAuthScreen = true,
                activeBrandColorArgb = customPurple
            )
        )
        assertEquals(
            AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB,
            AppBrandColorPolicy.resolveThemeBrandColor(
                hasSignedInUser = true,
                isGuestModeActive = false,
                isShowingAuthScreen = true,
                activeBrandColorArgb = customPurple
            )
        )

        // Signed-out / no user & no guest -> ALWAYS default green (0L)
        assertEquals(
            AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB,
            AppBrandColorPolicy.resolveThemeBrandColor(
                hasSignedInUser = false,
                isGuestModeActive = false,
                isShowingAuthScreen = false,
                activeBrandColorArgb = customPurple
            )
        )
    }

    @Test
    fun firestoreSafeMappers_readsAndSanitizesAppBrandColorArgb_withBackwardCompatDefault() {
        val legacyDoc = mapOf<String, Any?>(
            "uid" to "u1",
            "email" to "a@example.com",
            "displayName" to "Alex"
        )
        val legacyProfile = mapUserProfileFromFields("u1") { legacyDoc[it] }
        assertEquals(0L, legacyProfile.appBrandColorArgb)

        val validDoc = mapOf<String, Any?>(
            "uid" to "u1",
            "appBrandColorArgb" to 0xFF2563EBL
        )
        val validProfile = mapUserProfileFromFields("u1") { validDoc[it] }
        assertEquals(0xFF2563EBL, validProfile.appBrandColorArgb)

        val tamperedDoc = mapOf<String, Any?>(
            "uid" to "u1",
            "appBrandColorArgb" to "not_a_number"
        )
        val tamperedProfile = mapUserProfileFromFields("u1") { tamperedDoc[it] }
        assertEquals(0L, tamperedProfile.appBrandColorArgb)

        val outOfRangeDoc = mapOf<String, Any?>(
            "uid" to "u1",
            "appBrandColorArgb" to -999L
        )
        assertTrue(mapUserProfileFromFields("u1") { outOfRangeDoc[it] }.appBrandColorArgb == 0L)
    }
}
