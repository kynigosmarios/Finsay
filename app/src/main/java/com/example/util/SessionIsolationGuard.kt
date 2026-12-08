package com.example.util

import java.io.File

/**
 * Pure, deterministic isolation rules and atomic vault storage separating
 * Local Guest Mode data from Cloud Firebase user accounts.
 *
 * Core Invariants:
 * 1. Room is strictly an active-session workspace stamped with [PREF_ROOM_OWNER_UID].
 * 2. Local Guest data lives durably in its own private vault file ([LOCAL_GUEST_VAULT_FILENAME])
 *    and is NEVER written from a Cloud session.
 * 3. Cloud listeners and mutations can NEVER write into Room or UI state unless the
 *    session epoch, active Firebase UID, and Room owner stamp all match.
 * 4. Transitions between Guest <-> Cloud A <-> Cloud B always wipe Room atomically
 *    before mounting the next owner.
 */
object SessionIsolationGuard {

    const val PREF_ROOM_OWNER_UID = "room_owner_uid_v1"
    const val PREF_GUEST_CURRENCY_CODE = "guest_currency_code_v1"
    const val LOCAL_GUEST_UID = "local_guest"
    const val LOCAL_GUEST_HOUSEHOLD_ID = "local_guest_household"
    private const val LOCAL_GUEST_VAULT_FILENAME = "local_guest_vault_v1.json"
    private const val LOCAL_GUEST_VAULT_TMP_FILENAME = "local_guest_vault_v1.json.tmp"

    enum class GuestMountAction {
        /** Room is already stamped as exclusively owned by Guest. */
        KEEP_CURRENT_GUEST_ROOM,
        /** Room belongs to a different owner (or signed-out); wipe Room and restore Guest vault. */
        WIPE_AND_RESTORE_VAULT,
        /** Room belongs to a different owner (or signed-out) and no Guest vault exists; wipe and seed fresh. */
        WIPE_AND_SEED_FRESH
    }

    /**
     * Determines whether Room MUST be wiped at cold app startup before any flow observes it.
     */
    fun shouldWipeRoomOnStartup(
        firebaseCurrentUid: String?,
        roomOwnerUid: String?,
        isGuestModeActive: Boolean
    ): Boolean {
        val cleanFirebaseUid = firebaseCurrentUid?.trim().orEmpty()
        val cleanRoomOwner = roomOwnerUid?.trim().orEmpty()

        return when {
            // A cloud user is signed in: Room is ONLY safe to keep if it already belongs to this exact cloud UID.
            cleanFirebaseUid.isNotEmpty() -> cleanRoomOwner != cleanFirebaseUid
            // Signed out and entering Guest Mode: Room is ONLY safe to keep if it already belongs to Guest.
            isGuestModeActive -> cleanRoomOwner != LOCAL_GUEST_UID
            // Signed out on Auth screen: wipe any leftover Cloud user rows immediately.
            else -> cleanRoomOwner.isNotEmpty() && cleanRoomOwner != LOCAL_GUEST_UID
        }
    }

    /**
     * Determines whether Room's current rows are strictly owned by Guest Mode and safe to
     * snapshot into the isolated Local Guest Vault.
     *
     * HARD RULE: Never returns true if a Firebase user is signed in or Room is stamped with a cloud UID.
     */
    fun shouldSnapshotRoomToGuestVault(
        roomOwnerUid: String?,
        firebaseCurrentUid: String?,
        currentHouseholdId: String?
    ): Boolean {
        if (!firebaseCurrentUid.isNullOrBlank()) return false
        if (roomOwnerUid != LOCAL_GUEST_UID) return false
        if (!currentHouseholdId.isNullOrBlank() && currentHouseholdId != LOCAL_GUEST_HOUSEHOLD_ID) {
            return false
        }
        return true
    }

    /**
     * Decides how Guest Mode must mount Room based on the current Room ownership stamp
     * and whether a durable Local Guest Vault exists on disk.
     */
    fun decideGuestVaultRestore(
        roomOwnerUid: String?,
        hasVaultFile: Boolean
    ): GuestMountAction {
        if (roomOwnerUid == LOCAL_GUEST_UID) {
            return GuestMountAction.KEEP_CURRENT_GUEST_ROOM
        }
        return if (hasVaultFile) {
            GuestMountAction.WIPE_AND_RESTORE_VAULT
        } else {
            GuestMountAction.WIPE_AND_SEED_FRESH
        }
    }

    /**
     * Strict guard evaluated before ANY Cloud Firestore snapshot/write updates UI StateFlows or Room.
     */
    fun isCloudWritePermitted(
        capturedEpoch: Long,
        currentEpoch: Long,
        expectedUid: String,
        activeFirebaseUid: String?,
        roomOwnerUid: String?,
        isGuestModeActive: Boolean,
        expectedHouseholdId: String? = null,
        activeHouseholdId: String? = null
    ): Boolean {
        if (capturedEpoch != currentEpoch) return false
        if (isGuestModeActive) return false
        if (expectedUid.isBlank() || expectedUid == LOCAL_GUEST_UID) return false
        if (activeFirebaseUid != expectedUid) return false
        if (roomOwnerUid != expectedUid) return false
        if (expectedHouseholdId != null) {
            if (expectedHouseholdId.isBlank() || expectedHouseholdId == LOCAL_GUEST_HOUSEHOLD_ID) return false
            if (activeHouseholdId != expectedHouseholdId) return false
        }
        return true
    }

    /**
     * Strict guard evaluated before Guest Mode initialization/restoration writes to UI StateFlows or Room.
     */
    fun isGuestWritePermitted(
        capturedEpoch: Long,
        currentEpoch: Long,
        activeFirebaseUid: String?,
        isGuestModeActive: Boolean
    ): Boolean {
        return capturedEpoch == currentEpoch &&
            isGuestModeActive &&
            activeFirebaseUid.isNullOrBlank()
    }

    /**
     * Strict guard ensuring staged Guest->Cloud migration data can ONLY be applied to the
     * exact newly created cloud account UID that explicitly opted in during Sign Up.
     */
    fun canMigrateLocalGuestDataToUid(
        stagedTargetUid: String?,
        actualTargetUid: String?,
        activeHouseholdId: String?
    ): Boolean {
        if (stagedTargetUid.isNullOrBlank() || actualTargetUid.isNullOrBlank()) return false
        if (actualTargetUid == LOCAL_GUEST_UID) return false
        if (stagedTargetUid != actualTargetUid) return false
        if (activeHouseholdId.isNullOrBlank() || activeHouseholdId == LOCAL_GUEST_HOUSEHOLD_ID) return false
        return true
    }

    /**
     * Atomic file storage for the isolated Local Guest Vault.
     */
    object LocalGuestVaultStorage {
        fun vaultFile(filesDir: File): File = File(filesDir, LOCAL_GUEST_VAULT_FILENAME)

        fun exists(filesDir: File): Boolean {
            val file = vaultFile(filesDir)
            return file.exists() && file.isFile && file.length() > 0L
        }

        fun writeAtomic(filesDir: File, jsonContent: String): Boolean {
            return try {
                if (!filesDir.exists()) filesDir.mkdirs()
                val tmp = File(filesDir, LOCAL_GUEST_VAULT_TMP_FILENAME)
                val target = vaultFile(filesDir)
                tmp.writeText(jsonContent, Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    // Fallback on filesystems where renameTo does not overwrite existing files
                    target.writeText(jsonContent, Charsets.UTF_8)
                    tmp.delete()
                }
                target.exists() && target.length() > 0L
            } catch (_: Exception) {
                false
            }
        }

        fun readRaw(filesDir: File): String? {
            return try {
                val file = vaultFile(filesDir)
                if (!file.exists() || !file.isFile) null else file.readText(Charsets.UTF_8)
            } catch (_: Exception) {
                null
            }
        }

        fun delete(filesDir: File): Boolean {
            return try {
                val target = vaultFile(filesDir)
                val tmp = File(filesDir, LOCAL_GUEST_VAULT_TMP_FILENAME)
                val deletedTmp = !tmp.exists() || tmp.delete()
                val deletedTarget = !target.exists() || target.delete()
                deletedTmp && deletedTarget
            } catch (_: Exception) {
                false
            }
        }
    }
}
