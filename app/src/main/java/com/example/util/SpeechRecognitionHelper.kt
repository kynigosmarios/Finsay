package com.example.util

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

class SpeechRecognitionHelper(
    context: Context,
    private val onListeningStateChanged: (Boolean) -> Unit,
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onRmsChanged: (Float) -> Unit = {},
    private val languageProvider: () -> String = { "EN" }
) {
    companion object {
        private const val TAG = "SpeechRecognizer"

        fun parseVoiceCommand(
            text: String,
            categories: List<com.example.data.entity.ExpenseCategory>,
            members: List<com.example.data.entity.FamilyMember>
        ): ParsedVoiceExpense? {
            if (text.isBlank()) return null

            // Extract amount
            val amountRegex = Regex("(\\d+([.,]\\d+)?)")
            val amountMatch = amountRegex.find(text) ?: return null
            val rawAmount = amountMatch.value.replace(',', '.')
            val amount = rawAmount.toDoubleOrNull() ?: return null

            // Find matching category
            val lower = text.lowercase()
            val matchedCategory = categories.firstOrNull { cat ->
                val keywords = cat.voiceKeywords.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }
                lower.contains(cat.name.lowercase()) || keywords.any { lower.contains(it) }
            } ?: categories.firstOrNull() ?: com.example.data.entity.ExpenseCategory(id = 1, name = "Διάφορα")

            // Find matching payer
            val matchedPayer = members.firstOrNull { m ->
                val keywords = m.voiceKeywords.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }
                lower.contains(m.name.lowercase()) || keywords.any { lower.contains(it) }
            } ?: members.firstOrNull()

            val payerId = matchedPayer?.id ?: (members.firstOrNull()?.id ?: 1L)
            val payerName = matchedPayer?.name ?: members.firstOrNull()?.name ?: "Εγώ"

            // Construct title
            val cleanTitle = text.replace(amountMatch.value, "")
                .replace("ευρώ", "", ignoreCase = true)
                .replace("ευρω", "", ignoreCase = true)
                .replace("€", "")
                .trim()
                .ifBlank { matchedCategory.name }

            return ParsedVoiceExpense(
                title = if (cleanTitle.isNotEmpty()) cleanTitle.replaceFirstChar { it.uppercase() } else matchedCategory.name,
                amount = amount,
                categoryId = matchedCategory.id,
                categoryName = matchedCategory.name,
                splitType = "Κοινό Οικογένειας",
                memberIdsCsv = members.joinToString(",") { it.id.toString() },
                memberNamesDisplay = "Κοινό Οικογένειας",
                splitAmountPerPerson = if (members.isNotEmpty()) amount / members.size else amount,
                originalPrompt = text,
                payerMemberId = payerId,
                payerMemberName = payerName,
                payerMemberIdsCsv = payerId.toString(),
                payerAmountsCsv = "$payerId:$amount",
                note = "Φωνητική καταχώρηση"
            )
        }
    }

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isStarting = false
    private var timeoutRunnable: Runnable? = null
    private var silenceStopRunnable: Runnable? = null
    private var postStopFallbackRunnable: Runnable? = null
    private var hasDetectedSpeech = false
    private var latestPartialText = ""
    private var sessionCompleted = false

    fun isRecognitionAvailable(): Boolean {
        return try {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        } catch (t: Throwable) {
            Log.w(TAG, "isRecognitionAvailable check failed", t)
            false
        }
    }

    private fun removeWatchdog() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        silenceStopRunnable?.let { mainHandler.removeCallbacks(it) }
        silenceStopRunnable = null
        postStopFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        postStopFallbackRunnable = null
    }

    private fun schedulePostSpeechSilenceStop(delayMs: Long = 3500L) {
        // Once the user starts speaking, replace the initial no-speech timeout with a 3.5s silence timer
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        silenceStopRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            if (!sessionCompleted) {
                Log.d(TAG, "Post-speech silence timeout (${delayMs}ms) reached; stopping recognizer")
                stopListening()
            }
        }
        silenceStopRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun schedulePostStopFallback(delayMs: Long = 3000L) {
        postStopFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            if (!sessionCompleted) {
                sessionCompleted = true
                val fallbackText = latestPartialText.trim()
                val langNow = Localization.Language.fromCode(languageProvider())
                Log.d(TAG, "Post-stop fallback triggered")
                cancelListening()
                mainHandler.post {
                    onListeningStateChanged(false)
                    if (fallbackText.isNotBlank()) {
                        onResult(fallbackText)
                    } else {
                        onError(
                            Localization.tr(
                                langNow,
                                "No speech recognized. Please try again.",
                                "Δεν αναγνωρίστηκε ομιλία. Δοκιμάστε ξανά."
                            )
                        )
                    }
                }
            }
        }
        postStopFallbackRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    fun startListening() {
        // Prevent concurrent or overlapping starts
        if (isStarting) return

        // Always cleanly destroy any previous instance before allocating a new one
        cancelListening()
        isStarting = true
        hasDetectedSpeech = false
        latestPartialText = ""
        sessionCompleted = false

        val currentLang = Localization.Language.fromCode(languageProvider())

        if (!isRecognitionAvailable()) {
            isStarting = false
            mainHandler.post {
                onListeningStateChanged(false)
                onError(
                    Localization.tr(
                        currentLang,
                        "Voice recognition is not available on this device. You can type or pick a quick example!",
                        "Η φωνητική αναγνώριση δεν είναι διαθέσιμη σε αυτή τη συσκευή. Μπορείτε να πληκτρολογήσετε ή να επιλέξετε ένα έτοιμο παράδειγμα!"
                    )
                )
            }
            return
        }

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer

            // Safety watchdog: auto-stop after 12 seconds if no speech starts so it never hangs indefinitely
            timeoutRunnable = Runnable {
                Log.d(TAG, "SpeechRecognizer initial no-speech watchdog triggered after 12s")
                stopListening()
            }
            mainHandler.postDelayed(timeoutRunnable!!, 12000L)

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isStarting = false
                    mainHandler.post { onListeningStateChanged(true) }
                }

                override fun onBeginningOfSpeech() {
                    hasDetectedSpeech = true
                    schedulePostSpeechSilenceStop(3500L)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (hasDetectedSpeech && latestPartialText.isBlank() && rmsdB >= 6.5f) {
                        schedulePostSpeechSilenceStop(3500L)
                    }
                    mainHandler.post { onRmsChanged(rmsdB) }
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                    timeoutRunnable = null
                    silenceStopRunnable?.let { mainHandler.removeCallbacks(it) }
                    silenceStopRunnable = null
                    schedulePostStopFallback(3000L)
                    mainHandler.post { onListeningStateChanged(false) }
                }

                override fun onError(error: Int) {
                    if (sessionCompleted) return
                    val fallbackText = latestPartialText.trim()
                    if (fallbackText.isNotBlank() && (
                            error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                            error == SpeechRecognizer.ERROR_CLIENT
                        )
                    ) {
                        sessionCompleted = true
                        removeWatchdog()
                        cancelListening()
                        mainHandler.post {
                            onListeningStateChanged(false)
                            onResult(fallbackText)
                        }
                        return
                    }

                    sessionCompleted = true
                    removeWatchdog()
                    val langNow = Localization.Language.fromCode(languageProvider())
                    val message = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH ->
                            Localization.tr(langNow, "No speech recognized. Please try again.", "Δεν αναγνωρίστηκε ομιλία. Δοκιμάστε ξανά.")
                        SpeechRecognizer.ERROR_NETWORK ->
                            Localization.tr(langNow, "Network error during voice recognition.", "Σφάλμα σύνδεσης δικτύου κατά τη φωνητική αναγνώριση.")
                        SpeechRecognizer.ERROR_AUDIO ->
                            Localization.tr(langNow, "Microphone audio error.", "Σφάλμα μικροφώνου.")
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            Localization.tr(langNow, "No speech heard.", "Δεν ακούστηκε ομιλία.")
                        else ->
                            Localization.trFormat(langNow, "Voice recognition error (%1\$d)", "Σφάλμα φωνητικής αναγνώρισης (%1\$d)", error)
                    }
                    // Cleanly destroy recognizer on error to avoid leaked audio buffers
                    cancelListening()
                    mainHandler.post {
                        onListeningStateChanged(false)
                        onError(message)
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (sessionCompleted) return
                    sessionCompleted = true
                    removeWatchdog()
                    val langNow = Localization.Language.fromCode(languageProvider())
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()?.trim().orEmpty().ifBlank { latestPartialText.trim() }
                    // Cleanly release recognizer once results are obtained
                    cancelListening()
                    mainHandler.post {
                        onListeningStateChanged(false)
                        if (text.isNotBlank()) {
                            onResult(text)
                        } else {
                            onError(
                                Localization.tr(
                                    langNow,
                                    "No speech recognized. Please try again.",
                                    "Δεν αναγνωρίστηκε ομιλία. Δοκιμάστε ξανά."
                                )
                            )
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotBlank() && partial != latestPartialText) {
                        latestPartialText = partial
                        hasDetectedSpeech = true
                        schedulePostSpeechSilenceStop(3500L)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val localeTag = currentLang.bcp47Tag
            val promptText = Localization.tr(
                currentLang,
                "Speak your expense (e.g. \"15 euros supermarket\")",
                "Πείτε το έξοδο στα ελληνικά (π.χ. «πέντε σαράντα σούπερ μάρκετ»)"
            )
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, localeTag)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                putExtra(RecognizerIntent.EXTRA_PROMPT, promptText)
            }
            recognizer.startListening(intent)
        } catch (t: Throwable) {
            isStarting = false
            sessionCompleted = true
            removeWatchdog()
            Log.e(TAG, "Failed to start speech recognition", t)
            cancelListening()
            mainHandler.post {
                onListeningStateChanged(false)
                onError(
                    Localization.trFormat(
                        currentLang,
                        "Voice recognition could not start (%1\$s).",
                        "Η φωνητική αναγνώριση δεν μπόρεσε να ξεκινήσει (%1\$s).",
                        t.localizedMessage ?: Localization.tr(currentLang, "unavailable", "μη διαθέσιμη")
                    )
                )
            }
        }
    }

    fun stopListening() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        silenceStopRunnable?.let { mainHandler.removeCallbacks(it) }
        silenceStopRunnable = null
        isStarting = false
        try {
            speechRecognizer?.stopListening()
            if (!sessionCompleted) {
                schedulePostStopFallback(3000L)
            }
            mainHandler.post { onListeningStateChanged(false) }
        } catch (t: Throwable) {
            Log.w(TAG, "Error stopping speech recognition", t)
            cancelListening()
        }
    }

    fun cancelListening() {
        removeWatchdog()
        isStarting = false
        hasDetectedSpeech = false
        latestPartialText = ""
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (t: Throwable) {
            Log.w(TAG, "Error cancelling speech recognition", t)
        } finally {
            speechRecognizer = null
            mainHandler.post { onListeningStateChanged(false) }
        }
    }
}
