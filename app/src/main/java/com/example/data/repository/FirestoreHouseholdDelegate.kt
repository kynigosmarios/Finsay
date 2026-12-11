package com.example.data.repository

import android.util.Log
import com.example.data.model.Household
import com.example.data.model.HouseholdRole
import com.example.data.model.UserProfile
import com.example.data.model.safeString
import com.example.data.model.safeStringList
import com.example.data.model.toSafeHousehold
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.random.Random

internal class FirestoreHouseholdDelegate(
    private val db: FirebaseFirestore
) {
    companion object {
        private const val TAG = "FirestoreSyncRepo"
        private const val HOUSEHOLDS_DISCOVERY_CACHE_TTL_MS = 5_000L
        private const val DELETE_BATCH_CHUNK_SIZE = 400
    }

    private data class CachedHouseholdsEntry(
        val fetchedAtMs: Long,
        val households: List<Household>
    )

    private val householdsDiscoveryCache = java.util.concurrent.ConcurrentHashMap<String, CachedHouseholdsEntry>()

    private fun invalidateDiscoveryCache() {
        householdsDiscoveryCache.clear()
    }

    lateinit var userProfileDelegate: FirestoreUserProfileDelegate

    suspend fun getAllUserHouseholds(
        uid: String,
        email: String,
        excludedHouseholdIds: Set<String> = emptySet()
    ): List<Household> {
        val cacheKey = "$uid|${excludedHouseholdIds.sorted().joinToString(",")}"
        val nowMs = System.currentTimeMillis()
        householdsDiscoveryCache[cacheKey]?.let { cached ->
            if (uid.isNotBlank() && (nowMs - cached.fetchedAtMs) < HOUSEHOLDS_DISCOVERY_CACHE_TTL_MS) {
                return cached.households
            }
        }
        val foundMap = mutableMapOf<String, Household>()

        fun parseAndAccept(doc: DocumentSnapshot): Household? = try {
            if (excludedHouseholdIds.contains(doc.id)) null
            else {
                val deletedFor = doc.safeStringList("deletedForUsers") ?: emptyList()
                if (uid.isNotBlank() && deletedFor.contains(uid)) null
                else {
                    val h = doc.toSafeHousehold()
                    if (h.id.isBlank()) h.id = doc.id
                    val rawName = doc.safeString("name")
                    if (!rawName.isNullOrBlank()) h.name = rawName
                    h
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "parseAndAccept household ${doc.id} failed: ${t.message}")
            null
        }

        if (uid.isNotBlank()) {
            try {
                val qOwner = db.collection("households").whereEqualTo("ownerId", uid).get().await()
                for (doc in qOwner.documents) {
                    parseAndAccept(doc)?.let { foundMap[it.id] = it }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Log.w(TAG, "getAllUserHouseholds owner error: ${t.message}")
            }

            try {
                val qMembers = db.collection("households").whereArrayContains("memberUids", uid).get().await()
                for (doc in qMembers.documents) {
                    parseAndAccept(doc)?.let { foundMap[it.id] = it }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Log.w(TAG, "getAllUserHouseholds memberUids error: ${t.message}")
            }

            var existingProfileHouseholdIds: Set<String> = emptySet()
            try {
                val uDoc = db.collection("users").document(uid).get().await()
                if (uDoc.exists()) {
                    val hid = uDoc.safeString("householdId")
                    val hids = uDoc.safeStringList("householdIds") ?: emptyList()
                    existingProfileHouseholdIds = hids.filter { it.isNotBlank() }.toSet()
                    val allProfileHids = (listOfNotNull(hid) + hids)
                        .filter { it.isNotBlank() && !excludedHouseholdIds.contains(it) }
                        .distinct()
                    for (targetHid in allProfileHids) {
                        if (!foundMap.containsKey(targetHid)) {
                            try {
                                val hDoc = db.collection("households").document(targetHid).get().await()
                                if (hDoc.exists()) parseAndAccept(hDoc)?.let { foundMap[it.id] = it }
                            } catch (_: Throwable) {}
                        }
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Log.w(TAG, "getAllUserHouseholds user profile error: ${t.message}")
            }

            val resultList = foundMap.values.toList()
            resultList.forEach { h ->
                if (h.id.isNotBlank() && h.memberUids.contains(uid)) {
                    ensuredHouseholdsCache["${h.id}:$uid"] = h
                }
            }

            if (resultList.isNotEmpty()) {
                val validIds = resultList.map { it.id }.filter { it.isNotBlank() }.distinct()
                val hasMissingIds = validIds.any { it !in existingProfileHouseholdIds }
                if (hasMissingIds) {
                    try {
                        db.collection("users").document(uid).set(
                            mapOf("householdIds" to FieldValue.arrayUnion(*validIds.toTypedArray())),
                            SetOptions.merge()
                        ).await()
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.w(TAG, "getAllUserHouseholds profile arrayUnion notice: ${e.message}")
                    }
                }
            }

            householdsDiscoveryCache[cacheKey] = CachedHouseholdsEntry(System.currentTimeMillis(), resultList)
            return resultList
        }

        return foundMap.values.toList()
    }

    suspend fun discoverUserHouseholds(
        uid: String,
        email: String,
        excludedHouseholdIds: Set<String> = emptySet()
    ): List<String> = getAllUserHouseholds(uid, email, excludedHouseholdIds).map { it.id }

    suspend fun findHouseholdWithExpenses(householdIds: List<String>): String? {
        for (hid in householdIds.filter { it.isNotBlank() }.distinct()) {
            try {
                val snap = db.collection("households").document(hid)
                    .collection("expenses").limit(1).get().await()
                if (!snap.isEmpty) return hid
            } catch (_: Exception) {}
        }
        return null
    }

    suspend fun hasExpenses(householdId: String): Boolean {
        if (householdId.isBlank()) return false
        return try {
            val snap = db.collection("households").document(householdId)
                .collection("expenses").limit(1).get().await()
            !snap.isEmpty
        } catch (_: Exception) {
            false
        }
    }

    suspend fun createHousehold(
        ownerUid: String,
        exodologioName: String,
        currencyCode: String = "EUR"
    ): Household {
        val householdId = UUID.randomUUID().toString().take(12)
        val inviteCode = "OIKO-" + Random.nextInt(1000, 9999).toString()
        val cleanCurrency = currencyCode.trim().uppercase().ifBlank { "EUR" }

        val household = Household(
            id = householdId,
            name = exodologioName.ifBlank { "My Household Book" },
            ownerId = ownerUid,
            inviteCode = inviteCode,
            memberUids = listOf(ownerUid),
            memberRoles = mapOf(ownerUid to HouseholdRole.CREATOR.key),
            pendingInviteRole = HouseholdRole.REGISTAR.key,
            currencyCode = cleanCurrency,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )

        try {
            db.collection("households").document(householdId).set(household).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "Error saving new household: ${e.message}")
        }

        try {
            db.collection("users").document(ownerUid).set(
                mapOf(
                    "householdId" to householdId,
                    "householdIds" to FieldValue.arrayUnion(householdId)
                ),
                SetOptions.merge()
            ).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Error updating user with new household: ${e.message}")
        }

        invalidateDiscoveryCache()
        return household
    }

    private val ensuredHouseholdsCache = java.util.concurrent.ConcurrentHashMap<String, Household>()

    suspend fun ensureHouseholdExists(
        householdId: String,
        ownerUid: String,
        householdName: String = "My Household Book"
    ): Household {
        if (householdId.isBlank() || ownerUid.isBlank()) {
            return Household(id = householdId, name = householdName, ownerId = ownerUid, memberUids = listOf(ownerUid))
        }
        val cacheKey = "$householdId:$ownerUid"
        ensuredHouseholdsCache[cacheKey]?.let { return it }

        val docRef = db.collection("households").document(householdId)
        val snapshot = try {
            docRef.get().await()
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            // CRITICAL: Never treat a transient network/auth error as "household missing"
            // or we would overwrite name, memberUids, memberRoles, and inviteCode in Firestore!
            Log.w(TAG, "ensureHouseholdExists read failed for $householdId (skipping write): ${t.message}")
            return Household(id = householdId, name = householdName, ownerId = ownerUid, memberUids = listOf(ownerUid))
        }
        if (snapshot.exists()) {
            val existing = try { snapshot.toSafeHousehold() } catch (_: Throwable) {
                Household(id = householdId, name = householdName, ownerId = ownerUid, memberUids = listOf(ownerUid))
            }
            if (!existing.memberUids.contains(ownerUid)) {
                try {
                    docRef.update("memberUids", FieldValue.arrayUnion(ownerUid)).await()
                } catch (_: Throwable) {}
            }
            ensuredHouseholdsCache[cacheKey] = existing
            return existing
        }

        val newHousehold = Household(
            id = householdId,
            name = householdName.ifBlank { "My Household Book" },
            ownerId = ownerUid,
            inviteCode = "OIKO-" + Random.nextInt(1000, 9999).toString(),
            memberUids = listOf(ownerUid),
            memberRoles = mapOf(ownerUid to HouseholdRole.CREATOR.key),
            pendingInviteRole = HouseholdRole.REGISTAR.key,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        try {
            docRef.set(newHousehold, SetOptions.merge()).await()
            db.collection("users").document(ownerUid).set(
                mapOf(
                    "householdId" to householdId,
                    "householdIds" to FieldValue.arrayUnion(householdId)
                ),
                SetOptions.merge()
            ).await()
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Log.e(TAG, "Error ensuring household in Firestore: ${t.message}")
        }
        return newHousehold
    }

    suspend fun fetchUserHouseholds(householdIds: List<String>, excludedHouseholdIds: Set<String> = emptySet()): List<Household> {
        val filteredIds = householdIds.filter { it.isNotBlank() && !excludedHouseholdIds.contains(it) }
        if (filteredIds.isEmpty()) return emptyList()
        val list = mutableListOf<Household>()
        for (id in filteredIds) {
            try {
                val doc = db.collection("households").document(id).get().await()
                if (doc.exists()) {
                    val h = doc.toSafeHousehold()
                    if (h.id.isBlank()) h.id = doc.id
                    doc.safeString("name")?.takeIf { it.isNotBlank() }?.let { h.name = it }
                    list.add(h)
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Log.w(TAG, "Error fetching household $id", t)
            }
        }
        return list
    }

    suspend fun switchActiveHousehold(uid: String, householdId: String) {
        if (uid.isBlank() || householdId.isBlank()) return
        try {
            db.collection("users").document(uid)
                .set(mapOf("householdId" to householdId), SetOptions.merge())
                .await()
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Log.w(TAG, "switchActiveHousehold notice: ${t.message}")
        }
    }

    suspend fun renameHousehold(householdId: String, newName: String) {
        if (householdId.isBlank() || newName.isBlank()) return
        db.collection("households").document(householdId).set(
            mapOf("id" to householdId, "name" to newName.trim(), "updatedAt" to Timestamp.now()),
            SetOptions.merge()
        ).await()
        invalidateDiscoveryCache()
    }

    suspend fun updateHouseholdCurrency(householdId: String, currencyCode: String) {
        if (householdId.isBlank() || currencyCode.isBlank()) return
        val cleanCode = currencyCode.trim().uppercase()
        db.collection("households").document(householdId).set(
            mapOf("id" to householdId, "currencyCode" to cleanCode, "updatedAt" to Timestamp.now()),
            SetOptions.merge()
        ).await()
        invalidateDiscoveryCache()
    }

    suspend fun updateHouseholdInviteRole(householdId: String, role: String) {
        if (householdId.isBlank()) return
        try {
            db.collection("households").document(householdId).update("pendingInviteRole", role).await()
        } catch (_: Exception) {}
    }

    suspend fun createHouseholdInvite(
        household: Household,
        ownerUid: String,
        role: HouseholdRole
    ): Result<com.example.data.model.HouseholdInvite> {
        if (household.id.isBlank() || ownerUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid household or owner"))
        }
        val safeRole = if (role == HouseholdRole.EDITOR) HouseholdRole.EDITOR.key else HouseholdRole.REGISTAR.key
        val code = com.example.util.QrCodeHelper.generateSecureInviteCode()
        val now = System.currentTimeMillis()
        val expiresAt = now + 7L * 24L * 60L * 60L * 1000L
        val invite = com.example.data.model.HouseholdInvite(
            code = code,
            url = com.example.util.QrCodeHelper.buildInviteUrl(code),
            householdId = household.id,
            householdName = household.name,
            ownerId = ownerUid,
            role = safeRole,
            isActive = true,
            createdAt = now,
            expiresAt = expiresAt
        )
        return try {
            try { ensureHouseholdExists(household.id, ownerUid) } catch (_: Exception) {}
            val payload = hashMapOf<String, Any>(
                "code" to invite.code,
                "householdId" to invite.householdId,
                "householdName" to invite.householdName,
                "ownerId" to invite.ownerId,
                "role" to invite.role,
                "isActive" to true,
                "createdAt" to invite.createdAt,
                "expiresAt" to invite.expiresAt
            )
            db.collection("household_invites").document(code).set(payload).await()
            Result.success(invite)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "createHouseholdInvite error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun joinHouseholdByCode(
        userUid: String,
        inviteCode: String,
        role: String? = null,
        userEmail: String = "",
        userDisplayName: String = ""
    ): Result<Household> {
        val extracted = com.example.util.QrCodeHelper.extractInviteCode(inviteCode)
            ?: return Result.failure(IllegalArgumentException("INVALID_CODE"))
        val normalizedCode = extracted.trim().uppercase()

        return try {
            val inviteRef = db.collection("household_invites").document(normalizedCode)
            val inviteSnap = inviteRef.get().await()

            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("INVITE_NOT_FOUND"))
            }

            val isActive = inviteSnap.getBoolean("isActive") ?: false
            val expiresAt = (inviteSnap.get("expiresAt") as? Number)?.toLong() ?: 0L
            if (!isActive || (expiresAt > 0L && expiresAt < System.currentTimeMillis())) {
                return Result.failure(IllegalStateException("INVITE_EXPIRED"))
            }

            val householdId = inviteSnap.getString("householdId").orEmpty().trim()
            val inviteRole = inviteSnap.getString("role")?.uppercase()
                ?.takeIf { it == HouseholdRole.EDITOR.key || it == HouseholdRole.REGISTAR.key }
                ?: HouseholdRole.REGISTAR.key
            if (householdId.isBlank()) {
                return Result.failure(IllegalStateException("INVITE_INVALID"))
            }

            val householdRef = db.collection("households").document(householdId)
            val alreadyMemberDoc = try {
                householdRef.get().await().takeIf { it.exists() }
            } catch (_: Exception) {
                null
            }

            val finalHousehold = if (alreadyMemberDoc != null) {
                val existing = alreadyMemberDoc.toSafeHousehold().apply {
                    if (id.isBlank()) id = householdId
                }
                existing
            } else {
                val cleanEmail = userEmail.trim().take(160)
                val cleanName = userDisplayName.trim().ifBlank { cleanEmail.substringBefore("@") }.take(120)
                val updates = hashMapOf<String, Any>(
                    "memberUids" to FieldValue.arrayUnion(userUid),
                    "memberRoles.$userUid" to inviteRole,
                    "memberEmails.$userUid" to cleanEmail,
                    "memberNames.$userUid" to cleanName,
                    "deletedForUsers" to FieldValue.arrayRemove(userUid),
                    "lastJoinedInviteCode" to normalizedCode,
                    "updatedAt" to Timestamp.now()
                )
                val batch = db.batch()
                batch.update(householdRef, updates)
                batch.update(inviteRef, mapOf("isActive" to false))
                batch.commit().await()
                val joinedSnap = householdRef.get().await()
                joinedSnap.toSafeHousehold().apply {
                    if (id.isBlank()) id = householdId
                }
            }

            try {
                db.collection("users").document(userUid).set(
                    mapOf(
                        "householdId" to finalHousehold.id,
                        "householdIds" to FieldValue.arrayUnion(finalHousehold.id)
                    ),
                    SetOptions.merge()
                ).await()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(TAG, "joinHouseholdByCode user profile update notice: ${e.message}")
            }

            invalidateDiscoveryCache()
            Result.success(finalHousehold)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "joinHouseholdByCode error: ${e.message}")
            Result.failure(e)
        }
    }

    fun observeHousehold(householdId: String): Flow<Household?> {
        if (householdId.isBlank()) return flowOf(null)
        return db.collection("households").document(householdId)
            .snapshots()
            .map { snapshot ->
                try {
                    if (snapshot.exists()) {
                        val h = snapshot.toSafeHousehold()
                        if (h.id.isBlank()) h.id = snapshot.id
                        snapshot.safeString("name")?.takeIf { it.isNotBlank() }?.let { h.name = it }
                        h
                    } else null
                } catch (t: Throwable) {
                    Log.w(TAG, "observeHousehold map warning: ${t.message}")
                    null
                }
            }
            .catch { t ->
                Log.w(TAG, "observeHousehold flow error (preserving current state): ${t.message}")
            }
    }

    fun observeUserHouseholds(uid: String, email: String): Flow<List<Household>> {
        if (uid.isBlank()) return flowOf(emptyList())

        var memberEmitted = false
        val memberFlow = db.collection("households")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                memberEmitted = true
                snap.documents.mapNotNull { doc ->
                    try {
                        val deletedFor = doc.safeStringList("deletedForUsers") ?: emptyList()
                        if (deletedFor.contains(uid)) return@mapNotNull null
                        doc.toSafeHousehold().apply {
                            if (id.isBlank()) id = doc.id
                            doc.safeString("name")?.let { nm -> if (nm.isNotBlank()) name = nm }
                        }
                    } catch (t: Throwable) {
                        Log.w(TAG, "observeUserHouseholds member map error ${doc.id}: ${t.message}")
                        null
                    }
                }
            }
            .catch { t ->
                Log.w(TAG, "observeUserHouseholds memberFlow error: ${t.message}")
                if (!memberEmitted) emit(emptyList())
            }

        var ownerEmitted = false
        val ownerFlow = db.collection("households")
            .whereEqualTo("ownerId", uid)
            .snapshots()
            .map { snap ->
                ownerEmitted = true
                snap.documents.mapNotNull { doc ->
                    try {
                        val deletedFor = doc.safeStringList("deletedForUsers") ?: emptyList()
                        if (deletedFor.contains(uid)) return@mapNotNull null
                        doc.toSafeHousehold().apply {
                            if (id.isBlank()) id = doc.id
                            doc.safeString("name")?.let { nm -> if (nm.isNotBlank()) name = nm }
                        }
                    } catch (t: Throwable) {
                        Log.w(TAG, "observeUserHouseholds owner map error ${doc.id}: ${t.message}")
                        null
                    }
                }
            }
            .catch { t ->
                Log.w(TAG, "observeUserHouseholds ownerFlow error: ${t.message}")
                if (!ownerEmitted) emit(emptyList())
            }

        return combine(memberFlow, ownerFlow) { mList, oList ->
            (oList + mList).distinctBy { it.id }
        }.catch { t ->
            Log.w(TAG, "observeUserHouseholds combined flow error (preserving current state): ${t.message}")
        }
    }

    suspend fun backfillHouseholdMemberMetadata(
        householdId: String,
        emailsByUid: Map<String, String>,
        namesByUid: Map<String, String>
    ) {
        if (householdId.isBlank() || (emailsByUid.isEmpty() && namesByUid.isEmpty())) return
        try {
            val hDocRef = db.collection("households").document(householdId)
            val doc = hDocRef.get().await()
            if (!doc.exists()) return
            val existing = doc.toSafeHousehold()
            val updatedEmails = existing.memberEmails.toMutableMap()
            val updatedNames = existing.memberNames.toMutableMap()
            var changed = false
            emailsByUid.forEach { (uid, email) ->
                if (uid.isNotBlank() && email.isNotBlank() && updatedEmails[uid].isNullOrBlank()) {
                    updatedEmails[uid] = email
                    changed = true
                }
            }
            namesByUid.forEach { (uid, name) ->
                if (uid.isNotBlank() && name.isNotBlank() && updatedNames[uid].isNullOrBlank()) {
                    updatedNames[uid] = name
                    changed = true
                }
            }
            if (changed) {
                hDocRef.update(
                    mapOf(
                        "memberEmails" to updatedEmails,
                        "memberNames" to updatedNames,
                        "updatedAt" to Timestamp.now()
                    )
                ).await()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "backfillHouseholdMemberMetadata error: ${e.message}")
        }
    }

    suspend fun shareHouseholdWithUser(
        householdId: String,
        targetUser: UserProfile,
        role: HouseholdRole
    ): Household? {
        if (householdId.isBlank() || targetUser.uid.isBlank()) return null
        val targetUid = targetUser.uid.trim()
        val cleanEmail = targetUser.email.trim()
        val lowerEmail = cleanEmail.lowercase()
        val resolvedName = targetUser.displayName.ifBlank {
            "${targetUser.firstName} ${targetUser.lastName}".trim()
        }.ifBlank { cleanEmail.substringBefore("@").ifBlank { "Χρήστης" } }

        val hDocRef = db.collection("households").document(householdId)
        val doc = hDocRef.get().await()
        if (!doc.exists()) return null

        val existing = doc.toSafeHousehold()
        val updatedMemberUids = (existing.memberUids + targetUid).filter { it.isNotBlank() }.distinct()
        val updatedInvitedEmails = (existing.invitedEmails + listOfNotNull(lowerEmail.ifBlank { null })).distinct()
        val updatedRoles = existing.memberRoles.toMutableMap().apply {
            put(targetUid, role.key)
            if (cleanEmail.isNotBlank()) remove(cleanEmail)
            if (lowerEmail.isNotBlank()) remove(lowerEmail)
        }
        val updatedEmails = existing.memberEmails.toMutableMap().apply {
            if (cleanEmail.isNotBlank()) put(targetUid, cleanEmail)
        }
        val updatedNames = existing.memberNames.toMutableMap().apply {
            put(targetUid, resolvedName)
        }
        val deletedFor = (doc.safeStringList("deletedForUsers") ?: emptyList()).filterNot { it == targetUid }

        val payload = hashMapOf<String, Any>(
            "memberUids" to updatedMemberUids,
            "invitedEmails" to updatedInvitedEmails,
            "memberRoles" to updatedRoles,
            "memberEmails" to updatedEmails,
            "memberNames" to updatedNames,
            "deletedForUsers" to deletedFor,
            "updatedAt" to Timestamp.now()
        )
        hDocRef.update(payload).await()
        invalidateDiscoveryCache()

        return existing.copy(
            memberUids = updatedMemberUids,
            invitedEmails = updatedInvitedEmails,
            memberRoles = updatedRoles,
            memberEmails = updatedEmails,
            memberNames = updatedNames
        )
    }

    suspend fun updateSharedUserRole(
        householdId: String,
        targetUid: String,
        targetEmail: String,
        newRole: HouseholdRole
    ): Household? {
        if (householdId.isBlank() || targetUid.isBlank()) return null
        val hDocRef = db.collection("households").document(householdId)
        val doc = hDocRef.get().await()
        if (!doc.exists()) return null

        val existing = doc.toSafeHousehold()
        val updatedRoles = existing.memberRoles.toMutableMap().apply {
            put(targetUid, newRole.key)
            val clean = targetEmail.trim()
            if (clean.isNotBlank()) {
                remove(clean)
                remove(clean.lowercase())
            }
        }
        hDocRef.update(mapOf("memberRoles" to updatedRoles, "updatedAt" to Timestamp.now())).await()
        invalidateDiscoveryCache()
        return existing.copy(memberRoles = updatedRoles)
    }

    suspend fun removeSharedUser(householdId: String, targetUid: String, targetEmail: String): Household? {
        if (householdId.isBlank()) return null
        val hDocRef = db.collection("households").document(householdId)
        val doc = hDocRef.get().await()
        if (!doc.exists()) return null

        val existing = doc.toSafeHousehold()
        val cleanEmail = targetEmail.trim().ifBlank { existing.memberEmails[targetUid].orEmpty().trim() }
        val updatedMemberUids = existing.memberUids.filterNot { it == targetUid }
        val updatedInvited = if (cleanEmail.isNotBlank()) {
            existing.invitedEmails.filterNot { it.equals(cleanEmail, ignoreCase = true) }
        } else existing.invitedEmails
        val updatedRoles = existing.memberRoles.toMutableMap().apply {
            if (targetUid.isNotBlank()) remove(targetUid)
            if (cleanEmail.isNotBlank()) {
                remove(cleanEmail)
                remove(cleanEmail.lowercase())
            }
        }
        val updatedEmails = existing.memberEmails.toMutableMap().apply { if (targetUid.isNotBlank()) remove(targetUid) }
        val updatedNames = existing.memberNames.toMutableMap().apply { if (targetUid.isNotBlank()) remove(targetUid) }
        val updatedDefaultPayers = existing.memberDefaultPayers.toMutableMap().apply { if (targetUid.isNotBlank()) remove(targetUid) }

        hDocRef.update(
            mapOf(
                "memberUids" to updatedMemberUids,
                "invitedEmails" to updatedInvited,
                "memberRoles" to updatedRoles,
                "memberEmails" to updatedEmails,
                "memberNames" to updatedNames,
                "memberDefaultPayers" to updatedDefaultPayers,
                "updatedAt" to Timestamp.now()
            )
        ).await()
        if (existing.ownerId.isNotBlank()) {
            deactivateActiveHouseholdInvites(householdId, existing.ownerId)
        }
        invalidateDiscoveryCache()

        return existing.copy(
            memberUids = updatedMemberUids,
            invitedEmails = updatedInvited,
            memberRoles = updatedRoles,
            memberEmails = updatedEmails,
            memberNames = updatedNames,
            memberDefaultPayers = updatedDefaultPayers
        )
    }

    private suspend fun deactivateActiveHouseholdInvites(householdId: String, ownerId: String) {
        if (householdId.isBlank() || ownerId.isBlank()) return
        val invitesSnap = db.collection("household_invites")
            .whereEqualTo("ownerId", ownerId)
            .get()
            .await()
        val activeForHousehold = invitesSnap.documents.filter { inviteDoc ->
            inviteDoc.getString("householdId") == householdId &&
                inviteDoc.getBoolean("isActive") == true
        }
        if (activeForHousehold.isEmpty()) return
        for (chunk in activeForHousehold.chunked(DELETE_BATCH_CHUNK_SIZE)) {
            val batch = db.batch()
            chunk.forEach { batch.update(it.reference, mapOf("isActive" to false)) }
            batch.commit().await()
        }
    }

    /**
     * Updates a user's default payer member IDs (CSV, supporting 0, 1, 2, or more members).
     * Uses FieldPath so Firestore rules allow any household member (CREATOR, EDITOR, REGISTAR)
     * to update strictly their own UID entry, while CREATOR may also update shared users.
     */
    suspend fun updateUserDefaultPayers(
        householdId: String,
        targetUid: String,
        memberIdsCsv: String
    ): Household? {
        val cleanHid = householdId.trim()
        val cleanUid = targetUid.trim()
        if (cleanHid.isBlank() || cleanUid.isBlank()) return null
        val hDocRef = db.collection("households").document(cleanHid)
        val now = Timestamp.now()
        hDocRef.update(
            FieldPath.of("memberDefaultPayers", cleanUid),
            memberIdsCsv,
            FieldPath.of("updatedAt"),
            now
        ).await()
        val refreshed = try {
            val snap = hDocRef.get().await()
            if (snap.exists()) snap.toSafeHousehold() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
        return refreshed
    }

    suspend fun updateHouseholdSplitRules(
        householdId: String,
        defaultPercentages: Map<String, Double>,
        monthlyPercentages: Map<String, Map<String, Double>>
    ): Household? {
        val cleanHid = householdId.trim()
        if (cleanHid.isBlank()) return null
        val hDocRef = db.collection("households").document(cleanHid)
        val now = Timestamp.now()
        hDocRef.update(
            mapOf(
                "expenseSplitDefault" to defaultPercentages,
                "expenseSplitByMonth" to monthlyPercentages,
                "updatedAt" to now
            )
        ).await()
        return try {
            val snap = hDocRef.get().await()
            if (snap.exists()) snap.toSafeHousehold() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    suspend fun setSharedProHousehold(
        ownerUid: String,
        targetHouseholdId: String?,
        householdIdsToDisable: List<String>
    ) {
        val cleanUid = ownerUid.trim()
        if (cleanUid.isBlank()) return
        val cleanTarget = targetHouseholdId?.trim().orEmpty()
        val now = Timestamp.now()
        val batch = db.batch()
        val userRef = db.collection("users").document(cleanUid)
        batch.update(userRef, mapOf("sharedProHouseholdId" to cleanTarget))

        householdIdsToDisable
            .map { it.trim() }
            .filter { it.isNotBlank() && it != cleanTarget }
            .distinct()
            .forEach { disableHid ->
                val disableRef = db.collection("households").document(disableHid)
                batch.update(
                    disableRef,
                    mapOf(
                        "sharedProActive" to false,
                        "sharedProOwnerUid" to "",
                        "updatedAt" to now
                    )
                )
            }

        if (cleanTarget.isNotBlank()) {
            val targetRef = db.collection("households").document(cleanTarget)
            batch.update(
                targetRef,
                mapOf(
                    "sharedProActive" to true,
                    "sharedProOwnerUid" to cleanUid,
                    "updatedAt" to now
                )
            )
        }
        batch.commit().await()
        invalidateDiscoveryCache()
    }

    suspend fun inviteMemberToHousehold(
        householdId: String,
        email: String,
        role: String = "REGISTAR",
        targetUser: UserProfile? = null
    ) {
        if (householdId.isBlank() || email.isBlank()) return
        val cleanEmail = email.trim()
        val resolvedUser = targetUser ?: userProfileDelegate.findUserByEmail(cleanEmail)
        val parsedRole = HouseholdRole.fromRaw(role, isCreator = false)
        if (resolvedUser != null && resolvedUser.uid.isNotBlank()) {
            shareHouseholdWithUser(householdId, resolvedUser.copy(email = resolvedUser.email.ifBlank { cleanEmail }), parsedRole)
        }
    }

    suspend fun removeMemberFromHousehold(householdId: String, email: String) {
        if (householdId.isBlank() || email.isBlank()) return
        val cleanEmail = email.trim()
        val matched = userProfileDelegate.findUserByEmail(cleanEmail)
        removeSharedUser(householdId, matched?.uid.orEmpty(), cleanEmail)
    }

    private suspend fun deleteCollectionInBatches(
        colRef: CollectionReference,
        throwOnError: Boolean = false
    ) {
        try {
            while (true) {
                val snap = colRef.limit(DELETE_BATCH_CHUNK_SIZE.toLong()).get().await()
                if (snap.isEmpty) break
                val batch = db.batch()
                for (doc in snap.documents) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
                if (snap.size() < DELETE_BATCH_CHUNK_SIZE) break
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Error batch-deleting collection ${colRef.path}: ${e.message}")
            if (throwOnError) throw e
        }
    }

    suspend fun deleteHousehold(householdId: String, userId: String, nextHouseholdId: String? = null) {
        if (householdId.isBlank()) return
        invalidateDiscoveryCache()
        ensuredHouseholdsCache.remove("$householdId:$userId")
        try {
            if (userId.isNotBlank()) {
                val userUpdate = mutableMapOf<String, Any>("householdIds" to FieldValue.arrayRemove(householdId))
                if (!nextHouseholdId.isNullOrBlank()) userUpdate["householdId"] = nextHouseholdId
                val existingUserSnap = try {
                    db.collection("users").document(userId).get().await()
                } catch (_: Exception) {
                    null
                }
                if (existingUserSnap?.getString("sharedProHouseholdId") == householdId) {
                    userUpdate["sharedProHouseholdId"] = ""
                }
                db.collection("users").document(userId).set(userUpdate, SetOptions.merge()).await()
            }
            try {
                val hRef = db.collection("households").document(householdId)
                val hDoc = hRef.get().await()
                if (hDoc.exists()) {
                    val ownerId = hDoc.getString("ownerId").orEmpty()
                    val members = (hDoc.get("memberUids") as? List<*>)?.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) } ?: emptyList()
                    val otherMembers = members.filter { it != userId }
                    if (ownerId == userId && otherMembers.isEmpty()) {
                        try {
                            deactivateActiveHouseholdInvites(householdId, userId)
                        } catch (ie: Exception) {
                            if (ie is CancellationException) throw ie
                            Log.w(TAG, "deleteHousehold invite cleanup notice: ${ie.message}")
                        }
                        val hSubs = listOf(
                            "expenses", "incomes", "categories", "members",
                            "savings_goals", "savingsGoals",
                            "recurring_expenses", "recurringExpenses",
                            "activity", "monthly_totals"
                        )
                        for (sub in hSubs) {
                            deleteCollectionInBatches(hRef.collection(sub))
                        }
                        hRef.delete().await()
                    } else if (ownerId == userId && otherMembers.isNotEmpty()) {
                        // ARC-004: Transfer ownership of shared household to an existing EDITOR (or first remaining member)
                        try {
                            deactivateActiveHouseholdInvites(householdId, userId)
                        } catch (ie: Exception) {
                            if (ie is CancellationException) throw ie
                            Log.w(TAG, "deleteHousehold transfer invite cleanup notice: ${ie.message}")
                        }
                        @Suppress("UNCHECKED_CAST")
                        val existingRoles = (hDoc.get("memberRoles") as? Map<String, Any?>) ?: emptyMap()
                        val nextOwnerUid = otherMembers.firstOrNull { uid ->
                            existingRoles[uid]?.toString()?.equals("EDITOR", ignoreCase = true) == true
                        } ?: otherMembers.first()
                        hRef.update(
                            mapOf(
                                "ownerId" to nextOwnerUid,
                                "memberUids" to FieldValue.arrayRemove(userId),
                                "memberRoles.$nextOwnerUid" to HouseholdRole.CREATOR.key,
                                "memberRoles.$userId" to FieldValue.delete(),
                                "memberEmails.$userId" to FieldValue.delete(),
                                "memberNames.$userId" to FieldValue.delete(),
                                "memberDefaultPayers.$userId" to FieldValue.delete(),
                                "sharedProActive" to false,
                                "sharedProOwnerUid" to "",
                                "updatedAt" to Timestamp.now()
                            )
                        ).await()
                    } else if (ownerId != userId && members.contains(userId)) {
                        hRef.update(
                            mapOf(
                                "memberUids" to FieldValue.arrayRemove(userId),
                                "memberRoles.$userId" to FieldValue.delete(),
                                "memberEmails.$userId" to FieldValue.delete(),
                                "memberNames.$userId" to FieldValue.delete(),
                                "memberDefaultPayers.$userId" to FieldValue.delete(),
                                "updatedAt" to Timestamp.now()
                            )
                        ).await()
                    }
                }
            } catch (he: Exception) {
                if (he is CancellationException) throw he
                Log.w(TAG, "Household document delete/disassociation notice: ${he.message}")
                throw he
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "deleteHousehold error: ${e.message}", e)
            throw e
        }
    }

    suspend fun leaveSharedHousehold(householdId: String, userId: String, userEmail: String) {
        // Policy: EDITOR and REGISTAR users cannot remove themselves from a shared household.
        // Only the household owner (CREATOR) may remove users via removeSharedUser().
        Log.w(TAG, "leaveSharedHousehold blocked for non-owner userId=$userId on householdId=$householdId")
    }

    suspend fun deleteUserEntireData(
        userId: String,
        householdIds: List<String> = emptyList(),
        fallbackEmail: String? = null
    ) {
        if (userId.isBlank()) return
        invalidateDiscoveryCache()

        // Step 1: Read user document BEFORE deleting it so we capture email and all linked householdIds
        var userEmailLower = ""
        val discoveredFromProfile = mutableSetOf<String>()
        val uDoc = db.collection("users").document(userId).get().await()
        if (uDoc.exists()) {
            userEmailLower = uDoc.safeString("email").orEmpty().trim().lowercase()
            uDoc.safeString("householdId")?.takeIf { it.isNotBlank() }?.let { discoveredFromProfile.add(it) }
            uDoc.safeStringList("householdIds")?.filter { it.isNotBlank() }?.let { discoveredFromProfile.addAll(it) }
        }
        if (userEmailLower.isBlank()) {
            userEmailLower = fallbackEmail.orEmpty().trim().lowercase()
        }

        // Step 2: Delete user-owned invite codes in batches
        val invitesSnap = db.collection("household_invites")
            .whereEqualTo("ownerId", userId)
            .get()
            .await()
        if (!invitesSnap.isEmpty) {
            val chunks = invitesSnap.documents.chunked(DELETE_BATCH_CHUNK_SIZE)
            for (chunk in chunks) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }

        // Step 3: Clean up or transfer all user households (including fallback discovery by ownerId & memberUids)
        val discoveredFromQueries = mutableSetOf<String>()
        try {
            db.collection("households")
                .whereEqualTo("ownerId", userId)
                .get()
                .await()
                .documents
                .forEach { discoveredFromQueries.add(it.id) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "deleteUserEntireData owner household discovery warning: ${e.message}")
        }
        try {
            db.collection("households")
                .whereArrayContains("memberUids", userId)
                .get()
                .await()
                .documents
                .forEach { discoveredFromQueries.add(it.id) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "deleteUserEntireData member household discovery warning: ${e.message}")
        }
        val activeHouseholdIdSet = (householdIds + discoveredFromQueries).filter { it.isNotBlank() }.toSet()
        val allHouseholdIds = (householdIds + discoveredFromProfile + discoveredFromQueries).filter { it.isNotBlank() }.distinct()
        for (hId in allHouseholdIds) {
            ensuredHouseholdsCache.remove("$hId:$userId")
            val hRef = db.collection("households").document(hId)
            val hDoc = try {
                hRef.get().await()
            } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
                // If a stale householdId from users/{uid}.householdIds already removed this user, skip it;
                // propagate all other failures or failures on currently active households.
                if (e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED &&
                    !activeHouseholdIdSet.contains(hId)
                ) {
                    continue
                }
                throw e
            }
            if (hDoc.exists()) {
                val ownerId = hDoc.getString("ownerId").orEmpty()
                val members = (hDoc.get("memberUids") as? List<*>)?.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) } ?: emptyList()
                val otherMembers = members.filter { it != userId }
                if (ownerId == userId && otherMembers.isEmpty()) {
                    val hSubs = listOf(
                        "expenses", "incomes", "categories", "members",
                        "savings_goals", "savingsGoals",
                        "recurring_expenses", "recurringExpenses",
                        "activity", "monthly_totals"
                    )
                    for (sub in hSubs) {
                        deleteCollectionInBatches(hRef.collection(sub), throwOnError = true)
                    }
                    hRef.delete().await()
                } else if (ownerId == userId && otherMembers.isNotEmpty()) {
                    // Transfer ownership of shared household to an existing EDITOR (or first remaining member)
                    @Suppress("UNCHECKED_CAST")
                    val existingRoles = (hDoc.get("memberRoles") as? Map<String, Any?>) ?: emptyMap()
                    val nextOwnerUid = otherMembers.firstOrNull { uid ->
                        existingRoles[uid]?.toString()?.equals("EDITOR", ignoreCase = true) == true
                    } ?: otherMembers.first()
                    hRef.update(
                        mapOf(
                            "ownerId" to nextOwnerUid,
                            "memberUids" to FieldValue.arrayRemove(userId),
                            "memberRoles.$nextOwnerUid" to HouseholdRole.CREATOR.key,
                            "memberRoles.$userId" to FieldValue.delete(),
                            "memberEmails.$userId" to FieldValue.delete(),
                            "memberNames.$userId" to FieldValue.delete(),
                            "memberDefaultPayers.$userId" to FieldValue.delete(),
                            "sharedProActive" to false,
                            "sharedProOwnerUid" to "",
                            "updatedAt" to Timestamp.now()
                        )
                    ).await()
                } else if (ownerId != userId && members.contains(userId)) {
                    hRef.update(
                        mapOf(
                            "memberUids" to FieldValue.arrayRemove(userId),
                            "memberRoles.$userId" to FieldValue.delete(),
                            "memberEmails.$userId" to FieldValue.delete(),
                            "memberNames.$userId" to FieldValue.delete(),
                            "memberDefaultPayers.$userId" to FieldValue.delete(),
                            "updatedAt" to Timestamp.now()
                        )
                    ).await()
                }
            }
        }

        // Step 4: Delete public lookup docs (/user_public & /user_directory)
        db.collection("user_public").document(userId).delete().await()
        if (userEmailLower.isNotBlank()) {
            val dirRef = db.collection("user_directory").document(userEmailLower)
            val dirSnap = dirRef.get().await()
            if (dirSnap.exists() && dirSnap.getString("uid") == userId) {
                dirRef.delete().await()
            }
        }

        // Step 5: Delete all personal /users/{userId} subcollections in batches, then /users/{userId}
        val subcollections = listOf(
            "private", "expenses", "incomes", "categories", "members",
            "savings_goals", "savingsGoals",
            "recurring_expenses", "recurringExpenses"
        )
        for (sub in subcollections) {
            deleteCollectionInBatches(
                db.collection("users").document(userId).collection(sub),
                throwOnError = true
            )
        }
        db.collection("users").document(userId).delete().await()
    }
}
