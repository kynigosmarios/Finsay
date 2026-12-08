package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.entity.ExpenseCategory
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.coroutineContext

/**
 * Privacy-first, OOM-safe serial receipt OCR processor powering both single and batch flows.
 *
 * - Runs 100% on-device (bundled ML Kit Barcode + Text Recognition) with zero cloud AI cost.
 * - Uses API 28+ ImageDecoder (ALLOCATOR_SOFTWARE + target size cap + automatic EXIF rotation)
 *   with a fresh-stream 2-pass BitmapFactory (ARGB_8888) + ExifInterface fallback for API 24-27.
 * - Guarantees bitmap is never recycled before both QR and Text Recognition `await()` finish.
 * - Deletes temporary camera capture files immediately after OCR completes (and on error/cancel).
 * - Never logs raw receipt text or sensitive financial data.
 */
object BatchReceiptProcessor {

    private const val TAG = "BatchReceiptProcessor"
    private const val RECEIPT_TMP_DIR = "receipt_tmp"
    private const val MAX_OCR_IMAGE_DIM_PX = 2000
    private const val PREVIEW_THUMB_DIM_PX = 360

    data class ReceiptSource(
        val uri: Uri,
        val tempFile: File? = null
    )

    data class SingleScanResult(
        val parsed: ParsedReceiptData?,
        val previewBitmap: Bitmap?,
        val debugDiagnosticCode: String = ""
    )

    fun createTempReceiptCameraFile(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, RECEIPT_TMP_DIR).apply { mkdirs() }
        val file = File(dir, "receipt_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun deleteTempFileQuietly(file: File?) {
        if (file == null) return
        try {
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Throwable) {}
    }

    fun clearTempReceiptFiles(files: Collection<File>) {
        files.forEach { deleteTempFileQuietly(it) }
    }

    fun clearAllTempReceiptCache(context: Context) {
        try {
            val dir = File(context.cacheDir, RECEIPT_TMP_DIR)
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        } catch (_: Throwable) {}
    }

    private fun ensureSoftwareArgb8888(bitmap: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            val copy = bitmap.copy(Bitmap.Config.ARGB_8888, true)
            if (copy != null && copy !== bitmap) {
                bitmap.recycle()
                return copy
            }
        }
        return bitmap
    }

    private fun decodeWithImageDecoder(
        context: Context,
        uri: Uri,
        maxDimPx: Int
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                // Software ARGB_8888 allocation guarantees ML Kit InputImage.fromBitmap never crashes on HARDWARE config
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
                val w = info.size.width
                val h = info.size.height
                val longest = maxOf(w, h)
                if (longest > maxDimPx && w > 0 && h > 0) {
                    val scale = maxDimPx.toFloat() / longest.toFloat()
                    val targetW = (w * scale).toInt().coerceAtLeast(1)
                    val targetH = (h * scale).toInt().coerceAtLeast(1)
                    decoder.setTargetSize(targetW, targetH)
                }
            }
            ensureSoftwareArgb8888(decoded)
        } catch (e: Throwable) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "stage=decode_imagedecoder_fallback ex=${e.javaClass.simpleName}")
            }
            null
        }
    }

    private fun decodeWithBitmapFactory(
        context: Context,
        uri: Uri,
        maxDimPx: Int
    ): Bitmap? {
        val resolver = context.contentResolver

        // Pass 1: Read bounds only on a fresh InputStream
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return null

        val srcWidth = boundsOpts.outWidth
        val srcHeight = boundsOpts.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) return null

        var inSampleSize = 1
        while ((srcWidth / inSampleSize) > maxDimPx * 2 || (srcHeight / inSampleSize) > maxDimPx * 2) {
            inSampleSize *= 2
        }

        // Pass 2: Decode downsampled ARGB_8888 bitmap on a fresh InputStream
        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        // Exact cap if longest side still exceeds maxDimPx
        val longest = maxOf(decoded.width, decoded.height)
        val scaled = if (longest > maxDimPx) {
            val scale = maxDimPx.toFloat() / longest.toFloat()
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            val resized = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            if (resized !== decoded) decoded.recycle()
            resized
        } else {
            decoded
        }

        // Pass 3: Read EXIF orientation on a fresh InputStream (minSdk 24 supports ExifInterface(InputStream))
        val rotationDegrees = try {
            resolver.openInputStream(uri)?.use { exifStream ->
                when (ExifInterface(exifStream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Throwable) {
            0f
        }

        val oriented = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            val rotated = Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, matrix, true)
            if (rotated !== scaled) scaled.recycle()
            rotated
        } else {
            scaled
        }

        return ensureSoftwareArgb8888(oriented)
    }

    /**
     * Decodes a receipt image from [uri] (including Android Photo Picker `content://` URIs)
     * safely without OOM or HARDWARE bitmap crashes, capped at [maxDimPx] longest side and
     * EXIF-rotated upright.
     */
    fun decodeDownscaledBitmap(
        context: Context,
        uri: Uri,
        maxDimPx: Int = MAX_OCR_IMAGE_DIM_PX
    ): Bitmap? {
        return try {
            decodeWithImageDecoder(context, uri, maxDimPx)
                ?: decodeWithBitmapFactory(context, uri, maxDimPx)
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "decodeDownscaledBitmap OOM")
            null
        } catch (e: Exception) {
            Log.w(TAG, "decodeDownscaledBitmap error: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun createPreviewThumbnail(source: Bitmap): Bitmap? {
        return try {
            val longest = maxOf(source.width, source.height)
            if (longest <= PREVIEW_THUMB_DIM_PX) {
                source.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                val scale = PREVIEW_THUMB_DIM_PX.toFloat() / longest.toFloat()
                val targetW = (source.width * scale).toInt().coerceAtLeast(1)
                val targetH = (source.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildExceptionDebugCode(stage: String, e: Exception): String {
        return when (e) {
            is MlKitException -> "[mlkit_err:${e.errorCode}]"
            else -> "[${stage}_err:${e.javaClass.simpleName}]"
        }
    }

    private suspend fun runOcrOnSingleSource(
        context: Context,
        source: ReceiptSource,
        categories: List<ExpenseCategory>,
        textRecognizer: TextRecognizer,
        onSuggestCategory: ((String, String) -> ExpenseCategory?)?,
        capturePreviewThumbnail: Boolean
    ): SingleScanResult {
        var stage = "decode"
        var bitmap: Bitmap? = null
        var previewThumbnail: Bitmap? = null
        try {
            bitmap = withContext(Dispatchers.IO) {
                decodeDownscaledBitmap(context, source.uri, MAX_OCR_IMAGE_DIM_PX)
            }
            if (bitmap == null || bitmap.isRecycled) {
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "stage=decode result=null code=[decode_null]")
                }
                return SingleScanResult(
                    parsed = null,
                    previewBitmap = null,
                    debugDiagnosticCode = "[decode_null]"
                )
            }

            if (capturePreviewThumbnail) {
                previewThumbnail = createPreviewThumbnail(bitmap)
            }

            stage = "qr"
            val aadeQr = ReceiptAmountAndQrParser.extractBestQrCode(bitmap)
            val resolvedQrData = if (!aadeQr.isNullOrBlank()) {
                ReceiptAmountAndQrParser.resolveAadeQrData(aadeQr)
            } else {
                null
            }

            stage = "ocr"
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val visionText = withContext(Dispatchers.IO) {
                textRecognizer.process(inputImage).await()
            }

            stage = "parse"
            val blocksCount = visionText.textBlocks.size
            val linesCount = visionText.text.lines().count { it.isNotBlank() }

            val parsedBase = ReceiptParser.parseReceipt(
                visionText = visionText,
                rawText = visionText.text,
                aadeQr = aadeQr,
                availableCategories = categories,
                learnedCategorySuggester = { merchantTitle, merchantAfm ->
                    onSuggestCategory?.invoke(merchantTitle, merchantAfm)?.name
                },
                preResolvedQrData = resolvedQrData
            )

            // Targeted 100% on-device Greek header fallback via Tesseract (0ms overhead for non-Greek, AADE QR, or clean Latin brands)
            val parsedEnriched = if (
                ReceiptParser.shouldRunGreekHeaderOcrFallback(
                    parsed = parsedBase,
                    rawOcrText = visionText.text,
                    qrText = aadeQr
                )
            ) {
                stage = "greek_header_ocr"
                val greekHeaderText = GreekHeaderOcrHelper.recognizeGreekHeader(context, bitmap)
                if (!greekHeaderText.isNullOrBlank()) {
                    ReceiptParser.enrichWithGreekHeaderText(
                        base = parsedBase,
                        greekHeaderText = greekHeaderText,
                        availableCategories = categories,
                        learnedCategorySuggester = { merchantTitle, merchantAfm ->
                            onSuggestCategory?.invoke(merchantTitle, merchantAfm)?.name
                        }
                    )
                } else {
                    parsedBase
                }
            } else {
                parsedBase
            }

            val diagCode = when {
                parsedEnriched.amount > 0.0 -> ""
                blocksCount == 0 && (resolvedQrData?.amount ?: 0.0) <= 0.0 -> "[no_text_blocks]"
                else -> "[no_amount_in_${linesCount}_lines]"
            }

            if (BuildConfig.DEBUG) {
                Log.d(
                    TAG,
                    "stage=done blocksCount=$blocksCount linesCount=$linesCount qrFound=${!aadeQr.isNullOrBlank()} amountFound=${parsedEnriched.amount > 0.0} code=$diagCode"
                )
            }

            val parsed = if (diagCode.isNotEmpty()) {
                parsedEnriched.copy(debugDiagnosticCode = diagCode)
            } else {
                parsedEnriched
            }

            return SingleScanResult(
                parsed = parsed,
                previewBitmap = previewThumbnail,
                debugDiagnosticCode = diagCode
            )
        } catch (e: CancellationException) {
            if (previewThumbnail != null && !previewThumbnail.isRecycled) {
                previewThumbnail.recycle()
            }
            throw e
        } catch (e: Exception) {
            val diagCode = buildExceptionDebugCode(stage, e)
            if (BuildConfig.DEBUG) {
                val mlCode = (e as? MlKitException)?.errorCode
                Log.d(TAG, "stage=$stage ex=${e.javaClass.simpleName} mlkitCode=$mlCode code=$diagCode")
            } else {
                Log.w(TAG, "Receipt OCR item failed at stage=$stage: ${e.javaClass.simpleName}")
            }
            if (previewThumbnail != null && !previewThumbnail.isRecycled) {
                previewThumbnail.recycle()
            }
            return SingleScanResult(
                parsed = null,
                previewBitmap = null,
                debugDiagnosticCode = diagCode
            )
        } finally {
            // Recycle the full-resolution OCR bitmap ONLY after both QR and OCR `await()` have finished
            try {
                if (bitmap != null && !bitmap.isRecycled) {
                    bitmap.recycle()
                }
            } catch (_: Throwable) {}
            deleteTempFileQuietly(source.tempFile)
        }
    }

    /**
     * Scans a single receipt using the exact same hardened software-decode + QR + bundled ML Kit
     * pipeline as batch scanning, returning a lightweight preview thumbnail alongside parsed data.
     */
    suspend fun scanSingleSource(
        context: Context,
        source: ReceiptSource,
        categories: List<ExpenseCategory>,
        onSuggestCategory: ((String, String) -> ExpenseCategory?)? = null
    ): SingleScanResult = withContext(Dispatchers.Default) {
        val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            runOcrOnSingleSource(
                context = context,
                source = source,
                categories = categories,
                textRecognizer = textRecognizer,
                onSuggestCategory = onSuggestCategory,
                capturePreviewThumbnail = true
            )
        } finally {
            try {
                textRecognizer.close()
            } catch (_: Throwable) {}
        }
    }

    /**
     * Processes a batch of receipt images **serially** off the main thread, invoking [onProgress]
     * before each item, consuming 1 scan quota via [onEachScanConsumed], and guaranteeing
     * immediate bitmap recycling + temporary file deletion.
     */
    suspend fun processBatch(
        context: Context,
        sources: List<ReceiptSource>,
        categories: List<ExpenseCategory>,
        onSuggestCategory: ((String, String) -> ExpenseCategory?)? = null,
        onEachScanConsumed: () -> Unit = {},
        onProgress: suspend (currentIndex1Based: Int, totalCount: Int) -> Unit = { _, _ -> }
    ): List<ParsedReceiptData> = withContext(Dispatchers.Default) {
        if (sources.isEmpty()) return@withContext emptyList()

        val results = mutableListOf<ParsedReceiptData>()
        val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        try {
            val total = sources.size
            for ((index, source) in sources.withIndex()) {
                coroutineContext.ensureActive()
                onProgress(index + 1, total)

                val outcome = runOcrOnSingleSource(
                    context = context,
                    source = source,
                    categories = categories,
                    textRecognizer = textRecognizer,
                    onSuggestCategory = onSuggestCategory,
                    capturePreviewThumbnail = false
                )

                if (outcome.parsed != null) {
                    onEachScanConsumed()
                    results.add(outcome.parsed)
                } else {
                    results.add(
                        ParsedReceiptData(
                            title = "",
                            amount = 0.0,
                            timestamp = System.currentTimeMillis(),
                            suggestedCategoryName = categories.firstOrNull()?.name.orEmpty(),
                            rawExtractedText = "",
                            debugDiagnosticCode = outcome.debugDiagnosticCode
                        )
                    )
                }
            }
        } finally {
            try {
                textRecognizer.close()
            } catch (_: Throwable) {}
            // Ensure any unvisited temp files are deleted on cancellation too
            sources.forEach { deleteTempFileQuietly(it.tempFile) }
        }

        results
    }
}
