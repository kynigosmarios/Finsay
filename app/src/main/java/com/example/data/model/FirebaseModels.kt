package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName

@Keep
enum class HouseholdRole(val key: String) {
    CREATOR("CREATOR"),
    EDITOR("EDITOR"),
    REGISTAR("REGISTAR");

    val canManageMembersAndCategories: Boolean
        get() = this == CREATOR || this == EDITOR

    val canManageSharingAndHousehold: Boolean
        get() = this == CREATOR

    companion object {
        fun fromRaw(raw: String?, isCreator: Boolean = false): HouseholdRole {
            if (isCreator) return CREATOR
            return when (raw?.trim()?.uppercase()) {
                "CREATOR", "OWNER" -> CREATOR
                "EDITOR" -> EDITOR
                "REGISTAR", "REGISTRAR", "CONTRIBUTOR", "VIEWER" -> REGISTAR
                else -> REGISTAR
            }
        }
    }
}

@Keep
data class SharedHouseholdUser(
    val uid: String,
    val email: String,
    val displayName: String,
    val role: HouseholdRole
)

@Keep
data class ConnectedHouseholdUser(
    val uid: String,
    val email: String,
    val displayName: String,
    val role: HouseholdRole,
    val isCreator: Boolean = false
)

@Keep
enum class SyncStatusState {
    SYNCING,
    SYNCED,
    OFFLINE
}

@Keep
@IgnoreExtraProperties
data class Household(
    var id: String = "",
    var name: String = "My Household Book",
    var ownerId: String = "",
    var inviteCode: String = "",
    var memberUids: List<String> = emptyList(),
    var invitedEmails: List<String> = emptyList(),
    var memberRoles: Map<String, String> = emptyMap(), // uid or email -> "CREATOR", "EDITOR", or "REGISTAR"
    var memberEmails: Map<String, String> = emptyMap(), // uid -> email
    var memberNames: Map<String, String> = emptyMap(), // uid -> displayName
    var memberDefaultPayers: Map<String, String> = emptyMap(), // uid -> CSV of default payer FamilyMember IDs
    var pendingInviteRole: String = "REGISTAR",
    var currencyCode: String = "EUR",
    var isPremium: Boolean = false,
    var sharedProActive: Boolean = false,
    var sharedProOwnerUid: String = "",
    var expenseSplitDefault: Map<String, Double> = emptyMap(), // FamilyMember.id -> percentage (0..100)
    var expenseSplitByMonth: Map<String, Map<String, Double>> = emptyMap(), // "yyyy-MM" -> (FamilyMember.id -> pct)
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirebaseExpense(
    var id: String = "",
    var householdId: String = "",
    var title: String = "",
    var amount: Double = 0.0,
    var categoryId: Long = 1L,
    var categoryName: String = "",
    var timestamp: Long = 0L,
    var splitType: String = "ALL",
    var memberIdsCsv: String = "",
    var memberNamesDisplay: String = "",
    var note: String = "",
    var payerMemberId: Long = 0L,
    var payerMemberName: String = "",
    var payerMemberIdsCsv: String = "",
    var payerAmountsCsv: String = "",
    var createdByUid: String = "",
    var createdByName: String = "",
    var isDeleted: Boolean = false,
    var createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    var uid: String = "",
    var email: String = "",
    var displayName: String = "",
    var firstName: String = "",
    var lastName: String = "",
    var birthDate: String = "",
    var phoneNumber: String = "",
    var occupation: String = "",
    var city: String = "",
    var householdId: String = "",
    var householdIds: List<String> = emptyList(),
    var isPremium: Boolean = false,
    var sharedProHouseholdId: String = "",
    var photoUrl: String = "",
    var authProvider: String = "password", // "password" or "google"
    var appLanguage: String = "EN",
    var themeMode: String = "SYSTEM",
    var appBrandColorArgb: Long = 0L,
    var reminderEnabled: Boolean = false,
    var reminderHour: Int = 21,
    var reminderMinute: Int = 30,
    var notificationConsentCompleted: Boolean = false,
    var requiresEmailVerification: Boolean = false,
    var emailVerifiedConfirmed: Boolean = true,
    var acceptedLegalVersion: String = "",
    var acceptedLegalAt: Long = 0L,
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirebaseIncome(
    var id: String = "",
    var householdId: String = "",
    var title: String = "",
    var amount: Double = 0.0,
    var memberId: Long = 0L,
    var memberName: String = "",
    var category: String = "Μισθός",
    var timestamp: Long = 0L,
    var note: String = "",
    var linkedExpenseCategoryId: String = "",
    var linkedExpenseCategoryName: String = "",
    var createdByUid: String = "",
    var createdByName: String = "",
    var isDeleted: Boolean = false,
    var createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirebaseMember(
    var id: String = "",
    var householdId: String = "",
    var userId: String = "",
    var name: String = "",
    var role: String = "Γονέας",
    var avatarColorHex: Long = 0xFF059669,
    var voiceKeywords: String = "",
    @get:PropertyName("default")
    @set:PropertyName("default")
    var isDefault: Boolean = false,
    var sortOrder: Int = 0,
    var isDeleted: Boolean = false,
    var linkedUserUid: String = "",
    var createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirebaseCategory(
    var id: String = "",
    var householdId: String = "",
    var userId: String = "",
    var name: String = "",
    var iconKey: String = "cart",
    var monthlyBudget: Double = 0.0,
    var colorHex: Long = 0xFF059669,
    var voiceKeywords: String = "",
    var sortOrder: Int = 0,
    var fontColorHex: Long = 0L,
    var isDeleted: Boolean = false,
    var categoryType: String = "EXPENSE",
    var createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirebaseSavingsGoal(
    var id: String = "",
    var householdId: String = "",
    var userId: String = "",
    var title: String = "",
    var targetAmount: Double = 0.0,
    var currentAmount: Double = 0.0,
    var deadlineDate: String = "",
    var iconKey: String = "vacation",
    var colorHex: Long = 0xFF059669,
    var note: String = "",
    var isDeleted: Boolean = false,
    var createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirebaseRecurringExpense(
    var id: String = "",
    var householdId: String = "",
    var userId: String = "",
    var title: String = "",
    var amount: Double = 0.0,
    var categoryId: Long = 0L,
    var categoryName: String = "",
    var frequency: String = "MONTHLY",
    var dayOfMonth: Int = 1,
    var reminderHour: Int = 9,
    var reminderMinute: Int = 0,
    var splitType: String = "ALL_FAMILY",
    var memberIdsCsv: String = "",
    var memberNamesDisplay: String = "Κοινό Οικογένειας",
    var note: String = "",
    var isActive: Boolean = true,
    var lastGeneratedMonth: String = "",
    var payerMemberId: Long = 0L,
    var payerMemberName: String = "",
    var payerMemberIdsCsv: String = "",
    var payerAmountsCsv: String = "",
    var anchorMonth: Int = 0,
    var isDeleted: Boolean = false,
    var createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirebaseHouseholdActivity(
    var id: String = "",
    var householdId: String = "",
    var actorUid: String = "",
    var actorName: String = "",
    var actionType: String = "",
    var targetType: String = "",
    var summaryEl: String = "",
    var summaryEn: String = "",
    var amount: Double = 0.0,
    var createdAt: Long = 0L
)
