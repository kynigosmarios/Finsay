package com.example.ui.components

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.ui.theme.Emerald700
import com.example.util.BatchReceiptProcessor
import com.example.util.DefaultPayerHelper
import com.example.util.FreePlanLimitsHelper
import com.example.util.Localization
import com.example.util.ParsedReceiptData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun ReceiptScanDialog(
    categories: List<ExpenseCategory>,
    members: List<FamilyMember>,
    isPro: Boolean,
    appLanguage: String,
    monthlyUsage: Int = 0,
    onReceiptScanConsumed: () -> Unit = {},
    defaultPayerMember: FamilyMember? = null,
    defaultPayerMembers: List<FamilyMember> = listOfNotNull(defaultPayerMember),
    onSuggestCategory: ((String, String) -> ExpenseCategory?)? = null,
    onLearnCategory: ((String, Long, String, String) -> Unit)? = null,
    onShowPremiumPaywall: (String) -> Unit,
    onBatchReceiptsReady: ((List<ParsedReceiptData>) -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null,
    onExpenseConfirmed: (
        title: String,
        amount: Double,
        category: ExpenseCategory,
        timestamp: Long,
        member: FamilyMember?,
        note: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val lang = Localization.Language.fromCode(appLanguage)

    var isProcessing by remember { mutableStateOf(false) }
    var batchProgressCurrent by remember { mutableIntStateOf(0) }
    var batchProgressTotal by remember { mutableIntStateOf(0) }
    var scannedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var parsedData by remember { mutableStateOf<ParsedReceiptData?>(null) }
    var scanStatusMessage by remember { mutableStateOf<String?>(null) }

    // Camera sequential batch capture state (temp files always stored in cacheDir/receipt_tmp/)
    val capturedCameraSources = remember { mutableStateListOf<BatchReceiptProcessor.ReceiptSource>() }
    var pendingCameraTarget by remember { mutableStateOf<Pair<File, Uri>?>(null) }

    // Guarantee cleanup of any uncommitted temporary camera files on dismiss/dispose
    DisposableEffect(Unit) {
        onDispose {
            BatchReceiptProcessor.deleteTempFileQuietly(pendingCameraTarget?.first)
            BatchReceiptProcessor.clearTempReceiptFiles(capturedCameraSources.mapNotNull { it.tempFile })
            capturedCameraSources.clear()
        }
    }

    // Editable fields once a single receipt is parsed
    var titleInput by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(categories.firstOrNull()) }
    val validDefaultPayers = remember(members, defaultPayerMembers, defaultPayerMember) {
        val activeIds = members.map { it.id }.toSet()
        val list = defaultPayerMembers.filter { it.id in activeIds }.distinctBy { it.id }
        if (list.isNotEmpty()) list else listOfNotNull(defaultPayerMember?.takeIf { it.id in activeIds })
    }
    var useDefaultMultiPayers by remember(members, defaultPayerMembers, defaultPayerMember) {
        mutableStateOf(validDefaultPayers.size >= 2)
    }
    var selectedMember by remember(members, defaultPayerMember) {
        mutableStateOf(defaultPayerMember?.takeIf { dp -> members.any { it.id == dp.id } } ?: members.firstOrNull())
    }
    var selectedTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showMemberMenu by remember { mutableStateOf(false) }

    fun formatScanError(debugCode: String = ""): String {
        val base = Localization.tr(lang, "Could not read text. Please retry.", "Δεν ήταν δυνατή η ανάγνωση. Δοκιμάστε ξανά.")
        return if (BuildConfig.DEBUG && debugCode.isNotBlank()) "$base $debugCode" else base
    }

    fun processSingleSource(source: BatchReceiptProcessor.ReceiptSource) {
        if (!FreePlanLimitsHelper.canPerformReceiptScan(isPro, monthlyUsage)) {
            BatchReceiptProcessor.deleteTempFileQuietly(source.tempFile)
            onShowPremiumPaywall("ocr_receipt")
            return
        }

        isProcessing = true
        batchProgressCurrent = 0
        batchProgressTotal = 0
        scanStatusMessage = Localization.tr(lang, "Analyzing receipt with AI & OCR...", "Ανάλυση απόδειξης με AI & OCR...")

        coroutineScope.launch {
            try {
                val scanResult = BatchReceiptProcessor.scanSingleSource(
                    context = context,
                    source = source,
                    categories = categories,
                    onSuggestCategory = onSuggestCategory
                )
                val result = scanResult.parsed
                if (result == null) {
                    scanStatusMessage = formatScanError(scanResult.debugDiagnosticCode)
                    return@launch
                }

                if (!isPro) {
                    onReceiptScanConsumed()
                }
                scannedBitmap = scanResult.previewBitmap
                parsedData = result
                titleInput = result.title
                amountInput = if (result.amount > 0.0) String.format(Locale.US, "%.2f", result.amount) else ""
                selectedTimestamp = result.timestamp
                val matchedCat = categories.find { it.name.equals(result.suggestedCategoryName, ignoreCase = true) }
                    ?: categories.firstOrNull()
                selectedCategory = matchedCat
                scanStatusMessage = if (BuildConfig.DEBUG && scanResult.debugDiagnosticCode.isNotBlank()) {
                    scanResult.debugDiagnosticCode
                } else {
                    null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ReceiptScan", "Single receipt OCR failed: ${e.javaClass.simpleName}")
                scanStatusMessage = formatScanError("[err:${e.javaClass.simpleName}]")
            } finally {
                isProcessing = false
            }
        }
    }

    fun processBatchSources(sources: List<BatchReceiptProcessor.ReceiptSource>) {
        if (sources.isEmpty()) return
        if (sources.size == 1 && onBatchReceiptsReady == null) {
            processSingleSource(sources.first())
            return
        }
        if (sources.size == 1) {
            processSingleSource(sources.first())
            return
        }

        val quota = FreePlanLimitsHelper.computeBatchReceiptQuota(
            isPro = isPro,
            usedThisMonth = monthlyUsage,
            requestedCount = sources.size
        )
        if (quota.requiresProPaywall || quota.allowedCount <= 0) {
            BatchReceiptProcessor.clearTempReceiptFiles(sources.mapNotNull { it.tempFile })
            onShowPremiumPaywall("ocr_receipt")
            return
        }

        val allowedSources = sources.take(quota.allowedCount)
        val skippedSources = sources.drop(quota.allowedCount)
        BatchReceiptProcessor.clearTempReceiptFiles(skippedSources.mapNotNull { it.tempFile })

        if (quota.skippedCount > 0) {
            val notice = if (!isPro) {
                Localization.trFormat(
                    lang,
                    "Processing %1\$d of %2\$d receipts (Free monthly limit reached).",
                    "Επεξεργασία %1\$d από %2\$d αποδείξεις (έφτασε το μηνιαίο όριο του Free).",
                    allowedSources.size,
                    sources.size
                )
            } else {
                Localization.trFormat(
                    lang,
                    "Processing the first %1\$d receipts.",
                    "Επεξεργασία των πρώτων %1\$d αποδείξεων.",
                    allowedSources.size
                )
            }
            onShowMessage?.invoke(notice)
        }

        isProcessing = true
        batchProgressCurrent = 1
        batchProgressTotal = allowedSources.size
        scanStatusMessage = Localization.trFormat(
            lang,
            "Processing receipt %1\$d of %2\$d...",
            "Επεξεργασία απόδειξης %1\$d από %2\$d...",
            1,
            allowedSources.size
        )

        coroutineScope.launch {
            try {
                val results = BatchReceiptProcessor.processBatch(
                    context = context,
                    sources = allowedSources,
                    categories = categories,
                    onSuggestCategory = onSuggestCategory,
                    onEachScanConsumed = {
                        if (!isPro) {
                            coroutineScope.launch(Dispatchers.Main) {
                                onReceiptScanConsumed()
                            }
                        }
                    },
                    onProgress = { current, total ->
                        withContext(Dispatchers.Main) {
                            batchProgressCurrent = current
                            batchProgressTotal = total
                            scanStatusMessage = Localization.trFormat(
                                lang,
                                "Processing receipt %1\$d of %2\$d...",
                                "Επεξεργασία απόδειξης %1\$d από %2\$d...",
                                current,
                                total
                            )
                        }
                    }
                )
                isProcessing = false
                if (results.isNotEmpty() && onBatchReceiptsReady != null) {
                    onDismiss()
                    onBatchReceiptsReady(results)
                } else {
                    scanStatusMessage = formatScanError("[empty_batch]")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ReceiptScan", "Batch OCR failed: ${e.javaClass.simpleName}")
                scanStatusMessage = formatScanError("[batch_err:${e.javaClass.simpleName}]")
                isProcessing = false
            }
        }
    }

    // Full-resolution Camera Capture Launcher using FileProvider in cacheDir/receipt_tmp/
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val target = pendingCameraTarget
        pendingCameraTarget = null
        if (success && target != null && target.first.exists() && target.first.length() > 0L) {
            capturedCameraSources.add(BatchReceiptProcessor.ReceiptSource(uri = target.second, tempFile = target.first))
            scanStatusMessage = null
        } else {
            BatchReceiptProcessor.deleteTempFileQuietly(target?.first)
        }
    }

    fun launchCameraCapture() {
        val nextCount = capturedCameraSources.size + 1
        val quota = FreePlanLimitsHelper.computeBatchReceiptQuota(
            isPro = isPro,
            usedThisMonth = monthlyUsage,
            requestedCount = nextCount
        )
        if (quota.requiresProPaywall || quota.allowedCount < nextCount) {
            if (!isPro) {
                onShowPremiumPaywall("ocr_receipt")
            } else {
                onShowMessage?.invoke(
                    Localization.trFormat(
                        lang,
                        "Maximum %1\$d receipts per batch.",
                        "Μέγιστο %1\$d αποδείξεις ανά μαζική καταχώρηση.",
                        FreePlanLimitsHelper.MAX_BATCH_RECEIPTS
                    )
                )
            }
            return
        }
        try {
            val target = BatchReceiptProcessor.createTempReceiptCameraFile(context)
            pendingCameraTarget = target
            takePictureLauncher.launch(target.second)
        } catch (e: Exception) {
            Log.w("ReceiptScan", "Failed to create camera temp file: ${e.javaClass.simpleName}")
            pendingCameraTarget = null
            scanStatusMessage = Localization.tr(lang, "Could not open camera. Please retry.", "Δεν ήταν δυνατό το άνοιγμα κάμερας. Δοκιμάστε ξανά.")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            launchCameraCapture()
        } else {
            scanStatusMessage = Localization.tr(lang, "Camera permission required", "Απαιτείται άδεια κάμερας για λήψη φωτογραφίας")
        }
    }

    fun handlePickedGalleryUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val sources = uris.map { BatchReceiptProcessor.ReceiptSource(uri = it, tempFile = null) }
        if (sources.size == 1) {
            processSingleSource(sources.first())
        } else {
            processBatchSources(sources)
        }
    }

    // Zero-permission Android Photo Picker (Multi-select up to 10 receipts)
    val multiPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(FreePlanLimitsHelper.MAX_BATCH_RECEIPTS)
    ) { uris: List<Uri> ->
        handlePickedGalleryUris(uris)
    }

    // Safe zero-permission fallback for devices without Photo Picker support
    val openMultipleDocumentsFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        handlePickedGalleryUris(uris)
    }

    fun launchGalleryMultiPicker() {
        if (!FreePlanLimitsHelper.canPerformReceiptScan(isPro, monthlyUsage)) {
            onShowPremiumPaywall("ocr_receipt")
            return
        }
        try {
            multiPhotoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: ActivityNotFoundException) {
            try {
                openMultipleDocumentsFallbackLauncher.launch(arrayOf("image/*"))
            } catch (e: Exception) {
                Log.w("ReceiptScan", "Gallery picker unavailable: ${e.javaClass.simpleName}")
            }
        } catch (e: Exception) {
            Log.w("ReceiptScan", "Photo Picker error: ${e.javaClass.simpleName}")
            try {
                openMultipleDocumentsFallbackLauncher.launch(arrayOf("image/*"))
            } catch (_: Exception) {}
        }
    }

    fun dismissAndClean() {
        BatchReceiptProcessor.deleteTempFileQuietly(pendingCameraTarget?.first)
        pendingCameraTarget = null
        BatchReceiptProcessor.clearTempReceiptFiles(capturedCameraSources.mapNotNull { it.tempFile })
        capturedCameraSources.clear()
        onDismiss()
    }

    Dialog(
        onDismissRequest = { if (!isProcessing) dismissAndClean() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SmoothDialogContent {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp)
                    .padding(16.dp)
                    .testTag("receipt_scan_dialog"),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.DocumentScanner,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = Localization.tr(lang, "Receipt Scanner", "Σάρωση Απόδειξης"),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!isPro) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val remainingScans = FreePlanLimitsHelper.remainingReceiptScans(isPro, monthlyUsage)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Emerald700.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "${remainingScans ?: 0}/${FreePlanLimitsHelper.MAX_MONTHLY_OCR_SCANS}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Emerald700,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        IconButton(
                            onClick = { if (!isProcessing) dismissAndClean() },
                            enabled = !isProcessing
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = Localization.close(lang))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (parsedData == null && !isProcessing && capturedCameraSources.isNotEmpty()) {
                        // Staged multi-photo camera capture state
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = Localization.trFormat(
                                        lang,
                                        "%1\$d receipt(s) captured",
                                        "Έχουν φωτογραφηθεί %1\$d αποδείξεις",
                                        capturedCameraSources.size
                                    ),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = Localization.tr(
                                        lang,
                                        "Take another receipt photo or tap Finish to process all.",
                                        "Φωτογραφίστε την επόμενη απόδειξη ή πατήστε Ολοκλήρωση για επεξεργασία."
                                    ),
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { launchCameraCapture() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("camera_add_next_receipt_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AddAPhoto,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = Localization.tr(lang, "+ Add next", "+ Επόμενη"),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            val queued = capturedCameraSources.toList()
                                            capturedCameraSources.clear()
                                            processBatchSources(queued)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("camera_finish_batch_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Emerald700)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = Localization.trFormat(
                                                lang,
                                                "Finish (%1\$d)",
                                                "Ολοκλήρωση (%1\$d)",
                                                capturedCameraSources.size
                                            ),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    } else if (parsedData == null && !isProcessing) {
                        // Initial Option Buttons: Camera (1 or batch) & Gallery (1 or multiple)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = Localization.tr(
                                        lang,
                                        "Take one or more receipt photos, or select multiple images from gallery.",
                                        "Φωτογραφίστε μία ή περισσότερες αποδείξεις ή επιλέξτε πολλαπλές εικόνες από τη συλλογή."
                                    ),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (!FreePlanLimitsHelper.canPerformReceiptScan(isPro, monthlyUsage)) {
                                                onShowPremiumPaywall("ocr_receipt")
                                            } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                                launchCameraCapture()
                                            } else {
                                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("scan_camera_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = Localization.tr(lang, "Camera", "Κάμερα"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = { launchGalleryMultiPicker() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("scan_gallery_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = Localization.tr(lang, "Gallery", "Συλλογή"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (scanStatusMessage != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = scanStatusMessage ?: "",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else if (isProcessing) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = scanStatusMessage ?: Localization.tr(lang, "Reading receipt...", "Ανάγνωση απόδειξης..."),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            if (batchProgressTotal > 1) {
                                Spacer(modifier = Modifier.height(12.dp))
                                LinearProgressIndicator(
                                    progress = { (batchProgressCurrent.toFloat() / batchProgressTotal.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    } else {
                        // Single Parsed Result & Form Confirmation (100% preserved)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    scannedBitmap?.let { bmp ->
                                        if (!bmp.isRecycled) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = Localization.tr(lang, "Receipt Preview", "Προεπισκόπηση Απόδειξης"),
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                        }
                                    }
                                    Text(
                                        text = Localization.tr(lang, "Review details:", "Ελέγξτε τα στοιχεία:"),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                TextButton(
                                    onClick = {
                                        parsedData = null
                                        scannedBitmap = null
                                    }
                                ) {
                                    Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = Localization.tr(lang, "Rescan", "Νέα λήψη"), fontSize = 12.sp)
                                }
                            }

                            OutlinedTextField(
                                value = titleInput,
                                onValueChange = { titleInput = it },
                                label = { Text(Localization.tr(lang, "Merchant / Title", "Κατάστημα / Περιγραφή")) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true
                            )

                            val currencySymbol = com.example.util.LocalCurrencySymbol.current
                            OutlinedTextField(
                                value = amountInput,
                                onValueChange = { amountInput = it.replace(',', '.') },
                                label = { Text(Localization.trFormat(lang, "Amount (%1\$s)", "Ποσό (%1\$s)", currencySymbol)) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true
                            )

                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { showCategoryMenu = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = if (selectedCategory != null) {
                                            Localization.trFormat(
                                                lang,
                                                "Category: %1\$s",
                                                "Κατηγορία: %1\$s",
                                                Localization.translateCategory(selectedCategory?.name.orEmpty(), lang)
                                            )
                                        } else {
                                            Localization.tr(lang, "Select Category", "Επιλογή Κατηγορίας")
                                        },
                                        fontSize = 13.sp
                                    )
                                }
                                DropdownMenu(
                                    expanded = showCategoryMenu,
                                    onDismissRequest = { showCategoryMenu = false }
                                ) {
                                    categories.forEach { cat ->
                                        DropdownMenuItem(
                                            text = { Text(Localization.translateCategory(cat.name, lang)) },
                                            onClick = {
                                                selectedCategory = cat
                                                showCategoryMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            val activeMembers = members
                            if (activeMembers.isNotEmpty()) {
                                val multiDefaultLabel = remember(validDefaultPayers) {
                                    if (validDefaultPayers.size >= 2) {
                                        DefaultPayerHelper.buildEqualPayerFields(validDefaultPayers, 0.0).displayName
                                    } else ""
                                }
                                val payerDisplayText = when {
                                    useDefaultMultiPayers && multiDefaultLabel.isNotBlank() ->
                                        Localization.trFormat(lang, "Paid by: %1\$s", "Πλήρωσαν: %1\$s", multiDefaultLabel)
                                    selectedMember != null ->
                                        Localization.trFormat(lang, "Paid by: %1\$s", "Πλήρωσε: %1\$s", selectedMember?.name.orEmpty())
                                    else ->
                                        Localization.tr(lang, "Select Member", "Επιλογή Μέλους")
                                }
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { showMemberMenu = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = payerDisplayText,
                                            fontSize = 13.sp
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showMemberMenu,
                                        onDismissRequest = { showMemberMenu = false }
                                    ) {
                                        if (validDefaultPayers.size >= 2 && multiDefaultLabel.isNotBlank()) {
                                            DropdownMenuItem(
                                                text = { Text(multiDefaultLabel) },
                                                onClick = {
                                                    useDefaultMultiPayers = true
                                                    showMemberMenu = false
                                                }
                                            )
                                        }
                                        activeMembers.forEach { m ->
                                            DropdownMenuItem(
                                                text = { Text(m.name) },
                                                onClick = {
                                                    useDefaultMultiPayers = false
                                                    selectedMember = m
                                                    showMemberMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Button(
                                onClick = {
                                    val amt = amountInput.toDoubleOrNull() ?: 0.0
                                    val cat = selectedCategory ?: categories.firstOrNull() ?: return@Button
                                    val title = titleInput.ifBlank { Localization.tr(lang, "Receipt purchase", "Αγορά απόδειξης") }
                                    onLearnCategory?.invoke(
                                        title,
                                        cat.id,
                                        cat.name,
                                        parsedData?.merchantAfm.orEmpty()
                                    )
                                    onExpenseConfirmed(
                                        title,
                                        amt,
                                        cat,
                                        selectedTimestamp,
                                        if (useDefaultMultiPayers && validDefaultPayers.size >= 2) null else selectedMember,
                                        if (parsedData?.merchantAfm?.isNotBlank() == true) {
                                            Localization.trFormat(lang, "Tax ID: %1\$s", "ΑΦΜ: %1\$s", parsedData?.merchantAfm.orEmpty())
                                        } else ""
                                    )
                                    dismissAndClean()
                                },
                                enabled = amountInput.toDoubleOrNull() != null && (amountInput.toDoubleOrNull() ?: 0.0) > 0.0,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("confirm_scanned_expense_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Emerald700)
                            ) {
                                Icon(imageVector = Icons.Default.Check, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = Localization.tr(lang, "Save Expense", "Καταχώρηση Εξόδου"),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
