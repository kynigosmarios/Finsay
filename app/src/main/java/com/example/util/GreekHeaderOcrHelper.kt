package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * 100% on-device, zero-cost Greek header OCR helper powered by Tesseract4Android (`ell.traineddata`).
 *
 * Designed strictly as a targeted fallback for Greek receipts without an AADE QR issuer name
 * where Latin-only ML Kit could not read the Greek issuer header:
 * - Lazily copies `assets/tessdata/ell.traineddata` once to `noBackupFilesDir/tessdata/` under a [Mutex].
 * - Crops only the top 38% of the receipt image (issuer header above customer/items) and caps width at 1600px.
 * - Executes Tesseract serially under a [Mutex] on [Dispatchers.Default] and always calls `tess.recycle()`
 *   and `bitmap.recycle()` in `finally` blocks.
 * - Fails open (returns `null` silently) on missing asset, missing native library, or any error.
 * - Never logs raw OCR text.
 */
object GreekHeaderOcrHelper {

    private const val TAG = "GreekHeaderOcrHelper"
    private const val TESSDATA_DIR_NAME = "tessdata"
    private const val ELL_ASSET_PATH = "tessdata/ell.traineddata"
    private const val ELL_FILE_NAME = "ell.traineddata"
    private const val TESS_LANG_GREEK = "ell"
    private const val HEADER_CROP_RATIO = 0.38f
    private const val MAX_HEADER_WIDTH_PX = 1600
    private const val MIN_MEANINGFUL_LETTERS = 6

    private val copyMutex = Mutex()
    private val ocrMutex = Mutex()

    @Volatile
    private var cachedExpectedAssetLength: Long = -1L

    /**
     * Recognizes Greek text in the top 38% header strip of [sourceBitmap].
     * Never recycles [sourceBitmap]; all intermediate cropped/scaled bitmaps are recycled in `finally`.
     * Returns `null` silently on any error or missing traineddata asset.
     */
    suspend fun recognizeGreekHeader(
        context: Context,
        sourceBitmap: Bitmap
    ): String? {
        if (sourceBitmap.isRecycled || sourceBitmap.width <= 0 || sourceBitmap.height <= 0) {
            return null
        }

        val appContext = context.applicationContext ?: context
        val dataPath = ensureGreekModelCopied(appContext) ?: return null

        return withContext(Dispatchers.Default) {
            ocrMutex.withLock {
                var headerBitmap: Bitmap? = null
                var tess: TessBaseAPI? = null
                try {
                    headerBitmap = prepareHeaderBitmap(sourceBitmap) ?: return@withLock null
                    tess = TessBaseAPI()
                    val initialized = tess.init(dataPath, TESS_LANG_GREEK)
                    if (!initialized) {
                        if (BuildConfig.DEBUG) {
                            Log.d(TAG, "stage=tess_init ok=false")
                        }
                        return@withLock null
                    }

                    tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
                    tess.setImage(headerBitmap)
                    var extracted = tess.utF8Text?.trim().orEmpty()

                    // Fallback to sparse text segmentation if standard layout analysis produced too few letters
                    if (extracted.count { it.isLetter() } < MIN_MEANINGFUL_LETTERS) {
                        tess.clear()
                        tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT
                        tess.setImage(headerBitmap)
                        val sparse = tess.utF8Text?.trim().orEmpty()
                        if (sparse.count { it.isLetter() } > extracted.count { it.isLetter() }) {
                            extracted = sparse
                        }
                    }

                    if (BuildConfig.DEBUG) {
                        Log.d(
                            TAG,
                            "stage=tess_done lines=${extracted.lines().count { it.isNotBlank() }} hasGreek=${extracted.any { it in '\u0370'..'\u03FF' || it in '\u1F00'..'\u1FFF' }}"
                        )
                    }

                    extracted.takeIf { it.isNotBlank() }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, "stage=tess_error ex=${t.javaClass.simpleName}")
                    }
                    null
                } finally {
                    try {
                        tess?.recycle()
                    } catch (_: Throwable) {}
                    try {
                        if (headerBitmap != null && !headerBitmap.isRecycled) {
                            headerBitmap.recycle()
                        }
                    } catch (_: Throwable) {}
                }
            }
        }
    }

    /**
     * Ensures `ell.traineddata` exists in `noBackupFilesDir/tessdata/` with exact byte length
     * matching the bundled APK asset. Returns the parent `noBackupFilesDir` path required by
     * [TessBaseAPI.init], or `null` if the asset is unavailable.
     */
    private suspend fun ensureGreekModelCopied(context: Context): String? = withContext(Dispatchers.IO) {
        copyMutex.withLock {
            try {
                val baseDir = context.noBackupFilesDir ?: context.filesDir
                val tessDir = File(baseDir, TESSDATA_DIR_NAME)
                if (!tessDir.exists() && !tessDir.mkdirs()) {
                    return@withLock null
                }
                val targetFile = File(tessDir, ELL_FILE_NAME)
                val expectedLength = resolveAssetByteLength(context)
                if (expectedLength <= 0L) {
                    return@withLock null
                }

                if (targetFile.exists() && targetFile.length() == expectedLength) {
                    return@withLock baseDir.absolutePath
                }

                val tmpFile = File(tessDir, "$ELL_FILE_NAME.tmp")
                if (tmpFile.exists()) {
                    tmpFile.delete()
                }
                context.assets.open(ELL_ASSET_PATH).use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.fd.sync()
                    }
                }
                if (tmpFile.length() != expectedLength) {
                    tmpFile.delete()
                    return@withLock null
                }
                if (targetFile.exists()) {
                    targetFile.delete()
                }
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.delete()
                    return@withLock null
                }
                baseDir.absolutePath
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "stage=model_copy_failed ex=${t.javaClass.simpleName}")
                }
                null
            }
        }
    }

    private fun resolveAssetByteLength(context: Context): Long {
        val cached = cachedExpectedAssetLength
        if (cached > 0L) return cached

        // Fast path if asset is uncompressed in APK
        val fdLength = try {
            context.assets.openFd(ELL_ASSET_PATH).use { it.length }
        } catch (_: Throwable) {
            -1L
        }
        if (fdLength > 0L) {
            cachedExpectedAssetLength = fdLength
            return fdLength
        }

        // Compressed APK asset fallback: stream-count bytes once per process
        return try {
            var total = 0L
            context.assets.open(ELL_ASSET_PATH).use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                }
            }
            if (total > 0L) {
                cachedExpectedAssetLength = total
            }
            total
        } catch (_: Throwable) {
            -1L
        }
    }

    /**
     * Crops the top 38% issuer header strip, ensures software ARGB_8888 config,
     * and downscales width to <= 1600px for fast (~250-400ms) on-device Tesseract execution.
     */
    private fun prepareHeaderBitmap(source: Bitmap): Bitmap? {
        var cropped: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            val cropHeight = (source.height * HEADER_CROP_RATIO).toInt().coerceIn(1, source.height)
            cropped = Bitmap.createBitmap(source, 0, 0, source.width, cropHeight)

            val needsScale = cropped.width > MAX_HEADER_WIDTH_PX
            val candidate = if (needsScale) {
                val ratio = MAX_HEADER_WIDTH_PX.toFloat() / cropped.width.toFloat()
                val targetW = MAX_HEADER_WIDTH_PX
                val targetH = (cropped.height * ratio).toInt().coerceAtLeast(1)
                scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
                if (scaled !== cropped) {
                    cropped.recycle()
                    cropped = null
                }
                scaled
            } else {
                cropped
            }

            val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                candidate.config == Bitmap.Config.HARDWARE
            if (isHardware || candidate.config != Bitmap.Config.ARGB_8888) {
                val argb = candidate.copy(Bitmap.Config.ARGB_8888, false)
                if (argb != null && argb !== candidate) {
                    candidate.recycle()
                    return argb
                }
            }
            candidate
        } catch (_: Throwable) {
            try {
                if (cropped != null && !cropped.isRecycled) cropped.recycle()
            } catch (_: Throwable) {}
            try {
                if (scaled != null && !scaled.isRecycled) scaled.recycle()
            } catch (_: Throwable) {}
            null
        }
    }
}
