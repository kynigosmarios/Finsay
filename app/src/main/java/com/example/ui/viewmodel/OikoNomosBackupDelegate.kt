package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SavingsGoal
import com.example.data.model.FirebaseCategory
import com.example.data.model.FirebaseExpense
import com.example.data.model.FirebaseIncome
import com.example.data.model.FirebaseMember
import com.example.data.model.FirebaseRecurringExpense
import com.example.data.model.FirebaseSavingsGoal
import com.example.reminder.BillReminderManager
import com.example.util.CurrencyFormatter
import com.example.util.LocalBackupManager
import com.example.util.Localization
import com.example.util.StartupSafety
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class OikoNomosBackupDelegate(
    private val vm: OikoNomosViewModel,
    private val structureDelegate: OikoNomosStructureDelegate
) {
    private val tag = "OikoNomosBackup"

    fun exportBackupToUri(uri: Uri) {
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm._isSyncing.value = true
            try {
                val household = vm._currentHousehold.value
                val hid = household?.id.orEmpty()
                val uid = vm._currentUser.value?.uid ?: OikoNomosViewModel.LOCAL_GUEST_UID
                val defaultPayersCsv = if (hid.isNotBlank()) {
                    vm.getLocalDefaultPayersCsv(hid, uid)
                        ?: household?.memberDefaultPayers?.get(uid).orEmpty()
                } else {
                    ""
                }

                val payload = withContext(Dispatchers.IO) {
                    val members = vm.repository.getAllMembersList()
                    val categories = vm.repository.getAllCategoriesList()
                    val expenses = vm.repository.getAllExpensesList()
                    val incomes = vm.repository.getAllIncomesList()
                    val recurring = vm.repository.getAllRecurringExpensesList()
                    val goals = vm.repository.getAllSavingsGoalsList()

                    LocalBackupManager.FinsayBackupPayload(
                        schemaVersion = LocalBackupManager.CURRENT_SCHEMA_VERSION,
                        exportedAt = System.currentTimeMillis(),
                        householdName = household?.name.orEmpty(),
                        currencyCode = household?.currencyCode?.takeIf { it.isNotBlank() }
                            ?: vm.prefs.getString("currency_code", CurrencyFormatter.DEFAULT_CURRENCY_CODE)
                            ?: CurrencyFormatter.DEFAULT_CURRENCY_CODE,
                        defaultPayersCsv = defaultPayersCsv,
                        members = members,
                        categories = categories,
                        expenses = expenses,
                        incomes = incomes,
                        recurringExpenses = recurring,
                        savingsGoals = goals,
                        deletedMembers = vm._deletedMembers.value,
                        deletedCategories = vm._deletedCategories.value
                    )
                }

                val json = withContext(Dispatchers.Default) {
                    LocalBackupManager.serializeToJson(payload)
                }

                withContext(Dispatchers.IO) {
                    val resolver = vm.getApplication<android.app.Application>().contentResolver
                    val outStream = resolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Cannot open backup destination")
                    outStream.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    }
                }

                vm.showSnackbar(
                    Localization.tr(lang, "Backup saved successfully!", "Το αντίγραφο ασφαλείας αποθηκεύτηκε επιτυχώς!")
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "exportBackupToUri failed: ${e.message}")
                vm.showSnackbar(
                    Localization.tr(lang, "Backup export failed", "Αποτυχία εξαγωγής αντιγράφου ασφαλείας")
                )
            } finally {
                vm._isSyncing.value = false
            }
        }
    }

    fun inspectBackupUri(
        uri: Uri,
        onResult: (Result<LocalBackupManager.FinsayBackupPayload>) -> Unit
    ) {
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            val result = withContext(Dispatchers.IO) {
                try {
                    val resolver = vm.getApplication<android.app.Application>().contentResolver
                    val input = resolver.openInputStream(uri)
                        ?: return@withContext Result.failure<LocalBackupManager.FinsayBackupPayload>(
                            IllegalStateException("Cannot open selected file")
                        )
                    val bytes = input.use { stream ->
                        val buffer = ByteArray(8192)
                        val out = ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val read = stream.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > LocalBackupManager.MAX_BACKUP_BYTES) {
                                return@withContext Result.failure<LocalBackupManager.FinsayBackupPayload>(
                                    IllegalArgumentException("Backup file too large")
                                )
                            }
                            out.write(buffer, 0, read)
                        }
                        out.toByteArray()
                    }
                    LocalBackupManager.parseFromJson(String(bytes, Charsets.UTF_8))
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
            onResult(result)
        }
    }

    fun restoreBackupPayload(payload: LocalBackupManager.FinsayBackupPayload) {
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        val household = vm._currentHousehold.value
        val user = vm._currentUser.value
        val uid = user?.uid ?: OikoNomosViewModel.LOCAL_GUEST_UID

        if (household != null && !vm.isUserCreatorOfHousehold(household)) {
            vm.showSnackbar(
                Localization.tr(
                    lang,
                    "Only the household owner can restore a backup",
                    "Μόνο ο ιδιοκτήτης μπορεί να κάνει επαναφορά αντιγράφου"
                )
            )
            return
        }

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm._isSyncing.value = true
            try {
                // Cancel currently scheduled bill reminders before replacing recurring entries
                val existingRecurring = try {
                    withContext(Dispatchers.IO) { vm.repository.getAllRecurringExpensesList() }
                } catch (_: Exception) {
                    emptyList()
                }
                existingRecurring.forEach { rec ->
                    try { BillReminderManager.cancelReminder(vm.getApplication(), rec.id) } catch (_: Exception) {}
                }

                val restoredMembers = payload.members
                    .sortedWith(compareBy<FamilyMember> { it.sortOrder }.thenBy { it.id })
                val restoredCategories = payload.categories
                    .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
                val restoredExpenses = StartupSafety.deduplicateExpenseIds(payload.expenses)
                    .sortedByDescending { it.timestamp }
                val restoredIncomes = payload.incomes.sortedByDescending { it.timestamp }
                val restoredRecurring = payload.recurringExpenses
                val restoredGoals = payload.savingsGoals
                    .sortedWith(compareBy<SavingsGoal> { it.title.trim().lowercase() }.thenBy { it.id })

                withContext(Dispatchers.IO) {
                    vm.repository.clearAllData()
                    if (restoredMembers.isNotEmpty()) vm.repository.insertMembers(restoredMembers)
                    if (restoredCategories.isNotEmpty()) vm.repository.insertCategories(restoredCategories)
                    if (restoredExpenses.isNotEmpty()) vm.repository.insertExpenses(restoredExpenses)
                    if (restoredIncomes.isNotEmpty()) vm.repository.insertIncomes(restoredIncomes)
                    if (restoredRecurring.isNotEmpty()) vm.repository.insertRecurringExpenses(restoredRecurring)
                    if (restoredGoals.isNotEmpty()) vm.repository.insertSavingsGoals(restoredGoals)
                }

                // Refresh authoritative Room lists so auto-generated IDs (if any were 0) are exact
                val finalMembers = withContext(Dispatchers.IO) { vm.repository.getAllMembersList() }
                    .sortedWith(compareBy<FamilyMember> { it.sortOrder }.thenBy { it.id })
                val finalCategories = withContext(Dispatchers.IO) { vm.repository.getAllCategoriesList() }
                    .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
                val finalExpenses = StartupSafety.deduplicateExpenseIds(
                    withContext(Dispatchers.IO) { vm.repository.getAllExpensesList() }
                ).sortedByDescending { it.timestamp }
                val finalIncomes = withContext(Dispatchers.IO) { vm.repository.getAllIncomesList() }
                    .sortedByDescending { it.timestamp }
                val finalRecurring = withContext(Dispatchers.IO) { vm.repository.getAllRecurringExpensesList() }
                val finalGoals = withContext(Dispatchers.IO) { vm.repository.getAllSavingsGoalsList() }
                    .sortedWith(compareBy<SavingsGoal> { it.title.trim().lowercase() }.thenBy { it.id })

                vm._allMembers.value = finalMembers
                vm._allCategories.value = finalCategories.filter { !it.isIncomeCategory }
                vm._incomeCategories.value = finalCategories.filter { it.isIncomeCategory }
                vm._allExpenses.value = finalExpenses
                vm._allIncomes.value = finalIncomes
                vm._allSavingsGoals.value = finalGoals
                vm._deletedMembers.value = payload.deletedMembers
                vm._deletedCategories.value = payload.deletedCategories
                vm._pendingUndoDeletion.value = null
                vm.undoCountdownJob?.cancel()

                // Reschedule active bill reminders
                finalRecurring.filter { it.isActive }.forEach { rec ->
                    try { BillReminderManager.scheduleReminder(vm.getApplication(), rec) } catch (_: Exception) {}
                }

                val hid = household?.id?.takeIf { it.isNotBlank() } ?: OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID
                structureDelegate.persistDeletedMembers(hid, payload.deletedMembers)
                structureDelegate.persistDeletedCategories(hid, payload.deletedCategories)

                val resolvedName = payload.householdName.trim().ifBlank { household?.name.orEmpty() }
                val resolvedCurrency = payload.currencyCode.trim().ifBlank {
                    household?.currencyCode ?: CurrencyFormatter.DEFAULT_CURRENCY_CODE
                }
                val isGuestRestore = hid == OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID || user == null
                val prefEditor = vm.prefs.edit()
                    .putString("currency_code", resolvedCurrency)
                    .putString("currency_symbol", CurrencyFormatter.symbolForCode(resolvedCurrency))
                if (resolvedName.isNotBlank()) {
                    prefEditor.putString("household_name_$hid", resolvedName)
                }
                if (isGuestRestore) {
                    prefEditor
                        .putBoolean("local_guest_seeded_v1", true)
                        .putString(com.example.util.SessionIsolationGuard.PREF_GUEST_CURRENCY_CODE, resolvedCurrency)
                }
                prefEditor.apply()

                if (payload.defaultPayersCsv.isNotBlank()) {
                    vm.prefs.edit().putString("default_payers_v2_${hid}_${uid}", payload.defaultPayersCsv).apply()
                    vm._localDefaultPayersOverride.value = vm._localDefaultPayersOverride.value +
                        ("$hid|$uid" to payload.defaultPayersCsv)
                }
                if (isGuestRestore) {
                    vm.snapshotGuestRoomToVaultIfOwned()
                }

                if (household != null) {
                    val updatedHousehold = household.copy(
                        name = resolvedName.ifBlank { household.name },
                        currencyCode = resolvedCurrency,
                        memberDefaultPayers = if (payload.defaultPayersCsv.isNotBlank()) {
                            household.memberDefaultPayers + (uid to payload.defaultPayersCsv)
                        } else {
                            household.memberDefaultPayers
                        }
                    )
                    vm._currentHousehold.value = updatedHousehold
                    vm._userHouseholds.value = vm._userHouseholds.value.map {
                        if (it.id == updatedHousehold.id) updatedHousehold else it
                    }
                    vm.syncCurrencyFromHousehold(updatedHousehold)
                }

                // If signed in with active Cloud Sync, also sync restored data into the active cloud household
                if (user != null && vm.isCloudSyncActive(hid)) {
                    try {
                        vm.firestoreSyncRepo.archiveAllHouseholdData(hid, user.uid)
                    } catch (e: Exception) {
                        Log.w(tag, "Cloud pre-restore archive warning: ${e.message}")
                    }
                    val actorName = user.displayName?.ifBlank { null } ?: user.email?.substringBefore("@").orEmpty()
                    if (resolvedName.isNotBlank()) {
                        try { vm.firestoreSyncRepo.renameHousehold(hid, resolvedName) } catch (_: Exception) {}
                    }
                    try { vm.firestoreSyncRepo.updateHouseholdCurrency(hid, resolvedCurrency) } catch (_: Exception) {}
                    finalMembers.forEach { member ->
                        try {
                            vm.firestoreSyncRepo.syncMember(
                                hid,
                                FirebaseMember(
                                    id = member.id.toString(),
                                    householdId = hid,
                                    userId = user.uid,
                                    name = member.name,
                                    role = member.role,
                                    avatarColorHex = member.avatarColorHex,
                                    voiceKeywords = member.voiceKeywords,
                                    isDefault = member.isDefault,
                                    sortOrder = member.sortOrder,
                                    isDeleted = false,
                                    linkedUserUid = member.linkedUserUid
                                )
                            )
                        } catch (_: Exception) {}
                    }
                    finalCategories.forEach { cat ->
                        try {
                            vm.firestoreSyncRepo.syncCategory(
                                hid,
                                FirebaseCategory(
                                    id = cat.id.toString(),
                                    householdId = hid,
                                    userId = user.uid,
                                    name = cat.name,
                                    iconKey = cat.iconKey,
                                    monthlyBudget = cat.monthlyBudget,
                                    colorHex = cat.colorHex,
                                    voiceKeywords = cat.voiceKeywords,
                                    sortOrder = cat.sortOrder,
                                    fontColorHex = cat.fontColorHex,
                                    isDeleted = false,
                                    categoryType = cat.categoryType
                                )
                            )
                        } catch (_: Exception) {}
                    }
                    finalExpenses.forEach { exp ->
                        val cloudId = exp.cloudId.ifBlank { "exp_${exp.id}_${UUID.randomUUID().toString().take(8)}" }
                        try {
                            vm.firestoreSyncRepo.syncExpense(
                                FirebaseExpense(
                                    id = cloudId,
                                    householdId = hid,
                                    title = exp.title,
                                    amount = exp.amount,
                                    categoryId = exp.categoryId,
                                    categoryName = exp.categoryName,
                                    timestamp = exp.timestamp,
                                    splitType = exp.splitType,
                                    memberIdsCsv = exp.memberIdsCsv,
                                    memberNamesDisplay = exp.memberNamesDisplay,
                                    note = exp.note,
                                    payerMemberId = exp.payerMemberId,
                                    payerMemberName = exp.payerMemberName,
                                    payerMemberIdsCsv = exp.payerMemberIdsCsv,
                                    payerAmountsCsv = exp.payerAmountsCsv,
                                    createdByUid = user.uid,
                                    createdByName = actorName
                                )
                            )
                        } catch (_: Exception) {}
                    }
                    finalIncomes.forEach { inc ->
                        val cloudId = inc.cloudId.ifBlank { "inc_${inc.id}_${UUID.randomUUID().toString().take(8)}" }
                        try {
                            vm.firestoreSyncRepo.syncIncome(
                                FirebaseIncome(
                                    id = cloudId,
                                    householdId = hid,
                                    title = inc.title,
                                    amount = inc.amount,
                                    category = inc.category,
                                    timestamp = inc.timestamp,
                                    memberId = inc.memberId,
                                    memberName = inc.memberName,
                                    note = inc.note,
                                    linkedExpenseCategoryId = inc.linkedExpenseCategoryId,
                                    linkedExpenseCategoryName = inc.linkedExpenseCategoryName,
                                    createdByUid = user.uid
                                )
                            )
                        } catch (_: Exception) {}
                    }
                    finalGoals.forEach { goal ->
                        val cloudId = if (goal.id > 0L) goal.id.toString() else UUID.randomUUID().toString()
                        try {
                            vm.firestoreSyncRepo.syncSavingsGoal(
                                hid,
                                FirebaseSavingsGoal(
                                    id = cloudId,
                                    householdId = hid,
                                    userId = user.uid,
                                    title = goal.title,
                                    targetAmount = goal.targetAmount,
                                    currentAmount = goal.currentAmount,
                                    deadlineDate = goal.deadlineDate,
                                    iconKey = goal.iconKey,
                                    colorHex = goal.colorHex,
                                    note = goal.note
                                )
                            )
                        } catch (_: Exception) {}
                    }
                    finalRecurring.forEach { rec ->
                        val cloudId = if (rec.id > 0L) rec.id.toString() else UUID.randomUUID().toString()
                        try {
                            vm.firestoreSyncRepo.syncRecurringExpense(
                                hid,
                                FirebaseRecurringExpense(
                                    id = cloudId,
                                    householdId = hid,
                                    userId = user.uid,
                                    title = rec.title,
                                    amount = rec.amount,
                                    categoryId = rec.categoryId,
                                    categoryName = rec.categoryName,
                                    frequency = rec.frequency,
                                    dayOfMonth = rec.dayOfMonth,
                                    reminderHour = rec.reminderHour,
                                    reminderMinute = rec.reminderMinute,
                                    splitType = rec.splitType,
                                    memberIdsCsv = rec.memberIdsCsv,
                                    memberNamesDisplay = rec.memberNamesDisplay,
                                    note = rec.note,
                                    isActive = rec.isActive,
                                    lastGeneratedMonth = rec.lastGeneratedMonth,
                                    payerMemberId = rec.payerMemberId,
                                    payerMemberName = rec.payerMemberName,
                                    payerMemberIdsCsv = rec.payerMemberIdsCsv,
                                    payerAmountsCsv = rec.payerAmountsCsv,
                                    anchorMonth = rec.anchorMonth
                                )
                            )
                        } catch (_: Exception) {}
                    }
                }

                vm.showSnackbar(
                    Localization.tr(lang, "Backup restored successfully!", "Η επαναφορά ολοκληρώθηκε επιτυχώς!")
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "restoreBackupPayload failed: ${e.message}")
                vm.showSnackbar(
                    Localization.tr(lang, "Invalid backup file", "Μη έγκυρο αρχείο αντιγράφου ασφαλείας")
                )
            } finally {
                vm._isSyncing.value = false
            }
        }
    }
}
