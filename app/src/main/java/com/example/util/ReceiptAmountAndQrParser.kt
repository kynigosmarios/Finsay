package com.example.util

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

internal data class InternalQrData(
    val amount: Double = 0.0,
    val merchantAfm: String = "",
    val timestamp: Long = 0L,
    val merchantName: String = ""
)

/**
 * Extracted helper responsible for receipt amount detection (OCR + spatial bounding boxes),
 * AADE QR parsing, AFM extraction, and receipt date parsing.
 */
internal object ReceiptAmountAndQrParser {

    private fun foldForOcr(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                'ά', 'Ά' -> sb.append('Α')
                'έ', 'Έ' -> sb.append('Ε')
                'ή', 'Ή' -> sb.append('Η')
                'ί', 'Ί', 'ΐ', 'ϊ', 'Ϊ' -> sb.append('Ι')
                'ό', 'Ό' -> sb.append('Ο')
                'ύ', 'Ύ', 'ΰ', 'ϋ', 'Ϋ' -> sb.append('Υ')
                'ώ', 'Ώ' -> sb.append('Ω')
                'ς' -> sb.append('Σ')
                'á', 'à', 'â', 'ä', 'ã', 'å', 'ă', 'ą', 'Á', 'À', 'Â', 'Ä', 'Ã', 'Å', 'Ă', 'Ą' -> sb.append('A')
                'é', 'è', 'ê', 'ë', 'ę', 'É', 'È', 'Ê', 'Ë', 'Ę' -> sb.append('E')
                'í', 'ì', 'î', 'ï', 'Í', 'Ì', 'Î', 'Ï' -> sb.append('I')
                'ó', 'ò', 'ô', 'ö', 'õ', 'ø', 'Ó', 'Ò', 'Ô', 'Ö', 'Õ', 'Ø' -> sb.append('O')
                'ú', 'ù', 'û', 'ü', 'Ú', 'Ù', 'Û', 'Ü' -> sb.append('U')
                'ñ', 'ń', 'Ñ', 'Ń' -> sb.append('N')
                'ç', 'ć', 'Ç', 'Ć' -> sb.append('C')
                'ș', 'ş', 'ś', 'Ș', 'Ş', 'Ś' -> sb.append('S')
                'ț', 'ţ', 'Ț', 'Ţ' -> sb.append('T')
                'ł', 'Ł' -> sb.append('L')
                'ź', 'ż', 'Ź', 'Ż' -> sb.append('Z')
                'ý', 'ÿ', 'Ý' -> sb.append('Y')
                'ß' -> sb.append("SS")
                else -> sb.append(ch.uppercaseChar())
            }
        }
        return sb.toString()
    }

    /**
     * Normalizes Latin-script homoglyphs produced when ML Kit Latin OCR reads uppercase Greek
     * fiscal receipt keywords (e.g. "TEAIKH AEIA" -> "ΤΕΛΙΚΗ ΑΞΙΑ", "EYNOAO" -> "ΣΥΝΟΛΟ",
     * "MEPIKO EYNOAO" -> "ΜΕΡΙΚΟ ΣΥΝΟΛΟ", "KAOAPH AEIA" -> "ΚΑΘΑΡΗ ΑΞΙΑ",
     * "METPHTA" -> "ΜΕΤΡΗΤΑ", "O.P.A."/"FPA" -> "ΦΠΑ").
     */
    internal fun normalizeGreekLatinHomoglyphs(foldedUpper: String): String {
        var s = foldedUpper
        // Multi-word fiscal labels first (order matters so MEPIKO EYNOAO becomes subtotal, not grand total)
        s = s.replace(
            Regex("""(?<![A-ZΑ-Ω])ME[PR]IK[O0]\s+[ESZCΣ][YVΥ][NMΝ][O0Ο][ALNΛ][O0Ο][NΝ]?(?![A-ZΑ-Ω])"""),
            "ΜΕΡΙΚΟ ΣΥΝΟΛΟ"
        )
        s = s.replace(
            Regex("""(?<![A-ZΑ-Ω])TE[ALΛ]IK[HNΗ]\s+[A4Α][EZIXΞ][I1Ι][A4Α](?![A-ZΑ-Ω])"""),
            "ΤΕΛΙΚΗ ΑΞΙΑ"
        )
        s = s.replace(
            Regex("""(?<![A-ZΑ-Ω])TE[ALΛ]IK[O0Ο]\s+[ESZCΣ][YVΥ][NMΝ][O0Ο][ALNΛ][O0Ο][NΝ]?(?![A-ZΑ-Ω])"""),
            "ΤΕΛΙΚΟ ΣΥΝΟΛΟ"
        )
        s = s.replace(
            Regex("""(?<![A-ZΑ-Ω])KA(?:O|Θ|TH)[A4Α][PRΡ][HNΗ]\s+[A4Α][EZIXΞ][I1Ι][A4Α](?![A-ZΑ-Ω])"""),
            "ΚΑΘΑΡΗ ΑΞΙΑ"
        )
        s = s.replace(
            Regex("""(?<![A-ZΑ-Ω])GENIK[O0]\s+[ESZCΣ][YVΥ][NMΝ][O0Ο][ALNΛ][O0Ο][NΝ]?(?![A-ZΑ-Ω])"""),
            "ΓΕΝΙΚΟ ΣΥΝΟΛΟ"
        )
        // Single-word Greek-Latin homoglyphs
        s = s.replace(
            Regex("""(?<![A-ZΑ-Ω])[ESZC][YV][NM][O0][ALN][O0][N]?(?![A-ZΑ-Ω])"""),
            "ΣΥΝΟΛΟ"
        )
        s = s.replace(
            Regex("""(?<![A-ZΑ-Ω])MET[PR][HNΗ]TA(?![A-ZΑ-Ω])"""),
            "ΜΕΤΡΗΤΑ"
        )
        s = s.replace(
            Regex("""(?<![A-ZΑ-Ω])(?:O\.P\.A\.?|F\.?P\.?A\.?|OPA(?=\s*(?:\d|%|€|:)))(?![A-ZΑ-Ω])"""),
            "ΦΠΑ"
        )
        s = s.replace(
            Regex("""(?<![A-ZΑ-Ω])HME[PR]OMHNIA(?![A-ZΑ-Ω])"""),
            "ΗΜΕΡΟΜΗΝΙΑ"
        )
        s = s.replace(
            Regex("""(?<![A-ZΑ-Ω])HME[PR]A(?![A-ZΑ-Ω])"""),
            "ΗΜΕΡΑ"
        )
        return s
    }

    private fun foldAndNormalizeForOcr(text: String): String =
        normalizeGreekLatinHomoglyphs(foldForOcr(text))

    // Legacy Greek + fuzzy OCR Synolo regex preserved 100% for backwards compatibility
    private val SYNOLO_REGEX = Regex(
        """(?iu)(?:(?:ΓΕΝΙΚ[ΟO0οό]|ΓΕΝ\.?|ΤΕΛΙΚ[ΟO0οό]|ΠΛΗΡΩΤΕ[ΟO0οό]|ΚΑΘΑΡ[ΟO0οό]|ΣΥΝΟΛΙΚ[ΗΟA0ηοa]|TOTAL|GRAND)\s+)?(?:[ΣςσSZE3C£Fsze]\s*[ΥυύΎΰϋYUVyuvúüýI1\u038E\u03CD\u03CE\u03C5]\s*[ΝνNVMHnvumh\u03BD]\s*[ΟοόΌO0QDo0\u03BF\u03CC]\s*[ΛλLAN^4/li1I|tdk\u03BB]\s*[ΟοόΌO0QDo0\u03BF\u03CC](?:[ΝνNvn\u03BD])?|(?:Σ[Υυ]νολικ[ήηόο]|Synolik[ho])\s*(?:Αξ[ίι]α|Ποσ[όο]|Axia|Poso)?|TOTAL|T\s*O\s*T\s*A\s*L|AMOUNT\s*DUE)"""
    )

    // Tier 1 (explicit payable / grand total across EL, EN, DE, FR, ES, IT, NL, PL, PT, RO)
    private val STRONG_GRAND_TOTAL_REGEX = Regex(
        """(?:^|[^A-ZΑ-Ω0-9])(ΓΕΝΙΚΟ\s+ΣΥΝΟΛΟ|ΤΕΛΙΚΟ\s+ΣΥΝΟΛΟ|ΤΕΛΙΚΗ\s+ΑΞΙΑ|ΠΛΗΡΩΤΕΟ(?:\s+ΠΟΣΟ)?|ΣΥΝΟΛΟ\s+ΠΛΗΡΩΜΗΣ|GRAND\s+TOTAL|AMOUNT\s+DUE|BALANCE\s+DUE|TOTAL\s+DUE|TOTAL\s+TO\s+PAY|TO\s+PAY|TOTAL\s+PAID|TOTAL\s+CHARGED|GESAMTBETRAG|ZU\s+ZAHLEN|ENDGULTIGER\s+BETRAG|ENDSUMME|TOTAL\s+TTC|MONTANT\s+TOTAL|NET\s+A\s+PAYER|TOTAL\s+A\s+PAYER|A\s+PAYER|IMPORTE\s+TOTAL|TOTAL\s+A\s+PAGAR|A\s+PAGAR|TOTALE\s+COMPLESSIVO|IMPORTO\s+DOVUTO|IMPORTO\s+TOTALE|TOTALE\s+EUR(?:O)?|TOTAAL\s+TE\s+BETALEN|TE\s+BETALEN|DO\s+ZAPLATY|SUMA\s+PLN|TOTAL\s+DE\s+PLATA|DE\s+PLATA)(?=$|[^A-ZΑ-Ω0-9])"""
    )

    // Tier 2 (standard total across all 10 languages)
    private val STANDARD_TOTAL_REGEX = Regex(
        """(?:^|[^A-ZΑ-Ω0-9])(ΣΥΝΟΛΟ|ΣΥΝΟΛΟΝ|SUMME|GESAMT|TOTAL|TOTALE|TOTAAL|SUMA|RAZEM|MONTANT|IMPORTE)(?=$|[^A-ZΑ-Ω0-9])"""
    )

    // Payment confirmation lines used for corroboration (+40 bonus when matching a total candidate)
    private val PAYMENT_CORROBORATION_REGEX = Regex(
        """(?:^|[^A-ZΑ-Ω0-9])(VISA|MASTERCARD|MAESTRO|AMEX|AMERICAN\s+EXPRESS|CONTACTLESS|EFTPOS|EC-KARTE|GIROCARD|CARTE\s+BANCAIRE|CB|BANCOMAT|BLIK|APPLE\s+PAY|GOOGLE\s+PAY|ΚΑΡΤΑ|CARD|DEBIT|CREDIT|PIN\s+VERIFIED)(?=$|[^A-ZΑ-Ω0-9])"""
    )

    // Strict negative / disqualifier patterns (never Grand Total)
    private val SUBTOTAL_OR_NET_REGEX = Regex(
        """(?:^|[^A-ZΑ-Ω0-9])(SUB[\s-]*TOTAL|SUBTOTALE|SUBTOTAAL|SOUS[\s-]*TOTAL|ZWISCHENSUMME|ΥΠΟΣΥΝΟΛΟ|ΜΕΡΙΚΟ\s+ΣΥΝΟΛΟ|PODSUMA|ΚΑΘΑΡΗ\s+ΑΞΙΑ|NET\s+AMOUNT|NETTO|TOTAL\s+HT|MONTANT\s+HT|EXCL\.?\s*VAT|EX\.?\s*VAT)(?=$|[^A-ZΑ-Ω0-9])"""
    )

    private val CHANGE_ONLY_REGEX = Regex(
        """(?:^|[^A-ZΑ-Ω0-9])(ΡΕΣΤΑ|RESTA|CHANGE|RUCKGELD|RENDU|MONNAIE|CAMBIO|RESTO|WISSELGELD|RESZTA|REST\s+DE\s+PLATA|REST\s*:)(?=$|[^A-ZΑ-Ω0-9])"""
    )

    private val CASH_TENDER_REGEX = Regex(
        """(?:^|[^A-ZΑ-Ω0-9])(ΜΕΤΡΗΤΑ|METRHTA|METPHTA|CASH|BARZAHLUNG|BAR\s+EUR|ESPECES|EFECTIVO|CONTANTI|GOTOWKA|NUMERAR)(?=$|[^A-ZΑ-Ω0-9])"""
    )

    private val CHANGE_OR_TENDER_REGEX = Regex(
        """(?:^|[^A-ZΑ-Ω0-9])(ΡΕΣΤΑ|RESTA|CHANGE|RUCKGELD|RENDU|MONNAIE|CAMBIO|RESTO|WISSELGELD|RESZTA|REST\s+DE\s+PLATA|REST\s*:|ΜΕΤΡΗΤΑ|METRHTA|METPHTA|CASH|BARZAHLUNG|BAR\s+EUR|ESPECES|EFECTIVO|CONTANTI|GOTOWKA|NUMERAR)(?=$|[^A-ZΑ-Ω0-9])"""
    )

    private val TAX_ONLY_REGEX = Regex(
        """(?:^|[^A-ZΑ-Ω0-9])(Φ\.?Π\.?Α\.?|VAT|SALES\s+TAX|TAX|MWST\.?|TVA|IVA|BTW|PTU|UST|IMPUESTO|PODATEK|IMPOSTA)(?=$|[^A-ZΑ-Ω0-9])"""
    )

    private val TAX_INCLUSIVE_HINT_REGEX = Regex(
        """(?:^|[^A-ZΑ-Ω0-9])(TTC|INCL\.?|INKL\.?|BRUTTO|COMPLESSIVO|A\s+PAGAR|DE\s+PLATA|DO\s+ZAPLATY|TE\s+BETALEN|DUE|ZU\s+ZAHLEN)(?=$|[^A-ZΑ-Ω0-9])"""
    )

    private val NON_TOTAL_NOISE_REGEX = Regex(
        """(?:^|[^A-ZΑ-Ω0-9])(ΕΞΟΙΚΟΝΟΜ|EXOIKONOM|ΕΚΠΤΩΣ|EKPTWS|ΟΦΕΛΟΣ|OFELOS|ΚΕΡΔΟΣ|KERDOS|SAVING|YOU\s+SAVED|DISCOUNT|RABATT|REMISE|DESCUENTO|SCONTO|KORTING|RABAT|REDUCERE|COUPON|LOYALTY|POINTS|ΠΟΝΤ|ΤΕΜΑΧΙ|TEMAXI|ITEMS|QTY|PCS|ARTIKEL|ARTICLES|ΑΦΜ|Α\.Φ\.Μ|TIN|NIF|CIF|NIP|CUI|UID|SIRET|KVK|IBAN|TEL|FAX|\*{4})(?=$|[^A-ZΑ-Ω0-9])"""
    )

    // Multi-format & multi-currency price regex:
    // Matches 12,50 | 12.50 | 1.250,50 | 1,250.50 | 1 250,50 | $12.49 | £18.50 | 47,98 EUR | 125,40 PLN | 89,90 LEI
    private val PRICE_REGEX = Regex(
        """(?:[€$£¥₹₺]\s*)?(?<![0-9.,])([0-9]{1,3}(?:[.,\u00A0 ][0-9]{3})+[.,][0-9]{2}|[0-9]{1,6}[.,][0-9]{2})(?![0-9])(?:\s*(?:€|EUR|USD|GBP|PLN|Z[ŁL]|RON|LEI|CHF|KR|FT|KČ|\$|£))?""",
        RegexOption.IGNORE_CASE
    )

    private val CURRENCY_HINT_REGEX = Regex(
        """(?:[€$£¥₹₺]|\b(?:EUR|USD|GBP|PLN|Z[ŁL]|RON|LEI|CHF|ΕΥΡΩ)\b)""",
        RegexOption.IGNORE_CASE
    )

    private fun isDisqualifiedTotalLine(foldedUpper: String): Boolean {
        val norm = normalizeGreekLatinHomoglyphs(foldedUpper)
        if (SUBTOTAL_OR_NET_REGEX.containsMatchIn(norm)) return true
        if (CHANGE_OR_TENDER_REGEX.containsMatchIn(norm)) return true
        if (NON_TOTAL_NOISE_REGEX.containsMatchIn(norm)) return true
        // Disqualify standalone tax lines (e.g. "SALES TAX 1.04", "VAT 20% 2.15", "MwSt 19% 3.20", "O.P.A. 0,00"),
        // but preserve tax-inclusive grand totals (e.g. "TOTAL TTC 34.50", "TOTAL INCL. VAT 25.00").
        if (TAX_ONLY_REGEX.containsMatchIn(norm)) {
            val hasExplicitGrandTotal = STRONG_GRAND_TOTAL_REGEX.containsMatchIn(norm) ||
                (STANDARD_TOTAL_REGEX.containsMatchIn(norm) && TAX_INCLUSIVE_HINT_REGEX.containsMatchIn(norm))
            if (!hasExplicitGrandTotal) return true
        }
        return false
    }

    /**
     * Returns the character index immediately after a recognized Grand Total label on [line],
     * along with its confidence tier score (140 = Tier 1 strong payable, 115 = Tier 2 standard/fuzzy),
     * or null if [line] is not a valid Grand Total label.
     */
    private fun findTotalLabelMatch(line: String): Pair<Int, Int>? {
        val folded = foldAndNormalizeForOcr(line)
        if (isDisqualifiedTotalLine(folded)) return null

        // Check Tier 1 international + Greek-homoglyph strong labels first
        val strongMatch = STRONG_GRAND_TOTAL_REGEX.find(folded)
        if (strongMatch != null) {
            val endIdx = strongMatch.range.last + 1
            if (!hasIgnoredModifierAfter(folded, endIdx)) {
                return Pair(endIdx.coerceAtMost(line.length), 140)
            }
        }

        // Check Greek + fuzzy Synolo regex (preserved from proven Greek engine)
        val synoloEnd = findSynoloMatchEnd(line)
        if (synoloEnd != null) {
            val tier = if (folded.contains("ΓΕΝΙΚ") || folded.contains("ΠΛΗΡΩΤ") || folded.contains("ΤΕΛΙΚ")) 140 else 115
            return Pair(synoloEnd, tier)
        }

        // Check Tier 2 international standard total labels (ΣΥΝΟΛΟ, SUMME, TOTALE, TOTAAL, SUMA, RAZEM, etc.)
        val stdMatch = STANDARD_TOTAL_REGEX.find(folded)
        if (stdMatch != null) {
            val endIdx = stdMatch.range.last + 1
            if (!hasIgnoredModifierAfter(folded, endIdx)) {
                return Pair(endIdx.coerceAtMost(line.length), 115)
            }
        }

        return null
    }

    private fun hasIgnoredModifierAfter(foldedLine: String, startIdx: Int): Boolean {
        val after = if (startIdx < foldedLine.length) foldedLine.substring(startIdx).trim() else ""
        if (after.isEmpty()) return false
        return after.startsWith("ΤΕΜΑΧΙ") ||
            after.startsWith("ΤΕΜ") ||
            after.startsWith("TEMAXI") ||
            after.startsWith("TEM") ||
            after.startsWith("ΕΙΔΩΝ") ||
            after.startsWith("EIDWN") ||
            after.startsWith("ΠΟΣΟΤ") ||
            after.startsWith("POSOT") ||
            after.startsWith("ITEMS") ||
            after.startsWith("QTY") ||
            after.startsWith("PCS") ||
            after.startsWith("HT") ||
            after.startsWith("VAT") ||
            after.startsWith("TAX") ||
            after.startsWith("SAVING") ||
            after.startsWith("DISCOUNT") ||
            after.contains("ΕΞΟΙΚΟΝΟΜ") ||
            after.contains("ΕΚΠΤΩΣ") ||
            after.contains("ΟΦΕΛΟΣ") ||
            after.contains("ΚΕΡΔΟΣ")
    }

    fun findSynoloMatchEnd(line: String): Int? {
        val folded = foldAndNormalizeForOcr(line)
        if (isDisqualifiedTotalLine(folded)) return null

        val match = SYNOLO_REGEX.find(line)
        if (match != null) {
            val after = line.substring(match.range.last + 1).trim()
            val normAfter = foldAndNormalizeForOcr(after)
            if (hasIgnoredModifierAfter(normAfter, 0)) return null
            return match.range.last + 1
        }

        val words = line.split(Regex("\\s+"))
        var currIdx = 0
        for (w in words) {
            val start = line.indexOf(w, currIdx)
            val cleaned = foldForOcr(w).replace(Regex("[^A-ZΑ-Ω0-9]"), "")
            if (cleaned.length in 5..8 && isFuzzySynolo(cleaned)) {
                val after = if (start >= 0) line.substring(start + w.length).trim() else ""
                val normAfter = foldAndNormalizeForOcr(after)
                if (!hasIgnoredModifierAfter(normAfter, 0)) {
                    return if (start >= 0) start + w.length else line.length
                }
            }
            if (start >= 0) currIdx = start + w.length
        }
        return null
    }

    private fun isFuzzySynolo(word: String): Boolean {
        val targets = listOf(
            "ΣΥΝΟΛΟ", "ΣΥΝΟΛΟΝ", "EYNOAO", "ZYNOAO", "SYNOAO", "SYNOLO", "TOTAL", "ΣΥΝΟΑΟ",
            "EYNONO", "ZYNONO", "CYNONO", "CYNOAO", "SYNONO", "EYNOLO", "ZYNOLO",
            "EVVOLO", "ZVVOLO", "EVVOIO", "ZVVOIO", "SVVOLO", "EUVODO", "EVNOLO", "ZVNOLO",
            "ZVVOTO", "EVVOTO", "ZUVOTO", "EUVOTO", "ZUVODO", "ΣΥΝΟΛΙΚΗ", "SYNOLIKH"
        )
        return targets.any { levenshteinDistance(word, it) <= 1 }
    }

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }
        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j
        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
            }
        }
        return dp[s1.length][s2.length]
    }

    fun extractTotalAmount(lines: List<String>, visionText: Text? = null): Double {
        if (lines.isEmpty() && visionText == null) return 0.0

        // Collect card/payment confirmation amounts and cash tender amounts for corroboration/fallback
        val paymentAmounts = mutableListOf<Double>()
        val tenderAmounts = mutableListOf<Double>()
        var hasPositiveChangeLine = false
        for (line in lines) {
            val folded = foldAndNormalizeForOcr(line)
            if (CHANGE_ONLY_REGEX.containsMatchIn(folded)) {
                val changeAmt = PRICE_REGEX.findAll(line)
                    .mapNotNull { parseGreekPrice(it.groupValues[1]) }
                    .maxOrNull() ?: 0.0
                if (changeAmt > 0.0) hasPositiveChangeLine = true
            }
            if (PAYMENT_CORROBORATION_REGEX.containsMatchIn(folded) &&
                !CHANGE_OR_TENDER_REGEX.containsMatchIn(folded)
            ) {
                for (m in PRICE_REGEX.findAll(line)) {
                    val amt = parseGreekPrice(m.groupValues[1])
                    if (amt != null && amt in 0.01..999_999.99) {
                        paymentAmounts.add(amt)
                    }
                }
            } else if (CASH_TENDER_REGEX.containsMatchIn(folded) &&
                !CHANGE_ONLY_REGEX.containsMatchIn(folded)
            ) {
                for (m in PRICE_REGEX.findAll(line)) {
                    val amt = parseGreekPrice(m.groupValues[1])
                    if (amt != null && amt in 0.01..999_999.99) {
                        tenderAmounts.add(amt)
                    }
                }
            }
        }

        data class TotalCandidate(
            val amount: Double,
            val score: Int,
            val lineIndex: Int
        )

        val candidates = mutableListOf<TotalCandidate>()
        val totalLines = lines.size.coerceAtLeast(1)

        for (i in lines.indices) {
            val line = lines[i]
            val (matchEnd, baseTierScore) = findTotalLabelMatch(line) ?: continue

            val positionBonus = ((i.toDouble() / totalLines.toDouble()) * 20.0).toInt()
            val textToRight = if (matchEnd < line.length) line.substring(matchEnd).trim() else ""

            if (textToRight.isNotBlank()) {
                val matches = PRICE_REGEX.findAll(textToRight).toList()
                if (matches.isNotEmpty()) {
                    // Use last price on the line (handles VAT summary tables like "ΣΥΝΟΛΟ 38,69 9,29 47,98")
                    val lastMatch = matches.last()
                    val parsed = parseGreekPrice(lastMatch.groupValues[1])
                    if (parsed != null && parsed in 0.01..999_999.99) {
                        var score = baseTierScore + positionBonus + 25 // inline match bonus
                        if (CURRENCY_HINT_REGEX.containsMatchIn(lastMatch.value) || CURRENCY_HINT_REGEX.containsMatchIn(line)) {
                            score += 10
                        }
                        if (paymentAmounts.any { kotlin.math.abs(it - parsed) < 0.015 }) {
                            score += 40
                        }
                        candidates.add(TotalCandidate(parsed, score, i))
                        continue
                    }
                }
            }

            // If no price inline on the same line, check spatially via ML Kit bounding boxes first
            if (visionText != null) {
                val spatialAmount = findPriceToTheRightSpatially(visionText)
                if (spatialAmount != null && spatialAmount in 0.01..999_999.99) {
                    var score = baseTierScore + positionBonus + 20
                    if (paymentAmounts.any { kotlin.math.abs(it - spatialAmount) < 0.015 }) {
                        score += 40
                    }
                    candidates.add(TotalCandidate(spatialAmount, score, i))
                    continue
                }
            }

            // Look ahead 1..8 lines (common when thermal OCR splits label and price onto separate lines)
            for (offset in 1..8) {
                if (i + offset >= lines.size) break
                val candidateLine = lines[i + offset].trim()
                if (candidateLine.replace(Regex("[-=_*]"), "").isBlank()) continue
                val foldedCand = foldAndNormalizeForOcr(candidateLine)
                if (CHANGE_OR_TENDER_REGEX.containsMatchIn(foldedCand) ||
                    SUBTOTAL_OR_NET_REGEX.containsMatchIn(foldedCand) ||
                    NON_TOTAL_NOISE_REGEX.containsMatchIn(foldedCand)
                ) {
                    continue
                }
                val nextMatches = PRICE_REGEX.findAll(candidateLine).toList()
                if (nextMatches.isNotEmpty()) {
                    val lastMatch = nextMatches.last()
                    val parsed = parseGreekPrice(lastMatch.groupValues[1])
                    if (parsed != null && parsed in 0.01..999_999.99) {
                        var score = baseTierScore + positionBonus - (offset * 3)
                        if (CURRENCY_HINT_REGEX.containsMatchIn(lastMatch.value)) score += 8
                        if (paymentAmounts.any { kotlin.math.abs(it - parsed) < 0.015 }) score += 40
                        candidates.add(TotalCandidate(parsed, score, i))
                        break
                    }
                }
            }
        }

        if (candidates.isNotEmpty()) {
            val best = candidates.maxWith(compareBy<TotalCandidate> { it.score }.thenBy { it.lineIndex })
            return best.amount
        }

        if (visionText != null) {
            val spatialAmount = findPriceToTheRightSpatially(visionText)
            if (spatialAmount != null && spatialAmount > 0.0) return spatialAmount
        }

        // Safe fallback when Greek/international total labels are heavily garbled by OCR:
        // scan valid 2-decimal monetary values excluding VAT/percentage/AFM/date/change noise.
        return extractFallbackAmount(lines, paymentAmounts, tenderAmounts, hasPositiveChangeLine)
    }

    private fun extractFallbackAmount(
        lines: List<String>,
        paymentAmounts: List<Double>,
        tenderAmounts: List<Double>,
        hasPositiveChangeLine: Boolean
    ): Double {
        if (lines.isEmpty()) return 0.0

        data class FallbackCandidate(
            val amount: Double,
            val score: Int,
            val lineIndex: Int
        )

        val fallbackCandidates = mutableListOf<FallbackCandidate>()
        val totalLines = lines.size.coerceAtLeast(1)

        for (i in lines.indices) {
            val line = lines[i]
            val folded = foldAndNormalizeForOcr(line)

            // Skip tax, percentage, AFM/ID/discount, and change lines
            if (TAX_ONLY_REGEX.containsMatchIn(folded) ||
                NON_TOTAL_NOISE_REGEX.containsMatchIn(folded) ||
                CHANGE_ONLY_REGEX.containsMatchIn(folded) ||
                line.contains('%')
            ) {
                continue
            }

            val isCashTenderLine = CASH_TENDER_REGEX.containsMatchIn(folded)
            if (isCashTenderLine && hasPositiveChangeLine) {
                // Cash tendered exceeds actual total when change > 0
                continue
            }

            val isSubtotalLine = SUBTOTAL_OR_NET_REGEX.containsMatchIn(folded)
            val matches = PRICE_REGEX.findAll(line).toList()
            if (matches.isEmpty()) continue

            val lastMatch = matches.last()
            val parsed = parseGreekPrice(lastMatch.groupValues[1]) ?: continue
            if (parsed !in 0.01..99_999.99) continue

            var score = 0
            val hasCurrency = CURRENCY_HINT_REGEX.containsMatchIn(lastMatch.value) ||
                CURRENCY_HINT_REGEX.containsMatchIn(line)
            val matchesPayment = paymentAmounts.any { kotlin.math.abs(it - parsed) < 0.015 }
            val matchesTender = !isCashTenderLine && tenderAmounts.any { kotlin.math.abs(it - parsed) < 0.015 }
            val hasStrongTotalCue = hasCurrency || matchesPayment || matchesTender || isCashTenderLine
            if (!hasStrongTotalCue) continue

            if (hasCurrency) score += 35
            if (i >= totalLines / 2) score += 20
            if (i >= (totalLines * 7) / 10) score += 15
            if (matchesPayment) score += 50
            if (matchesTender) score += 30
            if (isSubtotalLine) score -= 15
            if (isCashTenderLine) score -= 5

            fallbackCandidates.add(FallbackCandidate(parsed, score, i))
        }

        if (fallbackCandidates.isEmpty()) return 0.0

        val best = fallbackCandidates.maxWith(
            compareBy<FallbackCandidate> { it.score }
                .thenBy { it.amount }
                .thenBy { it.lineIndex }
        )
        return best.amount
    }

    private fun findPriceToTheRightSpatially(visionText: Text): Double? {
        data class PriceCandidate(val amount: Double, val rect: android.graphics.Rect)
        val allPrices = mutableListOf<PriceCandidate>()

        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val foldedLine = foldAndNormalizeForOcr(line.text)
                if (CHANGE_OR_TENDER_REGEX.containsMatchIn(foldedLine) ||
                    SUBTOTAL_OR_NET_REGEX.containsMatchIn(foldedLine)
                ) {
                    continue
                }

                for (element in line.elements) {
                    val box = element.boundingBox ?: continue
                    for (match in PRICE_REGEX.findAll(element.text)) {
                        val amt = parseGreekPrice(match.groupValues[1])
                        if (amt != null && amt in 0.01..999_999.99) {
                            allPrices.add(PriceCandidate(amt, box))
                        }
                    }
                }

                val lineBox = line.boundingBox
                if (lineBox != null) {
                    for (match in PRICE_REGEX.findAll(line.text)) {
                        val amt = parseGreekPrice(match.groupValues[1])
                        if (amt != null && amt in 0.01..999_999.99) {
                            allPrices.add(PriceCandidate(amt, lineBox))
                        }
                    }
                }
            }
        }

        if (allPrices.isEmpty()) return null

        var bestAmount: Double? = null
        var bestScore = Int.MIN_VALUE

        for (block in visionText.textBlocks.reversed()) {
            for (line in block.lines.reversed()) {
                val (matchEnd, tierScore) = findTotalLabelMatch(line.text) ?: continue
                val lineBox = line.boundingBox ?: continue
                val lineCenterY = lineBox.centerY()

                val textToRight = if (matchEnd < line.text.length) line.text.substring(matchEnd).trim() else ""
                if (textToRight.isNotBlank()) {
                    val inlineMatches = PRICE_REGEX.findAll(textToRight).toList()
                    if (inlineMatches.isNotEmpty()) {
                        val parsed = parseGreekPrice(inlineMatches.last().groupValues[1])
                        if (parsed != null && parsed in 0.01..999_999.99) {
                            val score = tierScore + 30
                            if (score > bestScore) {
                                bestScore = score
                                bestAmount = parsed
                            }
                            continue
                        }
                    }
                }

                val lineToleranceY = (lineBox.height() * 6.0).toInt().coerceIn(80, 500)
                val matchingPrices = allPrices.filter { cand ->
                    cand.rect.centerX() > lineBox.left &&
                        kotlin.math.abs(cand.rect.centerY() - lineCenterY) <= lineToleranceY
                }

                if (matchingPrices.isNotEmpty()) {
                    val closest = matchingPrices.minByOrNull { kotlin.math.abs(it.rect.centerY() - lineCenterY) }
                    if (closest != null && closest.amount > 0.0) {
                        val yPenalty = (kotlin.math.abs(closest.rect.centerY() - lineCenterY) / 25).coerceAtMost(20)
                        val score = tierScore + 20 - yPenalty
                        if (score > bestScore) {
                            bestScore = score
                            bestAmount = closest.amount
                        }
                    }
                }
            }
        }
        return bestAmount
    }

    fun parseGreekPrice(raw: String): Double? {
        val cleaned = raw
            .replace(Regex("""(?i)(?:EUR|USD|GBP|PLN|Z[ŁL]|RON|LEI|CHF|ΕΥΡΩ|KR|FT|KČ)"""), "")
            .replace(Regex("""[€$£¥₹₺:\s\u00A0]"""), "")
            .trim()

        if (cleaned.isBlank()) return null

        if (cleaned.contains(".") && cleaned.contains(",")) {
            return if (cleaned.lastIndexOf(",") > cleaned.lastIndexOf(".")) {
                cleaned.replace(".", "").replace(",", ".").toDoubleOrNull()
            } else {
                cleaned.replace(",", "").toDoubleOrNull()
            }
        }

        if (cleaned.contains(",")) {
            val parts = cleaned.split(",")
            return if (parts.size == 2 && parts[1].length == 2) {
                cleaned.replace(",", ".").toDoubleOrNull()
            } else if (parts.size >= 2 && parts.drop(1).all { it.length == 3 }) {
                cleaned.replace(",", "").toDoubleOrNull()
            } else {
                cleaned.replace(",", ".").toDoubleOrNull()
            }
        }

        return cleaned.toDoubleOrNull()
    }

    fun extractAfm(text: String): String {
        val afmRegex = Regex("""(?i)(?:ΑΦΜ|Α\.Φ\.Μ\.?|TIN|VAT)[:\s]*([0-9]{9})""")
        val match = afmRegex.find(text)
        return match?.groupValues?.get(1) ?: ""
    }

    fun extractDate(text: String, nowMillis: Long = System.currentTimeMillis()): Long? {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val maxAllowedYear = nowCal.get(Calendar.YEAR) + 1
        val maxAllowedMillis = Calendar.getInstance().apply {
            set(Calendar.YEAR, maxAllowedYear)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 31)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        fun validateAndBuild(year: Int, month: Int, day: Int): Long? {
            if (year !in 2018..maxAllowedYear || month !in 1..12 || day !in 1..31) return null
            val cal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, 1)
                val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                if (day > maxDay) return null
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val millis = cal.timeInMillis
            return if (millis <= maxAllowedMillis) millis else null
        }

        // 1. ISO format: YYYY-MM-DD / YYYY/MM/DD / YYYY.MM.DD
        val isoMatcher = Pattern.compile("""(?<!\d)(20[1-3][0-9])[/.\-](0?[1-9]|1[0-2])[/.\-]([0-3]?[0-9])(?!\d)""").matcher(text)
        while (isoMatcher.find()) {
            val year = isoMatcher.group(1)?.toIntOrNull() ?: continue
            val month = isoMatcher.group(2)?.toIntOrNull() ?: continue
            val day = isoMatcher.group(3)?.toIntOrNull() ?: continue
            validateAndBuild(year, month, day)?.let { return it }
        }

        // 2. DD/MM/YYYY, DD.MM.YYYY, DD-MM-YYYY (and MM/DD/YYYY when unambiguous or US receipt cues present)
        val isLikelyUsReceipt = text.contains("$") ||
            Regex("""(?i)\b(?:USD|SALES\s+TAX|WALMART|TARGET|TRADER\s+JOE|WHOLE\s+FOODS|WALGREENS|CVS)\b""").containsMatchIn(text)

        val dmyPatterns = listOf(
            Pattern.compile("""(?<!\d)([0-3]?[0-9])[/.\-]([0-3]?[0-9])[/.\-](20[1-3][0-9])(?!\d)"""),
            Pattern.compile("""(?<!\d)([0-3]?[0-9])[/.\-]([0-3]?[0-9])[/.\-]([1-3][0-9])(?!\d)""")
        )

        for (pattern in dmyPatterns) {
            val matcher = pattern.matcher(text)
            while (matcher.find()) {
                val first = matcher.group(1)?.toIntOrNull() ?: continue
                val second = matcher.group(2)?.toIntOrNull() ?: continue
                var year = matcher.group(3)?.toIntOrNull() ?: continue
                if (year < 100) year += 2000

                val ts = when {
                    // Unambiguous MM/DD/YYYY (second > 12)
                    first in 1..12 && second in 13..31 -> validateAndBuild(year, first, second)
                    // Unambiguous DD/MM/YYYY (first > 12)
                    first in 13..31 && second in 1..12 -> validateAndBuild(year, second, first)
                    // Both <= 12: use US MM/DD if US receipt cues present, else standard international DD/MM
                    first in 1..12 && second in 1..12 -> {
                        if (isLikelyUsReceipt) validateAndBuild(year, first, second)
                        else validateAndBuild(year, second, first)
                    }
                    else -> null
                }
                if (ts != null) return ts
            }
        }

        // 3. Textual month fallback (e.g. "29 Nov 2025", "Nov 29, 2025")
        val textDate = VoiceDateExtractor.extract(text, nowMillis)
        if (textDate.hasExplicitDate && textDate.timestamp <= maxAllowedMillis) {
            return textDate.timestamp
        }

        return null
    }

    private val aadeHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .callTimeout(4500, TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val ALLOWED_QR_HOSTS = listOf(
        "aade.gr",
        "epsilonnet.gr",
        "softone.gr",
        "entersoft.gr",
        "impact.gr",
        "elorus.com",
        "oxygen.gr",
        "simply.gr",
        "timologiera.gr",
        "myinvoice.gr",
        "einvoicing.gr",
        "yodiwo.com"
    )

    private fun isAllowedAadeOrInvoiceHost(host: String?): Boolean {
        val h = host?.trim()?.lowercase(Locale.ROOT) ?: return false
        return ALLOWED_QR_HOSTS.any { allowed -> h == allowed || h.endsWith(".$allowed") }
    }

    private fun isLikelyAadeQrValue(raw: String): Boolean {
        val lower = raw.lowercase(Locale.ROOT)
        return lower.contains("aade.gr") ||
            lower.contains("tameiakes") ||
            lower.contains("mydata") ||
            lower.contains("timologio") ||
            lower.contains("einvoic") ||
            lower.contains("esend") ||
            lower.startsWith("http://") ||
            lower.startsWith("https://")
    }

    /**
     * Extracts the best QR code from a receipt bitmap using QR-focused ML Kit scanning:
     * 1) full image, 2) bottom 50% crop, 3) 2x upscaled bottom 50% crop for small thermal QRs.
     */
    suspend fun extractBestQrCode(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        val scanner = BarcodeScanning.getClient(options)

        suspend fun scanBmp(bmp: Bitmap): String? {
            return try {
                val barcodes = scanner.process(InputImage.fromBitmap(bmp, 0)).await()
                val candidates = barcodes.mapNotNull { it.rawValue?.trim() }.filter { it.isNotBlank() }
                candidates.firstOrNull { isLikelyAadeQrValue(it) } ?: candidates.firstOrNull()
            } catch (e: MlKitException) {
                if (BuildConfig.DEBUG) {
                    Log.d("ReceiptQrScan", "stage=qr mlkitErrorCode=${e.errorCode} ex=${e.javaClass.simpleName}")
                }
                null
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    Log.d("ReceiptQrScan", "stage=qr ex=${e.javaClass.simpleName}")
                }
                null
            }
        }

        try {
            val fullMatch = scanBmp(bitmap)
            if (!fullMatch.isNullOrBlank()) return@withContext fullMatch

            if (bitmap.height > 400) {
                var bottomCrop: Bitmap? = null
                var scaled: Bitmap? = null
                try {
                    val cropY = (bitmap.height * 0.50).toInt().coerceIn(0, bitmap.height - 1)
                    val cropH = (bitmap.height - cropY).coerceAtLeast(1)
                    bottomCrop = Bitmap.createBitmap(bitmap, 0, cropY, bitmap.width, cropH)
                    val bottomMatch = scanBmp(bottomCrop)
                    if (!bottomMatch.isNullOrBlank()) return@withContext bottomMatch

                    // Upscale small/low-res bottom crops so ML Kit can lock onto dense AADE QR modules
                    if (bottomCrop.width < 1200 && bottomCrop.height < 1200) {
                        scaled = Bitmap.createScaledBitmap(
                            bottomCrop,
                            (bottomCrop.width * 2).coerceAtMost(2000),
                            (bottomCrop.height * 2).coerceAtMost(2000),
                            true
                        )
                        val scaledMatch = scanBmp(scaled)
                        if (!scaledMatch.isNullOrBlank()) return@withContext scaledMatch
                    }
                } catch (_: Exception) {
                } finally {
                    if (scaled != null && scaled !== bottomCrop && !scaled.isRecycled) {
                        scaled.recycle()
                    }
                    if (bottomCrop != null && bottomCrop !== bitmap && !bottomCrop.isRecycled) {
                        bottomCrop.recycle()
                    }
                }
            }
            null
        } finally {
            try {
                scanner.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun safeUrlDecode(value: String): String {
        return try {
            URLDecoder.decode(value, "UTF-8").trim()
        } catch (_: Exception) {
            value.trim()
        }
    }

    private fun parseQrDateString(rawDate: String): Long {
        val cleaned = rawDate.trim()
        val digitsOnly = cleaned.replace(Regex("[^0-9]"), "")
        if (digitsOnly.length >= 8) {
            val ymd = digitsOnly.take(8)
            val year = ymd.substring(0, 4).toIntOrNull()
            val month = ymd.substring(4, 6).toIntOrNull()
            val day = ymd.substring(6, 8).toIntOrNull()
            if (year != null && year in 2020..2035 && month != null && month in 1..12 && day != null && day in 1..31) {
                try {
                    val sdf = SimpleDateFormat("yyyyMMdd", Locale.ROOT)
                    return sdf.parse(ymd)?.time ?: 0L
                } catch (_: Exception) {}
            }
        }
        return extractDate(cleaned) ?: 0L
    }

    fun parseAadeQrInternal(qrText: String): InternalQrData {
        var amount = 0.0
        var merchantAfm = ""
        var timestamp = 0L
        var merchantName = ""

        val trimmed = qrText.trim()
        if (trimmed.isBlank()) return InternalQrData()

        // 1. Named query/key-value parameters
        val amountRegex = Regex(
            "(?:^|[?&;|,\\s])(?:amount|poso|total|totalValue|totalAmount|gross|grossValue|sum|val|tot|price|payable|t|a)=([0-9]+(?:[.,][0-9]{1,2})?)",
            RegexOption.IGNORE_CASE
        )
        amountRegex.find(trimmed)?.let { m ->
            val parsed = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.0
            if (parsed in 0.01..99999.0) amount = parsed
        }

        val afmRegex = Regex(
            "(?:^|[?&;|,\\s])(?:tin|afm|vat|issuerVat|issuerTin|sellerVat|vatNumber)=([0-9]{9})(?:[^0-9]|$)",
            RegexOption.IGNORE_CASE
        )
        afmRegex.find(trimmed)?.let { m ->
            merchantAfm = m.groupValues[1]
        }

        val nameRegex = Regex(
            "(?:^|[?&;|])(?:issuerName|issuer_name|sellerName|seller|merchantName|merchant|companyName|company|storeName|store|brand|eponymia|vendor|name)=([^&;|]+)",
            RegexOption.IGNORE_CASE
        )
        nameRegex.find(trimmed)?.let { m ->
            val decoded = safeUrlDecode(m.groupValues[1])
            if (decoded.length >= 2 && decoded.any { it.isLetter() }) {
                merchantName = decoded.take(60)
            }
        }

        val dateRegex = Regex(
            "(?:^|[?&;|,\\s])(?:issueDate|date|dt)=([0-9]{4}[-/]?[0-9]{2}[-/]?[0-9]{2}|[0-9]{2}[-/][0-9]{2}[-/][0-9]{4})",
            RegexOption.IGNORE_CASE
        )
        dateRegex.find(trimmed)?.let { m ->
            timestamp = parseQrDateString(m.groupValues[1])
        }

        // 2. Delimited AADE ΦΗΜ / e-send payloads (e.g. ?d=SERIAL|AFM|YYYYMMDD|TOTAL or comma/semicolon-separated)
        val payloadToSplit = try {
            val uri = Uri.parse(trimmed)
            uri.getQueryParameter("d")
                ?: uri.getQueryParameter("qr")
                ?: uri.getQueryParameter("data")
                ?: trimmed
        } catch (_: Exception) {
            trimmed
        }

        val decodedPayload = safeUrlDecode(payloadToSplit)
        val delimiterParts = decodedPayload.split('|', ',', ';', '^').map { it.trim() }.filter { it.isNotBlank() }
        if (delimiterParts.size >= 3) {
            val decimalCandidates = mutableListOf<Double>()
            for (part in delimiterParts) {
                if (merchantAfm.isBlank() && part.matches(Regex("^[0-9]{9}$"))) {
                    val asYearPrefix = part.take(4).toIntOrNull()
                    if (asYearPrefix == null || asYearPrefix !in 2020..2035) {
                        merchantAfm = part
                    }
                }
                if (timestamp == 0L && (part.matches(Regex("^20[2-3][0-9][01][0-9][0-3][0-9].*$")) ||
                        part.matches(Regex("^[0-3]?[0-9][./-][01]?[0-9][./-]20[2-3][0-9].*$")) ||
                        part.matches(Regex("^20[2-3][0-9]-[01][0-9]-[0-3][0-9].*$")))
                ) {
                    val ts = parseQrDateString(part)
                    if (ts > 0L) timestamp = ts
                }
                if (part.matches(Regex("^[0-9]{1,5}[.,][0-9]{2}$"))) {
                    val v = part.replace(',', '.').toDoubleOrNull()
                    if (v != null && v in 0.01..99999.0) {
                        decimalCandidates.add(v)
                    }
                }
            }
            if (amount <= 0.0 && decimalCandidates.isNotEmpty()) {
                // On AADE delimited payloads, the gross total is the largest monetary value (vs net / VAT)
                amount = decimalCandidates.max()
            }
        }

        // Fallback plain date parameter `d=YYYYMMDD`
        if (timestamp == 0L) {
            val shortDateRegex = Regex("(?:^|[?&])d=([0-9]{4}[-]?[0-9]{2}[-]?[0-9]{2})(?:&|$)", RegexOption.IGNORE_CASE)
            shortDateRegex.find(trimmed)?.let { m ->
                timestamp = parseQrDateString(m.groupValues[1])
            }
        }

        return InternalQrData(
            amount = amount,
            merchantAfm = merchantAfm,
            timestamp = timestamp,
            merchantName = merchantName
        )
    }

    internal fun parseValidatedAadeHttpUrl(rawUrl: String): HttpUrl? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        if (!isAllowedAadeOrInvoiceHost(parsed.host)) return null
        return parsed
    }

    /**
     * Resolves full AADE QR metadata: first parses the QR payload locally, and if the QR is an
     * HTTPS verification URL from AADE or a certified Greek e-invoicing provider that doesn't
     * embed seller name or total directly in query params, fetches and parses the verification page
     * with a strict short timeout and silent fallback.
     */
    suspend fun resolveAadeQrData(qrText: String?): InternalQrData {
        if (qrText.isNullOrBlank()) return InternalQrData()
        val localData = parseAadeQrInternal(qrText)
        if (localData.merchantName.isNotBlank() && localData.amount > 0.0) {
            return localData
        }

        val initialHttpUrl = parseValidatedAadeHttpUrl(qrText) ?: return localData

        val remoteData = withContext(Dispatchers.IO) {
            try {
                var currentHttpUrl: HttpUrl = initialHttpUrl
                var parsedBody: InternalQrData? = null
                for (hop in 0..2) {
                    if (!currentHttpUrl.isHttps ||
                        currentHttpUrl.username.isNotEmpty() ||
                        currentHttpUrl.password.isNotEmpty() ||
                        !isAllowedAadeOrInvoiceHost(currentHttpUrl.host)
                    ) {
                        break
                    }
                    val request = Request.Builder()
                        .url(currentHttpUrl)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) FinsayReceiptReader/1.0")
                        .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
                        .header("Accept-Language", "el-GR,el;q=0.9,en;q=0.8")
                        .get()
                        .build()

                    var nextRedirectUrl: HttpUrl? = null
                    aadeHttpClient.newCall(request).execute().use { response ->
                        if (response.isRedirect) {
                            val location = response.header("Location")?.trim()
                            if (!location.isNullOrBlank()) {
                                val resolved = response.request.url.resolve(location)
                                if (resolved != null &&
                                    resolved.isHttps &&
                                    resolved.username.isEmpty() &&
                                    resolved.password.isEmpty() &&
                                    isAllowedAadeOrInvoiceHost(resolved.host)
                                ) {
                                    nextRedirectUrl = resolved
                                }
                            }
                        } else if (response.isSuccessful) {
                            val responseBody = response.body
                            val body = if (responseBody != null) {
                                val maxBytes = 262_144L
                                val source = responseBody.source()
                                source.request(maxBytes)
                                val available = minOf(source.buffer.size, maxBytes)
                                if (available > 0L) source.buffer.clone().readUtf8(available) else ""
                            } else {
                                null
                            }
                            if (!body.isNullOrBlank()) {
                                parsedBody = parseAadeVerificationHtmlOrJson(body)
                            }
                        }
                    }
                    if (parsedBody != null || nextRedirectUrl == null) break
                    currentHttpUrl = nextRedirectUrl!!
                }
                parsedBody
            } catch (_: Exception) {
                null
            }
        } ?: return localData

        return InternalQrData(
            amount = if (localData.amount > 0.0) localData.amount else remoteData.amount,
            merchantAfm = localData.merchantAfm.ifBlank { remoteData.merchantAfm },
            timestamp = if (localData.timestamp > 0L) localData.timestamp else remoteData.timestamp,
            merchantName = localData.merchantName.ifBlank { remoteData.merchantName }
        )
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&#39;", "'", ignoreCase = true)
            .replace("&apos;", "'", ignoreCase = true)
            .replace("&euro;", "€", ignoreCase = true)
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
    }

    private fun parseAadeVerificationHtmlOrJson(rawBody: String): InternalQrData {
        var amount = 0.0
        var merchantAfm = ""
        var timestamp = 0L
        var merchantName = ""

        // Strip scripts/styles and convert block/cell tags into newlines for clean label:value parsing
        val cleanedText = decodeHtmlEntities(
            rawBody
                .replace(Regex("<script[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<style[^>]*>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("</?(?:tr|td|th|div|p|li|br|h[1-6]|dt|dd|span|label)[^>]*>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<[^>]+>"), " ")
        )
        val lines = cleanedText.lines().map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotBlank() }

        fun findValueAfterLabel(
            labelRegex: Regex,
            skipLine: (String) -> Boolean = { false },
            validator: (String) -> Boolean
        ): String? {
            for (i in lines.indices) {
                val line = lines[i]
                if (skipLine(line)) continue
                val m = labelRegex.find(line) ?: continue
                val remainder = line.substring(m.range.last + 1).trim().trimStart(':', '-', '–', '•').trim()
                if (remainder.isNotBlank() && validator(remainder)) {
                    return remainder
                }
                if (i + 1 < lines.size) {
                    val nextLine = lines[i + 1].trim()
                    if (nextLine.isNotBlank() && !skipLine(nextLine) && validator(nextLine)) {
                        return nextLine
                    }
                }
            }
            return null
        }

        // 1. Seller / Issuer Name (strictly prioritize Issuer/Seller and exclude Recipient/Customer)
        val explicitIssuerLabelRegex = Regex(
            "(?:Επωνυμ[ίι]α\\s+(?:Εκδ[όο]τη|Επιχε[ίι]ρησης)|Διακριτικ[όο]ς\\s+Τ[ίι]τλος|Εκδ[όο]της|Πωλητ[ήη]ς|Issuer\\s*Name|Seller\\s*Name)",
            RegexOption.IGNORE_CASE
        )
        val genericSellerLabelRegex = Regex(
            "(?:Επωνυμ[ίι]α|Επιχε[ίι]ρηση|Company\\s*Name)",
            RegexOption.IGNORE_CASE
        )
        val customerOrRecipientLineRegex = Regex(
            "(?:Λ[ήη]πτ[ηή]|Πελ[άα]τ|Αγοραστ|Recipient|Customer|Buyer|Client|Counterpart|Αντισυμβαλλ)",
            RegexOption.IGNORE_CASE
        )
        val badSellerValues = setOf("ΑΦΜ", "Α.Φ.Μ.", "ΗΜΕΡΟΜΗΝΙΑ", "ΣΥΝΟΛΟ", "ΠΟΣΟ", "ΑΞΙΑ", "ΝΑΙ", "ΟΧΙ", "ΕΓΚΥΡΗ", "VALID")
        val sellerValidator: (String) -> Boolean = { candidate ->
            val upper = foldForOcr(candidate)
            candidate.length in 2..80 &&
                candidate.any { it.isLetter() } &&
                !badSellerValues.contains(upper) &&
                !customerOrRecipientLineRegex.containsMatchIn(candidate) &&
                !upper.startsWith("ΑΦΜ") &&
                !upper.startsWith("Α.Φ.Μ") &&
                !candidate.matches(Regex("^[0-9.,€\\s]+$"))
        }
        val resolvedSeller = findValueAfterLabel(
            labelRegex = explicitIssuerLabelRegex,
            skipLine = { customerOrRecipientLineRegex.containsMatchIn(it) },
            validator = sellerValidator
        ) ?: findValueAfterLabel(
            labelRegex = genericSellerLabelRegex,
            skipLine = { customerOrRecipientLineRegex.containsMatchIn(it) },
            validator = sellerValidator
        )
        resolvedSeller?.let { seller ->
            merchantName = seller.trim('"', '\'', '«', '»', '“', '”', '„', '*', ' ').trim().take(60)
        }

        // Also support JSON-like payloads returned by e-invoicing endpoints
        if (merchantName.isBlank()) {
            val jsonSeller = Regex(
                "\"(?:issuerName|sellerName|companyName|tradeName|eponymia)\"\\s*:\\s*\"([^\"]{2,80})\"",
                RegexOption.IGNORE_CASE
            ).find(rawBody)?.groupValues?.get(1)?.trim('"', '\'', '«', '»', '“', '”', '„', '*', ' ')?.trim()
            if (!jsonSeller.isNullOrBlank() && jsonSeller.any { it.isLetter() }) {
                merchantName = jsonSeller.take(60)
            }
        }

        // 2. AFM
        merchantAfm = extractAfm(cleanedText)
        if (merchantAfm.isBlank()) {
            val jsonAfm = Regex("\"(?:issuerVat|vatNumber|afm|tin)\"\\s*:\\s*\"([0-9]{9})\"", RegexOption.IGNORE_CASE)
                .find(rawBody)?.groupValues?.get(1)
            if (!jsonAfm.isNullOrBlank()) merchantAfm = jsonAfm
        }

        // 3. Total Amount
        val totalLabelRegex = Regex(
            "(?:Συνολικ[ήη]\\s+Αξ[ίι]α|Τελικ[όο]\\s+Ποσ[όο]|Πληρωτ[έε]ο(?:\\s+Ποσ[όο])?|Γενικ[όο]\\s+Σ[ύυ]νολο|Σ[ύυ]νολο\\s*(?:Αξ[ίι]ας|Πληρωμ[ήη]ς|Απόδειξης)?|Total\\s*(?:Amount|Value|Gross)?|Gross\\s*Value)",
            RegexOption.IGNORE_CASE
        )
        findValueAfterLabel(totalLabelRegex) { candidate ->
            PRICE_REGEX.containsMatchIn(candidate)
        }?.let { amountLine ->
            val m = PRICE_REGEX.find(amountLine)
            if (m != null) {
                val parsed = parseGreekPrice(m.groupValues[1]) ?: 0.0
                if (parsed in 0.01..99999.0) amount = parsed
            }
        }

        if (amount <= 0.0) {
            val jsonAmt = Regex(
                "\"(?:totalGrossValue|totalAmount|grossValue|payableAmount|total)\"\\s*:\\s*\"?([0-9]+(?:[.,][0-9]{1,2})?)\"?",
                RegexOption.IGNORE_CASE
            ).find(rawBody)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
            if (jsonAmt != null && jsonAmt in 0.01..99999.0) {
                amount = jsonAmt
            }
        }

        // 4. Date
        val dateLabelRegex = Regex("(?:Ημερομην[ίι]α(?:\\s+Έκδοσης)?|Ημ/ν[ίι]α|Issue\\s*Date|Date)", RegexOption.IGNORE_CASE)
        findValueAfterLabel(dateLabelRegex) { candidate ->
            parseQrDateString(candidate) > 0L
        }?.let { dateStr ->
            timestamp = parseQrDateString(dateStr)
        }
        if (timestamp == 0L) {
            timestamp = extractDate(cleanedText) ?: 0L
        }

        return InternalQrData(
            amount = amount,
            merchantAfm = merchantAfm,
            timestamp = timestamp,
            merchantName = merchantName
        )
    }
}
