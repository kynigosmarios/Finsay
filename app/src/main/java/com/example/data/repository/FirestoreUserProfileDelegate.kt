package com.example.data.repository

import android.util.Log
import com.example.data.model.FirebaseHouseholdActivity
import com.example.data.model.UserProfile
import com.example.data.model.safeBoolean
import com.example.data.model.safeLong
import com.example.data.model.safeString
import com.example.data.model.toSafeUserProfile
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

internal class FirestoreUserProfileDelegate(
    private val db: FirebaseFirestore,
    private val householdDelegate: FirestoreHouseholdDelegate
) {
    companion object {
        private const val TAG = "FirestoreSyncRepo"
        private const val PRIVATE_SUBCOLLECTION = "private"
        private const val PRIVATE_PROFILE_DOC = "profile"
        private const val USER_DIRECTORY_COLLECTION = "user_directory"
        private const val USER_PUBLIC_COLLECTION = "user_public"
    }

    private val syncedDirectoryUids = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun buildUserPublicMap(
        uid: String,
        displayName: String,
        firstName: String = "",
        lastName: String = "",
        photoUrl: String = "",
        emailVerifiedConfirmed: Boolean = true,
        requiresEmailVerification: Boolean = false
    ): Map<String, Any> = mapOf(
        "uid" to uid,
        "displayName" to displayName.trim().take(120),
        "firstName" to firstName.trim().take(80),
        "lastName" to lastName.trim().take(80),
        "photoUrl" to photoUrl.trim().take(500),
        "emailVerifiedConfirmed" to emailVerifiedConfirmed,
        "requiresEmailVerification" to requiresEmailVerification,
        "updatedAt" to Timestamp.now()
    )

    private fun buildPublicDirectoryMap(
        uid: String,
        email: String,
        displayName: String,
        firstName: String = "",
        lastName: String = "",
        photoUrl: String = "",
        emailVerifiedConfirmed: Boolean = true,
        requiresEmailVerification: Boolean = false
    ): Map<String, Any> = mapOf(
        "uid" to uid,
        "email" to email.trim().take(160),
        "displayName" to displayName.trim().take(120),
        "firstName" to firstName.trim().take(80),
        "lastName" to lastName.trim().take(80),
        "photoUrl" to photoUrl.trim().take(500),
        "emailVerifiedConfirmed" to emailVerifiedConfirmed,
        "requiresEmailVerification" to requiresEmailVerification,
        "updatedAt" to Timestamp.now()
    )

    private suspend fun syncPublicDirectoryDocs(profile: UserProfile) {
        if (profile.uid.isBlank()) return
        val publicPayload = buildUserPublicMap(
            uid = profile.uid,
            displayName = profile.displayName,
            firstName = profile.firstName,
            lastName = profile.lastName,
            photoUrl = profile.photoUrl,
            emailVerifiedConfirmed = profile.emailVerifiedConfirmed,
            requiresEmailVerification = profile.requiresEmailVerification
        )
        var publicSynced = false
        try {
            // Overwrite without merge so legacy email field (SEC-005) is scrubbed on existing docs
            db.collection(USER_PUBLIC_COLLECTION).document(profile.uid)
                .set(publicPayload)
                .await()
            publicSynced = true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "syncPublicDirectoryDocs(user_public) notice: ${e.message}")
        }
        val cleanEmailKey = profile.email.trim().lowercase()
        var directorySynced = cleanEmailKey.isBlank()
        if (cleanEmailKey.isNotBlank()) {
            val authUser = try {
                FirebaseAuth.getInstance().currentUser
            } catch (_: Throwable) {
                null
            }
            val authEmailKey = authUser?.email?.trim()?.lowercase()
            if (authUser == null || !authUser.isEmailVerified || cleanEmailKey != authEmailKey) {
                syncedDirectoryUids.remove(profile.uid)
                return
            }
            val directoryPayload = buildPublicDirectoryMap(
                uid = profile.uid,
                email = profile.email,
                displayName = profile.displayName,
                firstName = profile.firstName,
                lastName = profile.lastName,
                photoUrl = profile.photoUrl,
                emailVerifiedConfirmed = profile.emailVerifiedConfirmed,
                requiresEmailVerification = profile.requiresEmailVerification
            )
            try {
                db.collection(USER_DIRECTORY_COLLECTION).document(cleanEmailKey)
                    .set(directoryPayload)
                    .await()
                directorySynced = true
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(TAG, "syncPublicDirectoryDocs(user_directory) notice: ${e.message}")
            }
        }
        if (publicSynced && directorySynced) {
            syncedDirectoryUids.add(profile.uid)
        } else {
            syncedDirectoryUids.remove(profile.uid)
        }
    }

    private suspend fun ensurePublicDirectorySeededOnce(profile: UserProfile) {
        if (profile.uid.isBlank() || syncedDirectoryUids.contains(profile.uid)) return
        val cleanEmailKey = profile.email.trim().lowercase()
        try {
            val publicSnap = db.collection(USER_PUBLIC_COLLECTION).document(profile.uid).get().await()
            val publicOk = publicSnap.exists() && !publicSnap.contains("email")
            val directoryOk = if (cleanEmailKey.isNotBlank()) {
                val dirSnap = db.collection(USER_DIRECTORY_COLLECTION).document(cleanEmailKey).get().await()
                dirSnap.exists() && dirSnap.getString("uid") == profile.uid
            } else {
                true
            }
            if (publicOk && directoryOk) {
                syncedDirectoryUids.add(profile.uid)
                return
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
        syncPublicDirectoryDocs(profile)
    }

    private data class PrivateProfileDetails(
        val birthDate: String = "",
        val phoneNumber: String = "",
        val occupation: String = "",
        val city: String = "",
        val acceptedLegalVersion: String = "",
        val acceptedLegalAt: Long = 0L
    )

    private fun privateProfileRef(uid: String) =
        db.collection("users").document(uid).collection(PRIVATE_SUBCOLLECTION).document(PRIVATE_PROFILE_DOC)

    private fun buildPrivateDetailsMap(
        birthDate: String,
        phoneNumber: String,
        occupation: String,
        city: String,
        acceptedLegalVersion: String = "",
        acceptedLegalAt: Long = 0L
    ): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "birthDate" to birthDate.trim().take(40),
            "phoneNumber" to phoneNumber.trim().take(40),
            "occupation" to occupation.trim().take(120),
            "city" to city.trim().take(120),
            "updatedAt" to Timestamp.now()
        )
        val cleanLegalVersion = acceptedLegalVersion.trim().take(40)
        if (cleanLegalVersion.isNotBlank()) {
            map["acceptedLegalVersion"] = cleanLegalVersion
            map["acceptedLegalAt"] = acceptedLegalAt.coerceAtLeast(0L)
        }
        return map
    }

    private fun UserProfile.toPublicFirestoreMap(includePremium: Boolean): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "uid" to uid,
            "email" to email,
            "displayName" to displayName,
            "firstName" to firstName,
            "lastName" to lastName,
            "householdId" to householdId,
            "householdIds" to householdIds,
            "photoUrl" to photoUrl,
            "authProvider" to authProvider,
            "appLanguage" to appLanguage,
            "themeMode" to themeMode,
            "appBrandColorArgb" to com.example.util.AppBrandColorPolicy.sanitize(appBrandColorArgb),
            "reminderEnabled" to reminderEnabled,
            "reminderHour" to reminderHour,
            "reminderMinute" to reminderMinute,
            "notificationConsentCompleted" to notificationConsentCompleted,
            "requiresEmailVerification" to requiresEmailVerification,
            "emailVerifiedConfirmed" to emailVerifiedConfirmed,
            "updatedAt" to (updatedAt ?: Timestamp.now())
        )
        if (includePremium) {
            map["isPremium"] = isPremium
        }
        createdAt?.let { map["createdAt"] = it }
        return map
    }

    private suspend fun readPrivateProfileOnce(uid: String): DocumentSnapshot? {
        return try {
            privateProfileRef(uid).get().await()
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        }
    }

    private suspend fun migrateLegacyPrivateFieldsIfPresent(
        uid: String,
        publicDoc: DocumentSnapshot,
        privateDoc: DocumentSnapshot?
    ): PrivateProfileDetails {
        val privBirth = privateDoc?.safeString("birthDate").orEmpty()
        val privPhone = privateDoc?.safeString("phoneNumber").orEmpty()
        val privOcc = privateDoc?.safeString("occupation").orEmpty()
        val privCity = privateDoc?.safeString("city").orEmpty()
        val privLegalVersion = privateDoc?.safeString("acceptedLegalVersion").orEmpty()
        val privLegalAt = privateDoc?.safeLong("acceptedLegalAt") ?: 0L

        val hasLegacyFields = publicDoc.contains("birthDate") ||
            publicDoc.contains("phoneNumber") ||
            publicDoc.contains("occupation") ||
            publicDoc.contains("city") ||
            publicDoc.contains("acceptedLegalVersion") ||
            publicDoc.contains("acceptedLegalAt")

        val mergedBirth = privBirth.ifBlank { publicDoc.safeString("birthDate").orEmpty() }
        val mergedPhone = privPhone.ifBlank { publicDoc.safeString("phoneNumber").orEmpty() }
        val mergedOcc = privOcc.ifBlank { publicDoc.safeString("occupation").orEmpty() }
        val mergedCity = privCity.ifBlank { publicDoc.safeString("city").orEmpty() }
        val mergedLegalVersion = privLegalVersion.ifBlank { publicDoc.safeString("acceptedLegalVersion").orEmpty() }
        val mergedLegalAt = if (privLegalAt > 0L) privLegalAt else (publicDoc.safeLong("acceptedLegalAt") ?: 0L)

        if (hasLegacyFields) {
            try {
                // Persist to owner-only sub-document first so existing user data is never lost
                if (mergedBirth.isNotBlank() ||
                    mergedPhone.isNotBlank() ||
                    mergedOcc.isNotBlank() ||
                    mergedCity.isNotBlank() ||
                    mergedLegalVersion.isNotBlank()
                ) {
                    privateProfileRef(uid).set(
                        buildPrivateDetailsMap(
                            birthDate = mergedBirth,
                            phoneNumber = mergedPhone,
                            occupation = mergedOcc,
                            city = mergedCity,
                            acceptedLegalVersion = mergedLegalVersion,
                            acceptedLegalAt = mergedLegalAt
                        ),
                        SetOptions.merge()
                    ).await()
                }
                // Then scrub legacy sensitive & legal fields from the root /users/{uid} document
                db.collection("users").document(uid).update(
                    mapOf(
                        "birthDate" to FieldValue.delete(),
                        "phoneNumber" to FieldValue.delete(),
                        "occupation" to FieldValue.delete(),
                        "city" to FieldValue.delete(),
                        "acceptedLegalVersion" to FieldValue.delete(),
                        "acceptedLegalAt" to FieldValue.delete()
                    )
                ).await()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(TAG, "Legacy private profile migration notice: ${e.message}")
            }
        }

        return PrivateProfileDetails(
            birthDate = mergedBirth,
            phoneNumber = mergedPhone,
            occupation = mergedOcc,
            city = mergedCity,
            acceptedLegalVersion = mergedLegalVersion,
            acceptedLegalAt = mergedLegalAt
        )
    }

    suspend fun getOrCreateUserProfile(
        uid: String,
        email: String,
        displayName: String,
        firstName: String = "",
        lastName: String = "",
        birthDate: String = "",
        phoneNumber: String = "",
        occupation: String = "",
        city: String = "",
        authProvider: String = "",
        excludedHouseholdIds: Set<String> = emptySet(),
        appLanguage: String = "EN"
    ): UserProfile {
        val requestedLang = appLanguage.ifBlank { "EN" }
        val userRef = db.collection("users").document(uid)
        val snapshot = userRef.get().await()
        val privateSnap = readPrivateProfileOnce(uid)

        val discoveredHids = householdDelegate.discoverUserHouseholds(uid, email, excludedHouseholdIds)

        return if (snapshot.exists()) {
            val existing = try {
                snapshot.toSafeUserProfile()
            } catch (_: Throwable) {
                null
            } ?: UserProfile(uid = uid, email = email, displayName = displayName)

            val migratedPrivate = migrateLegacyPrivateFieldsIfPresent(uid, snapshot, privateSnap)

            val existingLangCode = existing.appLanguage.ifBlank { requestedLang }
            val existingLang = com.example.util.Localization.Language.fromCode(existingLangCode)
            val defaultHouseholdName = com.example.util.Localization.myExodologio(existingLang)
            val defaultDisplayName = com.example.util.Localization.finsayUser(existingLang)
            val profileDisplayName = if (existing.displayName.isNotBlank()) existing.displayName else displayName.ifBlank { defaultDisplayName }
            val derivedFirst = if (existing.firstName.isNotBlank()) {
                existing.firstName
            } else if (firstName.isNotBlank()) {
                firstName
            } else {
                profileDisplayName.split(" ").firstOrNull() ?: ""
            }

            val derivedLast = if (existing.lastName.isNotBlank()) {
                existing.lastName
            } else if (lastName.isNotBlank()) {
                lastName
            } else {
                val parts = profileDisplayName.split(" ")
                if (parts.size > 1) parts.drop(1).joinToString(" ") else ""
            }

            val effectiveAuthProvider = if (authProvider.isNotBlank()) {
                authProvider
            } else if (existing.authProvider.isNotBlank()) {
                existing.authProvider
            } else "password"

            val rawHids = (existing.householdIds + listOf(existing.householdId) + discoveredHids)
                .filter { it.isNotBlank() && !excludedHouseholdIds.contains(it) }
                .distinct()
            val allHids = rawHids
            val cleanExistingHid = existing.householdId

            val bestActiveHid = if (allHids.size <= 1) {
                cleanExistingHid.ifBlank { allHids.firstOrNull().orEmpty() }
            } else if (cleanExistingHid.isNotBlank()) {
                val currentHasExp = try {
                    !db.collection("households").document(cleanExistingHid).collection("expenses").limit(1).get().await().isEmpty
                } catch (_: Exception) { false }
                if (currentHasExp) {
                    cleanExistingHid
                } else {
                    householdDelegate.findHouseholdWithExpenses(allHids) ?: cleanExistingHid
                }
            } else {
                householdDelegate.findHouseholdWithExpenses(allHids) ?: allHids.firstOrNull() ?: ""
            }

            val finalHouseholdId = if (bestActiveHid.isNotBlank()) {
                bestActiveHid
            } else if (allHids.isNotEmpty()) {
                allHids.first()
            } else {
                val newHousehold = householdDelegate.createHousehold(uid, defaultHouseholdName)
                newHousehold.id
            }

            val finalHouseholdIds = (allHids + finalHouseholdId).filter { it.isNotBlank() }.distinct()

            val finalBirth = migratedPrivate.birthDate.ifBlank { birthDate.trim() }
            val finalPhone = migratedPrivate.phoneNumber.ifBlank { phoneNumber.trim() }
            val finalOcc = migratedPrivate.occupation.ifBlank { occupation.trim() }
            val finalCity = migratedPrivate.city.ifBlank { city.trim() }

            val mergedEmail = (if (email.isNotBlank()) email else existing.email).trim()
            val merged = existing.copy(
                email = mergedEmail,
                displayName = profileDisplayName,
                firstName = derivedFirst,
                lastName = derivedLast,
                birthDate = finalBirth,
                phoneNumber = finalPhone,
                occupation = finalOcc,
                city = finalCity,
                householdId = finalHouseholdId,
                householdIds = finalHouseholdIds,
                authProvider = effectiveAuthProvider,
                requiresEmailVerification = existing.requiresEmailVerification,
                emailVerifiedConfirmed = existing.emailVerifiedConfirmed,
                acceptedLegalVersion = migratedPrivate.acceptedLegalVersion,
                acceptedLegalAt = migratedPrivate.acceptedLegalAt
            )

            // Dirty-check before writing to /users/{uid} to avoid redundant cold-start writes
            val publicChanged = mergedEmail != existing.email.trim() ||
                profileDisplayName != existing.displayName ||
                derivedFirst != existing.firstName ||
                derivedLast != existing.lastName ||
                finalHouseholdId != existing.householdId ||
                finalHouseholdIds != existing.householdIds ||
                effectiveAuthProvider != existing.authProvider

            if (publicChanged) {
                userRef.set(merged.toPublicFirestoreMap(includePremium = false), SetOptions.merge()).await()
                syncPublicDirectoryDocs(merged)
            } else {
                ensurePublicDirectorySeededOnce(merged)
            }

            // Persist sensitive personal fields strictly to owner-only /users/{uid}/private/profile only when changed
            val hasPrivateValues = finalBirth.isNotBlank() || finalPhone.isNotBlank() || finalOcc.isNotBlank() || finalCity.isNotBlank()
            val privateChanged = hasPrivateValues && (
                privateSnap == null || !privateSnap.exists() ||
                    finalBirth != privateSnap.safeString("birthDate").orEmpty() ||
                    finalPhone != privateSnap.safeString("phoneNumber").orEmpty() ||
                    finalOcc != privateSnap.safeString("occupation").orEmpty() ||
                    finalCity != privateSnap.safeString("city").orEmpty()
                )
            if (privateChanged) {
                try {
                    privateProfileRef(uid).set(
                        buildPrivateDetailsMap(finalBirth, finalPhone, finalOcc, finalCity),
                        SetOptions.merge()
                    ).await()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Log.w(TAG, "Private profile sync notice: ${e.message}")
                }
            }
            merged
        } else {
            val reqLang = com.example.util.Localization.Language.fromCode(requestedLang)
            val defaultHouseholdName = com.example.util.Localization.myExodologio(reqLang)
            val defaultDisplayName = com.example.util.Localization.finsayUser(reqLang)
            val allDiscovered = discoveredHids.filter { it.isNotBlank() }.distinct()
            val (initialHouseholdId, initialHouseholdIds) = if (allDiscovered.isNotEmpty()) {
                val withExp = householdDelegate.findHouseholdWithExpenses(allDiscovered) ?: allDiscovered.first()
                Pair(withExp, allDiscovered)
            } else {
                val newHousehold = householdDelegate.createHousehold(uid, defaultHouseholdName)
                Pair(newHousehold.id, listOf(newHousehold.id))
            }

            val profileDisplayName = displayName.ifBlank {
                if (firstName.isNotBlank() || lastName.isNotBlank()) "$firstName $lastName".trim() else defaultDisplayName
            }
            val derivedFirst = if (firstName.isNotBlank()) firstName else profileDisplayName.split(" ").firstOrNull().orEmpty()
            val derivedLast = if (lastName.isNotBlank()) lastName else {
                val parts = profileDisplayName.split(" ")
                if (parts.size > 1) parts.drop(1).joinToString(" ") else ""
            }

            val privBirth = privateSnap?.safeString("birthDate").orEmpty().ifBlank { birthDate.trim() }
            val privPhone = privateSnap?.safeString("phoneNumber").orEmpty().ifBlank { phoneNumber.trim() }
            val privOcc = privateSnap?.safeString("occupation").orEmpty().ifBlank { occupation.trim() }
            val privCity = privateSnap?.safeString("city").orEmpty().ifBlank { city.trim() }
            val privLegalVersion = privateSnap?.safeString("acceptedLegalVersion").orEmpty()
            val privLegalAt = privateSnap?.safeLong("acceptedLegalAt") ?: 0L

            val newProfile = UserProfile(
                uid = uid,
                email = email,
                displayName = profileDisplayName,
                firstName = derivedFirst,
                lastName = derivedLast,
                birthDate = privBirth,
                phoneNumber = privPhone,
                occupation = privOcc,
                city = privCity,
                householdId = initialHouseholdId,
                householdIds = initialHouseholdIds,
                isPremium = false,
                authProvider = authProvider.ifBlank { "password" },
                appLanguage = requestedLang,
                acceptedLegalVersion = privLegalVersion,
                acceptedLegalAt = privLegalAt,
                createdAt = Timestamp.now()
            )
            // Write ONLY non-sensitive public fields to /users/{uid}
            userRef.set(newProfile.toPublicFirestoreMap(includePremium = true), SetOptions.merge()).await()
            syncPublicDirectoryDocs(newProfile)

            // Persist sensitive personal fields strictly to owner-only /users/{uid}/private/profile
            if (privBirth.isNotBlank() || privPhone.isNotBlank() || privOcc.isNotBlank() || privCity.isNotBlank()) {
                try {
                    privateProfileRef(uid).set(
                        buildPrivateDetailsMap(privBirth, privPhone, privOcc, privCity),
                        SetOptions.merge()
                    ).await()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Log.w(TAG, "New private profile save notice: ${e.message}")
                }
            }
            newProfile
        }
    }

    suspend fun getUserProfileOnce(uid: String): UserProfile? {
        if (uid.isBlank()) return null
        return try {
            val snapshot = db.collection("users").document(uid).get().await()
            if (!snapshot.exists()) return null
            val base = snapshot.toSafeUserProfile()
            val priv = readPrivateProfileOnce(uid)
            if (priv != null && priv.exists()) {
                base.copy(
                    birthDate = priv.safeString("birthDate").orEmpty().ifBlank { base.birthDate },
                    phoneNumber = priv.safeString("phoneNumber").orEmpty().ifBlank { base.phoneNumber },
                    occupation = priv.safeString("occupation").orEmpty().ifBlank { base.occupation },
                    city = priv.safeString("city").orEmpty().ifBlank { base.city },
                    acceptedLegalVersion = priv.safeString("acceptedLegalVersion").orEmpty(),
                    acceptedLegalAt = priv.safeLong("acceptedLegalAt") ?: 0L
                )
            } else {
                base
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Log.w(TAG, "getUserProfileOnce error: ${t.message}")
            null
        }
    }

    suspend fun savePendingUserProfile(profile: UserProfile) {
        if (profile.uid.isBlank()) return
        // Never write sensitive personal fields (birthDate, phoneNumber, occupation, city, legal consent) to root /users/{uid}
        db.collection("users").document(profile.uid)
            .set(profile.toPublicFirestoreMap(includePremium = false), SetOptions.merge())
            .await()
        syncPublicDirectoryDocs(profile)

        if (profile.birthDate.isNotBlank() ||
            profile.phoneNumber.isNotBlank() ||
            profile.occupation.isNotBlank() ||
            profile.city.isNotBlank() ||
            profile.acceptedLegalVersion.isNotBlank()
        ) {
            privateProfileRef(profile.uid).set(
                buildPrivateDetailsMap(
                    birthDate = profile.birthDate,
                    phoneNumber = profile.phoneNumber,
                    occupation = profile.occupation,
                    city = profile.city,
                    acceptedLegalVersion = profile.acceptedLegalVersion,
                    acceptedLegalAt = profile.acceptedLegalAt
                ),
                SetOptions.merge()
            ).await()
        }
    }

    suspend fun recordLegalAcceptance(uid: String, version: String, acceptedAt: Long) {
        if (uid.isBlank() || version.isBlank()) return
        privateProfileRef(uid).set(
            mapOf(
                "acceptedLegalVersion" to version.trim().take(40),
                "acceptedLegalAt" to acceptedAt.coerceAtLeast(0L),
                "updatedAt" to Timestamp.now()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun markEmailVerifiedConfirmed(uid: String) {
        if (uid.isBlank()) return
        val now = Timestamp.now()
        db.collection("users").document(uid).set(
            mapOf(
                "emailVerifiedConfirmed" to true,
                "updatedAt" to now
            ),
            SetOptions.merge()
        ).await()
        try {
            val snap = db.collection("users").document(uid).get().await()
            if (snap.exists()) {
                val p = snap.toSafeUserProfile().copy(uid = uid, emailVerifiedConfirmed = true)
                syncPublicDirectoryDocs(p)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }

    suspend fun updateUserAuthProvider(uid: String, provider: String) {
        if (uid.isBlank()) return
        db.collection("users").document(uid).set(mapOf("authProvider" to provider), SetOptions.merge()).await()
    }

    suspend fun updateUserProfileName(uid: String, newDisplayName: String) {
        if (uid.isBlank() || newDisplayName.isBlank()) return
        val cleanName = newDisplayName.trim()
        db.collection("users").document(uid).set(
            mapOf("displayName" to cleanName),
            SetOptions.merge()
        ).await()
        try {
            val snap = db.collection("users").document(uid).get().await()
            if (snap.exists()) {
                syncPublicDirectoryDocs(snap.toSafeUserProfile().copy(uid = uid, displayName = cleanName))
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }

    suspend fun updateUserProfilePhoto(uid: String, photoUrl: String) {
        if (uid.isBlank()) return
        db.collection("users").document(uid).set(
            mapOf("photoUrl" to photoUrl),
            SetOptions.merge()
        ).await()
        try {
            val snap = db.collection("users").document(uid).get().await()
            if (snap.exists()) {
                syncPublicDirectoryDocs(snap.toSafeUserProfile().copy(uid = uid, photoUrl = photoUrl))
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
    }

    suspend fun updateUserProfilePreferences(
        uid: String,
        appLanguage: String? = null,
        themeMode: String? = null,
        appBrandColorArgb: Long? = null,
        reminderEnabled: Boolean? = null,
        reminderHour: Int? = null,
        reminderMinute: Int? = null,
        notificationConsentCompleted: Boolean? = null
    ) {
        if (uid.isBlank()) return
        val updates = mutableMapOf<String, Any>()
        if (appLanguage != null) updates["appLanguage"] = appLanguage
        if (themeMode != null) updates["themeMode"] = themeMode
        if (appBrandColorArgb != null) {
            updates["appBrandColorArgb"] = com.example.util.AppBrandColorPolicy.sanitize(appBrandColorArgb)
        }
        if (reminderEnabled != null) updates["reminderEnabled"] = reminderEnabled
        if (reminderHour != null) updates["reminderHour"] = reminderHour
        if (reminderMinute != null) updates["reminderMinute"] = reminderMinute
        if (notificationConsentCompleted != null) updates["notificationConsentCompleted"] = notificationConsentCompleted
        updates["updatedAt"] = Timestamp.now()
        try {
            db.collection("users").document(uid).set(updates, SetOptions.merge()).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Error updating profile preferences: ${e.message}")
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        if (userId.isBlank()) return flowOf(null)
        val publicFlow = db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                try {
                    if (snapshot.exists()) {
                        val p = snapshot.toSafeUserProfile()
                        if (p.uid.isBlank()) p.uid = snapshot.id
                        p
                    } else null
                } catch (t: Throwable) {
                    Log.w(TAG, "observeUserProfile map warning: ${t.message}")
                    null
                }
            }
            .catch { t ->
                Log.w(TAG, "observeUserProfile flow error: ${t.message}")
                emit(null)
            }

        val privateFlow = privateProfileRef(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    PrivateProfileDetails(
                        birthDate = snapshot.safeString("birthDate").orEmpty(),
                        phoneNumber = snapshot.safeString("phoneNumber").orEmpty(),
                        occupation = snapshot.safeString("occupation").orEmpty(),
                        city = snapshot.safeString("city").orEmpty(),
                        acceptedLegalVersion = snapshot.safeString("acceptedLegalVersion").orEmpty(),
                        acceptedLegalAt = snapshot.safeLong("acceptedLegalAt") ?: 0L
                    )
                } else {
                    PrivateProfileDetails()
                }
            }
            .catch { t ->
                Log.w(TAG, "observeUserProfile private flow error: ${t.message}")
                emit(PrivateProfileDetails())
            }

        return combine(publicFlow, privateFlow) { pub, priv ->
            pub?.copy(
                birthDate = priv.birthDate.ifBlank { pub.birthDate },
                phoneNumber = priv.phoneNumber.ifBlank { pub.phoneNumber },
                occupation = priv.occupation.ifBlank { pub.occupation },
                city = priv.city.ifBlank { pub.city },
                acceptedLegalVersion = priv.acceptedLegalVersion,
                acceptedLegalAt = priv.acceptedLegalAt
            )
        }
    }

    suspend fun updateUserFullProfile(
        uid: String,
        firstName: String,
        lastName: String,
        birthDate: String,
        phoneNumber: String,
        occupation: String,
        city: String
    ): Result<UserProfile> {
        if (uid.isBlank()) return Result.failure(Exception("Μη έγκυρο αναγνωριστικό χρήστη"))
        val fullName = "$firstName $lastName".trim().ifBlank { "Χρήστης Finsay" }
        val cleanFirst = firstName.trim()
        val cleanLast = lastName.trim()
        val cleanBirth = birthDate.trim().take(40)
        val cleanPhone = phoneNumber.trim().take(40)
        val cleanOcc = occupation.trim().take(120)
        val cleanCity = city.trim().take(120)

        val userRef = db.collection("users").document(uid)
        val existingPrivate = readPrivateProfileOnce(uid)
        val existingRoot = try { userRef.get().await() } catch (_: Exception) { null }
        val preservedLegalVersion = existingPrivate?.safeString("acceptedLegalVersion").orEmpty()
            .ifBlank { existingRoot?.safeString("acceptedLegalVersion").orEmpty() }
        val preservedLegalAt = (existingPrivate?.safeLong("acceptedLegalAt") ?: 0L).let { privAt ->
            if (privAt > 0L) privAt else (existingRoot?.safeLong("acceptedLegalAt") ?: 0L)
        }

        // 1. Write sensitive personal details strictly to owner-only /users/{uid}/private/profile
        privateProfileRef(uid).set(
            buildPrivateDetailsMap(
                birthDate = cleanBirth,
                phoneNumber = cleanPhone,
                occupation = cleanOcc,
                city = cleanCity,
                acceptedLegalVersion = preservedLegalVersion,
                acceptedLegalAt = preservedLegalAt
            ),
            SetOptions.merge()
        ).await()

        // 2. Write only display identity fields to root /users/{uid} and atomically scrub legacy PII/legal keys
        val publicUpdates = mapOf(
            "displayName" to fullName,
            "firstName" to cleanFirst,
            "lastName" to cleanLast,
            "updatedAt" to Timestamp.now(),
            "birthDate" to FieldValue.delete(),
            "phoneNumber" to FieldValue.delete(),
            "occupation" to FieldValue.delete(),
            "city" to FieldValue.delete(),
            "acceptedLegalVersion" to FieldValue.delete(),
            "acceptedLegalAt" to FieldValue.delete()
        )
        userRef.set(publicUpdates, SetOptions.merge()).await()

        val doc = userRef.get().await()
        val updatedFromDoc = try { doc.toSafeUserProfile() } catch (_: Exception) { null }
        val finalProfile = (updatedFromDoc ?: UserProfile(uid = uid)).copy(
            uid = uid,
            displayName = if (updatedFromDoc?.displayName.isNullOrBlank()) fullName else updatedFromDoc!!.displayName,
            firstName = if (updatedFromDoc?.firstName.isNullOrBlank()) cleanFirst else updatedFromDoc!!.firstName,
            lastName = if (updatedFromDoc?.lastName.isNullOrBlank()) cleanLast else updatedFromDoc!!.lastName,
            birthDate = cleanBirth,
            phoneNumber = cleanPhone,
            occupation = cleanOcc,
            city = cleanCity
        )
        syncPublicDirectoryDocs(finalProfile)
        return Result.success(finalProfile)
    }

    suspend fun findUserByEmail(email: String): UserProfile? {
        val clean = email.trim()
        if (clean.isBlank()) return null
        val lower = clean.lowercase()

        try {
            val dirDoc = db.collection(USER_DIRECTORY_COLLECTION).document(lower).get().await()
            if (dirDoc.exists()) {
                val resolvedUid = dirDoc.safeString("uid").orEmpty().trim()
                if (resolvedUid.isNotBlank()) {
                    val profile = try { dirDoc.toSafeUserProfile() } catch (_: Throwable) { null }
                        ?: UserProfile(uid = resolvedUid, email = lower)
                    return profile.copy(
                        uid = resolvedUid,
                        email = profile.email.ifBlank { dirDoc.safeString("email") ?: lower }
                    )
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }

        return null
    }

    private fun isUserDocumentVerified(doc: DocumentSnapshot): Boolean {
        val confirmed = doc.safeBoolean("emailVerifiedConfirmed")
        val requiresVerif = doc.safeBoolean("requiresEmailVerification") == true
        return confirmed == true || (confirmed == null && !requiresVerif)
    }

    suspend fun findVerifiedUserByEmail(
        email: String,
        currentUserUid: String = "",
        currentUserEmail: String = ""
    ): FirestoreSyncRepository.VerifiedUserLookupResult {
        val clean = email.trim()
        if (clean.isBlank()) return FirestoreSyncRepository.VerifiedUserLookupResult.NotFound
        val lower = clean.lowercase()
        if (currentUserEmail.isNotBlank() && clean.equals(currentUserEmail.trim(), ignoreCase = true)) {
            return FirestoreSyncRepository.VerifiedUserLookupResult.SelfEmail
        }

        val matchedDoc: DocumentSnapshot? = try {
            val doc = db.collection(USER_DIRECTORY_COLLECTION).document(lower).get().await()
            if (doc.exists()) doc else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }

        if (matchedDoc != null) {
            val resolvedUid = matchedDoc.safeString("uid").orEmpty().trim()
            val profile = try {
                matchedDoc.toSafeUserProfile().let { p ->
                    val resolvedEmail = p.email.ifBlank {
                        matchedDoc.safeString("email")?.trim()
                            ?: matchedDoc.safeString("userEmail")?.trim()
                            ?: matchedDoc.safeString("contactEmail")?.trim()
                            ?: clean
                    }
                    p.copy(uid = resolvedUid.ifBlank { p.uid }, email = resolvedEmail)
                }
            } catch (_: Throwable) {
                if (resolvedUid.isNotBlank()) UserProfile(uid = resolvedUid, email = clean) else null
            }
            if (profile != null && profile.uid.isNotBlank()) {
                if (currentUserUid.isNotBlank() && profile.uid == currentUserUid) {
                    return FirestoreSyncRepository.VerifiedUserLookupResult.SelfEmail
                }
                return if (isUserDocumentVerified(matchedDoc)) {
                    FirestoreSyncRepository.VerifiedUserLookupResult.Found(profile)
                } else {
                    FirestoreSyncRepository.VerifiedUserLookupResult.NotVerified
                }
            }
        }

        return FirestoreSyncRepository.VerifiedUserLookupResult.NotFound
    }

    suspend fun updateUserProfileHouseholdIds(uid: String, householdIds: List<String>) {
        if (uid.isBlank()) return
        try {
            db.collection("users").document(uid).set(
                mapOf(
                    "householdIds" to householdIds.filter { it.isNotBlank() }.distinct(),
                    "updatedAt" to Timestamp.now()
                ),
                SetOptions.merge()
            ).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "updateUserProfileHouseholdIds notice: ${e.message}")
        }
    }

    suspend fun resolveUserProfilesByUids(uids: List<String>): Map<String, UserProfile> {
        val cleanUids = uids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanUids.isEmpty()) return emptyMap()
        return coroutineScope {
            cleanUids.map { uid ->
                async {
                    try {
                        val doc = db.collection(USER_PUBLIC_COLLECTION).document(uid).get().await()
                        if (doc.exists()) {
                            val profile = doc.toSafeUserProfile()
                            val email = profile.email.trim().ifBlank {
                                doc.safeString("email")?.trim()
                                    ?: doc.safeString("userEmail")?.trim()
                                    ?: doc.safeString("contactEmail")?.trim()
                                    ?: ""
                            }
                            val name = profile.displayName.trim().ifBlank {
                                "${profile.firstName} ${profile.lastName}".trim()
                            }.ifBlank { email }
                            uid to profile.copy(uid = uid, email = email, displayName = name)
                        } else {
                            null
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        Log.w(TAG, "resolveUserProfilesByUids($uid) error: ${t.message}")
                        null
                    }
                }
            }.awaitAll().filterNotNull().toMap()
        }
    }
}
