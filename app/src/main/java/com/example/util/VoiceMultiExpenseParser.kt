package com.example.util

import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember

/**
 * Amount-Anchored Multi-Expense Voice Parser.
 *
 * Isolates all date spans first via [VoiceDateExtractor] so day numbers (e.g., "29 Νοεμβρίου")
 * are never confused with monetary amounts. Then locates monetary amount anchors and segments
 * multi-expense prompts cleanly without ever false-splitting single-expense utterances.
 */
object VoiceMultiExpenseParser {

    private data class AmountAnchor(
        val start: Int,
        val endExclusive: Int,
        val hasCurrencySymbolOrWord: Boolean
    )

    private val CURRENCY_WORD_ALT =
        "(?:ευρω|ευρα|euro|euros|eur|dollar|dollars|usd|pound|pounds|gbp|pln|zloty|lei|ron|chf)"

    private val CENTS_WORD_ALT = "(?:λεπτα|λεπτο|cents?|pence|pfennig)"

    // Compound spoken numeric amount: e.g., "4 ευρώ και 30 λεπτά", "4 και 30", "5:30"
    private val COMPOUND_AMOUNT_REGEX = Regex(
        "(?:^|(?<=[^\\p{L}\\p{Nd}]))" +
            "(?:" +
            // Prefix currency symbol: €12.50, $4.50, £10
            "(?:[€$£]\\s*\\d+(?:[.,:]\\d{1,2})?)|" +
            // Digit with explicit compound cents: "4 ευρώ και 30 λεπτά" / "4 και 30" / "4 ευρώ 30"
            "(?:\\d+\\s*(?:[€$£]|$CURRENCY_WORD_ALT)?\\s+(?:και|κι|and)\\s+\\d{1,2}(?:\\s*$CENTS_WORD_ALT)?)|" +
            "(?:\\d+\\s*(?:[€$£]|$CURRENCY_WORD_ALT)\\s+\\d{1,2}(?:\\s*$CENTS_WORD_ALT)?)|" +
            // Digit with optional decimals and optional currency: "4€", "26€", "3,5", "4.50", "42", "1.250,50"
            "(?:\\d{1,3}(?:[.,]\\d{3})+[.,]\\d{1,2}(?:\\s*(?:[€$£]|$CURRENCY_WORD_ALT))?)|" +
            "(?:\\d+(?:[.,:]\\d{1,2})?(?:\\s*(?:[€$£]|$CURRENCY_WORD_ALT|$CENTS_WORD_ALT))?)" +
            ")" +
            "(?=$|[^\\p{L}\\p{Nd}])"
    )

    // Leading filler/command words that do not count as an expense title prefix before anchor 0
    private val LEAD_IN_FILLERS = setOf(
        "καταχωρησε", "βαλε", "γραψε", "σημειωσε", "περασε", "προσθεσε",
        "εξοδο", "εξοδα", "νεο", "νεα", "πληρωσα", "εδωσα", "χαλασα",
        "add", "log", "record", "spent", "paid", "expense", "expenses"
    )

    // Segment separators in the gap between two amount anchors (punctuations & conjunctions across 10 langs)
    private val GAP_SEPARATOR_REGEX = Regex(
        "(?:[,;\\n]+|\\.(?=\\s)|(?:^|(?<=\\s))(?:και|κι|επισησ|μετα|συν|and|also|plus|then|und|et|puis|y|tambien|e|poi|en|ook|i|oraz|si)(?=$|\\s))"
    )

    // Payer / beneficiary prepositions — never split immediately after one of these
    private val DANGLE_GUARD_REGEX = Regex(
        "(?:για|αφορα|αφορουν|πληρωσε|πληρωσαν|πληρωθηκε|απο|for|paid|by|para|pour|fur|per|voor|dla|pentru)\\s*$"
    )

    /**
     * Splits [prompt] into 1 or more expense segments using Amount-Anchored Segmentation.
     * Single-expense prompts always return a 1-element list containing the original [prompt].
     */
    fun segmentPrompt(
        prompt: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<String> {
        val trimmed = prompt.trim()
        if (trimmed.isBlank()) return emptyList()

        // 1. Mask all date spans with spaces (length-preserving) so day/year digits are invisible to amount search
        val dateSpans = VoiceDateExtractor.findAllDateSpans(trimmed, nowMillis)
        val folded = VoiceDateExtractor.foldPreserveLength(trimmed)
        val maskedChars = folded.toCharArray()
        for (span in dateSpans) {
            for (i in span.start until span.endExclusive.coerceAtMost(maskedChars.size)) {
                maskedChars[i] = ' '
            }
        }
        val masked = String(maskedChars)

        // 2. Find monetary amount anchors in the date-masked text
        val anchors = findAmountAnchors(masked, trimmed)
        if (anchors.size <= 1) {
            return listOf(trimmed)
        }

        // Determine if anchor 0 is amount-leading (no descriptive title tokens before anchor 0)
        val prefixBeforeFirst = masked.substring(0, anchors[0].start)
            .split(Regex("[^\\p{L}\\p{Nd}]+"))
            .filter { it.isNotBlank() && it !in LEAD_IN_FILLERS }
        val isPromptAmountLeading = prefixBeforeFirst.isEmpty()

        // 3. Compute exact split indices between consecutive anchors
        val splitPoints = mutableListOf<Int>()
        for (i in 0 until anchors.size - 1) {
            val cur = anchors[i]
            val next = anchors[i + 1]
            val gapStart = cur.endExclusive
            val gapEnd = next.start
            if (gapEnd <= gapStart) {
                splitPoints.add(next.start)
                continue
            }

            val gapFolded = folded.substring(gapStart, gapEnd)

            // Mask date spans inside the gap so we never split inside a date (e.g. "November 29, 2025")
            val gapMaskedChars = gapFolded.toCharArray()
            for (ds in dateSpans) {
                val relStart = (ds.start - gapStart).coerceAtLeast(0)
                val relEnd = (ds.endExclusive - gapStart).coerceAtMost(gapMaskedChars.size)
                for (k in relStart until relEnd) {
                    gapMaskedChars[k] = 'D' // neutral non-separator placeholder
                }
            }
            val gapSearchable = String(gapMaskedChars)

            val splitIndex = chooseSplitPoint(
                gapStart = gapStart,
                gapSearchable = gapSearchable,
                gapFolded = gapFolded,
                nextAnchorHasCurrency = next.hasCurrencySymbolOrWord,
                isPromptAmountLeading = isPromptAmountLeading
            )
            splitPoints.add(splitIndex)
        }

        // 4. Slice original prompt at splitPoints and clean boundary punctuation/connectors
        val rawSegments = mutableListOf<String>()
        var segStart = 0
        for (sp in splitPoints) {
            if (sp > segStart && sp <= trimmed.length) {
                rawSegments.add(trimmed.substring(segStart, sp))
                segStart = sp
            }
        }
        if (segStart < trimmed.length) {
            rawSegments.add(trimmed.substring(segStart))
        }

        val cleanedSegments = rawSegments
            .map { cleanSegmentBoundaries(it) }
            .filter { it.isNotBlank() }

        return if (cleanedSegments.size >= 2) cleanedSegments else listOf(trimmed)
    }

    /**
     * Parses a spoken prompt into 1 or more [ParsedVoiceExpense] objects.
     * Single-expense prompts preserve 100% identical behavior to [GreekVoiceParser.parse].
     */
    fun parseMultiple(
        prompt: String,
        categories: List<ExpenseCategory>,
        allMembers: List<FamilyMember>,
        preferredDefaultPayer: FamilyMember? = null,
        preferredDefaultPayers: List<FamilyMember> = listOfNotNull(preferredDefaultPayer),
        lang: Localization.Language = Localization.Language.GREEK,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ParsedVoiceExpense> {
        val segments = segmentPrompt(prompt, nowMillis)
        if (segments.isEmpty()) return emptyList()
        if (segments.size == 1) {
            return listOf(
                GreekVoiceParser.parse(
                    prompt = prompt,
                    categories = categories,
                    allMembers = allMembers,
                    preferredDefaultPayer = preferredDefaultPayer,
                    preferredDefaultPayers = preferredDefaultPayers,
                    lang = lang,
                    nowMillis = nowMillis
                )
            )
        }

        return segments.map { seg ->
            GreekVoiceParser.parse(
                prompt = seg,
                categories = categories,
                allMembers = allMembers,
                preferredDefaultPayer = preferredDefaultPayer,
                preferredDefaultPayers = preferredDefaultPayers,
                lang = lang,
                nowMillis = nowMillis
            )
        }
    }

    private fun findAmountAnchors(maskedFolded: String, rawText: String): List<AmountAnchor> {
        val results = mutableListOf<AmountAnchor>()
        for (m in COMPOUND_AMOUNT_REGEX.findAll(maskedFolded)) {
            val start = m.range.first
            val end = m.range.last + 1
            val slice = rawText.substring(start, end)
            val foldedSlice = maskedFolded.substring(start, end)

            // Skip bare 4-digit years if they somehow escaped date masking (e.g. "2025")
            if (foldedSlice.trim().matches(Regex("^20[1-3]\\d$"))) continue

            // Skip bare "5 30" / "4 30" second token if directly adjacent to previous bare integer with only space
            val prev = results.lastOrNull()
            if (prev != null && !prev.hasCurrencySymbolOrWord) {
                val between = maskedFolded.substring(prev.endExclusive, start)
                if (between.isBlank()) {
                    // Two bare adjacent numbers like "5 30" -> merge into single spoken amount anchor
                    val hasCur = containsCurrency(foldedSlice, slice)
                    results[results.lastIndex] = AmountAnchor(prev.start, end, hasCur)
                    continue
                }
            }

            val hasCurrency = containsCurrency(foldedSlice, slice)
            results.add(AmountAnchor(start, end, hasCurrency))
        }
        return results
    }

    private fun containsCurrency(foldedSlice: String, rawSlice: String): Boolean {
        if (rawSlice.any { it == '€' || it == '$' || it == '£' }) return true
        return Regex("\\b$CURRENCY_WORD_ALT\\b").containsMatchIn(foldedSlice)
    }

    private fun chooseSplitPoint(
        gapStart: Int,
        gapSearchable: String,
        gapFolded: String,
        nextAnchorHasCurrency: Boolean,
        isPromptAmountLeading: Boolean
    ): Int {
        val sepMatches = GAP_SEPARATOR_REGEX.findAll(gapSearchable).toList()

        // Case A: Prompt is amount-leading OR the last separator sits right before the next amount
        // (only whitespace between separator and next amount, e.g., "... για Μαρία, 26€ ...")
        val lastSep = sepMatches.lastOrNull()
        if (lastSep != null) {
            val afterLastSep = gapFolded.substring(lastSep.range.last + 1).trim()
            if (afterLastSep.isEmpty()) {
                return gapStart + lastSep.range.first
            }
        }

        // Case B: Amount-leading prompt without punctuation right before next currency-marked amount
        // (e.g., "4€ καφέδες 29 Νοεμβρίου 12€ γύρος")
        if (isPromptAmountLeading && nextAnchorHasCurrency) {
            return gapStart + gapFolded.length
        }

        // Case C: Amount-trailing or mixed prompt (e.g., "καφές 3,5 και σούπερ μάρκετ 42"
        // or "coffee 4.50 yesterday and groceries 38 November 29")
        // Pick the best separator that leaves descriptive text for the next anchor AND does not cut
        // right after a payer/beneficiary trigger.
        for (m in sepMatches.asReversed()) {
            val beforeSep = gapFolded.substring(0, m.range.first).trim()
            val afterSep = gapFolded.substring(m.range.last + 1).trim()
            if (afterSep.isNotBlank() && !DANGLE_GUARD_REGEX.containsMatchIn(beforeSep)) {
                return gapStart + m.range.first
            }
        }

        // Fallback: split right before the next anchor
        return gapStart + gapFolded.length
    }

    private fun cleanSegmentBoundaries(segment: String): String {
        var s = segment.trim()
        // Strip leading punctuation / segment connectors left over from split
        s = s.replace(
            Regex("^(?:[,;.]+\\s*)+"),
            ""
        )
        s = s.replace(
            Regex(
                "^(?:και|κι|επίσης|επισης|μετά|μετα|συν|and|also|plus|then|und|et|puis|y|también|tambien|e|poi|en|ook|i|oraz|și|si)(?=\\s)",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()
        // Strip trailing punctuation / lone connectors
        s = s.replace(Regex("(?:\\s*[,;]+)+$"), "").trim()
        s = s.replace(
            Regex(
                "(?<=\\s)(?:και|κι|επίσης|επισης|μετά|μετα|συν|and|also|plus|then|und|et|y|e|en|i|și|si)$",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()
        return s
    }
}
