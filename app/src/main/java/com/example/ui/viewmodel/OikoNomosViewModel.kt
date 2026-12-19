package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SavingsGoal
import com.example.data.entity.resolveReconciledPayers
import com.example.data.model.ConnectedHouseholdUser
import com.example.data.model.FirebaseCategory
import com.example.data.model.FirebaseExpense
import com.example.data.model.FirebaseHouseholdActivity
import com.example.data.model.FirebaseIncome
import com.example.data.model.FirebaseMember
import com.example.data.model.FirebaseMonthlyTotal
import com.example.data.model.FirebaseSavingsGoal
import com.example.data.model.Household
import com.example.data.model.HouseholdInvite
import com.example.data.model.HouseholdRole
import com.example.data.model.SyncStatusState
import com.example.data.model.UserProfile
import com.example.data.repository.ExpenseRepository
import com.example.data.repository.FirestoreSyncRepository
import com.example.data.repository.FirestoreTransactionsDelegate
import com.example.reminder.FinancialRadarWorkScheduler
import com.example.util.AnalyticsExpenseFilterHelper
import com.example.util.AnalyticsSpecialFilter
import com.example.util.BankNotificationHolder
import com.example.util.BankNotificationSystemManager
import com.example.util.CurrencyFormatter
import com.example.util.DefaultPayerHelper
import com.example.util.GreekVoiceParser
import com.example.util.HomeDrillDownRequest
import com.example.util.HouseholdSplitConfig
import com.example.util.NetworkConnectivityMonitor
import com.example.util.ParsedVoiceExpense
import com.example.util.PendingBankTransaction
import com.example.util.RadarDismissStore
import com.example.util.RecurringExpenseAutoProcessor
import com.example.util.RecurringScheduleHelper
import com.example.util.SavingsImpactHelper
import com.example.util.SavingsImpactStore
import com.example.util.SessionIsolationGuard
import com.example.util.StartupSafety
import com.example.util.SubscriptionAndAnomalyRadarHelper
import com.example.util.TelemetryHelper
import com.example.util.VoiceIntentParser
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class CountdownState(
    val remainingSeconds: Int = 3,
    val isActive: Boolean = false
)

data class PendingUndoDeletion(
    val title: String,
    val amount: Double,
    val isIncome: Boolean,
    val deletedExpense: Expense? = null,
    val deletedIncome: Income? = null,
    val remainingSeconds: Int = 5,
    val createdAt: Long = System.currentTimeMillis()
)

data class AdvancedExpenseFilter(
    val minAmount: Double? = null,
    val maxAmount: Double? = null,
    val startDateMs: Long? = null,
    val endDateMs: Long? = null,
    val payerMemberId: Long? = null
) {
    val isActive: Boolean
        get() = minAmount != null || maxAmount != null || startDateMs != null || endDateMs != null || payerMemberId != null

    val activeCount: Int
        get() {
            var c = 0
            if (minAmount != null || maxAmount != null) c++
            if (startDateMs != null || endDateMs != null) c++
            if (payerMemberId != null) c++
            return c
        }
}

class OikoNomosViewModel(application: Application) : AndroidViewModel(application) {

    internal val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("OikoNomosVM", "CoroutineExceptionHandler caught unhandled exception: ${throwable.message}", throwable)
        TelemetryHelper.recordNonFatal("OikoNomosVM", throwable)
    }

    internal val repository: ExpenseRepository =
        ExpenseRepository(AppDatabase.getDatabase(application).expenseDao(), application)
    internal val firestoreSyncRepo = FirestoreSyncRepository.create(application)
    internal val auth: FirebaseAuth = Firebase.auth
    internal val prefs = application.getSharedPreferences("oikonomos_app_prefs", Context.MODE_PRIVATE)
    internal val networkMonitor = NetworkConnectivityMonitor(application)

    // Delegates
    private val authDelegate = OikoNomosAuthDelegate(this)
    private val syncDelegate = OikoNomosSyncDelegate(this)
    private val householdDelegate = OikoNomosHouseholdDelegate(this)
    private val transactionDelegate = OikoNomosTransactionDelegate(this)
    private val recurringGoalsDelegate = OikoNomosRecurringGoalsDelegate(this)
    private val structureDelegate = OikoNomosStructureDelegate(this)
    private val backupDelegate = OikoNomosBackupDelegate(this, structureDelegate)

    // Auth & Profile States
    internal val _isAuthInitialized = MutableStateFlow(true)
    val isAuthInitialized = _isAuthInitialized.asStateFlow()

    internal val _isGuestModeActive = MutableStateFlow(
        auth.currentUser == null && prefs.getBoolean(PREF_GUEST_MODE_ACTIVE, false)
    )
    val isGuestModeActive: StateFlow<Boolean> = _isGuestModeActive.asStateFlow()

    internal val _showAuthScreen = MutableStateFlow(
        auth.currentUser == null && !prefs.getBoolean(PREF_GUEST_MODE_ACTIVE, false)
    )
    val showAuthScreen: StateFlow<Boolean> = _showAuthScreen.asStateFlow()

    internal var suppressAuthStateListener = false
    internal val sessionEpoch = AtomicLong(1L)
    internal val storageMutex = Mutex()

    internal fun bumpSessionEpoch(): Long = sessionEpoch.incrementAndGet()

    internal fun getRoomOwnerUid(): String {
        val explicit = prefs.getString(SessionIsolationGuard.PREF_ROOM_OWNER_UID, null)
        if (explicit != null) return explicit
        return prefs.getString("cached_active_uid", "").orEmpty()
    }

    internal fun setRoomOwnerUidSync(ownerUid: String) {
        prefs.edit().putString(SessionIsolationGuard.PREF_ROOM_OWNER_UID, ownerUid).commit()
    }

    internal fun isCloudSessionValid(
        expectedEpoch: Long,
        expectedUid: String,
        expectedHouseholdId: String? = null
    ): Boolean {
        val activeUid = auth.currentUser?.uid ?: _currentUser.value?.uid
        return SessionIsolationGuard.isCloudWritePermitted(
            capturedEpoch = expectedEpoch,
            currentEpoch = sessionEpoch.get(),
            expectedUid = expectedUid,
            activeFirebaseUid = activeUid,
            roomOwnerUid = getRoomOwnerUid(),
            isGuestModeActive = _isGuestModeActive.value,
            expectedHouseholdId = expectedHouseholdId,
            activeHouseholdId = _currentHousehold.value?.id
        )
    }

    internal fun isGuestSessionValid(expectedEpoch: Long): Boolean {
        val activeUid = auth.currentUser?.uid ?: _currentUser.value?.uid
        return SessionIsolationGuard.isGuestWritePermitted(
            capturedEpoch = expectedEpoch,
            currentEpoch = sessionEpoch.get(),
            activeFirebaseUid = activeUid,
            isGuestModeActive = _isGuestModeActive.value
        )
    }

    internal fun resetTransientFiltersAndEditors() {
        _selectedMemberFilter.value = null
        _selectedCategoryFilter.value = null
        _searchQuery.value = ""
        _homeSelectedMonthKey.value = null
        _homeSelectedTypeFilter.value = "EXPENSE"
        _activeSpecialFilter.value = null
        _advancedFilter.value = AdvancedExpenseFilter()
        _localDefaultPayersOverride.value = emptyMap()
        _dismissedReminderKeys.value = emptySet()
        _manualTriggeredReminderIds.value = emptySet()
        _pendingUndoDeletion.value = null
        undoCountdownJob?.cancel()
        _pendingParsedExpense.value = null
        _pendingMultipleVoiceExpenses.value = emptyList()
        _pendingVoiceIncome.value = null
        _pendingVoiceSettlement.value = null
        _editingMultiVoiceIndex.value = null
        _pendingReceiptQueue.value = emptyList()
        _receiptBatchProgress.value = null
        _editingExpense.value = null
        _editingIncome.value = null
        _editingMember.value = null
        _editingCategory.value = null
        _showManualExpenseDialog.value = false
        _showManualIncomeDialog.value = false
        _showMemberDialog.value = false
        _showCategoryDialog.value = false
    }

    internal val _currentUser = MutableStateFlow<FirebaseUser?>(auth.currentUser)
    val currentUser = _currentUser.asStateFlow()

    internal val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile = _userProfile.asStateFlow()

    internal val _isUserVerifiedState = MutableStateFlow(isUserVerified(auth.currentUser))
    val isUserVerifiedState = _isUserVerifiedState.asStateFlow()

    internal val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading = _isAuthLoading.asStateFlow()

    fun openAuthScreen() {
        if (isGuestMode() && getRoomOwnerUid() == LOCAL_GUEST_UID) {
            syncDelegate.snapshotGuestRoomToVaultAsync()
        }
        _showBurgerMenu.value = false
        _showUserProfileDialog.value = false
        _showExodologioDetailsDialog.value = false
        _showExodologioManagerDialog.value = false
        _showSettingsDialog.value = false
        _showAuthScreen.value = true
    }

    fun dismissAuthScreen() {
        if (_isGuestModeActive.value) {
            _showAuthScreen.value = false
        }
    }

    fun enterLocalGuestMode() {
        // Hard guard: never mount Guest Mode while a Firebase user is still signed in
        if (auth.currentUser != null) {
            try { auth.signOut() } catch (_: Throwable) {}
        }
        cancelAllSyncJobs()
        loadProfileJob?.cancel()
        activeLoadProfileUid = null
        resetTransientFiltersAndEditors()
        prefs.edit()
            .putBoolean(PREF_GUEST_MODE_ACTIVE, true)
            .putString("cached_active_uid", LOCAL_GUEST_UID)
            .commit()
        _currentUser.value = null
        _userProfile.value = null
        _isUserVerifiedState.value = false
        _isGuestModeActive.value = true
        _showAuthScreen.value = false
        _appBrandColorArgb.value = com.example.util.AppBrandColorPolicy.loadGuestColor(prefs)
        val guestAcceptedLegal = prefs.getString("legal_accepted_version_$LOCAL_GUEST_UID", "") ==
            com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION
        _hasAcceptedCurrentLegal.value = guestAcceptedLegal
        _isLegalStatusResolved.value = true
        recomputeProEntitlement()
        syncDelegate.initializeLocalGuestMode(forceReload = true)
    }

    fun returnFromGuestToAuthScreen() {
        if (isGuestMode() && getRoomOwnerUid() == LOCAL_GUEST_UID) {
            syncDelegate.snapshotGuestRoomToVaultAsync()
        }
        prefs.edit().putBoolean(PREF_GUEST_MODE_ACTIVE, false).apply()
        _isGuestModeActive.value = false
        _appBrandColorArgb.value = com.example.util.AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB
        _showAuthScreen.value = true
    }

    fun isGuestMode(): Boolean = (_currentUser.value ?: auth.currentUser) == null

    internal fun isCloudSyncActive(householdId: String = _currentHousehold.value?.id.orEmpty()): Boolean {
        val user = _currentUser.value ?: auth.currentUser ?: return false
        return !_isGuestModeActive.value &&
            isUserVerified(user) &&
            householdId.isNotBlank() &&
            householdId != LOCAL_GUEST_HOUSEHOLD_ID
    }

    internal val _isProUser = MutableStateFlow(false)
    val isProUser: StateFlow<Boolean> = _isProUser.asStateFlow()

    internal val _isPersonalProUser = MutableStateFlow(false)
    val isPersonalProUser: StateFlow<Boolean> = _isPersonalProUser.asStateFlow()

    internal val _isSharedHouseholdProActive = MutableStateFlow(false)
    val isSharedHouseholdProActive: StateFlow<Boolean> = _isSharedHouseholdProActive.asStateFlow()

    internal var activePlayPurchases: List<com.example.billing.BillingManager.PlayPurchaseEntitlement> = emptyList()

    internal val _currentHousehold = MutableStateFlow<Household?>(null)
    val currentHousehold = _currentHousehold.asStateFlow()

    internal val _userHouseholds = MutableStateFlow<List<Household>>(emptyList())
    val userHouseholds = _userHouseholds.asStateFlow()

    sealed class VerifiedUserLookupState {
        object Idle : VerifiedUserLookupState()
        object Searching : VerifiedUserLookupState()
        data class Found(val user: UserProfile) : VerifiedUserLookupState()
        object NotFound : VerifiedUserLookupState()
        object NotVerified : VerifiedUserLookupState()
        object SelfEmail : VerifiedUserLookupState()
        object AlreadyMember : VerifiedUserLookupState()
        data class Error(val message: String) : VerifiedUserLookupState()
    }

    internal val _verifiedUserLookupState = MutableStateFlow<VerifiedUserLookupState>(VerifiedUserLookupState.Idle)
    val verifiedUserLookupState = _verifiedUserLookupState.asStateFlow()

    internal val _resolvedUsersByUid = MutableStateFlow<Map<String, UserProfile>>(emptyMap())
    val resolvedUsersByUid = _resolvedUsersByUid.asStateFlow()

    // Role Flows
    val currentHouseholdRole: StateFlow<HouseholdRole> = combine(
        _currentUser,
        _currentHousehold,
        _userProfile
    ) { user, household, _ ->
        getUserRoleForHousehold(household, user)
    }
        .catch { t ->
            Log.w("OikoNomosVM", "currentHouseholdRole flow warning: ${t.message}")
            emit(HouseholdRole.REGISTAR)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HouseholdRole.REGISTAR)

    val isCurrentHouseholdCreator: StateFlow<Boolean> = currentHouseholdRole
        .map { it == HouseholdRole.CREATOR }
        .catch { emit(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val canManageMembersAndCategories: StateFlow<Boolean> = currentHouseholdRole
        .map { it.canManageMembersAndCategories }
        .catch { emit(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    internal val _isSyncing = MutableStateFlow(false)
    val isSyncing = _isSyncing.asStateFlow()

    internal val _activeSyncOperations = MutableStateFlow(0)
    val syncStatusState: StateFlow<SyncStatusState> = combine(
        _currentUser,
        networkMonitor.isOnline,
        _isSyncing,
        _activeSyncOperations
    ) { user, online, manualSync, activeCount ->
        when {
            user == null -> SyncStatusState.SYNCED
            !online -> SyncStatusState.OFFLINE
            manualSync || activeCount > 0 -> SyncStatusState.SYNCING
            else -> SyncStatusState.SYNCED
        }
    }
        .catch { emit(SyncStatusState.SYNCED) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SyncStatusState.SYNCED)

    internal val _isInitialExpensesLoading = MutableStateFlow(prefs.getBoolean("has_entered_any_expense", false))
    val isInitialExpensesLoading = _isInitialExpensesLoading.asStateFlow()

    // Sync Job handles
    internal var roomClearJob: Job? = null
    internal var loadProfileJob: Job? = null
    internal var activeLoadProfileUid: String? = null
    internal var householdJob: Job? = null
    internal var expensesSyncJob: Job? = null
    internal var userExpensesSyncJob: Job? = null
    internal var incomesSyncJob: Job? = null
    internal var userIncomesSyncJob: Job? = null
    internal var membersSyncJob: Job? = null
    internal var userMembersSyncJob: Job? = null
    internal var categoriesSyncJob: Job? = null
    internal var userCategoriesSyncJob: Job? = null
    internal var savingsGoalsSyncJob: Job? = null
    internal var userSavingsGoalsSyncJob: Job? = null
    internal var recurringSyncJob: Job? = null
    internal var userRecurringSyncJob: Job? = null
    internal var activitySyncJob: Job? = null
    internal var userProfileSyncJob: Job? = null
    internal var userHouseholdsSyncJob: Job? = null
    internal var countdownJob: Job? = null
    internal var undoCountdownJob: Job? = null
    internal var memberReorderJob: Job? = null
    internal var categoryReorderJob: Job? = null
    internal var reminderClockJob: Job? = null

    internal var lastHouseholdExpenses = listOf<FirebaseExpense>()
    internal var lastUserExpenses = listOf<FirebaseExpense>()
    internal var lastHouseholdIncomes = listOf<FirebaseIncome>()
    internal var lastUserIncomes = listOf<FirebaseIncome>()
    internal var lastHouseholdMembers = listOf<FirebaseMember>()
    internal var lastUserMembers = listOf<FirebaseMember>()
    internal var lastHouseholdCategories = listOf<FirebaseCategory>()
    internal var lastUserCategories = listOf<FirebaseCategory>()
    internal var lastHouseholdSavingsGoals = listOf<FirebaseSavingsGoal>()
    internal var lastUserSavingsGoals = listOf<FirebaseSavingsGoal>()
    internal var lastObservedHouseholdId: String? = null
    internal var hasRunRecurringCheckThisSession = false
    internal val pendingLocalExpenseIds = java.util.concurrent.ConcurrentHashMap<String, Long>()
    internal val pendingLocalIncomeIds = java.util.concurrent.ConcurrentHashMap<String, Long>()
    internal val savingsGoalCloudIdByLocalId = java.util.concurrent.ConcurrentHashMap<Long, String>()
    internal val recurringCloudIdByLocalId = java.util.concurrent.ConcurrentHashMap<Long, String>()
    internal val pendingLocalSavingsGoals = java.util.concurrent.ConcurrentHashMap<String, StartupSafety.PendingSavingsGoalMutation>()
    internal val pendingDeletedSavingsGoals = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()
    internal val inFlightCreateGoalKeys = java.util.concurrent.ConcurrentHashMap<String, Long>()

    // Time-windowed Firestore listener & on-demand older history pagination state
    internal var liveWindowCutoffMs: Long = FirestoreTransactionsDelegate.defaultLiveWindowCutoffMs()
    internal var olderExpensesCache = listOf<FirebaseExpense>()
    internal var olderIncomesCache = listOf<FirebaseIncome>()
    internal var oldestLoadedExpenseCursorMs: Long = liveWindowCutoffMs
    internal var oldestLoadedIncomeCursorMs: Long = liveWindowCutoffMs
    internal var hasMoreOlderExpenses: Boolean = true
    internal var hasMoreOlderIncomes: Boolean = true

    internal val _hasMoreOlderHistory = MutableStateFlow(true)
    val hasMoreOlderHistory: StateFlow<Boolean> = _hasMoreOlderHistory.asStateFlow()

    internal val _isLoadingOlderHistory = MutableStateFlow(false)
    val isLoadingOlderHistory: StateFlow<Boolean> = _isLoadingOlderHistory.asStateFlow()

    internal val _monthlyTotalsSummary = MutableStateFlow<List<FirebaseMonthlyTotal>>(emptyList())
    val monthlyTotalsSummary: StateFlow<List<FirebaseMonthlyTotal>> = _monthlyTotalsSummary.asStateFlow()

    // Household Invite via Link / QR Code state
    internal val _activeHouseholdInvite = MutableStateFlow<HouseholdInvite?>(null)
    val activeHouseholdInvite: StateFlow<HouseholdInvite?> = _activeHouseholdInvite.asStateFlow()

    internal val _isGeneratingInvite = MutableStateFlow(false)
    val isGeneratingInvite: StateFlow<Boolean> = _isGeneratingInvite.asStateFlow()

    internal val _pendingIncomingInviteCode = MutableStateFlow<String?>(null)
    val pendingIncomingInviteCode: StateFlow<String?> = _pendingIncomingInviteCode.asStateFlow()

    // Domain Data Flows
    internal val _allExpenses = MutableStateFlow<List<Expense>>(emptyList())
    val allExpenses: StateFlow<List<Expense>> = _allExpenses.asStateFlow()

    internal val _allIncomes = MutableStateFlow<List<Income>>(emptyList())
    val allIncomes: StateFlow<List<Income>> = _allIncomes.asStateFlow()

    internal val _allMembers = MutableStateFlow<List<FamilyMember>>(emptyList())
    val allMembers: StateFlow<List<FamilyMember>> = _allMembers.asStateFlow()

    internal val _deletedMembers = MutableStateFlow<List<FamilyMember>>(emptyList())
    val deletedMembers: StateFlow<List<FamilyMember>> = _deletedMembers.asStateFlow()

    internal val _allCategories = MutableStateFlow<List<ExpenseCategory>>(emptyList())
    val allCategories: StateFlow<List<ExpenseCategory>> = _allCategories.asStateFlow()

    internal val _incomeCategories = MutableStateFlow<List<ExpenseCategory>>(emptyList())
    val incomeCategories: StateFlow<List<ExpenseCategory>> = _incomeCategories.asStateFlow()

    internal val _deletedCategories = MutableStateFlow<List<ExpenseCategory>>(emptyList())
    val deletedCategories: StateFlow<List<ExpenseCategory>> = _deletedCategories.asStateFlow()

    // 1.1 Connected users & auto-default payer
    val connectedHouseholdUsers: StateFlow<List<ConnectedHouseholdUser>> = combine(
        _currentHousehold,
        _resolvedUsersByUid,
        _currentUser,
        _userProfile
    ) { household, resolvedMap, curUser, profile ->
        householdDelegate.buildConnectedUsersList(household, resolvedMap, curUser, profile)
    }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    internal val _localDefaultPayersOverride = MutableStateFlow<Map<String, String>>(emptyMap())

    internal fun getLocalDefaultPayersCsv(householdId: String, uid: String): String? {
        if (householdId.isBlank() || uid.isBlank()) return null
        val mapKey = "$householdId|$uid"
        _localDefaultPayersOverride.value[mapKey]?.let { return it }
        val prefKey = "default_payers_v2_${householdId}_${uid}"
        return if (prefs.contains(prefKey)) prefs.getString(prefKey, "") else null
    }

    val defaultPayerMembers: StateFlow<List<FamilyMember>> = combine(
        _currentUser,
        _currentHousehold,
        _allMembers,
        _localDefaultPayersOverride
    ) { user, household, members, overrides ->
        val uid = user?.uid ?: LOCAL_GUEST_UID
        val hid = household?.id.orEmpty()
        val localCsv = if (hid.isNotBlank() && uid.isNotBlank()) {
            overrides["$hid|$uid"] ?: getLocalDefaultPayersCsv(hid, uid)
        } else null
        DefaultPayerHelper.resolveEffectiveDefaultPayers(
            uid = uid,
            household = household,
            members = members,
            localOverrideCsv = localCsv
        )
    }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val defaultPayerMember: StateFlow<FamilyMember?> = defaultPayerMembers
        .map { it.firstOrNull() }
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // 1.2 Undo deletion banner state
    internal val _pendingUndoDeletion = MutableStateFlow<PendingUndoDeletion?>(null)
    val pendingUndoDeletion: StateFlow<PendingUndoDeletion?> = _pendingUndoDeletion.asStateFlow()

    // 3.1 Activity Feed
    internal val _householdActivities = MutableStateFlow<List<FirebaseHouseholdActivity>>(emptyList())
    val householdActivities: StateFlow<List<FirebaseHouseholdActivity>> = _householdActivities.asStateFlow()

    internal val _showActivityDialog = MutableStateFlow(false)
    val showActivityDialog: StateFlow<Boolean> = _showActivityDialog.asStateFlow()

    // Onboarding & Consents
    internal val _showOnboardingCarousel = MutableStateFlow(false)
    val showOnboardingCarousel = _showOnboardingCarousel.asStateFlow()

    internal val _showWelcomeCarousel = MutableStateFlow(false)
    val showWelcomeCarousel = _showWelcomeCarousel.asStateFlow()

    internal val _onboardingMonthlyBudgetBaseline = MutableStateFlow(
        run {
            val uid = auth.currentUser?.uid ?: LOCAL_GUEST_UID
            val rawBits = prefs.getLong("onboarding_monthly_budget_baseline_$uid", 0L)
            if (rawBits == 0L) 0.0 else Double.fromBits(rawBits).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        }
    )
    val onboardingMonthlyBudgetBaseline: StateFlow<Double> = _onboardingMonthlyBudgetBaseline.asStateFlow()

    internal val _notificationConsentCompleted = MutableStateFlow(
        prefs.getBoolean("notification_consent_handled_${auth.currentUser?.uid ?: "guest"}", false)
    )
    val notificationConsentCompleted = _notificationConsentCompleted.asStateFlow()

    internal val _hasAcceptedCurrentLegal = MutableStateFlow(
        run {
            val keyUid = auth.currentUser?.uid ?: LOCAL_GUEST_UID
            prefs.getString("legal_accepted_version_$keyUid", "") == com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION
        }
    )
    val hasAcceptedCurrentLegal: StateFlow<Boolean> = _hasAcceptedCurrentLegal.asStateFlow()

    internal val _isLegalStatusResolved = MutableStateFlow(
        auth.currentUser == null || _hasAcceptedCurrentLegal.value
    )
    val isLegalStatusResolved: StateFlow<Boolean> = _isLegalStatusResolved.asStateFlow()

    // Filters
    private data class ExpenseFilterCriteria(
        val memberId: Long?,
        val catId: Long?,
        val query: String,
        val special: AnalyticsSpecialFilter?,
        val advanced: AdvancedExpenseFilter
    )

    private data class IncomeFilterCriteria(
        val memberId: Long?,
        val query: String,
        val special: AnalyticsSpecialFilter?,
        val advanced: AdvancedExpenseFilter
    )

    internal val _selectedMemberFilter = MutableStateFlow<Long?>(null)
    val selectedMemberFilter = _selectedMemberFilter.asStateFlow()

    internal val _selectedCategoryFilter = MutableStateFlow<Long?>(null)
    val selectedCategoryFilter = _selectedCategoryFilter.asStateFlow()

    internal val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    internal val _homeSelectedMonthKey = MutableStateFlow<String?>(null)
    val homeSelectedMonthKey = _homeSelectedMonthKey.asStateFlow()

    internal val _homeSelectedTypeFilter = MutableStateFlow("EXPENSE")
    val homeSelectedTypeFilter = _homeSelectedTypeFilter.asStateFlow()

    internal val _activeSpecialFilter = MutableStateFlow<AnalyticsSpecialFilter?>(null)
    val activeSpecialFilter = _activeSpecialFilter.asStateFlow()

    internal val _advancedFilter = MutableStateFlow(AdvancedExpenseFilter())
    val advancedFilter: StateFlow<AdvancedExpenseFilter> = _advancedFilter.asStateFlow()

    internal val _homeDrillDownScrollTrigger = MutableStateFlow(0)
    val homeDrillDownScrollTrigger = _homeDrillDownScrollTrigger.asStateFlow()

    internal val _homeScrollToTopTrigger = MutableStateFlow(0)
    val homeScrollToTopTrigger = _homeScrollToTopTrigger.asStateFlow()

    // Dialog States
    internal val _showManualIncomeDialog = MutableStateFlow(false)
    val showManualIncomeDialog = _showManualIncomeDialog.asStateFlow()

    internal val _editingIncome = MutableStateFlow<Income?>(null)
    val editingIncome = _editingIncome.asStateFlow()

    internal val _pendingParsedExpense = MutableStateFlow<ParsedVoiceExpense?>(null)
    val pendingParsedExpense = _pendingParsedExpense.asStateFlow()

    internal val _pendingMultipleVoiceExpenses = MutableStateFlow<List<ParsedVoiceExpense>>(emptyList())
    val pendingMultipleVoiceExpenses: StateFlow<List<ParsedVoiceExpense>> = _pendingMultipleVoiceExpenses.asStateFlow()

    internal val _pendingVoiceIncome = MutableStateFlow<VoiceIntentParser.ParsedVoiceIncome?>(null)
    val pendingVoiceIncome: StateFlow<VoiceIntentParser.ParsedVoiceIncome?> = _pendingVoiceIncome.asStateFlow()

    internal val _pendingVoiceSettlement = MutableStateFlow<VoiceIntentParser.ParsedVoiceSettlement?>(null)
    val pendingVoiceSettlement: StateFlow<VoiceIntentParser.ParsedVoiceSettlement?> = _pendingVoiceSettlement.asStateFlow()

    internal val _editingMultiVoiceIndex = MutableStateFlow<Int?>(null)

    data class PendingReceiptQueueItem(
        val itemKey: String = java.util.UUID.randomUUID().toString(),
        val prefilledExpense: Expense,
        val merchantAfm: String = "",
        val isUnreadableAmount: Boolean = false,
        val debugDiagnosticCode: String = ""
    )

    data class ReceiptBatchProgress(
        val itemKey: String = "",
        val currentNumber: Int,
        val totalCount: Int,
        val isUnreadableAmount: Boolean = false,
        val debugDiagnosticCode: String = ""
    )

    internal val _pendingReceiptQueue = MutableStateFlow<List<PendingReceiptQueueItem>>(emptyList())
    internal val _receiptBatchProgress = MutableStateFlow<ReceiptBatchProgress?>(null)
    val receiptBatchProgress: StateFlow<ReceiptBatchProgress?> = _receiptBatchProgress.asStateFlow()

    internal val _countdownState = MutableStateFlow(CountdownState())
    val countdownState = _countdownState.asStateFlow()

    internal val _isListening = MutableStateFlow(false)
    val isListening = _isListening.asStateFlow()

    internal val _micSoundLevel = MutableStateFlow(0f)
    val micSoundLevel = _micSoundLevel.asStateFlow()

    internal val _showManualExpenseDialog = MutableStateFlow(false)
    val showManualExpenseDialog = _showManualExpenseDialog.asStateFlow()

    internal val _editingExpense = MutableStateFlow<Expense?>(null)
    val editingExpense = _editingExpense.asStateFlow()

    internal val _showMemberDialog = MutableStateFlow(false)
    val showMemberDialog = _showMemberDialog.asStateFlow()

    internal val _editingMember = MutableStateFlow<FamilyMember?>(null)
    val editingMember = _editingMember.asStateFlow()

    internal val _showCategoryDialog = MutableStateFlow(false)
    val showCategoryDialog = _showCategoryDialog.asStateFlow()

    internal val _editingCategory = MutableStateFlow<ExpenseCategory?>(null)
    val editingCategory = _editingCategory.asStateFlow()

    internal val _editingCategoryType = MutableStateFlow("EXPENSE")
    val editingCategoryType = _editingCategoryType.asStateFlow()

    sealed class NotificationDeepLink {
        data class BankTransaction(val txId: String) : NotificationDeepLink()
        data class BillReminder(val reminderId: Long) : NotificationDeepLink()
        object DailyReminder : NotificationDeepLink()
        data class HouseholdActivity(val householdId: String = "") : NotificationDeepLink()
        object FinancialRadar : NotificationDeepLink()
    }

    internal val _pendingNotificationDeepLink = MutableStateFlow<NotificationDeepLink?>(null)
    val pendingNotificationDeepLink: StateFlow<NotificationDeepLink?> = _pendingNotificationDeepLink.asStateFlow()

    internal val _requestedTabIndex = MutableStateFlow<Int?>(null)
    val requestedTabIndex: StateFlow<Int?> = _requestedTabIndex.asStateFlow()

    internal val _showSettingsDialog = MutableStateFlow(false)
    val showSettingsDialog = _showSettingsDialog.asStateFlow()

    internal val _themeMode = MutableStateFlow(prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM")
    val themeMode = _themeMode.asStateFlow()

    internal val _appBrandColorArgb = MutableStateFlow(
        com.example.util.AppBrandColorPolicy.resolveStartupColor(
            prefs = prefs,
            signedInUid = auth.currentUser?.uid,
            isGuestModeActive = _isGuestModeActive.value
        )
    )
    val appBrandColorArgb = _appBrandColorArgb.asStateFlow()

    internal val _uiStyle = MutableStateFlow(prefs.getString("ui_style", "MODERN") ?: "MODERN")
    val uiStyle = _uiStyle.asStateFlow()

    internal val _appLanguage = MutableStateFlow(
        prefs.getString("app_language", "EN") ?: "EN"
    )
    val appLanguage = _appLanguage.asStateFlow()

    internal val _currencySymbol = MutableStateFlow(prefs.getString("currency_symbol", "€") ?: "€")
    val currencySymbol = _currencySymbol.asStateFlow()

    internal val _pendingInAppReviewPrompt = MutableStateFlow(false)
    val pendingInAppReviewPrompt = _pendingInAppReviewPrompt.asStateFlow()

    fun consumeInAppReviewPrompt() {
        _pendingInAppReviewPrompt.value = false
    }

    internal fun syncCurrencyFromHousehold(household: Household?) {
        val code = household?.currencyCode?.takeIf { it.isNotBlank() } ?: CurrencyFormatter.DEFAULT_CURRENCY_CODE
        val symbol = CurrencyFormatter.symbolForCode(code)
        CurrencyFormatter.updateActiveCurrency(code)
        if (_currencySymbol.value != symbol) {
            _currencySymbol.value = symbol
        }
        val editor = prefs.edit().putString("currency_symbol", symbol).putString("currency_code", code)
        if (household?.id == LOCAL_GUEST_HOUSEHOLD_ID) {
            editor.putString(SessionIsolationGuard.PREF_GUEST_CURRENCY_CODE, code)
        }
        editor.apply()
    }

    internal val _launchWithChooser = MutableStateFlow(prefs.getBoolean("launch_with_chooser", false))
    val launchWithChooser = _launchWithChooser.asStateFlow()

    internal val _showQuickActionChooser = MutableStateFlow(false)
    val showQuickActionChooser = _showQuickActionChooser.asStateFlow()

    internal val _showVoiceInputDialog = MutableStateFlow(false)
    val showVoiceInputDialog = _showVoiceInputDialog.asStateFlow()

    internal val _showExodologioManagerDialog = MutableStateFlow(false)
    val showExodologioManagerDialog = _showExodologioManagerDialog.asStateFlow()

    internal val _showBurgerMenu = MutableStateFlow(false)
    val showBurgerMenu = _showBurgerMenu.asStateFlow()

    internal val _showUserProfileDialog = MutableStateFlow(false)
    val showUserProfileDialog = _showUserProfileDialog.asStateFlow()

    internal val _showExodologioDetailsDialog = MutableStateFlow(false)
    val showExodologioDetailsDialog = _showExodologioDetailsDialog.asStateFlow()

    internal val _legalDocumentsInitialTab = MutableStateFlow<String?>(null)
    val legalDocumentsInitialTab = _legalDocumentsInitialTab.asStateFlow()

    internal val _showFinsayProPage = MutableStateFlow(false)
    val showFinsayProPage = _showFinsayProPage.asStateFlow()

    internal val _premiumPaywallReason = MutableStateFlow<String?>(null)
    val premiumPaywallReason = _premiumPaywallReason.asStateFlow()

    internal val _showExportReportDialog = MutableStateFlow(false)
    val showExportReportDialog = _showExportReportDialog.asStateFlow()

    internal val _showSavingsGoalDialog = MutableStateFlow(false)
    val showSavingsGoalDialog = _showSavingsGoalDialog.asStateFlow()

    internal val _showSavingsGoalsManagerDialog = MutableStateFlow(false)
    val showSavingsGoalsManagerDialog = _showSavingsGoalsManagerDialog.asStateFlow()

    internal val _editingSavingsGoal = MutableStateFlow<SavingsGoal?>(null)
    val editingSavingsGoal = _editingSavingsGoal.asStateFlow()

    internal val _showRecurringExpenseDialog = MutableStateFlow(false)
    val showRecurringExpenseDialog = _showRecurringExpenseDialog.asStateFlow()

    internal val _editingRecurringExpense = MutableStateFlow<RecurringExpense?>(null)
    val editingRecurringExpense = _editingRecurringExpense.asStateFlow()

    internal val _showRemindersManagerDialog = MutableStateFlow(false)
    val showRemindersManagerDialog = _showRemindersManagerDialog.asStateFlow()

    internal val _dismissedReminderKeys = MutableStateFlow(
        prefs.getStringSet("dismissed_reminder_keys", emptySet()).orEmpty().toSet()
    )
    internal val _manualTriggeredReminderIds = MutableStateFlow<Set<Long>>(emptySet())
    internal val _reminderClockTickMs = MutableStateFlow(System.currentTimeMillis())

    internal val _showReceiptScanDialog = MutableStateFlow(false)
    val showReceiptScanDialog = _showReceiptScanDialog.asStateFlow()

    internal val _monthlyVoiceUsage = MutableStateFlow(prefs.getInt(getMonthlyVoiceUsageKey(), 0))
    val monthlyVoiceUsage = _monthlyVoiceUsage.asStateFlow()

    internal val _monthlyReceiptScanUsage = MutableStateFlow(
        prefs.getInt(getMonthlyReceiptScanUsageKey(), 0)
    )
    val monthlyReceiptScanUsage = _monthlyReceiptScanUsage.asStateFlow()

    val pendingBankTransactions: StateFlow<List<PendingBankTransaction>> = combine(
        BankNotificationHolder.pendingTransactions,
        _currentHousehold
    ) { transactions, household ->
        BankNotificationHolder.filterForHousehold(transactions, household?.id.orEmpty())
    }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    internal val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage = _snackbarMessage.asStateFlow()

    internal val _dailyReminderEnabled = MutableStateFlow(com.example.reminder.DailyReminderManager.isReminderEnabled(getApplication()))
    val dailyReminderEnabled = _dailyReminderEnabled.asStateFlow()

    internal val _dailyReminderHour = MutableStateFlow(com.example.reminder.DailyReminderManager.getReminderHour(getApplication()))
    val dailyReminderHour = _dailyReminderHour.asStateFlow()

    internal val _dailyReminderMinute = MutableStateFlow(com.example.reminder.DailyReminderManager.getReminderMinute(getApplication()))
    val dailyReminderMinute = _dailyReminderMinute.asStateFlow()

    internal val _bankAutoCatcherEnabled = MutableStateFlow(
        BankNotificationSystemManager.isAutoCatcherActiveForPro(getApplication())
    )
    val bankAutoCatcherEnabled: StateFlow<Boolean> = _bankAutoCatcherEnabled.asStateFlow()

    // v1.1.3: Subscription & Bill Shock Radar, ECB Rates, Monthly Pulse
    internal val _smartRadarNotificationsEnabled = MutableStateFlow(
        RadarDismissStore.isRadarNotificationsEnabled(getApplication())
    )
    val smartRadarNotificationsEnabled: StateFlow<Boolean> = _smartRadarNotificationsEnabled.asStateFlow()

    internal val _dismissedRadarKeys = MutableStateFlow(
        RadarDismissStore.getDismissedKeys(getApplication())
    )
    val dismissedRadarKeys: StateFlow<Set<String>> = _dismissedRadarKeys.asStateFlow()

    internal val _canceledSubscriptions = MutableStateFlow<List<SavingsImpactHelper.CanceledSubscriptionEntry>>(
        SavingsImpactStore.getCanceledSubscriptions(getApplication(), prefs.getString("last_household_id", null))
    )
    val canceledSubscriptions: StateFlow<List<SavingsImpactHelper.CanceledSubscriptionEntry>> =
        _canceledSubscriptions.asStateFlow()

    internal val _lockedSurplusWeekKeys = MutableStateFlow<Set<String>>(
        SavingsImpactStore.getLockedWeekKeys(getApplication(), prefs.getString("last_household_id", null))
    )
    val lockedSurplusWeekKeys: StateFlow<Set<String>> = _lockedSurplusWeekKeys.asStateFlow()

    internal val _lastShownPulseMonthKey = MutableStateFlow(
        prefs.getString("last_shown_monthly_pulse_month", "").orEmpty()
    )
    val lastShownPulseMonthKey: StateFlow<String> = _lastShownPulseMonthKey.asStateFlow()

    internal val _showPrivacyConsentDialog = MutableStateFlow(false)
    val showPrivacyConsentDialog = _showPrivacyConsentDialog.asStateFlow()

    val allRecurringExpenses: StateFlow<List<RecurringExpense>> = repository.allRecurringExpenses
        .map { RecurringExpenseAutoProcessor.deduplicateRecurringExpenses(it) }
        .catch { t ->
            Log.e("OikoNomosVM", "allRecurringExpenses flow error: ${t.message}", t)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    internal val _allSavingsGoals = MutableStateFlow<List<SavingsGoal>>(emptyList())
    val allSavingsGoals: StateFlow<List<SavingsGoal>> = _allSavingsGoals.asStateFlow()

    val filteredExpenses: StateFlow<List<Expense>> = combine(
        allExpenses,
        allMembers,
        allCategories,
        combine(
            _selectedMemberFilter,
            _selectedCategoryFilter,
            _searchQuery,
            _activeSpecialFilter,
            _advancedFilter
        ) { memberId, catId, query, special, advanced ->
            ExpenseFilterCriteria(memberId, catId, query, special, advanced)
        }
    ) { expenses, members, categories, criteria ->
        val memberId = criteria.memberId
        val catId = criteria.catId
        val query = criteria.query
        val special = criteria.special
        val adv = criteria.advanced

        expenses.filter { exp ->
            val matchMember = when {
                special?.exactMemberId != null -> true
                memberId == null -> true
                memberId == -1L -> {
                    exp.splitType == "ALL_FAMILY" &&
                        AnalyticsExpenseFilterHelper.resolveMembersForExpense(exp, members).isEmpty()
                }
                else -> {
                    val ids = exp.memberIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }
                    val assigned = AnalyticsExpenseFilterHelper.resolveMembersForExpense(exp, members)
                    ids.contains(memberId) ||
                        assigned.any { it.id == memberId } ||
                        (exp.splitType == "ALL_FAMILY" && assigned.isEmpty())
                }
            }

            val matchCat = catId == null || AnalyticsExpenseFilterHelper.matchesCategory(exp, catId, categories)

            val matchSpecial = special == null ||
                AnalyticsExpenseFilterHelper.matchesSpecialExpenseFilter(exp, special, members)

            val matchQuery = if (query.isBlank()) {
                true
            } else {
                val q = GreekVoiceParser.normalizeGreek(query.trim())
                val titleNorm = GreekVoiceParser.normalizeGreek(exp.title)
                val catNorm = GreekVoiceParser.normalizeGreek(exp.categoryName)
                val membersNorm = GreekVoiceParser.normalizeGreek(exp.memberNamesDisplay)
                val noteNorm = GreekVoiceParser.normalizeGreek(exp.note)
                titleNorm.contains(q) || catNorm.contains(q) || membersNorm.contains(q) || noteNorm.contains(q)
            }

            val matchMin = adv.minAmount == null || exp.amount >= (adv.minAmount - 0.0001)
            val matchMax = adv.maxAmount == null || exp.amount <= (adv.maxAmount + 0.0001)
            val matchStart = adv.startDateMs == null || exp.timestamp >= adv.startDateMs
            val matchEnd = adv.endDateMs == null || exp.timestamp <= adv.endDateMs
            val matchPayer = adv.payerMemberId == null ||
                exp.resolveReconciledPayers(members).any { it.id == adv.payerMemberId }

            matchMember && matchCat && matchSpecial && matchQuery &&
                matchMin && matchMax && matchStart && matchEnd && matchPayer
        }
    }
        .flowOn(Dispatchers.Default)
        .catch { t ->
            Log.e("OikoNomosVM", "filteredExpenses flow error: ${t.message}", t)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val filteredIncomes: StateFlow<List<Income>> = combine(
        allIncomes,
        allMembers,
        combine(_selectedMemberFilter, _searchQuery, _activeSpecialFilter, _advancedFilter) { memberId, query, special, adv ->
            IncomeFilterCriteria(memberId, query, special, adv)
        }
    ) { incomes, members, criteria ->
        val memberId = criteria.memberId
        val query = criteria.query
        val special = criteria.special
        val adv = criteria.advanced

        incomes.filter { inc ->
            val matchMember = when {
                special?.exactMemberId != null -> true
                memberId == null -> true
                memberId == -1L -> inc.memberId == 0L || members.none { it.id == inc.memberId }
                else -> inc.memberId == memberId || inc.memberId == 0L
            }
            val matchSpecial = special == null ||
                AnalyticsExpenseFilterHelper.matchesSpecialIncomeFilter(inc, special, members)
            val matchQuery = if (query.isBlank()) {
                true
            } else {
                val q = GreekVoiceParser.normalizeGreek(query.trim())
                val titleNorm = GreekVoiceParser.normalizeGreek(inc.title)
                val catNorm = GreekVoiceParser.normalizeGreek(inc.category)
                val memberNorm = GreekVoiceParser.normalizeGreek(inc.memberName)
                val noteNorm = GreekVoiceParser.normalizeGreek(inc.note)
                titleNorm.contains(q) || catNorm.contains(q) || memberNorm.contains(q) || noteNorm.contains(q)
            }
            val matchMin = adv.minAmount == null || inc.amount >= (adv.minAmount - 0.0001)
            val matchMax = adv.maxAmount == null || inc.amount <= (adv.maxAmount + 0.0001)
            val matchStart = adv.startDateMs == null || inc.timestamp >= adv.startDateMs
            val matchEnd = adv.endDateMs == null || inc.timestamp <= adv.endDateMs
            val matchPayer = adv.payerMemberId == null || inc.memberId == adv.payerMemberId
            matchMember && matchSpecial && matchQuery &&
                matchMin && matchMax && matchStart && matchEnd && matchPayer
        }
    }
        .flowOn(Dispatchers.Default)
        .catch { t ->
            Log.e("OikoNomosVM", "filteredIncomes flow error: ${t.message}", t)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // 4.2 + 1.5: Exact day & exact hour:minute trigger (no false display on wrong day/time or household switch)
    val activeDueReminders: StateFlow<List<RecurringExpense>> = combine(
        allRecurringExpenses,
        _dismissedReminderKeys,
        _manualTriggeredReminderIds,
        combine(currentHouseholdRole, _currentHousehold, _reminderClockTickMs) { role, household, nowMs ->
            Triple(role, household?.id.orEmpty(), nowMs)
        }
    ) { allRecurring, dismissedKeys, manualTriggered, (role, hid, nowMs) ->
        if (!role.canManageMembersAndCategories) return@combine emptyList()
        allRecurring.filter { rec ->
            if (!rec.isActive) return@filter false
            val periodKey = RecurringScheduleHelper.periodKeyFor(rec, nowMs)
            val dismissKey = "${hid}|${rec.id}|${periodKey}"
            if (dismissedKeys.contains(dismissKey)) return@filter false
            if (manualTriggered.contains(rec.id)) return@filter true
            RecurringScheduleHelper.isReminderDueAtExactTime(rec, nowMs)
        }
    }
        .flowOn(Dispatchers.Default)
        .catch { t ->
            Log.e("OikoNomosVM", "activeDueReminders flow error: ${t.message}", t)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        try {
            auth.setLanguageCode(com.example.util.Localization.Language.fromCode(_appLanguage.value).firebaseCode)
        } catch (t: Throwable) {
            Log.w("OikoNomosVM", "auth.setLanguageCode warning: ${t.message}")
        }

        CurrencyFormatter.updateActiveCurrency(_currencySymbol.value)
        viewModelScope.launch(coroutineExceptionHandler) {
            _currentHousehold.collect { household ->
                if (household != null) {
                    syncCurrencyFromHousehold(household)
                }
            }
        }

        val existingUser = try { auth.currentUser } catch (_: Throwable) { null }
        val roomOwnerUid = getRoomOwnerUid()
        val shouldClearLocalRoomOnStart = SessionIsolationGuard.shouldWipeRoomOnStartup(
            firebaseCurrentUid = existingUser?.uid,
            roomOwnerUid = roomOwnerUid,
            isGuestModeActive = _isGuestModeActive.value
        )

        val clearJob = viewModelScope.launch(Dispatchers.IO + coroutineExceptionHandler) {
            storageMutex.withLock {
                if (shouldClearLocalRoomOnStart) {
                    try {
                        // If a crash occurred right after Guest -> Cloud transition and Vault wasn't written yet,
                        // preserve Guest rows to the isolated Guest Vault BEFORE wiping Room for the cloud user.
                        if (roomOwnerUid == LOCAL_GUEST_UID && existingUser != null &&
                            !SessionIsolationGuard.LocalGuestVaultStorage.exists(getApplication<Application>().filesDir)
                        ) {
                            syncDelegate.writeCurrentRoomSnapshotToGuestVaultUnlocked()
                        }
                        repository.clearAllData()
                        setRoomOwnerUidSync(existingUser?.uid.orEmpty())
                    } catch (t: Throwable) {
                        Log.d("OikoNomosVM", "Room clear on user switch/logged-out start: ${t.message}")
                    }
                } else if (existingUser != null && prefs.getString(SessionIsolationGuard.PREF_ROOM_OWNER_UID, null) == null) {
                    setRoomOwnerUidSync(existingUser.uid)
                } else if (existingUser == null && _isGuestModeActive.value && roomOwnerUid == LOCAL_GUEST_UID &&
                    prefs.getString(SessionIsolationGuard.PREF_ROOM_OWNER_UID, null) == null
                ) {
                    setRoomOwnerUidSync(LOCAL_GUEST_UID)
                }
            }
        }
        roomClearJob = clearJob

        _allExpenses.value = emptyList()
        _allIncomes.value = emptyList()
        _allMembers.value = emptyList()
        _allCategories.value = emptyList()
        _allSavingsGoals.value = emptyList()
        lastHouseholdSavingsGoals = emptyList()
        lastUserSavingsGoals = emptyList()
        savingsGoalCloudIdByLocalId.clear()
        recurringCloudIdByLocalId.clear()
        pendingLocalSavingsGoals.clear()
        pendingDeletedSavingsGoals.clear()
        inFlightCreateGoalKeys.clear()
        _isInitialExpensesLoading.value = true

        if (existingUser != null) {
            try {
                if (roomOwnerUid.isBlank() || roomOwnerUid != existingUser.uid) {
                    prefs.edit().putString("cached_active_uid", existingUser.uid).apply()
                }
                if (isUserVerified(existingUser)) {
                    val cachedProfile = authDelegate.loadUserProfileFromPrefs()
                    if (cachedProfile != null && (cachedProfile.uid == existingUser.uid || cachedProfile.email.equals(existingUser.email, ignoreCase = true))) {
                        _userProfile.value = cachedProfile
                        val cachedColor = com.example.util.AppBrandColorPolicy.sanitize(cachedProfile.appBrandColorArgb)
                        if (cachedColor != com.example.util.AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB) {
                            _appBrandColorArgb.value = cachedColor
                            com.example.util.AppBrandColorPolicy.saveUserColor(prefs, existingUser.uid, cachedColor)
                        }
                    }
                    recomputeProEntitlement()
                    val prewarmHid = getOrEnsureHouseholdId(existingUser)
                    if (prewarmHid.isNotBlank()) {
                        viewModelScope.launch(coroutineExceptionHandler) {
                            try {
                                clearJob.join()
                                observeHouseholdData(prewarmHid)
                            } catch (t: Throwable) {
                                if (t is CancellationException) throw t
                                Log.w("OikoNomosVM", "Prewarm hid observation error: ${t.message}")
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.w("OikoNomosVM", "Startup prewarm warning: ${t.message}")
            }
            viewModelScope.launch(coroutineExceptionHandler) {
                try {
                    existingUser.reload().await()
                    val refreshed = auth.currentUser ?: existingUser
                    if (!isUserVerified(refreshed)) {
                        _isUserVerifiedState.value = false
                        cancelAllSyncJobs()
                    }
                } catch (e: FirebaseAuthInvalidUserException) {
                    Log.w("OikoNomosVM", "Startup user no longer valid: ${e.message}")
                    signOutUser()
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    Log.w("OikoNomosVM", "Startup reload warning: ${t.message}")
                }
            }
        } else if (_isGuestModeActive.value) {
            syncDelegate.initializeLocalGuestMode()
        } else {
            _isInitialExpensesLoading.value = false
        }

        currentHousehold
            .map { it?.id }
            .distinctUntilChanged()
            .onEach { hid -> reloadSavingsImpactForHousehold(hid) }
            .launchIn(viewModelScope)

        var lastObservedUid: String? = null
        auth.addAuthStateListener { firebaseAuth ->
            try {
                if (suppressAuthStateListener) return@addAuthStateListener
                val user = firebaseAuth.currentUser
                val currentUid = user?.uid
                _isAuthInitialized.value = true
                val verified = isUserVerified(user)
                _isUserVerifiedState.value = verified
                _notificationConsentCompleted.value = prefs.getBoolean("notification_consent_handled_${currentUid ?: "guest"}", false)
                val activeOwner = getRoomOwnerUid()
                val isOwnerMismatch = if (user != null) {
                    activeOwner != user.uid
                } else {
                    activeOwner.isNotBlank() && activeOwner != LOCAL_GUEST_UID
                }
                if (isOwnerMismatch) {
                    syncDelegate.resetStateForUserSwitch(user, currentUid)
                }

                if (user != null) {
                    _isGuestModeActive.value = false
                    _showAuthScreen.value = false
                    prefs.edit()
                        .putBoolean(PREF_GUEST_MODE_ACTIVE, false)
                        .putString("cached_active_uid", user.uid)
                        .apply()
                    _currentUser.value = user
                    recomputeProEntitlement()
                    val uidChanged = lastObservedUid != currentUid
                    lastObservedUid = currentUid
                    if (uidChanged || isOwnerMismatch) {
                        _appBrandColorArgb.value = com.example.util.AppBrandColorPolicy.loadUserColor(prefs, user.uid)
                    }
                    val guestAcceptedLegal = prefs.getString("legal_accepted_version_$LOCAL_GUEST_UID", "") ==
                        com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION
                    if (guestAcceptedLegal && prefs.getString("legal_accepted_version_${user.uid}", "") !=
                        com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION
                    ) {
                        val guestAcceptedAt = prefs.getLong("legal_accepted_at_$LOCAL_GUEST_UID", System.currentTimeMillis())
                        prefs.edit()
                            .putString("legal_accepted_version_${user.uid}", com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION)
                            .putLong("legal_accepted_at_${user.uid}", guestAcceptedAt)
                            .apply()
                    }
                    val acceptedLocally = prefs.getString("legal_accepted_version_${user.uid}", "") ==
                        com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION ||
                        _userProfile.value?.takeIf { it.uid == user.uid }?.acceptedLegalVersion ==
                        com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION
                    _hasAcceptedCurrentLegal.value = acceptedLocally
                    if (acceptedLocally) {
                        _isLegalStatusResolved.value = true
                    } else if (uidChanged || isOwnerMismatch) {
                        _isLegalStatusResolved.value = false
                    }
                    if (verified) {
                        if (_currentHousehold.value?.id == LOCAL_GUEST_HOUSEHOLD_ID) {
                            _currentHousehold.value = null
                            _userHouseholds.value = emptyList()
                        }
                        syncDelegate.seedInitialHouseholdPlaceholderOnAuth(user)
                        if (uidChanged || isOwnerMismatch || _userProfile.value == null) {
                            _isInitialExpensesLoading.value = true
                            _showWelcomeCarousel.value = false
                            scheduleLoadUserProfileAndHousehold(user)
                        }
                    }
                } else {
                    _currentUser.value = null
                    _isUserVerifiedState.value = false
                    val guestAcceptedLegal = prefs.getString("legal_accepted_version_$LOCAL_GUEST_UID", "") ==
                        com.example.ui.components.LegalConstants.CURRENT_LEGAL_VERSION
                    _hasAcceptedCurrentLegal.value = guestAcceptedLegal
                    _isLegalStatusResolved.value = true
                    _userProfile.value = null
                    _householdActivities.value = emptyList()
                    lastObservedUid = null
                    recomputeProEntitlement()
                    val guestActive = prefs.getBoolean(PREF_GUEST_MODE_ACTIVE, false)
                    _isGuestModeActive.value = guestActive
                    if (guestActive) {
                        _appBrandColorArgb.value = com.example.util.AppBrandColorPolicy.loadGuestColor(prefs)
                        syncDelegate.initializeLocalGuestMode()
                    } else {
                        _appBrandColorArgb.value = com.example.util.AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB
                        _showAuthScreen.value = true
                        _isInitialExpensesLoading.value = false
                    }
                }
            } catch (t: Throwable) {
                Log.e("OikoNomosVM", "AuthStateListener error: ${t.message}", t)
                _isAuthInitialized.value = true
            }
        }
        if (!_isAuthInitialized.value) {
            viewModelScope.launch(coroutineExceptionHandler) {
                kotlinx.coroutines.delay(2_000L)
                if (!_isAuthInitialized.value) {
                    _currentUser.value = auth.currentUser
                    _isUserVerifiedState.value = isUserVerified(auth.currentUser)
                    _isAuthInitialized.value = true
                }
            }
        }
        startReminderClockIfNeeded()
    }

    internal fun startReminderClockIfNeeded() {
        if (reminderClockJob?.isActive == true) return
        reminderClockJob = viewModelScope.launch(coroutineExceptionHandler) {
            while (true) {
                kotlinx.coroutines.delay(60_000L)
                if (allRecurringExpenses.value.any { it.isActive }) {
                    _reminderClockTickMs.value = System.currentTimeMillis()
                }
            }
        }
    }

    internal fun pauseReminderClock() {
        reminderClockJob?.cancel()
        reminderClockJob = null
    }

    override fun onCleared() {
        super.onCleared()
        networkMonitor.unregister()
        undoCountdownJob?.cancel()
        pauseReminderClock()
        cancelAllSyncJobs()
    }

    internal fun trackSyncStart() {
        _activeSyncOperations.value = _activeSyncOperations.value + 1
    }

    internal fun trackSyncEnd() {
        _activeSyncOperations.value = (_activeSyncOperations.value - 1).coerceAtLeast(0)
    }

    internal fun cancelAllSyncJobs() {
        syncDelegate.clearOnboardingCandidate()
        householdJob?.cancel()
        expensesSyncJob?.cancel()
        userExpensesSyncJob?.cancel()
        incomesSyncJob?.cancel()
        userIncomesSyncJob?.cancel()
        membersSyncJob?.cancel()
        userMembersSyncJob?.cancel()
        categoriesSyncJob?.cancel()
        userCategoriesSyncJob?.cancel()
        savingsGoalsSyncJob?.cancel()
        userSavingsGoalsSyncJob?.cancel()
        recurringSyncJob?.cancel()
        userRecurringSyncJob?.cancel()
        activitySyncJob?.cancel()
        userProfileSyncJob?.cancel()
        userHouseholdsSyncJob?.cancel()
    }

    internal fun scheduleLoadUserProfileAndHousehold(user: FirebaseUser, force: Boolean = false) =
        syncDelegate.scheduleLoadUserProfileAndHousehold(user, force)

    internal suspend fun loadUserProfileAndHousehold(user: FirebaseUser) =
        syncDelegate.loadUserProfileAndHousehold(user)

    internal fun observeHouseholdData(householdId: String) =
        syncDelegate.observeHouseholdData(householdId)

    internal fun observeUserData(userId: String) =
        syncDelegate.observeUserData(userId)

    internal suspend fun syncAndMergeMembers(
        incomingMembers: List<FirebaseMember>,
        explicitProfile: UserProfile? = null,
        explicitUser: FirebaseUser? = null,
        explicitHouseholdId: String? = null
    ) = structureDelegate.syncAndMergeMembers(incomingMembers, explicitProfile, explicitUser, explicitHouseholdId)

    internal suspend fun syncAndMergeCategories(
        incomingCats: List<FirebaseCategory>,
        explicitHouseholdId: String? = null,
        explicitUserId: String? = null
    ) = structureDelegate.syncAndMergeCategories(incomingCats, explicitHouseholdId, explicitUserId)

    internal fun logHouseholdActivity(
        actionType: String,
        targetType: String,
        summaryEl: String,
        summaryEn: String,
        amount: Double = 0.0,
        householdIdOverride: String? = null
    ) = syncDelegate.logHouseholdActivity(actionType, targetType, summaryEl, summaryEn, amount, householdIdOverride)

    internal fun syncMonthlyTotalForTimestamp(householdId: String, timestampMs: Long) =
        syncDelegate.syncMonthlyTotalForTimestamp(householdId, timestampMs)

    internal fun initializeLocalGuestMode(forceReload: Boolean = false) =
        syncDelegate.initializeLocalGuestMode(forceReload)

    fun checkHasLocalGuestData(onResult: (Boolean) -> Unit) {
        viewModelScope.launch(coroutineExceptionHandler) {
            val hasData = syncDelegate.hasLocalGuestDataToMigrate()
            onResult(hasData)
        }
    }

    internal suspend fun stageLocalGuestDataForMigration(targetUid: String) =
        syncDelegate.stageLocalGuestDataForMigration(targetUid)

    internal fun clearPendingGuestMigration() =
        syncDelegate.clearPendingGuestMigration()

    internal suspend fun snapshotGuestRoomToVaultIfOwned() =
        syncDelegate.snapshotGuestRoomToVaultIfOwned()

    internal fun snapshotGuestRoomToVaultAsync() =
        syncDelegate.snapshotGuestRoomToVaultAsync()

    internal fun clearLocalGuestVault() =
        syncDelegate.clearLocalGuestVault()

    internal suspend fun prepareLocalStateForCloudTransition(newUid: String) =
        syncDelegate.prepareLocalStateForCloudTransition(newUid)

    internal fun resolveDefaultPayerMembers(
        targetUserId: String? = null,
        household: Household? = _currentHousehold.value
    ): List<FamilyMember> {
        val uid = targetUserId ?: _currentUser.value?.uid ?: LOCAL_GUEST_UID
        val hid = household?.id.orEmpty()
        val localCsv = if (hid.isNotBlank() && uid.isNotBlank()) getLocalDefaultPayersCsv(hid, uid) else null
        return DefaultPayerHelper.resolveEffectiveDefaultPayers(
            uid = uid,
            household = household,
            members = _allMembers.value,
            localOverrideCsv = localCsv
        )
    }

    internal fun resolveDefaultPayerMember(targetUserId: String? = null): FamilyMember? {
        return resolveDefaultPayerMembers(targetUserId).firstOrNull()
    }

    internal fun getMonthlyVoiceUsageKey(): String {
        val uid = _currentUser.value?.uid ?: auth.currentUser?.uid ?: "guest"
        val monthKey = SimpleDateFormat("yyyy_MM", Locale.ROOT).format(Date())
        return "voice_usage_${uid}_${monthKey}"
    }

    // =========================================================================
    // Public API (Preserved 100% + Features 1.1..4.2)
    // =========================================================================

    fun getOrEnsureHouseholdId(user: FirebaseUser? = null): String =
        householdDelegate.getOrEnsureHouseholdId(user)

    fun getUserRoleForHousehold(household: Household?, user: FirebaseUser? = _currentUser.value): HouseholdRole =
        householdDelegate.getUserRoleForHousehold(household, user)

    fun isUserCreatorOfHousehold(household: Household?): Boolean = getUserRoleForHousehold(household) == HouseholdRole.CREATOR
    fun isUserOwnerOfHousehold(household: Household?): Boolean = isUserCreatorOfHousehold(household)
    fun canUserManageMembersAndCategories(household: Household?): Boolean = getUserRoleForHousehold(household).canManageMembersAndCategories
    fun hasCreatorPermissions(): Boolean = _currentHousehold.value?.let { isUserCreatorOfHousehold(it) } ?: false
    fun hasOwnerPermissions(): Boolean = _currentHousehold.value?.let { canUserManageMembersAndCategories(it) } ?: false

    fun clearVerifiedUserLookupState() { _verifiedUserLookupState.value = VerifiedUserLookupState.Idle }
    fun createHousehold(familyName: String) = householdDelegate.createHousehold(familyName)
    fun joinHousehold(code: String, role: String? = null) = householdDelegate.joinHousehold(code, role)
    fun generateHouseholdInvite(household: Household, role: HouseholdRole) = householdDelegate.generateHouseholdInvite(household, role)
    fun clearActiveHouseholdInvite() { _activeHouseholdInvite.value = null }
    fun handleIncomingInviteCode(code: String) = householdDelegate.handleIncomingInviteCode(code)
    fun consumePendingIncomingInviteCode() { _pendingIncomingInviteCode.value = null }
    fun updateHouseholdInviteRole(role: String) = householdDelegate.updateHouseholdInviteRole(role)
    fun searchVerifiedUserForSharing(email: String, householdId: String) = householdDelegate.searchVerifiedUserForSharing(email, householdId)
    fun shareHouseholdWithVerifiedUser(householdId: String, targetUser: UserProfile, role: HouseholdRole) = householdDelegate.shareHouseholdWithVerifiedUser(householdId, targetUser, role)
    fun updateSharedUserRole(householdId: String, targetUid: String, targetEmail: String, newRole: HouseholdRole) = householdDelegate.updateSharedUserRole(householdId, targetUid, targetEmail, newRole)
    fun removeSharedUserFromHousehold(householdId: String, targetUid: String, targetEmail: String) = householdDelegate.removeSharedUserFromHousehold(householdId, targetUid, targetEmail)
    fun inviteMemberByEmail(email: String, role: String = "REGISTAR", context: Context? = null, onComplete: ((Boolean, String) -> Unit)? = null) = householdDelegate.inviteMemberByEmail(email, role, context, onComplete)
    fun removeMemberByEmail(email: String) = householdDelegate.removeMemberByEmail(email)
    fun assignUserDefaultPayer(targetUid: String, memberId: Long?) =
        householdDelegate.assignUserDefaultPayers(_currentHousehold.value?.id.orEmpty(), targetUid, listOfNotNull(memberId))
    fun assignUserDefaultPayers(householdId: String, targetUid: String, memberIds: List<Long>) =
        householdDelegate.assignUserDefaultPayers(householdId, targetUid, memberIds)
    fun isCurrentUserPro(): Boolean = _isProUser.value
    fun isPersonalPro(): Boolean = _isPersonalProUser.value

    internal fun syncBankCatcherProEntitlement() {
        val isPro = isCurrentUserPro()
        BankNotificationSystemManager.setProEntitled(getApplication(), isPro)
        val active = isPro && BankNotificationSystemManager.isAutoCatcherEnabled(getApplication())
        _bankAutoCatcherEnabled.value = active
        if (active) {
            com.example.service.BankNotificationListenerService.requestRebindIfPossible(getApplication())
        } else {
            com.example.service.BankNotificationListenerService.requestUnbindIfActive()
        }
    }
    fun deleteHousehold(household: Household) = householdDelegate.deleteHousehold(household)
    suspend fun refreshUserHouseholds() = householdDelegate.refreshUserHouseholds()
    fun isMyHousehold(household: Household): Boolean = isUserCreatorOfHousehold(household)
    fun leaveSharedHousehold(household: Household) = householdDelegate.leaveSharedHousehold(household)
    fun renameHousehold(householdId: String, newName: String) = householdDelegate.renameHousehold(householdId, newName)
    fun renameCurrentHousehold(newName: String) = householdDelegate.renameCurrentHousehold(newName)
    fun updateHouseholdCurrency(householdId: String, currencyCode: String) = householdDelegate.updateHouseholdCurrency(householdId, currencyCode)
    fun updateHouseholdSplitRules(config: HouseholdSplitConfig) = householdDelegate.updateHouseholdSplitRules(config)
    fun selectSharedProHousehold(householdId: String?) = householdDelegate.selectSharedProHousehold(householdId)
    fun createNewExodologio(
        name: String,
        currencyCode: String = "EUR"
    ) = householdDelegate.createNewExodologio(
        name = name,
        currencyCode = currencyCode
    )
    fun switchExodologio(household: Household) = householdDelegate.switchExodologio(household)

    fun onAppBackgrounded() = syncDelegate.onAppBackgrounded()
    fun onAppResumed() = syncDelegate.onAppResumed()
    fun refreshCloudSync() = syncDelegate.refreshCloudSync()
    fun loadOlderHistory() = syncDelegate.loadOlderHistory(silent = false)

    fun acceptNotificationConsent() = authDelegate.acceptNotificationConsent()
    fun skipNotificationConsent() = authDelegate.skipNotificationConsent()
    fun isUserVerified(user: FirebaseUser?): Boolean = authDelegate.isUserVerified(user)
    fun checkEmailVerification(onResult: (Boolean) -> Unit) = authDelegate.checkEmailVerification(onResult)
    fun resendVerificationEmail(onSuccess: () -> Unit, onError: (String) -> Unit) = authDelegate.resendVerificationEmail(onSuccess, onError)
    fun sendPasswordResetEmail(email: String, onSuccess: () -> Unit, onError: (String) -> Unit) = authDelegate.sendPasswordResetEmail(email, onSuccess, onError)
    fun signInWithEmail(email: String, pass: String, onSuccess: () -> Unit, onError: (String) -> Unit) = authDelegate.signInWithEmail(email, pass, onSuccess, onError)
    fun signUpWithEmail(
        firstName: String,
        lastName: String,
        birthDate: String,
        phoneNumber: String,
        occupation: String,
        city: String,
        email: String,
        pass: String,
        acceptedLegalVersion: String = "",
        acceptedLegalAt: Long = 0L,
        transferLocalData: Boolean = false,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) = authDelegate.signUpWithEmail(
        firstName, lastName, birthDate, phoneNumber, occupation, city, email, pass,
        acceptedLegalVersion, acceptedLegalAt, transferLocalData, onSuccess, onError
    )
    fun signInWithGoogleToken(
        idToken: String,
        isSignUpMode: Boolean = false,
        acceptedLegalVersion: String = "",
        acceptedLegalAt: Long = 0L,
        transferLocalData: Boolean = false,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) = authDelegate.signInWithGoogleToken(
        idToken, isSignUpMode, acceptedLegalVersion, acceptedLegalAt, transferLocalData, onSuccess, onError
    )
    fun acceptCurrentLegalTerms() = authDelegate.acceptCurrentLegalTerms()
    fun signOutUser() = authDelegate.signOutUser()
    fun factoryResetAndSignOut() = authDelegate.factoryResetAndSignOut()
    fun deleteCurrentUserAccount() = authDelegate.deleteCurrentUserAccount()
    fun deleteCurrentUserAccountWithPassword(
        password: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) = authDelegate.deleteCurrentUserAccountWithPassword(password, onSuccess, onError)
    fun deleteCurrentUserAccountWithGoogleToken(
        idToken: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) = authDelegate.deleteCurrentUserAccountWithGoogleToken(idToken, onSuccess, onError)
    fun updateUserDisplayName(newName: String) = authDelegate.updateUserDisplayName(newName)
    fun updateUserFullProfile(firstName: String, lastName: String, birthDate: String, phoneNumber: String, occupation: String, city: String, onSuccess: () -> Unit = {}, onError: (String) -> Unit = {}) =
        authDelegate.updateUserFullProfile(firstName, lastName, birthDate, phoneNumber, occupation, city, onSuccess, onError)
    fun updateUserProfilePhoto(photoUrl: String) = authDelegate.updateUserProfilePhoto(photoUrl)
    fun acceptPrivacyConsent() = authDelegate.acceptPrivacyConsent()
    fun openPrivacyConsentDialog() { _showPrivacyConsentDialog.value = true }
    fun dismissPrivacyConsentDialog() { _showPrivacyConsentDialog.value = false }
    fun dismissOnboardingCarousel() = authDelegate.dismissOnboardingCarousel()
    fun dismissWelcomeCarousel() = authDelegate.dismissWelcomeCarousel()
    fun saveOnboardingMonthlyBudgetBaseline(amount: Double) {
        val safeAmount = if (amount.isFinite() && amount > 0.0) amount else 0.0
        val uid = auth.currentUser?.uid ?: _currentUser.value?.uid ?: LOCAL_GUEST_UID
        _onboardingMonthlyBudgetBaseline.value = safeAmount
        prefs.edit()
            .putLong("onboarding_monthly_budget_baseline_$uid", safeAmount.toRawBits())
            .apply()
    }
    fun openOnboardingGuide() {
        dismissAllSubPages()
        _showOnboardingCarousel.value = true
    }

    // Transactions, Undo, Settle-Up, Smart Learning, Voice, Receipt, Bank
    fun refreshMonthlyVoiceUsage() { _monthlyVoiceUsage.value = prefs.getInt(getMonthlyVoiceUsageKey(), 0) }
    fun refreshMonthlyReceiptScanUsage() {
        _monthlyReceiptScanUsage.value = prefs.getInt(getMonthlyReceiptScanUsageKey(), 0)
    }
    fun getMonthlyReceiptScanUsageKey(nowMillis: Long = System.currentTimeMillis()): String =
        com.example.util.FreePlanLimitsHelper.ocrQuotaPrefsKeyForTimestamp(nowMillis)
    fun canPerformReceiptScan(): Boolean {
        val used = prefs.getInt(getMonthlyReceiptScanUsageKey(), 0)
        _monthlyReceiptScanUsage.value = used
        return com.example.util.FreePlanLimitsHelper.canPerformReceiptScan(isCurrentUserPro(), used)
    }
    fun recordReceiptScanUsed() {
        if (isCurrentUserPro()) return
        val key = getMonthlyReceiptScanUsageKey()
        val updated = prefs.getInt(key, 0) + 1
        prefs.edit().putInt(key, updated).apply()
        _monthlyReceiptScanUsage.value = updated
    }
    fun openVoiceInputDialog() = transactionDelegate.openVoiceInputDialog()
    fun dismissVoiceInputDialog() { _showVoiceInputDialog.value = false }
    fun openReceiptScanDialog() {
        refreshMonthlyReceiptScanUsage()
        if (!canPerformReceiptScan()) {
            showPremiumPaywall("ocr_receipt")
            showSnackbar(
                com.example.util.Localization.tr(
                    _appLanguage.value,
                    "Monthly limit of 10 free receipt scans reached. Upgrade to Pro for unlimited scans!",
                    "Συμπληρώσατε το μηνιαίο όριο των 10 δωρεάν σαρώσεων αποδείξεων. Αναβαθμίστε σε Pro για απεριόριστες!"
                )
            )
            return
        }
        _showReceiptScanDialog.value = true
    }
    fun dismissReceiptScanDialog() { _showReceiptScanDialog.value = false }
    fun suggestCategoryForMerchant(merchantOrText: String, merchantAfm: String = ""): ExpenseCategory? =
        transactionDelegate.suggestCategoryForMerchant(merchantOrText, merchantAfm)
    fun learnCategoryForMerchant(merchantOrText: String, categoryId: Long, categoryName: String, merchantAfm: String = "") =
        transactionDelegate.learnCategoryForMerchant(merchantOrText, categoryId, categoryName, merchantAfm)
    fun resolveSuggestedCategoryForBankTx(tx: PendingBankTransaction): ExpenseCategory? =
        transactionDelegate.resolveSuggestedCategoryForBankTx(tx)
    fun confirmBankTransaction(tx: PendingBankTransaction) = transactionDelegate.confirmBankTransaction(tx)
    fun dismissBankTransaction(tx: PendingBankTransaction) = transactionDelegate.dismissBankTransaction(tx)
    fun processVoiceInput(spokenText: String) = transactionDelegate.processVoiceInput(spokenText)
    fun cancelPendingExpense() = transactionDelegate.cancelPendingExpense()
    fun removePendingMultiVoiceExpense(index: Int) = transactionDelegate.removePendingMultiVoiceExpense(index)
    fun editPendingMultiVoiceExpense(index: Int) = transactionDelegate.editPendingMultiVoiceExpense(index)
    fun cancelPendingMultipleVoiceExpenses() = transactionDelegate.cancelPendingMultipleVoiceExpenses()
    fun confirmMultipleVoiceExpenses() = transactionDelegate.confirmMultipleVoiceExpenses()
    fun startReceiptBatchReview(receipts: List<com.example.util.ParsedReceiptData>) =
        transactionDelegate.startReceiptBatchReview(receipts)
    fun skipCurrentBatchReceipt() = transactionDelegate.skipCurrentBatchReceipt()
    fun cancelRemainingBatchReceipts() = transactionDelegate.cancelRemainingBatchReceipts()
    fun confirmVoiceExpense(title: String, amount: Double, categoryId: Long, categoryName: String, timestamp: Long, splitType: String, memberIds: List<Long>, memberNamesDisplay: String, originalPrompt: String, payerMemberId: Long = 0L, payerMemberName: String = "", payerMemberIdsCsv: String = "", payerAmountsCsv: String = "") =
        transactionDelegate.confirmVoiceExpense(title, amount, categoryId, categoryName, timestamp, splitType, memberIds, memberNamesDisplay, originalPrompt, payerMemberId, payerMemberName, payerMemberIdsCsv, payerAmountsCsv)
    fun confirmPendingExpense() = transactionDelegate.confirmPendingExpense()
    fun editPendingExpense() = transactionDelegate.editPendingExpense()
    fun dismissPendingVoiceIncome() = transactionDelegate.dismissPendingVoiceIncome()
    fun confirmVoiceIncome(
        title: String,
        amount: Double,
        category: String,
        memberId: Long,
        memberName: String,
        timestamp: Long,
        note: String = ""
    ) = transactionDelegate.confirmVoiceIncome(title, amount, category, memberId, memberName, timestamp, note)
    fun dismissPendingVoiceSettlement() = transactionDelegate.dismissPendingVoiceSettlement()
    fun confirmVoiceSettlement(
        fromMember: FamilyMember,
        toMember: FamilyMember,
        amount: Double,
        timestamp: Long = System.currentTimeMillis()
    ) = transactionDelegate.confirmVoiceSettlement(fromMember, toMember, amount, timestamp)
    fun openManualExpenseDialog(expense: Expense? = null) { _editingExpense.value = expense; _showManualExpenseDialog.value = true }
    fun dismissManualExpenseDialog() {
        transactionDelegate.clearPendingBankMerchantForLearning()
        if (_editingMultiVoiceIndex.value != null) {
            _editingMultiVoiceIndex.value = null
        } else if (_pendingReceiptQueue.value.isNotEmpty()) {
            _pendingReceiptQueue.value = emptyList()
            _receiptBatchProgress.value = null
        }
        _editingExpense.value = null
        _showManualExpenseDialog.value = false
    }
    fun saveExpense(id: Long = 0, title: String, amount: Double, categoryId: Long, categoryName: String, timestamp: Long, splitType: String, memberIds: List<Long>, memberNamesDisplay: String, note: String, payerMemberId: Long = 0L, payerMemberName: String = "", payerMemberIdsCsv: String = "", payerAmountsCsv: String = "") =
        transactionDelegate.saveExpense(id, title, amount, categoryId, categoryName, timestamp, splitType, memberIds, memberNamesDisplay, note, payerMemberId, payerMemberName, payerMemberIdsCsv, payerAmountsCsv)
    fun bulkUpdateExpenseCategory(expenseIds: Set<Long>, targetCategory: ExpenseCategory) =
        transactionDelegate.bulkUpdateExpenseCategory(expenseIds, targetCategory)
    fun bulkDeleteTransactions(expenseIds: Set<Long>, incomeIds: Set<Long>) =
        transactionDelegate.bulkDeleteTransactions(expenseIds, incomeIds)
    fun duplicateExpenseToday(expense: Expense) = transactionDelegate.duplicateExpenseToday(expense)
    fun deleteExpense(expense: Expense) = transactionDelegate.deleteExpense(expense)
    fun openManualIncomeDialog(income: Income? = null) { _editingIncome.value = income; _showManualIncomeDialog.value = true }
    fun dismissManualIncomeDialog() { _editingIncome.value = null; _showManualIncomeDialog.value = false }
    fun saveIncome(
        id: Long = 0,
        title: String,
        amount: Double,
        memberId: Long,
        memberName: String,
        category: String,
        timestamp: Long,
        note: String,
        linkedExpenseCategoryId: String = "",
        linkedExpenseCategoryName: String = ""
    ) = transactionDelegate.saveIncome(
        id, title, amount, memberId, memberName, category, timestamp, note,
        linkedExpenseCategoryId, linkedExpenseCategoryName
    )
    fun deleteIncome(income: Income) = transactionDelegate.deleteIncome(income)
    fun undoPendingDeletion() = transactionDelegate.undoPendingDeletion()
    fun dismissUndoDeletion() = transactionDelegate.dismissUndoDeletion()
    fun recordSettlementTransfer(fromMember: FamilyMember, toMember: FamilyMember, amount: Double, targetPeriodTimestamp: Long) =
        transactionDelegate.recordSettlementTransfer(fromMember, toMember, amount, targetPeriodTimestamp)

    // Recurring Expenses, Reminders & Savings Goals (RBAC protected 4.2 + Frequencies 1.5)
    fun openSavingsGoalsManagerDialog() {
        dismissAllSubPages()
        _showSavingsGoalsManagerDialog.value = true
    }
    fun dismissSavingsGoalsManagerDialog() { _showSavingsGoalsManagerDialog.value = false }
    fun openSavingsGoalDialog(goal: SavingsGoal? = null) = recurringGoalsDelegate.openSavingsGoalDialog(goal)
    fun dismissSavingsGoalDialog() { _editingSavingsGoal.value = null; _showSavingsGoalDialog.value = false }
    fun saveSavingsGoal(
        id: Long,
        title: String,
        targetAmount: Double,
        currentAmount: Double,
        deadline: String,
        note: String,
        recordAsExpense: Boolean = false
    ) = recurringGoalsDelegate.saveSavingsGoal(id, title, targetAmount, currentAmount, deadline, note, recordAsExpense)
    fun deleteSavingsGoal(goal: SavingsGoal) = recurringGoalsDelegate.deleteSavingsGoal(goal)
    fun depositToGoal(
        goal: SavingsGoal,
        amount: Double,
        payerMember: FamilyMember? = null,
        note: String = ""
    ) = recurringGoalsDelegate.depositToGoal(goal, amount, payerMember, note)
    internal fun adjustLinkedGoalForExpenseDelta(expenseCloudId: String, amountDelta: Double) =
        recurringGoalsDelegate.adjustLinkedGoalForExpenseDelta(expenseCloudId, amountDelta)
    fun openRecurringExpenseDialog(recurring: RecurringExpense? = null) = recurringGoalsDelegate.openRecurringExpenseDialog(recurring)
    fun dismissRecurringExpenseDialog() { _editingRecurringExpense.value = null; _showRecurringExpenseDialog.value = false }
    fun saveRecurringExpense(id: Long, title: String, amount: Double, categoryId: Long, categoryName: String, dayOfMonth: Int, note: String, payerMemberId: Long = 0L, payerMemberName: String = "", reminderHour: Int = 9, reminderMinute: Int = 0, splitType: String = "ALL_FAMILY", memberIds: List<Long> = emptyList(), memberNamesDisplay: String = "Κοινό Οικογένειας", payerMemberIdsCsv: String = "", payerAmountsCsv: String = "", autoRegisterIfDue: Boolean = true, frequency: String = "MONTHLY", anchorMonth: Int = 0) =
        recurringGoalsDelegate.saveRecurringExpense(id, title, amount, categoryId, categoryName, dayOfMonth, note, payerMemberId, payerMemberName, reminderHour, reminderMinute, splitType, memberIds, memberNamesDisplay, payerMemberIdsCsv, payerAmountsCsv, autoRegisterIfDue, frequency, anchorMonth)
    fun deleteRecurringExpense(recurring: RecurringExpense) = recurringGoalsDelegate.deleteRecurringExpense(recurring)
    fun toggleRecurringActive(recurring: RecurringExpense) = recurringGoalsDelegate.toggleRecurringActive(recurring)
    fun executeRecurringExpenseNow(recurring: RecurringExpense) = recurringGoalsDelegate.executeRecurringExpenseNow(recurring)
    fun checkAndProcessDueRecurringExpenses(force: Boolean = false) = recurringGoalsDelegate.checkAndProcessDueRecurringExpenses(force)
    fun openRemindersManagerDialog() = recurringGoalsDelegate.openRemindersManagerDialog()
    fun dismissRemindersManagerDialog() { _showRemindersManagerDialog.value = false }
    fun triggerReminderById(reminderId: Long) = recurringGoalsDelegate.triggerReminderById(reminderId)
    fun dismissDueReminder(reminder: RecurringExpense) = recurringGoalsDelegate.dismissDueReminder(reminder)
    fun logExpenseFromReminder(reminder: RecurringExpense) = recurringGoalsDelegate.logExpenseFromReminder(reminder)

    // Structure (Members, Categories, Deleted Items) & UI Settings
    fun getDeletedMemberIds(householdId: String): Set<String> = structureDelegate.getDeletedMemberIds(householdId)
    fun getDeletedCategoryIds(householdId: String): Set<String> = structureDelegate.getDeletedCategoryIds(householdId)
    internal suspend fun allocateNextSafeCategoryId(): Long = structureDelegate.allocateNextSafeCategoryId()
    fun loadDeletedItems(householdId: String) = structureDelegate.loadDeletedItems(householdId)
    fun seedStandardCategories(categoryType: String = "EXPENSE") = structureDelegate.seedStandardCategories(categoryType)
    fun openMemberDialog(member: FamilyMember? = null) = structureDelegate.openMemberDialog(member)
    fun dismissMemberDialog() { _editingMember.value = null; _showMemberDialog.value = false }
    fun saveMember(id: Long = 0, name: String, role: String, avatarColorHex: Long, voiceKeywords: String, linkedUserUid: String = "") =
        structureDelegate.saveMember(id, name, role, avatarColorHex, voiceKeywords, linkedUserUid)
    fun updateMemberColor(member: FamilyMember, newColorHex: Long) = structureDelegate.updateMemberColor(member, newColorHex)
    fun deleteMember(member: FamilyMember) = softDeleteMember(member)
    fun softDeleteMember(member: FamilyMember) = structureDelegate.softDeleteMember(member)
    fun restoreMember(member: FamilyMember) = structureDelegate.restoreMember(member)
    fun permanentDeleteMember(member: FamilyMember) = structureDelegate.permanentDeleteMember(member)
    fun openCategoryDialog(category: ExpenseCategory? = null, categoryType: String = category?.categoryType ?: "EXPENSE") =
        structureDelegate.openCategoryDialog(category, categoryType)
    fun dismissCategoryDialog() { _editingCategory.value = null; _showCategoryDialog.value = false }
    fun saveCategory(
        id: Long,
        name: String,
        iconKey: String,
        monthlyBudget: Double,
        colorHex: Long,
        voiceKeywords: String,
        fontColorHex: Long = 0L,
        categoryType: String = _editingCategoryType.value
    ) = structureDelegate.saveCategory(id, name, iconKey, monthlyBudget, colorHex, voiceKeywords, fontColorHex, categoryType)
    fun deleteCategory(category: ExpenseCategory) = softDeleteCategory(category)
    fun softDeleteCategory(category: ExpenseCategory) = structureDelegate.softDeleteCategory(category)
    fun restoreCategory(category: ExpenseCategory) = structureDelegate.restoreCategory(category)
    fun permanentDeleteCategory(category: ExpenseCategory) = structureDelegate.permanentDeleteCategory(category)
    fun moveMemberUp(member: FamilyMember) = structureDelegate.moveMemberUp(member)
    fun moveMemberDown(member: FamilyMember) = structureDelegate.moveMemberDown(member)
    fun moveCategoryUp(category: ExpenseCategory) = structureDelegate.moveCategoryUp(category)
    fun moveCategoryDown(category: ExpenseCategory) = structureDelegate.moveCategoryDown(category)
    fun clearCurrentExodologioExpenses() = structureDelegate.clearCurrentExodologioExpenses()
    fun clearCurrentHouseholdAllData() = structureDelegate.clearCurrentHouseholdAllData()

    // Notification Deep-Linking
    fun enqueueNotificationDeepLink(link: NotificationDeepLink) {
        _pendingNotificationDeepLink.value = link
    }
    fun clearPendingNotificationDeepLink() {
        _pendingNotificationDeepLink.value = null
    }
    fun requestTabNavigation(tabIndex: Int) {
        _requestedTabIndex.value = tabIndex
    }
    fun consumeRequestedTabIndex() {
        _requestedTabIndex.value = null
    }

    // Simple UI State & Preferences Helpers
    fun openBurgerMenu() { _showBurgerMenu.value = true }
    fun dismissBurgerMenu() { _showBurgerMenu.value = false }
    fun dismissAllSubPages() {
        _showUserProfileDialog.value = false
        _showExodologioDetailsDialog.value = false
        _showRemindersManagerDialog.value = false
        _showSavingsGoalsManagerDialog.value = false
        _showSettingsDialog.value = false
        _showFinsayProPage.value = false
        _legalDocumentsInitialTab.value = null
        if (_showOnboardingCarousel.value) {
            dismissOnboardingCarousel()
        }
    }
    fun openFinsayProPage() {
        dismissAllSubPages()
        _showFinsayProPage.value = true
    }
    fun dismissFinsayProPage() { _showFinsayProPage.value = false }
    fun openLegalDocumentsPage(initialTab: String) {
        dismissAllSubPages()
        _legalDocumentsInitialTab.value = initialTab
    }
    fun dismissLegalDocumentsPage() { _legalDocumentsInitialTab.value = null }
    fun openUserProfileDialog() {
        dismissAllSubPages()
        _showUserProfileDialog.value = true
    }
    fun dismissUserProfileDialog() { _showUserProfileDialog.value = false }
    fun openExodologioDetailsDialog() { householdDelegate.openExodologioDetailsDialog() }
    fun dismissExodologioDetailsDialog() { _showExodologioDetailsDialog.value = false }
    fun openExodologioManager() { householdDelegate.openExodologioManager() }
    fun dismissExodologioManager() { _showExodologioManagerDialog.value = false }
    fun openActivityDialog() { _showActivityDialog.value = true }
    fun dismissActivityDialog() { _showActivityDialog.value = false }
    fun showPremiumPaywall(reason: String) { _premiumPaywallReason.value = reason }
    fun dismissPremiumPaywall() { _premiumPaywallReason.value = null }
    fun onPlayPurchasesUpdated(
        purchases: List<com.example.billing.BillingManager.PlayPurchaseEntitlement>,
        isFreshPurchase: Boolean
    ) = structureDelegate.onPlayPurchasesUpdated(purchases, isFreshPurchase)
    internal fun recomputeProEntitlement(allowWelcomeSnackbar: Boolean = false) =
        structureDelegate.recomputeProEntitlement(allowWelcomeSnackbar)
    fun onPurchasePending() = structureDelegate.onPurchasePending()
    fun onPlayItemAlreadyOwned() = structureDelegate.onPlayItemAlreadyOwned()
    fun exportBackupToUri(uri: android.net.Uri) = backupDelegate.exportBackupToUri(uri)
    fun inspectBackupUri(
        uri: android.net.Uri,
        onResult: (Result<com.example.util.LocalBackupManager.FinsayBackupPayload>) -> Unit
    ) = backupDelegate.inspectBackupUri(uri, onResult)
    fun restoreBackupPayload(payload: com.example.util.LocalBackupManager.FinsayBackupPayload) =
        backupDelegate.restoreBackupPayload(payload)
    fun openExportReportDialog() {
        if (!isCurrentUserPro()) {
            showPremiumPaywall("export_report")
            return
        }
        _showExportReportDialog.value = true
    }
    fun dismissExportReportDialog() { _showExportReportDialog.value = false }
    fun setLaunchWithChooser(enabled: Boolean) { _launchWithChooser.value = enabled; prefs.edit().putBoolean("launch_with_chooser", enabled).apply() }
    fun openSettingsDialog() {
        dismissAllSubPages()
        _showSettingsDialog.value = true
    }
    fun dismissSettingsDialog() { _showSettingsDialog.value = false }
    fun setThemeMode(mode: String, syncToCloud: Boolean = true) = structureDelegate.setThemeMode(mode, syncToCloud)
    fun setAppBrandColorArgb(argb: Long) {
        val clean = com.example.util.AppBrandColorPolicy.sanitize(argb)
        val signedInUid = _currentUser.value?.uid ?: auth.currentUser?.uid
        when {
            !signedInUid.isNullOrBlank() && !_isGuestModeActive.value -> {
                _appBrandColorArgb.value = clean
                com.example.util.AppBrandColorPolicy.saveUserColor(prefs, signedInUid, clean)
                _userProfile.value = _userProfile.value?.copy(appBrandColorArgb = clean)
                viewModelScope.launch(coroutineExceptionHandler) {
                    firestoreSyncRepo.updateUserProfilePreferences(signedInUid, appBrandColorArgb = clean)
                }
            }
            _isGuestModeActive.value -> {
                _appBrandColorArgb.value = clean
                com.example.util.AppBrandColorPolicy.saveGuestColor(prefs, clean)
            }
            else -> {
                _appBrandColorArgb.value = com.example.util.AppBrandColorPolicy.DEFAULT_BRAND_COLOR_ARGB
            }
        }
    }
    fun setUiStyle(style: String) { _uiStyle.value = style; prefs.edit().putString("ui_style", style).apply() }
    fun setAppLanguage(lang: String, syncToCloud: Boolean = true) = structureDelegate.setAppLanguage(lang, syncToCloud)
    fun setCurrencySymbol(symbol: String) { _currencySymbol.value = symbol; prefs.edit().putString("currency_symbol", symbol).apply() }
    fun openQuickActionChooser() { _showQuickActionChooser.value = true }
    fun dismissQuickActionChooser() { _showQuickActionChooser.value = false }
    fun setMemberFilter(memberId: Long?) = structureDelegate.setMemberFilter(memberId)
    fun setCategoryFilter(categoryId: Long?) = structureDelegate.setCategoryFilter(categoryId)
    fun setSearchQuery(query: String) { _searchQuery.value = query }
    fun setAdvancedFilter(filter: AdvancedExpenseFilter) {
        _advancedFilter.value = filter
        syncDelegate.maybeAutoLoadOlderHistoryForTimestamp(filter.startDateMs)
    }
    fun clearAdvancedFilter() { _advancedFilter.value = AdvancedExpenseFilter() }
    fun setHomeSelectedMonthKey(monthKey: String?) {
        _homeSelectedMonthKey.value = monthKey
        syncDelegate.maybeAutoLoadOlderHistoryForPeriod(monthKey)
    }
    fun setHomeSelectedTypeFilter(typeFilter: String) { _homeSelectedTypeFilter.value = typeFilter }
    fun clearSpecialDrillDownFilter() = structureDelegate.clearSpecialDrillDownFilter()
    fun applyHomeDrillDown(request: HomeDrillDownRequest) = structureDelegate.applyHomeDrillDown(request)
    fun requestHomeScrollToTop() { _homeScrollToTopTrigger.value += 1 }
    fun setListening(listening: Boolean) { _isListening.value = listening; if (!listening) _micSoundLevel.value = 0f }
    fun setMicSoundLevel(level: Float) { _micSoundLevel.value = level }
    fun showSnackbar(message: String) { _snackbarMessage.value = message }
    fun clearSnackbar() { _snackbarMessage.value = null }
    fun toggleDailyReminder(enabled: Boolean) = structureDelegate.toggleDailyReminder(enabled)
    fun setDailyReminderTime(hour: Int, minute: Int) = structureDelegate.setDailyReminderTime(hour, minute)
    fun toggleBankAutoCatcher(enabled: Boolean) = structureDelegate.toggleBankAutoCatcher(enabled)

    fun toggleSmartRadarNotifications(enabled: Boolean) {
        val ctx = getApplication<Application>()
        RadarDismissStore.setRadarNotificationsEnabled(ctx, enabled)
        _smartRadarNotificationsEnabled.value = enabled
        if (enabled) {
            FinancialRadarWorkScheduler.scheduleDaily(ctx)
        } else {
            FinancialRadarWorkScheduler.cancel(ctx)
        }
    }

    fun dismissRadarInsight(key: String) {
        if (key.isBlank()) return
        val ctx = getApplication<Application>()
        RadarDismissStore.dismissKey(ctx, key)
        _dismissedRadarKeys.value = RadarDismissStore.getDismissedKeys(ctx)
    }

    internal fun reloadSavingsImpactForHousehold(householdId: String?) {
        val ctx = getApplication<Application>()
        _canceledSubscriptions.value = SavingsImpactStore.getCanceledSubscriptions(ctx, householdId)
        _lockedSurplusWeekKeys.value = SavingsImpactStore.getLockedWeekKeys(ctx, householdId)
    }

    fun markRadarSubscriptionCanceled(
        candidate: SubscriptionAndAnomalyRadarHelper.HiddenSubscriptionCandidate
    ) {
        if (candidate.normalizedKey.isBlank() || candidate.latestAmount <= 0.0) return
        if (!canManageMembersAndCategories.value) return
        val ctx = getApplication<Application>()
        val hid = _currentHousehold.value?.id
        RadarDismissStore.dismissKey(ctx, candidate.normalizedKey)
        _dismissedRadarKeys.value = RadarDismissStore.getDismissedKeys(ctx)
        _canceledSubscriptions.value = SavingsImpactStore.recordCanceledSubscription(
            context = ctx,
            householdId = hid,
            normalizedKey = candidate.normalizedKey,
            monthlyAmount = candidate.latestAmount
        )
        val lang = com.example.util.Localization.Language.fromCode(_appLanguage.value)
        val annualStr = CurrencyFormatter.format(candidate.latestAmount * 12.0, _currencySymbol.value)
        showSnackbar(
            com.example.util.Localization.trFormat(
                lang,
                "Saved %1\$s/year added to your pocket",
                "Προστέθηκαν %1\$s/έτος στα κέρδη σου",
                annualStr
            )
        )
    }

    fun lockWeeklySurplusToGoal(
        goal: SavingsGoal,
        amount: Double,
        weekKey: String
    ) {
        if (amount < 0.01 || weekKey.isBlank()) return
        if (!canManageMembersAndCategories.value) {
            val lang = com.example.util.Localization.Language.fromCode(_appLanguage.value)
            showSnackbar(
                com.example.util.Localization.tr(
                    lang,
                    "Only Admins and Members can manage savings goals.",
                    "Μόνο οι Διαχειριστές και τα Μέλη μπορούν να διαχειριστούν στόχους αποταμίευσης."
                )
            )
            return
        }
        val ctx = getApplication<Application>()
        val hid = _currentHousehold.value?.id
        if (SavingsImpactStore.isWeekLocked(ctx, hid, weekKey)) return

        val lang = com.example.util.Localization.Language.fromCode(_appLanguage.value)
        val note = com.example.util.Localization.tr(
            lang,
            "Weekly surplus",
            "Εβδομαδιαίο πλεόνασμα"
        )
        depositToGoal(
            goal = goal,
            amount = amount,
            payerMember = defaultPayerMember.value,
            note = note
        )
        _lockedSurplusWeekKeys.value = SavingsImpactStore.markWeekLocked(ctx, hid, weekKey)
    }

    fun markMonthlyPulseShown(monthKey: String) {
        if (monthKey.isBlank()) return
        _lastShownPulseMonthKey.value = monthKey
        prefs.edit().putString("last_shown_monthly_pulse_month", monthKey).apply()
    }

    companion object {
        const val LOCAL_GUEST_HOUSEHOLD_ID = "local_guest_household"
        const val LOCAL_GUEST_UID = "local_guest"
        internal const val PREF_GUEST_MODE_ACTIVE = "guest_mode_active"
        const val FREE_MAX_EXPENSE_CATEGORIES = com.example.util.FreePlanLimitsHelper.MAX_EXPENSE_CATEGORIES
        const val FREE_MAX_INCOME_CATEGORIES = com.example.util.FreePlanLimitsHelper.MAX_INCOME_CATEGORIES

        fun getStandardDefaultCategories(lang: com.example.util.Localization.Language): List<ExpenseCategory> {
            val l = lang
            return listOf(
                ExpenseCategory(
                    1L,
                    com.example.util.Localization.translateCategory("Supermarket", l),
                    "cart",
                    0.0,
                    4278556265L,
                    "supermarket, groceries, grocery, market, lidl, shopping, σούπερ μάρκετ, μάρκετ, ψώνια, supermercado, supermarché, supermarkt, supermercato, zakupy, cumpărături",
                    0,
                    0L,
                    "EXPENSE"
                ),
                ExpenseCategory(
                    2L,
                    com.example.util.Localization.translateCategory("Food & Coffee", l),
                    "food",
                    0.0,
                    4293870660L,
                    "food, coffee, cafe, delivery, restaurant, pizza, lunch, dinner, φαγητό, καφές, εστιατόριο, comida, café, repas, essen, kaffee, cibo, caffè, eten, koffie, jedzenie, kawa, mâncare, cafea",
                    1,
                    0L,
                    "EXPENSE"
                ),
                ExpenseCategory(
                    3L,
                    com.example.util.Localization.translateCategory("Bills & Home", l),
                    "house",
                    0.0,
                    4279080072L,
                    "bill, bills, electricity, water, rent, internet, phone, home, utilities, λογαριασμός, ρεύμα, ενοίκιο, facturas, alquiler, factures, loyer, rechnungen, miete, bollette, affitto, contas, rekeningen, huur, rachunki, czynsz, facturi, chirie",
                    2,
                    0L,
                    "EXPENSE"
                ),
                ExpenseCategory(
                    4L,
                    com.example.util.Localization.translateCategory("Transport & Fuel", l),
                    "gas_station",
                    0.0,
                    4293548044L,
                    "fuel, gas, petrol, tolls, parking, bus, metro, taxi, uber, transport, βενζίνη, καύσιμα, ταξί, gasolina, transporte, carburant, kraftstoff, benzin, benzina, combustível, brandstof, paliwo, combustibil",
                    3,
                    0L,
                    "EXPENSE"
                ),
                ExpenseCategory(
                    5L,
                    com.example.util.Localization.translateCategory("Health & Pharmacy", l),
                    "medical",
                    0.0,
                    4293675161L,
                    "doctor, pharmacy, medicine, health, hospital, dentist, γιατρός, φαρμακείο, φάρμακα, farmacia, salud, pharmacie, santé, apotheke, arzt, farmácia, saúde, apotheek, apteka, zdrowie, farmacie, sănătate",
                    4,
                    0L,
                    "EXPENSE"
                ),
                ExpenseCategory(
                    6L,
                    com.example.util.Localization.translateCategory("Entertainment", l),
                    "entertainment",
                    0.0,
                    4287323382L,
                    "entertainment, cinema, movie, drinks, bar, concert, netflix, διασκέδαση, σινεμά, ποτό, cine, ocio, cinéma, loisirs, kino, unterhaltung, svago, lazer, bioscoop, rozrywka, divertisment",
                    5,
                    0L,
                    "EXPENSE"
                ),
                ExpenseCategory(
                    7L,
                    com.example.util.Localization.translateCategory("Other", l),
                    "other",
                    0.0,
                    4283124564L,
                    "other, misc, miscellaneous, άλλο, διάφορα, otros, autre, sonstiges, altro, outros, overig, inne, altele",
                    6,
                    0L,
                    "EXPENSE"
                )
            )
        }

        fun getStandardDefaultCategories(isEnglish: Boolean): List<ExpenseCategory> =
            getStandardDefaultCategories(
                if (isEnglish) com.example.util.Localization.Language.ENGLISH
                else com.example.util.Localization.Language.GREEK
            )

        fun getStandardDefaultIncomeCategories(lang: com.example.util.Localization.Language): List<ExpenseCategory> {
            val l = lang
            return listOf(
                ExpenseCategory(
                    101L,
                    com.example.util.Localization.translateCategory("Salary", l),
                    "work",
                    0.0,
                    0xFF059669L,
                    "salary, paycheck, wages, payroll, μισθός, μισθοδοσία, salario, salaire, gehalt, stipendio, salário, salaris, wynagrodzenie, salariu",
                    0,
                    0L,
                    "INCOME"
                ),
                ExpenseCategory(
                    102L,
                    com.example.util.Localization.translateCategory("Rent", l),
                    "house",
                    0.0,
                    0xFF0D9488L,
                    "rent, rental, lease, ενοίκιο, μίσθωμα, alquiler, loyer, miete, affitto, renda, huur, czynsz, chirie",
                    1,
                    0L,
                    "INCOME"
                ),
                ExpenseCategory(
                    103L,
                    com.example.util.Localization.translateCategory("Business / Freelance", l),
                    "tech",
                    0.0,
                    0xFF0284C7L,
                    "business, freelance, invoice, client, project, επιχείρηση, τιμολόγιο, negocio, entreprise, geschäft, attività, negócio, bedrijf, firma, afacere",
                    2,
                    0L,
                    "INCOME"
                ),
                ExpenseCategory(
                    104L,
                    com.example.util.Localization.translateCategory("Subsidy / Allowance", l),
                    "loan",
                    0.0,
                    0xFF8B5CF6L,
                    "subsidy, allowance, grant, refund, benefit, επιδότηση, επίδομα, subsidio, allocation, zuschuss, sussidio, subsídio, toeslag, dotacja, subvenție",
                    3,
                    0L,
                    "INCOME"
                ),
                ExpenseCategory(
                    105L,
                    com.example.util.Localization.translateCategory("Bonus / Gift", l),
                    "gift",
                    0.0,
                    0xFFD97706L,
                    "bonus, gift, reward, tip, μπόνους, δώρο, bono, regalo, prime, cadeau, geschenk, presente, prezent, cadou",
                    4,
                    0L,
                    "INCOME"
                ),
                ExpenseCategory(
                    106L,
                    com.example.util.Localization.translateCategory("Investments", l),
                    "savings",
                    0.0,
                    0xFF10B981L,
                    "investments, dividend, interest, stocks, crypto, επενδύσεις, μέρισμα, inversiones, investissements, investitionen, investimenti, investimentos, investeringen, inwestycje, investiții",
                    5,
                    0L,
                    "INCOME"
                ),
                ExpenseCategory(
                    107L,
                    com.example.util.Localization.translateCategory("Other", l),
                    "other",
                    0.0,
                    0xFF475569L,
                    "other, misc, income, άλλο, διάφορα, έσοδο, otros, autre, sonstiges, altro, outros, overig, inne, altele",
                    6,
                    0L,
                    "INCOME"
                )
            )
        }

        fun getStandardDefaultIncomeCategories(isEnglish: Boolean): List<ExpenseCategory> =
            getStandardDefaultIncomeCategories(
                if (isEnglish) com.example.util.Localization.Language.ENGLISH
                else com.example.util.Localization.Language.GREEK
            )

        val STANDARD_DEFAULT_CATEGORIES: List<ExpenseCategory> = getStandardDefaultCategories(isEnglish = false)
        val STANDARD_DEFAULT_INCOME_CATEGORIES: List<ExpenseCategory> = getStandardDefaultIncomeCategories(isEnglish = false)
    }
}
