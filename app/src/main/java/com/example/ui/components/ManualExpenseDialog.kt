package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.getPayerShares
import com.example.data.entity.isSettlement
import com.example.data.entity.resolveReconciledBeneficiaries
import com.example.data.entity.resolveReconciledPayers
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import com.example.util.RecurringScheduleHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualExpenseDialog(
    expenseToEdit: Expense?,
    categories: List<ExpenseCategory>,
    members: List<FamilyMember>,
    appLanguage: String = "EL",
    defaultPayerMember: FamilyMember? = null,
    defaultPayerMembers: List<FamilyMember> = listOfNotNull(defaultPayerMember),
    isPro: Boolean = false,
    monthlyReceiptScanUsage: Int = 0,
    onReceiptScanConsumed: () -> Unit = {},
    onShowPremiumPaywall: (String) -> Unit = {},
    onSuggestCategory: ((merchantOrText: String, merchantAfm: String) -> ExpenseCategory?)? = null,
    onLearnCategory: ((merchantOrText: String, categoryId: Long, categoryName: String, merchantAfm: String) -> Unit)? = null,
    receiptBatchProgress: com.example.ui.viewmodel.OikoNomosViewModel.ReceiptBatchProgress? = null,
    onSkipBatchReceipt: (() -> Unit)? = null,
    onCancelRemainingBatchReceipts: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (
        id: Long,
        title: String,
        amount: Double,
        categoryId: Long,
        categoryName: String,
        timestamp: Long,
        splitType: String,
        memberIds: List<Long>,
        memberNamesDisplay: String,
        note: String,
        payerMemberId: Long,
        payerMemberName: String,
        payerMemberIdsCsv: String,
        payerAmountsCsv: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    isReminderMode: Boolean = false,
    isEditingExistingReminder: Boolean = false,
    initialReminderDayOfMonth: Int = 1,
    initialReminderHour: Int = 9,
    initialReminderMinute: Int = 0,
    initialReminderFrequency: String = RecurringScheduleHelper.FREQ_MONTHLY,
    initialReminderAnchorMonth: Int = 0,
    onSaveReminder: ((
        id: Long,
        title: String,
        amount: Double,
        categoryId: Long,
        categoryName: String,
        dayOfMonth: Int,
        reminderHour: Int,
        reminderMinute: Int,
        splitType: String,
        memberIds: List<Long>,
        memberNamesDisplay: String,
        note: String,
        payerMemberId: Long,
        payerMemberName: String,
        payerMemberIdsCsv: String,
        payerAmountsCsv: String,
        frequency: String,
        anchorMonth: Int
    ) -> Unit)? = null
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val currencySymbol = LocalCurrencySymbol.current
    val colors = MaterialTheme.finsayColors

    val fallbackDefaultPayers = remember(members, defaultPayerMembers, defaultPayerMember) {
        val validConfigured = defaultPayerMembers
            .filter { dp -> members.any { it.id == dp.id } }
            .distinctBy { it.id }
        if (validConfigured.isNotEmpty()) {
            validConfigured
        } else {
            val single = defaultPayerMember?.takeIf { dp -> members.any { it.id == dp.id } }
                ?: members.firstOrNull { Localization.canonicalRoleKey(it.role) == "PARENT" }
                ?: members.firstOrNull()
            listOfNotNull(single)
        }
    }
    val fallbackDefaultPayer = fallbackDefaultPayers.firstOrNull()

    val selectedPayerIds = remember(expenseToEdit, members, fallbackDefaultPayers) {
        val list = mutableStateListOf<Long>()
        if (expenseToEdit != null) {
            val reconciled = expenseToEdit.resolveReconciledPayers(members)
            if (reconciled.isNotEmpty()) {
                list.addAll(reconciled.map { it.id })
            } else if (fallbackDefaultPayers.isNotEmpty()) {
                list.addAll(fallbackDefaultPayers.map { it.id })
            }
        } else if (fallbackDefaultPayers.isNotEmpty()) {
            list.addAll(fallbackDefaultPayers.map { it.id })
        }
        list
    }

    var isCustomPayerSplit by remember(expenseToEdit) {
        val hasCustom = if (expenseToEdit != null && expenseToEdit.payerAmountsCsv.isNotBlank()) {
            val amounts = expenseToEdit.payerAmountsCsv.split(",")
                .mapNotNull { it.split(":").getOrNull(1)?.trim()?.toDoubleOrNull() }
            if (amounts.size >= 2) {
                val first = amounts[0]
                amounts.any { kotlin.math.abs(it - first) > 0.01 }
            } else false
        } else false
        mutableStateOf(hasCustom)
    }

    val customPayerAmounts = remember(expenseToEdit, members) {
        val map = mutableStateMapOf<Long, String>()
        if (expenseToEdit != null && expenseToEdit.payerAmountsCsv.isNotBlank()) {
            val shares = expenseToEdit.getPayerShares(members)
            if (shares.isNotEmpty()) {
                shares.forEach { share ->
                    if (share.memberId > 0L) {
                        map[share.memberId] = String.format(Locale.US, "%.2f", share.amount)
                    }
                }
            } else {
                expenseToEdit.payerAmountsCsv.split(",").forEach { entry ->
                    val parts = entry.split(":")
                    if (parts.size == 2) {
                        val id = parts[0].trim().toLongOrNull()
                        val amt = parts[1].trim().toDoubleOrNull()
                        if (id != null && amt != null) {
                            map[id] = String.format(Locale.US, "%.2f", amt)
                        }
                    }
                }
            }
        }
        map
    }

    var title by remember(expenseToEdit) { mutableStateOf(expenseToEdit?.title ?: "") }
    var amountText by remember(expenseToEdit) {
        mutableStateOf(
            if (expenseToEdit != null && expenseToEdit.amount > 0.0) {
                String.format(Locale.US, "%.2f", expenseToEdit.amount)
            } else {
                ""
            }
        )
    }
    var selectedCategoryId by remember(expenseToEdit, categories) {
        val initialId = if (expenseToEdit != null) {
            if (expenseToEdit.categoryId == 0L || expenseToEdit.categoryName.isBlank()) 0L
            else if (categories.any { it.id == expenseToEdit.categoryId }) expenseToEdit.categoryId
            else 0L
        } else {
            categories.firstOrNull()?.id ?: 0L
        }
        mutableStateOf(initialId)
    }
    var userManuallyChangedCategory by remember(expenseToEdit) { mutableStateOf(expenseToEdit != null && expenseToEdit.id != 0L) }
    var autoSuggestedCategoryId by remember(expenseToEdit) { mutableStateOf<Long?>(null) }
    var scannedMerchantAfm by remember(expenseToEdit) { mutableStateOf("") }

    LaunchedEffect(title, userManuallyChangedCategory) {
        if ((expenseToEdit == null || expenseToEdit.id == 0L) && !userManuallyChangedCategory && title.trim().length >= 2) {
            val suggested = onSuggestCategory?.invoke(title.trim(), scannedMerchantAfm)
            if (suggested != null) {
                selectedCategoryId = suggested.id
                autoSuggestedCategoryId = suggested.id
            }
        }
    }

    var selectedTimestamp by remember(expenseToEdit) {
        mutableLongStateOf(expenseToEdit?.timestamp ?: System.currentTimeMillis())
    }
    var showDatePicker by remember { mutableStateOf(false) }

    var reminderFrequency by remember(expenseToEdit, initialReminderFrequency) {
        mutableStateOf(RecurringScheduleHelper.normalizeFrequency(initialReminderFrequency))
    }
    var reminderDayOfMonth by remember(expenseToEdit, initialReminderDayOfMonth) {
        mutableIntStateOf(initialReminderDayOfMonth.coerceIn(1, 31))
    }
    var reminderAnchorMonth by remember(expenseToEdit, initialReminderAnchorMonth, initialReminderFrequency) {
        mutableIntStateOf(
            RecurringScheduleHelper.sanitizeAnchorMonth(initialReminderFrequency, initialReminderAnchorMonth)
        )
    }
    var reminderHour by remember(expenseToEdit, initialReminderHour) {
        mutableIntStateOf(initialReminderHour.coerceIn(0, 23))
    }
    var reminderMinute by remember(expenseToEdit, initialReminderMinute) {
        mutableIntStateOf(initialReminderMinute.coerceIn(0, 59))
    }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showCameraChooserDialog by remember { mutableStateOf(false) }
    var isScanningReceipt by remember { mutableStateOf(false) }

    fun processReceiptBitmap(bitmap: Bitmap) {
        if (!com.example.util.FreePlanLimitsHelper.canPerformReceiptScan(isPro, monthlyReceiptScanUsage)) {
            onShowPremiumPaywall("ocr_receipt")
            return
        }
        if (!isPro) {
            onReceiptScanConsumed()
        }
        isScanningReceipt = true
        coroutineScope.launch {
            try {
                val outcome = ManualExpenseReceiptScanHelper.scanReceiptBitmap(
                    bitmap = bitmap,
                    categories = categories,
                    lang = lang,
                    onSuggestCategory = onSuggestCategory,
                    context = context
                )
                if (outcome.merchantAfm.isNotBlank()) scannedMerchantAfm = outcome.merchantAfm
                if (outcome.title.isNotBlank()) title = outcome.title
                if (outcome.amountText.isNotBlank()) amountText = outcome.amountText
                if (outcome.timestamp > 0) selectedTimestamp = outcome.timestamp
                if (outcome.matchedCategoryId != null) {
                    selectedCategoryId = outcome.matchedCategoryId
                    autoSuggestedCategoryId = outcome.matchedCategoryId
                }
                Toast.makeText(context, outcome.toastMessage, Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ManualExpenseDialog", "Receipt OCR failed: ${e.javaClass.simpleName}")
                Toast.makeText(
                    context,
                    Localization.tr(lang, "Receipt scan failed", "Σφάλμα ανάγνωσης απόδειξης"),
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                isScanningReceipt = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp: Bitmap? ->
        if (bmp != null) processReceiptBitmap(bmp)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) cameraLauncher.launch(null)
        else Toast.makeText(context, Localization.tr(lang, "Camera permission is required", "Απαιτείται άδεια κάμερας"), Toast.LENGTH_SHORT).show()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    ManualExpenseReceiptScanHelper.decodeBitmap(context, uri)
                }
                if (bmp != null) {
                    processReceiptBitmap(bmp)
                } else {
                    Log.w("ManualExpenseDialog", "Failed to decode picked image")
                    Toast.makeText(
                        context,
                        Localization.tr(lang, "Receipt scan failed", "Σφάλμα ανάγνωσης απόδειξης"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun isCollectiveMemberDisplay(display: String): Boolean {
        val d = display.trim()
        if (d.isEmpty()) return false
        return Localization.Language.entries.any { l ->
            d.equals(Localization.allMembersWord(l), ignoreCase = true) ||
                d.equals(Localization.tr(l, "All members", "Όλα τα μέλη"), ignoreCase = true) ||
                d.equals(Localization.tr(l, "Family Shared", "Κοινό Οικογένειας"), ignoreCase = true) ||
                d.equals(Localization.tr(l, "Family", "Οικογένεια"), ignoreCase = true)
        }
    }

    var isAllFamily by remember(expenseToEdit) {
        val isCollectiveDisplay = expenseToEdit != null && isCollectiveMemberDisplay(expenseToEdit.memberNamesDisplay)
        val hasSpecific = expenseToEdit != null && expenseToEdit.splitType != "ALL_FAMILY" && (
            expenseToEdit.splitType == "SPECIFIC_MEMBERS" ||
                expenseToEdit.memberIdsCsv.isNotBlank() ||
                (expenseToEdit.memberNamesDisplay.isNotBlank() && !isCollectiveDisplay)
            )
        val isEmptyMember = expenseToEdit != null && expenseToEdit.memberIdsCsv.isBlank() && expenseToEdit.memberNamesDisplay.isBlank()
        mutableStateOf(if (expenseToEdit != null) (!hasSpecific && !isEmptyMember) else true)
    }

    val selectedMemberIds = remember(expenseToEdit, members) {
        val list = mutableStateListOf<Long>()
        if (expenseToEdit != null) {
            val isCollectiveDisplay = isCollectiveMemberDisplay(expenseToEdit.memberNamesDisplay)
            if (!isCollectiveDisplay && expenseToEdit.splitType != "ALL_FAMILY" && expenseToEdit.splitType != "ALL") {
                val reconciled = expenseToEdit.resolveReconciledBeneficiaries(members)
                if (reconciled.isNotEmpty()) {
                    list.addAll(reconciled.map { it.id })
                }
            } else {
                list.addAll(members.map { it.id })
            }
        } else {
            list.addAll(members.map { it.id })
        }
        list
    }

    var note by remember(expenseToEdit) { mutableStateOf(expenseToEdit?.note ?: "") }
    var errorText by remember(expenseToEdit) { mutableStateOf<String?>(null) }
    var titleError by remember(expenseToEdit) { mutableStateOf<String?>(null) }
    var amountError by remember(expenseToEdit) { mutableStateOf<String?>(null) }
    var categoryError by remember(expenseToEdit) { mutableStateOf<String?>(null) }
    var payerError by remember(expenseToEdit) { mutableStateOf<String?>(null) }
    var beneficiaryError by remember(expenseToEdit) { mutableStateOf<String?>(null) }

    val currentAmount = amountText.toDoubleOrNull() ?: 0.0
    val activeMemberCount = if (isAllFamily) members.size else selectedMemberIds.size.coerceAtLeast(1)
    val splitPerPerson = currentAmount / activeMemberCount

    val displayDateFormat = remember(lang) { SimpleDateFormat("EEEE, d MMMM yyyy", Localization.getDateLocale(lang)) }
    val todayDateString = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    val isSelectedDateToday = remember(selectedTimestamp) {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(selectedTimestamp)) == todayDateString
    }

    if (showDatePicker) {
        ManualExpenseDatePickerDialog(
            initialTimestamp = selectedTimestamp,
            lang = lang,
            onDismiss = { showDatePicker = false },
            onDateSelected = { selectedTimestamp = it }
        )
    }

    if (showCameraChooserDialog) {
        ReceiptSourceChooserDialog(
            lang = lang,
            onDismiss = { showCameraChooserDialog = false },
            onChooseCamera = {
                showCameraChooserDialog = false
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    cameraLauncher.launch(null)
                } else {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onChooseGallery = {
                showCameraChooserDialog = false
                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        )
    }

    val dialogTitle = when {
        isReminderMode && isEditingExistingReminder ->
            Localization.tr(lang, "Edit Bill Reminder", "Επεξεργασία Υπενθύμισης")
        isReminderMode ->
            Localization.tr(lang, "New Bill Reminder", "Νέα Υπενθύμιση Εξόδου")
        expenseToEdit == null -> Localization.recordExpenseTitle(lang)
        else -> Localization.editExpenseTitle(lang)
    }

    FinsayBottomSheet(
        onDismissRequest = onDismiss,
        title = dialogTitle,
        closeContentDescription = Localization.close(lang),
        preventAccidentalSwipeDismiss = true,
        headerTrailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (com.example.util.FreePlanLimitsHelper.canPerformReceiptScan(isPro, monthlyReceiptScanUsage)) {
                            showCameraChooserDialog = true
                        } else {
                            onShowPremiumPaywall("ocr_receipt")
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("receipt_scan_header_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.brandSoft,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isScanningReceipt) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.brand
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = Localization.tr(lang, "Scan Receipt", "Σάρωση Απόδειξης"),
                                    tint = colors.brand,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.elevatedSurface,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = Localization.close(lang),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.90f)
                .padding(horizontal = 20.dp)
                .testTag("manual_expense_dialog")
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .gentleVerticalScroll(
                        state = rememberScrollState(),
                        blockParentPullToDismiss = true
                    )
            ) {
                if (receiptBatchProgress != null) {
                    Surface(
                        color = colors.subtleSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("batch_receipt_progress_banner")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FinsayBadgePill(
                                    text = Localization.trFormat(
                                        lang,
                                        "Receipt %1\$d of %2\$d",
                                        "Απόδειξη %1\$d από %2\$d",
                                        receiptBatchProgress.currentNumber,
                                        receiptBatchProgress.totalCount
                                    ),
                                    tone = FinsayBadgeTone.BRAND
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (onSkipBatchReceipt != null) {
                                        androidx.compose.material3.TextButton(
                                            onClick = onSkipBatchReceipt,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("batch_receipt_skip_button")
                                        ) {
                                            Text(
                                                text = Localization.tr(lang, "Skip", "Παράλειψη"),
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.brand
                                            )
                                        }
                                    }
                                    if (onCancelRemainingBatchReceipts != null) {
                                        androidx.compose.material3.TextButton(
                                            onClick = onCancelRemainingBatchReceipts,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("batch_receipt_cancel_all_button")
                                        ) {
                                            Text(
                                                text = Localization.tr(lang, "Cancel remaining", "Ακύρωση υπόλοιπων"),
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.expense
                                            )
                                        }
                                    }
                                }
                            }
                            if (receiptBatchProgress.isUnreadableAmount) {
                                val baseUnreadable = Localization.tr(
                                    lang,
                                    "Amount not recognized — please enter manually.",
                                    "Δεν αναγνωρίστηκε ποσό — συμπληρώστε το χειροκίνητα."
                                )
                                val noticeText = if (
                                    com.example.BuildConfig.DEBUG &&
                                    receiptBatchProgress.debugDiagnosticCode.isNotBlank()
                                ) {
                                    "$baseUnreadable ${receiptBatchProgress.debugDiagnosticCode}"
                                } else {
                                    baseUnreadable
                                }
                                Text(
                                    text = noticeText,
                                    fontSize = 12.sp,
                                    color = colors.expense,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (isReminderMode) {
                    ManualExpenseReminderScheduleSection(
                        lang = lang,
                        frequency = reminderFrequency,
                        onFrequencyChange = { reminderFrequency = it },
                        dayOfMonth = reminderDayOfMonth,
                        onDayOfMonthChange = { reminderDayOfMonth = it },
                        anchorMonth = reminderAnchorMonth,
                        onAnchorMonthChange = { reminderAnchorMonth = it },
                        reminderHour = reminderHour,
                        reminderMinute = reminderMinute,
                        onTimeChange = { h, m ->
                            reminderHour = h
                            reminderMinute = m
                        }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { rawInput ->
                        title = if (title.isEmpty() && rawInput.isNotEmpty() && rawInput[0].isLowerCase()) {
                            rawInput.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) }
                        } else {
                            rawInput
                        }
                        titleError = null
                        errorText = null
                    },
                    label = { Text(Localization.expenseDescLabel(lang)) },
                    placeholder = { Text(Localization.expenseDescPlaceholder(lang)) },
                    isError = titleError != null,
                    supportingText = titleError?.let { msg ->
                        { Text(text = msg, color = colors.expense, fontSize = 12.sp) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_title_input"),
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.brand,
                        unfocusedBorderColor = colors.hairlineBorder
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.replace(',', '.')
                        amountError = null
                        errorText = null
                    },
                    label = { Text(Localization.expenseAmountLabel(lang)) },
                    leadingIcon = {
                        Text(
                            text = currencySymbol,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.brand
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                    ),
                    isError = amountError != null,
                    supportingText = amountError?.let { msg ->
                        { Text(text = msg, color = colors.expense, fontSize = 12.sp) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_amount_input"),
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.brand,
                        unfocusedBorderColor = colors.hairlineBorder
                    )
                )

                if (!isReminderMode) {
                    Spacer(modifier = Modifier.height(14.dp))
                    ManualExpenseDateCard(
                        lang = lang,
                        isSelectedDateToday = isSelectedDateToday,
                        formattedDate = displayDateFormat.format(Date(selectedTimestamp)).replaceFirstChar { it.uppercase() },
                        onClick = { showDatePicker = true }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                ManualExpenseCategorySection(
                    lang = lang,
                    categories = categories,
                    selectedCategoryId = selectedCategoryId,
                    autoSuggestedCategoryId = autoSuggestedCategoryId,
                    onSelectCategory = { nextId ->
                        userManuallyChangedCategory = true
                        autoSuggestedCategoryId = null
                        selectedCategoryId = nextId
                        categoryError = null
                        errorText = null
                    },
                    categoryError = categoryError
                )

                Spacer(modifier = Modifier.height(16.dp))

                ManualExpensePayerAndSplitSection(
                    lang = lang,
                    members = members,
                    selectedPayerIds = selectedPayerIds,
                    isCustomPayerSplit = isCustomPayerSplit,
                    onCustomPayerSplitChange = { isCustomPayerSplit = it },
                    customPayerAmounts = customPayerAmounts,
                    currentAmount = currentAmount,
                    isAllFamily = isAllFamily,
                    onIsAllFamilyChange = { isAllFamily = it },
                    selectedMemberIds = selectedMemberIds,
                    splitPerPerson = splitPerPerson,
                    payerError = payerError,
                    beneficiaryError = beneficiaryError,
                    onPayerSelectionChanged = {
                        payerError = null
                        errorText = null
                    },
                    onBeneficiarySelectionChanged = {
                        beneficiaryError = null
                        errorText = null
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(Localization.noteLabel(lang)) },
                    placeholder = { Text(Localization.notePlaceholder(lang)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.brand,
                        unfocusedBorderColor = colors.hairlineBorder
                    )
                )

                if (errorText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorText ?: "",
                        color = colors.expense,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            FinsayInsetDivider(modifier = Modifier.padding(bottom = 12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(Localization.cancel(lang), color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = {
                        val parsedAmount = amountText.toDoubleOrNull()
                        val chosenCat = categories.find { it.id == selectedCategoryId }
                        val hasValidPayer = selectedPayerIds.any { pid -> members.any { it.id == pid } }
                        val hasValidBeneficiary = if (isAllFamily) {
                            members.isNotEmpty()
                        } else {
                            selectedMemberIds.any { mid -> members.any { it.id == mid } }
                        }

                        val nextTitleError = if (title.isBlank()) Localization.fillDescriptionError(lang) else null
                        val nextAmountError = if (parsedAmount == null || parsedAmount <= 0) Localization.fillAmountError(lang) else null
                        val nextCategoryError = if (chosenCat == null) {
                            Localization.tr(lang, "Please select a category", "Επιλέξτε κατηγορία εξόδου")
                        } else null
                        val nextPayerError = if (!hasValidPayer) {
                            Localization.tr(lang, "Please select who paid", "Επιλέξτε ποιος πλήρωσε το έξοδο")
                        } else null
                        val nextBeneficiaryError = if (!hasValidBeneficiary) {
                            Localization.tr(lang, "Please select who this expense is for", "Επιλέξτε σε ποιον αφορά το έξοδο")
                        } else null

                        titleError = nextTitleError
                        amountError = nextAmountError
                        categoryError = nextCategoryError
                        payerError = nextPayerError
                        beneficiaryError = nextBeneficiaryError

                        val firstError = nextTitleError ?: nextAmountError ?: nextCategoryError ?: nextPayerError ?: nextBeneficiaryError
                        if (firstError != null || parsedAmount == null || chosenCat == null) {
                            errorText = firstError
                            return@Button
                        }
                        errorText = null

                        val catId = chosenCat.id
                        val catName = chosenCat.name
                        if (catId > 0L && catName.isNotBlank()) {
                            onLearnCategory?.invoke(title.trim(), catId, catName, scannedMerchantAfm)
                        }

                        val resolved = ManualExpenseSaveResolver.resolveSplitAndPayers(
                            parsedAmount = parsedAmount,
                            isAllFamily = isAllFamily,
                            selectedMemberIds = selectedMemberIds.toList(),
                            selectedPayerIds = selectedPayerIds.toList(),
                            fallbackDefaultPayer = fallbackDefaultPayer,
                            isCustomPayerSplit = isCustomPayerSplit,
                            customPayerAmounts = customPayerAmounts.toMap(),
                            members = members,
                            lang = lang
                        )

                        val finalTimestamp = if (isSelectedDateToday && (expenseToEdit == null || expenseToEdit.id == 0L)) {
                            System.currentTimeMillis()
                        } else {
                            selectedTimestamp
                        }

                        if (isReminderMode && onSaveReminder != null) {
                            val resolvedDay = if (reminderFrequency == RecurringScheduleHelper.FREQ_WEEKLY ||
                                reminderFrequency == RecurringScheduleHelper.FREQ_BIWEEKLY
                            ) {
                                reminderDayOfMonth.coerceIn(1, 7)
                            } else {
                                reminderDayOfMonth.coerceIn(1, 31)
                            }
                            onSaveReminder(
                                expenseToEdit?.id ?: 0L,
                                title.trim(),
                                parsedAmount,
                                catId,
                                catName,
                                resolvedDay,
                                reminderHour,
                                reminderMinute,
                                resolved.splitType,
                                resolved.finalMemberIds,
                                resolved.memberDisplay,
                                note.trim(),
                                resolved.finalPayerId,
                                resolved.finalPayerName,
                                resolved.finalPayerMemberIdsCsv,
                                resolved.finalPayerAmountsCsv,
                                reminderFrequency,
                                reminderAnchorMonth
                            )
                        } else {
                            val finalSplitType = if (expenseToEdit?.isSettlement == true) {
                                com.example.data.entity.SPLIT_SETTLEMENT
                            } else {
                                resolved.splitType
                            }
                            onSave(
                                expenseToEdit?.id ?: 0L,
                                title.trim(),
                                parsedAmount,
                                catId,
                                catName,
                                finalTimestamp,
                                finalSplitType,
                                resolved.finalMemberIds,
                                resolved.memberDisplay,
                                note.trim(),
                                resolved.finalPayerId,
                                resolved.finalPayerName,
                                resolved.finalPayerMemberIdsCsv,
                                resolved.finalPayerAmountsCsv
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.brand, contentColor = Color.White),
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("save_expense_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Localization.save(lang),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
