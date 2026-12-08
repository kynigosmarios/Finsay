package com.example

import com.example.util.SessionIsolationGuard
import com.example.util.SessionIsolationGuard.GuestMountAction
import com.example.util.SessionIsolationGuard.LOCAL_GUEST_HOUSEHOLD_ID
import com.example.util.SessionIsolationGuard.LOCAL_GUEST_UID
import com.example.util.SessionIsolationGuard.LocalGuestVaultStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Pure JVM unit & multi-cycle stress tests verifying 100% bidirectional isolation between
 * Local Guest Mode and Cloud Firebase accounts across repeated Sign In / Sign Out / Sign Up
 * / Restart / Crash-Recovery transitions.
 */
class SessionIsolationStressTest {

    @Test
    fun startupWipeRulesCoverAllOwnerAndAuthPermutations() {
        // Cloud user signed in: keep ONLY if Room owner matches exact Cloud UID
        assertFalse(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = "uid_alice",
                roomOwnerUid = "uid_alice",
                isGuestModeActive = false
            )
        )
        assertTrue(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = "uid_alice",
                roomOwnerUid = LOCAL_GUEST_UID,
                isGuestModeActive = false
            )
        )
        assertTrue(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = "uid_alice",
                roomOwnerUid = "uid_bob",
                isGuestModeActive = false
            )
        )
        assertTrue(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = "uid_alice",
                roomOwnerUid = "",
                isGuestModeActive = false
            )
        )
        assertTrue(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = "uid_alice",
                roomOwnerUid = null,
                isGuestModeActive = false
            )
        )

        // Signed out & Guest active: keep ONLY if Room owner is LOCAL_GUEST_UID
        assertFalse(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = null,
                roomOwnerUid = LOCAL_GUEST_UID,
                isGuestModeActive = true
            )
        )
        assertTrue(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = null,
                roomOwnerUid = "uid_alice",
                isGuestModeActive = true
            )
        )
        assertTrue(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = null,
                roomOwnerUid = "",
                isGuestModeActive = true
            )
        )

        // Signed out on Auth screen (Guest inactive): wipe leftover Cloud Room, keep Guest Room
        assertTrue(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = null,
                roomOwnerUid = "uid_alice",
                isGuestModeActive = false
            )
        )
        assertFalse(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = null,
                roomOwnerUid = LOCAL_GUEST_UID,
                isGuestModeActive = false
            )
        )
        assertFalse(
            SessionIsolationGuard.shouldWipeRoomOnStartup(
                firebaseCurrentUid = null,
                roomOwnerUid = "",
                isGuestModeActive = false
            )
        )
    }

    @Test
    fun guestVaultSnapshotGuardNeverAllowsCloudDataIntoGuestVault() {
        // Valid guest snapshot states
        assertTrue(
            SessionIsolationGuard.shouldSnapshotRoomToGuestVault(
                roomOwnerUid = LOCAL_GUEST_UID,
                firebaseCurrentUid = null,
                currentHouseholdId = null
            )
        )
        assertTrue(
            SessionIsolationGuard.shouldSnapshotRoomToGuestVault(
                roomOwnerUid = LOCAL_GUEST_UID,
                firebaseCurrentUid = "",
                currentHouseholdId = LOCAL_GUEST_HOUSEHOLD_ID
            )
        )

        // Forbidden: any active Firebase user
        assertFalse(
            SessionIsolationGuard.shouldSnapshotRoomToGuestVault(
                roomOwnerUid = LOCAL_GUEST_UID,
                firebaseCurrentUid = "uid_alice",
                currentHouseholdId = LOCAL_GUEST_HOUSEHOLD_ID
            )
        )
        // Forbidden: Room owned by cloud user
        assertFalse(
            SessionIsolationGuard.shouldSnapshotRoomToGuestVault(
                roomOwnerUid = "uid_alice",
                firebaseCurrentUid = null,
                currentHouseholdId = null
            )
        )
        // Forbidden: unknown/wiped Room owner
        assertFalse(
            SessionIsolationGuard.shouldSnapshotRoomToGuestVault(
                roomOwnerUid = "",
                firebaseCurrentUid = null,
                currentHouseholdId = null
            )
        )
        // Forbidden: cloud household mounted
        assertFalse(
            SessionIsolationGuard.shouldSnapshotRoomToGuestVault(
                roomOwnerUid = LOCAL_GUEST_UID,
                firebaseCurrentUid = null,
                currentHouseholdId = "hh_cloud_123"
            )
        )
    }

    @Test
    fun guestMountDecisionSelectsKeepRestoreOrFreshSeedDeterministically() {
        assertEquals(
            GuestMountAction.KEEP_CURRENT_GUEST_ROOM,
            SessionIsolationGuard.decideGuestVaultRestore(LOCAL_GUEST_UID, hasVaultFile = true)
        )
        assertEquals(
            GuestMountAction.KEEP_CURRENT_GUEST_ROOM,
            SessionIsolationGuard.decideGuestVaultRestore(LOCAL_GUEST_UID, hasVaultFile = false)
        )
        assertEquals(
            GuestMountAction.WIPE_AND_RESTORE_VAULT,
            SessionIsolationGuard.decideGuestVaultRestore("uid_alice", hasVaultFile = true)
        )
        assertEquals(
            GuestMountAction.WIPE_AND_RESTORE_VAULT,
            SessionIsolationGuard.decideGuestVaultRestore("", hasVaultFile = true)
        )
        assertEquals(
            GuestMountAction.WIPE_AND_RESTORE_VAULT,
            SessionIsolationGuard.decideGuestVaultRestore(null, hasVaultFile = true)
        )
        assertEquals(
            GuestMountAction.WIPE_AND_SEED_FRESH,
            SessionIsolationGuard.decideGuestVaultRestore("uid_alice", hasVaultFile = false)
        )
        assertEquals(
            GuestMountAction.WIPE_AND_SEED_FRESH,
            SessionIsolationGuard.decideGuestVaultRestore("", hasVaultFile = false)
        )
    }

    @Test
    fun cloudAndGuestWriteGuardsRejectStaleEpochsAndCrossOwnerEmissions() {
        // Exact cloud match -> permitted
        assertTrue(
            SessionIsolationGuard.isCloudWritePermitted(
                capturedEpoch = 5L,
                currentEpoch = 5L,
                expectedUid = "uid_alice",
                activeFirebaseUid = "uid_alice",
                roomOwnerUid = "uid_alice",
                isGuestModeActive = false,
                expectedHouseholdId = "hh_alice",
                activeHouseholdId = "hh_alice"
            )
        )
        // Stale epoch -> blocked
        assertFalse(
            SessionIsolationGuard.isCloudWritePermitted(
                capturedEpoch = 4L,
                currentEpoch = 5L,
                expectedUid = "uid_alice",
                activeFirebaseUid = "uid_alice",
                roomOwnerUid = "uid_alice",
                isGuestModeActive = false,
                expectedHouseholdId = "hh_alice",
                activeHouseholdId = "hh_alice"
            )
        )
        // Switched to Guest Mode -> blocked
        assertFalse(
            SessionIsolationGuard.isCloudWritePermitted(
                capturedEpoch = 5L,
                currentEpoch = 5L,
                expectedUid = "uid_alice",
                activeFirebaseUid = null,
                roomOwnerUid = LOCAL_GUEST_UID,
                isGuestModeActive = true,
                expectedHouseholdId = "hh_alice",
                activeHouseholdId = LOCAL_GUEST_HOUSEHOLD_ID
            )
        )
        // Switched to Cloud Account B -> blocked
        assertFalse(
            SessionIsolationGuard.isCloudWritePermitted(
                capturedEpoch = 5L,
                currentEpoch = 5L,
                expectedUid = "uid_alice",
                activeFirebaseUid = "uid_bob",
                roomOwnerUid = "uid_bob",
                isGuestModeActive = false,
                expectedHouseholdId = "hh_alice",
                activeHouseholdId = "hh_bob"
            )
        )
        // Cloud Room owner not yet stamped -> blocked
        assertFalse(
            SessionIsolationGuard.isCloudWritePermitted(
                capturedEpoch = 5L,
                currentEpoch = 5L,
                expectedUid = "uid_alice",
                activeFirebaseUid = "uid_alice",
                roomOwnerUid = LOCAL_GUEST_UID,
                isGuestModeActive = false
            )
        )
        // Cloud household targeting local_guest_household -> blocked
        assertFalse(
            SessionIsolationGuard.isCloudWritePermitted(
                capturedEpoch = 5L,
                currentEpoch = 5L,
                expectedUid = "uid_alice",
                activeFirebaseUid = "uid_alice",
                roomOwnerUid = "uid_alice",
                isGuestModeActive = false,
                expectedHouseholdId = LOCAL_GUEST_HOUSEHOLD_ID,
                activeHouseholdId = LOCAL_GUEST_HOUSEHOLD_ID
            )
        )

        // Guest writes
        assertTrue(
            SessionIsolationGuard.isGuestWritePermitted(
                capturedEpoch = 7L,
                currentEpoch = 7L,
                activeFirebaseUid = null,
                isGuestModeActive = true
            )
        )
        assertFalse(
            SessionIsolationGuard.isGuestWritePermitted(
                capturedEpoch = 6L,
                currentEpoch = 7L,
                activeFirebaseUid = null,
                isGuestModeActive = true
            )
        )
        assertFalse(
            SessionIsolationGuard.isGuestWritePermitted(
                capturedEpoch = 7L,
                currentEpoch = 7L,
                activeFirebaseUid = "uid_alice",
                isGuestModeActive = true
            )
        )
        assertFalse(
            SessionIsolationGuard.isGuestWritePermitted(
                capturedEpoch = 7L,
                currentEpoch = 7L,
                activeFirebaseUid = null,
                isGuestModeActive = false
            )
        )
    }

    @Test
    fun migrationGuardRequiresExactTargetUidAndCloudHousehold() {
        assertTrue(
            SessionIsolationGuard.canMigrateLocalGuestDataToUid(
                stagedTargetUid = "uid_new_user",
                actualTargetUid = "uid_new_user",
                activeHouseholdId = "hh_new_user"
            )
        )
        assertFalse(
            SessionIsolationGuard.canMigrateLocalGuestDataToUid(
                stagedTargetUid = "uid_new_user",
                actualTargetUid = "uid_other_user",
                activeHouseholdId = "hh_other_user"
            )
        )
        assertFalse(
            SessionIsolationGuard.canMigrateLocalGuestDataToUid(
                stagedTargetUid = null,
                actualTargetUid = "uid_new_user",
                activeHouseholdId = "hh_new_user"
            )
        )
        assertFalse(
            SessionIsolationGuard.canMigrateLocalGuestDataToUid(
                stagedTargetUid = LOCAL_GUEST_UID,
                actualTargetUid = LOCAL_GUEST_UID,
                activeHouseholdId = "hh_new_user"
            )
        )
        assertFalse(
            SessionIsolationGuard.canMigrateLocalGuestDataToUid(
                stagedTargetUid = "uid_new_user",
                actualTargetUid = "uid_new_user",
                activeHouseholdId = LOCAL_GUEST_HOUSEHOLD_ID
            )
        )
    }

    @Test
    fun atomicVaultStoragePersistsOverwritesAndDeletesCleanly() {
        val tempDir: File = Files.createTempDirectory("finsay_vault_test").toFile()
        try {
            assertFalse(LocalGuestVaultStorage.exists(tempDir))
            assertNull(LocalGuestVaultStorage.readRaw(tempDir))

            val payload1 = """{"v":1,"items":["guest_coffee_3.50"]}"""
            assertTrue(LocalGuestVaultStorage.writeAtomic(tempDir, payload1))
            assertTrue(LocalGuestVaultStorage.exists(tempDir))
            assertEquals(payload1, LocalGuestVaultStorage.readRaw(tempDir))
            // Temp file must not remain after atomic rename
            assertFalse(File(tempDir, "local_guest_vault_v1.json.tmp").exists())

            val payload2 = """{"v":1,"items":["guest_coffee_3.50","guest_market_42.00"]}"""
            assertTrue(LocalGuestVaultStorage.writeAtomic(tempDir, payload2))
            assertEquals(payload2, LocalGuestVaultStorage.readRaw(tempDir))
            assertFalse(File(tempDir, "local_guest_vault_v1.json.tmp").exists())

            assertTrue(LocalGuestVaultStorage.delete(tempDir))
            assertFalse(LocalGuestVaultStorage.exists(tempDir))
            assertNull(LocalGuestVaultStorage.readRaw(tempDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    /**
     * End-to-end 25-cycle state-machine stress test mirroring the exact ViewModel/Delegate
     * isolation protocol:
     *   Guest <-> Cloud A <-> Signed Out <-> Guest <-> Cloud B <-> Crash Recovery
     *   <-> Delayed Stale Cloud Callbacks <-> Sign Up (No Transfer) <-> Sign Up (Yes Transfer)
     *
     * Asserts ZERO data leakage in either direction and ZERO Guest data loss across all cycles.
     */
    @Test
    fun repeatedSignInSignOutGuestCyclesMaintainStrictBidirectionalIsolation() {
        val vaultDir: File = Files.createTempDirectory("finsay_isolation_stress").toFile()
        try {
            val harness = SessionIsolationHarness(vaultDir)
            harness.seedCloudAccount("uid_alice", "hh_alice", listOf("ALICE_RENT_650", "ALICE_GYM_40"))
            harness.seedCloudAccount("uid_bob", "hh_bob", listOf("BOB_CAR_300", "BOB_INTERNET_35"))

            val expectedGuestItems = mutableListOf<String>()

            // Enter Guest Mode initially
            harness.enterGuestMode()
            assertEquals(LOCAL_GUEST_UID, harness.roomOwnerUid)
            assertTrue(harness.uiItems.isEmpty())

            // Run 25 complete multi-account round trips
            for (cycle in 1..25) {
                // 1. Add a new Guest-only expense in Guest Mode
                val guestItem = "GUEST_EXPENSE_CYCLE_$cycle"
                harness.addItemInCurrentSession(guestItem)
                expectedGuestItems.add(guestItem)
                assertEquals(expectedGuestItems, harness.uiItems)
                assertEquals(expectedGuestItems, harness.roomItems)

                // 2. Navigate to Auth Screen -> must snapshot Guest Vault
                harness.openAuthScreenFromGuest()
                assertTrue(LocalGuestVaultStorage.exists(vaultDir))

                // 3. Sign in to Cloud Account A (Alice)
                val aliceEpoch = harness.signInCloud("uid_alice", "hh_alice")
                assertEquals("uid_alice", harness.roomOwnerUid)
                assertTrue(harness.uiItems.containsAll(listOf("ALICE_RENT_650", "ALICE_GYM_40")))
                assertTrue(
                    "Guest data leaked into Cloud Account A on cycle $cycle!",
                    harness.uiItems.none { it.startsWith("GUEST_") }
                )
                assertTrue(
                    "Cloud Account B data leaked into Cloud Account A on cycle $cycle!",
                    harness.uiItems.none { it.startsWith("BOB_") }
                )

                // Add a Cloud A item; must NEVER touch Local Guest Vault
                val aliceCycleItem = "ALICE_EXTRA_$cycle"
                harness.addItemInCurrentSession(aliceCycleItem)
                assertFalse(
                    "Cloud A data leaked into Guest Vault!",
                    LocalGuestVaultStorage.readRaw(vaultDir).orEmpty().contains("ALICE_")
                )

                // 4. Sign out of Cloud Account A -> Room wiped immediately, Vault preserved
                harness.signOut()
                assertTrue(harness.roomItems.isEmpty())
                assertTrue(harness.uiItems.isEmpty())
                assertEquals("", harness.roomOwnerUid)
                assertTrue(LocalGuestVaultStorage.exists(vaultDir))

                // 5. Simulate a late/stale Firestore emission from Alice arriving while signed out!
                val staleAppliedWhileSignedOut = harness.deliverFirestoreSnapshot(
                    capturedEpoch = aliceEpoch,
                    uid = "uid_alice",
                    householdId = "hh_alice",
                    items = listOf("ALICE_STALE_GHOST_$cycle")
                )
                assertFalse(staleAppliedWhileSignedOut)
                assertTrue(harness.roomItems.isEmpty())

                // 6. Re-enter Guest Mode -> must restore ALL accumulated Guest items with ZERO Cloud leakage
                harness.enterGuestMode()
                assertEquals(LOCAL_GUEST_UID, harness.roomOwnerUid)
                assertEquals(expectedGuestItems, harness.uiItems)
                assertEquals(expectedGuestItems, harness.roomItems)
                assertTrue(
                    "Cloud data leaked into Guest Mode on cycle $cycle!",
                    harness.uiItems.none { it.startsWith("ALICE_") || it.startsWith("BOB_") }
                )

                // 7. Simulate a stale Firestore emission from Alice arriving WHILE in Guest Mode!
                val staleAppliedDuringGuest = harness.deliverFirestoreSnapshot(
                    capturedEpoch = aliceEpoch,
                    uid = "uid_alice",
                    householdId = "hh_alice",
                    items = listOf("ALICE_STALE_INTO_GUEST_$cycle")
                )
                assertFalse(staleAppliedDuringGuest)
                assertEquals(expectedGuestItems, harness.uiItems)

                // 8. Sign directly into Cloud Account B (Bob) from Guest Mode
                val bobEpoch = harness.signInCloud("uid_bob", "hh_bob")
                assertEquals("uid_bob", harness.roomOwnerUid)
                assertTrue(harness.uiItems.containsAll(listOf("BOB_CAR_300", "BOB_INTERNET_35")))
                assertTrue(
                    "Guest or Alice data leaked into Bob on cycle $cycle!",
                    harness.uiItems.none { it.startsWith("GUEST_") || it.startsWith("ALICE_") }
                )

                // 9. Stale Alice emission arriving during Bob's session -> MUST be rejected!
                val staleAliceDuringBob = harness.deliverFirestoreSnapshot(
                    capturedEpoch = aliceEpoch,
                    uid = "uid_alice",
                    householdId = "hh_alice",
                    items = listOf("ALICE_STALE_INTO_BOB_$cycle")
                )
                assertFalse(staleAliceDuringBob)
                assertTrue(harness.uiItems.none { it.startsWith("ALICE_") })

                // 10. Simulate cold restart while Bob is signed in (normal restart keeps Bob's Room)
                harness.coldRestart()
                assertEquals("uid_bob", harness.roomOwnerUid)
                assertTrue(harness.uiItems.contains("BOB_CAR_300"))
                assertTrue(harness.uiItems.none { it.startsWith("GUEST_") || it.startsWith("ALICE_") })

                // 11. Sign out of Bob and re-enter Guest Mode for next cycle
                harness.signOut()
                assertFalse(
                    harness.deliverFirestoreSnapshot(
                        capturedEpoch = bobEpoch,
                        uid = "uid_bob",
                        householdId = "hh_bob",
                        items = listOf("BOB_STALE_GHOST_$cycle")
                    )
                )
                harness.enterGuestMode()
                assertEquals(expectedGuestItems, harness.uiItems)
            }

            // 12. Simulate crash mid Guest -> Cloud transition (Firebase is Alice, Room still stamped local_guest)
            harness.simulateCrashMidGuestToCloud("uid_alice")
            harness.coldRestart()
            assertEquals("uid_alice", harness.roomOwnerUid)
            assertTrue(harness.uiItems.none { it.startsWith("GUEST_") })
            // Guest vault MUST still hold all 25 guest items safely!
            harness.signOut()
            harness.enterGuestMode()
            assertEquals(expectedGuestItems, harness.uiItems)

            // 13. Sign Up Account C choosing "No, start fresh" -> Account C has 0 Guest items, Vault stays intact
            harness.signUpCloud(uid = "uid_charlie", householdId = "hh_charlie", transferGuestData = false)
            assertTrue(harness.uiItems.isEmpty())
            assertTrue(LocalGuestVaultStorage.exists(vaultDir))
            harness.signOut()
            harness.enterGuestMode()
            assertEquals(expectedGuestItems, harness.uiItems)

            // 14. Sign Up Account D choosing "Yes, transfer local data" -> Guest items move cleanly to D and Vault clears
            harness.signUpCloud(uid = "uid_diana", householdId = "hh_diana", transferGuestData = true)
            assertEquals(expectedGuestItems, harness.uiItems)
            assertFalse(
                "Guest vault must be cleared after explicit migration to prevent duplicate future prompts",
                LocalGuestVaultStorage.exists(vaultDir)
            )
            // After signing out of Diana and entering Guest Mode, Guest starts fresh (0 Diana items)
            harness.signOut()
            harness.enterGuestMode()
            assertTrue(harness.uiItems.isEmpty())
            assertTrue(harness.roomItems.isEmpty())
            assertEquals(LOCAL_GUEST_UID, harness.roomOwnerUid)
            assertNotNull(harness.cloudStore["uid_diana"])
            assertEquals(expectedGuestItems, harness.cloudStore["uid_diana"])
        } finally {
            vaultDir.deleteRecursively()
        }
    }

    /**
     * Faithful in-memory harness exercising [SessionIsolationGuard] + [LocalGuestVaultStorage]
     * with the exact transition rules implemented across OikoNomosViewModel and its delegates.
     */
    private class SessionIsolationHarness(private val vaultDir: File) {
        var sessionEpoch: Long = 1L
        var firebaseUid: String? = null
        var isGuestMode: Boolean = false
        var activeHouseholdId: String? = null
        var roomOwnerUid: String = ""
        val roomItems = mutableListOf<String>()
        val uiItems = mutableListOf<String>()
        val cloudStore = mutableMapOf<String, MutableList<String>>()
        private var stagedMigrationTargetUid: String? = null
        private var stagedMigrationItems: List<String>? = null

        fun seedCloudAccount(uid: String, householdId: String, initialItems: List<String>) {
            cloudStore[uid] = initialItems.toMutableList()
        }

        private fun bumpEpoch(): Long {
            sessionEpoch += 1L
            return sessionEpoch
        }

        private fun encodeItems(items: List<String>): String = items.joinToString("\n")

        private fun decodeItems(raw: String?): List<String> =
            raw?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()

        private fun snapshotGuestVaultIfOwned() {
            if (!SessionIsolationGuard.shouldSnapshotRoomToGuestVault(
                    roomOwnerUid = roomOwnerUid,
                    firebaseCurrentUid = firebaseUid,
                    currentHouseholdId = activeHouseholdId
                )
            ) {
                return
            }
            LocalGuestVaultStorage.writeAtomic(vaultDir, encodeItems(roomItems))
        }

        fun openAuthScreenFromGuest() {
            snapshotGuestVaultIfOwned()
            bumpEpoch()
            isGuestMode = false
        }

        fun enterGuestMode() {
            if (!firebaseUid.isNullOrBlank()) return
            val capturedEpoch = bumpEpoch()
            isGuestMode = true
            activeHouseholdId = LOCAL_GUEST_HOUSEHOLD_ID

            val action = SessionIsolationGuard.decideGuestVaultRestore(
                roomOwnerUid = roomOwnerUid,
                hasVaultFile = LocalGuestVaultStorage.exists(vaultDir)
            )
            when (action) {
                GuestMountAction.KEEP_CURRENT_GUEST_ROOM -> Unit
                GuestMountAction.WIPE_AND_RESTORE_VAULT -> {
                    roomItems.clear()
                    roomItems.addAll(decodeItems(LocalGuestVaultStorage.readRaw(vaultDir)))
                }
                GuestMountAction.WIPE_AND_SEED_FRESH -> {
                    roomItems.clear()
                }
            }
            if (!SessionIsolationGuard.isGuestWritePermitted(
                    capturedEpoch = capturedEpoch,
                    currentEpoch = sessionEpoch,
                    activeFirebaseUid = firebaseUid,
                    isGuestModeActive = isGuestMode
                )
            ) {
                return
            }
            roomOwnerUid = LOCAL_GUEST_UID
            uiItems.clear()
            uiItems.addAll(roomItems)
        }

        fun signInCloud(uid: String, householdId: String): Long {
            snapshotGuestVaultIfOwned()
            val capturedEpoch = bumpEpoch()
            isGuestMode = false
            firebaseUid = uid
            activeHouseholdId = householdId
            roomItems.clear()
            uiItems.clear()
            roomOwnerUid = uid
            val cloudItems = cloudStore.getOrPut(uid) { mutableListOf() }.toList()
            deliverFirestoreSnapshot(capturedEpoch, uid, householdId, cloudItems)
            return capturedEpoch
        }

        fun signUpCloud(uid: String, householdId: String, transferGuestData: Boolean): Long {
            snapshotGuestVaultIfOwned()
            if (transferGuestData) {
                stagedMigrationTargetUid = uid
                stagedMigrationItems = decodeItems(LocalGuestVaultStorage.readRaw(vaultDir))
            } else {
                stagedMigrationTargetUid = null
                stagedMigrationItems = null
            }
            cloudStore.putIfAbsent(uid, mutableListOf())
            val capturedEpoch = signInCloud(uid, householdId)

            if (SessionIsolationGuard.canMigrateLocalGuestDataToUid(
                    stagedTargetUid = stagedMigrationTargetUid,
                    actualTargetUid = uid,
                    activeHouseholdId = activeHouseholdId
                )
            ) {
                val migrated = stagedMigrationItems.orEmpty()
                cloudStore.getOrPut(uid) { mutableListOf() }.addAll(migrated)
                LocalGuestVaultStorage.delete(vaultDir)
                stagedMigrationTargetUid = null
                stagedMigrationItems = null
                deliverFirestoreSnapshot(capturedEpoch, uid, householdId, cloudStore[uid].orEmpty())
            }
            return capturedEpoch
        }

        fun signOut() {
            bumpEpoch()
            firebaseUid = null
            isGuestMode = false
            activeHouseholdId = null
            stagedMigrationTargetUid = null
            stagedMigrationItems = null
            roomItems.clear()
            uiItems.clear()
            roomOwnerUid = ""
        }

        fun addItemInCurrentSession(item: String) {
            if (isGuestMode && firebaseUid.isNullOrBlank()) {
                roomItems.add(item)
                uiItems.add(item)
            } else if (!firebaseUid.isNullOrBlank()) {
                val uid = firebaseUid!!
                cloudStore.getOrPut(uid) { mutableListOf() }.add(item)
                roomItems.add(item)
                uiItems.add(item)
            }
        }

        fun deliverFirestoreSnapshot(
            capturedEpoch: Long,
            uid: String,
            householdId: String,
            items: List<String>
        ): Boolean {
            if (!SessionIsolationGuard.isCloudWritePermitted(
                    capturedEpoch = capturedEpoch,
                    currentEpoch = sessionEpoch,
                    expectedUid = uid,
                    activeFirebaseUid = firebaseUid,
                    roomOwnerUid = roomOwnerUid,
                    isGuestModeActive = isGuestMode,
                    expectedHouseholdId = householdId,
                    activeHouseholdId = activeHouseholdId
                )
            ) {
                return false
            }
            roomItems.clear()
            roomItems.addAll(items)
            uiItems.clear()
            uiItems.addAll(items)
            return true
        }

        fun simulateCrashMidGuestToCloud(newFirebaseUid: String) {
            // Firebase persisted the new login, but the app process died before Room wipe completed
            firebaseUid = newFirebaseUid
            isGuestMode = false
        }

        fun coldRestart() {
            val capturedEpoch = bumpEpoch()
            if (SessionIsolationGuard.shouldWipeRoomOnStartup(
                    firebaseCurrentUid = firebaseUid,
                    roomOwnerUid = roomOwnerUid,
                    isGuestModeActive = isGuestMode
                )
            ) {
                if (roomOwnerUid == LOCAL_GUEST_UID && !LocalGuestVaultStorage.exists(vaultDir)) {
                    LocalGuestVaultStorage.writeAtomic(vaultDir, encodeItems(roomItems))
                }
                roomItems.clear()
                uiItems.clear()
                roomOwnerUid = firebaseUid ?: ""
            }
            val currentUid = firebaseUid
            if (!currentUid.isNullOrBlank()) {
                val hh = "hh_${currentUid.removePrefix("uid_")}"
                activeHouseholdId = hh
                deliverFirestoreSnapshot(capturedEpoch, currentUid, hh, cloudStore[currentUid].orEmpty())
            } else if (isGuestMode) {
                enterGuestMode()
            }
        }
    }
}
