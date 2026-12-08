package com.example.util

import com.example.data.model.Household

data class ProEntitlementState(
    val hasPersonalPro: Boolean,
    val hasSharedHouseholdPro: Boolean,
    val isEffectivePro: Boolean,
    val canCreateAdditionalHouseholds: Boolean,
    val sharedProHouseholdId: String?
)

data class SharedProSwitchPlan(
    val isValid: Boolean,
    val targetHouseholdId: String?,
    val householdIdsToDisable: List<String>,
    val hasChanges: Boolean = true
)

object ProEntitlementHelper {

    const val LOCAL_GUEST_UID = "local_guest"

    fun isSharedProActiveOnHousehold(household: Household?): Boolean {
        if (household == null) return false
        return household.sharedProActive &&
            household.ownerId.isNotBlank() &&
            household.sharedProOwnerUid == household.ownerId
    }

    fun isUserMemberOfHousehold(uid: String?, household: Household?): Boolean {
        if (uid.isNullOrBlank() || household == null) return false
        return household.ownerId == uid || household.memberUids.contains(uid)
    }

    /**
     * Evaluates effective Pro access for the active session:
     * - Personal Pro (Google Play active subscription / lifetime `finsay_pro_lifetime` / user profile `isPremium`)
     *   unlocks everything everywhere, including unlimited personal households and selecting 1 Pro household.
     * - Shared Household Pro unlocks Pro features ONLY while the user is actively viewing a shared household
     *   whose owner designated it as their single Pro household, and NEVER grants unlimited personal households.
     */
    fun evaluateEntitlement(
        currentUid: String?,
        hasPersonalPro: Boolean,
        currentHousehold: Household?
    ): ProEntitlementState {
        val isGuest = currentUid.isNullOrBlank() || currentUid == LOCAL_GUEST_UID
        val sharedHouseholdPro = !isGuest &&
            isUserMemberOfHousehold(currentUid, currentHousehold) &&
            isSharedProActiveOnHousehold(currentHousehold)
        val effectivePro = hasPersonalPro || sharedHouseholdPro
        return ProEntitlementState(
            hasPersonalPro = hasPersonalPro,
            hasSharedHouseholdPro = sharedHouseholdPro,
            isEffectivePro = effectivePro,
            canCreateAdditionalHouseholds = hasPersonalPro,
            sharedProHouseholdId = if (sharedHouseholdPro) currentHousehold?.id else null
        )
    }

    /**
     * Computes an atomic switch plan ensuring an owner has at most ONE household with shared Pro enabled.
     * Passing `targetHouseholdId = null` disables shared Pro on all owned households.
     * Sets `hasChanges = false` when the requested state already matches Firestore, preventing redundant writes.
     */
    fun computeSharedProSwitchPlan(
        ownerUid: String,
        hasPersonalPro: Boolean,
        ownedHouseholds: List<Household>,
        targetHouseholdId: String?,
        currentProfileSharedProHouseholdId: String? = null
    ): SharedProSwitchPlan {
        if (ownerUid.isBlank()) {
            return SharedProSwitchPlan(
                isValid = false,
                targetHouseholdId = null,
                householdIdsToDisable = emptyList(),
                hasChanges = false
            )
        }
        val cleanTarget = targetHouseholdId?.trim()?.takeIf { it.isNotBlank() }
        val creatorOwned = ownedHouseholds.filter { it.ownerId == ownerUid && it.id.isNotBlank() }

        val targetHousehold = if (cleanTarget != null) {
            if (!hasPersonalPro) {
                return SharedProSwitchPlan(
                    isValid = false,
                    targetHouseholdId = null,
                    householdIdsToDisable = emptyList(),
                    hasChanges = false
                )
            }
            val found = creatorOwned.find { it.id == cleanTarget }
            if (found == null) {
                return SharedProSwitchPlan(
                    isValid = false,
                    targetHouseholdId = null,
                    householdIdsToDisable = emptyList(),
                    hasChanges = false
                )
            }
            found
        } else {
            null
        }

        val toDisable = creatorOwned
            .filter { it.id != cleanTarget && (it.sharedProActive || it.sharedProOwnerUid.isNotBlank()) }
            .map { it.id }
            .distinct()

        val profileClean = currentProfileSharedProHouseholdId?.trim()
        val profileNeedsUpdate = profileClean != null && profileClean != cleanTarget.orEmpty()
        val targetNeedsEnable = targetHousehold != null &&
            (!targetHousehold.sharedProActive || targetHousehold.sharedProOwnerUid != ownerUid)
        val hasChanges = targetNeedsEnable || toDisable.isNotEmpty() || profileNeedsUpdate

        return SharedProSwitchPlan(
            isValid = true,
            targetHouseholdId = cleanTarget,
            householdIdsToDisable = toDisable,
            hasChanges = hasChanges
        )
    }
}
