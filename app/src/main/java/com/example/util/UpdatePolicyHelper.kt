package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.SPLIT_SETTLEMENT
import java.util.Locale

enum class UpdateMode {
    NONE,
    SOFT,
    FORCE
}

/**
 * Pure Kotlin decision helper for two-tier app update enforcement (Soft vs. Force Update)
 * and forward-compatibility detection of unknown shared expense `splitType` values.
 *
 * Kept free of Android framework dependencies for fast, deterministic JVM unit testing.
 */
object UpdatePolicyHelper {

    const val KEY_MIN_SUPPORTED_VERSION_CODE = "min_supported_version_code"
    const val DEFAULT_MIN_SUPPORTED_VERSION_CODE = 0L

    /**
     * All `splitType` values supported by this version of Finsay.
     * Blank/empty values are treated as legacy default (`ALL_FAMILY`) and not flagged as unknown.
     */
    val KNOWN_SPLIT_TYPES: Set<String> = setOf(
        "ALL_FAMILY",
        "ALL",
        "SPECIFIC_MEMBERS",
        SPLIT_SETTLEMENT
    )

    /**
     * Evaluates whether the app should show no update prompt ([UpdateMode.NONE]),
     * the non-blocking banner ([UpdateMode.SOFT]), or require an update ([UpdateMode.FORCE]).
     *
     * Safety guarantees:
     * 1. Offline / fetch failure -> always fail-open ([UpdateMode.NONE]) so users can keep logging expenses.
     * 2. Propagation safety -> never returns [UpdateMode.FORCE] unless Google Play actually confirms
     *    a newer build is available for this device (preventing lockout during Play Store rollout delays).
     * 3. Default safety -> `minSupportedVersionCode <= 0L` never triggers [UpdateMode.FORCE].
     */
    fun evaluateUpdateMode(
        currentVersionCode: Int,
        minSupportedVersionCode: Long,
        isPlayStoreUpdateAvailable: Boolean,
        playStoreAvailableVersionCode: Int?,
        isOfflineOrFetchFailed: Boolean
    ): UpdateMode {
        if (isOfflineOrFetchFailed) {
            return UpdateMode.NONE
        }

        val hasNewerPlayBuild = isPlayStoreUpdateAvailable &&
            (playStoreAvailableVersionCode == null || playStoreAvailableVersionCode > currentVersionCode)

        if (!hasNewerPlayBuild) {
            return UpdateMode.NONE
        }

        val requiresForce = minSupportedVersionCode > 0L &&
            currentVersionCode.toLong() < minSupportedVersionCode

        return if (requiresForce) {
            UpdateMode.FORCE
        } else {
            UpdateMode.SOFT
        }
    }

    /**
     * Returns true when [splitType] is known and fully supported by this app version.
     * Null or blank values represent legacy default equal-family splits and are considered known.
     */
    fun isKnownSplitType(splitType: String?): Boolean {
        if (splitType.isNullOrBlank()) return true
        return splitType.trim().uppercase(Locale.ROOT) in KNOWN_SPLIT_TYPES
    }

    /**
     * Returns true when [splitType] is a non-blank value introduced by a newer app version.
     */
    fun isUnknownSplitType(splitType: String?): Boolean = !isKnownSplitType(splitType)

    /**
     * Returns true if any expense in [expenses] contains an unknown `splitType`.
     */
    fun hasUnknownSplitTypes(expenses: List<Expense>): Boolean {
        return expenses.any { isUnknownSplitType(it.splitType) }
    }

    /**
     * Returns the distinct normalized unknown `splitType` values present in [expenses].
     */
    fun findUnknownSplitTypes(expenses: List<Expense>): Set<String> {
        return expenses
            .asSequence()
            .map { it.splitType.trim() }
            .filter { it.isNotEmpty() && isUnknownSplitType(it) }
            .toSet()
    }
}
