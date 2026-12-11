package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.model.FirebaseCategory
import com.example.data.model.FirebaseMember
import com.example.data.model.UserProfile
import com.example.reminder.BillReminderManager
import com.example.reminder.DailyReminderManager
import com.example.util.AnalyticsSpecialFilter
import com.example.util.BankNotificationSystemManager
import com.example.util.HomeDrillDownRequest
import com.example.util.Localization
import com.example.util.ProEntitlementHelper
import com.example.util.StartupSafety
import com.google.firebase.auth.FirebaseUser
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal class OikoNomosStructureDelegate(
    private val vm: OikoNomosViewModel
) {
    private val tag = "OikoNomosStruct"

    private fun normalizeDeletedKey(name: String): String =
        name.trim().lowercase(Locale.ROOT)
            .replace("ά", "α").replace("έ", "ε").replace("ή", "η")
            .replace("ί", "ι").replace("ό", "ο").replace("ύ", "υ").replace("ώ", "ω")

    fun getDeletedMemberIds(householdId: String): Set<String> {
        val fromIds = vm.prefs.getStringSet("deleted_member_ids_$householdId", emptySet()) ?: emptySet()
        val fromList = vm._deletedMembers.value.map { it.id.toString() }.toSet()
        return fromIds + fromList
    }

    fun getDeletedCategoryIds(householdId: String): Set<String> {
        val fromIds = vm.prefs.getStringSet("deleted_category_ids_$householdId", emptySet()) ?: emptySet()
        val fromList = vm._deletedCategories.value.map { it.id.toString() }.toSet()
        return fromIds + fromList
    }

    private fun getDeletedMemberNames(householdId: String): Set<String> {
        val fromPrefs = vm.prefs.getStringSet("deleted_member_names_$householdId", emptySet()) ?: emptySet()
        val fromList = vm._deletedMembers.value.map { normalizeDeletedKey(it.name) }.toSet()
        return fromPrefs + fromList
    }

    private fun categoryTrashNameKey(categoryType: String, name: String): String {
        val typeNorm = categoryType.ifBlank { "EXPENSE" }.uppercase(Locale.ROOT)
        return "$typeNorm|${normalizeDeletedKey(name)}"
    }

    private fun getDeletedCategoryNameKeys(householdId: String): Set<String> {
        val fromPrefs = vm.prefs.getStringSet("deleted_category_names_$householdId", emptySet()) ?: emptySet()
        // Backwards-compatible normalization: legacy unprefixed names apply only to EXPENSE
        val normalizedPrefs = fromPrefs.map { raw ->
            if (raw.contains("|")) raw else "EXPENSE|$raw"
        }.toSet()
        val fromList = vm._deletedCategories.value.map { categoryTrashNameKey(it.categoryType, it.name) }.toSet()
        return normalizedPrefs + fromList
    }

    /**
     * Allocates a strictly collision-free member ID that never reuses an active, soft-deleted,
     * cloud-known, or historically referenced expense/income member ID.
     */
    suspend fun allocateNextSafeMemberId(): Long {
        val hid = vm._currentHousehold.value?.id.orEmpty()
        val used = HashSet<Long>()
        vm._allMembers.value.forEach { if (it.id > 0L) used.add(it.id) }
        vm._deletedMembers.value.forEach { if (it.id > 0L) used.add(it.id) }
        if (hid.isNotBlank()) {
            getDeletedMemberIds(hid).forEach { it.toLongOrNull()?.takeIf { id -> id > 0L }?.let(used::add) }
        }
        try {
            vm.repository.getAllMembersList().forEach { if (it.id > 0L) used.add(it.id) }
        } catch (_: Exception) {}
        vm.lastHouseholdMembers.forEach { fm ->
            fm.id.toLongOrNull()?.takeIf { it > 0L }?.let(used::add)
        }
        vm._allExpenses.value.forEach { exp ->
            if (exp.payerMemberId > 0L) used.add(exp.payerMemberId)
            exp.payerMemberIdsCsv.split(",").forEach { it.trim().toLongOrNull()?.takeIf { id -> id > 0L }?.let(used::add) }
            exp.memberIdsCsv.split(",").forEach { it.trim().toLongOrNull()?.takeIf { id -> id > 0L }?.let(used::add) }
            exp.payerAmountsCsv.split(",").forEach { entry ->
                entry.substringBefore(":").trim().toLongOrNull()?.takeIf { id -> id > 0L }?.let(used::add)
            }
        }
        vm._allIncomes.value.forEach { inc ->
            if (inc.memberId > 0L) used.add(inc.memberId)
        }
        return StartupSafety.allocateNextSafeId(used)
    }

    /**
     * Allocates a strictly collision-free category ID that never reuses an active, soft-deleted,
     * cloud-known, or historically referenced expense/income category ID.
     */
    suspend fun allocateNextSafeCategoryId(): Long {
        val hid = vm._currentHousehold.value?.id.orEmpty()
        val used = HashSet<Long>()
        vm._allCategories.value.forEach { if (it.id > 0L) used.add(it.id) }
        vm._incomeCategories.value.forEach { if (it.id > 0L) used.add(it.id) }
        vm._deletedCategories.value.forEach { if (it.id > 0L) used.add(it.id) }
        if (hid.isNotBlank()) {
            getDeletedCategoryIds(hid).forEach { it.toLongOrNull()?.takeIf { id -> id > 0L }?.let(used::add) }
        }
        try {
            vm.repository.getAllCategoriesList().forEach { if (it.id > 0L) used.add(it.id) }
        } catch (_: Exception) {}
        vm.lastHouseholdCategories.forEach { fc ->
            fc.id.toLongOrNull()?.takeIf { it > 0L }?.let(used::add)
        }
        vm._allExpenses.value.forEach { exp -> if (exp.categoryId > 0L) used.add(exp.categoryId) }
        return StartupSafety.allocateNextSafeId(used)
    }

    fun loadDeletedItems(householdId: String) {
        if (householdId.isBlank()) return
        try {
            val membersJson = vm.prefs.getString("deleted_members_$householdId", null)
            if (membersJson != null) {
                val arr = JSONArray(membersJson)
                val list = mutableListOf<FamilyMember>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        FamilyMember(
                            id = o.getLong("id"),
                            name = o.getString("name"),
                            role = o.optString("role", "Μονοπρόσωπο"),
                            avatarColorHex = o.optLong("avatarColorHex", 0xFF059669),
                            voiceKeywords = o.optString("voiceKeywords", ""),
                            isDefault = o.optBoolean("isDefault", false),
                            sortOrder = o.optInt("sortOrder", i),
                            linkedUserUid = o.optString("linkedUserUid", "")
                        )
                    )
                }
                vm._deletedMembers.value = list
            } else {
                vm._deletedMembers.value = emptyList()
            }

            val catsJson = vm.prefs.getString("deleted_categories_$householdId", null)
            if (catsJson != null) {
                val arr = JSONArray(catsJson)
                val list = mutableListOf<ExpenseCategory>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        ExpenseCategory(
                            id = o.getLong("id"),
                            name = o.getString("name"),
                            iconKey = o.optString("iconKey", "other"),
                            monthlyBudget = o.optDouble("monthlyBudget", 0.0),
                            colorHex = o.optLong("colorHex", 0xFF059669),
                            voiceKeywords = o.optString("voiceKeywords", ""),
                            sortOrder = o.optInt("sortOrder", i),
                            fontColorHex = o.optLong("fontColorHex", 0L),
                            categoryType = o.optString("categoryType", "EXPENSE").ifBlank { "EXPENSE" }
                        )
                    )
                }
                vm._deletedCategories.value = list
            } else {
                vm._deletedCategories.value = emptyList()
            }
        } catch (e: Exception) {
            Log.e(tag, "Error loading deleted items: ${e.message}")
        }
    }

    internal fun persistDeletedMembers(householdId: String, list: List<FamilyMember>) {
        if (householdId.isBlank()) return
        try {
            val arr = JSONArray()
            val idSet = mutableSetOf<String>()
            val nameSet = mutableSetOf<String>()
            for (m in list) {
                idSet.add(m.id.toString())
                nameSet.add(normalizeDeletedKey(m.name))
                val o = JSONObject()
                o.put("id", m.id)
                o.put("name", m.name)
                o.put("role", m.role)
                o.put("avatarColorHex", m.avatarColorHex)
                o.put("voiceKeywords", m.voiceKeywords)
                o.put("isDefault", m.isDefault)
                o.put("sortOrder", m.sortOrder)
                o.put("linkedUserUid", m.linkedUserUid)
                arr.put(o)
            }
            vm.prefs.edit()
                .putString("deleted_members_$householdId", arr.toString())
                .putStringSet("deleted_member_ids_$householdId", idSet)
                .putStringSet("deleted_member_names_$householdId", nameSet)
                .apply()
        } catch (e: Exception) {
            Log.e(tag, "Error persisting deleted members: ${e.message}")
        }
    }

    internal fun persistDeletedCategories(householdId: String, list: List<ExpenseCategory>) {
        if (householdId.isBlank()) return
        try {
            val arr = JSONArray()
            val idSet = mutableSetOf<String>()
            val nameSet = mutableSetOf<String>()
            for (c in list) {
                idSet.add(c.id.toString())
                nameSet.add(categoryTrashNameKey(c.categoryType, c.name))
                val o = JSONObject()
                o.put("id", c.id)
                o.put("name", c.name)
                o.put("iconKey", c.iconKey)
                o.put("monthlyBudget", c.monthlyBudget)
                o.put("colorHex", c.colorHex)
                o.put("voiceKeywords", c.voiceKeywords)
                o.put("sortOrder", c.sortOrder)
                o.put("fontColorHex", c.fontColorHex)
                o.put("categoryType", c.categoryType)
                arr.put(o)
            }
            vm.prefs.edit()
                .putString("deleted_categories_$householdId", arr.toString())
                .putStringSet("deleted_category_ids_$householdId", idSet)
                .putStringSet("deleted_category_names_$householdId", nameSet)
                .apply()
        } catch (e: Exception) {
            Log.e(tag, "Error persisting deleted categories: ${e.message}")
        }
    }

    suspend fun syncAndMergeMembers(
        incomingMembers: List<FirebaseMember>,
        explicitProfile: UserProfile? = null,
        explicitUser: FirebaseUser? = null,
        explicitHouseholdId: String? = null
    ) {
        val capturedEpoch = vm.sessionEpoch.get()
        val currentHouseholdId = explicitHouseholdId?.takeIf { it.isNotBlank() } ?: vm._currentHousehold.value?.id.orEmpty()
        val deletedIds = getDeletedMemberIds(currentHouseholdId)
        val deletedNames = getDeletedMemberNames(currentHouseholdId)
        val uid = explicitUser?.uid ?: vm.auth.currentUser?.uid ?: vm._currentUser.value?.uid ?: ""
        if (!vm.isCloudSessionValid(capturedEpoch, uid, currentHouseholdId.takeIf { it.isNotBlank() })) {
            return
        }
        val userEmail = explicitProfile?.email ?: explicitUser?.email ?: vm._userProfile.value?.email ?: vm._currentUser.value?.email ?: ""

        val remoteDeleted = incomingMembers.filter { it.isDeleted }
        if (remoteDeleted.isNotEmpty() && currentHouseholdId.isNotBlank()) {
            val remoteDeletedEntities = remoteDeleted.map { rd ->
                val rawNumId = rd.id.toLongOrNull() ?: StartupSafety.safePositiveIdHash(rd.id)
                FamilyMember(
                    id = rawNumId,
                    name = rd.name,
                    role = rd.role,
                    avatarColorHex = rd.avatarColorHex,
                    voiceKeywords = rd.voiceKeywords,
                    isDefault = rd.isDefault,
                    sortOrder = rd.sortOrder,
                    linkedUserUid = rd.linkedUserUid
                )
            }
            val currentTrash = vm._deletedMembers.value.toMutableList()
            var changed = false
            for (rd in remoteDeletedEntities) {
                if (currentTrash.none { it.id == rd.id || normalizeDeletedKey(it.name) == normalizeDeletedKey(rd.name) }) {
                    currentTrash.add(rd)
                    changed = true
                }
            }
            if (changed) {
                vm._deletedMembers.value = currentTrash
                persistDeletedMembers(currentHouseholdId, currentTrash)
            }
        }

        val effectiveDeletedIds = getDeletedMemberIds(currentHouseholdId) + remoteDeleted.map { it.id }.toSet()
        val effectiveDeletedNames = getDeletedMemberNames(currentHouseholdId) + remoteDeleted.map { normalizeDeletedKey(it.name) }.toSet()
        val activeIncoming = incomingMembers.filter { !it.isDeleted }

        val finalMembers: List<FamilyMember> = if (activeIncoming.isNotEmpty()) {
            val mapped = activeIncoming.map { fm ->
                val resolvedId = fm.id.toLongOrNull() ?: StartupSafety.safePositiveIdHash(fm.id)
                Triple(resolvedId, fm, normalizeDeletedKey(fm.name))
            }
                .filter { (resolvedId, _, normName) ->
                    !effectiveDeletedIds.contains(resolvedId.toString()) &&
                        !deletedIds.contains(resolvedId.toString()) &&
                        !effectiveDeletedNames.contains(normName) &&
                        !deletedNames.contains(normName)
                }
                .groupBy { it.third }
                .map { (_, group) ->
                    val chosen = group.minByOrNull { it.second.sortOrder }!!
                    FamilyMember(
                        id = chosen.first,
                        name = chosen.second.name,
                        role = chosen.second.role,
                        avatarColorHex = chosen.second.avatarColorHex,
                        voiceKeywords = chosen.second.voiceKeywords,
                        isDefault = chosen.second.isDefault,
                        sortOrder = chosen.second.sortOrder,
                        linkedUserUid = chosen.second.linkedUserUid
                    )
                }
                .sortedWith(compareBy<FamilyMember> { it.sortOrder }.thenBy { it.id })

            val localExisting = vm.repository.getAllMembersList()
            val areDifferent = localExisting.size != mapped.size || localExisting.zip(mapped).any { (e, m) ->
                e.id != m.id || e.name != m.name || e.role != m.role || e.avatarColorHex != m.avatarColorHex ||
                    e.voiceKeywords != m.voiceKeywords || e.isDefault != m.isDefault ||
                    e.sortOrder != m.sortOrder || e.linkedUserUid != m.linkedUserUid
            }
            if (!vm.isCloudSessionValid(capturedEpoch, uid, currentHouseholdId.takeIf { it.isNotBlank() })) {
                return
            }
            if (areDifferent) {
                vm.repository.replaceAllMembers(mapped)
            }
            mapped
        } else if (remoteDeleted.isNotEmpty()) {
            if (!vm.isCloudSessionValid(capturedEpoch, uid, currentHouseholdId.takeIf { it.isNotBlank() })) {
                return
            }
            vm.repository.replaceAllMembers(emptyList())
            emptyList()
        } else {
            val currentLocal = vm.repository.getAllMembersList()
            if (currentLocal.isNotEmpty() && !currentLocal.all { it.name == "Εγώ" }) {
                currentLocal
            } else {
                val serverHasMembers = if (currentHouseholdId.isNotBlank()) {
                    vm.firestoreSyncRepo.hasAnyMemberDocsOnServer(currentHouseholdId)
                } else null
                if (serverHasMembers != false && currentLocal.isNotEmpty()) {
                    currentLocal
                } else {
                    val u = explicitUser ?: vm._currentUser.value ?: vm.auth.currentUser
                    val p = explicitProfile ?: vm._userProfile.value
                    val profileName = p?.displayName?.ifBlank { null }
                        ?: "${p?.firstName ?: ""} ${p?.lastName ?: ""}".trim().ifBlank { null }
                        ?: u?.displayName?.ifBlank { null }
                        ?: u?.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
                        ?: "Εγώ"

                    val defaultMember = FamilyMember(
                        id = 1L,
                        name = profileName,
                        role = "Μονοπρόσωπο",
                        avatarColorHex = 0xFF059669,
                        voiceKeywords = profileName.lowercase(),
                        isDefault = true,
                        sortOrder = 0,
                        linkedUserUid = uid
                    )
                    val list = listOf(defaultMember)
                    if (!vm.isCloudSessionValid(capturedEpoch, uid, currentHouseholdId.takeIf { it.isNotBlank() })) {
                        return
                    }
                    vm.repository.replaceAllMembers(list)
                    val canWriteStructure = StartupSafety.canSafelyWriteRemoteStructure(
                        targetHousehold = vm._currentHousehold.value,
                        userUid = uid,
                        userEmail = userEmail,
                        isMarios = false,
                        mariosDefaultIds = emptySet()
                    )
                    // CRITICAL: Only seed default member "1" to Firestore when server definitively
                    // confirmed 0 member documents exist (serverHasMembers == false).
                    if (currentHouseholdId.isNotBlank() && uid.isNotBlank() && canWriteStructure && serverHasMembers == false) {
                        vm.firestoreSyncRepo.syncMember(
                            currentHouseholdId,
                            FirebaseMember("1", currentHouseholdId, uid, defaultMember.name, defaultMember.role, defaultMember.avatarColorHex, defaultMember.voiceKeywords, true, 0, false, uid)
                        )
                    }
                    list
                }
            }
        }
        if (!vm.isCloudSessionValid(capturedEpoch, uid, currentHouseholdId.takeIf { it.isNotBlank() })) {
            return
        }
        vm._allMembers.value = finalMembers
    }

    suspend fun syncAndMergeCategories(
        incomingCats: List<FirebaseCategory>,
        explicitHouseholdId: String? = null,
        explicitUserId: String? = null
    ) {
        val capturedEpoch = vm.sessionEpoch.get()
        val currentHouseholdId = explicitHouseholdId?.takeIf { it.isNotBlank() } ?: vm._currentHousehold.value?.id.orEmpty()
        val uid = explicitUserId?.takeIf { it.isNotBlank() } ?: vm.auth.currentUser?.uid ?: vm._currentUser.value?.uid ?: ""
        if (!vm.isCloudSessionValid(capturedEpoch, uid, currentHouseholdId.takeIf { it.isNotBlank() })) {
            return
        }
        val deletedIds = getDeletedCategoryIds(currentHouseholdId)
        val deletedNameKeys = getDeletedCategoryNameKeys(currentHouseholdId)

        val remoteDeleted = incomingCats.filter { it.isDeleted }
        if (remoteDeleted.isNotEmpty() && currentHouseholdId.isNotBlank()) {
            val remoteDeletedEntities = remoteDeleted.map { rc ->
                val rawNumId = rc.id.toLongOrNull() ?: StartupSafety.safePositiveIdHash(rc.id)
                val catType = rc.categoryType.ifBlank { "EXPENSE" }.uppercase(Locale.ROOT)
                ExpenseCategory(
                    id = rawNumId,
                    name = rc.name,
                    iconKey = rc.iconKey,
                    monthlyBudget = if (catType == "INCOME") 0.0 else rc.monthlyBudget,
                    colorHex = rc.colorHex,
                    voiceKeywords = rc.voiceKeywords,
                    sortOrder = rc.sortOrder,
                    fontColorHex = rc.fontColorHex,
                    categoryType = catType
                )
            }
            val currentTrash = vm._deletedCategories.value.toMutableList()
            var changed = false
            for (rc in remoteDeletedEntities) {
                val rcKey = categoryTrashNameKey(rc.categoryType, rc.name)
                if (currentTrash.none { it.id == rc.id || categoryTrashNameKey(it.categoryType, it.name) == rcKey }) {
                    currentTrash.add(rc)
                    changed = true
                }
            }
            if (changed) {
                vm._deletedCategories.value = currentTrash
                persistDeletedCategories(currentHouseholdId, currentTrash)
            }
        }

        val effectiveDeletedIds = getDeletedCategoryIds(currentHouseholdId) + remoteDeleted.map { it.id }.toSet()
        val effectiveDeletedNameKeys = getDeletedCategoryNameKeys(currentHouseholdId) +
            remoteDeleted.map { categoryTrashNameKey(it.categoryType, it.name) }.toSet()

        val activeIncoming = incomingCats.filter { !it.isDeleted }
        val activeExpenseIncoming = activeIncoming.filter { !it.categoryType.equals("INCOME", ignoreCase = true) }
        val activeIncomeIncoming = activeIncoming.filter { it.categoryType.equals("INCOME", ignoreCase = true) }
        val remoteDeletedExpense = remoteDeleted.filter { !it.categoryType.equals("INCOME", ignoreCase = true) }
        val remoteDeletedIncome = remoteDeleted.filter { it.categoryType.equals("INCOME", ignoreCase = true) }

        fun mapGroup(list: List<FirebaseCategory>, type: String): List<ExpenseCategory> {
            return list.map { fc ->
                val resolvedId = fc.id.toLongOrNull() ?: StartupSafety.safePositiveIdHash(fc.id)
                Triple(resolvedId, fc, categoryTrashNameKey(type, fc.name))
            }
                .filter { (resolvedId, _, nameKey) ->
                    !effectiveDeletedIds.contains(resolvedId.toString()) &&
                        !deletedIds.contains(resolvedId.toString()) &&
                        !effectiveDeletedNameKeys.contains(nameKey) &&
                        !deletedNameKeys.contains(nameKey)
                }
                .groupBy { it.third }
                .map { (_, group) ->
                    val chosen = group.minByOrNull { it.second.sortOrder }!!
                    ExpenseCategory(
                        id = chosen.first,
                        name = chosen.second.name,
                        iconKey = chosen.second.iconKey,
                        monthlyBudget = if (type == "INCOME") 0.0 else chosen.second.monthlyBudget,
                        colorHex = chosen.second.colorHex,
                        voiceKeywords = chosen.second.voiceKeywords,
                        sortOrder = chosen.second.sortOrder,
                        fontColorHex = chosen.second.fontColorHex,
                        categoryType = type
                    )
                }
                .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
        }

        val currentLang = Localization.Language.fromCode(vm._appLanguage.value)
        val existingLocalAll = vm.repository.getAllCategoriesList()
        val finalExpenseCats: List<ExpenseCategory> = when {
            activeExpenseIncoming.isNotEmpty() -> mapGroup(activeExpenseIncoming, "EXPENSE")
            remoteDeletedExpense.isNotEmpty() -> emptyList()
            else -> {
                val localExpense = existingLocalAll.filter { !it.isIncomeCategory }
                val serverHasExpense = if (currentHouseholdId.isNotBlank()) {
                    vm.firestoreSyncRepo.hasAnyCategoryDocsOnServer(currentHouseholdId, "EXPENSE")
                } else null
                if (serverHasExpense != false && localExpense.isNotEmpty()) {
                    localExpense
                } else {
                    val standardDefaults = OikoNomosViewModel.getStandardDefaultCategories(currentLang)
                    val baseDefaults = if (vm.isCurrentUserPro()) {
                        standardDefaults
                    } else {
                        standardDefaults.take(OikoNomosViewModel.FREE_MAX_EXPENSE_CATEGORIES)
                    }
                    val seedList = baseDefaults
                        .map { it.copy(monthlyBudget = 0.0, categoryType = "EXPENSE") }
                        .filter {
                            !deletedIds.contains(it.id.toString()) &&
                                !deletedNameKeys.contains(categoryTrashNameKey("EXPENSE", it.name))
                        }
                    if (!vm.isCloudSessionValid(capturedEpoch, uid, currentHouseholdId.takeIf { it.isNotBlank() })) {
                        return
                    }
                    if (currentHouseholdId.isNotBlank() && uid.isNotBlank() && vm.hasOwnerPermissions() && serverHasExpense == false) {
                        seedList.forEach { cat ->
                            vm.firestoreSyncRepo.syncCategory(
                                currentHouseholdId,
                                FirebaseCategory(
                                    id = cat.id.toString(),
                                    householdId = currentHouseholdId,
                                    userId = uid,
                                    name = cat.name,
                                    iconKey = cat.iconKey,
                                    monthlyBudget = cat.monthlyBudget,
                                    colorHex = cat.colorHex,
                                    voiceKeywords = cat.voiceKeywords,
                                    sortOrder = cat.sortOrder,
                                    fontColorHex = cat.fontColorHex,
                                    isDeleted = false,
                                    categoryType = "EXPENSE"
                                )
                            )
                        }
                    }
                    seedList
                }
            }
        }

        val finalIncomeCats: List<ExpenseCategory> = when {
            activeIncomeIncoming.isNotEmpty() -> mapGroup(activeIncomeIncoming, "INCOME")
            remoteDeletedIncome.isNotEmpty() -> emptyList()
            else -> {
                val localIncome = existingLocalAll.filter { it.isIncomeCategory }
                val serverHasIncome = if (currentHouseholdId.isNotBlank()) {
                    vm.firestoreSyncRepo.hasAnyCategoryDocsOnServer(currentHouseholdId, "INCOME")
                } else null
                if (serverHasIncome != false && localIncome.isNotEmpty()) {
                    localIncome
                } else {
                    val standardIncomeDefaults = OikoNomosViewModel.getStandardDefaultIncomeCategories(currentLang)
                    val baseIncomeDefaults = if (vm.isCurrentUserPro()) {
                        standardIncomeDefaults
                    } else {
                        standardIncomeDefaults.take(OikoNomosViewModel.FREE_MAX_INCOME_CATEGORIES)
                    }
                    val seedIncomeList = baseIncomeDefaults
                        .filter {
                            !deletedIds.contains(it.id.toString()) &&
                                !deletedNameKeys.contains(categoryTrashNameKey("INCOME", it.name))
                        }
                    if (!vm.isCloudSessionValid(capturedEpoch, uid, currentHouseholdId.takeIf { it.isNotBlank() })) {
                        return
                    }
                    if (currentHouseholdId.isNotBlank() && uid.isNotBlank() && vm.hasOwnerPermissions() && serverHasIncome == false) {
                        seedIncomeList.forEach { cat ->
                            vm.firestoreSyncRepo.syncCategory(
                                currentHouseholdId,
                                FirebaseCategory(
                                    id = cat.id.toString(),
                                    householdId = currentHouseholdId,
                                    userId = uid,
                                    name = cat.name,
                                    iconKey = cat.iconKey,
                                    monthlyBudget = 0.0,
                                    colorHex = cat.colorHex,
                                    voiceKeywords = cat.voiceKeywords,
                                    sortOrder = cat.sortOrder,
                                    fontColorHex = cat.fontColorHex,
                                    isDeleted = false,
                                    categoryType = "INCOME"
                                )
                            )
                        }
                    }
                    seedIncomeList
                }
            }
        }

        if (!vm.isCloudSessionValid(capturedEpoch, uid, currentHouseholdId.takeIf { it.isNotBlank() })) {
            return
        }
        val combined = finalExpenseCats + finalIncomeCats
        val localExisting = vm.repository.getAllCategoriesList()
        val areDifferent = localExisting.size != combined.size || localExisting.zip(combined).any { (e, m) ->
            e.id != m.id || e.name != m.name || e.monthlyBudget != m.monthlyBudget || e.colorHex != m.colorHex ||
                e.fontColorHex != m.fontColorHex || e.sortOrder != m.sortOrder ||
                !e.categoryType.equals(m.categoryType, ignoreCase = true)
        }
        if (areDifferent) {
            vm.repository.replaceAllCategories(combined)
        }

        vm._allCategories.value = finalExpenseCats
        vm._incomeCategories.value = finalIncomeCats
    }

    fun seedStandardCategories(categoryType: String = "EXPENSE") {
        if (!vm.hasOwnerPermissions()) return
        val isIncome = categoryType.equals("INCOME", ignoreCase = true)
        if (!vm.isCurrentUserPro()) {
            val lang = Localization.Language.fromCode(vm._appLanguage.value)
            if (!isIncome && vm._allCategories.value.size >= OikoNomosViewModel.FREE_MAX_EXPENSE_CATEGORIES) {
                vm.showPremiumPaywall("category_limit")
                vm.showSnackbar(
                    Localization.tr(
                        lang,
                        "Free edition allows up to 8 expense categories",
                        "Η δωρεάν έκδοση επιτρέπει έως 8 κατηγορίες εξόδων"
                    )
                )
                return
            }
            if (isIncome && vm._incomeCategories.value.size >= OikoNomosViewModel.FREE_MAX_INCOME_CATEGORIES) {
                vm.showPremiumPaywall("income_category_limit")
                vm.showSnackbar(
                    Localization.tr(
                        lang,
                        "Free edition allows up to 5 income categories",
                        "Η δωρεάν έκδοση επιτρέπει έως 5 κατηγορίες εσόδων"
                    )
                )
                return
            }
        }
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            val lang = Localization.Language.fromCode(vm._appLanguage.value)
            if (isIncome) {
                val cap = if (vm.isCurrentUserPro()) null else OikoNomosViewModel.FREE_MAX_INCOME_CATEGORIES
                vm.repository.seedStandardIncomeCategories(cap, lang = lang)
            } else {
                val cap = if (vm.isCurrentUserPro()) null else OikoNomosViewModel.FREE_MAX_EXPENSE_CATEGORIES
                vm.repository.seedStandardCategories(cap, lang = lang)
            }
            val allList = vm.repository.getAllCategoriesList()
            val expenseList = allList.filter { !it.isIncomeCategory }
                .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
            val incomeList = allList.filter { it.isIncomeCategory }
                .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
            val targetList = if (isIncome) incomeList else expenseList
            val hid = vm._currentHousehold.value?.id.orEmpty()
            val uid = vm._currentUser.value?.uid.orEmpty()
            if (hid.isNotBlank()) {
                val seededIds = targetList.map { it.id }.toSet()
                val seededNameKeys = targetList.map { categoryTrashNameKey(it.categoryType, it.name) }.toSet()
                val remainingTrash = vm._deletedCategories.value.filterNot { trashed ->
                    seededIds.contains(trashed.id) || seededNameKeys.contains(categoryTrashNameKey(trashed.categoryType, trashed.name))
                }
                if (remainingTrash.size != vm._deletedCategories.value.size) {
                    vm._deletedCategories.value = remainingTrash
                    persistDeletedCategories(hid, remainingTrash)
                }
            }
            vm._allCategories.value = expenseList
            vm._incomeCategories.value = incomeList
            if (vm.isCloudSyncActive(hid) && uid.isNotBlank()) {
                targetList.forEach { cat ->
                    vm.firestoreSyncRepo.syncAndCleanCategory(
                        listOf(hid),
                        uid,
                        FirebaseCategory(
                            id = cat.id.toString(),
                            householdId = hid,
                            userId = uid,
                            name = cat.name,
                            iconKey = cat.iconKey,
                            monthlyBudget = if (cat.isIncomeCategory) 0.0 else cat.monthlyBudget,
                            colorHex = cat.colorHex,
                            voiceKeywords = cat.voiceKeywords,
                            sortOrder = cat.sortOrder,
                            fontColorHex = cat.fontColorHex,
                            isDeleted = false,
                            categoryType = cat.categoryType
                        )
                    )
                }
            }
        }
    }

    fun openMemberDialog(member: FamilyMember? = null) {
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        if (!vm.hasOwnerPermissions()) {
            vm.showSnackbar(
                Localization.tr(
                    lang,
                    "Only Creators or Editors can manage members",
                    "Μόνο ο Δημιουργός ή Συντάκτης μπορεί να επεξεργαστεί μέλη"
                )
            )
            return
        }
        if (member == null && !vm.isCurrentUserPro() && vm._allMembers.value.size >= 4) {
            vm.showPremiumPaywall("member_limit")
            vm.showSnackbar(
                Localization.tr(
                    lang,
                    "Free edition supports up to 4 Members",
                    "Η δωρεάν έκδοση υποστηρίζει έως 4 Μέλη"
                )
            )
            return
        }
        vm._editingMember.value = member
        vm._showMemberDialog.value = true
    }

    fun saveMember(
        id: Long = 0,
        name: String,
        role: String,
        avatarColorHex: Long,
        voiceKeywords: String,
        linkedUserUid: String = ""
    ) {
        if (!vm.hasOwnerPermissions()) {
            vm.showSnackbar(
                Localization.tr(
                    vm._appLanguage.value,
                    "Only Creators or Editors can save members",
                    "Μόνο ο Δημιουργός ή Συντάκτης μπορεί να αποθηκεύσει μέλη"
                )
            )
            return
        }
        vm.dismissMemberDialog()
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            val cleanLinkedUid = linkedUserUid.trim()
            val currentList = vm._allMembers.value
            val existingById = if (id != 0L) currentList.find { it.id == id } else null
            val sortOrder = existingById?.sortOrder ?: ((currentList.maxOfOrNull { it.sortOrder } ?: -1) + 1)

            val resolvedMemberId = if (id == 0L) allocateNextSafeMemberId() else id
            val member = FamilyMember(
                id = resolvedMemberId,
                name = name.trim(),
                role = role,
                avatarColorHex = avatarColorHex,
                voiceKeywords = voiceKeywords.ifBlank { name.trim().lowercase() },
                isDefault = existingById?.isDefault ?: (id == 0L && currentList.isEmpty()),
                sortOrder = sortOrder,
                linkedUserUid = cleanLinkedUid
            )
            val savedId = if (id == 0L) {
                vm.repository.insertMember(member)
                resolvedMemberId
            } else {
                vm.repository.updateMember(member)
                id
            }
            val finalSaved = member.copy(id = savedId)

            // 1.1: Enforce 1-to-1 unique UID link across members
            val unlinkedOthers = mutableListOf<FamilyMember>()
            val newList = currentList
                .filter { it.id != savedId }
                .map { other ->
                    if (cleanLinkedUid.isNotBlank() && other.linkedUserUid == cleanLinkedUid) {
                        val cleared = other.copy(linkedUserUid = "")
                        unlinkedOthers.add(cleared)
                        cleared
                    } else other
                } + finalSaved

            if (unlinkedOthers.isNotEmpty()) {
                vm.repository.updateMembers(unlinkedOthers)
            }

            vm._allMembers.value = newList.sortedWith(compareBy<FamilyMember> { it.sortOrder }.thenBy { it.id })
            val user = vm._currentUser.value
            val householdId = vm.getOrEnsureHouseholdId(user)
            // Strict active-household scoping: NEVER fan out writes to other households!
            val activeHouseholdScope = listOf(householdId).filter { it.isNotBlank() }

            if (vm.isCloudSyncActive(householdId)) {
                val fbMember = FirebaseMember(
                    id = finalSaved.id.toString(),
                    householdId = householdId,
                    userId = user?.uid ?: "",
                    name = finalSaved.name,
                    role = finalSaved.role,
                    avatarColorHex = finalSaved.avatarColorHex,
                    voiceKeywords = finalSaved.voiceKeywords,
                    isDefault = finalSaved.isDefault,
                    sortOrder = finalSaved.sortOrder,
                    linkedUserUid = finalSaved.linkedUserUid
                )
                vm.firestoreSyncRepo.syncAndCleanMember(activeHouseholdScope, user?.uid ?: "", fbMember, existingById?.name ?: "")
                unlinkedOthers.forEach { other ->
                    vm.firestoreSyncRepo.syncMember(
                        householdId,
                        FirebaseMember(
                            id = other.id.toString(),
                            householdId = householdId,
                            userId = user?.uid ?: "",
                            name = other.name,
                            role = other.role,
                            avatarColorHex = other.avatarColorHex,
                            voiceKeywords = other.voiceKeywords,
                            isDefault = other.isDefault,
                            sortOrder = other.sortOrder,
                            linkedUserUid = ""
                        )
                    )
                }
            }
            vm.logHouseholdActivity(
                actionType = if (id == 0L) "MEMBER_ADDED" else "MEMBER_UPDATED",
                targetType = "MEMBER",
                summaryEl = if (id == 0L) "Νέο μέλος: ${finalSaved.name}" else "Ενημέρωση μέλους: ${finalSaved.name}",
                summaryEn = if (id == 0L) "New member: ${finalSaved.name}" else "Updated member: ${finalSaved.name}",
                householdIdOverride = householdId
            )
            val lang = Localization.Language.fromCode(vm._appLanguage.value)
            vm.showSnackbar(
                if (id == 0L) {
                    Localization.trFormat(lang, "Member \"%1\$s\" added!", "Το μέλος «%1\$s» προστέθηκε!", finalSaved.name)
                } else {
                    Localization.trFormat(lang, "Member \"%1\$s\" updated!", "Το μέλος «%1\$s» ενημερώθηκε!", finalSaved.name)
                }
            )
        }
    }

    fun updateMemberColor(member: FamilyMember, newColorHex: Long) {
        if (!vm.hasOwnerPermissions()) return
        val updated = member.copy(avatarColorHex = newColorHex)
        vm._allMembers.value = vm._allMembers.value.map { if (it.id == member.id) updated else it }
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.repository.updateMember(updated)
            val householdId = vm._currentHousehold.value?.id.orEmpty()
            val uid = vm._currentUser.value?.uid.orEmpty()
            if (vm.isCloudSyncActive(householdId)) {
                vm.firestoreSyncRepo.syncMember(
                    householdId,
                    FirebaseMember(updated.id.toString(), householdId, uid, updated.name, updated.role, updated.avatarColorHex, updated.voiceKeywords, updated.isDefault, updated.sortOrder, false, updated.linkedUserUid)
                )
            }
        }
    }

    fun softDeleteMember(member: FamilyMember) {
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        if (!vm.hasOwnerPermissions()) {
            vm.showSnackbar(
                Localization.tr(
                    lang,
                    "Only Creators or Editors can delete members",
                    "Μόνο ο Δημιουργός ή Συντάκτης μπορεί να διαγράψει μέλη"
                )
            )
            return
        }
        if (vm._allMembers.value.size <= 1) {
            vm.showSnackbar(
                Localization.tr(
                    lang,
                    "There must be at least one member in the household",
                    "Πρέπει να υπάρχει τουλάχιστον ένα μέλος στην οικογένεια"
                )
            )
            return
        }
        val householdId = vm._currentHousehold.value?.id.orEmpty()
        val remaining = vm._allMembers.value.filter { it.id != member.id }.toMutableList()
        if (member.isDefault && remaining.isNotEmpty()) {
            remaining[0] = remaining[0].copy(isDefault = true)
        }
        vm._allMembers.value = remaining
        val trash = vm._deletedMembers.value + member
        vm._deletedMembers.value = trash
        persistDeletedMembers(householdId, trash)

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.repository.deleteMember(member)
            if (member.isDefault && remaining.isNotEmpty()) {
                vm.repository.updateMember(remaining[0])
            }
            if (vm.isCloudSyncActive(householdId)) {
                vm.firestoreSyncRepo.setMemberDeleted(householdId, member.id.toString(), member.name, true)
                if (member.isDefault && remaining.isNotEmpty()) {
                    val r = remaining[0]
                    vm.firestoreSyncRepo.syncMember(
                        householdId,
                        FirebaseMember(r.id.toString(), householdId, vm._currentUser.value?.uid ?: "", r.name, r.role, r.avatarColorHex, r.voiceKeywords, true, r.sortOrder, false, r.linkedUserUid)
                    )
                }
            }
            vm.showSnackbar(
                Localization.trFormat(
                    vm._appLanguage.value,
                    "Member \"%1\$s\" moved to trash",
                    "Το μέλος «%1\$s» μεταφέρθηκε στον κάδο",
                    member.name
                )
            )
        }
    }

    fun restoreMember(member: FamilyMember) {
        if (!vm.hasOwnerPermissions()) return
        val householdId = vm._currentHousehold.value?.id.orEmpty()
        val remainingTrash = vm._deletedMembers.value.filter { it.id != member.id }
        vm._deletedMembers.value = remainingTrash
        persistDeletedMembers(householdId, remainingTrash)

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            val preservedId = if (member.id > 0L) member.id else allocateNextSafeMemberId()
            val restored = member.copy(id = preservedId)
            vm.repository.insertMember(restored)
            vm._allMembers.value = (vm._allMembers.value + restored).distinctBy { it.id }.sortedWith(compareBy<FamilyMember> { it.sortOrder }.thenBy { it.id })
            if (vm.isCloudSyncActive(householdId)) {
                vm.firestoreSyncRepo.syncMember(
                    householdId,
                    FirebaseMember(restored.id.toString(), householdId, vm._currentUser.value?.uid ?: "", restored.name, restored.role, restored.avatarColorHex, restored.voiceKeywords, restored.isDefault, restored.sortOrder, false, restored.linkedUserUid)
                )
            }
            vm.showSnackbar(
                Localization.trFormat(
                    vm._appLanguage.value,
                    "Member \"%1\$s\" restored!",
                    "Το μέλος «%1\$s» επανήλθε!",
                    member.name
                )
            )
        }
    }

    fun permanentDeleteMember(member: FamilyMember) {
        if (!vm.hasOwnerPermissions()) return
        val householdId = vm._currentHousehold.value?.id.orEmpty()
        val remainingTrash = vm._deletedMembers.value.filter { it.id != member.id }
        vm._deletedMembers.value = remainingTrash
        persistDeletedMembers(householdId, remainingTrash)
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            if (vm.isCloudSyncActive(householdId)) {
                vm.firestoreSyncRepo.permanentDeleteMemberExact(householdId, member.id.toString(), member.name)
            }
        }
    }

    fun openCategoryDialog(category: ExpenseCategory? = null, categoryType: String = category?.categoryType ?: "EXPENSE") {
        val normalizedType = if (categoryType.equals("INCOME", ignoreCase = true)) "INCOME" else "EXPENSE"
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        if (!vm.hasOwnerPermissions()) {
            vm.showSnackbar(
                Localization.tr(
                    lang,
                    "Only Creators or Editors can manage categories",
                    "Μόνο ο Δημιουργός ή Συντάκτης μπορεί να διαχειριστεί κατηγορίες"
                )
            )
            return
        }
        if (category == null && !vm.isCurrentUserPro()) {
            if (normalizedType == "EXPENSE" && vm._allCategories.value.size >= OikoNomosViewModel.FREE_MAX_EXPENSE_CATEGORIES) {
                vm.showPremiumPaywall("category_limit")
                vm.showSnackbar(
                    Localization.tr(
                        lang,
                        "Free edition allows up to 8 expense categories",
                        "Η δωρεάν έκδοση επιτρέπει έως 8 κατηγορίες εξόδων"
                    )
                )
                return
            }
            if (normalizedType == "INCOME" && vm._incomeCategories.value.size >= OikoNomosViewModel.FREE_MAX_INCOME_CATEGORIES) {
                vm.showPremiumPaywall("income_category_limit")
                vm.showSnackbar(
                    Localization.tr(
                        lang,
                        "Free edition allows up to 5 income categories",
                        "Η δωρεάν έκδοση επιτρέπει έως 5 κατηγορίες εσόδων"
                    )
                )
                return
            }
        }
        vm._editingCategoryType.value = normalizedType
        vm._editingCategory.value = category
        vm._showCategoryDialog.value = true
    }

    fun saveCategory(
        id: Long,
        name: String,
        iconKey: String,
        monthlyBudget: Double,
        colorHex: Long,
        voiceKeywords: String,
        fontColorHex: Long = 0L,
        categoryType: String = vm._editingCategoryType.value
    ) {
        if (!vm.hasOwnerPermissions()) return
        val normalizedType = if (categoryType.equals("INCOME", ignoreCase = true)) "INCOME" else "EXPENSE"
        val isIncome = normalizedType == "INCOME"
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        if (id == 0L && !vm.isCurrentUserPro()) {
            if (!isIncome && vm._allCategories.value.size >= OikoNomosViewModel.FREE_MAX_EXPENSE_CATEGORIES) {
                vm.dismissCategoryDialog()
                vm.showPremiumPaywall("category_limit")
                vm.showSnackbar(
                    Localization.tr(
                        lang,
                        "Free edition allows up to 8 expense categories",
                        "Η δωρεάν έκδοση επιτρέπει έως 8 κατηγορίες εξόδων"
                    )
                )
                return
            }
            if (isIncome && vm._incomeCategories.value.size >= OikoNomosViewModel.FREE_MAX_INCOME_CATEGORIES) {
                vm.dismissCategoryDialog()
                vm.showPremiumPaywall("income_category_limit")
                vm.showSnackbar(
                    Localization.tr(
                        lang,
                        "Free edition allows up to 5 income categories",
                        "Η δωρεάν έκδοση επιτρέπει έως 5 κατηγορίες εσόδων"
                    )
                )
                return
            }
        }
        vm.dismissCategoryDialog()
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            val currentList = if (isIncome) vm._incomeCategories.value else vm._allCategories.value
            val existingById = if (id != 0L) currentList.find { it.id == id } else null
            val sortOrder = existingById?.sortOrder ?: ((currentList.maxOfOrNull { it.sortOrder } ?: -1) + 1)

            val resolvedCategoryId = if (id == 0L) allocateNextSafeCategoryId() else id
            val cat = ExpenseCategory(
                id = resolvedCategoryId,
                name = name.trim(),
                iconKey = iconKey,
                monthlyBudget = if (isIncome) 0.0 else monthlyBudget,
                colorHex = colorHex,
                voiceKeywords = voiceKeywords,
                sortOrder = sortOrder,
                fontColorHex = fontColorHex,
                categoryType = normalizedType
            )
            val savedId = if (id == 0L) {
                vm.repository.insertCategory(cat)
                resolvedCategoryId
            } else {
                vm.repository.updateCategory(cat)
                id
            }
            val finalSaved = cat.copy(id = savedId)
            val user = vm._currentUser.value
            val householdId = vm.getOrEnsureHouseholdId(user)
            if (householdId.isNotBlank()) {
                val savedKey = categoryTrashNameKey(normalizedType, finalSaved.name)
                val remainingTrash = vm._deletedCategories.value.filterNot {
                    it.id == savedId || categoryTrashNameKey(it.categoryType, it.name) == savedKey
                }
                if (remainingTrash.size != vm._deletedCategories.value.size) {
                    vm._deletedCategories.value = remainingTrash
                    persistDeletedCategories(householdId, remainingTrash)
                }
            }
            val updatedList = (currentList.filter { it.id != savedId } + finalSaved)
                .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
            if (isIncome) {
                vm._incomeCategories.value = updatedList
            } else {
                vm._allCategories.value = updatedList
            }

            // Strict active-household scoping: NEVER fan out writes to other households!
            if (vm.isCloudSyncActive(householdId)) {
                val activeHouseholdScope = listOf(householdId).filter { it.isNotBlank() }
                val fbCat = FirebaseCategory(
                    id = finalSaved.id.toString(),
                    householdId = householdId,
                    userId = user?.uid ?: "",
                    name = finalSaved.name,
                    iconKey = finalSaved.iconKey,
                    monthlyBudget = finalSaved.monthlyBudget,
                    colorHex = finalSaved.colorHex,
                    voiceKeywords = finalSaved.voiceKeywords,
                    sortOrder = finalSaved.sortOrder,
                    fontColorHex = finalSaved.fontColorHex,
                    isDeleted = false,
                    categoryType = finalSaved.categoryType
                )
                vm.firestoreSyncRepo.syncAndCleanCategory(activeHouseholdScope, user?.uid ?: "", fbCat, existingById?.name ?: "")
            }

            vm.logHouseholdActivity(
                actionType = if (id == 0L) "CATEGORY_ADDED" else "CATEGORY_UPDATED",
                targetType = "CATEGORY",
                summaryEl = if (id == 0L) "Νέα κατηγορία: ${finalSaved.name}" else "Ενημέρωση κατηγορίας: ${finalSaved.name}",
                summaryEn = if (id == 0L) "New category: ${finalSaved.name}" else "Updated category: ${finalSaved.name}",
                householdIdOverride = householdId
            )
            val snackbarLang = Localization.Language.fromCode(vm._appLanguage.value)
            vm.showSnackbar(
                if (id == 0L) {
                    Localization.trFormat(snackbarLang, "Category \"%1\$s\" created!", "Η κατηγορία «%1\$s» δημιουργήθηκε!", finalSaved.name)
                } else {
                    Localization.trFormat(snackbarLang, "Category \"%1\$s\" updated!", "Η κατηγορία «%1\$s» ενημερώθηκε!", finalSaved.name)
                }
            )
        }
    }

    fun softDeleteCategory(category: ExpenseCategory) {
        if (!vm.hasOwnerPermissions()) {
            vm.showSnackbar(
                Localization.tr(
                    vm._appLanguage.value,
                    "Only Creators or Editors can delete categories",
                    "Μόνο ο Δημιουργός ή Συντάκτης μπορεί να διαγράψει κατηγορίες"
                )
            )
            return
        }
        val householdId = vm._currentHousehold.value?.id.orEmpty()
        if (category.isIncomeCategory) {
            vm._incomeCategories.value = vm._incomeCategories.value.filter { it.id != category.id }
        } else {
            vm._allCategories.value = vm._allCategories.value.filter { it.id != category.id }
        }
        val trash = vm._deletedCategories.value + category
        vm._deletedCategories.value = trash
        persistDeletedCategories(householdId, trash)

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.repository.deleteCategory(category)
            if (vm.isCloudSyncActive(householdId)) {
                vm.firestoreSyncRepo.setCategoryDeleted(
                    householdId = householdId,
                    categoryId = category.id.toString(),
                    categoryName = category.name,
                    isDeleted = true,
                    categoryType = category.categoryType
                )
            }
            vm.showSnackbar(
                Localization.trFormat(
                    vm._appLanguage.value,
                    "Category \"%1\$s\" moved to trash",
                    "Η κατηγορία «%1\$s» μεταφέρθηκε στον κάδο",
                    category.name
                )
            )
        }
    }

    fun restoreCategory(category: ExpenseCategory) {
        if (!vm.hasOwnerPermissions()) return
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        if (!vm.isCurrentUserPro()) {
            if (!category.isIncomeCategory && vm._allCategories.value.size >= OikoNomosViewModel.FREE_MAX_EXPENSE_CATEGORIES) {
                vm.showPremiumPaywall("category_limit")
                vm.showSnackbar(
                    Localization.tr(
                        lang,
                        "Free edition allows up to 8 expense categories",
                        "Η δωρεάν έκδοση επιτρέπει έως 8 κατηγορίες εξόδων"
                    )
                )
                return
            }
            if (category.isIncomeCategory && vm._incomeCategories.value.size >= OikoNomosViewModel.FREE_MAX_INCOME_CATEGORIES) {
                vm.showPremiumPaywall("income_category_limit")
                vm.showSnackbar(
                    Localization.tr(
                        lang,
                        "Free edition allows up to 5 income categories",
                        "Η δωρεάν έκδοση επιτρέπει έως 5 κατηγορίες εσόδων"
                    )
                )
                return
            }
        }
        val householdId = vm._currentHousehold.value?.id.orEmpty()
        val targetKey = categoryTrashNameKey(category.categoryType, category.name)
        val remainingTrash = vm._deletedCategories.value.filterNot {
            it.id == category.id || categoryTrashNameKey(it.categoryType, it.name) == targetKey
        }
        vm._deletedCategories.value = remainingTrash
        persistDeletedCategories(householdId, remainingTrash)

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            val preservedId = if (category.id > 0L) category.id else allocateNextSafeCategoryId()
            val restored = category.copy(id = preservedId)
            vm.repository.insertCategory(restored)
            if (restored.isIncomeCategory) {
                vm._incomeCategories.value = (vm._incomeCategories.value + restored)
                    .distinctBy { it.id }
                    .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
            } else {
                vm._allCategories.value = (vm._allCategories.value + restored)
                    .distinctBy { it.id }
                    .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
            }
            if (vm.isCloudSyncActive(householdId)) {
                val uid = vm._currentUser.value?.uid ?: ""
                vm.firestoreSyncRepo.syncAndCleanCategory(
                    listOf(householdId),
                    uid,
                    FirebaseCategory(
                        id = restored.id.toString(),
                        householdId = householdId,
                        userId = uid,
                        name = restored.name,
                        iconKey = restored.iconKey,
                        monthlyBudget = if (restored.isIncomeCategory) 0.0 else restored.monthlyBudget,
                        colorHex = restored.colorHex,
                        voiceKeywords = restored.voiceKeywords,
                        sortOrder = restored.sortOrder,
                        fontColorHex = restored.fontColorHex,
                        isDeleted = false,
                        categoryType = restored.categoryType
                    )
                )
            }
            vm.showSnackbar(
                Localization.trFormat(
                    vm._appLanguage.value,
                    "Category \"%1\$s\" restored!",
                    "Η κατηγορία «%1\$s» επανήλθε!",
                    category.name
                )
            )
        }
    }

    fun permanentDeleteCategory(category: ExpenseCategory) {
        if (!vm.hasOwnerPermissions()) return
        val householdId = vm._currentHousehold.value?.id.orEmpty()
        val remainingTrash = vm._deletedCategories.value.filter { it.id != category.id }
        vm._deletedCategories.value = remainingTrash
        persistDeletedCategories(householdId, remainingTrash)
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            if (vm.isCloudSyncActive(householdId)) {
                vm.firestoreSyncRepo.permanentDeleteCategoryExact(
                    householdId = householdId,
                    categoryId = category.id.toString(),
                    categoryName = category.name,
                    categoryType = category.categoryType
                )
            }
        }
    }

    fun moveMemberUp(member: FamilyMember) {
        val list = vm._allMembers.value.toMutableList()
        val idx = list.indexOfFirst { it.id == member.id }
        if (idx > 0) {
            val prev = list[idx - 1]
            list[idx - 1] = member
            list[idx] = prev
            val reordered = list.mapIndexed { index, m -> m.copy(sortOrder = index) }
            vm._allMembers.value = reordered
            scheduleMemberReorderSave(reordered)
        }
    }

    fun moveMemberDown(member: FamilyMember) {
        val list = vm._allMembers.value.toMutableList()
        val idx = list.indexOfFirst { it.id == member.id }
        if (idx in 0 until list.lastIndex) {
            val next = list[idx + 1]
            list[idx + 1] = member
            list[idx] = next
            val reordered = list.mapIndexed { index, m -> m.copy(sortOrder = index) }
            vm._allMembers.value = reordered
            scheduleMemberReorderSave(reordered)
        }
    }

    private fun scheduleMemberReorderSave(reordered: List<FamilyMember>) {
        vm.memberReorderJob?.cancel()
        vm.memberReorderJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            delay(400)
            vm.repository.updateMembers(reordered)
            val householdId = vm._currentHousehold.value?.id.orEmpty()
            val uid = vm._currentUser.value?.uid.orEmpty()
            if (vm.isCloudSyncActive(householdId)) {
                val activeHouseholdScope = listOf(householdId).filter { it.isNotBlank() }
                val fbList = reordered.map { m ->
                    FirebaseMember(m.id.toString(), householdId, uid, m.name, m.role, m.avatarColorHex, m.voiceKeywords, m.isDefault, m.sortOrder, false, m.linkedUserUid)
                }
                vm.firestoreSyncRepo.batchUpdateMemberSortOrder(activeHouseholdScope, uid, fbList)
            }
        }
    }

    fun moveCategoryUp(category: ExpenseCategory) {
        val isIncome = category.isIncomeCategory
        val list = (if (isIncome) vm._incomeCategories.value else vm._allCategories.value).toMutableList()
        val idx = list.indexOfFirst { it.id == category.id }
        if (idx > 0) {
            val prev = list[idx - 1]
            list[idx - 1] = category
            list[idx] = prev
            val reordered = list.mapIndexed { index, c -> c.copy(sortOrder = index) }
            if (isIncome) vm._incomeCategories.value = reordered else vm._allCategories.value = reordered
            scheduleCategoryReorderSave(reordered)
        }
    }

    fun moveCategoryDown(category: ExpenseCategory) {
        val isIncome = category.isIncomeCategory
        val list = (if (isIncome) vm._incomeCategories.value else vm._allCategories.value).toMutableList()
        val idx = list.indexOfFirst { it.id == category.id }
        if (idx in 0 until list.lastIndex) {
            val next = list[idx + 1]
            list[idx + 1] = category
            list[idx] = next
            val reordered = list.mapIndexed { index, c -> c.copy(sortOrder = index) }
            if (isIncome) vm._incomeCategories.value = reordered else vm._allCategories.value = reordered
            scheduleCategoryReorderSave(reordered)
        }
    }

    private fun scheduleCategoryReorderSave(reordered: List<ExpenseCategory>) {
        vm.categoryReorderJob?.cancel()
        vm.categoryReorderJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            delay(400)
            vm.repository.updateCategories(reordered)
            val householdId = vm._currentHousehold.value?.id.orEmpty()
            val uid = vm._currentUser.value?.uid.orEmpty()
            if (vm.isCloudSyncActive(householdId)) {
                val activeHouseholdScope = listOf(householdId).filter { it.isNotBlank() }
                val fbList = reordered.map { c ->
                    FirebaseCategory(c.id.toString(), householdId, uid, c.name, c.iconKey, c.monthlyBudget, c.colorHex, c.voiceKeywords, c.sortOrder, c.fontColorHex, false, c.categoryType)
                }
                vm.firestoreSyncRepo.batchUpdateCategorySortOrder(activeHouseholdScope, uid, fbList)
            }
        }
    }

    fun clearCurrentExodologioExpenses() {
        val household = vm._currentHousehold.value
        val uid = vm._currentUser.value?.uid ?: ""
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        if (household != null && !vm.isUserCreatorOfHousehold(household)) {
            vm.showSnackbar(
                Localization.tr(
                    lang,
                    "Only the creator can clear all expenses",
                    "Μόνο ο δημιουργός μπορεί να διαγράψει όλα τα έξοδα"
                )
            )
            return
        }
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.repository.deleteAllExpenses()
            vm._allExpenses.value = emptyList()
            if (household != null && vm.isCloudSyncActive(household.id)) {
                vm.firestoreSyncRepo.clearAllExpenses(household.id, uid)
            }
            vm.showSnackbar(
                Localization.tr(lang, "All expenses cleared", "Όλα τα έξοδα διαγράφηκαν")
            )
        }
    }

    fun clearCurrentHouseholdAllData() {
        val household = vm._currentHousehold.value
        val uid = vm._currentUser.value?.uid ?: vm.auth.currentUser?.uid ?: ""
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        if (household == null || household.id.isBlank()) {
            vm.showSnackbar(
                Localization.tr(lang, "No active household selected", "Δεν βρέθηκε ενεργό εξοδολόγιο")
            )
            return
        }
        if (!vm.isUserCreatorOfHousehold(household)) {
            vm.showSnackbar(
                Localization.tr(
                    lang,
                    "Only the household owner can clear all household data",
                    "Μόνο ο ιδιοκτήτης μπορεί να εκκαθαρίσει όλα τα δεδομένα του εξοδολογίου"
                )
            )
            return
        }
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm._isSyncing.value = true
            try {
                // Cancel scheduled local bill reminders for this household
                val existingRecurring = try {
                    vm.repository.getAllRecurringExpensesList()
                } catch (_: Exception) {
                    emptyList()
                }
                existingRecurring.forEach { rec ->
                    try {
                        BillReminderManager.cancelReminder(vm.getApplication(), rec.id)
                    } catch (_: Exception) {}
                }

                val categoriesToArchive = (vm._allCategories.value + vm._incomeCategories.value).ifEmpty {
                    try { vm.repository.getAllCategoriesList() } catch (_: Exception) { emptyList() }
                }

                val isCloudSync = vm.isCloudSyncActive(household.id)
                // Soft-archive ALL household documents in Firebase Firestore (isDeleted = true + archiveBatchId)
                // so that zero records are lost and the owner can restore them from Firebase if needed.
                val archiveBatchId = if (isCloudSync) {
                    vm.firestoreSyncRepo.archiveAllHouseholdData(household.id, uid)
                } else {
                    ""
                }

                // Move cleared categories into Deleted Categories so the user can restore them
                if (categoriesToArchive.isNotEmpty()) {
                    val mergedDeletedCats = vm._deletedCategories.value.toMutableList()
                    for (cat in categoriesToArchive) {
                        val catKey = categoryTrashNameKey(cat.categoryType, cat.name)
                        if (mergedDeletedCats.none { it.id == cat.id || categoryTrashNameKey(it.categoryType, it.name) == catKey }) {
                            mergedDeletedCats.add(cat)
                        }
                    }
                    vm._deletedCategories.value = mergedDeletedCats
                    persistDeletedCategories(household.id, mergedDeletedCats)
                }

                // Clear local Room cache & in-memory state for this household (without signing out)
                vm.pendingLocalExpenseIds.clear()
                vm.pendingLocalIncomeIds.clear()
                vm.savingsGoalCloudIdByLocalId.clear()
                vm.recurringCloudIdByLocalId.clear()
                vm.pendingLocalSavingsGoals.clear()
                vm.pendingDeletedSavingsGoals.clear()
                vm.inFlightCreateGoalKeys.clear()
                vm.lastHouseholdExpenses = emptyList()
                vm.lastHouseholdIncomes = emptyList()
                vm.lastHouseholdMembers = emptyList()
                vm.lastHouseholdCategories = emptyList()
                vm.lastHouseholdSavingsGoals = emptyList()
                vm._allExpenses.value = emptyList()
                vm._allIncomes.value = emptyList()
                vm._allMembers.value = emptyList()
                vm._allCategories.value = emptyList()
                vm._incomeCategories.value = emptyList()
                vm._allSavingsGoals.value = emptyList()
                vm._pendingUndoDeletion.value = null
                vm.undoCountdownJob?.cancel()
                vm.repository.clearAllData()

                if (isCloudSync) {
                    // Log activity for household audit trail
                    vm.logHouseholdActivity(
                        actionType = "HOUSEHOLD_CLEARED",
                        targetType = "HOUSEHOLD",
                        summaryEl = "Εκκαθαρίστηκαν όλα τα δεδομένα του εξοδολογίου (αντίγραφο στο Firebase: ${archiveBatchId.take(8)})",
                        summaryEn = "Cleared all household data (archived in Firebase: ${archiveBatchId.take(8)})",
                        amount = 0.0
                    )

                    vm.showSnackbar(
                        Localization.tr(
                            lang,
                            "Household data cleared (safely archived in Firebase)",
                            "Τα δεδομένα του εξοδολογίου εκκαθαρίστηκαν (διατηρούνται στο Firebase)"
                        )
                    )
                } else {
                    vm.clearLocalGuestVault()
                    vm.showSnackbar(
                        Localization.tr(lang, "All expenses cleared", "Όλα τα έξοδα διαγράφηκαν")
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                vm.showSnackbar(
                    Localization.trFormat(
                        lang,
                        "Could not clear household data: %1\$s",
                        "Αποτυχία εκκαθάρισης δεδομένων εξοδολογίου (%1\$s)",
                        e.message ?: Localization.tr(lang, "Error", "Σφάλμα")
                    )
                )
            } finally {
                vm._isSyncing.value = false
            }
        }
    }

    companion object {
        private const val PREF_GUEST_PLAY_TOKENS = "guest_owned_play_purchase_tokens"

        internal fun hasActivePlayProEntitlement(
            currentUid: String?,
            activePurchases: List<com.example.billing.BillingManager.PlayPurchaseEntitlement>,
            guestOwnedTokens: Set<String> = emptySet()
        ): Boolean {
            if (currentUid.isNullOrBlank()) return false
            val isGuest = currentUid == OikoNomosViewModel.LOCAL_GUEST_UID
            return activePurchases.any { purchase ->
                if (!com.example.billing.BillingManager.isProProduct(purchase.productIds)) {
                    return@any false
                }
                if (isGuest) {
                    purchase.obfuscatedAccountId == OikoNomosViewModel.LOCAL_GUEST_UID ||
                        (purchase.purchaseToken.isNotBlank() && guestOwnedTokens.contains(purchase.purchaseToken))
                } else {
                    true
                }
            }
        }
    }

    fun onPlayPurchasesUpdated(
        purchases: List<com.example.billing.BillingManager.PlayPurchaseEntitlement>,
        isFreshPurchase: Boolean
    ) {
        vm.activePlayPurchases = purchases
        if (isFreshPurchase && vm.isGuestMode()) {
            val freshGuestTokens = purchases
                .filter { com.example.billing.BillingManager.isProProduct(it.productIds) && it.purchaseToken.isNotBlank() }
                .filter { it.obfuscatedAccountId.isNullOrBlank() || it.obfuscatedAccountId == OikoNomosViewModel.LOCAL_GUEST_UID }
                .map { it.purchaseToken }
                .toSet()
            if (freshGuestTokens.isNotEmpty()) {
                val existing = vm.prefs.getStringSet(PREF_GUEST_PLAY_TOKENS, emptySet()).orEmpty()
                vm.prefs.edit().putStringSet(PREF_GUEST_PLAY_TOKENS, existing + freshGuestTokens).apply()
            }
        }
        recomputeProEntitlement(allowWelcomeSnackbar = isFreshPurchase)
    }

    fun onPlayItemAlreadyOwned() {
        if (vm.isGuestMode() && !vm._isProUser.value) {
            val hasCloudBoundPro = vm.activePlayPurchases.any { purchase ->
                com.example.billing.BillingManager.isProProduct(purchase.productIds) &&
                    purchase.obfuscatedAccountId != OikoNomosViewModel.LOCAL_GUEST_UID
            }
            if (hasCloudBoundPro) {
                vm.showSnackbar(
                    Localization.tr(
                        vm._appLanguage.value,
                        "Your Google Play account already has an active Finsay Pro plan linked to an account. Sign in to use it.",
                        "Ο λογαριασμός σας στο Google Play διαθέτει ήδη ενεργό Finsay Pro. Συνδεθείτε στον λογαριασμό σας για να το χρησιμοποιήσετε."
                    )
                )
            }
        }
    }

    fun recomputeProEntitlement(allowWelcomeSnackbar: Boolean = false) {
        val currentUid = vm._currentUser.value?.uid ?: vm.auth.currentUser?.uid
        val effectiveUid = currentUid?.takeIf { it.isNotBlank() } ?: OikoNomosViewModel.LOCAL_GUEST_UID
        val guestTokens = if (effectiveUid == OikoNomosViewModel.LOCAL_GUEST_UID) {
            vm.prefs.getStringSet(PREF_GUEST_PLAY_TOKENS, emptySet()).orEmpty()
        } else {
            emptySet()
        }

        val profilePro = if (!currentUid.isNullOrBlank()) {
            vm._userProfile.value
                ?.takeIf { it.uid == currentUid }
                ?.isPremium == true
        } else {
            false
        }

        val playProForCurrentUser = hasActivePlayProEntitlement(
            currentUid = effectiveUid,
            activePurchases = vm.activePlayPurchases,
            guestOwnedTokens = guestTokens
        )

        val hasPersonalPro = profilePro || playProForCurrentUser
        val entitlement = ProEntitlementHelper.evaluateEntitlement(
            currentUid = effectiveUid,
            hasPersonalPro = hasPersonalPro,
            currentHousehold = vm._currentHousehold.value
        )
        val shouldBePro = entitlement.isEffectivePro
        val wasPro = vm._isProUser.value
        val hadPaywallOpen = vm._premiumPaywallReason.value != null
        vm._isPersonalProUser.value = entitlement.hasPersonalPro
        vm._isSharedHouseholdProActive.value = entitlement.hasSharedHouseholdPro
        vm._isProUser.value = shouldBePro
        vm.syncBankCatcherProEntitlement()
        if (shouldBePro) {
            vm._premiumPaywallReason.value = null
            if (!wasPro && allowWelcomeSnackbar && hadPaywallOpen) {
                vm.showSnackbar(
                    Localization.tr(vm._appLanguage.value, "🎉 Welcome to Finsay Pro!", "🎉 Καλώς ήρθατε στο Finsay Pro!")
                )
            }
        }
    }

    fun onPurchasePending() {
        vm.showSnackbar(
            Localization.tr(
                vm._appLanguage.value,
                "Your payment is pending confirmation from Google Play. Pro features will unlock automatically once approved.",
                "Η πληρωμή σας εκκρεμεί επιβεβαίωσης από το Google Play. Οι λειτουργίες Pro θα ξεκλειδωθούν αυτόματα μόλις εγκριθεί."
            )
        )
    }

    fun setThemeMode(mode: String, syncToCloud: Boolean = true) {
        vm._themeMode.value = mode
        vm.prefs.edit().putString("theme_mode", mode).apply()
        val uid = vm._currentUser.value?.uid
        if (syncToCloud && uid != null) {
            vm._userProfile.value = vm._userProfile.value?.copy(themeMode = mode)
            vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
                vm.firestoreSyncRepo.updateUserProfilePreferences(uid, themeMode = mode)
            }
        }
    }

    fun setAppLanguage(lang: String, syncToCloud: Boolean = true) {
        val resolved = Localization.Language.fromCode(lang)
        vm._appLanguage.value = resolved.code
        vm.prefs.edit()
            .putString("app_language", resolved.code)
            .apply()
        try {
            vm.auth.setLanguageCode(resolved.firebaseCode)
        } catch (_: Throwable) {}
        val uid = vm._currentUser.value?.uid ?: vm.auth.currentUser?.uid
        if (uid != null && syncToCloud) {
            vm._userProfile.value = vm._userProfile.value?.copy(appLanguage = resolved.code)
            vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
                vm.firestoreSyncRepo.updateUserProfilePreferences(uid, appLanguage = resolved.code)
            }
        }
    }

    fun setMemberFilter(memberId: Long?) {
        vm._activeSpecialFilter.value = null
        vm._selectedMemberFilter.value = memberId
    }

    fun setCategoryFilter(categoryId: Long?) {
        vm._activeSpecialFilter.value = null
        vm._selectedCategoryFilter.value = categoryId
    }

    fun clearSpecialDrillDownFilter() {
        vm._activeSpecialFilter.value = null
        vm._selectedMemberFilter.value = null
        vm._selectedCategoryFilter.value = null
        vm._searchQuery.value = ""
    }

    fun applyHomeDrillDown(request: HomeDrillDownRequest) {
        vm._homeSelectedMonthKey.value = request.periodKey
        vm._homeSelectedTypeFilter.value = request.typeFilter
        vm._selectedMemberFilter.value = request.memberId
        vm._selectedCategoryFilter.value = request.categoryId
        vm._searchQuery.value = request.searchQuery
        vm._activeSpecialFilter.value = request.specialFilter ?: AnalyticsSpecialFilter()
            .takeIf { request.memberId != null || request.categoryId != null }
        vm._homeDrillDownScrollTrigger.value = vm._homeDrillDownScrollTrigger.value + 1
    }

    fun toggleDailyReminder(enabled: Boolean) {
        DailyReminderManager.setReminderEnabled(vm.getApplication(), enabled)
        vm._dailyReminderEnabled.value = enabled
        val uid = vm._currentUser.value?.uid
        if (uid != null) {
            vm._userProfile.value = vm._userProfile.value?.copy(reminderEnabled = enabled)
            vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
                vm.firestoreSyncRepo.updateUserProfilePreferences(uid, reminderEnabled = enabled)
            }
        }
    }

    fun setDailyReminderTime(hour: Int, minute: Int) {
        DailyReminderManager.setReminderTime(vm.getApplication(), hour, minute)
        vm._dailyReminderHour.value = hour
        vm._dailyReminderMinute.value = minute
        val uid = vm._currentUser.value?.uid
        if (uid != null) {
            vm._userProfile.value = vm._userProfile.value?.copy(reminderHour = hour, reminderMinute = minute)
            vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
                vm.firestoreSyncRepo.updateUserProfilePreferences(uid, reminderHour = hour, reminderMinute = minute)
            }
        }
    }

    fun toggleBankAutoCatcher(enabled: Boolean) {
        if (enabled && !vm.isCurrentUserPro()) {
            BankNotificationSystemManager.setProEntitled(vm.getApplication(), false)
            BankNotificationSystemManager.setAutoCatcherEnabled(vm.getApplication(), false)
            vm._bankAutoCatcherEnabled.value = false
            com.example.service.BankNotificationListenerService.requestUnbindIfActive()
            vm.showPremiumPaywall("bank_auto_catcher")
            return
        }
        BankNotificationSystemManager.setProEntitled(vm.getApplication(), vm.isCurrentUserPro())
        BankNotificationSystemManager.setAutoCatcherEnabled(vm.getApplication(), enabled)
        val active = enabled && vm.isCurrentUserPro()
        vm._bankAutoCatcherEnabled.value = active
        if (active) {
            com.example.service.BankNotificationListenerService.requestRebindIfPossible(vm.getApplication())
        } else {
            com.example.service.BankNotificationListenerService.requestUnbindIfActive()
        }
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        vm.showSnackbar(
            if (enabled) {
                Localization.tr(lang, "Automatic bank notifications enabled", "Ενεργοποιήθηκαν οι αυτόματες τραπεζικές ειδοποιήσεις")
            } else {
                Localization.tr(lang, "Automatic bank notifications paused", "Απενεργοποιήθηκαν οι αυτόματες τραπεζικές ειδοποιήσεις")
            }
        )
    }
}
