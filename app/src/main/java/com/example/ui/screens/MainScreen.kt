package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import com.example.ui.components.FinsayMotion
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.TopAppBar
import com.example.ui.components.OikoNomosLogo
import com.example.ui.components.resolveFinsayBrandTint
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.example.ui.components.FinsayProShowcasePage
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.entity.excludingSettlements
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.Savings
import com.example.ui.components.AppSettingsDialog
import com.example.ui.components.AppUpdateBanner
import com.example.ui.components.UnknownFeatureNoticeBanner
import com.example.ui.components.BankNotificationBanner
import com.example.ui.components.BurgerMenuDrawer
import com.example.ui.components.CategoryDialog
import com.example.ui.components.ExodologioDetailsDialog
import com.example.ui.components.ExodologioManagerDialog
import com.example.ui.components.HouseholdActiveBar
import com.example.ui.components.HouseholdActivityDialog
import com.example.ui.components.HouseholdInviteQrDialog
import com.example.ui.components.IncomingInviteConfirmDialog
import com.example.ui.components.LegalDocumentsDialog
import com.example.ui.components.ExportReportDialog
import com.example.ui.components.ManualExpenseDialog
import com.example.ui.components.ManualIncomeDialog
import com.example.ui.components.MemberDialog
import com.example.ui.components.OnboardingCarouselDialog
import com.example.ui.components.PrivacyConsentDialog
import com.example.ui.components.ReceiptScanDialog
import com.example.ui.components.ReminderNotificationBanner
import com.example.ui.components.RemindersManagerDialog
import com.example.ui.components.UndoDeletionBanner
import com.example.ui.components.UserAvatar
import com.example.ui.components.PremiumPaywallDialog
import com.example.ui.components.QuickActionChooserDialog
import com.example.ui.components.RecurringExpenseDialog
import com.example.ui.components.SavingsGoalDialog
import com.example.ui.components.SavingsGoalsManagerDialog
import com.example.ui.components.TileSettingsDialog
import com.example.ui.components.UserProfileDialog
import com.example.ui.components.FinsayCustomIcons
import com.example.ui.components.FinsayPulseDialog
import com.example.ui.components.MultiVoiceExpensesReviewDialog
import com.example.ui.components.QuickAhaOnboardingDialog
import com.example.ui.components.VoiceConfirmationDialog
import com.example.ui.components.VoiceIncomeConfirmationDialog
import com.example.ui.components.VoiceInputDialog
import com.example.ui.components.VoiceListeningOverlay
import com.example.ui.components.VoiceSettlementConfirmationDialog
import com.example.ui.components.WelcomeOnboardingCarouselDialog
import com.example.ui.theme.Amber700
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Emerald800
import com.example.ui.theme.Emerald900
import com.example.ui.theme.Emerald950
import com.example.ui.theme.ModernFontFamily
import com.example.ui.theme.finsayColors
import com.example.ui.viewmodel.OikoNomosViewModel
import com.example.util.AppUpdateChecker
import com.example.util.BackNavigationPolicy
import com.example.util.MonthlyPulseHelper
import com.example.util.UpdatePolicyHelper
import com.example.util.toSplitConfig
import com.example.util.InAppReviewManager
import com.example.util.LocalCurrencySymbol
import com.example.util.SpeechRecognitionHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

enum class AppTab(val title: String) {
    EXPENSES("Αρχική"),
    ANALYTICS("Στατιστικά"),
    MEMBERS("Μέλη"),
    CATEGORIES("Κατηγορίες")
}

private enum class InAppSubPage {
    PROFILE,
    HOUSEHOLDS,
    REMINDERS,
    GOALS,
    SETTINGS,
    FINSAY_PRO,
    GUIDE,
    LEGAL
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: OikoNomosViewModel,
    proPlanPrices: com.example.billing.BillingManager.ProPlanPrices = com.example.billing.BillingManager.ProPlanPrices(),
    onLaunchBilling: (android.app.Activity, String) -> Boolean = { _, _ -> false }
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableIntStateOf(0) }
    var analyticsFilterScope by remember { mutableStateOf("MONTH") }
    var analyticsPeriodKey by remember { mutableStateOf("CURRENT_MONTH") }
    var analyticsYearKey by remember { mutableStateOf<String?>(null) }
    var analyticsSplitMode by remember { mutableIntStateOf(0) }

    // State collected from ViewModel
    val expenses by viewModel.filteredExpenses.collectAsStateWithLifecycle()
    val allExpenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val members by viewModel.allMembers.collectAsStateWithLifecycle()
    val deletedMembers by viewModel.deletedMembers.collectAsStateWithLifecycle()
    val categories by viewModel.allCategories.collectAsStateWithLifecycle()
    val incomeCategories by viewModel.incomeCategories.collectAsStateWithLifecycle()
    val deletedCategories by viewModel.deletedCategories.collectAsStateWithLifecycle()
    val selectedMemberFilter by viewModel.selectedMemberFilter.collectAsStateWithLifecycle()
    val selectedCategoryFilter by viewModel.selectedCategoryFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val homeSelectedMonthKey by viewModel.homeSelectedMonthKey.collectAsStateWithLifecycle()
    val homeSelectedTypeFilter by viewModel.homeSelectedTypeFilter.collectAsStateWithLifecycle()
    val activeSpecialFilter by viewModel.activeSpecialFilter.collectAsStateWithLifecycle()
    val advancedFilter by viewModel.advancedFilter.collectAsStateWithLifecycle()
    val hasMoreOlderHistory by viewModel.hasMoreOlderHistory.collectAsStateWithLifecycle()
    val isLoadingOlderHistory by viewModel.isLoadingOlderHistory.collectAsStateWithLifecycle()
    val activeHouseholdInvite by viewModel.activeHouseholdInvite.collectAsStateWithLifecycle()
    val isGeneratingInvite by viewModel.isGeneratingInvite.collectAsStateWithLifecycle()
    val pendingIncomingInviteCode by viewModel.pendingIncomingInviteCode.collectAsStateWithLifecycle()
    val homeDrillDownScrollTrigger by viewModel.homeDrillDownScrollTrigger.collectAsStateWithLifecycle()
    val homeScrollToTopTrigger by viewModel.homeScrollToTopTrigger.collectAsStateWithLifecycle()

    val pendingParsedExpense by viewModel.pendingParsedExpense.collectAsStateWithLifecycle()
    val pendingMultipleVoiceExpenses by viewModel.pendingMultipleVoiceExpenses.collectAsStateWithLifecycle()
    val pendingVoiceIncome by viewModel.pendingVoiceIncome.collectAsStateWithLifecycle()
    val pendingVoiceSettlement by viewModel.pendingVoiceSettlement.collectAsStateWithLifecycle()
    val receiptBatchProgress by viewModel.receiptBatchProgress.collectAsStateWithLifecycle()
    val countdownState by viewModel.countdownState.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()

    val showManualExpenseDialog by viewModel.showManualExpenseDialog.collectAsStateWithLifecycle()
    val editingExpense by viewModel.editingExpense.collectAsStateWithLifecycle()

    val allIncomes by viewModel.allIncomes.collectAsStateWithLifecycle()
    val filteredIncomes by viewModel.filteredIncomes.collectAsStateWithLifecycle()
    val showManualIncomeDialog by viewModel.showManualIncomeDialog.collectAsStateWithLifecycle()
    val editingIncome by viewModel.editingIncome.collectAsStateWithLifecycle()

    val showMemberDialog by viewModel.showMemberDialog.collectAsStateWithLifecycle()
    val editingMember by viewModel.editingMember.collectAsStateWithLifecycle()

    val showCategoryDialog by viewModel.showCategoryDialog.collectAsStateWithLifecycle()
    val editingCategory by viewModel.editingCategory.collectAsStateWithLifecycle()
    val editingCategoryType by viewModel.editingCategoryType.collectAsStateWithLifecycle()
    val pendingNotificationDeepLink by viewModel.pendingNotificationDeepLink.collectAsStateWithLifecycle()
    val requestedTabIndex by viewModel.requestedTabIndex.collectAsStateWithLifecycle()

    val showSettingsDialog by viewModel.showSettingsDialog.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val appBrandColorArgb by viewModel.appBrandColorArgb.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val currencySymbol by viewModel.currencySymbol.collectAsStateWithLifecycle()
    val lang = com.example.util.Localization.Language.fromCode(appLanguage)

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val currentHousehold by viewModel.currentHousehold.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val isInitialExpensesLoading by viewModel.isInitialExpensesLoading.collectAsStateWithLifecycle()

    val userHouseholds by viewModel.userHouseholds.collectAsStateWithLifecycle()
    val canManage by viewModel.canManageMembersAndCategories.collectAsStateWithLifecycle()
    val isCreator by viewModel.isCurrentHouseholdCreator.collectAsStateWithLifecycle()
    val verifiedUserLookupState by viewModel.verifiedUserLookupState.collectAsStateWithLifecycle()
    val resolvedUsersByUid by viewModel.resolvedUsersByUid.collectAsStateWithLifecycle()
    val syncStatusState by viewModel.syncStatusState.collectAsStateWithLifecycle()
    val connectedHouseholdUsers by viewModel.connectedHouseholdUsers.collectAsStateWithLifecycle()
    val defaultPayerMembers by viewModel.defaultPayerMembers.collectAsStateWithLifecycle()
    val defaultPayerMember by viewModel.defaultPayerMember.collectAsStateWithLifecycle()
    val pendingUndoDeletion by viewModel.pendingUndoDeletion.collectAsStateWithLifecycle()
    val householdActivities by viewModel.householdActivities.collectAsStateWithLifecycle()
    val showActivityDialog by viewModel.showActivityDialog.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val showExodologioManagerDialog by viewModel.showExodologioManagerDialog.collectAsStateWithLifecycle()
    val showBurgerMenu by viewModel.showBurgerMenu.collectAsStateWithLifecycle()
    val showUserProfileDialog by viewModel.showUserProfileDialog.collectAsStateWithLifecycle()
    val showExodologioDetailsDialog by viewModel.showExodologioDetailsDialog.collectAsStateWithLifecycle()
    val isAppUpdateBannerVisible by AppUpdateChecker.isUpdateBannerVisible.collectAsStateWithLifecycle()
    val hasUnknownSplitTypes = remember(allExpenses) {
        UpdatePolicyHelper.hasUnknownSplitTypes(allExpenses)
    }
    var dismissedUnknownSplitHouseholdId by remember { mutableStateOf<String?>(null) }
    val activeHouseholdIdForNotice = currentHousehold?.id.orEmpty()
    val premiumPaywallReason by viewModel.premiumPaywallReason.collectAsStateWithLifecycle()

    val showQuickActionChooser by viewModel.showQuickActionChooser.collectAsStateWithLifecycle()
    val showVoiceInputDialog by viewModel.showVoiceInputDialog.collectAsStateWithLifecycle()
    val showReceiptScanDialog by viewModel.showReceiptScanDialog.collectAsStateWithLifecycle()
    val pendingBankTransactions by viewModel.pendingBankTransactions.collectAsStateWithLifecycle()
    val monthlyVoiceUsage by viewModel.monthlyVoiceUsage.collectAsStateWithLifecycle()
    val monthlyReceiptScanUsage by viewModel.monthlyReceiptScanUsage.collectAsStateWithLifecycle()
    val showExportReportDialog by viewModel.showExportReportDialog.collectAsStateWithLifecycle()
    val showSavingsGoalsManagerDialog by viewModel.showSavingsGoalsManagerDialog.collectAsStateWithLifecycle()
    val showSavingsGoalDialog by viewModel.showSavingsGoalDialog.collectAsStateWithLifecycle()
    val editingSavingsGoal by viewModel.editingSavingsGoal.collectAsStateWithLifecycle()
    val showRecurringExpenseDialog by viewModel.showRecurringExpenseDialog.collectAsStateWithLifecycle()
    val editingRecurringExpense by viewModel.editingRecurringExpense.collectAsStateWithLifecycle()
    val showRemindersManagerDialog by viewModel.showRemindersManagerDialog.collectAsStateWithLifecycle()
    val activeDueReminders by viewModel.activeDueReminders.collectAsStateWithLifecycle()
    val recurringExpenses by viewModel.allRecurringExpenses.collectAsStateWithLifecycle()
    val savingsGoals by viewModel.allSavingsGoals.collectAsStateWithLifecycle()
    val launchWithChooser by viewModel.launchWithChooser.collectAsStateWithLifecycle()
    val showOnboardingCarousel by viewModel.showOnboardingCarousel.collectAsStateWithLifecycle()
    val showWelcomeCarousel by viewModel.showWelcomeCarousel.collectAsStateWithLifecycle()
    val onboardingMonthlyBudgetBaseline by viewModel.onboardingMonthlyBudgetBaseline.collectAsStateWithLifecycle()
    val dailyReminderEnabled by viewModel.dailyReminderEnabled.collectAsStateWithLifecycle()
    val dailyReminderHour by viewModel.dailyReminderHour.collectAsStateWithLifecycle()
    val dailyReminderMinute by viewModel.dailyReminderMinute.collectAsStateWithLifecycle()
    val showPrivacyConsentDialog by viewModel.showPrivacyConsentDialog.collectAsStateWithLifecycle()
    val notificationConsentCompleted by viewModel.notificationConsentCompleted.collectAsStateWithLifecycle()
    val bankAutoCatcherEnabled by viewModel.bankAutoCatcherEnabled.collectAsStateWithLifecycle()
    val smartRadarNotificationsEnabled by viewModel.smartRadarNotificationsEnabled.collectAsStateWithLifecycle()
    val dismissedRadarKeys by viewModel.dismissedRadarKeys.collectAsStateWithLifecycle()
    val canceledSubscriptions by viewModel.canceledSubscriptions.collectAsStateWithLifecycle()
    val lockedSurplusWeekKeys by viewModel.lockedSurplusWeekKeys.collectAsStateWithLifecycle()
    val lastShownPulseMonthKey by viewModel.lastShownPulseMonthKey.collectAsStateWithLifecycle()
    var showMonthlyPulseManually by remember { mutableStateOf(false) }
    val previousMonthPulse = remember(allExpenses, allIncomes, members) {
        MonthlyPulseHelper.buildPreviousMonthPulse(
            expenses = allExpenses,
            incomes = allIncomes,
            members = members
        )
    }
    val legalDocumentsInitialTab by viewModel.legalDocumentsInitialTab.collectAsStateWithLifecycle()
    val showFinsayProPage by viewModel.showFinsayProPage.collectAsStateWithLifecycle()
    val isUserPro by viewModel.isProUser.collectAsStateWithLifecycle()
    val isPersonalPro by viewModel.isPersonalProUser.collectAsStateWithLifecycle()
    val isSharedHouseholdProActive by viewModel.isSharedHouseholdProActive.collectAsStateWithLifecycle()
    val isCoveredBySharedPro = !isPersonalPro && isSharedHouseholdProActive
    val currentSplitConfig = remember(currentHousehold) {
        currentHousehold?.toSplitConfig()
    }
    val pendingInAppReviewPrompt by viewModel.pendingInAppReviewPrompt.collectAsStateWithLifecycle()

    // Ensure existing users with any recorded history NEVER see the brand-new-user onboarding
    LaunchedEffect(showWelcomeCarousel, isInitialExpensesLoading, allExpenses.size, allIncomes.size) {
        if (showWelcomeCarousel && !isInitialExpensesLoading && (allExpenses.isNotEmpty() || allIncomes.isNotEmpty())) {
            viewModel.dismissWelcomeCarousel()
        }
    }

    // Unified period selector state shared across Home (tab 0) and Analytics (tab 1)
    val currentMonthKey = remember { SimpleDateFormat("yyyy-MM", Locale.ROOT).format(Date()) }
    val currentYearKey = remember { SimpleDateFormat("yyyy", Locale.ROOT).format(Date()) }
    val currentMonthLabel = remember(lang) {
        val cal = Calendar.getInstance()
        SimpleDateFormat("LLLL yyyy", com.example.util.Localization.getDateLocale(lang))
            .format(cal.time)
            .replaceFirstChar { it.uppercase() }
    }
    val availablePeriodMonths = remember(allExpenses, allIncomes, currentMonthKey) {
        val set = linkedSetOf<String>()
        set.add(currentMonthKey)
        val fmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
        allExpenses.forEach { if (it.timestamp > 0L) set.add(fmt.format(Date(it.timestamp))) }
        allIncomes.forEach { if (it.timestamp > 0L) set.add(fmt.format(Date(it.timestamp))) }
        set.toList().sortedDescending()
    }
    val availablePeriodYears = remember(allExpenses, allIncomes, currentYearKey) {
        val set = linkedSetOf<String>()
        set.add(currentYearKey)
        val fmt = SimpleDateFormat("yyyy", Locale.ROOT)
        allExpenses.forEach { if (it.timestamp > 0L) set.add(fmt.format(Date(it.timestamp))) }
        allIncomes.forEach { if (it.timestamp > 0L) set.add(fmt.format(Date(it.timestamp))) }
        set.toList().sortedDescending()
    }
    val resolvedAnalyticsYearKey = analyticsYearKey ?: currentYearKey
    val activeUnifiedMonthKey = when (analyticsFilterScope) {
        "ALL" -> "ALL"
        "YEAR" -> "YEAR:$resolvedAnalyticsYearKey"
        else -> if (analyticsPeriodKey == "CURRENT_MONTH") currentMonthKey else analyticsPeriodKey
    }
    val allRealExpensesCount = remember(allExpenses) { allExpenses.excludingSettlements().size }

    fun applyUnifiedPeriod(scope: String, periodKey: String, yearKey: String) {
        analyticsFilterScope = scope
        analyticsPeriodKey = periodKey
        analyticsYearKey = yearKey
        val mappedHomeKey = when (scope) {
            "ALL" -> "ALL"
            "YEAR" -> "YEAR:$yearKey"
            else -> if (periodKey == "CURRENT_MONTH") currentMonthKey else periodKey
        }
        viewModel.setHomeSelectedMonthKey(mappedHomeKey)
    }

    LaunchedEffect(homeSelectedMonthKey, currentMonthKey, currentYearKey) {
        val key = homeSelectedMonthKey
        when {
            key == null -> {
                analyticsFilterScope = "MONTH"
                analyticsPeriodKey = "CURRENT_MONTH"
                analyticsYearKey = currentYearKey
            }
            key == "ALL" -> {
                analyticsFilterScope = "ALL"
            }
            key.startsWith("YEAR:") -> {
                analyticsFilterScope = "YEAR"
                analyticsYearKey = key.removePrefix("YEAR:").ifBlank { currentYearKey }
            }
            key.isNotBlank() -> {
                analyticsFilterScope = "MONTH"
                analyticsPeriodKey = if (key == currentMonthKey) "CURRENT_MONTH" else key
            }
        }
    }

    val activeSubPage = when {
        legalDocumentsInitialTab != null -> InAppSubPage.LEGAL
        showUserProfileDialog -> InAppSubPage.PROFILE
        showExodologioDetailsDialog -> InAppSubPage.HOUSEHOLDS
        canManage && showRemindersManagerDialog -> InAppSubPage.REMINDERS
        showSavingsGoalsManagerDialog -> InAppSubPage.GOALS
        showSettingsDialog -> InAppSubPage.SETTINGS
        showFinsayProPage -> InAppSubPage.FINSAY_PRO
        showOnboardingCarousel -> InAppSubPage.GUIDE
        else -> null
    }

    val backTracker = remember { BackNavigationPolicy.HistoryTracker() }
    val navHolders = remember {
        object {
            var activeAnalyticsSection: String = AnalyticsSectionCategory.OVERVIEW.name
            var lastLegalTab: String = "TERMS"
            var pendingBackTarget: BackNavigationPolicy.Destination? = null
            var previousTab: Int = 0
            var previousSubPage: InAppSubPage? = null
        }
    }

    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    // Handle snackbar
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Discreet Google Play In-App Review prompt once user meets usage milestones
    LaunchedEffect(pendingInAppReviewPrompt) {
        if (pendingInAppReviewPrompt) {
            viewModel.consumeInAppReviewPrompt()
            val act = context as? android.app.Activity
            if (act != null) {
                InAppReviewManager.launchReviewIfEligible(act)
            }
        }
    }

    // Programmatic tab switch (e.g. from notification deep-links)
    LaunchedEffect(requestedTabIndex) {
        requestedTabIndex?.let { tabIdx ->
            currentTab = tabIdx.coerceIn(0, 3)
            viewModel.consumeRequestedTabIndex()
        }
    }

    var analyticsDeepLinkCategoryName by remember { mutableStateOf<String?>(null) }

    // Universal notification tap deep-linking: opens the exact dialog/screen for every Finsay notification
    LaunchedEffect(pendingNotificationDeepLink, recurringExpenses.size, pendingBankTransactions.size) {
        val link = pendingNotificationDeepLink ?: return@LaunchedEffect
        when (link) {
            is OikoNomosViewModel.NotificationDeepLink.BankTransaction -> {
                com.example.util.BankNotificationHolder.reloadFromPrefs(context)
                val allHeld = com.example.util.BankNotificationHolder.pendingTransactions.value
                val targetTx = allHeld.find { it.id == link.txId }
                    ?: pendingBankTransactions.find { it.id == link.txId }
                    ?: pendingBankTransactions.firstOrNull()
                viewModel.dismissAllSubPages()
                currentTab = 0
                if (targetTx != null) {
                    viewModel.confirmBankTransaction(targetTx)
                }
                viewModel.clearPendingNotificationDeepLink()
            }
            is OikoNomosViewModel.NotificationDeepLink.BillReminder -> {
                val matching = recurringExpenses.find { it.id == link.reminderId }
                if (matching != null) {
                    viewModel.dismissAllSubPages()
                    currentTab = 0
                    viewModel.logExpenseFromReminder(matching)
                    viewModel.clearPendingNotificationDeepLink()
                } else {
                    // On cold start, wait briefly for Room/Firestore recurring list to load before falling back
                    kotlinx.coroutines.delay(900L)
                    val retryMatch = viewModel.allRecurringExpenses.value.find { it.id == link.reminderId }
                    viewModel.dismissAllSubPages()
                    currentTab = 0
                    if (retryMatch != null) {
                        viewModel.logExpenseFromReminder(retryMatch)
                    } else if (canManage) {
                        viewModel.openRemindersManagerDialog()
                    }
                    viewModel.clearPendingNotificationDeepLink()
                }
            }
            is OikoNomosViewModel.NotificationDeepLink.DailyReminder -> {
                viewModel.dismissAllSubPages()
                currentTab = 0
                viewModel.openQuickActionChooser()
                viewModel.clearPendingNotificationDeepLink()
            }
            is OikoNomosViewModel.NotificationDeepLink.HouseholdActivity -> {
                viewModel.dismissAllSubPages()
                currentTab = 0
                viewModel.openActivityDialog()
                viewModel.clearPendingNotificationDeepLink()
            }
            is OikoNomosViewModel.NotificationDeepLink.FinancialRadar -> {
                viewModel.dismissAllSubPages()
                navHolders.activeAnalyticsSection = AnalyticsSectionCategory.PULSE.name
                analyticsDeepLinkCategoryName = AnalyticsSectionCategory.PULSE.name
                currentTab = 1
                viewModel.clearPendingNotificationDeepLink()
            }
        }
    }

    // Speech Recognition Helper (dynamically aligned with selected app language)
    val latestAppLanguage by rememberUpdatedState(appLanguage)
    val speechHelper = remember {
        SpeechRecognitionHelper(
            context = context,
            onListeningStateChanged = { listening ->
                viewModel.setListening(listening)
            },
            onResult = { text ->
                viewModel.processVoiceInput(text)
                viewModel.dismissVoiceInputDialog()
            },
            onError = { errMsg ->
                viewModel.showSnackbar(errMsg)
            },
            onRmsChanged = { rms ->
                viewModel.setMicSoundLevel(rms)
            },
            languageProvider = { latestAppLanguage }
        )
    }

    var isRequestingMicPermission by remember { mutableStateOf(false) }
    val latestShowVoiceInputDialog by rememberUpdatedState(showVoiceInputDialog)

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if ((event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) && !isRequestingMicPermission) {
                speechHelper.cancelListening()
                viewModel.dismissVoiceInputDialog()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            speechHelper.cancelListening()
        }
    }

    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        isRequestingMicPermission = false
        val langNow = com.example.util.Localization.Language.fromCode(latestAppLanguage)
        if (isGranted) {
            try {
                if (!latestShowVoiceInputDialog) {
                    // Opening VoiceInputDialog automatically triggers onStartListening() once
                    viewModel.openVoiceInputDialog()
                } else {
                    speechHelper.startListening()
                }
            } catch (t: Throwable) {
                viewModel.showSnackbar(
                    com.example.util.Localization.tr(langNow, "Microphone start error", "Σφάλμα εκκίνησης μικροφώνου")
                )
            }
        } else {
            viewModel.dismissVoiceInputDialog()
            viewModel.showSnackbar(
                com.example.util.Localization.tr(
                    langNow,
                    "Microphone permission is required for voice entry. You can also use the quick examples!",
                    "Απαιτείται άδεια μικροφώνου για φωνητική καταχώρηση. Μπορείτε να χρησιμοποιήσετε τα έτοιμα παραδείγματα!"
                )
            )
        }
    }

    fun handleMicToggle() {
        try {
            if (isListening) {
                speechHelper.stopListening()
            } else {
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

                if (hasPermission) {
                    speechHelper.startListening()
                } else {
                    isRequestingMicPermission = true
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        } catch (t: Throwable) {
            isRequestingMicPermission = false
            val langNow = com.example.util.Localization.Language.fromCode(latestAppLanguage)
            val fallback = com.example.util.Localization.tr(langNow, "unavailable", "μη διαθέσιμο")
            viewModel.showSnackbar(
                com.example.util.Localization.trFormat(
                    langNow,
                    "Microphone error: %1\$s",
                    "Σφάλμα μικροφώνου: %1\$s",
                    t.localizedMessage ?: fallback
                )
            )
        }
    }

    val isDarkTheme = when {
        themeMode.equals("DARK", ignoreCase = true) -> true
        themeMode.equals("LIGHT", ignoreCase = true) -> false
        else -> isSystemInDarkTheme()
    }

    val density = LocalDensity.current
    val isBottomBarVisibleState = remember { mutableStateOf(true) }
    val bottomBarHeightPxState = remember { mutableIntStateOf(0) }
    val bottomBarHideAnimatable = remember { Animatable(0f) }
    val homeListState = rememberLazyListState()
    val analyticsListState = rememberLazyListState()

    LaunchedEffect(currentTab, activeSubPage) {
        val currentLegalTab = legalDocumentsInitialTab
        if (currentLegalTab != null) {
            navHolders.lastLegalTab = currentLegalTab
        }
        val reenteringAnalyticsFresh = activeSubPage == null &&
            currentTab == 1 &&
            (navHolders.previousTab != 1 || navHolders.previousSubPage != null) &&
            analyticsDeepLinkCategoryName == null &&
            navHolders.pendingBackTarget == null
        if (reenteringAnalyticsFresh) {
            navHolders.activeAnalyticsSection = AnalyticsSectionCategory.OVERVIEW.name
        }
        navHolders.previousTab = currentTab
        navHolders.previousSubPage = activeSubPage

        val dest = BackNavigationPolicy.Destination(
            tabIndex = currentTab,
            subPageKey = activeSubPage?.name,
            analyticsSectionKey = if (activeSubPage == null && currentTab == 1) {
                navHolders.activeAnalyticsSection
            } else {
                null
            }
        )
        if (navHolders.pendingBackTarget == dest) {
            navHolders.pendingBackTarget = null
        } else {
            navHolders.pendingBackTarget = null
            backTracker.navigateTo(dest)
        }
    }

    fun applyBackDestination(dest: BackNavigationPolicy.Destination) {
        val willTriggerRootNavEffect =
            dest.tabIndex != currentTab || dest.subPageKey != activeSubPage?.name
        navHolders.pendingBackTarget = if (willTriggerRootNavEffect) dest else null
        isBottomBarVisibleState.value = true

        if (activeSubPage == InAppSubPage.HOUSEHOLDS && dest.subPageKey != InAppSubPage.HOUSEHOLDS.name) {
            viewModel.clearVerifiedUserLookupState()
        }

        val targetTab = dest.tabIndex.coerceIn(0, 3)
        currentTab = targetTab
        if (dest.subPageKey == null && targetTab == 1 && !dest.analyticsSectionKey.isNullOrBlank()) {
            navHolders.activeAnalyticsSection = dest.analyticsSectionKey
            analyticsDeepLinkCategoryName = dest.analyticsSectionKey
        }

        if (activeSubPage != null || dest.subPageKey != null) {
            viewModel.dismissAllSubPages()
        }
        when (dest.subPageKey) {
            InAppSubPage.PROFILE.name -> viewModel.openUserProfileDialog()
            InAppSubPage.HOUSEHOLDS.name -> viewModel.openExodologioDetailsDialog()
            InAppSubPage.REMINDERS.name -> if (canManage) viewModel.openRemindersManagerDialog()
            InAppSubPage.GOALS.name -> viewModel.openSavingsGoalsManagerDialog()
            InAppSubPage.SETTINGS.name -> viewModel.openSettingsDialog()
            InAppSubPage.FINSAY_PRO.name -> viewModel.openFinsayProPage()
            InAppSubPage.GUIDE.name -> viewModel.openOnboardingGuide()
            InAppSubPage.LEGAL.name -> viewModel.openLegalDocumentsPage(navHolders.lastLegalTab)
        }
    }

    val isOnHome = activeSubPage == null && currentTab == 0
    val isVoiceOverlayActive = isListening && !showVoiceInputDialog
    val hasActiveHomeSearch = isOnHome && searchQuery.isNotBlank()

    // Keep BackHandler disabled on Home (when no voice overlay/search/drawer is active) so native Android / Predictive Back exits cleanly
    BackHandler(
        enabled = !showBurgerMenu && (isVoiceOverlayActive || hasActiveHomeSearch || !isOnHome)
    ) {
        if (isVoiceOverlayActive) {
            speechHelper.stopListening()
            return@BackHandler
        }
        if (hasActiveHomeSearch) {
            viewModel.setSearchQuery("")
            isBottomBarVisibleState.value = true
            return@BackHandler
        }
        val result = backTracker.onBackPressed()
        if (!result.shouldExit) {
            applyBackDestination(result.destination)
        }
    }

    var lastConsumedHomeScrollToTop by remember { mutableIntStateOf(0) }
    LaunchedEffect(currentTab, activeSubPage, homeScrollToTopTrigger) {
        if (activeSubPage == null && currentTab == 0 && homeScrollToTopTrigger > lastConsumedHomeScrollToTop) {
            lastConsumedHomeScrollToTop = homeScrollToTopTrigger
            homeListState.animateScrollToItem(0)
        }
    }

    var pendingHomeDrillDownTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(homeDrillDownScrollTrigger) {
        if (homeDrillDownScrollTrigger > 0) {
            pendingHomeDrillDownTrigger = homeDrillDownScrollTrigger
        }
    }

    val scrollHideThresholdPx = with(density) { 12.dp.toPx() }
    val bottomBarNestedScrollConnection = remember(scrollHideThresholdPx) {
        object : NestedScrollConnection {
            private var accumulatedDeltaPx = 0f

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val dy = consumed.y
                if (dy == 0f) {
                    // Reaching/pulling at top edge ensures the footer immediately reappears
                    if (available.y > 0f && !isBottomBarVisibleState.value) {
                        isBottomBarVisibleState.value = true
                        accumulatedDeltaPx = 0f
                    }
                    return Offset.Zero
                }
                if (dy < 0f) {
                    // Scrolling down -> hide smoothly once threshold is crossed
                    if (accumulatedDeltaPx > 0f) accumulatedDeltaPx = 0f
                    accumulatedDeltaPx += dy
                    if (accumulatedDeltaPx <= -scrollHideThresholdPx && isBottomBarVisibleState.value) {
                        isBottomBarVisibleState.value = false
                        accumulatedDeltaPx = 0f
                    }
                } else {
                    // Scrolling up -> show smoothly once threshold is crossed
                    if (accumulatedDeltaPx < 0f) accumulatedDeltaPx = 0f
                    accumulatedDeltaPx += dy
                    if (accumulatedDeltaPx >= scrollHideThresholdPx && !isBottomBarVisibleState.value) {
                        isBottomBarVisibleState.value = true
                        accumulatedDeltaPx = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(currentTab, activeSubPage, homeScrollToTopTrigger, isListening, showBurgerMenu) {
        isBottomBarVisibleState.value = true
    }

    BottomBarVisibilityAnimator(
        isVisibleState = isBottomBarVisibleState,
        hideAnimatable = bottomBarHideAnimatable
    )

    CompositionLocalProvider(LocalCurrencySymbol provides currencySymbol) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenHeightDp = maxHeight
        val fontScale = density.fontScale

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {},
            topBar = {
                val topBarBg = if (isDarkTheme) Color(0xFF0F172A) else Color.White
                val topBarBorder = if (isDarkTheme) Color(0xFF334155).copy(alpha = 0.5f) else Color(0xFFE2E8F0).copy(alpha = 0.6f)
                val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val needsTallScreenHeaderCompensation =
                    fontScale < 0.96f || statusBarTop < 46.dp || (screenHeightDp >= 860.dp && statusBarTop < 48.dp)
                val targetTotalHeaderHeight = (screenHeightDp * 0.138f).coerceIn(112.dp, 134.dp)
                val defaultHeaderHeight = statusBarTop + 64.dp
                val missingHeaderHeight = if (needsTallScreenHeaderCompensation) {
                    val deficit = (targetTotalHeaderHeight - defaultHeaderHeight).coerceAtLeast(0.dp)
                    val smallFontBonus = if (fontScale < 0.96f) {
                        ((1.0f - fontScale) * 40f).dp.coerceIn(0.dp, 12.dp)
                    } else 0.dp
                    (deficit + smallFontBonus).coerceIn(0.dp, 36.dp)
                } else {
                    0.dp
                }
                val extraHeaderTop = (missingHeaderHeight * 0.72f).coerceIn(0.dp, 26.dp)
                val extraHeaderBottom = (missingHeaderHeight - extraHeaderTop).coerceIn(0.dp, 10.dp)
                Surface(
                    color = topBarBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(width = 1.dp, color = topBarBorder)
                ) {
                    TopAppBar(
                    title = {
                        val brandWordmarkTint = resolveFinsayBrandTint(
                            brandColor = MaterialTheme.finsayColors.brand,
                            isDarkSurface = isDarkTheme
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (activeSubPage == InAppSubPage.HOUSEHOLDS) {
                                        viewModel.clearVerifiedUserLookupState()
                                    }
                                    backTracker.resetToHome()
                                    navHolders.pendingBackTarget = if (activeSubPage != null || currentTab != 0) {
                                        BackNavigationPolicy.Destination.HOME
                                    } else {
                                        null
                                    }
                                    viewModel.dismissAllSubPages()
                                    currentTab = 0
                                    viewModel.setSearchQuery("")
                                    viewModel.clearSpecialDrillDownFilter()
                                    viewModel.requestHomeScrollToTop()
                                }
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                .testTag("app_brand_home_button")
                        ) {
                            OikoNomosLogo(
                                isDarkTheme = false,
                                size = 36.dp,
                                tint = brandWordmarkTint
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Finsay",
                                fontFamily = ModernFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 25.sp,
                                letterSpacing = (-0.5).sp,
                                color = brandWordmarkTint
                            )
                        }
                    },
                    actions = {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.finsayColors.brand.copy(alpha = 0.12f),
                            modifier = Modifier
                                .size(34.dp)
                                .clickable { viewModel.openUserProfileDialog() }
                                .testTag("topbar_user_avatar")
                        ) {
                            UserAvatar(
                                photoUrl = userProfile?.photoUrl?.ifBlank { null } ?: currentUser?.photoUrl?.toString(),
                                displayName = userProfile?.displayName?.ifBlank { null } ?: currentUser?.displayName,
                                modifier = Modifier.fillMaxSize(),
                                fontSize = 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = { viewModel.openBurgerMenu() },
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .testTag("burger_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = com.example.util.Localization.menuTitle(lang),
                                tint = if (isDarkTheme) Color.White else Emerald950,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = topBarBg,
                        titleContentColor = if (isDarkTheme) Color.White else Emerald950,
                        actionIconContentColor = if (isDarkTheme) Color.White else Emerald950
                    ),
                    modifier = Modifier.padding(top = extraHeaderTop, bottom = extraHeaderBottom)
                )
            }
        },
        bottomBar = {}
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .nestedScroll(bottomBarNestedScrollConnection)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Active Household Bar (Visible across all tabs so user can always see and switch active exodologio)
            HouseholdActiveBar(
                currentHousehold = currentHousehold,
                households = userHouseholds,
                appLanguage = appLanguage,
                isDarkTheme = isDarkTheme,
                isPro = isUserPro,
                isSharedHouseholdPro = isCoveredBySharedPro,
                currentUserId = currentUser?.uid.orEmpty(),
                syncStatus = syncStatusState,
                activityCount = householdActivities.size,
                onOpenActivity = { viewModel.openActivityDialog() },
                onRefreshSync = { viewModel.refreshCloudSync() },
                onSelectHousehold = { viewModel.switchExodologio(it) },
                onManageHouseholdsClick = { viewModel.openExodologioDetailsDialog() },
                onCreateNewHouseholdClick = { viewModel.openExodologioManager() },
                onSwitchClick = { viewModel.openExodologioManager() }
            )

            // Unified Sticky Period Selector Bar (persists across Home & Analytics tabs)
            AnimatedVisibility(
                visible = activeSubPage == null && (currentTab == 0 || currentTab == 1),
                enter = expandVertically(animationSpec = tween(180)) + fadeIn(animationSpec = tween(160)),
                exit = shrinkVertically(animationSpec = tween(150)) + fadeOut(animationSpec = tween(120))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.finsayColors.canvas)
                        .padding(horizontal = 16.dp, vertical = 3.dp)
                ) {
                    val getUnifiedMonthLabel: (String) -> String = remember(lang) {
                        val parseFmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
                        val displayFmt = SimpleDateFormat("LLLL yyyy", com.example.util.Localization.getDateLocale(lang))
                        val cache = HashMap<String, String>()
                        val resolver: (String) -> String = { key ->
                            cache.getOrPut(key) {
                                try {
                                    val date = parseFmt.parse(key) ?: Date()
                                    displayFmt.format(date).replaceFirstChar { it.uppercase() }
                                } catch (_: Exception) {
                                    key
                                }
                            }
                        }
                        resolver
                    }
                    AnalyticsPeriodSelectorCard(
                        filterScope = analyticsFilterScope,
                        selectedPeriodKey = analyticsPeriodKey,
                        selectedYearKey = resolvedAnalyticsYearKey,
                        currentMonthKey = currentMonthKey,
                        currentMonthLabel = currentMonthLabel,
                        currentYearKey = currentYearKey,
                        availableMonths = availablePeriodMonths,
                        availableYears = availablePeriodYears,
                        periodExpensesCount = allRealExpensesCount,
                        periodIncomesCount = allIncomes.size,
                        lang = lang,
                        getMonthLabel = getUnifiedMonthLabel,
                        onFilterScopeChange = { newScope ->
                            applyUnifiedPeriod(newScope, analyticsPeriodKey, resolvedAnalyticsYearKey)
                        },
                        onSelectedPeriodKeyChange = { newPeriod ->
                            applyUnifiedPeriod("MONTH", newPeriod, resolvedAnalyticsYearKey)
                        },
                        onSelectedYearKeyChange = { newYear ->
                            applyUnifiedPeriod("YEAR", analyticsPeriodKey, newYear)
                        },
                        compact = true
                    )
                }
            }

            // Google Play Store App Update Banner
            AnimatedVisibility(
                visible = isAppUpdateBannerVisible,
                enter = FinsayMotion.BannerEnter,
                exit = FinsayMotion.BannerExit
            ) {
                AppUpdateBanner(
                    appLanguage = appLanguage,
                    onUpdateClick = { AppUpdateChecker.openPlayStoreForUpdate(context) },
                    onDismissClick = { AppUpdateChecker.dismissUpdateBanner(context) }
                )
            }

            // Forward-compatibility notice when a shared book contains an unknown splitType
            AnimatedVisibility(
                visible = hasUnknownSplitTypes &&
                    dismissedUnknownSplitHouseholdId != activeHouseholdIdForNotice &&
                    currentTab == 0 &&
                    activeSubPage == null,
                enter = FinsayMotion.BannerEnter,
                exit = FinsayMotion.BannerExit
            ) {
                UnknownFeatureNoticeBanner(
                    lang = lang,
                    onUpdateClick = { AppUpdateChecker.openPlayStoreForUpdate(context) },
                    onDismissClick = { dismissedUnknownSplitHouseholdId = activeHouseholdIdForNotice },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Bank Notification Auto-Catcher Banner (Pro-only)
            AnimatedVisibility(
                visible = isUserPro && bankAutoCatcherEnabled && pendingBankTransactions.isNotEmpty(),
                enter = FinsayMotion.BannerEnter,
                exit = FinsayMotion.BannerExit
            ) {
                BankNotificationBanner(
                    transactions = pendingBankTransactions,
                    appLanguage = appLanguage,
                    resolveSuggestedCategory = { tx ->
                        viewModel.resolveSuggestedCategoryForBankTx(tx)?.let {
                            com.example.util.Localization.translateCategory(it.name, lang)
                        }
                    },
                    onConfirmTransaction = { viewModel.confirmBankTransaction(it) },
                    onDismissTransaction = { viewModel.dismissBankTransaction(it) }
                )
            }

            // Bill / Expense Reminders Due Banner (CREATOR/EDITOR only per RBAC 4.2)
            AnimatedVisibility(
                visible = canManage && activeDueReminders.isNotEmpty(),
                enter = FinsayMotion.BannerEnter,
                exit = FinsayMotion.BannerExit
            ) {
                ReminderNotificationBanner(
                    reminders = activeDueReminders,
                    appLanguage = appLanguage,
                    onRecordReminder = { viewModel.logExpenseFromReminder(it) },
                    onDismissReminder = { viewModel.dismissDueReminder(it) }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (val route = activeSubPage ?: currentTab) {
                    0 -> ExpensesScreen(
                        expenses = expenses,
                        incomes = filteredIncomes,
                        allExpenses = allExpenses,
                        allIncomes = allIncomes,
                        recurringExpenses = recurringExpenses,
                        savingsGoals = savingsGoals,
                        categories = categories,
                        members = members,
                        selectedMemberFilter = selectedMemberFilter,
                        selectedCategoryFilter = selectedCategoryFilter,
                        searchQuery = searchQuery,
                        selectedMonthKey = activeUnifiedMonthKey,
                        selectedTypeFilter = homeSelectedTypeFilter,
                        activeSpecialFilter = activeSpecialFilter,
                        drillDownScrollTrigger = pendingHomeDrillDownTrigger,
                        scrollToTopTrigger = 0,
                        appLanguage = appLanguage,
                        onMemberFilterChange = { viewModel.setMemberFilter(it) },
                        onCategoryFilterChange = { viewModel.setCategoryFilter(it) },
                        onSearchQueryChange = { viewModel.setSearchQuery(it) },
                        onMonthKeyChange = { viewModel.setHomeSelectedMonthKey(it) },
                        onTypeFilterChange = { viewModel.setHomeSelectedTypeFilter(it) },
                        onClearSpecialFilter = { viewModel.clearSpecialDrillDownFilter() },
                        onAddManualExpense = { viewModel.openManualExpenseDialog() },
                        onAddManualIncome = { viewModel.openManualIncomeDialog() },
                        onScanReceipt = { viewModel.openReceiptScanDialog() },
                        onVoiceExpense = { viewModel.openVoiceInputDialog() },
                        onEditExpense = { viewModel.openManualExpenseDialog(it) },
                        onDeleteExpense = { viewModel.deleteExpense(it) },
                        onDuplicateExpense = { viewModel.duplicateExpenseToday(it) },
                        onEditIncome = { viewModel.openManualIncomeDialog(it) },
                        onDeleteIncome = { viewModel.deleteIncome(it) },
                        onExportExcel = { viewModel.openExportReportDialog() },
                        onExportPdf = { viewModel.openExportReportDialog() },
                        onShareReport = { viewModel.openExportReportDialog() },
                        onAddMember = { viewModel.openMemberDialog() },
                        onAddCategory = { viewModel.openCategoryDialog() },
                        onSeedStandardCategories = { viewModel.seedStandardCategories() },
                        isInitialLoading = isInitialExpensesLoading,
                        advancedFilter = advancedFilter,
                        onAdvancedFilterChange = { viewModel.setAdvancedFilter(it) },
                        onBulkUpdateExpenseCategory = { ids, cat -> viewModel.bulkUpdateExpenseCategory(ids, cat) },
                        onBulkDeleteSelected = { expIds, incIds -> viewModel.bulkDeleteTransactions(expIds, incIds) },
                        householdName = currentHousehold?.name.orEmpty(),
                        splitConfig = currentSplitConfig,
                        hasMoreOlderHistory = hasMoreOlderHistory,
                        isLoadingOlderHistory = isLoadingOlderHistory,
                        onLoadOlderHistory = { viewModel.loadOlderHistory() },
                        onboardingMonthlyBudgetBaseline = onboardingMonthlyBudgetBaseline,
                        listState = homeListState,
                        onDrillDownScrollHandled = { pendingHomeDrillDownTrigger = 0 },
                        onOpenPulse = remember {
                            {
                                navHolders.activeAnalyticsSection = AnalyticsSectionCategory.PULSE.name
                                analyticsDeepLinkCategoryName = AnalyticsSectionCategory.PULSE.name
                                currentTab = 1
                            }
                        }
                    )
                    1 -> AnalyticsScreen(
                        expenses = allExpenses,
                        incomes = allIncomes,
                        categories = categories,
                        members = members,
                        recurringExpenses = recurringExpenses,
                        savingsGoals = savingsGoals,
                        appLanguage = appLanguage,
                        isPro = isUserPro,
                        canManageStructure = canManage,
                        onShowPremiumPaywall = { viewModel.showPremiumPaywall(it) },
                        onExportReport = { viewModel.openExportReportDialog() },
                        onManageCategories = { currentTab = 3 },
                        onOpenSavingsGoals = { viewModel.openSavingsGoalsManagerDialog() },
                        onDrillDownToHome = { request ->
                            viewModel.applyHomeDrillDown(request)
                            currentTab = 0
                        },
                        onSettleTransfer = { from, to, amount, ts ->
                            viewModel.recordSettlementTransfer(from, to, amount, ts)
                        },
                        initialFilterScope = analyticsFilterScope,
                        initialPeriodKey = analyticsPeriodKey,
                        initialYearKey = resolvedAnalyticsYearKey,
                        initialSplitMode = analyticsSplitMode,
                        splitConfig = currentSplitConfig,
                        householdName = currentHousehold?.name.orEmpty(),
                        currencyCode = currentHousehold?.currencyCode?.ifBlank { "EUR" } ?: "EUR",
                        dismissedRadarKeys = dismissedRadarKeys,
                        onDismissRadarInsight = { viewModel.dismissRadarInsight(it) },
                        onConvertRadarToRecurring = { candidate ->
                            val matchedCat = categories.find { it.id == candidate.categoryId }
                                ?: categories.find { it.name.equals(candidate.categoryName, ignoreCase = true) }
                                ?: categories.firstOrNull()
                            viewModel.saveRecurringExpense(
                                id = 0L,
                                title = candidate.displayTitle,
                                amount = candidate.latestAmount,
                                categoryId = matchedCat?.id ?: candidate.categoryId,
                                categoryName = matchedCat?.name ?: candidate.categoryName,
                                dayOfMonth = candidate.suggestedDayOfMonth,
                                note = "",
                                payerMemberId = defaultPayerMember?.id ?: 0L,
                                payerMemberName = defaultPayerMember?.name.orEmpty(),
                                reminderHour = 9,
                                reminderMinute = 0,
                                splitType = "ALL_FAMILY",
                                memberIds = emptyList(),
                                memberNamesDisplay = com.example.util.Localization.allMembersWord(lang),
                                payerMemberIdsCsv = defaultPayerMember?.id?.let { "$it" }.orEmpty(),
                                payerAmountsCsv = "",
                                autoRegisterIfDue = false
                            )
                            viewModel.dismissRadarInsight(candidate.normalizedKey)
                        },
                        onMarkRadarSubscriptionCanceled = { candidate ->
                            viewModel.markRadarSubscriptionCanceled(candidate)
                        },
                        canceledSubscriptions = canceledSubscriptions,
                        lockedSurplusWeekKeys = lockedSurplusWeekKeys,
                        onboardingMonthlyBudgetBaseline = onboardingMonthlyBudgetBaseline,
                        onLockWeeklySurplusToGoal = { goal, amount, weekKey ->
                            viewModel.lockWeeklySurplusToGoal(goal, amount, weekKey)
                        },
                        previousMonthPulse = previousMonthPulse,
                        onOpenMonthlyPulse = { showMonthlyPulseManually = true },
                        onAnalyticsStateChange = { scope, period, year, split ->
                            analyticsFilterScope = scope
                            analyticsPeriodKey = period
                            analyticsYearKey = year
                            analyticsSplitMode = split
                        },
                        listState = analyticsListState,
                        requestedCategoryName = analyticsDeepLinkCategoryName,
                        onRequestedCategoryHandled = { analyticsDeepLinkCategoryName = null },
                        onSelectedCategoryChange = { newSectionName ->
                            navHolders.activeAnalyticsSection = newSectionName
                            backTracker.navigateTo(
                                BackNavigationPolicy.Destination(
                                    tabIndex = 1,
                                    subPageKey = null,
                                    analyticsSectionKey = newSectionName
                                )
                            )
                        }
                    )
                    2 -> MembersScreen(
                        members = members,
                        currentHousehold = currentHousehold,
                        isPremium = isUserPro,
                        appLanguage = appLanguage,
                        canManage = canManage,
                        currentUserEmail = currentUser?.email ?: userProfile?.email ?: "",
                        deletedMembers = deletedMembers,
                        expenses = allExpenses,
                        onAddMember = { viewModel.openMemberDialog() },
                        onEditMember = { viewModel.openMemberDialog(it) },
                        onDeleteMember = { viewModel.deleteMember(it) },
                        onRestoreMember = { viewModel.restoreMember(it) },
                        onPermanentDeleteMember = { viewModel.permanentDeleteMember(it) },
                        onUpdateMemberColor = { member, color -> viewModel.updateMemberColor(member, color) },
                        onMoveMemberUp = { viewModel.moveMemberUp(it) },
                        onMoveMemberDown = { viewModel.moveMemberDown(it) },
                        onShowPremiumPaywall = { viewModel.showPremiumPaywall(it) },
                        onSaveSplitConfig = { viewModel.updateHouseholdSplitRules(it) },
                        onShowMessage = { viewModel.showSnackbar(it) }
                    )
                    3 -> CategoriesScreen(
                        categories = categories,
                        incomeCategories = incomeCategories,
                        appLanguage = appLanguage,
                        canManage = canManage,
                        isPro = isUserPro,
                        deletedCategories = deletedCategories,
                        onAddCategory = { type -> viewModel.openCategoryDialog(null, type) },
                        onEditCategory = { viewModel.openCategoryDialog(it, it.categoryType) },
                        onDeleteCategory = { viewModel.deleteCategory(it) },
                        onRestoreCategory = { viewModel.restoreCategory(it) },
                        onPermanentDeleteCategory = { viewModel.permanentDeleteCategory(it) },
                        onMoveCategoryUp = { viewModel.moveCategoryUp(it) },
                        onMoveCategoryDown = { viewModel.moveCategoryDown(it) },
                        onSeedStandardCategories = { type -> viewModel.seedStandardCategories(type) }
                    )
                    InAppSubPage.PROFILE -> {
                        val realProfileExpenses = remember(expenses) { expenses.excludingSettlements() }
                        UserProfileDialog(
                            currentUser = currentUser,
                            userProfile = userProfile,
                            isPro = isPersonalPro,
                            expenseCount = realProfileExpenses.size,
                            totalSpent = realProfileExpenses.sumOf { it.amount },
                        currencySymbol = currencySymbol,
                        appLanguage = appLanguage,
                        onSaveDisplayName = { viewModel.updateUserDisplayName(it) },
                        onSaveFullProfile = { first, last, birth, phone, occ, city ->
                            viewModel.updateUserFullProfile(first, last, birth, phone, occ, city)
                        },
                        onUpdateProfilePhoto = { viewModel.updateUserProfilePhoto(it) },
                        onShowPremiumPaywall = { viewModel.showPremiumPaywall("profile_upgrade") },
                        onSignIn = { viewModel.openAuthScreen() },
                        onSignOut = { viewModel.signOutUser() },
                        onDeleteAccount = { viewModel.deleteCurrentUserAccount() },
                        onDeleteAccountWithPassword = { password, onSuccess, onError ->
                            viewModel.deleteCurrentUserAccountWithPassword(password, onSuccess, onError)
                        },
                        onDeleteAccountWithGoogleToken = { idToken, onSuccess, onError ->
                            viewModel.deleteCurrentUserAccountWithGoogleToken(idToken, onSuccess, onError)
                        },
                            onDismiss = { viewModel.dismissUserProfileDialog() }
                        )
                    }
                    InAppSubPage.HOUSEHOLDS -> ExodologioDetailsDialog(
                        currentHousehold = currentHousehold,
                        allHouseholds = userHouseholds,
                        isPremium = isUserPro,
                        isOwner = isCreator,
                        isHouseholdOwner = { viewModel.isUserCreatorOfHousehold(it) },
                        getHouseholdRole = { viewModel.getUserRoleForHousehold(it) },
                        lookupState = verifiedUserLookupState,
                        resolvedUsersByUid = resolvedUsersByUid,
                        allMembers = members,
                        connectedUsers = connectedHouseholdUsers,
                        onAssignDefaultPayer = { uid, mid -> viewModel.assignUserDefaultPayer(uid, mid) },
                        onAssignDefaultPayers = { hid, uid, ids -> viewModel.assignUserDefaultPayers(hid, uid, ids) },
                        onSearchUser = { email, hid -> viewModel.searchVerifiedUserForSharing(email, hid) },
                        onClearLookup = { viewModel.clearVerifiedUserLookupState() },
                        onAddSharedUser = { hid, user, role -> viewModel.shareHouseholdWithVerifiedUser(hid, user, role) },
                        onChangeSharedUserRole = { hid, uid, email, role -> viewModel.updateSharedUserRole(hid, uid, email, role) },
                        onRemoveSharedUser = { hid, uid, email -> viewModel.removeSharedUserFromHousehold(hid, uid, email) },
                        appLanguage = appLanguage,
                        currentUserId = currentUser?.uid ?: OikoNomosViewModel.LOCAL_GUEST_UID,
                        onRenameHousehold = { viewModel.renameCurrentHousehold(it) },
                        onRenameHouseholdById = { id, name -> viewModel.renameHousehold(id, name) },
                        onSelectHousehold = { viewModel.switchExodologio(it) },
                        onCreateNewHousehold = { viewModel.createNewExodologio(it) },
                        onCreateNewHouseholdWithCurrency = { name, code -> viewModel.createNewExodologio(name, code) },
                        onUpdateHouseholdCurrency = { hid, code -> viewModel.updateHouseholdCurrency(hid, code) },
                        onDeleteHousehold = { viewModel.deleteHousehold(it) },
                        onManageMembers = {
                            viewModel.clearVerifiedUserLookupState()
                            viewModel.dismissAllSubPages()
                            currentTab = 2
                        },
                        onShowPremiumPaywall = { viewModel.showPremiumPaywall(it) },
                        onClearExpenses = { viewModel.clearCurrentExodologioExpenses() },
                        isGeneratingInvite = isGeneratingInvite,
                        isGuestMode = currentUser == null,
                        isPersonalPro = isPersonalPro,
                        onSelectSharedProHousehold = { viewModel.selectSharedProHousehold(it) },
                        onGenerateInviteLink = { h, role -> viewModel.generateHouseholdInvite(h, role) },
                        onJoinHouseholdByCode = if (currentUser != null) { code -> viewModel.joinHousehold(code) } else null,
                        onDismiss = {
                            viewModel.clearVerifiedUserLookupState()
                            viewModel.dismissExodologioDetailsDialog()
                        }
                    )
                    InAppSubPage.REMINDERS -> RemindersManagerDialog(
                        reminders = recurringExpenses,
                        categories = categories,
                        members = members,
                        defaultPayerMember = defaultPayerMember,
                        defaultPayerMembers = defaultPayerMembers,
                        onSuggestCategory = { m, afm -> viewModel.suggestCategoryForMerchant(m, afm) },
                        onLearnCategory = { m, cid, cname, afm -> viewModel.learnCategoryForMerchant(m, cid, cname, afm) },
                        isPro = isUserPro,
                        onShowPremiumPaywall = { viewModel.showPremiumPaywall(it) },
                        appLanguage = appLanguage,
                        expenses = allExpenses,
                        dismissedRadarKeys = dismissedRadarKeys,
                        onDismissRadarInsight = { viewModel.dismissRadarInsight(it) },
                        onDismiss = { viewModel.dismissRemindersManagerDialog() },
                        onSaveReminder = { id, title, amount, categoryId, categoryName, dayOfMonth, reminderHour, reminderMinute, splitType, memberIds, memberNamesDisplay, note, payerId, payerName, payerIdsCsv, payerAmountsCsv, frequency, anchorMonth ->
                            viewModel.saveRecurringExpense(
                                id = id,
                                title = title,
                                amount = amount,
                                categoryId = categoryId,
                                categoryName = categoryName,
                                dayOfMonth = dayOfMonth,
                                note = note,
                                payerMemberId = payerId,
                                payerMemberName = payerName,
                                reminderHour = reminderHour,
                                reminderMinute = reminderMinute,
                                splitType = splitType,
                                memberIds = memberIds,
                                memberNamesDisplay = memberNamesDisplay,
                                payerMemberIdsCsv = payerIdsCsv,
                                payerAmountsCsv = payerAmountsCsv,
                                autoRegisterIfDue = false,
                                frequency = frequency,
                                anchorMonth = anchorMonth
                            )
                        },
                        onToggleActive = { viewModel.toggleRecurringActive(it) },
                        onDeleteReminder = { viewModel.deleteRecurringExpense(it) },
                        onLogExpenseNow = { viewModel.logExpenseFromReminder(it) }
                    )
                    InAppSubPage.GOALS -> SavingsGoalsManagerDialog(
                        goals = savingsGoals,
                        members = members,
                        defaultPayerMember = defaultPayerMember,
                        householdName = currentHousehold?.name.orEmpty(),
                        currencySymbol = currencySymbol,
                        canManage = canManage,
                        appLanguage = appLanguage,
                        onDismiss = { viewModel.dismissSavingsGoalsManagerDialog() },
                        onOpenGoalEditor = { goal -> viewModel.openSavingsGoalDialog(goal) },
                        onDeleteGoal = { goal -> viewModel.deleteSavingsGoal(goal) },
                        onDepositToGoal = { goal, amount, payer, note ->
                            viewModel.depositToGoal(goal, amount, payer, note)
                        }
                    )
                    InAppSubPage.SETTINGS -> AppSettingsDialog(
                        currentUser = currentUser,
                        household = currentHousehold,
                        isSyncing = isSyncing,
                        themeMode = themeMode,
                        appBrandColorArgb = appBrandColorArgb,
                        appLanguage = appLanguage,
                        launchWithChooser = launchWithChooser,
                        userProfile = userProfile,
                        reminderEnabled = dailyReminderEnabled,
                        reminderHour = dailyReminderHour,
                        reminderMinute = dailyReminderMinute,
                        smartRadarEnabled = smartRadarNotificationsEnabled,
                        onToggleSmartRadar = { viewModel.toggleSmartRadarNotifications(it) },
                        notificationConsentHandled = notificationConsentCompleted,
                        bankAutoCatcherEnabled = bankAutoCatcherEnabled,
                        isPro = isUserPro,
                        onShowPremiumPaywall = { viewModel.showPremiumPaywall(it) },
                        onAcceptNotificationConsent = { viewModel.acceptNotificationConsent() },
                        onToggleReminder = { viewModel.toggleDailyReminder(it) },
                        onSetReminderTime = { h, m -> viewModel.setDailyReminderTime(h, m) },
                        onToggleBankAutoCatcher = { viewModel.toggleBankAutoCatcher(it) },
                        onThemeChange = { viewModel.setThemeMode(it) },
                        onAppBrandColorChange = { viewModel.setAppBrandColorArgb(it) },
                        onLanguageChange = { viewModel.setAppLanguage(it) },
                        onToggleLaunchWithChooser = { viewModel.setLaunchWithChooser(it) },
                        onCreateHousehold = { viewModel.createHousehold(it) },
                        onSignOut = { viewModel.signOutUser() },
                        onClearAllDataAndSignOut = { viewModel.clearCurrentHouseholdAllData() },
                        onExportBackupUri = { uri -> viewModel.exportBackupToUri(uri) },
                        onInspectBackupUri = { uri, cb -> viewModel.inspectBackupUri(uri, cb) },
                        onConfirmRestoreBackup = { payload -> viewModel.restoreBackupPayload(payload) },
                        onMessage = { viewModel.showSnackbar(it) },
                        onDismiss = { viewModel.dismissSettingsDialog() }
                    )
                    InAppSubPage.FINSAY_PRO -> FinsayProShowcasePage(
                        isPro = isPersonalPro,
                        appLanguage = appLanguage,
                        proPlanPrices = proPlanPrices,
                        onLaunchBilling = { productId ->
                            val act = context as? android.app.Activity
                            if (act != null) onLaunchBilling(act, productId) else false
                        },
                        onDismiss = { viewModel.dismissFinsayProPage() }
                    )
                    InAppSubPage.GUIDE -> OnboardingCarouselDialog(
                        appLanguage = appLanguage,
                        isPro = isUserPro,
                        onOpenProPaywall = {
                            viewModel.dismissOnboardingCarousel()
                            viewModel.showPremiumPaywall("guide_pro")
                        },
                        onDismiss = { viewModel.dismissOnboardingCarousel() },
                        onAddMember = if (canManage) {
                            {
                                viewModel.dismissOnboardingCarousel()
                                viewModel.openMemberDialog()
                            }
                        } else null,
                        onAddCategory = if (canManage) {
                            {
                                viewModel.dismissOnboardingCarousel()
                                viewModel.openCategoryDialog()
                            }
                        } else null,
                        onSeedCategories = if (canManage) {
                            {
                                viewModel.dismissOnboardingCarousel()
                                viewModel.seedStandardCategories()
                            }
                        } else null
                    )
                    InAppSubPage.LEGAL -> LegalDocumentsDialog(
                        initialTab = legalDocumentsInitialTab ?: "TERMS",
                        appLanguage = appLanguage,
                        onDismiss = { viewModel.dismissLegalDocumentsPage() }
                    )
                }
            }
            }

            // Floating bottom overlays isolated from MainScreen root recomposition via deferred offset
            MainFloatingBottomOverlays(
                bottomBarHeightPxState = bottomBarHeightPxState,
                bottomBarHideAnimatable = bottomBarHideAnimatable,
                pendingUndoDeletion = pendingUndoDeletion,
                currencySymbol = currencySymbol,
                appLanguage = appLanguage,
                isDarkTheme = isDarkTheme,
                snackbarHostState = snackbarHostState,
                isVoiceOverlayVisible = isListening && !showVoiceInputDialog,
                onUndoDeletion = { viewModel.undoPendingDeletion() },
                onDismissUndoDeletion = { viewModel.dismissUndoDeletion() },
                onCloseVoiceListening = { speechHelper.stopListening() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .zIndex(8f)
            )

            // Burger Menu Drawer: slides right-to-left over ALL height between TopBar and BottomBar (covering HouseholdActiveBar & Mic)
            BurgerMenuDrawer(
                isOpen = showBurgerMenu,
                currentUser = currentUser,
                userProfile = userProfile,
                isPro = isUserPro,
                isSharedHouseholdPro = isCoveredBySharedPro,
                currentHousehold = currentHousehold,
                currentTab = currentTab,
                appLanguage = appLanguage,
                onLanguageChange = { viewModel.setAppLanguage(it) },
                onSelectTab = {
                    if (activeSubPage == InAppSubPage.HOUSEHOLDS) viewModel.clearVerifiedUserLookupState()
                    viewModel.dismissAllSubPages()
                    currentTab = it
                },
                onOpenProfile = { viewModel.openUserProfileDialog() },
                onOpenExodologio = { viewModel.openExodologioDetailsDialog() },
                onOpenSettings = { viewModel.openSettingsDialog() },
                onOpenProInfo = { viewModel.openFinsayProPage() },
                onOpenGuide = { viewModel.openOnboardingGuide() },
                onOpenReminders = if (canManage) { { viewModel.openRemindersManagerDialog() } } else null,
                onOpenGoals = { viewModel.openSavingsGoalsManagerDialog() },
                onOpenLegal = { tab -> viewModel.openLegalDocumentsPage(tab) },
                onSignIn = { viewModel.openAuthScreen() },
                onSignOut = { viewModel.signOutUser() },
                onDismiss = { viewModel.dismissBurgerMenu() },
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(10f)
            )

            // LinkedIn-style Auto-Hide Bottom Navigation Bar isolated from MainScreen root recomposition
            MainAutoHideBottomNavigationBar(
                isDarkTheme = isDarkTheme,
                lang = lang,
                currentTab = currentTab,
                hasActiveSubPage = activeSubPage != null,
                bottomBarHeightPxState = bottomBarHeightPxState,
                bottomBarHideAnimatable = bottomBarHideAnimatable,
                onSelectTab = { tabIdx ->
                    if (activeSubPage == InAppSubPage.HOUSEHOLDS) viewModel.clearVerifiedUserLookupState()
                    viewModel.dismissAllSubPages()
                    currentTab = tabIdx
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(11f)
                    .fillMaxWidth()
            )
        }
        }
    }

    // Voice Confirmation Dialog with editable Amount, Category, Members, Date (Requirement 2)
    VoiceConfirmationDialog(
        pendingExpense = pendingParsedExpense,
        categories = categories,
        members = members,
        defaultPayerMember = defaultPayerMember,
        defaultPayerMembers = defaultPayerMembers,
        appLanguage = appLanguage,
        onConfirm = { title, amount, categoryId, categoryName, timestamp, splitType, memberIds, memberNamesDisplay, prompt, payerId, payerName, payerMemberIdsCsv, payerAmountsCsv ->
            viewModel.confirmVoiceExpense(
                title = title,
                amount = amount,
                categoryId = categoryId,
                categoryName = categoryName,
                timestamp = timestamp,
                splitType = splitType,
                memberIds = memberIds,
                memberNamesDisplay = memberNamesDisplay,
                originalPrompt = prompt,
                payerMemberId = payerId,
                payerMemberName = payerName,
                payerMemberIdsCsv = payerMemberIdsCsv,
                payerAmountsCsv = payerAmountsCsv
            )
        },
        onCancel = { viewModel.cancelPendingExpense() }
    )

    // Multi-Expense Voice Review Dialog (shown when 2+ expenses are recognized in one spoken prompt)
    if (pendingMultipleVoiceExpenses.isNotEmpty() && !showManualExpenseDialog) {
        MultiVoiceExpensesReviewDialog(
            pendingExpenses = pendingMultipleVoiceExpenses,
            categories = categories,
            appLanguage = appLanguage,
            onEditItem = { idx -> viewModel.editPendingMultiVoiceExpense(idx) },
            onRemoveItem = { idx -> viewModel.removePendingMultiVoiceExpense(idx) },
            onSaveAll = { viewModel.confirmMultipleVoiceExpenses() },
            onCancel = { viewModel.cancelPendingMultipleVoiceExpenses() }
        )
    }

    // Voice Income Confirmation Dialog (v1.1.3)
    pendingVoiceIncome?.let { incomeIntent ->
        VoiceIncomeConfirmationDialog(
            pendingIncome = incomeIntent,
            incomeCategories = incomeCategories,
            members = members,
            appLanguage = appLanguage,
            onConfirm = { title, amount, category, memberId, memberName, timestamp, note ->
                viewModel.confirmVoiceIncome(
                    title = title,
                    amount = amount,
                    category = category,
                    memberId = memberId,
                    memberName = memberName,
                    timestamp = timestamp,
                    note = note
                )
            },
            onDismiss = { viewModel.dismissPendingVoiceIncome() }
        )
    }

    // Voice Settlement Confirmation Dialog (v1.1.3)
    pendingVoiceSettlement?.let { settlementIntent ->
        VoiceSettlementConfirmationDialog(
            pendingSettlement = settlementIntent,
            members = members,
            appLanguage = appLanguage,
            onConfirm = { fromMember, toMember, amount, timestamp ->
                viewModel.confirmVoiceSettlement(
                    fromMember = fromMember,
                    toMember = toMember,
                    amount = amount,
                    timestamp = timestamp
                )
            },
            onDismiss = { viewModel.dismissPendingVoiceSettlement() }
        )
    }

    // Manual Expense Add/Edit Dialog (also powers sequential batch receipt review & multi-voice item editing)
    if (showManualExpenseDialog) {
        key(
            receiptBatchProgress?.itemKey ?: "",
            receiptBatchProgress?.currentNumber ?: 0,
            editingExpense?.id ?: 0L,
            editingExpense?.title.orEmpty(),
            editingExpense?.amount ?: 0.0
        ) {
            ManualExpenseDialog(
                expenseToEdit = editingExpense,
                categories = categories,
                members = members,
                appLanguage = appLanguage,
                defaultPayerMember = defaultPayerMember,
                defaultPayerMembers = defaultPayerMembers,
                isPro = isUserPro,
                monthlyReceiptScanUsage = monthlyReceiptScanUsage,
                onReceiptScanConsumed = { viewModel.recordReceiptScanUsed() },
                onShowPremiumPaywall = { viewModel.showPremiumPaywall(it) },
                onSuggestCategory = { m, afm -> viewModel.suggestCategoryForMerchant(m, afm) },
                onLearnCategory = { m, cid, cname, afm -> viewModel.learnCategoryForMerchant(m, cid, cname, afm) },
                receiptBatchProgress = receiptBatchProgress,
                onSkipBatchReceipt = if (receiptBatchProgress != null) {
                    { viewModel.skipCurrentBatchReceipt() }
                } else null,
                onCancelRemainingBatchReceipts = if (receiptBatchProgress != null) {
                    { viewModel.cancelRemainingBatchReceipts() }
                } else null,
                onDismiss = { viewModel.dismissManualExpenseDialog() },
                onSave = { id, title, amount, categoryId, categoryName, timestamp, splitType, memberIds, memberNamesDisplay, note, payerId, payerName, payerMemberIdsCsv, payerAmountsCsv ->
                    viewModel.saveExpense(
                        id = id,
                        title = title,
                        amount = amount,
                        categoryId = categoryId,
                        categoryName = categoryName,
                        timestamp = timestamp,
                        splitType = splitType,
                        memberIds = memberIds,
                        memberNamesDisplay = memberNamesDisplay,
                        note = note,
                        payerMemberId = payerId,
                        payerMemberName = payerName,
                        payerMemberIdsCsv = payerMemberIdsCsv,
                        payerAmountsCsv = payerAmountsCsv
                    )
                }
            )
        }
    }

    // Manual Income Dialog
    if (showManualIncomeDialog) {
        ManualIncomeDialog(
            incomeToEdit = editingIncome,
            members = members,
            incomeCategories = incomeCategories,
            expenseCategories = categories,
            appLanguage = appLanguage,
            onDismiss = { viewModel.dismissManualIncomeDialog() },
            onSave = { id, title, amount, memberId, memberName, category, timestamp, note, linkedExpenseCategoryId, linkedExpenseCategoryName ->
                viewModel.saveIncome(
                    id = id,
                    title = title,
                    amount = amount,
                    memberId = memberId,
                    memberName = memberName,
                    category = category,
                    timestamp = timestamp,
                    note = note,
                    linkedExpenseCategoryId = linkedExpenseCategoryId,
                    linkedExpenseCategoryName = linkedExpenseCategoryName
                )
            }
        )
    }

    // Member Dialog
    if (showMemberDialog) {
        MemberDialog(
            memberToEdit = editingMember,
            appLanguage = appLanguage,
            connectedUsers = connectedHouseholdUsers,
            onDismiss = { viewModel.dismissMemberDialog() },
            onSave = { id, name, role, avatarColorHex, voiceKeywords, linkedUserUid ->
                viewModel.saveMember(id, name, role, avatarColorHex, voiceKeywords, linkedUserUid)
            }
        )
    }

    // Category Dialog
    if (showCategoryDialog) {
        val activeCategoryType = editingCategory?.categoryType ?: editingCategoryType
        CategoryDialog(
            categoryToEdit = editingCategory,
            isIncomeCategory = activeCategoryType.equals("INCOME", ignoreCase = true),
            appLanguage = appLanguage,
            onDismiss = { viewModel.dismissCategoryDialog() },
            onSave = { id, name, iconKey, monthlyBudget, colorHex, voiceKeywords, fontColorHex ->
                viewModel.saveCategory(
                    id = id,
                    name = name,
                    iconKey = iconKey,
                    monthlyBudget = monthlyBudget,
                    colorHex = colorHex,
                    voiceKeywords = voiceKeywords,
                    fontColorHex = fontColorHex,
                    categoryType = activeCategoryType
                )
            }
        )
    }

    // Quick Action Chooser (Triggered on App Launch, Widget, or Manual Action)
    if (showQuickActionChooser) {
        QuickActionChooserDialog(
            appLanguage = appLanguage,
            onVoiceClick = { viewModel.openVoiceInputDialog() },
            onScanReceiptClick = { viewModel.openReceiptScanDialog() },
            onManualClick = { viewModel.openManualExpenseDialog() },
            onIncomeClick = { viewModel.openManualIncomeDialog() },
            onOpenAppClick = { viewModel.dismissQuickActionChooser() },
            onDismiss = { viewModel.dismissQuickActionChooser() }
        )
    }

    // Exodologio Manager Dialog
    if (showExodologioManagerDialog) {
        ExodologioManagerDialog(
            currentHousehold = currentHousehold,
            allHouseholds = userHouseholds,
            isPremium = isUserPro,
            isHouseholdOwner = { viewModel.isUserCreatorOfHousehold(it) },
            getHouseholdRole = { viewModel.getUserRoleForHousehold(it) },
            lookupState = verifiedUserLookupState,
            resolvedUsersByUid = resolvedUsersByUid,
            allMembers = members,
            connectedUsers = connectedHouseholdUsers,
            onAssignDefaultPayer = { uid, mid -> viewModel.assignUserDefaultPayer(uid, mid) },
            onAssignDefaultPayers = { hid, uid, ids -> viewModel.assignUserDefaultPayers(hid, uid, ids) },
            onSearchUser = { email, hid -> viewModel.searchVerifiedUserForSharing(email, hid) },
            onClearLookup = { viewModel.clearVerifiedUserLookupState() },
            onAddSharedUser = { hid, user, role -> viewModel.shareHouseholdWithVerifiedUser(hid, user, role) },
            onChangeSharedUserRole = { hid, uid, email, role -> viewModel.updateSharedUserRole(hid, uid, email, role) },
            onRemoveSharedUser = { hid, uid, email -> viewModel.removeSharedUserFromHousehold(hid, uid, email) },
            appLanguage = appLanguage,
            currentUserId = currentUser?.uid ?: OikoNomosViewModel.LOCAL_GUEST_UID,
            onSelectHousehold = { viewModel.switchExodologio(it) },
            onCreateNewHousehold = { viewModel.createNewExodologio(it) },
            onCreateNewHouseholdWithCurrency = { name, code -> viewModel.createNewExodologio(name, code) },
            onUpdateHouseholdCurrency = { hid, code -> viewModel.updateHouseholdCurrency(hid, code) },
            onDeleteHousehold = { viewModel.deleteHousehold(it) },
            onShowPremiumPaywall = { viewModel.showPremiumPaywall(it) },
            isGeneratingInvite = isGeneratingInvite,
            isGuestMode = currentUser == null,
            isPersonalPro = isPersonalPro,
            onSelectSharedProHousehold = { viewModel.selectSharedProHousehold(it) },
            onGenerateInviteLink = { h, role -> viewModel.generateHouseholdInvite(h, role) },
            onJoinHouseholdByCode = if (currentUser != null) { code -> viewModel.joinHousehold(code) } else null,
            onDismiss = {
                viewModel.clearVerifiedUserLookupState()
                viewModel.dismissExodologioManager()
            }
        )
    }

    // Premium Paywall Dialog
    if (premiumPaywallReason != null) {
        PremiumPaywallDialog(
            reason = premiumPaywallReason!!,
            appLanguage = appLanguage,
            proPlanPrices = proPlanPrices,
            onUnlockPro = { planId ->
                val act = context as? android.app.Activity
                val launched = if (act != null) onLaunchBilling(act, planId) else false
                if (!launched) {
                    try {
                        val playIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}")).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(playIntent)
                    } catch (e: Exception) {
                        Log.w("MainScreen", "Could not open Google Play Store: ${e.message}")
                    }
                    viewModel.showSnackbar(
                        com.example.util.Localization.tr(
                            lang,
                            "Connecting to Google Play... Please try again in a moment.",
                            "Σύνδεση με το Google Play... Παρακαλώ δοκιμάστε ξανά σε λίγο."
                        )
                    )
                }
            },
            onDismiss = { viewModel.dismissPremiumPaywall() }
        )
    }

    // Voice Input Dialog (Robust Speech Recording with Freemium Limit Tracking)
    if (showVoiceInputDialog) {
        VoiceInputDialog(
            isListening = isListening,
            appLanguage = appLanguage,
            monthlyUsage = monthlyVoiceUsage,
            isPro = isUserPro,
            onStartListening = { handleMicToggle() },
            onStopListening = { speechHelper.stopListening() },
            onSubmitVoiceText = { text ->
                viewModel.processVoiceInput(text)
                viewModel.dismissVoiceInputDialog()
            },
            onDismiss = {
                speechHelper.cancelListening()
                viewModel.dismissVoiceInputDialog()
            },
            onShowMessage = { viewModel.showSnackbar(it) }
        )
    }

    // Receipt OCR & AADE QR Scanner Dialog
    if (showReceiptScanDialog) {
        ReceiptScanDialog(
            categories = categories,
            members = members,
            isPro = isUserPro,
            appLanguage = appLanguage,
            monthlyUsage = monthlyReceiptScanUsage,
            onReceiptScanConsumed = { viewModel.recordReceiptScanUsed() },
            defaultPayerMember = defaultPayerMember,
            defaultPayerMembers = defaultPayerMembers,
            onSuggestCategory = { m, afm -> viewModel.suggestCategoryForMerchant(m, afm) },
            onLearnCategory = { m, cid, cname, afm -> viewModel.learnCategoryForMerchant(m, cid, cname, afm) },
            onShowPremiumPaywall = { viewModel.showPremiumPaywall(it) },
            onBatchReceiptsReady = { receipts -> viewModel.startReceiptBatchReview(receipts) },
            onShowMessage = { msg -> viewModel.showSnackbar(msg) },
            onExpenseConfirmed = { title, amount, category, timestamp, member, note ->
                viewModel.saveExpense(
                    id = 0L,
                    title = title,
                    amount = amount,
                    categoryId = category.id,
                    categoryName = category.name,
                    timestamp = timestamp,
                    splitType = "ALL_FAMILY",
                    memberIds = emptyList(),
                    memberNamesDisplay = com.example.util.Localization.allMembersWord(lang),
                    note = note,
                    payerMemberId = member?.id ?: 0L,
                    payerMemberName = member?.name ?: "",
                    payerMemberIdsCsv = if (member != null) "${member.id}" else "",
                    payerAmountsCsv = ""
                )
            },
            onDismiss = { viewModel.dismissReceiptScanDialog() }
        )
    }

    // Feature 4: Excel / PDF / CSV Full Financial Export Report Dialog
    if (showExportReportDialog) {
        ExportReportDialog(
            expenses = allExpenses,
            incomes = allIncomes,
            members = members,
            householdName = currentHousehold?.name.orEmpty(),
            appLanguage = appLanguage,
            splitConfig = currentSplitConfig,
            onDismiss = { viewModel.dismissExportReportDialog() },
            onShowMessage = { viewModel.showSnackbar(it) }
        )
    }

    // Feature 5: Savings Goal Add/Edit Dialog (CREATOR/EDITOR only per RBAC 4.2)
    if (canManage && showSavingsGoalDialog) {
        SavingsGoalDialog(
            goalToEdit = editingSavingsGoal,
            appLanguage = appLanguage,
            onDismiss = { viewModel.dismissSavingsGoalDialog() },
            onSave = { id, title, target, current, deadline, note, recordAsExpense ->
                viewModel.saveSavingsGoal(id, title, target, current, deadline, note, recordAsExpense)
            }
        )
    }

    // Feature 2: Recurring Expense Add/Edit Dialog (CREATOR/EDITOR only per RBAC 4.2)
    if (canManage && showRecurringExpenseDialog) {
        RecurringExpenseDialog(
            recurringToEdit = editingRecurringExpense,
            categories = categories,
            members = members,
            defaultPayerMember = defaultPayerMember,
            defaultPayerMembers = defaultPayerMembers,
            appLanguage = appLanguage,
            onDismiss = { viewModel.dismissRecurringExpenseDialog() },
            onSave = { id, title, amount, categoryId, categoryName, dayOfMonth, note, payerId, payerName, payerIdsCsv, payerAmountsCsv, frequency, anchorMonth ->
                viewModel.saveRecurringExpense(
                    id = id,
                    title = title,
                    amount = amount,
                    categoryId = categoryId,
                    categoryName = categoryName,
                    dayOfMonth = dayOfMonth,
                    note = note,
                    payerMemberId = payerId,
                    payerMemberName = payerName,
                    payerMemberIdsCsv = payerIdsCsv,
                    payerAmountsCsv = payerAmountsCsv,
                    frequency = frequency,
                    anchorMonth = anchorMonth
                )
            }
        )
    }

    // Household Activity History Dialog (Feature 3.1)
    if (showActivityDialog) {
        HouseholdActivityDialog(
            activities = householdActivities,
            currencySymbol = currencySymbol,
            appLanguage = appLanguage,
            onDismiss = { viewModel.dismissActivityDialog() }
        )
    }

    // 30-Second New-User Onboarding ("Aha! Moment") — strictly for brand-new users with zero data
    val showNewUserQuickOnboarding = showWelcomeCarousel &&
        !isInitialExpensesLoading &&
        allExpenses.isEmpty() &&
        allIncomes.isEmpty()

    if (showNewUserQuickOnboarding) {
        QuickAhaOnboardingDialog(
            initialCurrencyCode = currentHousehold?.currencyCode?.ifBlank { "EUR" } ?: "EUR",
            appLanguage = appLanguage,
            onSelectCurrency = { code ->
                currentHousehold?.id?.takeIf { it.isNotBlank() }?.let { hid ->
                    viewModel.updateHouseholdCurrency(hid, code)
                }
            },
            onSaveInitialMonthlyIncome = { amount ->
                viewModel.saveOnboardingMonthlyBudgetBaseline(amount)
            },
            onTryVoiceNow = {
                viewModel.dismissWelcomeCarousel()
                viewModel.openVoiceInputDialog()
            },
            onFinish = { viewModel.dismissWelcomeCarousel() }
        )
    }

    // Monthly Review ("Finsay Pulse") — auto-shown on 1st–3rd of the month OR on-demand from Analytics
    val shouldAutoShowMonthlyPulse = !showNewUserQuickOnboarding &&
        !showWelcomeCarousel &&
        !isInitialExpensesLoading &&
        MonthlyPulseHelper.shouldShowMonthlyPulse(
            lastShownMonthKey = lastShownPulseMonthKey,
            hasData = previousMonthPulse.hasData
        )

    if ((showMonthlyPulseManually || shouldAutoShowMonthlyPulse) && previousMonthPulse.hasData) {
        FinsayPulseDialog(
            pulse = previousMonthPulse,
            lang = lang,
            onDismiss = {
                showMonthlyPulseManually = false
                viewModel.markMonthlyPulseShown(previousMonthPulse.monthKey)
            }
        )
    }

    // GDPR / Privacy Consent Modal on App Start (Legacy fallback)
    if (showPrivacyConsentDialog) {
        PrivacyConsentDialog(
            appLanguage = appLanguage,
            onAccept = { viewModel.acceptPrivacyConsent() }
        )
    }

    // Household Invite Link & QR Modal
    activeHouseholdInvite?.let { invite ->
        HouseholdInviteQrDialog(
            invite = invite,
            appLanguage = appLanguage,
            onDismiss = { viewModel.clearActiveHouseholdInvite() }
        )
    }

    // Incoming Deep-Link Household Invite Confirmation Modal
    pendingIncomingInviteCode?.let { inviteCode ->
        IncomingInviteConfirmDialog(
            inviteCode = inviteCode,
            appLanguage = appLanguage,
            onConfirmJoin = { code ->
                viewModel.consumePendingIncomingInviteCode()
                viewModel.joinHousehold(code)
            },
            onDismiss = { viewModel.consumePendingIncomingInviteCode() }
        )
    }
    }
}

@Composable
private fun BottomBarVisibilityAnimator(
    isVisibleState: State<Boolean>,
    hideAnimatable: Animatable<Float, AnimationVector1D>
) {
    val isVisible = isVisibleState.value
    LaunchedEffect(isVisible) {
        hideAnimatable.animateTo(
            targetValue = if (isVisible) 0f else 1f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        )
    }
}

@Composable
private fun MainFloatingBottomOverlays(
    bottomBarHeightPxState: MutableIntState,
    bottomBarHideAnimatable: Animatable<Float, AnimationVector1D>,
    pendingUndoDeletion: com.example.ui.viewmodel.PendingUndoDeletion?,
    currencySymbol: String,
    appLanguage: String,
    isDarkTheme: Boolean,
    snackbarHostState: SnackbarHostState,
    isVoiceOverlayVisible: Boolean,
    onUndoDeletion: () -> Unit,
    onDismissUndoDeletion: () -> Unit,
    onCloseVoiceListening: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val navInsetBottomPx = WindowInsets.navigationBars.getBottom(density)

    Column(
        modifier = modifier.offset {
            val visibleBottomBarPx = ((1f - bottomBarHideAnimatable.value) * bottomBarHeightPxState.intValue).roundToInt()
            val clearancePx = maxOf(visibleBottomBarPx, navInsetBottomPx)
            IntOffset(0, -clearancePx)
        }
    ) {
        UndoDeletionBanner(
            pendingUndo = pendingUndoDeletion,
            currencySymbol = currencySymbol,
            appLanguage = appLanguage,
            onUndo = onUndoDeletion,
            onDismiss = onDismissUndoDeletion,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) { data ->
            val snackColors = MaterialTheme.finsayColors
            val msg = data.visuals.message
            val isErrorLike = msg.contains("σφάλμα", ignoreCase = true) ||
                msg.contains("error", ignoreCase = true) ||
                msg.contains("αποτυχ", ignoreCase = true) ||
                msg.contains("fail", ignoreCase = true)
            val accent = if (isErrorLike) snackColors.expense else snackColors.brand
            val container = if (isDarkTheme) Color(0xFF0F172A) else Color(0xFF1E293B)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = container,
                border = BorderStroke(1.2.dp, accent.copy(alpha = 0.75f)),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = msg,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    data.visuals.actionLabel?.let { actionLabel ->
                        Text(
                            text = actionLabel,
                            color = accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { data.performAction() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Active Voice Listening notification banner (only when classic VoiceInputDialog is not visible)
        VoiceListeningOverlay(
            isListening = isVoiceOverlayVisible,
            appLanguage = appLanguage,
            onCloseListening = onCloseVoiceListening
        )
    }
}

@Composable
private fun MainAutoHideBottomNavigationBar(
    isDarkTheme: Boolean,
    lang: com.example.util.Localization.Language,
    currentTab: Int,
    hasActiveSubPage: Boolean,
    bottomBarHeightPxState: MutableIntState,
    bottomBarHideAnimatable: Animatable<Float, AnimationVector1D>,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val navColors = MaterialTheme.finsayColors
    val navSelectedIconColor = navColors.navSelectedIcon
    val navSelectedTextColor = navColors.navSelectedText
    val navIndicatorColor = navColors.navIndicator
    val navUnselectedIconColor = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFF475569)
    val navUnselectedTextColor = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFF64748B)
    val navContainerColor = if (isDarkTheme) Color(0xFF0F172A) else Color(0xFFF1F5F2)

    val navItems = remember(lang) {
        listOf(
            Triple(
                0,
                com.example.util.Localization.tabExpenses(lang),
                Pair(FinsayCustomIcons.NavHomeSelected, FinsayCustomIcons.NavHomeUnselected)
            ) to "tab_expenses",
            Triple(
                1,
                com.example.util.Localization.tabAnalytics(lang),
                Pair(FinsayCustomIcons.NavStatsSelected, FinsayCustomIcons.NavStatsUnselected)
            ) to "tab_analytics",
            Triple(
                2,
                com.example.util.Localization.tabMembers(lang),
                Pair(FinsayCustomIcons.NavMembersSelected, FinsayCustomIcons.NavMembersUnselected)
            ) to "tab_members",
            Triple(
                3,
                com.example.util.Localization.tabCategories(lang),
                Pair(FinsayCustomIcons.NavCategoriesSelected, FinsayCustomIcons.NavCategoriesUnselected)
            ) to "tab_categories"
        )
    }

    Surface(
        color = navContainerColor,
        tonalElevation = 4.dp,
        modifier = modifier
            .onSizeChanged { bottomBarHeightPxState.intValue = it.height }
            .graphicsLayer {
                translationY = bottomBarHeightPxState.intValue * bottomBarHideAnimatable.value
            }
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 6.dp, end = 6.dp, top = 7.dp, bottom = 13.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            navItems.forEach { (item, tag) ->
                val (tabIdx, labelText, iconPair) = item
                val isSelected = !hasActiveSubPage && currentTab == tabIdx

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(15.dp))
                        .clickable { onSelectTab(tabIdx) }
                        .padding(vertical = 2.dp)
                        .testTag(tag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 61.dp, height = 33.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) navIndicatorColor else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) iconPair.first else iconPair.second,
                            contentDescription = labelText,
                            tint = if (isSelected) navSelectedIconColor else navUnselectedIconColor,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = labelText,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) navSelectedTextColor else navUnselectedTextColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
