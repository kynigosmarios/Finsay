package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billing.BillingManager
import com.example.ui.components.AppLockScreen
import com.example.ui.components.ForceUpdateBlockingDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EmailVerificationScreen
import com.example.ui.screens.LegalConsentGateScreen
import com.example.ui.screens.MainScreen
import com.example.ui.theme.DEFAULT_APP_BRAND_COLOR_ARGB
import com.example.ui.theme.Emerald700
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.finsayColors
import com.example.ui.viewmodel.OikoNomosViewModel
import com.example.util.AppBrandColorPolicy
import com.example.util.AppLockManager
import com.example.util.InAppReviewManager

class MainActivity : FragmentActivity() {

    companion object {
        const val ACTION_QUICK_EXPENSE = "ACTION_QUICK_EXPENSE"
        const val ACTION_SHORTCUT_VOICE = "com.example.ACTION_SHORTCUT_VOICE"
        const val ACTION_SHORTCUT_SCAN = "com.example.ACTION_SHORTCUT_SCAN"
        const val ACTION_SHORTCUT_EXPENSE = "com.example.ACTION_SHORTCUT_EXPENSE"
    }

    private val viewModel: OikoNomosViewModel by viewModels()
    private lateinit var billingManager: com.example.billing.BillingManager
    private var isAppLocked by mutableStateOf(false)
    private var lastResumeUpdateCheckMs: Long = 0L
    private val immediateUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        com.example.util.AppUpdateChecker.onImmediateUpdateResult(result.resultCode)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            enableEdgeToEdge()
        } catch (t: Throwable) {
            Log.w("MainActivity", "enableEdgeToEdge safe fallback: ${t.message}")
        }

        isAppLocked = AppLockManager.shouldShowLockOnLaunch(this)
        syncWindowPrivacyFlag()

        try {
            InAppReviewManager.recordAppOpen(this)
        } catch (t: Throwable) {
            Log.w("MainActivity", "InAppReviewManager init: ${t.message}")
        }

        try {
            billingManager = com.example.billing.BillingManager(
                context = this,
                onPurchasePending = {
                    runOnUiThread {
                        viewModel.onPurchasePending()
                    }
                },
                onItemAlreadyOwned = {
                    runOnUiThread {
                        viewModel.onPlayItemAlreadyOwned()
                    }
                },
                onActivePurchasesUpdated = { purchases, isFreshPurchase ->
                    runOnUiThread {
                        viewModel.onPlayPurchasesUpdated(purchases, isFreshPurchase)
                    }
                }
            )
            billingManager.startConnection()
        } catch (t: Throwable) {
            Log.w("MainActivity", "BillingManager init error: ${t.message}")
        }

        try {
            com.example.util.BankNotificationHolder.init(this)
            com.example.util.BankNotificationSystemManager.init(this)
            com.example.util.BankNotificationHolder.onTransactionRemoved = { id ->
                com.example.util.BankNotificationSystemManager.cancelNotification(this, id)
            }
        } catch (t: Throwable) {
            Log.w("MainActivity", "Bank notification init: ${t.message}")
        }

        try {
            lastResumeUpdateCheckMs = System.currentTimeMillis()
            com.example.util.AppUpdateChecker.checkForUpdate(this, immediateUpdateLauncher)
        } catch (t: Throwable) {
            Log.w("MainActivity", "AppUpdateChecker init: ${t.message}")
        }

        try {
            handleIntent(intent)
        } catch (t: Throwable) {
            Log.w("MainActivity", "handleIntent safe fallback: ${t.message}")
        }

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val appBrandColorArgb by viewModel.appBrandColorArgb.collectAsStateWithLifecycle()
            val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
            val isGuestModeActive by viewModel.isGuestModeActive.collectAsStateWithLifecycle()
            val showAuthScreen by viewModel.showAuthScreen.collectAsStateWithLifecycle()
            val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
            val proPlanPrices by (if (::billingManager.isInitialized) {
                billingManager.planPrices.collectAsStateWithLifecycle()
            } else {
                remember { mutableStateOf(BillingManager.ProPlanPrices()) }
            })
            val isDarkTheme = when {
                themeMode.equals("DARK", ignoreCase = true) -> true
                themeMode.equals("LIGHT", ignoreCase = true) -> false
                else -> isSystemInDarkTheme()
            }
            val effectiveBrandColorArgb = AppBrandColorPolicy.resolveThemeBrandColor(
                hasSignedInUser = currentUser != null,
                isGuestModeActive = isGuestModeActive,
                isShowingAuthScreen = showAuthScreen,
                activeBrandColorArgb = appBrandColorArgb
            )
            MyApplicationTheme(
                darkTheme = isDarkTheme,
                brandColorArgb = effectiveBrandColorArgb
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AppRootNavigator(
                            viewModel = viewModel,
                            proPlanPrices = proPlanPrices,
                            onLaunchBilling = { act, planId ->
                                try {
                                    if (::billingManager.isInitialized) {
                                        billingManager.launchPurchaseFlow(
                                            activity = act,
                                            productId = planId,
                                            obfuscatedAccountId = viewModel.currentUser.value?.uid ?: OikoNomosViewModel.LOCAL_GUEST_UID
                                        )
                                    } else {
                                        false
                                    }
                                } catch (t: Throwable) {
                                    Log.w("MainActivity", "launchPurchaseFlow safe fallback: ${t.message}")
                                    false
                                }
                            }
                        )

                        if (isAppLocked) {
                            AppLockScreen(
                                appLanguage = appLanguage,
                                onUnlocked = { isAppLocked = false }
                            )
                        }

                        val isForceUpdateBlockingVisible by com.example.util.AppUpdateChecker
                            .isForceUpdateBlockingVisible
                            .collectAsStateWithLifecycle()
                        if (isForceUpdateBlockingVisible) {
                            ForceUpdateBlockingDialog(
                                appLanguage = appLanguage,
                                onUpdateNowClick = {
                                    com.example.util.AppUpdateChecker.openPlayStoreForUpdate(this@MainActivity)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        syncWindowPrivacyFlag()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            AppLockManager.onAppBackgrounded()
            viewModel.onAppBackgrounded()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            if (::billingManager.isInitialized) {
                billingManager.endConnection()
            }
        } catch (t: Throwable) {
            Log.w("MainActivity", "BillingManager endConnection: ${t.message}")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        try {
            handleIntent(intent)
        } catch (t: Throwable) {
            Log.w("MainActivity", "onNewIntent safe fallback: ${t.message}")
        }
    }

    override fun onResume() {
        super.onResume()
        try {
            if (AppLockManager.shouldRelockOnResume(this)) {
                isAppLocked = true
            }
            syncWindowPrivacyFlag()
            viewModel.onAppResumed()
            if (::billingManager.isInitialized) {
                billingManager.queryActivePurchases()
            }
            if (com.example.util.BankNotificationSystemManager.isAutoCatcherActiveForPro(this)) {
                com.example.util.BankNotificationHolder.reloadFromPrefs(this)
                com.example.service.BankNotificationListenerService.requestRebindIfPossible(this)
                com.example.service.BankNotificationListenerService.scanActiveNotifications(this)
            }
            val nowMs = System.currentTimeMillis()
            if (com.example.util.AppUpdateChecker.isForceUpdateBlockingVisible.value ||
                (nowMs - lastResumeUpdateCheckMs) >= 1_800_000L
            ) {
                lastResumeUpdateCheckMs = nowMs
                com.example.util.AppUpdateChecker.checkForUpdate(this, immediateUpdateLauncher)
            }
        } catch (t: Throwable) {
            Log.w("MainActivity", "onResume safe fallback: ${t.message}")
        }
    }

    private fun syncWindowPrivacyFlag() {
        try {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setRecentsScreenshotEnabled(!AppLockManager.isLockEnabled(this))
            }
        } catch (t: Throwable) {
            Log.w("MainActivity", "syncWindowPrivacyFlag warning: ${t.message}")
        }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        try {
            val action = intent.action
            val extraAction = intent.getStringExtra("EXTRA_QUICK_ACTION")

            when {
                action == ACTION_SHORTCUT_VOICE ||
                    action == ACTION_QUICK_EXPENSE ||
                    extraAction == ACTION_QUICK_EXPENSE -> {
                    viewModel.openVoiceInputDialog()
                }
                action == ACTION_SHORTCUT_SCAN -> {
                    viewModel.openReceiptScanDialog()
                }
                action == ACTION_SHORTCUT_EXPENSE -> {
                    viewModel.openManualExpenseDialog(null)
                }
            }

            val bankTxId = intent.getStringExtra("EXTRA_BANK_TX_ID")
            if (!bankTxId.isNullOrBlank()) {
                Log.d("MainActivity", "User opened app from bank transaction notification: $bankTxId")
                com.example.util.BankNotificationHolder.reloadFromPrefs(this)
                viewModel.enqueueNotificationDeepLink(OikoNomosViewModel.NotificationDeepLink.BankTransaction(bankTxId))
                intent.removeExtra("EXTRA_BANK_TX_ID")
            }

            val billReminderId = intent.getLongExtra(com.example.reminder.BillReminderManager.EXTRA_REMINDER_ID, 0L)
            if (billReminderId > 0L) {
                viewModel.triggerReminderById(billReminderId)
                viewModel.enqueueNotificationDeepLink(OikoNomosViewModel.NotificationDeepLink.BillReminder(billReminderId))
                intent.removeExtra(com.example.reminder.BillReminderManager.EXTRA_REMINDER_ID)
            }

            if (intent.getBooleanExtra(com.example.reminder.DailyReminderManager.EXTRA_DAILY_REMINDER_TAP, false)) {
                viewModel.enqueueNotificationDeepLink(OikoNomosViewModel.NotificationDeepLink.DailyReminder)
                intent.removeExtra(com.example.reminder.DailyReminderManager.EXTRA_DAILY_REMINDER_TAP)
            }

            if (intent.getBooleanExtra(com.example.util.HouseholdActivityNotificationManager.EXTRA_OPEN_HOUSEHOLD_ACTIVITY, false)) {
                viewModel.enqueueNotificationDeepLink(OikoNomosViewModel.NotificationDeepLink.HouseholdActivity())
                intent.removeExtra(com.example.util.HouseholdActivityNotificationManager.EXTRA_OPEN_HOUSEHOLD_ACTIVITY)
            }

            if (intent.getBooleanExtra(com.example.reminder.FinancialRadarNotificationHelper.EXTRA_OPEN_FINANCIAL_RADAR, false)) {
                viewModel.enqueueNotificationDeepLink(OikoNomosViewModel.NotificationDeepLink.FinancialRadar)
                intent.removeExtra(com.example.reminder.FinancialRadarNotificationHelper.EXTRA_OPEN_FINANCIAL_RADAR)
            }

            val uriString = intent.data?.toString()
            if (!uriString.isNullOrBlank()) {
                val extractedCode = com.example.util.QrCodeHelper.extractInviteCode(uriString)
                if (!extractedCode.isNullOrBlank()) {
                    Log.d("MainActivity", "Received household invite deep-link code")
                    viewModel.handleIncomingInviteCode(extractedCode)
                    intent.data = null
                }
            }
        } catch (t: Throwable) {
            Log.w("MainActivity", "Error parsing intent: ${t.message}")
        }
    }
}

private enum class RootScreen {
    LOADING,
    AUTH,
    EMAIL_VERIFICATION,
    LEGAL_CONSENT,
    MAIN
}

@Composable
fun AppRootNavigator(
    viewModel: OikoNomosViewModel,
    proPlanPrices: BillingManager.ProPlanPrices = BillingManager.ProPlanPrices(),
    onLaunchBilling: (android.app.Activity, String) -> Boolean = { _, _ -> false }
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isUserVerified by viewModel.isUserVerifiedState.collectAsStateWithLifecycle()
    val isAuthInitialized by viewModel.isAuthInitialized.collectAsStateWithLifecycle()
    val showAuthScreen by viewModel.showAuthScreen.collectAsStateWithLifecycle()
    val hasAcceptedCurrentLegal by viewModel.hasAcceptedCurrentLegal.collectAsStateWithLifecycle()
    val isLegalStatusResolved by viewModel.isLegalStatusResolved.collectAsStateWithLifecycle()

    val currentScreen = when {
        !isAuthInitialized -> RootScreen.LOADING
        showAuthScreen && currentUser == null -> RootScreen.AUTH
        currentUser != null && !isUserVerified -> RootScreen.EMAIL_VERIFICATION
        !isLegalStatusResolved -> RootScreen.LOADING
        !hasAcceptedCurrentLegal -> RootScreen.LEGAL_CONSENT
        else -> RootScreen.MAIN
    }

    Crossfade(targetState = currentScreen, label = "root_navigation_crossfade") { screen ->
        when (screen) {
            RootScreen.LOADING -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Emerald700)
                }
            }
            RootScreen.AUTH -> {
                MyApplicationTheme(
                    darkTheme = MaterialTheme.finsayColors.isDark,
                    brandColorArgb = DEFAULT_APP_BRAND_COLOR_ARGB
                ) {
                    AuthScreen(viewModel = viewModel)
                }
            }
            RootScreen.EMAIL_VERIFICATION -> {
                currentUser?.let { user ->
                    EmailVerificationScreen(
                        user = user,
                        viewModel = viewModel
                    )
                } ?: MyApplicationTheme(
                    darkTheme = MaterialTheme.finsayColors.isDark,
                    brandColorArgb = DEFAULT_APP_BRAND_COLOR_ARGB
                ) {
                    AuthScreen(viewModel = viewModel)
                }
            }
            RootScreen.LEGAL_CONSENT -> {
                LegalConsentGateScreen(viewModel = viewModel)
            }
            RootScreen.MAIN -> {
                MainScreen(
                    viewModel = viewModel,
                    proPlanPrices = proPlanPrices,
                    onLaunchBilling = onLaunchBilling
                )
            }
        }
    }
}
