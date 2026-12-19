package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.isSettlement
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SavingsGoal
import com.example.data.model.FirebaseCategory
import com.example.data.model.FirebaseExpense
import com.example.data.model.FirebaseHouseholdActivity
import com.example.data.model.FirebaseIncome
import com.example.data.model.FirebaseMember
import com.example.data.model.FirebaseMonthlyTotal
import com.example.data.model.FirebaseRecurringExpense
import com.example.data.model.FirebaseSavingsGoal
import com.example.data.model.Household
import com.example.data.model.HouseholdRole
import com.example.data.model.UserProfile
import com.example.data.repository.FirestoreTransactionsDelegate
import com.example.reminder.BillReminderManager
import com.example.util.CurrencyFormatter
import com.example.util.HouseholdActivityNotificationManager
import com.example.util.Localization
import com.example.util.RecurringExpenseAutoProcessor
import com.example.util.StartupSafety
import com.example.util.TelemetryHelper
import com.example.util.LocalBackupManager
import com.example.util.SessionIsolationGuard
import com.google.firebase.auth.FirebaseUser
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class OikoNomosSyncDelegate(
    private val vm: OikoNomosViewModel
) {
    private val tag = "OikoNomosSync"

    @Volatile
    private var observedInitialExpenses = false

    @Volatile
    private var observedInitialIncomes = false

    @Volatile
    private var pendingOnboardingCandidateUid: String? = null

    private var backgroundPauseJob: Job? = null

    companion object {
        private const val MIGRATION_FILE_PREFIX = "pending_guest_migration_"
        private const val BACKGROUND_LISTENER_GRACE_MS = 15_000L

        private val DEFAULT_MEMBER_NAMES = setOf(
            "User", "Χρήστης", "Usuario", "Utilisateur", "Benutzer",
            "Utente", "Utilizador", "Gebruiker", "Użytkownik", "Utilizator"
        )

        internal fun hasMeaningfulLocalGuestData(
            isLocalGuestContext: Boolean,
            expensesCount: Int,
            incomesCount: Int,
            goalsCount: Int,
            recurringCount: Int,
            members: List<FamilyMember>,
            savedGuestHouseholdName: String,
            defaultLocalizedHouseholdNames: Set<String>
        ): Boolean {
            if (!isLocalGuestContext) return false
            if (expensesCount > 0 || incomesCount > 0 || goalsCount > 0 || recurringCount > 0) return true
            if (members.size > 1) return true
            val trimmedHouseholdName = savedGuestHouseholdName.trim()
            if (trimmedHouseholdName.isNotBlank() &&
                defaultLocalizedHouseholdNames.none { it.equals(trimmedHouseholdName, ignoreCase = true) }
            ) {
                return true
            }
            if (members.size == 1) {
                val memberName = members.first().name.trim()
                if (memberName.isNotBlank() && DEFAULT_MEMBER_NAMES.none { it.equals(memberName, ignoreCase = true) }) {
                    return true
                }
            }
            return false
        }

        internal fun migrationFileForUid(filesDir: File, uid: String): File {
            val safeUid = uid.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            return File(filesDir, "$MIGRATION_FILE_PREFIX$safeUid.json")
        }
    }

    private data class GuestMigrationSnapshot(
        val targetUid: String,
        val householdName: String,
        val currencyCode: String,
        val defaultPayersCsv: String,
        val members: List<FamilyMember>,
        val categories: List<ExpenseCategory>,
        val expenses: List<Expense>,
        val incomes: List<Income>,
        val savingsGoals: List<SavingsGoal>,
        val recurringExpenses: List<RecurringExpense>
    )

    @Volatile
    private var pendingGuestMigration: GuestMigrationSnapshot? = null
    private var localGuestInitJob: Job? = null

    private fun appFilesDir(): File = vm.getApplication<android.app.Application>().filesDir

    /**
     * Captures the currently mounted Room tables + guest metadata into the isolated
     * Local Guest Vault file. Caller MUST hold [vm.storageMutex] and have verified Room
     * is exclusively owned by [OikoNomosViewModel.LOCAL_GUEST_UID].
     */
    internal suspend fun writeCurrentRoomSnapshotToGuestVaultUnlocked() {
        try {
            val guestHid = OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID
            val guestUid = OikoNomosViewModel.LOCAL_GUEST_UID
            val members = vm.repository.getAllMembersList()
            val categories = vm.repository.getAllCategoriesList()
            val expenses = vm.repository.getAllExpensesList()
            val incomes = vm.repository.getAllIncomesList()
            val recurring = vm.repository.getAllRecurringExpensesList()
            val goals = vm.repository.getAllSavingsGoalsList()
            val savedName = vm.prefs.getString("household_name_$guestHid", "").orEmpty()
            val savedCurrency = vm.prefs.getString(SessionIsolationGuard.PREF_GUEST_CURRENCY_CODE, null)
                ?.takeIf { it.isNotBlank() } ?: CurrencyFormatter.DEFAULT_CURRENCY_CODE
            val savedDefaultPayers = vm.getLocalDefaultPayersCsv(guestHid, guestUid).orEmpty()

            val payload = LocalBackupManager.FinsayBackupPayload(
                householdName = savedName,
                currencyCode = savedCurrency,
                defaultPayersCsv = savedDefaultPayers,
                members = members,
                categories = categories,
                expenses = expenses,
                incomes = incomes,
                recurringExpenses = recurring,
                savingsGoals = goals,
                deletedMembers = vm._deletedMembers.value,
                deletedCategories = vm._deletedCategories.value
            )
            val json = LocalBackupManager.serializeToJson(payload)
            SessionIsolationGuard.LocalGuestVaultStorage.writeAtomic(appFilesDir(), json)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(tag, "writeCurrentRoomSnapshotToGuestVaultUnlocked warning: ${e.message}")
        }
    }

    /**
     * Safely persists Local Guest Room data to the isolated Guest Vault if and only if
     * Room is currently owned by Guest and no Firebase cloud user is active.
     */
    suspend fun snapshotGuestRoomToVaultIfOwned() {
        val allowed = SessionIsolationGuard.shouldSnapshotRoomToGuestVault(
            roomOwnerUid = vm.getRoomOwnerUid(),
            firebaseCurrentUid = vm.auth.currentUser?.uid ?: vm._currentUser.value?.uid,
            currentHouseholdId = vm._currentHousehold.value?.id
        )
        if (!allowed) return
        withContext(Dispatchers.IO) {
            vm.storageMutex.withLock {
                val stillAllowed = SessionIsolationGuard.shouldSnapshotRoomToGuestVault(
                    roomOwnerUid = vm.getRoomOwnerUid(),
                    firebaseCurrentUid = vm.auth.currentUser?.uid ?: vm._currentUser.value?.uid,
                    currentHouseholdId = vm._currentHousehold.value?.id
                )
                if (!stillAllowed) return@withLock
                writeCurrentRoomSnapshotToGuestVaultUnlocked()
            }
        }
    }

    fun snapshotGuestRoomToVaultAsync() {
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            snapshotGuestRoomToVaultIfOwned()
        }
    }

    fun clearLocalGuestVault() {
        try {
            SessionIsolationGuard.LocalGuestVaultStorage.delete(appFilesDir())
        } catch (e: Exception) {
            Log.w(tag, "clearLocalGuestVault warning: ${e.message}")
        }
        val guestHid = OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID
        val guestUid = OikoNomosViewModel.LOCAL_GUEST_UID
        vm.prefs.edit()
            .remove("local_guest_seeded_v1")
            .remove("household_name_$guestHid")
            .remove(SessionIsolationGuard.PREF_GUEST_CURRENCY_CODE)
            .remove("default_payers_v2_${guestHid}_${guestUid}")
            .remove("deleted_members_$guestHid")
            .remove("deleted_member_ids_$guestHid")
            .remove("deleted_member_names_$guestHid")
            .remove("deleted_categories_$guestHid")
            .remove("deleted_category_ids_$guestHid")
            .remove("deleted_category_names_$guestHid")
            .apply()
    }

    fun initializeLocalGuestMode(forceReload: Boolean = false) {
        if (!forceReload &&
            vm._currentHousehold.value?.id == OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID &&
            vm.getRoomOwnerUid() == OikoNomosViewModel.LOCAL_GUEST_UID &&
            (localGuestInitJob?.isActive == true || !vm._isInitialExpensesLoading.value)
        ) {
            return
        }
        val capturedEpoch = vm.bumpSessionEpoch()
        vm.cancelAllSyncJobs()
        vm.loadProfileJob?.cancel()
        vm.activeLoadProfileUid = null
        vm.lastObservedHouseholdId = null
        localGuestInitJob?.cancel()

        val guestHid = OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID
        val guestUid = OikoNomosViewModel.LOCAL_GUEST_UID
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        val savedName = vm.prefs.getString("household_name_$guestHid", null)?.takeIf { it.isNotBlank() }
            ?: Localization.myExodologio(lang)
        val savedCurrency = vm.prefs.getString(SessionIsolationGuard.PREF_GUEST_CURRENCY_CODE, null)
            ?.takeIf { it.isNotBlank() }
            ?: CurrencyFormatter.DEFAULT_CURRENCY_CODE
        val savedDefaultPayersCsv = vm.getLocalDefaultPayersCsv(guestHid, guestUid).orEmpty()
        val guestSplitConfig = com.example.util.ExpenseSplitRulesHelper.deserializeFromPrefs(
            vm.prefs.getString("guest_expense_split_config_v1", null)
        )
        val guestHousehold = Household(
            id = guestHid,
            name = savedName,
            ownerId = guestUid,
            memberUids = listOf(guestUid),
            memberRoles = mapOf(guestUid to HouseholdRole.CREATOR.key),
            memberDefaultPayers = if (savedDefaultPayersCsv.isNotBlank()) {
                mapOf(guestUid to savedDefaultPayersCsv)
            } else {
                emptyMap()
            },
            currencyCode = savedCurrency,
            expenseSplitDefault = guestSplitConfig.toFirestoreDefaultMap(),
            expenseSplitByMonth = guestSplitConfig.toFirestoreMonthlyMap()
        )

        vm._allExpenses.value = emptyList()
        vm._allIncomes.value = emptyList()
        vm._allMembers.value = emptyList()
        vm._allCategories.value = emptyList()
        vm._incomeCategories.value = emptyList()
        vm._allSavingsGoals.value = emptyList()
        vm._deletedMembers.value = emptyList()
        vm._deletedCategories.value = emptyList()
        vm._householdActivities.value = emptyList()
        vm._resolvedUsersByUid.value = emptyMap()
        vm._currentHousehold.value = guestHousehold
        vm._userHouseholds.value = listOf(guestHousehold)
        vm._appBrandColorArgb.value = com.example.util.AppBrandColorPolicy.loadGuestColor(vm.prefs)
        vm._hasMoreOlderHistory.value = false
        vm.hasMoreOlderExpenses = false
        vm.hasMoreOlderIncomes = false
        vm._isInitialExpensesLoading.value = true
        vm.prefs.edit().putString("cached_active_uid", guestUid).apply()
        vm.syncBankCatcherProEntitlement()

        localGuestInitJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            try {
                try { vm.roomClearJob?.join() } catch (_: Throwable) {}
                if (!vm.isGuestSessionValid(capturedEpoch)) return@launch

                var resolvedHousehold = guestHousehold
                var members = emptyList<FamilyMember>()
                var categories = emptyList<ExpenseCategory>()
                var expenses = emptyList<Expense>()
                var incomes = emptyList<Income>()
                var goals = emptyList<SavingsGoal>()
                var restoredDeletedMembers: List<FamilyMember>? = null
                var restoredDeletedCategories: List<ExpenseCategory>? = null

                withContext(Dispatchers.IO) {
                    vm.storageMutex.withLock {
                        if (!vm.isGuestSessionValid(capturedEpoch)) return@withLock

                        val hasVault = SessionIsolationGuard.LocalGuestVaultStorage.exists(appFilesDir())
                        val mountAction = SessionIsolationGuard.decideGuestVaultRestore(
                            roomOwnerUid = vm.getRoomOwnerUid(),
                            hasVaultFile = hasVault
                        )

                        when (mountAction) {
                            SessionIsolationGuard.GuestMountAction.WIPE_AND_RESTORE_VAULT -> {
                                // Cancel any lingering recurring reminders before replacing Room
                                try {
                                    vm.repository.getAllRecurringExpensesList().forEach { rec ->
                                        try { BillReminderManager.cancelReminder(vm.getApplication(), rec.id) } catch (_: Exception) {}
                                    }
                                } catch (_: Exception) {}
                                vm.repository.clearAllData()
                                val rawVault = SessionIsolationGuard.LocalGuestVaultStorage.readRaw(appFilesDir())
                                val parsedVault = rawVault?.let { LocalBackupManager.parseFromJson(it).getOrNull() }
                                if (parsedVault != null) {
                                    if (parsedVault.members.isNotEmpty()) vm.repository.insertMembers(parsedVault.members)
                                    if (parsedVault.categories.isNotEmpty()) vm.repository.insertCategories(parsedVault.categories)
                                    if (parsedVault.expenses.isNotEmpty()) vm.repository.insertExpenses(parsedVault.expenses)
                                    if (parsedVault.incomes.isNotEmpty()) vm.repository.insertIncomes(parsedVault.incomes)
                                    if (parsedVault.recurringExpenses.isNotEmpty()) {
                                        vm.repository.insertRecurringExpenses(parsedVault.recurringExpenses)
                                        parsedVault.recurringExpenses.filter { it.isActive }.forEach { rec ->
                                            try { BillReminderManager.scheduleReminder(vm.getApplication(), rec) } catch (_: Exception) {}
                                        }
                                    }
                                    if (parsedVault.savingsGoals.isNotEmpty()) vm.repository.insertSavingsGoals(parsedVault.savingsGoals)

                                    val vaultName = parsedVault.householdName.trim().ifBlank { savedName }
                                    val vaultCurrency = parsedVault.currencyCode.trim().ifBlank { savedCurrency }
                                    val vaultPayers = parsedVault.defaultPayersCsv.trim()
                                    val prefEdit = vm.prefs.edit()
                                        .putBoolean("local_guest_seeded_v1", true)
                                        .putString(SessionIsolationGuard.PREF_GUEST_CURRENCY_CODE, vaultCurrency)
                                    if (parsedVault.householdName.isNotBlank()) {
                                        prefEdit.putString("household_name_$guestHid", vaultName)
                                    }
                                    if (vaultPayers.isNotBlank()) {
                                        prefEdit.putString("default_payers_v2_${guestHid}_${guestUid}", vaultPayers)
                                    }
                                    prefEdit.apply()
                                    resolvedHousehold = guestHousehold.copy(
                                        name = vaultName,
                                        currencyCode = vaultCurrency,
                                        memberDefaultPayers = if (vaultPayers.isNotBlank()) {
                                            mapOf(guestUid to vaultPayers)
                                        } else {
                                            guestHousehold.memberDefaultPayers
                                        }
                                    )
                                    restoredDeletedMembers = parsedVault.deletedMembers
                                    restoredDeletedCategories = parsedVault.deletedCategories
                                }
                                vm.setRoomOwnerUidSync(guestUid)
                            }
                            SessionIsolationGuard.GuestMountAction.WIPE_AND_SEED_FRESH -> {
                                try {
                                    vm.repository.getAllRecurringExpensesList().forEach { rec ->
                                        try { BillReminderManager.cancelReminder(vm.getApplication(), rec.id) } catch (_: Exception) {}
                                    }
                                } catch (_: Exception) {}
                                vm.repository.clearAllData()
                                vm.prefs.edit().remove("local_guest_seeded_v1").apply()
                                vm.setRoomOwnerUidSync(guestUid)
                            }
                            SessionIsolationGuard.GuestMountAction.KEEP_CURRENT_GUEST_ROOM -> {
                                // Room is already exclusively owned by LOCAL_GUEST_UID
                                vm.setRoomOwnerUidSync(guestUid)
                            }
                        }

                        members = vm.repository.getAllMembersList()
                        categories = vm.repository.getAllCategoriesList()
                        expenses = vm.repository.getAllExpensesList()
                        incomes = vm.repository.getAllIncomesList()
                        goals = vm.repository.getAllSavingsGoalsList()

                        val alreadySeeded = vm.prefs.getBoolean("local_guest_seeded_v1", false)
                        if (!alreadySeeded || members.isEmpty() || categories.isEmpty()) {
                            val currentLang = Localization.Language.fromCode(vm._appLanguage.value)
                            if (members.isEmpty()) {
                                val defaultMemberName = Localization.tr(currentLang, "User", "Χρήστης")
                                val defaultRole = Localization.translateRole("Individual", currentLang)
                                val defaultMember = FamilyMember(
                                    id = 1L,
                                    name = defaultMemberName,
                                    role = defaultRole,
                                    avatarColorHex = 0xFF059669L,
                                    voiceKeywords = defaultMemberName.lowercase(),
                                    isDefault = true,
                                    sortOrder = 0
                                )
                                vm.repository.insertMember(defaultMember)
                                members = vm.repository.getAllMembersList()
                            }

                            val existingExpCats = categories.filter { !it.categoryType.equals("INCOME", ignoreCase = true) }
                            val existingIncCats = categories.filter { it.categoryType.equals("INCOME", ignoreCase = true) }
                            if (existingExpCats.isEmpty()) {
                                val defaultExpCats = OikoNomosViewModel.getStandardDefaultCategories(currentLang).let { list ->
                                    if (vm.isCurrentUserPro()) list else list.take(OikoNomosViewModel.FREE_MAX_EXPENSE_CATEGORIES)
                                }
                                defaultExpCats.forEach { vm.repository.insertCategory(it) }
                            }
                            if (existingIncCats.isEmpty()) {
                                val defaultIncCats = OikoNomosViewModel.getStandardDefaultIncomeCategories(currentLang).let { list ->
                                    if (vm.isCurrentUserPro()) list else list.take(OikoNomosViewModel.FREE_MAX_INCOME_CATEGORIES)
                                }
                                defaultIncCats.forEach { vm.repository.insertCategory(it) }
                            }
                            categories = vm.repository.getAllCategoriesList()
                            vm.prefs.edit().putBoolean("local_guest_seeded_v1", true).apply()
                        }
                    }
                }

                if (!vm.isGuestSessionValid(capturedEpoch)) return@launch

                vm._currentHousehold.value = resolvedHousehold
                vm._userHouseholds.value = listOf(resolvedHousehold)
                vm._allMembers.value = members.sortedWith(compareBy<FamilyMember> { it.sortOrder }.thenBy { it.id })
                vm._allCategories.value = categories
                    .filter { !it.categoryType.equals("INCOME", ignoreCase = true) }
                    .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
                vm._incomeCategories.value = categories
                    .filter { it.categoryType.equals("INCOME", ignoreCase = true) }
                    .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
                vm._allExpenses.value = StartupSafety.deduplicateExpenseIds(expenses).sortedByDescending { it.timestamp }
                vm._allIncomes.value = incomes.sortedByDescending { it.timestamp }
                vm._allSavingsGoals.value = goals.sortedWith(compareBy<SavingsGoal> { it.title.trim().lowercase() }.thenBy { it.id })
                if (restoredDeletedMembers != null || restoredDeletedCategories != null) {
                    vm._deletedMembers.value = restoredDeletedMembers.orEmpty()
                    vm._deletedCategories.value = restoredDeletedCategories.orEmpty()
                } else {
                    vm.loadDeletedItems(guestHid)
                }

                if (expenses.isNotEmpty() || incomes.isNotEmpty()) {
                    vm.prefs.edit().putBoolean("onboarding_shown_$guestUid", true).apply()
                    vm._showWelcomeCarousel.value = false
                } else if (!vm.prefs.getBoolean("onboarding_shown_$guestUid", false)) {
                    vm._showWelcomeCarousel.value = true
                }
                vm.checkAndProcessDueRecurringExpenses()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "initializeLocalGuestMode warning: ${e.message}")
            } finally {
                if (vm.isGuestSessionValid(capturedEpoch)) {
                    vm._isInitialExpensesLoading.value = false
                    vm._isSyncing.value = false
                }
            }
        }
    }

    suspend fun hasLocalGuestDataToMigrate(): Boolean {
        return try {
            try { vm.roomClearJob?.join() } catch (_: Throwable) {}
            withContext(Dispatchers.IO) {
                vm.storageMutex.withLock {
                    val defaultNames = Localization.Language.entries.map { Localization.myExodologio(it) }.toSet() +
                        Localization.Language.entries.map { Localization.defaultHouseholdName(it) }.toSet()
                    val guestHid = OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID

                    // Case 1: Live Room is strictly owned by Guest (never inspect Room if owned by a Cloud account!)
                    val isLiveGuestRoom = SessionIsolationGuard.shouldSnapshotRoomToGuestVault(
                        roomOwnerUid = vm.getRoomOwnerUid(),
                        firebaseCurrentUid = vm.auth.currentUser?.uid ?: vm._currentUser.value?.uid,
                        currentHouseholdId = vm._currentHousehold.value?.id
                    )
                    if (isLiveGuestRoom) {
                        val expenses = vm.repository.getAllExpensesList()
                        val incomes = vm.repository.getAllIncomesList()
                        val goals = vm.repository.getAllSavingsGoalsList()
                        val recurring = vm.repository.getAllRecurringExpensesList()
                        val members = vm.repository.getAllMembersList()
                        val savedName = vm.prefs.getString("household_name_$guestHid", "").orEmpty()
                        return@withLock hasMeaningfulLocalGuestData(
                            isLocalGuestContext = true,
                            expensesCount = expenses.size,
                            incomesCount = incomes.size,
                            goalsCount = goals.size,
                            recurringCount = recurring.size,
                            members = members,
                            savedGuestHouseholdName = savedName,
                            defaultLocalizedHouseholdNames = defaultNames
                        )
                    }

                    // Case 2: User previously had Guest data (saved in isolated LocalGuestVault) before signing in/out
                    val rawVault = SessionIsolationGuard.LocalGuestVaultStorage.readRaw(appFilesDir())
                        ?: return@withLock false
                    val vault = LocalBackupManager.parseFromJson(rawVault).getOrNull()
                        ?: return@withLock false
                    hasMeaningfulLocalGuestData(
                        isLocalGuestContext = true,
                        expensesCount = vault.expenses.size,
                        incomesCount = vault.incomes.size,
                        goalsCount = vault.savingsGoals.size,
                        recurringCount = vault.recurringExpenses.size,
                        members = vault.members,
                        savedGuestHouseholdName = vault.householdName,
                        defaultLocalizedHouseholdNames = defaultNames
                    )
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(tag, "hasLocalGuestDataToMigrate warning: ${e.message}")
            false
        }
    }

    suspend fun stageLocalGuestDataForMigration(targetUid: String) {
        if (targetUid.isBlank() || targetUid == OikoNomosViewModel.LOCAL_GUEST_UID) return
        try {
            try { vm.roomClearJob?.join() } catch (_: Throwable) {}
            val snapshot = withContext(Dispatchers.IO) {
                vm.storageMutex.withLock {
                    val guestHid = OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID
                    val guestUid = OikoNomosViewModel.LOCAL_GUEST_UID

                    // Source strictly from Guest-owned Room OR isolated LocalGuestVault — NEVER from a Cloud Room cache!
                    val payload: LocalBackupManager.FinsayBackupPayload? =
                        if (vm.getRoomOwnerUid() == guestUid) {
                            val members = vm.repository.getAllMembersList()
                            val categories = vm.repository.getAllCategoriesList()
                            val expenses = vm.repository.getAllExpensesList()
                            val incomes = vm.repository.getAllIncomesList()
                            val goals = vm.repository.getAllSavingsGoalsList()
                            val recurring = vm.repository.getAllRecurringExpensesList()
                            val savedName = vm.prefs.getString("household_name_$guestHid", "").orEmpty()
                            val savedCurrency = vm.prefs.getString(SessionIsolationGuard.PREF_GUEST_CURRENCY_CODE, null)
                                ?.takeIf { it.isNotBlank() } ?: CurrencyFormatter.DEFAULT_CURRENCY_CODE
                            val savedDefaultPayers = vm.getLocalDefaultPayersCsv(guestHid, guestUid).orEmpty()
                            LocalBackupManager.FinsayBackupPayload(
                                householdName = savedName,
                                currencyCode = savedCurrency,
                                defaultPayersCsv = savedDefaultPayers,
                                members = members,
                                categories = categories,
                                expenses = expenses,
                                incomes = incomes,
                                recurringExpenses = recurring,
                                savingsGoals = goals
                            )
                        } else {
                            SessionIsolationGuard.LocalGuestVaultStorage.readRaw(appFilesDir())
                                ?.let { LocalBackupManager.parseFromJson(it).getOrNull() }
                        }

                    if (payload == null) return@withLock null

                    val snap = GuestMigrationSnapshot(
                        targetUid = targetUid,
                        householdName = payload.householdName,
                        currencyCode = payload.currencyCode,
                        defaultPayersCsv = payload.defaultPayersCsv,
                        members = payload.members,
                        categories = payload.categories,
                        expenses = payload.expenses,
                        incomes = payload.incomes,
                        savingsGoals = payload.savingsGoals,
                        recurringExpenses = payload.recurringExpenses
                    )

                    // Persist durably per targetUid so email verification / process restart never loses staged data
                    try {
                        val outFile = migrationFileForUid(appFilesDir(), targetUid)
                        outFile.writeText(LocalBackupManager.serializeToJson(payload), Charsets.UTF_8)
                    } catch (ioe: Exception) {
                        Log.w(tag, "Could not persist staged guest migration file: ${ioe.message}")
                    }
                    snap
                }
            }
            if (snapshot != null) {
                pendingGuestMigration = snapshot
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(tag, "stageLocalGuestDataForMigration warning: ${e.message}")
        }
    }

    fun clearPendingGuestMigration() {
        pendingGuestMigration = null
        try {
            val dir = appFilesDir()
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(MIGRATION_FILE_PREFIX) && file.name.endsWith(".json")) {
                    file.delete()
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "clearPendingGuestMigration warning: ${e.message}")
        }
    }

    /**
     * Atomically tears down all previous session state (Guest OR previous Cloud account),
     * wipes Room synchronously under [vm.storageMutex], and stamps [newUid] as the sole Room owner
     * BEFORE any Cloud Firestore data loads.
     */
    suspend fun prepareLocalStateForCloudTransition(newUid: String) {
        vm.bumpSessionEpoch()
        localGuestInitJob?.cancel()
        vm.cancelAllSyncJobs()
        vm.loadProfileJob?.cancel()
        vm.activeLoadProfileUid = null
        vm.lastObservedHouseholdId = null
        vm.hasRunRecurringCheckThisSession = false
        vm.pendingLocalExpenseIds.clear()
        vm.pendingLocalIncomeIds.clear()
        vm.savingsGoalCloudIdByLocalId.clear()
        vm.recurringCloudIdByLocalId.clear()
        vm.pendingLocalSavingsGoals.clear()
        vm.pendingDeletedSavingsGoals.clear()
        vm.inFlightCreateGoalKeys.clear()
        vm.lastHouseholdExpenses = emptyList()
        vm.lastUserExpenses = emptyList()
        vm.lastHouseholdIncomes = emptyList()
        vm.lastUserIncomes = emptyList()
        vm.lastHouseholdMembers = emptyList()
        vm.lastUserMembers = emptyList()
        vm.lastHouseholdCategories = emptyList()
        vm.lastUserCategories = emptyList()
        vm.lastHouseholdSavingsGoals = emptyList()
        vm.lastUserSavingsGoals = emptyList()
        resetHistoryPaginationState()
        vm.resetTransientFiltersAndEditors()
        vm._activeHouseholdInvite.value = null
        vm._allExpenses.value = emptyList()
        vm._allIncomes.value = emptyList()
        vm._allMembers.value = emptyList()
        vm._allCategories.value = emptyList()
        vm._incomeCategories.value = emptyList()
        vm._allSavingsGoals.value = emptyList()
        vm._deletedMembers.value = emptyList()
        vm._deletedCategories.value = emptyList()
        vm._householdActivities.value = emptyList()
        vm._currentHousehold.value = null
        vm._userHouseholds.value = emptyList()
        vm._resolvedUsersByUid.value = emptyMap()
        vm._appBrandColorArgb.value = com.example.util.AppBrandColorPolicy.loadUserColor(vm.prefs, newUid)
        vm._isInitialExpensesLoading.value = true

        vm.prefs.edit()
            .remove("last_household_id")
            .remove(com.example.util.AppBrandColorPolicy.PREF_LEGACY_GLOBAL_BRAND_COLOR_ARGB)
            .putString("cached_active_uid", newUid)
            .putBoolean(OikoNomosViewModel.PREF_GUEST_MODE_ACTIVE, false)
            .commit()

        withContext(Dispatchers.IO) {
            vm.storageMutex.withLock {
                try {
                    // Preserve Guest data into isolated vault if Room was still owned by Guest
                    if (vm.getRoomOwnerUid() == OikoNomosViewModel.LOCAL_GUEST_UID) {
                        writeCurrentRoomSnapshotToGuestVaultUnlocked()
                    }
                    // Cancel previous session's scheduled recurring bill reminders before wiping Room
                    try {
                        vm.repository.getAllRecurringExpensesList().forEach { rec ->
                            try { BillReminderManager.cancelReminder(vm.getApplication(), rec.id) } catch (_: Exception) {}
                        }
                    } catch (_: Exception) {}
                    vm.repository.clearAllData()
                    vm.setRoomOwnerUidSync(newUid)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    Log.w(tag, "prepareLocalStateForCloudTransition room clear warning: ${t.message}")
                }
            }
        }
    }

    private suspend fun resolveStagedMigrationForUser(uid: String): GuestMigrationSnapshot? {
        val inMemory = pendingGuestMigration?.takeIf { it.targetUid == uid }
        if (inMemory != null) return inMemory
        return withContext(Dispatchers.IO) {
            try {
                val file = migrationFileForUid(appFilesDir(), uid)
                if (!file.exists()) return@withContext null
                val raw = file.readText(Charsets.UTF_8)
                val parsed = LocalBackupManager.parseFromJson(raw).getOrNull() ?: return@withContext null
                GuestMigrationSnapshot(
                    targetUid = uid,
                    householdName = parsed.householdName,
                    currencyCode = parsed.currencyCode,
                    defaultPayersCsv = parsed.defaultPayersCsv,
                    members = parsed.members,
                    categories = parsed.categories,
                    expenses = parsed.expenses,
                    incomes = parsed.incomes,
                    savingsGoals = parsed.savingsGoals,
                    recurringExpenses = parsed.recurringExpenses
                )
            } catch (e: Exception) {
                Log.w(tag, "resolveStagedMigrationForUser warning: ${e.message}")
                null
            }
        }
    }

    private suspend fun migrateLocalGuestDataToCloudIfNeeded(user: FirebaseUser, activeHousehold: Household): Household {
        val snapshot = resolveStagedMigrationForUser(user.uid) ?: return activeHousehold
        if (!SessionIsolationGuard.canMigrateLocalGuestDataToUid(snapshot.targetUid, user.uid, activeHousehold.id)) {
            return activeHousehold
        }
        pendingGuestMigration = null
        val hid = activeHousehold.id
        var updatedHousehold = activeHousehold
        try {
            if (activeHousehold.ownerId == user.uid) {
                if (snapshot.householdName.isNotBlank() && snapshot.householdName != activeHousehold.name) {
                    try {
                        vm.firestoreSyncRepo.renameHousehold(hid, snapshot.householdName)
                        updatedHousehold = updatedHousehold.copy(name = snapshot.householdName)
                    } catch (_: Exception) {}
                }
                if (snapshot.currencyCode.isNotBlank() && snapshot.currencyCode != activeHousehold.currencyCode) {
                    try {
                        vm.firestoreSyncRepo.updateHouseholdCurrency(hid, snapshot.currencyCode)
                        updatedHousehold = updatedHousehold.copy(currencyCode = snapshot.currencyCode)
                    } catch (_: Exception) {}
                }
            }
            if (snapshot.defaultPayersCsv.isNotBlank()) {
                try {
                    vm.firestoreSyncRepo.updateUserDefaultPayers(hid, user.uid, snapshot.defaultPayersCsv)
                    updatedHousehold = updatedHousehold.copy(
                        memberDefaultPayers = updatedHousehold.memberDefaultPayers + (user.uid to snapshot.defaultPayersCsv)
                    )
                } catch (_: Exception) {}
            }

            val actorName = user.displayName?.ifBlank { null } ?: user.email?.substringBefore("@").orEmpty()
            snapshot.members.forEach { member ->
                val fbMember = FirebaseMember(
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
                    linkedUserUid = if (member.isDefault) user.uid else ""
                )
                try { vm.firestoreSyncRepo.syncMember(hid, fbMember) } catch (_: Exception) {}
            }
            snapshot.categories.forEach { cat ->
                val fbCat = FirebaseCategory(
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
                try { vm.firestoreSyncRepo.syncCategory(hid, fbCat) } catch (_: Exception) {}
            }
            snapshot.expenses.forEach { exp ->
                val cloudId = exp.cloudId.ifBlank { "exp_${exp.id}_${UUID.randomUUID().toString().take(8)}" }
                val fbExp = FirebaseExpense(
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
                try { vm.firestoreSyncRepo.syncExpense(fbExp) } catch (_: Exception) {}
            }
            snapshot.incomes.forEach { inc ->
                val cloudId = inc.cloudId.ifBlank { "inc_${inc.id}_${UUID.randomUUID().toString().take(8)}" }
                val fbInc = FirebaseIncome(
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
                try { vm.firestoreSyncRepo.syncIncome(fbInc) } catch (_: Exception) {}
            }
            snapshot.savingsGoals.forEach { goal ->
                val cloudId = if (goal.id > 0L) goal.id.toString() else UUID.randomUUID().toString()
                val fbGoal = FirebaseSavingsGoal(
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
                try { vm.firestoreSyncRepo.syncSavingsGoal(hid, fbGoal) } catch (_: Exception) {}
            }
            snapshot.recurringExpenses.forEach { rec ->
                val cloudId = if (rec.id > 0L) rec.id.toString() else UUID.randomUUID().toString()
                val fbRec = FirebaseRecurringExpense(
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
                try { vm.firestoreSyncRepo.syncRecurringExpense(hid, fbRec) } catch (_: Exception) {}
            }
            clearPendingGuestMigration()
            clearLocalGuestVault()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(tag, "migrateLocalGuestDataToCloudIfNeeded warning: ${e.message}")
        }
        return updatedHousehold
    }

    fun resetStateForUserSwitch(user: FirebaseUser?, currentUid: String?) {
        vm.bumpSessionEpoch()
        localGuestInitJob?.cancel()
        vm.cancelAllSyncJobs()
        vm.loadProfileJob?.cancel()
        vm.activeLoadProfileUid = null
        vm.lastObservedHouseholdId = null
        vm.hasRunRecurringCheckThisSession = false
        vm.pendingLocalExpenseIds.clear()
        vm.pendingLocalIncomeIds.clear()
        vm.savingsGoalCloudIdByLocalId.clear()
        vm.recurringCloudIdByLocalId.clear()
        vm.pendingLocalSavingsGoals.clear()
        vm.pendingDeletedSavingsGoals.clear()
        vm.inFlightCreateGoalKeys.clear()
        vm.lastHouseholdExpenses = emptyList()
        vm.lastUserExpenses = emptyList()
        vm.lastHouseholdIncomes = emptyList()
        vm.lastUserIncomes = emptyList()
        vm.lastHouseholdMembers = emptyList()
        vm.lastUserMembers = emptyList()
        vm.lastHouseholdCategories = emptyList()
        vm.lastUserCategories = emptyList()
        vm.lastHouseholdSavingsGoals = emptyList()
        vm.lastUserSavingsGoals = emptyList()
        resetHistoryPaginationState()
        vm.resetTransientFiltersAndEditors()
        vm._activeHouseholdInvite.value = null

        vm._allExpenses.value = emptyList()
        vm._allIncomes.value = emptyList()
        vm._allMembers.value = emptyList()
        vm._allCategories.value = emptyList()
        vm._incomeCategories.value = emptyList()
        vm._allSavingsGoals.value = emptyList()
        vm._deletedMembers.value = emptyList()
        vm._deletedCategories.value = emptyList()
        vm._householdActivities.value = emptyList()
        vm._userHouseholds.value = emptyList()
        vm._currentHousehold.value = null
        vm._userProfile.value = null
        vm._isProUser.value = false
        vm._isPersonalProUser.value = false
        vm._isSharedHouseholdProActive.value = false
        vm.syncBankCatcherProEntitlement()
        vm._resolvedUsersByUid.value = emptyMap()
        vm._appBrandColorArgb.value = when {
            !currentUid.isNullOrBlank() -> com.example.util.AppBrandColorPolicy.loadUserColor(vm.prefs, currentUid)
            vm._isGuestModeActive.value -> com.example.util.AppBrandColorPolicy.loadGuestColor(vm.prefs)
            else -> com.example.util.AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB
        }

        if (!currentUid.isNullOrBlank()) {
            vm.prefs.edit()
                .remove("last_household_id")
                .putString("cached_active_uid", currentUid)
                .commit()
        } else {
            vm.prefs.edit()
                .remove("last_household_id")
                .remove("cached_active_uid")
                .commit()
        }

        vm.roomClearJob = vm.viewModelScope.launch(Dispatchers.IO + vm.coroutineExceptionHandler) {
            vm.storageMutex.withLock {
                try {
                    if (vm.getRoomOwnerUid() == OikoNomosViewModel.LOCAL_GUEST_UID && !currentUid.isNullOrBlank()) {
                        writeCurrentRoomSnapshotToGuestVaultUnlocked()
                    }
                    try {
                        vm.repository.getAllRecurringExpensesList().forEach { rec ->
                            try { BillReminderManager.cancelReminder(vm.getApplication(), rec.id) } catch (_: Exception) {}
                        }
                    } catch (_: Exception) {}
                    vm.repository.clearAllData()
                    vm.setRoomOwnerUidSync(currentUid.orEmpty())
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    Log.w(tag, "resetStateForUserSwitch room clear warning: ${t.message}")
                }
            }
        }
    }

    fun seedInitialHouseholdPlaceholderOnAuth(user: FirebaseUser) {
        if (vm._currentHousehold.value != null) return
        val hid = vm.getOrEnsureHouseholdId(user)
        if (hid.isBlank()) return
        val placeholder = Household(
            id = hid,
            name = vm.prefs.getString("household_name_$hid", null)?.takeIf { it.isNotBlank() }
                ?: com.example.util.Localization.myExodologio(com.example.util.Localization.Language.fromCode(vm._appLanguage.value)),
            ownerId = user.uid,
            memberUids = listOf(user.uid),
            memberRoles = mapOf(user.uid to HouseholdRole.CREATOR.key)
        )
        vm._currentHousehold.value = placeholder
        if (vm.prefs.getString("last_household_id", "").isNullOrBlank()) {
            vm.prefs.edit().putString("last_household_id", hid).apply()
        }
        if (vm._userHouseholds.value.none { it.id == hid }) {
            vm._userHouseholds.value = listOf(placeholder)
        }
    }

    fun scheduleLoadUserProfileAndHousehold(user: FirebaseUser, force: Boolean = false) {
        if (!force && vm.loadProfileJob?.isActive == true && vm.activeLoadProfileUid == user.uid) {
            return
        }
        vm.loadProfileJob?.cancel()
        vm.activeLoadProfileUid = user.uid
        vm.loadProfileJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            try {
                loadUserProfileAndHousehold(user)
            } finally {
                if (vm.activeLoadProfileUid == user.uid) {
                    vm.activeLoadProfileUid = null
                }
            }
        }
    }

    suspend fun loadUserProfileAndHousehold(user: FirebaseUser) {
        val verified = vm.isUserVerified(user)
        vm._isUserVerifiedState.value = verified
        if (!verified) {
            vm.cancelAllSyncJobs()
            return
        }
        val capturedEpoch = vm.sessionEpoch.get()

        val profileTrace = TelemetryHelper.startTrace("load_profile_household")
        vm.trackSyncStart()
        vm._isSyncing.value = true
        vm._isInitialExpensesLoading.value = true
        vm._showWelcomeCarousel.value = false
        pendingOnboardingCandidateUid = null
        var startedObservingHousehold = false
        try {
            try {
                vm.roomClearJob?.join()
            } catch (_: Throwable) {}
            if (!vm.isCloudSessionValid(capturedEpoch, user.uid)) return

            val deletedHids = vm.prefs.getStringSet("deleted_households_${user.uid}", emptySet()).orEmpty() +
                vm.prefs.getStringSet("deleted_households_global", emptySet()).orEmpty()

            val provider = when {
                user.providerData.any { it.providerId == "google.com" } -> "google"
                user.providerData.any { it.providerId == "facebook.com" } -> "facebook"
                else -> "password"
            }
            val displayName = user.displayName.orEmpty().trim()
            val parts = displayName.split(" ").filter { it.isNotBlank() }
            val currentLang = vm._appLanguage.value.ifBlank { "EN" }
            val currentLangEnum = com.example.util.Localization.Language.fromCode(currentLang)
            val profile = vm.firestoreSyncRepo.getOrCreateUserProfile(
                uid = user.uid,
                email = user.email.orEmpty(),
                displayName = displayName.ifBlank { user.email?.substringBefore("@") ?: com.example.util.Localization.tr(currentLangEnum, "User", "Χρήστης") },
                firstName = parts.firstOrNull().orEmpty(),
                lastName = if (parts.size > 1) parts.drop(1).joinToString(" ") else "",
                authProvider = provider,
                excludedHouseholdIds = deletedHids,
                appLanguage = currentLang
            )
            val remoteAccepted = profile.acceptedLegalVersion == com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION
            val localAccepted = vm.prefs.getString("legal_accepted_version_${user.uid}", "") ==
                com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION
            val effectiveProfile = when {
                remoteAccepted -> {
                    val acceptedAt = if (profile.acceptedLegalAt > 0L) profile.acceptedLegalAt else System.currentTimeMillis()
                    vm.prefs.edit()
                        .putString("legal_accepted_version_${user.uid}", profile.acceptedLegalVersion)
                        .putLong("legal_accepted_at_${user.uid}", acceptedAt)
                        .apply()
                    vm._hasAcceptedCurrentLegal.value = true
                    vm._isLegalStatusResolved.value = true
                    profile
                }
                localAccepted -> {
                    val localAt = vm.prefs.getLong("legal_accepted_at_${user.uid}", System.currentTimeMillis())
                        .takeIf { it > 0L } ?: System.currentTimeMillis()
                    try {
                        vm.firestoreSyncRepo.recordLegalAcceptance(
                            user.uid,
                            com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION,
                            localAt
                        )
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.w(tag, "Backfill legal acceptance warning: ${e.message}")
                    }
                    vm._hasAcceptedCurrentLegal.value = true
                    vm._isLegalStatusResolved.value = true
                    profile.copy(
                        acceptedLegalVersion = com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION,
                        acceptedLegalAt = localAt
                    )
                }
                else -> {
                    vm._hasAcceptedCurrentLegal.value = false
                    vm._isLegalStatusResolved.value = true
                    profile
                }
            }
            if (!vm.isCloudSessionValid(capturedEpoch, user.uid)) return
            vm._userProfile.value = effectiveProfile
            persistProfileToPrefs(effectiveProfile)
            vm.recomputeProEntitlement()

            if (effectiveProfile.appLanguage.isNotBlank()) {
                vm._appLanguage.value = effectiveProfile.appLanguage
                vm.prefs.edit().putString("app_language", effectiveProfile.appLanguage).apply()
                try {
                    vm.auth.setLanguageCode(com.example.util.Localization.Language.fromCode(effectiveProfile.appLanguage).firebaseCode)
                } catch (_: Throwable) {}
            }
            if (effectiveProfile.themeMode.isNotBlank()) {
                vm._themeMode.value = effectiveProfile.themeMode
            }
            val syncedBrandColor = com.example.util.AppBrandColorPolicy.sanitize(effectiveProfile.appBrandColorArgb)
            vm._appBrandColorArgb.value = syncedBrandColor
            com.example.util.AppBrandColorPolicy.saveUserColor(vm.prefs, user.uid, syncedBrandColor)

            val discoveredHouseholds = vm.firestoreSyncRepo.getAllUserHouseholds(
                uid = user.uid,
                email = profile.email.ifBlank { user.email.orEmpty() },
                excludedHouseholdIds = deletedHids
            ).filter { !deletedHids.contains(it.id) }.toMutableList()
            val hadExistingHousehold = discoveredHouseholds.isNotEmpty()

            val activeHousehold = when {
                discoveredHouseholds.isEmpty() -> {
                    val targetHid = profile.householdId.takeIf {
                        StartupSafety.isHouseholdAllowedForUser(it, false, emptySet(), profile.householdIds.toSet())
                    } ?: vm.getOrEnsureHouseholdId(user)
                    val defaultHouseholdName = com.example.util.Localization.myExodologio(
                        com.example.util.Localization.Language.fromCode(vm._appLanguage.value)
                    )
                    val ensured = vm.firestoreSyncRepo.ensureHouseholdExists(
                        householdId = targetHid,
                        ownerUid = user.uid,
                        householdName = defaultHouseholdName
                    )
                    discoveredHouseholds.add(ensured)
                    ensured
                }
                else -> {
                    val savedLast = vm.prefs.getString("last_household_id", "").orEmpty()
                    discoveredHouseholds.find { it.id == savedLast }
                        ?: discoveredHouseholds.find { it.id == profile.householdId }
                        ?: discoveredHouseholds.first()
                }
            }

            if (!vm.isCloudSessionValid(capturedEpoch, user.uid)) return
            val finalHouseholds = discoveredHouseholds.distinctBy { it.id }
            vm._userHouseholds.value = finalHouseholds
            vm._currentHousehold.value = activeHousehold
            vm.recomputeProEntitlement()
            vm.prefs.edit()
                .putString("last_household_id", activeHousehold.id)
                .putString("user_household_${user.uid}", activeHousehold.id)
                .apply()

            vm.loadDeletedItems(activeHousehold.id)
            val effectiveHousehold = migrateLocalGuestDataToCloudIfNeeded(user, activeHousehold)
            if (!vm.isCloudSessionValid(capturedEpoch, user.uid)) return
            if (effectiveHousehold != activeHousehold) {
                vm._currentHousehold.value = effectiveHousehold
                vm._userHouseholds.value = finalHouseholds.map {
                    if (it.id == effectiveHousehold.id) effectiveHousehold else it
                }
                vm.recomputeProEntitlement()
            }

            // Returning-user zero-flash guard: never flip Quick Setup true before server data confirms brand-new empty account
            val alreadySawOnboarding = vm.prefs.getBoolean("onboarding_shown_${user.uid}", false)
            if (!alreadySawOnboarding) {
                val isReturningCloudUser = hadExistingHousehold && remoteAccepted
                val hasCloudExpenses = if (isReturningCloudUser) {
                    true
                } else {
                    try {
                        vm.firestoreSyncRepo.hasExpenses(effectiveHousehold.id)
                    } catch (_: Throwable) {
                        false
                    }
                }
                if (isReturningCloudUser || hasCloudExpenses) {
                    vm.prefs.edit().putBoolean("onboarding_shown_${user.uid}", true).apply()
                    pendingOnboardingCandidateUid = null
                    vm._showWelcomeCarousel.value = false
                } else {
                    pendingOnboardingCandidateUid = user.uid
                }
            } else {
                pendingOnboardingCandidateUid = null
            }

            observeUserData(user.uid)
            observeHouseholdData(effectiveHousehold.id)
            startedObservingHousehold = true

            TelemetryHelper.setContextKeys(
                appLanguage = vm._appLanguage.value,
                isPro = vm._isProUser.value,
                householdCount = finalHouseholds.size
            )
            val householdIdsForProfile = finalHouseholds.map { it.id }.distinct()
            if (householdIdsForProfile.isNotEmpty() && householdIdsForProfile != profile.householdIds) {
                try {
                    vm.firestoreSyncRepo.updateUserProfileHouseholdIds(user.uid, householdIdsForProfile)
                } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(tag, "loadUserProfileAndHousehold error: ${e.message}", e)
            TelemetryHelper.recordNonFatal(tag, e)
        } finally {
            TelemetryHelper.stopTrace(profileTrace)
            vm._isLegalStatusResolved.value = true
            vm._isSyncing.value = false
            if (!startedObservingHousehold) {
                vm._isInitialExpensesLoading.value = false
            }
            vm.trackSyncEnd()
        }
    }

    fun observeUserData(userId: String) {
        if (userId.isBlank() || userId == OikoNomosViewModel.LOCAL_GUEST_UID) return
        val capturedEpoch = vm.sessionEpoch.get()
        if (!vm.isCloudSessionValid(capturedEpoch, userId)) return
        vm.userProfileSyncJob?.cancel()
        vm.userHouseholdsSyncJob?.cancel()
        vm.userExpensesSyncJob?.cancel()
        vm.userIncomesSyncJob?.cancel()
        vm.userSavingsGoalsSyncJob?.cancel()
        vm.userRecurringSyncJob?.cancel()

        vm.userProfileSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.firestoreSyncRepo.observeUserProfile(userId)
                .catch { t ->
                    Log.w(tag, "observeUserProfile error: ${t.message}")
                    TelemetryHelper.recordNonFatal("observeUserProfile", t)
                }
                .collect { remoteProfile ->
                    if (!vm.isCloudSessionValid(capturedEpoch, userId)) return@collect
                    if (remoteProfile != null) {
                        val currentVersion = com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION
                        val resolvedProfile = if (remoteProfile.acceptedLegalVersion == currentVersion) {
                            vm.prefs.edit()
                                .putString("legal_accepted_version_$userId", currentVersion)
                                .putLong("legal_accepted_at_$userId", remoteProfile.acceptedLegalAt)
                                .apply()
                            vm._hasAcceptedCurrentLegal.value = true
                            vm._isLegalStatusResolved.value = true
                            remoteProfile
                        } else if (vm.prefs.getString("legal_accepted_version_$userId", "") == currentVersion) {
                            remoteProfile.copy(
                                acceptedLegalVersion = currentVersion,
                                acceptedLegalAt = vm.prefs.getLong("legal_accepted_at_$userId", 0L)
                            )
                        } else {
                            remoteProfile
                        }
                        vm._userProfile.value = resolvedProfile
                        val syncedBrandColor = com.example.util.AppBrandColorPolicy.sanitize(resolvedProfile.appBrandColorArgb)
                        if (vm._appBrandColorArgb.value != syncedBrandColor) {
                            vm._appBrandColorArgb.value = syncedBrandColor
                        }
                        com.example.util.AppBrandColorPolicy.saveUserColor(vm.prefs, userId, syncedBrandColor)
                        persistProfileToPrefs(resolvedProfile)
                        vm.recomputeProEntitlement()
                    }
                }
        }

        val email = vm._currentUser.value?.email ?: vm._userProfile.value?.email.orEmpty()
        vm.userHouseholdsSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.firestoreSyncRepo.observeUserHouseholds(userId, email)
                .catch { t ->
                    Log.w(tag, "observeUserHouseholds error: ${t.message}")
                    TelemetryHelper.recordNonFatal("observeUserHouseholds", t)
                }
                .collect { list ->
                    if (!vm.isCloudSessionValid(capturedEpoch, userId)) return@collect
                    val deletedHids = vm.prefs.getStringSet("deleted_households_$userId", emptySet()).orEmpty() +
                        vm.prefs.getStringSet("deleted_households_global", emptySet()).orEmpty()
                    val filtered = list.filter { !deletedHids.contains(it.id) }.distinctBy { it.id }
                    if (filtered.isNotEmpty()) {
                        vm._userHouseholds.value = filtered
                        val curId = vm._currentHousehold.value?.id
                        val updatedCur = if (!curId.isNullOrBlank()) {
                            filtered.find { it.id == curId } ?: filtered.first()
                        } else {
                            filtered.first()
                        }
                        vm._currentHousehold.value = updatedCur
                        vm.recomputeProEntitlement()
                        vm.prefs.edit().putString("last_household_id", updatedCur.id).apply()
                        if (curId != updatedCur.id) {
                            vm.loadDeletedItems(updatedCur.id)
                            observeHouseholdData(updatedCur.id)
                        }
                    }
                }
        }

        // Only attach personal fallback listeners when the user has no active household yet;
        // once observeHouseholdData(hid) starts, these 4 redundant listeners are cancelled to save Firestore reads.
        if (vm._currentHousehold.value?.id.isNullOrBlank()) {
            vm.userExpensesSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
                vm.firestoreSyncRepo.observeUserExpenses(userId)
                    .catch { t ->
                        Log.w(tag, "observeUserExpenses error: ${t.message}")
                        TelemetryHelper.recordNonFatal("observeUserExpenses", t)
                    }
                    .collect { list ->
                        if (!vm.isCloudSessionValid(capturedEpoch, userId)) return@collect
                        vm.lastUserExpenses = list
                        if (vm._currentHousehold.value?.id.isNullOrBlank()) {
                            applyResolvedExpenses(capturedEpoch, userId)
                        }
                    }
            }

            vm.userIncomesSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
                vm.firestoreSyncRepo.observeUserIncomes(userId)
                    .catch { t ->
                        Log.w(tag, "observeUserIncomes error: ${t.message}")
                        TelemetryHelper.recordNonFatal("observeUserIncomes", t)
                    }
                    .collect { list ->
                        if (!vm.isCloudSessionValid(capturedEpoch, userId)) return@collect
                        vm.lastUserIncomes = list
                        if (vm._currentHousehold.value?.id.isNullOrBlank()) {
                            applyResolvedIncomes(capturedEpoch, userId)
                        }
                    }
            }

            vm.userSavingsGoalsSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
                vm.firestoreSyncRepo.observeUserSavingsGoals(userId)
                    .catch { t ->
                        Log.w(tag, "observeUserSavingsGoals error: ${t.message}")
                        TelemetryHelper.recordNonFatal("observeUserSavingsGoals", t)
                    }
                    .collect { list ->
                        if (!vm.isCloudSessionValid(capturedEpoch, userId)) return@collect
                        vm.lastUserSavingsGoals = list
                        if (vm._currentHousehold.value?.id.isNullOrBlank() && vm._userHouseholds.value.isEmpty()) {
                            applyResolvedSavingsGoals(expectedHouseholdId = "", expectedEpoch = capturedEpoch, expectedUid = userId)
                        }
                    }
            }

            vm.userRecurringSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
                vm.firestoreSyncRepo.observeUserRecurringExpenses(userId)
                    .catch { t ->
                        Log.w(tag, "observeUserRecurringExpenses error: ${t.message}")
                        TelemetryHelper.recordNonFatal("observeUserRecurringExpenses", t)
                    }
                    .collect { list ->
                        if (!vm.isCloudSessionValid(capturedEpoch, userId)) return@collect
                        if (vm._currentHousehold.value?.id.isNullOrBlank() && list.isNotEmpty()) {
                            val cloudIdMap = LinkedHashMap<Long, String>(list.size)
                            val mapped = list.map { rr ->
                                val localId = RecurringExpenseAutoProcessor.resolveCloudEntityId(rr.id)
                                if (rr.id.isNotBlank()) cloudIdMap[localId] = rr.id
                                RecurringExpense(
                                    id = localId,
                                    title = rr.title,
                                    amount = rr.amount,
                                    categoryId = rr.categoryId,
                                    categoryName = rr.categoryName,
                                    frequency = rr.frequency,
                                    dayOfMonth = rr.dayOfMonth,
                                    reminderHour = rr.reminderHour,
                                    reminderMinute = rr.reminderMinute,
                                    splitType = rr.splitType,
                                    memberIdsCsv = rr.memberIdsCsv,
                                    memberNamesDisplay = rr.memberNamesDisplay,
                                    note = rr.note,
                                    isActive = rr.isActive,
                                    lastGeneratedMonth = rr.lastGeneratedMonth,
                                    payerMemberId = rr.payerMemberId,
                                    payerMemberName = rr.payerMemberName,
                                    payerMemberIdsCsv = rr.payerMemberIdsCsv,
                                    payerAmountsCsv = rr.payerAmountsCsv,
                                    anchorMonth = rr.anchorMonth
                                )
                            }
                            if (!vm.isCloudSessionValid(capturedEpoch, userId)) return@collect
                            vm.recurringCloudIdByLocalId.clear()
                            vm.recurringCloudIdByLocalId.putAll(cloudIdMap)
                            vm.repository.replaceAllRecurringExpenses(mapped)
                        }
                    }
            }
        }
    }

    fun observeHouseholdData(householdId: String) {
        if (householdId.isBlank() || householdId == OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID) return
        if (!vm.isCloudSyncActive(householdId)) return
        val capturedEpoch = vm.sessionEpoch.get()
        val capturedUid = vm.auth.currentUser?.uid ?: vm._currentUser.value?.uid.orEmpty()
        if (!vm.isCloudSessionValid(capturedEpoch, capturedUid)) return
        // Once an active household is observed, close redundant personal-mirror listeners
        vm.userExpensesSyncJob?.cancel()
        vm.userExpensesSyncJob = null
        vm.userIncomesSyncJob?.cancel()
        vm.userIncomesSyncJob = null
        vm.userSavingsGoalsSyncJob?.cancel()
        vm.userSavingsGoalsSyncJob = null
        vm.userRecurringSyncJob?.cancel()
        vm.userRecurringSyncJob = null

        if (vm.lastObservedHouseholdId == householdId &&
            vm.expensesSyncJob?.isActive == true &&
            vm.membersSyncJob?.isActive == true &&
            vm.savingsGoalsSyncJob?.isActive == true &&
            vm.activitySyncJob?.isActive == true
        ) {
            maybeFinalizeInitialTransactionsLoaded(capturedEpoch, capturedUid, householdId)
            return
        }
        val householdChanged = !vm.lastObservedHouseholdId.isNullOrBlank() && vm.lastObservedHouseholdId != householdId
        vm.lastObservedHouseholdId = householdId
        observedInitialExpenses = false
        observedInitialIncomes = false
        if (householdChanged) {
            vm.lastHouseholdSavingsGoals = emptyList()
            vm.savingsGoalCloudIdByLocalId.clear()
            vm.recurringCloudIdByLocalId.clear()
            vm.pendingLocalSavingsGoals.clear()
            vm.pendingDeletedSavingsGoals.clear()
            vm.inFlightCreateGoalKeys.clear()
            vm._allSavingsGoals.value = emptyList()
            resetHistoryPaginationState()
        }

        vm.householdJob?.cancel()
        vm.expensesSyncJob?.cancel()
        vm.incomesSyncJob?.cancel()
        vm.membersSyncJob?.cancel()
        vm.categoriesSyncJob?.cancel()
        vm.savingsGoalsSyncJob?.cancel()
        vm.recurringSyncJob?.cancel()
        vm.activitySyncJob?.cancel()

        vm.householdJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.firestoreSyncRepo.observeHousehold(householdId)
                .catch { t ->
                    Log.w(tag, "observeHousehold error: ${t.message}")
                    TelemetryHelper.recordNonFatal("observeHousehold", t)
                }
                .collect { h ->
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid)) return@collect
                    if (h != null) {
                        vm._currentHousehold.value = h
                        vm.recomputeProEntitlement()
                        vm.prefs.edit().putString("last_household_id", h.id).apply()
                        vm._userHouseholds.value = vm._userHouseholds.value.map { if (it.id == h.id) h else it }
                            .ifEmpty { listOf(h) }
                    }
                }
        }

        val liveCutoff = vm.liveWindowCutoffMs
        var liveSyncTrace = TelemetryHelper.startTrace("household_live_sync")
        vm.expensesSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.firestoreSyncRepo.observeExpenses(householdId, liveCutoff)
                .catch { t ->
                    Log.w(tag, "observeExpenses error: ${t.message}")
                    TelemetryHelper.recordNonFatal("observeExpenses", t)
                    TelemetryHelper.stopTrace(liveSyncTrace)
                    liveSyncTrace = null
                    observedInitialExpenses = true
                    maybeFinalizeInitialTransactionsLoaded(capturedEpoch, capturedUid, householdId)
                }
                .collect { expenses ->
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@collect
                    vm.lastHouseholdExpenses = expenses
                    applyResolvedExpenses(capturedEpoch, capturedUid, householdId)
                    observedInitialExpenses = true
                    maybeFinalizeInitialTransactionsLoaded(capturedEpoch, capturedUid, householdId)
                    if (liveSyncTrace != null) {
                        TelemetryHelper.stopTrace(liveSyncTrace, mapOf("expense_count" to expenses.size.toLong()))
                        liveSyncTrace = null
                    }
                }
        }

        vm.incomesSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.firestoreSyncRepo.observeIncomes(householdId, liveCutoff)
                .catch { t ->
                    Log.w(tag, "observeIncomes error: ${t.message}")
                    TelemetryHelper.recordNonFatal("observeIncomes", t)
                    observedInitialIncomes = true
                    maybeFinalizeInitialTransactionsLoaded(capturedEpoch, capturedUid, householdId)
                }
                .collect { incomes ->
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@collect
                    vm.lastHouseholdIncomes = incomes
                    applyResolvedIncomes(capturedEpoch, capturedUid, householdId)
                    observedInitialIncomes = true
                    maybeFinalizeInitialTransactionsLoaded(capturedEpoch, capturedUid, householdId)
                }
        }

        vm.membersSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.firestoreSyncRepo.observeMembers(householdId)
                .catch { t ->
                    Log.w(tag, "observeMembers error: ${t.message}")
                    TelemetryHelper.recordNonFatal("observeMembers", t)
                }
                .collect { members ->
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@collect
                    vm.lastHouseholdMembers = members
                    vm.syncAndMergeMembers(members, explicitHouseholdId = householdId)
                }
        }

        vm.categoriesSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.firestoreSyncRepo.observeCategories(householdId)
                .catch { t ->
                    Log.w(tag, "observeCategories error: ${t.message}")
                    TelemetryHelper.recordNonFatal("observeCategories", t)
                }
                .collect { cats ->
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@collect
                    vm.lastHouseholdCategories = cats
                    vm.syncAndMergeCategories(cats, explicitHouseholdId = householdId)
                }
        }

        vm.savingsGoalsSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.firestoreSyncRepo.observeSavingsGoals(householdId)
                .catch { t ->
                    Log.w(tag, "observeSavingsGoals error: ${t.message}")
                    TelemetryHelper.recordNonFatal("observeSavingsGoals", t)
                }
                .collect { goals ->
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@collect
                    vm.lastHouseholdSavingsGoals = goals
                    applyResolvedSavingsGoals(expectedHouseholdId = householdId, expectedEpoch = capturedEpoch, expectedUid = capturedUid)
                }
        }

        vm.recurringSyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.firestoreSyncRepo.observeRecurringExpenses(householdId)
                .catch { t ->
                    Log.w(tag, "observeRecurringExpenses error: ${t.message}")
                    TelemetryHelper.recordNonFatal("observeRecurringExpenses", t)
                }
                .collect { list ->
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@collect
                    val cloudIdMap = LinkedHashMap<Long, String>(list.size)
                    val mapped = list.map { rr ->
                        val localId = RecurringExpenseAutoProcessor.resolveCloudEntityId(rr.id)
                        if (rr.id.isNotBlank()) cloudIdMap[localId] = rr.id
                        RecurringExpense(
                            id = localId,
                            title = rr.title,
                            amount = rr.amount,
                            categoryId = rr.categoryId,
                            categoryName = rr.categoryName,
                            frequency = rr.frequency,
                            dayOfMonth = rr.dayOfMonth,
                            reminderHour = rr.reminderHour,
                            reminderMinute = rr.reminderMinute,
                            splitType = rr.splitType,
                            memberIdsCsv = rr.memberIdsCsv,
                            memberNamesDisplay = rr.memberNamesDisplay,
                            note = rr.note,
                            isActive = rr.isActive,
                            lastGeneratedMonth = rr.lastGeneratedMonth,
                            payerMemberId = rr.payerMemberId,
                            payerMemberName = rr.payerMemberName,
                            payerMemberIdsCsv = rr.payerMemberIdsCsv,
                            payerAmountsCsv = rr.payerAmountsCsv,
                            anchorMonth = rr.anchorMonth
                        )
                    }
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@collect
                    vm.recurringCloudIdByLocalId.clear()
                    vm.recurringCloudIdByLocalId.putAll(cloudIdMap)
                    vm.repository.replaceAllRecurringExpenses(mapped)
                    if (vm.hasOwnerPermissions()) {
                        mapped.filter { it.isActive }.forEach { rec ->
                            BillReminderManager.scheduleReminder(vm.getApplication(), rec)
                        }
                    }
                }
        }

        // 3.1: Real-time shared household activity feed + remote local notifications
        vm.activitySyncJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            var initialBatchLoaded = false
            val notifiedIds = HashSet<String>()
            vm.firestoreSyncRepo.observeHouseholdActivity(householdId, 50L)
                .catch { t ->
                    Log.w(tag, "observeHouseholdActivity error: ${t.message}")
                    TelemetryHelper.recordNonFatal("observeHouseholdActivity", t)
                }
                .collect { activities ->
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@collect
                    vm._householdActivities.value = activities
                    if (!initialBatchLoaded) {
                        activities.forEach { if (it.id.isNotBlank()) notifiedIds.add(it.id) }
                        initialBatchLoaded = true
                        return@collect
                    }

                    val currentUid = vm._currentUser.value?.uid ?: vm.auth.currentUser?.uid.orEmpty()
                    val household = vm._currentHousehold.value
                    val isSharedHousehold = household != null && (
                        household.memberUids.size > 1 ||
                            (!household.ownerId.isNullOrBlank() && household.ownerId != currentUid)
                        )
                    if (!isSharedHousehold || currentUid.isBlank()) {
                        activities.forEach { if (it.id.isNotBlank()) notifiedIds.add(it.id) }
                        return@collect
                    }

                    val newRemote = activities.filter { act ->
                        act.id.isNotBlank() &&
                            !notifiedIds.contains(act.id) &&
                            act.actorUid.isNotBlank() &&
                            act.actorUid != currentUid
                    }
                    activities.forEach { if (it.id.isNotBlank()) notifiedIds.add(it.id) }

                    val notifLang = com.example.util.Localization.Language.fromCode(vm._appLanguage.value)
                    val householdName = household?.name ?: "Finsay"
                    newRemote.take(2).forEachIndexed { idx, act ->
                        val summaryText = if (notifLang == com.example.util.Localization.Language.GREEK) {
                            act.summaryEl.ifBlank { act.summaryEn }
                        } else {
                            act.summaryEn.ifBlank { act.summaryEl }
                        }
                        HouseholdActivityNotificationManager.notifyRemoteActivity(
                            context = vm.getApplication(),
                            householdName = householdName,
                            actorName = act.actorName,
                            summaryText = summaryText,
                            notificationId = act.id.hashCode() + idx,
                            isGreek = notifLang == com.example.util.Localization.Language.GREEK,
                            lang = notifLang
                        )
                    }
                }
        }
    }

    internal fun resetHistoryPaginationState() {
        val freshCutoff = FirestoreTransactionsDelegate.defaultLiveWindowCutoffMs()
        vm.liveWindowCutoffMs = freshCutoff
        vm.olderExpensesCache = emptyList()
        vm.olderIncomesCache = emptyList()
        vm.oldestLoadedExpenseCursorMs = freshCutoff
        vm.oldestLoadedIncomeCursorMs = freshCutoff
        vm.hasMoreOlderExpenses = true
        vm.hasMoreOlderIncomes = true
        vm._hasMoreOlderHistory.value = true
        vm._isLoadingOlderHistory.value = false
        vm._monthlyTotalsSummary.value = emptyList()
    }

    fun loadOlderHistory(silent: Boolean = false) {
        val householdId = vm._currentHousehold.value?.id.orEmpty()
        if (!vm.isCloudSyncActive(householdId)) {
            vm._hasMoreOlderHistory.value = false
            return
        }
        val capturedEpoch = vm.sessionEpoch.get()
        val capturedUid = vm.auth.currentUser?.uid ?: vm._currentUser.value?.uid.orEmpty()
        if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return
        if (vm._isLoadingOlderHistory.value) return
        if (!vm.hasMoreOlderExpenses && !vm.hasMoreOlderIncomes) {
            vm._hasMoreOlderHistory.value = false
            return
        }

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm._isLoadingOlderHistory.value = true
            val trace = TelemetryHelper.startTrace("load_older_history")
            var newlyLoadedCount = 0
            try {
                if (vm.hasMoreOlderExpenses) {
                    val page = vm.firestoreSyncRepo.fetchOlderExpenses(
                        householdId = householdId,
                        beforeTimestampMs = vm.oldestLoadedExpenseCursorMs,
                        limit = FirestoreTransactionsDelegate.OLDER_HISTORY_PAGE_SIZE
                    )
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@launch
                    if (page.rawDocumentCount > 0) {
                        vm.oldestLoadedExpenseCursorMs = minOf(vm.oldestLoadedExpenseCursorMs, page.oldestRawTimestampMs)
                    }
                    if (page.items.isNotEmpty()) {
                        newlyLoadedCount += page.items.size
                        vm.olderExpensesCache = (vm.olderExpensesCache + page.items).distinctBy { it.id }
                    }
                    if (page.rawDocumentCount < FirestoreTransactionsDelegate.OLDER_HISTORY_PAGE_SIZE) {
                        vm.hasMoreOlderExpenses = false
                    }
                }

                if (vm.hasMoreOlderIncomes) {
                    val page = vm.firestoreSyncRepo.fetchOlderIncomes(
                        householdId = householdId,
                        beforeTimestampMs = vm.oldestLoadedIncomeCursorMs,
                        limit = FirestoreTransactionsDelegate.OLDER_HISTORY_PAGE_SIZE
                    )
                    if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@launch
                    if (page.rawDocumentCount > 0) {
                        vm.oldestLoadedIncomeCursorMs = minOf(vm.oldestLoadedIncomeCursorMs, page.oldestRawTimestampMs)
                    }
                    if (page.items.isNotEmpty()) {
                        newlyLoadedCount += page.items.size
                        vm.olderIncomesCache = (vm.olderIncomesCache + page.items).distinctBy { it.id }
                    }
                    if (page.rawDocumentCount < FirestoreTransactionsDelegate.OLDER_HISTORY_PAGE_SIZE) {
                        vm.hasMoreOlderIncomes = false
                    }
                }

                if (!vm.isCloudSessionValid(capturedEpoch, capturedUid, householdId)) return@launch
                vm._hasMoreOlderHistory.value = vm.hasMoreOlderExpenses || vm.hasMoreOlderIncomes
                if (newlyLoadedCount > 0) {
                    applyResolvedExpenses(capturedEpoch, capturedUid, householdId)
                    applyResolvedIncomes(capturedEpoch, capturedUid, householdId)
                }
                if (!silent) {
                    val lang = Localization.Language.fromCode(vm._appLanguage.value)
                    if (newlyLoadedCount > 0) {
                        vm.showSnackbar(
                            Localization.trFormat(
                                lang,
                                "Loaded %1\$d older transactions",
                                "Φορτώθηκαν %1\$d παλαιότερες συναλλαγές",
                                newlyLoadedCount
                            )
                        )
                    } else {
                        vm.showSnackbar(
                            Localization.tr(
                                lang,
                                "All transaction history is already loaded",
                                "Όλο το ιστορικό συναλλαγών έχει ήδη φορτωθεί"
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "loadOlderHistory warning: ${e.message}")
                TelemetryHelper.recordNonFatal("loadOlderHistory", e)
            } finally {
                TelemetryHelper.stopTrace(trace, mapOf("loaded_count" to newlyLoadedCount.toLong()))
                vm._isLoadingOlderHistory.value = false
            }
        }
    }

    fun maybeAutoLoadOlderHistoryForPeriod(monthKey: String?) {
        if (monthKey.isNullOrBlank()) return
        if (!vm._hasMoreOlderHistory.value || vm._isLoadingOlderHistory.value) return
        val cutoffCal = Calendar.getInstance().apply { timeInMillis = vm.liveWindowCutoffMs }
        val cutoffYear = cutoffCal.get(Calendar.YEAR)
        val cutoffMonth = cutoffCal.get(Calendar.MONTH) + 1
        val needsOlder = when {
            monthKey == "ALL" -> true
            monthKey.startsWith("YEAR:") -> {
                val yr = monthKey.removePrefix("YEAR:").toIntOrNull()
                yr != null && yr <= cutoffYear
            }
            monthKey.length == 7 && monthKey[4] == '-' -> {
                val yr = monthKey.substring(0, 4).toIntOrNull()
                val mo = monthKey.substring(5, 7).toIntOrNull()
                yr != null && mo != null && (yr < cutoffYear || (yr == cutoffYear && mo < cutoffMonth))
            }
            else -> false
        }
        if (needsOlder) {
            loadOlderHistory(silent = true)
        }
    }

    fun maybeAutoLoadOlderHistoryForTimestamp(timestampMs: Long?) {
        if (timestampMs == null || timestampMs <= 0L) return
        if (!vm._hasMoreOlderHistory.value || vm._isLoadingOlderHistory.value) return
        if (timestampMs < vm.oldestLoadedExpenseCursorMs) {
            loadOlderHistory(silent = true)
        }
    }

    fun syncMonthlyTotalForTimestamp(@Suppress("UNUSED_PARAMETER") householdId: String, @Suppress("UNUSED_PARAMETER") timestampMs: Long) {
        // ARC-005: monthly_totals writes disabled because no UI reads monthlyTotalsSummary
        // and non-manager roles are restricted from writing monthly_totals in firestore.rules.
    }

    private suspend fun applyResolvedExpenses(
        expectedEpoch: Long? = null,
        expectedUid: String? = null,
        expectedHouseholdId: String? = null
    ) {
        val activeUid = expectedUid ?: vm.auth.currentUser?.uid ?: vm._currentUser.value?.uid.orEmpty()
        val epochToCheck = expectedEpoch ?: vm.sessionEpoch.get()
        if (!vm.isCloudSessionValid(epochToCheck, activeUid, expectedHouseholdId)) return
        val activeHid = vm._currentHousehold.value?.id.orEmpty()
        val combinedHouseholdExpenses = if (vm.olderExpensesCache.isEmpty()) {
            vm.lastHouseholdExpenses
        } else {
            (vm.lastHouseholdExpenses + vm.olderExpensesCache).distinctBy { it.id }
        }
        val authoritativeRemote = StartupSafety.resolveAuthoritativeExpenses(
            activeHouseholdId = activeHid,
            householdExpenses = combinedHouseholdExpenses,
            userExpenses = vm.lastUserExpenses,
            totalHouseholdCount = vm._userHouseholds.value.size
        )

        val nowMs = System.currentTimeMillis()
        val confirmedIds = authoritativeRemote.map { it.id }.filter { it.isNotBlank() }.toSet()
        val pendingIds = StartupSafety.pruneExpiredPendingIds(vm.pendingLocalExpenseIds, confirmedIds, nowMs)

        val remoteEntities = authoritativeRemote.map { fe -> firebaseExpenseToEntity(fe) }
        val localPendingExtras = if (pendingIds.isNotEmpty()) {
            vm._allExpenses.value.filter { it.cloudId.isNotBlank() && pendingIds.contains(it.cloudId) && !confirmedIds.contains(it.cloudId) }
        } else {
            emptyList()
        }

        val combined = StartupSafety.deduplicateExpenseIds(
            (remoteEntities + localPendingExtras).distinctBy {
                it.cloudId.ifBlank { "${it.id}_${it.title}_${it.timestamp}_${it.amount}" }
            }
        ).sortedWith(compareByDescending<Expense> { it.timestamp }.thenByDescending { it.id })

        if (!vm.isCloudSessionValid(epochToCheck, activeUid, expectedHouseholdId)) return
        vm._allExpenses.value = combined
        vm._isInitialExpensesLoading.value = false
        try {
            vm.repository.replaceAllExpenses(combined)
        } catch (t: Throwable) {
            Log.w(tag, "replaceAllExpenses warning: ${t.message}")
        }
    }

    private suspend fun applyResolvedIncomes(
        expectedEpoch: Long? = null,
        expectedUid: String? = null,
        expectedHouseholdId: String? = null
    ) {
        val activeUid = expectedUid ?: vm.auth.currentUser?.uid ?: vm._currentUser.value?.uid.orEmpty()
        val epochToCheck = expectedEpoch ?: vm.sessionEpoch.get()
        if (!vm.isCloudSessionValid(epochToCheck, activeUid, expectedHouseholdId)) return
        val activeHid = vm._currentHousehold.value?.id.orEmpty()
        val combinedHouseholdIncomes = if (vm.olderIncomesCache.isEmpty()) {
            vm.lastHouseholdIncomes
        } else {
            (vm.lastHouseholdIncomes + vm.olderIncomesCache).distinctBy { it.id }
        }
        val authoritativeRemote = StartupSafety.resolveAuthoritativeIncomes(
            activeHouseholdId = activeHid,
            householdIncomes = combinedHouseholdIncomes,
            userIncomes = vm.lastUserIncomes,
            totalHouseholdCount = vm._userHouseholds.value.size
        )

        val nowMs = System.currentTimeMillis()
        val confirmedIds = authoritativeRemote.map { it.id }.filter { it.isNotBlank() }.toSet()
        val pendingIds = StartupSafety.pruneExpiredPendingIds(vm.pendingLocalIncomeIds, confirmedIds, nowMs)

        val usedIds = HashSet<Long>(authoritativeRemote.size * 2)
        var nextId = 1L
        fun allocId(preferred: Long): Long {
            if (preferred > 0L && usedIds.add(preferred)) return preferred
            while (usedIds.contains(nextId)) nextId++
            usedIds.add(nextId)
            return nextId
        }

        val remoteEntities = authoritativeRemote.map { fi ->
            val numericPreferred = fi.id.removePrefix("inc_").toLongOrNull() ?: StartupSafety.safePositiveIdHash(fi.id)
            Income(
                id = allocId(numericPreferred),
                cloudId = fi.id,
                title = fi.title,
                amount = fi.amount,
                memberId = fi.memberId,
                memberName = fi.memberName,
                category = fi.category,
                timestamp = fi.timestamp,
                note = fi.note,
                linkedExpenseCategoryId = fi.linkedExpenseCategoryId,
                linkedExpenseCategoryName = fi.linkedExpenseCategoryName
            )
        }

        val localPendingExtras = if (pendingIds.isNotEmpty()) {
            vm._allIncomes.value.filter { it.cloudId.isNotBlank() && pendingIds.contains(it.cloudId) && !confirmedIds.contains(it.cloudId) }
        } else {
            emptyList()
        }

        val combined = (remoteEntities + localPendingExtras)
            .distinctBy { it.cloudId.ifBlank { "${it.id}_${it.title}_${it.timestamp}_${it.amount}" } }
            .sortedWith(compareByDescending<Income> { it.timestamp }.thenByDescending { it.id })

        if (!vm.isCloudSessionValid(epochToCheck, activeUid, expectedHouseholdId)) return
        vm._allIncomes.value = combined
        try {
            vm.repository.replaceAllIncomes(combined)
        } catch (t: Throwable) {
            Log.w(tag, "replaceAllIncomes warning: ${t.message}")
        }
    }

    private suspend fun applyResolvedSavingsGoals(
        expectedHouseholdId: String? = null,
        expectedEpoch: Long? = null,
        expectedUid: String? = null
    ) {
        val activeUid = expectedUid ?: vm.auth.currentUser?.uid ?: vm._currentUser.value?.uid.orEmpty()
        val epochToCheck = expectedEpoch ?: vm.sessionEpoch.get()
        val householdGuard = expectedHouseholdId?.takeIf { it.isNotBlank() }
        if (!vm.isCloudSessionValid(epochToCheck, activeUid, householdGuard)) return
        val activeHid = vm._currentHousehold.value?.id.orEmpty()
        if (expectedHouseholdId != null && activeHid != expectedHouseholdId) return
        val resolved = StartupSafety.resolveAuthoritativeSavingsGoals(
            activeHouseholdId = activeHid,
            householdGoals = vm.lastHouseholdSavingsGoals,
            userGoals = vm.lastUserSavingsGoals,
            pendingLocalMutations = vm.pendingLocalSavingsGoals,
            pendingDeletedGoals = vm.pendingDeletedSavingsGoals,
            nowMs = System.currentTimeMillis()
        )
        if (!vm.isCloudSessionValid(epochToCheck, activeUid, householdGuard)) return
        if (vm._currentHousehold.value?.id.orEmpty() != activeHid) return
        vm.savingsGoalCloudIdByLocalId.clear()
        vm.savingsGoalCloudIdByLocalId.putAll(resolved.cloudIdByLocalId)
        vm._allSavingsGoals.value = resolved.goals
        try {
            vm.repository.replaceAllSavingsGoals(resolved.goals)
        } catch (t: Throwable) {
            Log.w(tag, "replaceAllSavingsGoals warning: ${t.message}")
        }
    }

    private fun firebaseExpenseToEntity(fe: FirebaseExpense): Expense {
        val numericId = fe.id.removePrefix("exp_").toLongOrNull() ?: StartupSafety.safePositiveIdHash(fe.id)
        return Expense(
            id = numericId,
            cloudId = fe.id,
            title = fe.title,
            amount = fe.amount,
            categoryId = fe.categoryId,
            categoryName = fe.categoryName,
            timestamp = fe.timestamp,
            splitType = fe.splitType,
            memberIdsCsv = fe.memberIdsCsv,
            memberNamesDisplay = fe.memberNamesDisplay,
            splitAmountPerPerson = 0.0,
            originalVoicePrompt = "",
            note = fe.note,
            payerMemberId = fe.payerMemberId,
            payerMemberName = fe.payerMemberName,
            payerMemberIdsCsv = fe.payerMemberIdsCsv,
            payerAmountsCsv = fe.payerAmountsCsv
        )
    }

    private fun maybeFinalizeInitialTransactionsLoaded(
        expectedEpoch: Long,
        expectedUid: String,
        expectedHouseholdId: String
    ) {
        if (!vm.isCloudSessionValid(expectedEpoch, expectedUid, expectedHouseholdId)) return
        if (observedInitialExpenses) {
            vm._isInitialExpensesLoading.value = false
        }
        val candidateUid = pendingOnboardingCandidateUid ?: return
        if (candidateUid != expectedUid) return
        if (!observedInitialExpenses || !observedInitialIncomes) return

        pendingOnboardingCandidateUid = null
        val hasAnyTransactions = vm._allExpenses.value.isNotEmpty() || vm._allIncomes.value.isNotEmpty()
        if (hasAnyTransactions) {
            vm.prefs.edit().putBoolean("onboarding_shown_$candidateUid", true).apply()
            vm._showWelcomeCarousel.value = false
        } else if (!vm.prefs.getBoolean("onboarding_shown_$candidateUid", false)) {
            vm._showWelcomeCarousel.value = true
        }
    }

    internal fun clearOnboardingCandidate() {
        pendingOnboardingCandidateUid = null
        backgroundPauseJob?.cancel()
        backgroundPauseJob = null
    }

    @Volatile
    private var lastResumeHouseholdRefreshMs: Long = 0L

    fun onAppBackgrounded() {
        backgroundPauseJob?.cancel()
        backgroundPauseJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            delay(BACKGROUND_LISTENER_GRACE_MS)
            // Pause foreground-only reminder banner clock (AlarmManager handles background bill notifications)
            vm.pauseReminderClock()

            // Detach heavy real-time Firestore read streams while app is in background to save battery;
            // keep only activitySyncJob if the household is actually shared so remote partner alerts still work.
            val currentUid = vm._currentUser.value?.uid ?: vm.auth.currentUser?.uid.orEmpty()
            val household = vm._currentHousehold.value
            val isSharedHousehold = household != null && currentUid.isNotBlank() && (
                household.memberUids.size > 1 ||
                    (!household.ownerId.isNullOrBlank() && household.ownerId != currentUid)
                )

            vm.householdJob?.cancel()
            vm.expensesSyncJob?.cancel()
            vm.userExpensesSyncJob?.cancel()
            vm.incomesSyncJob?.cancel()
            vm.userIncomesSyncJob?.cancel()
            vm.membersSyncJob?.cancel()
            vm.userMembersSyncJob?.cancel()
            vm.categoriesSyncJob?.cancel()
            vm.userCategoriesSyncJob?.cancel()
            vm.savingsGoalsSyncJob?.cancel()
            vm.userSavingsGoalsSyncJob?.cancel()
            vm.recurringSyncJob?.cancel()
            vm.userRecurringSyncJob?.cancel()
            vm.userProfileSyncJob?.cancel()
            vm.userHouseholdsSyncJob?.cancel()
            if (!isSharedHousehold) {
                vm.activitySyncJob?.cancel()
            }
            Log.d(tag, "Paused background Firestore read listeners (sharedActivityKept=$isSharedHousehold)")
        }
    }

    fun onAppResumed() {
        backgroundPauseJob?.cancel()
        backgroundPauseJob = null
        val nowMs = System.currentTimeMillis()
        vm._reminderClockTickMs.value = nowMs
        vm.startReminderClockIfNeeded()
        val user = vm.auth.currentUser ?: vm._currentUser.value
        if (user == null) {
            if (vm._isGuestModeActive.value) {
                snapshotGuestRoomToVaultAsync()
            }
            vm.checkAndProcessDueRecurringExpenses()
            return
        }
        if (!vm.isUserVerified(user)) return
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            try {
                vm.firestoreSyncRepo.enableNetwork()
                val shouldRefreshHouseholds = vm._userHouseholds.value.isEmpty() ||
                    (nowMs - lastResumeHouseholdRefreshMs) >= 300_000L
                if (shouldRefreshHouseholds) {
                    lastResumeHouseholdRefreshMs = nowMs
                    vm.refreshUserHouseholds()
                }
                if (vm.userProfileSyncJob?.isActive != true || vm.userHouseholdsSyncJob?.isActive != true) {
                    observeUserData(user.uid)
                }
                val hid = vm._currentHousehold.value?.id ?: vm.getOrEnsureHouseholdId(user)
                if (vm.isCloudSyncActive(hid)) {
                    observeHouseholdData(hid)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "onAppResumed warning: ${e.message}")
                TelemetryHelper.recordNonFatal("onAppResumed", e)
            }
        }
    }

    fun refreshCloudSync() {
        vm._reminderClockTickMs.value = System.currentTimeMillis()
        val user = vm.auth.currentUser ?: vm._currentUser.value ?: return
        if (!vm.isUserVerified(user)) return
        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            vm._isSyncing.value = true
            try {
                vm.firestoreSyncRepo.enableNetwork()
                vm.refreshUserHouseholds()
                val hid = vm._currentHousehold.value?.id ?: vm.getOrEnsureHouseholdId(user)
                if (vm.isCloudSyncActive(hid)) {
                    observeHouseholdData(hid)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "refreshCloudSync warning: ${e.message}")
                TelemetryHelper.recordNonFatal("refreshCloudSync", e)
            } finally {
                vm._isSyncing.value = false
                vm.trackSyncEnd()
            }
        }
    }

    fun logHouseholdActivity(
        actionType: String,
        targetType: String,
        summaryEl: String,
        summaryEn: String,
        amount: Double = 0.0,
        householdIdOverride: String? = null
    ) {
        val user = vm._currentUser.value ?: vm.auth.currentUser ?: return
        val uid = user.uid
        val hid = householdIdOverride?.takeIf { it.isNotBlank() } ?: vm._currentHousehold.value?.id.orEmpty()
        if (!vm.isCloudSyncActive(hid) || uid.isBlank() || actionType.isBlank() || summaryEl.isBlank()) return

        val profile = vm._userProfile.value
        val actorName = profile?.displayName?.ifBlank { null }
            ?: user.displayName?.ifBlank { null }
            ?: user.email?.substringBefore("@")
            ?: com.example.util.Localization.tr(vm._appLanguage.value, "Member", "Μέλος")

        val activity = FirebaseHouseholdActivity(
            id = UUID.randomUUID().toString(),
            householdId = hid,
            actorUid = uid,
            actorName = actorName,
            actionType = actionType,
            targetType = targetType,
            summaryEl = summaryEl,
            summaryEn = summaryEn.ifBlank { summaryEl },
            amount = amount,
            createdAt = System.currentTimeMillis()
        )

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            try {
                vm.firestoreSyncRepo.logHouseholdActivity(hid, activity)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "logHouseholdActivity warning: ${e.message}")
            }
        }
    }

    private fun persistProfileToPrefs(profile: UserProfile) {
        try {
            val cleanIds = profile.householdIds.map { it.trim() }.filter { it.isNotBlank() }.toSet()
            vm.prefs.edit()
                .putString("cached_user_uid", profile.uid)
                .putString("cached_user_email", profile.email)
                .putString("cached_user_display_name", profile.displayName)
                .putString("cached_user_first_name", profile.firstName)
                .putString("cached_user_last_name", profile.lastName)
                .remove("cached_user_birth_date")
                .remove("cached_user_phone")
                .remove("cached_user_occupation")
                .remove("cached_user_city")
                .putString("cached_user_photo_url", profile.photoUrl)
                .putBoolean("cached_user_is_premium", profile.isPremium)
                .putString("cached_user_household_id", profile.householdId)
                .putStringSet("cached_user_household_ids", cleanIds)
                .putString("cached_user_app_language", profile.appLanguage)
                .putString("cached_user_theme_mode", profile.themeMode)
                .putLong(
                    "cached_user_brand_color_argb",
                    com.example.util.AppBrandColorPolicy.sanitize(profile.appBrandColorArgb)
                )
                .putBoolean("cached_user_reminder_enabled", profile.reminderEnabled)
                .putInt("cached_user_reminder_hour", profile.reminderHour)
                .putInt("cached_user_reminder_minute", profile.reminderMinute)
                .putBoolean("cached_user_notification_consent_completed", profile.notificationConsentCompleted)
                .putString("cached_user_legal_version", profile.acceptedLegalVersion)
                .putLong("cached_user_legal_at", profile.acceptedLegalAt)
                .apply()
        } catch (_: Throwable) {}
    }
}
