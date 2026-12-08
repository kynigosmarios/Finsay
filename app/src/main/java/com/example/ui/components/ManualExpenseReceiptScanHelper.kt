package com.example.ui.components

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.data.entity.ExpenseCategory
import com.example.util.BatchReceiptProcessor
import com.example.util.Localization
import com.example.util.ReceiptParser
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

internal data class ReceiptScanUiOutcome(
    val merchantAfm: String,
    val title: String,
    val amountText: String,
    val timestamp: Long,
    val matchedCategoryId: Long?,
    val toastMessage: String
)

internal object ManualExpenseReceiptScanHelper {

    fun decodeBitmap(context: Context, uri: Uri): Bitmap? {
        return BatchReceiptProcessor.decodeDownscaledBitmap(context, uri)
    }

    fun decodeBitmap(contentResolver: ContentResolver, uri: Uri): Bitmap {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val src = ImageDecoder.createSource(contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > 2000 && info.size.width > 0 && info.size.height > 0) {
                    val scale = 2000f / longest.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(contentResolver, uri)
        }
    }

    suspend fun scanReceiptBitmap(
        bitmap: Bitmap,
        categories: List<ExpenseCategory>,
        lang: Localization.Language,
        onSuggestCategory: ((merchantOrText: String, merchantAfm: String) -> ExpenseCategory?)?,
        context: Context? = null
    ): ReceiptScanUiOutcome {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val aadeQr = com.example.util.ReceiptAmountAndQrParser.extractBestQrCode(bitmap)
        val resolvedQrData = if (!aadeQr.isNullOrBlank()) {
            com.example.util.ReceiptAmountAndQrParser.resolveAadeQrData(aadeQr)
        } else {
            null
        }

        val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val visionText = try {
            withContext(Dispatchers.IO) { textRecognizer.process(inputImage).await() }
        } finally {
            try {
                textRecognizer.close()
            } catch (_: Throwable) {}
        }

        val baseResult = ReceiptParser.parseReceipt(
            visionText = visionText,
            rawText = visionText.text,
            aadeQr = aadeQr,
            availableCategories = categories,
            learnedCategorySuggester = { merchantTitle, merchantAfm ->
                onSuggestCategory?.invoke(merchantTitle, merchantAfm)?.name
            },
            preResolvedQrData = resolvedQrData
        )

        val result = if (
            context != null &&
            ReceiptParser.shouldRunGreekHeaderOcrFallback(
                parsed = baseResult,
                rawOcrText = visionText.text,
                qrText = aadeQr
            )
        ) {
            val greekHeader = com.example.util.GreekHeaderOcrHelper.recognizeGreekHeader(context, bitmap)
            if (!greekHeader.isNullOrBlank()) {
                ReceiptParser.enrichWithGreekHeaderText(
                    base = baseResult,
                    greekHeaderText = greekHeader,
                    availableCategories = categories,
                    learnedCategorySuggester = { merchantTitle, merchantAfm ->
                        onSuggestCategory?.invoke(merchantTitle, merchantAfm)?.name
                    }
                )
            } else {
                baseResult
            }
        } else {
            baseResult
        }

        val matchedCategory = categories.find { it.name.equals(result.suggestedCategoryName, ignoreCase = true) }
        val amountFormatted = if (result.amount > 0.0) String.format(Locale.US, "%.2f", result.amount) else ""
        val curSymbol = com.example.util.CurrencyFormatter.currentSymbol
        val msg = if (result.title.isNotBlank() || result.amount > 0.0) {
            val receiptFallback = Localization.tr(lang, "Receipt", "Απόδειξη")
            val displayTitle = if (result.title.isNotBlank()) result.title else receiptFallback
            val amountPart = if (result.amount > 0.0) "${amountFormatted}${curSymbol}" else ""
            Localization.trFormat(
                lang,
                "Receipt scanned: %1\$s (%2\$s)",
                "Αναγνωρίστηκε: %1\$s (%2\$s)",
                displayTitle,
                amountPart
            )
        } else {
            Localization.tr(lang, "Could not detect receipt details", "Δεν εντοπίστηκαν στοιχεία στην απόδειξη")
        }

        return ReceiptScanUiOutcome(
            merchantAfm = result.merchantAfm,
            title = if (result.title.isNotBlank() && result.title != "Απόδειξη") result.title else "",
            amountText = amountFormatted,
            timestamp = result.timestamp,
            matchedCategoryId = matchedCategory?.id,
            toastMessage = msg
        )
    }
}
