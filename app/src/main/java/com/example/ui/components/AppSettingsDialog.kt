package com.example.ui.components

import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Household
import com.example.data.model.UserProfile
import com.example.service.BankNotificationListenerService
import com.example.ui.theme.Amber700
import com.example.ui.theme.CLASSIC_FINSAY_GREEN_ARGB
import com.example.ui.theme.DEFAULT_APP_BRAND_COLOR_ARGB
import com.example.ui.theme.Emerald700
import com.example.ui.theme.finsayColors
import com.example.util.AppLockManager
import com.example.util.Localization
import com.google.firebase.auth.FirebaseUser

@Composable
fun AppSettingsDialog(
    currentUser: FirebaseUser?,
    household: Household?,
    isSyncing: Boolean,
    themeMode: String,
    appBrandColorArgb: Long = DEFAULT_APP_BRAND_COLOR_ARGB,
    appLanguage: String = "EL",
    launchWithChooser: Boolean,
    userProfile: UserProfile? = null,
    reminderEnabled: Boolean = false,
    reminderHour: Int = 21,
    reminderMinute: Int = 30,
    notificationConsentHandled: Boolean = false,
    bankAutoCatcherEnabled: Boolean = true,
    smartRadarEnabled: Boolean = false,
    isPro: Boolean = false,
    onShowPremiumPaywall: (String) -> Unit = {},
    onAcceptNotificationConsent: () -> Unit = {},
    onToggleReminder: (Boolean) -> Unit = {},
    onSetReminderTime: (Int, Int) -> Unit = { _, _ -> },
    onToggleBankAutoCatcher: (Boolean) -> Unit = {},
    onToggleSmartRadar: (Boolean) -> Unit = {},
    onThemeChange: (String) -> Unit,
    onAppBrandColorChange: (Long) -> Unit = {},
    onLanguageChange: (String) -> Unit = {},
    onToggleLaunchWithChooser: (Boolean) -> Unit,
    onCreateHousehold: (String) -> Unit,
    onOpenReminders: (() -> Unit)? = null,
    onSignOut: () -> Unit,
    onClearAllDataAndSignOut: () -> Unit = {},
    onExportBackupUri: (android.net.Uri) -> Unit = {},
    onInspectBackupUri: (android.net.Uri, (Result<com.example.util.LocalBackupManager.FinsayBackupPayload>) -> Unit) -> Unit = { _, _ -> },
    onConfirmRestoreBackup: (com.example.util.LocalBackupManager.FinsayBackupPayload) -> Unit = {},
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val brandColor = MaterialTheme.finsayColors.brand
    var showAppColorPickerDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var showNotificationConsentDialog by remember { mutableStateOf(false) }
    var showSmartNotificationsInfoDialog by remember { mutableStateOf(false) }
    var showBankInfoDialog by remember { mutableStateOf(false) }
    var showBankDisclosureDialog by remember { mutableStateOf(false) }
    var showBackupRestoreDialog by remember { mutableStateOf(false) }
    var pendingRestorePayload by remember { mutableStateOf<com.example.util.LocalBackupManager.FinsayBackupPayload?>(null) }
    var showContactDialog by remember { mutableStateOf(false) }
    val lang = Localization.Language.fromCode(appLanguage)
    val context = androidx.compose.ui.platform.LocalContext.current

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            showBackupRestoreDialog = false
            onExportBackupUri(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onInspectBackupUri(uri) { result ->
                result.onSuccess { payload ->
                    showBackupRestoreDialog = false
                    pendingRestorePayload = payload
                }.onFailure {
                    onMessage(
                        Localization.tr(
                            lang,
                            "Invalid backup file",
                            "Μη έγκυρο αρχείο αντιγράφου ασφαλείας"
                        )
                    )
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            onToggleReminder(true)
        }
    }

    val radarNotificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            onToggleSmartRadar(true)
        }
    }

    val openBankNotificationAccessSettings = {
        val componentName = ComponentName(context, BankNotificationListenerService::class.java)
        val openedDirect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val detailIntent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
                    putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        componentName.flattenToString()
                    )
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(detailIntent)
                true
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
        if (!openedDirect) {
            try {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (_: Exception) {
                onMessage(
                    Localization.tr(
                        lang,
                        "Go to Settings > Notifications > Notification access to enable Finsay",
                        "Μεταβείτε στις Ρυθμίσεις > Ειδοποιήσεις για ενεργοποίηση του Finsay"
                    )
                )
            }
        }
    }


    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .testTag("app_settings_dialog")
    ) {
        // Page Header Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("app_settings_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = Localization.tr(lang, "Back", "Επιστροφή"),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = brandColor.copy(alpha = 0.12f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = brandColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = Localization.appSettings(lang),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Scrollable Content
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {


                    // 3. Theme Selection (Light, Dark, System) - Only Icons
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ThemeCardOption(
                                icon = Icons.Default.LightMode,
                                isSelected = themeMode == "LIGHT",
                                onClick = { onThemeChange("LIGHT") },
                                modifier = Modifier.weight(1f)
                            )

                            ThemeCardOption(
                                icon = Icons.Default.DarkMode,
                                isSelected = themeMode == "DARK",
                                onClick = { onThemeChange("DARK") },
                                modifier = Modifier.weight(1f)
                            )

                            ThemeCardOption(
                                icon = Icons.Default.SettingsBrightness,
                                isSelected = themeMode == "SYSTEM",
                                onClick = { onThemeChange("SYSTEM") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // 4. Section: Υπενθύμιση καταχώρησης (Entry Reminder)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = brandColor.copy(alpha = 0.12f),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (reminderEnabled) Icons.Default.NotificationsActive else Icons.Default.Bedtime,
                                                contentDescription = null,
                                                tint = brandColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = Localization.tr(lang, "Daily Reminder", "Καθημερινή Υπενθύμιση"),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    Switch(
                                        checked = reminderEnabled,
                                        onCheckedChange = { isChecked ->
                                            if (isChecked) {
                                                val needsNotificationPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                    androidx.core.content.ContextCompat.checkSelfPermission(
                                                        context,
                                                        android.Manifest.permission.POST_NOTIFICATIONS
                                                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                                                if (!notificationConsentHandled || needsNotificationPerm) {
                                                    showNotificationConsentDialog = true
                                                } else {
                                                    onToggleReminder(true)
                                                }
                                            } else {
                                                onToggleReminder(false)
                                            }
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = brandColor,
                                            uncheckedThumbColor = Color.White,
                                            uncheckedTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                                            uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier.testTag("daily_reminder_switch")
                                    )
                                }

                                AnimatedVisibility(
                                    visible = reminderEnabled,
                                    enter = FinsayMotion.ExpandEnter,
                                    exit = FinsayMotion.ShrinkExit
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Spacer(modifier = Modifier.height(14.dp))

                                        var timeInput by remember(reminderHour, reminderMinute) {
                                            mutableStateOf("%02d:%02d".format(reminderHour, reminderMinute))
                                        }
                                        val focusManager = LocalFocusManager.current
                                        val keyboardController = LocalSoftwareKeyboardController.current

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.clickable {
                                                    TimePickerDialog(
                                                        context,
                                                        { _, pickedHour, pickedMinute ->
                                                            onSetReminderTime(pickedHour, pickedMinute)
                                                            timeInput = "%02d:%02d".format(pickedHour, pickedMinute)
                                                        },
                                                        reminderHour,
                                                        reminderMinute,
                                                        true
                                                    ).show()
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Schedule,
                                                    contentDescription = null,
                                                    tint = brandColor,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = Localization.tr(lang, "Reminder Time", "Ώρα ειδοποίησης"),
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, brandColor.copy(alpha = 0.5f)),
                                                modifier = Modifier
                                                    .width(88.dp)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        focusManager.clearFocus()
                                                        keyboardController?.hide()
                                                        TimePickerDialog(
                                                            context,
                                                            { _, pickedHour, pickedMinute ->
                                                                onSetReminderTime(pickedHour, pickedMinute)
                                                                timeInput = "%02d:%02d".format(pickedHour, pickedMinute)
                                                            },
                                                            reminderHour,
                                                            reminderMinute,
                                                            true
                                                        ).show()
                                                    }
                                                    .testTag("reminder_time_picker_button")
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 6.dp)
                                                ) {
                                                    Text(
                                                        text = "%02d:%02d".format(reminderHour, reminderMinute),
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = brandColor,
                                                        textAlign = TextAlign.Center,
                                                        modifier = Modifier.testTag("reminder_time_input")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4b. Section: Smart Financial Radar Notifications (Subscriptions, Bill Shocks & 7-day Renewals)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = brandColor.copy(alpha = 0.12f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Alarm,
                                            contentDescription = null,
                                            tint = brandColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = Localization.tr(
                                            lang,
                                            "Smart Notifications",
                                            "Έξυπνες ειδοποιήσεις"
                                        ),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    IconButton(
                                        onClick = { showSmartNotificationsInfoDialog = true },
                                        modifier = Modifier
                                            .size(28.dp)
                                            .testTag("smart_notifications_info_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = Localization.tr(lang, "Info", "Πληροφορίες"),
                                            tint = brandColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Switch(
                                    checked = smartRadarEnabled,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked) {
                                            val needsNotificationPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                androidx.core.content.ContextCompat.checkSelfPermission(
                                                    context,
                                                    android.Manifest.permission.POST_NOTIFICATIONS
                                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                                            if (needsNotificationPerm) {
                                                radarNotificationPermissionLauncher.launch(
                                                    android.Manifest.permission.POST_NOTIFICATIONS
                                                )
                                            } else {
                                                onToggleSmartRadar(true)
                                            }
                                        } else {
                                            onToggleSmartRadar(false)
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = brandColor,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                                        uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier.testTag("smart_radar_notifications_switch")
                                )
                            }
                        }
                    }

                    // Section: Ανάγνωση Τραπεζικών Push (Bank Auto-Catcher)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = brandColor.copy(alpha = 0.12f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.AccountBalance,
                                            contentDescription = null,
                                            tint = brandColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = Localization.tr(lang, "Bank Push Reader", "Ανάγνωση Τραπεζικών Push"),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    IconButton(
                                        onClick = { showBankInfoDialog = true },
                                        modifier = Modifier
                                            .size(28.dp)
                                            .testTag("bank_push_info_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = Localization.tr(lang, "Info", "Πληροφορίες"),
                                            tint = brandColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Switch(
                                    checked = bankAutoCatcherEnabled && isPro,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked && !isPro) {
                                            onShowPremiumPaywall("bank_auto_catcher")
                                        } else if (isChecked) {
                                            showBankDisclosureDialog = true
                                        } else {
                                            onToggleBankAutoCatcher(false)
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = brandColor,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                                        uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier.testTag("bank_auto_catcher_switch")
                                )
                            }
                        }
                    }

                    // Section: Κλείδωμα Εφαρμογής (App Lock — Biometrics / PIN)
                    run {
                        var appLockEnabled by remember { mutableStateOf(AppLockManager.isLockEnabled(context)) }
                        var biometricEnabled by remember { mutableStateOf(AppLockManager.isBiometricEnabled(context)) }
                        val canUseBiometrics = remember(context) { AppLockManager.canUseBiometrics(context) }
                        var showPinSetupDialog by remember { mutableStateOf(false) }
                        var isChangingPin by remember { mutableStateOf(false) }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = brandColor.copy(alpha = 0.12f),
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Lock,
                                                    contentDescription = null,
                                                    tint = brandColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Text(
                                            text = Localization.tr(lang, "App Lock", "Κλείδωμα Εφαρμογής"),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )

                                        Switch(
                                            checked = appLockEnabled,
                                            onCheckedChange = { checked ->
                                                if (checked) {
                                                    isChangingPin = false
                                                    showPinSetupDialog = true
                                                } else {
                                                    AppLockManager.disableLock(context)
                                                    appLockEnabled = false
                                                }
                                            },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = brandColor,
                                                uncheckedThumbColor = Color.White,
                                                uncheckedTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                                                uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            ),
                                            modifier = Modifier.testTag("app_lock_switch")
                                        )
                                    }

                                    AnimatedVisibility(visible = appLockEnabled) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (canUseBiometrics) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Fingerprint,
                                                        contentDescription = null,
                                                        tint = brandColor,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Text(
                                                        text = Localization.tr(lang, "Unlock with Biometrics", "Ξεκλείδωμα με Βιομετρικά"),
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Switch(
                                                        checked = biometricEnabled,
                                                        onCheckedChange = { enabled ->
                                                            biometricEnabled = enabled
                                                            AppLockManager.setBiometricEnabled(context, enabled)
                                                        },
                                                        colors = SwitchDefaults.colors(
                                                            checkedThumbColor = Color.White,
                                                            checkedTrackColor = brandColor,
                                                            uncheckedThumbColor = Color.White,
                                                            uncheckedTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                                                            uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                        ),
                                                        modifier = Modifier.testTag("app_lock_biometric_switch")
                                                    )
                                                }
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, brandColor.copy(alpha = 0.35f)),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        isChangingPin = true
                                                        showPinSetupDialog = true
                                                    }
                                                    .testTag("app_lock_change_pin_btn")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Pin,
                                                        contentDescription = null,
                                                        tint = brandColor,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = Localization.tr(lang, "Change 4-digit PIN", "Αλλαγή 4-ψήφιου PIN"),
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = brandColor
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (showPinSetupDialog) {
                            AppLockPinSetupDialog(
                                appLanguage = appLanguage,
                                isChangingExisting = isChangingPin,
                                onPinConfirmed = { newPin ->
                                    if (isChangingPin) {
                                        AppLockManager.updatePin(context, newPin)
                                    } else {
                                        AppLockManager.enableWithPin(context, newPin, canUseBiometrics)
                                        appLockEnabled = true
                                        biometricEnabled = AppLockManager.isBiometricEnabled(context)
                                    }
                                    showPinSetupDialog = false
                                },
                                onDismiss = { showPinSetupDialog = false }
                            )
                        }
                    }

                    // Section: Επιλογή Γλώσσας (Language Selection - 10 Languages)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LanguageSettingsCard(
                            currentLanguageCode = appLanguage,
                            onSelectLanguage = onLanguageChange
                        )
                    }

                    // Section: Χρώμα εφαρμογής (Dynamic Primary Brand Color)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val activeSwatchColor = remember(appBrandColorArgb) {
                            if (appBrandColorArgb == DEFAULT_APP_BRAND_COLOR_ARGB) {
                                Color(CLASSIC_FINSAY_GREEN_ARGB)
                            } else {
                                Color(appBrandColorArgb)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showAppColorPickerDialog = true }
                                .testTag("settings_app_color_row")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = brandColor.copy(alpha = 0.14f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Palette,
                                            contentDescription = null,
                                            tint = brandColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Text(
                                    text = Localization.tr(lang, "App Color", "Χρώμα εφαρμογής"),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(activeSwatchColor)
                                        .border(
                                            width = 1.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                                            shape = CircleShape
                                        )
                                )

                                Spacer(modifier = Modifier.width(10.dp))

                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    // Section: Εξαγωγή & Επαναφορά Δεδομένων (Backup & Restore)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showBackupRestoreDialog = true }
                                .testTag("settings_backup_restore_row")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = brandColor.copy(alpha = 0.12f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Backup,
                                            contentDescription = null,
                                            tint = brandColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Text(
                                    text = Localization.tr(lang, "Backup & Restore", "Εξαγωγή & Επαναφορά Δεδομένων"),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    // Section: Επικοινωνία (Contact Support)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showContactDialog = true }
                                .testTag("settings_contact_row")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = brandColor.copy(alpha = 0.12f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.MailOutline,
                                            contentDescription = null,
                                            tint = brandColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Text(
                                    text = Localization.tr(lang, "Contact", "Επικοινωνία"),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    // Section: Διαχείριση Δεδομένων (Clear Household Data Row)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showResetConfirmDialog = true }
                                .testTag("clear_household_data_row")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteSweep,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Text(
                                    text = Localization.clearAllData(lang),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
    }

    if (showBackupRestoreDialog) {
        BackupRestoreDialog(
            lang = lang,
            onExportBackup = {
                exportBackupLauncher.launch(com.example.util.LocalBackupManager.defaultBackupFileName())
            },
            onRestoreBackup = {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onDismiss = { showBackupRestoreDialog = false }
        )
    }

    pendingRestorePayload?.let { payload ->
        BackupRestoreConfirmDialog(
            lang = lang,
            payload = payload,
            onConfirm = {
                pendingRestorePayload = null
                onConfirmRestoreBackup(payload)
            },
            onDismiss = { pendingRestorePayload = null }
        )
    }

    if (showContactDialog) {
        ContactSupportDialog(
            lang = lang,
            onDismiss = { showContactDialog = false }
        )
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = Localization.tr(lang, "Clear Household Data?", "Εκκαθάριση Δεδομένων Εξοδολογίου;"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                val householdTitle = household?.name?.ifBlank { null }?.let { Localization.translateHouseholdName(it, lang) }
                    ?: Localization.tr(lang, "active household", "τρέχον εξοδολόγιο")
                Text(
                    text = if (currentUser == null) {
                        Localization.clearAllExpensesConfirmMsg(lang)
                    } else {
                        Localization.trFormat(
                            lang,
                            "All expenses, incomes, members, categories, goals, and reminders of \"%1\$s\" will be cleared. A backup remains safely stored in Firebase so the owner can restore it if needed.",
                            "Θα εκκαθαριστούν όλα τα έξοδα, έσοδα, μέλη, κατηγορίες, στόχοι και υπενθυμίσεις από το «%1\$s». Τα δεδομένα διατηρούνται με ασφάλεια στο Firebase για επαναφορά από τον ιδιοκτήτη αν χρειαστεί.",
                            householdTitle
                        )
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirmDialog = false
                        onDismiss()
                        onClearAllDataAndSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("confirm_clear_household_data_btn")
                ) {
                    Text(
                        text = Localization.tr(lang, "Clear Data", "Εκκαθάριση"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text(Localization.cancel(lang), fontSize = 12.5.sp)
                }
            }
        )
    }

    if (showAppColorPickerDialog) {
        AppColorPickerDialog(
            currentColorArgb = appBrandColorArgb,
            appLanguage = appLanguage,
            onApplyColor = { newArgb ->
                onAppBrandColorChange(newArgb)
                showAppColorPickerDialog = false
            },
            onResetDefault = {
                onAppBrandColorChange(DEFAULT_APP_BRAND_COLOR_ARGB)
                showAppColorPickerDialog = false
            },
            onDismiss = { showAppColorPickerDialog = false }
        )
    }

    if (showNotificationConsentDialog) {
        NotificationConsentDialog(
            appLanguage = appLanguage,
            onAccept = {
                onAcceptNotificationConsent()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val hasPerm = androidx.core.content.ContextCompat.checkSelfPermission(
                        context,
                        android.Manifest.permission.POST_NOTIFICATIONS
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (!hasPerm) {
                        notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                onToggleReminder(true)
                showNotificationConsentDialog = false
            },
            onDismiss = {
                onToggleReminder(false)
                showNotificationConsentDialog = false
            }
        )
    }

    if (showSmartNotificationsInfoDialog) {
        AlertDialog(
            onDismissRequest = { showSmartNotificationsInfoDialog = false },
            shape = RoundedCornerShape(22.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Alarm,
                        contentDescription = null,
                        tint = Emerald700,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Localization.tr(lang, "Smart Notifications", "Έξυπνες ειδοποιήσεις"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
            },
            text = {
                Text(
                    text = Localization.tr(
                        lang,
                        "Receive helpful, automatic alerts based on your recorded history:\n\n• Bill increases: notifies you when a category or recurring bill rises by 25% or more compared to your 3-6 month average\n• Hidden subscriptions: spots repeated monthly charges that haven't been added as recurring bills yet\n• Upcoming bills: reminds you about recurring bills due within the next 7 days\n\nAll analysis runs 100% locally on your device, with at most 1 quiet notification per day.",
                        "Λάβετε χρήσιμες, αυτόματες ειδοποιήσεις με βάση το ιστορικό σας:\n\n• Αυξήσεις λογαριασμών: σας ενημερώνει όταν μια κατηγορία ή λογαριασμός αυξηθεί κατά 25% ή περισσότερο σε σχέση με τον μέσο όρο 3-6 μηνών\n• Κρυφές συνδρομές: εντοπίζει επαναλαμβανόμενες μηνιαίες χρεώσεις που δεν έχουν προστεθεί ακόμα στα πάγια\n• Επερχόμενα πάγια: σας υπενθυμίζει λογαριασμούς που λήγουν μέσα στις επόμενες 7 ημέρες\n\nΌλη η ανάλυση γίνεται 100% τοπικά στη συσκευή σας, με το πολύ 1 διακριτική ειδοποίηση την ημέρα."
                    ),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { showSmartNotificationsInfoDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(Localization.close(lang), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showBankInfoDialog) {
        AlertDialog(
            onDismissRequest = { showBankInfoDialog = false },
            shape = RoundedCornerShape(22.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AccountBalance,
                        contentDescription = null,
                        tint = Emerald700,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Localization.tr(lang, "Bank Push Reader", "Ανάγνωση Τραπεζικών Push"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
            },
            text = {
                Text(
                    text = Localization.tr(
                        lang,
                        "This feature automatically detects payment and deposit push notifications STRICTLY from recognized banking apps and digital wallets worldwide:\n\n• Digital Wallets: Google Pay / Google Wallet, Samsung Wallet, PayPal, Revolut, Wise, N26, Monzo, bunq, Curve, Venmo, Cash App, Nubank & more\n• Global & Local Banks: Major banks across Europe, UK, Americas & APAC (e.g. ING, Santander, BBVA, BNP Paribas, Deutsche Bank, Sparkasse, UniCredit, Intesa Sanpaolo, Barclays, HSBC, Chase, Bank of America, PKO, BCR, Millennium, Eurobank, Alpha Bank, NBG, Piraeus & more)\n\nIt NEVER triggers from emails, SMS, chats, or OTP codes. All processing is 100% private and on-device.",
                        "Η λειτουργία αυτή αναγνωρίζει αυτόματα ειδοποιήσεις πληρωμών και καταθέσεων (Push Notifications) ΑΥΣΤΗΡΑ και μόνο από αναγνωρισμένες τραπεζικές εφαρμογές και ψηφιακά πορτοφόλια παγκοσμίως:\n\n• Ψηφιακά Πορτοφόλια: Google Pay / Google Wallet, Samsung Wallet, PayPal, Revolut, Wise, N26, Monzo, bunq, Curve, Venmo, Cash App, Nubank κ.ά.\n• Διεθνείς & Τοπικές Τράπεζες: Κύριες τράπεζες σε Ευρώπη, ΗΒ, Αμερική & Ασία (π.χ. ING, Santander, BBVA, BNP Paribas, Deutsche Bank, Sparkasse, UniCredit, Intesa Sanpaolo, Barclays, HSBC, Chase, Bank of America, PKO, BCR, Millennium, Eurobank, Alpha Bank, Εθνική, Πειραιώς κ.ά.)\n\nΔεν ενεργοποιείται ΠΟΤΕ από emails, SMS, συνομιλίες ή κωδικούς OTP. Η επεξεργασία γίνεται 100% τοπικά στη συσκευή σας για απόλυτη ασφάλεια."
                    ),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { showBankInfoDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(Localization.close(lang), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showBankDisclosureDialog) {
        AlertDialog(
            onDismissRequest = { showBankDisclosureDialog = false },
            shape = RoundedCornerShape(22.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AccountBalance,
                        contentDescription = null,
                        tint = Emerald700,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Localization.tr(
                            lang,
                            "Notification Access Disclosure",
                            "Γνωστοποίηση Πρόσβασης Ειδοποιήσεων"
                        ),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp
                    )
                }
            },
            text = {
                Text(
                    text = Localization.tr(
                        lang,
                        "To automatically suggest expense and income entries from your card, bank, and wallet transactions, Finsay requests Android Notification Access (NotificationListenerService).\n\n" +
                            "• What is read: Strictly incoming transaction push notifications from recognized banking apps and digital wallets worldwide (such as Google Wallet, Samsung Wallet, Revolut, Wise, N26, PayPal, and major international/local banks) to extract only the transaction amount and merchant/sender name.\n" +
                            "• What is NEVER read: Personal messages, chats, SMS, OTP/2FA codes, emails, or notifications from any other app are immediately ignored.\n" +
                            "• Privacy: 100% of notification parsing runs locally on your device. Notification text is never uploaded, logged, or shared with third parties or advertisers.\n\n" +
                            "By tapping \"Accept & Continue\", you agree to enable this feature and proceed to Android Notification Access settings.",
                        "Για να σας προτείνει αυτόματα καταχωρήσεις εξόδων και εσόδων από τις συναλλαγές καρτών, τραπεζών και ψηφιακών πορτοφολιών, το Finsay ζητά άδεια Πρόσβασης Ειδοποιήσεων Android (NotificationListenerService).\n\n" +
                            "• Τι διαβάζεται: Αποκλειστικά και μόνο εισερχόμενες ειδοποιήσεις συναλλαγών από αναγνωρισμένες τραπεζικές εφαρμογές και ψηφιακά πορτοφόλια παγκοσμίως (όπως Google Wallet, Samsung Wallet, Revolut, Wise, N26, PayPal και κύριες διεθνείς/τοπικές τράπεζες) για εξαγωγή μόνο του ποσού και του εμπόρου/αποστολέα.\n" +
                            "• Τι ΔΕΝ διαβάζεται ποτέ: Προσωπικά μηνύματα, συνομιλίες, SMS, κωδικοί OTP/2FA, emails ή ειδοποιήσεις από άλλες εφαρμογές αγνοούνται άμεσα.\n" +
                            "• Ιδιωτικότητα: Η επεξεργασία γίνεται 100% τοπικά στη συσκευή σας. Το κείμενο των ειδοποιήσεων δεν αποστέλλεται και δεν κοινοποιείται ποτέ σε τρίτους ή διαφημιστές.\n\n" +
                            "Πατώντας «Αποδοχή & Συνέχεια», συναινείτε στην ενεργοποίηση και θα μεταφερθείτε στις ρυθμίσεις Πρόσβασης Ειδοποιήσεων του Android."
                    ),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBankDisclosureDialog = false
                        onToggleBankAutoCatcher(true)
                        openBankNotificationAccessSettings()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("bank_disclosure_accept_btn")
                ) {
                    Text(
                        text = Localization.tr(lang, "Accept & Continue", "Αποδοχή & Συνέχεια"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBankDisclosureDialog = false },
                    modifier = Modifier.testTag("bank_disclosure_cancel_btn")
                ) {
                    Text(
                        text = Localization.cancel(lang),
                        fontSize = 12.5.sp
                    )
                }
            }
        )
    }
}

@Composable
private fun LanguageOptionCard(
    title: String,
    flag: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) Emerald700.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        animationSpec = tween(200),
        label = "langBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) Emerald700 else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
        animationSpec = tween(200),
        label = "langBorder"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) Emerald700 else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(200),
        label = "langText"
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = borderColor
        ),
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = flag, fontSize = 20.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = textColor
                )
            }
            if (isSelected) {
                Surface(
                    shape = CircleShape,
                    color = Emerald700,
                    modifier = Modifier.size(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeCardOption(
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val brandColor = MaterialTheme.finsayColors.brand
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) brandColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        animationSpec = tween(200),
        label = "themeBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) brandColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
        animationSpec = tween(200),
        label = "themeBorder"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isSelected) brandColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "themeTint"
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = borderColor
        ),
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = iconTint
            )
        }
    }
}

@Composable
private fun ContactSupportDialog(
    lang: Localization.Language,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Emerald700.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MailOutline,
                            contentDescription = null,
                            tint = Emerald700,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = Localization.tr(lang, "Contact", "Επικοινωνία"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = Localization.tr(
                        lang,
                        "For any issues you encounter, suggestions, or ideas for improvements, please send us an email at:",
                        "Για οποιοδήποτε θέμα αντιμετωπίζετε, προτάσεις ή ιδέες για βελτιώσεις, στείλτε μας email στο:"
                    ),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Emerald700.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Emerald700.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MailOutline,
                            contentDescription = null,
                            tint = Emerald700,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "support@finsayapp.com",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Emerald700
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Emerald700, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("contact_close_button")
            ) {
                Text(
                    text = Localization.close(lang),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Composable
private fun BackupRestoreDialog(
    lang: Localization.Language,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.testTag("backup_restore_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Emerald700.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Backup,
                            contentDescription = null,
                            tint = Emerald700,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = Localization.tr(lang, "Backup & Restore", "Εξαγωγή & Επαναφορά Δεδομένων"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.5.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = Localization.tr(
                        lang,
                        "Export a complete backup file of your expenses, incomes, categories, members, recurring bills, and savings goals, or restore from a previous backup.",
                        "Εξάγετε ένα πλήρες αντίγραφο ασφαλείας (έξοδα, έσοδα, κατηγορίες, μέλη, πάγια και στόχοι) ή επαναφέρετε δεδομένα από προηγούμενο αρχείο."
                    ),
                    fontSize = 13.sp,
                    lineHeight = 18.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Emerald700.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Emerald700.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onExportBackup() }
                        .testTag("backup_export_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Emerald700,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Localization.tr(lang, "Export Backup", "Εξαγωγή Αντιγράφου Ασφαλείας"),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = Localization.tr(lang, "Save all data to a backup file", "Αποθήκευση όλων των δεδομένων σε αρχείο"),
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = Emerald700,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onRestoreBackup() }
                        .testTag("backup_restore_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Emerald700.copy(alpha = 0.14f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Restore,
                                    contentDescription = null,
                                    tint = Emerald700,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Localization.tr(lang, "Restore from Backup", "Επαναφορά από Αντίγραφο"),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = Localization.tr(lang, "Import data from a backup file", "Εισαγωγή δεδομένων από αρχείο αντιγράφου"),
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("backup_dialog_close_button")
            ) {
                Text(
                    text = Localization.close(lang),
                    fontWeight = FontWeight.SemiBold,
                    color = Emerald700
                )
            }
        }
    )
}

@Composable
private fun BackupRestoreConfirmDialog(
    lang: Localization.Language,
    payload: com.example.util.LocalBackupManager.FinsayBackupPayload,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.testTag("backup_restore_confirm_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Restore,
                    contentDescription = null,
                    tint = Emerald700,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = Localization.tr(lang, "Confirm Restore", "Επιβεβαίωση Επαναφοράς"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = Localization.tr(
                        lang,
                        "This will replace your current household data with the backup contents:",
                        "Τα τρέχοντα δεδομένα του εξοδολογίου θα αντικατασταθούν με τα περιεχόμενα του αντιγράφου:"
                    ),
                    fontSize = 13.sp,
                    lineHeight = 18.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Emerald700.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Emerald700.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (payload.householdName.isNotBlank()) {
                            Text(
                                text = payload.householdName,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = Localization.trFormat(
                                lang,
                                "%1\$d expenses · %2\$d incomes · %3\$d categories",
                                "%1\$d έξοδα · %2\$d έσοδα · %3\$d κατηγορίες",
                                payload.expenses.size,
                                payload.incomes.size,
                                payload.categories.size
                            ),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Emerald700
                        )
                        Text(
                            text = Localization.trFormat(
                                lang,
                                "%1\$d members · %2\$d recurring · %3\$d goals",
                                "%1\$d μέλη · %2\$d πάγια · %3\$d στόχοι",
                                payload.members.size,
                                payload.recurringExpenses.size,
                                payload.savingsGoals.size
                            ),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Emerald700
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Emerald700, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("backup_restore_confirm_button")
            ) {
                Text(
                    text = Localization.tr(lang, "Restore", "Επαναφορά"),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("backup_restore_cancel_button")
            ) {
                Text(Localization.cancel(lang))
            }
        }
    )
}
