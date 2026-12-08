package com.example.util

import java.util.Calendar

/**
 * Pure Kotlin, 100% on-device multilingual voice date extractor supporting all 10 Finsay languages
 * (EL, EN, DE, ES, FR, IT, NL, PL, PT, RO).
 *
 * Uses length-preserving 1-to-1 character folding so every detected [DateSpan] maps directly to
 * exact indices in the original spoken prompt, allowing complete removal of date text (and any
 * leading date preposition) from both the normalized text and the expense title/description.
 */
object VoiceDateExtractor {

    private const val THIRTY_DAYS_MILLIS = 30L * 24L * 60L * 60L * 1000L

    data class DateSpan(
        val start: Int,
        val endExclusive: Int,
        val timestamp: Long,
        val rawMatchedText: String,
        val consumedTokens: Set<String>
    )

    data class ExtractionResult(
        val timestamp: Long,
        val cleanedOriginal: String,
        val hasExplicitDate: Boolean,
        val consumedTokens: Set<String>,
        val matchedSpans: List<DateSpan> = emptyList()
    )

    /**
     * 1-to-1 character folding preserving exact string length for index-accurate span stripping.
     * Normalizes Greek & Latin diacritics, final sigma (ς -> σ), and casing to lowercase.
     */
    fun foldPreserveLength(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(foldChar(ch))
        }
        return sb.toString()
    }

    private fun foldChar(ch: Char): Char {
        val c = ch.lowercaseChar()
        return when (c) {
            'ά' -> 'α'
            'έ' -> 'ε'
            'ή' -> 'η'
            'ί', 'ΐ', 'ϊ' -> 'ι'
            'ό' -> 'ο'
            'ύ', 'ΰ', 'ϋ' -> 'υ'
            'ώ' -> 'ω'
            'ς' -> 'σ'
            'á', 'à', 'â', 'ä', 'ã', 'å', 'ă', 'ą' -> 'a'
            'é', 'è', 'ê', 'ë', 'ę' -> 'e'
            'í', 'ì', 'î', 'ï' -> 'i'
            'ó', 'ò', 'ô', 'ö', 'õ', 'ø' -> 'o'
            'ú', 'ù', 'û', 'ü' -> 'u'
            'ñ', 'ń' -> 'n'
            'ç', 'ć' -> 'c'
            'ș', 'ş', 'ś' -> 's'
            'ț', 'ţ' -> 't'
            'ł' -> 'l'
            'ź', 'ż' -> 'z'
            'ý', 'ÿ' -> 'y'
            else -> c
        }
    }

    // All 10 languages month dictionary (folded, lowercase, Greek final ς -> σ).
    // Ordered longest-first inside regex alternation to prevent prefix shadowing (e.g. "sept" vs "sep").
    private val MONTH_NAME_TO_NUMBER: Map<String, Int> = buildMap {
        fun addMonth(month: Int, vararg names: String) {
            for (n in names) put(foldPreserveLength(n), month)
        }
        addMonth(
            1,
            "ιανουαριου", "ιανουαριος", "ιανουαριο", "γεναρη", "γεναρης", "ιαν",
            "january", "januar", "janvier", "janv", "januari", "janeiro", "ianuarie", "enero", "ene",
            "gennaio", "gen", "styczen", "stycznia", "sty", "jan"
        )
        addMonth(
            2,
            "φεβρουαριου", "φεβρουαριος", "φεβρουαριο", "φλεβαρη", "φλεβαρης", "φεβ",
            "february", "februar", "febrero", "fevrier", "fevr", "febbraio", "februari",
            "fevereiro", "februarie", "luty", "lutego", "lut", "feb"
        )
        addMonth(
            3,
            "μαρτιου", "μαρτιος", "μαρτιο", "μαρτη", "μαρτης", "μαρ",
            "march", "marz", "marzo", "mars", "maart", "marzec", "marca", "marco", "martie", "mar"
        )
        addMonth(
            4,
            "απριλιου", "απριλιος", "απριλιο", "απριλη", "απριλης", "απρ",
            "aprilie", "aprile", "april", "abril", "avril", "kwiecien", "kwietnia", "kwi",
            "apr", "abr", "avr"
        )
        addMonth(
            5,
            "μαιου", "μαιος", "μαιο", "μαη", "μαης",
            "maggio", "mayo", "maio", "maja", "may", "mai", "mei", "maj", "mag"
        )
        addMonth(
            6,
            "ιουνιου", "ιουνιος", "ιουνιο", "ιουνη", "ιουνης", "ιουν",
            "giugno", "junio", "junho", "iunie", "june", "juni", "juin",
            "czerwiec", "czerwca", "cze", "jun", "giu"
        )
        addMonth(
            7,
            "ιουλιου", "ιουλιος", "ιουλιο", "ιουλη", "ιουλης", "ιουλ",
            "juillet", "luglio", "julio", "julho", "iulie", "july", "juli", "juil",
            "lipiec", "lipca", "lip", "jul", "lug"
        )
        addMonth(
            8,
            "αυγουστου", "αυγουστος", "αυγουστο", "αυγ",
            "augustus", "august", "agosto", "aout", "sierpien", "sierpnia", "sie", "aug", "ago"
        )
        addMonth(
            9,
            "σεπτεμβριου", "σεπτεμβριος", "σεπτεμβριο", "σεπτεμβρη", "σεπτεμβρης", "σεπτ", "σεπ",
            "septiembre", "septembrie", "september", "septembre", "settembre", "setembro",
            "wrzesien", "wrzesnia", "wrz", "sept", "sep", "set"
        )
        addMonth(
            10,
            "οκτωβριου", "οκτωβριος", "οκτωβριο", "οκτωβρη", "οκτωβρης", "οκτ",
            "octombrie", "october", "oktober", "octubre", "octobre", "ottobre", "outubro",
            "pazdziernik", "pazdziernika", "paz", "oct", "okt", "ott"
        )
        addMonth(
            11,
            "νοεμβριου", "νοεμβριος", "νοεμβριο", "νοεμβρη", "νοεμβρης", "νοεμ", "νοε",
            "noviembre", "noiembrie", "november", "novembre", "novembro",
            "listopad", "listopada", "lis", "nov"
        )
        addMonth(
            12,
            "δεκεμβριου", "δεκεμβριος", "δεκεμβριο", "δεκεμβρη", "δεκεμβρης", "δεκ",
            "diciembre", "decembrie", "december", "dezember", "decembre", "dicembre", "dezembro",
            "grudzien", "grudnia", "gru", "dec", "dez", "dic"
        )
    }

    private val GREEK_WORD_DAYS: Map<String, Int> = mapOf(
        "πρωτη" to 1, "μια" to 1, "δυο" to 2, "τρεισ" to 3, "τρια" to 3,
        "τεσσερισ" to 4, "τεσσερα" to 4, "πεντε" to 5, "εξι" to 6,
        "επτα" to 7, "εφτα" to 7, "οκτω" to 8, "οχτω" to 8, "εννια" to 9, "εννεα" to 9,
        "δεκα" to 10, "εντεκα" to 11, "ενδεκα" to 11, "δωδεκα" to 12,
        "δεκαπεντε" to 15, "εικοσι" to 20, "εικοσιπεντε" to 25
    )

    private val MONTH_ALT: String = MONTH_NAME_TO_NUMBER.keys
        .sortedByDescending { it.length }
        .joinToString("|") { Regex.escape(it) }

    private val WORD_DAY_ALT: String = GREEK_WORD_DAYS.keys
        .sortedByDescending { it.length }
        .joinToString("|") { Regex.escape(it) }

    // Optional leading prepositions before a date (stripped cleanly along with the date)
    private const val PREP_PREFIX =
        "(?:(?:στισα|στισο|στισ|την|τη|στον|του|on\\s+the|on|am|el\\s+dia|el|le|il|l'|op|dnia|no\\s+dia|no|em|pe|in)\\s+)?"

    private const val BOUNDARY_START = "(?:^|(?<=[^\\p{L}\\p{Nd}]))"
    private const val BOUNDARY_END = "(?=$|[^\\p{L}\\p{Nd}])"

    // 1. Multi-word & single-word relative dates (day before yesterday, yesterday, today)
    private val DAY_BEFORE_YESTERDAY_REGEX = Regex(
        "$BOUNDARY_START(?:the\\s+day\\s+before\\s+yesterday|day\\s+before\\s+yesterday|avant[-\\s]hier|antes\\s+de\\s+ayer|anteayer|antes\\s+de\\s+ontem|anteontem|l'altro\\s+ieri|altro\\s+ieri|eergisteren|vorgestern|przedwczoraj|alaltaieri|προχθεσ|προχτεσ)$BOUNDARY_END"
    )
    private val YESTERDAY_REGEX = Regex(
        "$BOUNDARY_START(?:χθεσ|χτεσ|yesterday|gestern|ayer|hier|ieri|gisteren|wczoraj|ontem)$BOUNDARY_END"
    )
    private val TODAY_REGEX = Regex(
        "$BOUNDARY_START(?:σημερα|today|heute|hoy|aujourd'hui|aujourdhui|oggi|vandaag|dzisiaj|dzis|hoje|astazi|azi)$BOUNDARY_END"
    )

    // 2. "N days ago" across languages
    private val DAYS_AGO_REGEX = Regex(
        "$BOUNDARY_START(?:" +
            "(?:πριν(?:\\s+απο)?\\s+(\\d{1,2})\\s+(?:μερεσ|ημερεσ))|" +
            "(?:(\\d{1,2})\\s+days?\\s+ago)|" +
            "(?:vor\\s+(\\d{1,2})\\s+tagen)|" +
            "(?:hace\\s+(\\d{1,2})\\s+dias)|" +
            "(?:il\\s+y\\s+a\\s+(\\d{1,2})\\s+jours)|" +
            "(?:(\\d{1,2})\\s+giorni\\s+fa)|" +
            "(?:(\\d{1,2})\\s+dagen\\s+geleden)|" +
            "(?:(\\d{1,2})\\s+dni\\s+temu)|" +
            "(?:ha\\s+(\\d{1,2})\\s+dias)|" +
            "(?:acum\\s+(\\d{1,2})\\s+zile)" +
            ")$BOUNDARY_END"
    )

    // 3. Day + Month [+ optional Year]: e.g. "29 Νοεμβρίου", "στις 3 του Οκτώβρη", "1η Μαΐου",
    // "29th of November", "29. November 2025", "1er mai", "29 Nov"
    private val DAY_MONTH_REGEX = Regex(
        "$BOUNDARY_START$PREP_PREFIX" +
            "(\\d{1,2}|$WORD_DAY_ALT)" +
            "(?:\\s*(?:ησ|η|ου|st|nd|rd|th|er|e|º|°|\\.(?=\\s)))?" +
            "\\s+(?:(?:του\\s+μηνοσ|του|of|de|di)\\s+)?" +
            "($MONTH_ALT)\\.?" +
            "(?:(?:\\s*,?\\s*)(20[1-3]\\d))?" +
            "$BOUNDARY_END"
    )

    // 4. Month + Day [+ optional Year]: e.g. "November 29", "Nov 29th, 2025", "December 1st"
    private val MONTH_DAY_REGEX = Regex(
        "$BOUNDARY_START$PREP_PREFIX" +
            "($MONTH_ALT)\\.?\\s+" +
            "(\\d{1,2})" +
            "(?:st|nd|rd|th|º|°)?" +
            "(?:(?:\\s*,?\\s*)(20[1-3]\\d))?" +
            "$BOUNDARY_END"
    )

    // 5. Numeric ISO or full date: YYYY-MM-DD, YYYY/MM/DD, DD/MM/YYYY, DD-MM-YYYY, DD.MM.YYYY
    private val FULL_NUMERIC_DATE_REGEX = Regex(
        "$BOUNDARY_START$PREP_PREFIX" +
            "(?:(20[1-3]\\d)[/.-](\\d{1,2})[/.-](\\d{1,2})|(\\d{1,2})[/.-](\\d{1,2})[/.-](20[1-3]\\d))" +
            "$BOUNDARY_END"
    )

    // 6. Short slash/dash numeric date: DD/MM or DD-MM (e.g. "3/10", "29/11", "29-11")
    private val SHORT_SLASH_DATE_REGEX = Regex(
        "$BOUNDARY_START$PREP_PREFIX(\\d{1,2})[/-](\\d{1,2})$BOUNDARY_END"
    )

    // 7. Prefixed dot numeric date: MUST have an explicit date preposition ("στις 29.11", "am 29.11", "on 29.11")
    // so bare decimals like "4.30" or "12.50" are NEVER mistaken for dates.
    private val PREFIXED_DOT_DATE_REGEX = Regex(
        "$BOUNDARY_START(?:στισ|την|τη|on|am|el|le|il|op|dnia|em|no|pe)\\s+(\\d{1,2})\\.(\\d{1,2})$BOUNDARY_END"
    )

    /**
     * Finds ALL non-overlapping date spans in [rawText] in left-to-right order.
     */
    fun findAllDateSpans(
        rawText: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DateSpan> {
        if (rawText.isBlank()) return emptyList()
        val folded = foldPreserveLength(rawText)
        val spans = mutableListOf<DateSpan>()

        fun overlapsExisting(start: Int, endExclusive: Int): Boolean {
            return spans.any { start < it.endExclusive && endExclusive > it.start }
        }

        fun addSpan(start: Int, endExclusive: Int, ts: Long) {
            if (start < 0 || endExclusive > rawText.length || start >= endExclusive) return
            if (overlapsExisting(start, endExclusive)) return
            val rawSlice = rawText.substring(start, endExclusive)
            val consumed = tokenizeConsumed(rawSlice)
            spans.add(DateSpan(start, endExclusive, ts, rawSlice, consumed))
        }

        // Priority 1: N days ago (checked before Day+Month so "2 days ago" doesn't collide with "ago" = August)
        for (m in DAYS_AGO_REGEX.findAll(folded)) {
            val daysStr = (1..10).firstNotNullOfOrNull { idx -> m.groupValues.getOrNull(idx)?.takeIf { it.isNotBlank() } }
            val days = daysStr?.toIntOrNull()
            if (days != null && days in 1..60) {
                addSpan(m.range.first, m.range.last + 1, buildOffsetNoon(nowMillis, -days))
            }
        }

        // Priority 2: Full numeric dates (YYYY-MM-DD or DD/MM/YYYY or DD.MM.YYYY)
        for (m in FULL_NUMERIC_DATE_REGEX.findAll(folded)) {
            val isoYear = m.groupValues[1].toIntOrNull()
            val ts = if (isoYear != null) {
                val month = m.groupValues[2].toIntOrNull() ?: -1
                val day = m.groupValues[3].toIntOrNull() ?: -1
                buildExplicitDate(isoYear, month, day)
            } else {
                val day = m.groupValues[4].toIntOrNull() ?: -1
                val month = m.groupValues[5].toIntOrNull() ?: -1
                val year = m.groupValues[6].toIntOrNull() ?: -1
                buildExplicitDate(year, month, day)
            }
            if (ts != null) {
                addSpan(m.range.first, m.range.last + 1, ts)
            }
        }

        // Priority 3: Day + Month [+ optional Year]
        for (m in DAY_MONTH_REGEX.findAll(folded)) {
            val dayToken = m.groupValues[1]
            val monthToken = m.groupValues[2]
            val explicitYear = m.groupValues[3].toIntOrNull()
            val day = dayToken.toIntOrNull() ?: GREEK_WORD_DAYS[dayToken]
            val month = MONTH_NAME_TO_NUMBER[monthToken]
            if (day != null && day in 1..31 && month != null && month in 1..12) {
                val ts = if (explicitYear != null) {
                    buildExplicitDate(explicitYear, month, day)
                } else {
                    buildSmartYearDate(month, day, nowMillis)
                }
                if (ts != null) {
                    addSpan(m.range.first, m.range.last + 1, ts)
                }
            }
        }

        // Priority 4: Month + Day [+ optional Year]
        for (m in MONTH_DAY_REGEX.findAll(folded)) {
            val monthToken = m.groupValues[1]
            val day = m.groupValues[2].toIntOrNull()
            val explicitYear = m.groupValues[3].toIntOrNull()
            val month = MONTH_NAME_TO_NUMBER[monthToken]
            if (day != null && day in 1..31 && month != null && month in 1..12) {
                val ts = if (explicitYear != null) {
                    buildExplicitDate(explicitYear, month, day)
                } else {
                    buildSmartYearDate(month, day, nowMillis)
                }
                if (ts != null) {
                    addSpan(m.range.first, m.range.last + 1, ts)
                }
            }
        }

        // Priority 5: Short slash/dash numeric dates (DD/MM or DD-MM)
        for (m in SHORT_SLASH_DATE_REGEX.findAll(folded)) {
            val day = m.groupValues[1].toIntOrNull()
            val month = m.groupValues[2].toIntOrNull()
            if (day != null && day in 1..31 && month != null && month in 1..12) {
                val ts = buildSmartYearDate(month, day, nowMillis)
                if (ts != null) {
                    addSpan(m.range.first, m.range.last + 1, ts)
                }
            }
        }

        // Priority 6: Prefixed dot numeric dates ("στις 29.11", "on 29.11")
        for (m in PREFIXED_DOT_DATE_REGEX.findAll(folded)) {
            val day = m.groupValues[1].toIntOrNull()
            val month = m.groupValues[2].toIntOrNull()
            if (day != null && day in 1..31 && month != null && month in 1..12) {
                val ts = buildSmartYearDate(month, day, nowMillis)
                if (ts != null) {
                    addSpan(m.range.first, m.range.last + 1, ts)
                }
            }
        }

        // Priority 7: Relative dates (multi-word before single-word)
        for (m in DAY_BEFORE_YESTERDAY_REGEX.findAll(folded)) {
            addSpan(m.range.first, m.range.last + 1, buildOffsetNoon(nowMillis, -2))
        }
        for (m in YESTERDAY_REGEX.findAll(folded)) {
            addSpan(m.range.first, m.range.last + 1, buildOffsetNoon(nowMillis, -1))
        }
        for (m in TODAY_REGEX.findAll(folded)) {
            addSpan(m.range.first, m.range.last + 1, nowMillis)
        }

        return spans.sortedBy { it.start }
    }

    /**
     * Extracts the primary date from a single-expense prompt and returns the original prompt
     * with all matched date expressions cleanly removed (replacing them with a neutral comma/space
     * separation only when requested, or plain space for clean descriptions).
     */
    fun extract(
        rawText: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ExtractionResult {
        val spans = findAllDateSpans(rawText, nowMillis)
        if (spans.isEmpty()) {
            return ExtractionResult(
                timestamp = nowMillis,
                cleanedOriginal = rawText,
                hasExplicitDate = false,
                consumedTokens = emptySet(),
                matchedSpans = emptyList()
            )
        }

        val sb = StringBuilder(rawText.length)
        var cursor = 0
        val allConsumed = mutableSetOf<String>()
        for (span in spans) {
            if (span.start > cursor) {
                sb.append(rawText, cursor, span.start)
            }
            sb.append(' ')
            cursor = span.endExclusive
            allConsumed.addAll(span.consumedTokens)
        }
        if (cursor < rawText.length) {
            sb.append(rawText, cursor, rawText.length)
        }

        val cleaned = sb.toString()
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\s+,\\s*"), ", ")
            .trim()

        return ExtractionResult(
            timestamp = spans.first().timestamp,
            cleanedOriginal = cleaned,
            hasExplicitDate = true,
            consumedTokens = allConsumed,
            matchedSpans = spans
        )
    }

    private fun tokenizeConsumed(rawSlice: String): Set<String> {
        val folded = foldPreserveLength(rawSlice)
        return folded.split(Regex("[^\\p{L}\\p{Nd}]+"))
            .filter { it.isNotBlank() }
            .toSet()
    }

    private fun buildOffsetNoon(nowMillis: Long, dayOffset: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun buildExplicitDate(year: Int, month: Int, day: Int): Long? {
        if (year !in 2018..2035 || month !in 1..12 || day !in 1..31) return null
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, day.coerceIn(1, maxDay))
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /**
     * Resolves a day+month without explicit year. If the date in the current year falls more than
     * 30 days in the future relative to [nowMillis], rolls back to the previous year
     * (e.g., speaking "29 November" in early January resolves to November 29 of last year).
     */
    private fun buildSmartYearDate(month: Int, day: Int, nowMillis: Long): Long? {
        if (month !in 1..12 || day !in 1..31) return null
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentYear = nowCal.get(Calendar.YEAR)

        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.YEAR, currentYear)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, day.coerceIn(1, maxDay))
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (candidate.timeInMillis - nowMillis > THIRTY_DAYS_MILLIS) {
            candidate.set(Calendar.YEAR, currentYear - 1)
            candidate.set(Calendar.MONTH, month - 1)
            candidate.set(Calendar.DAY_OF_MONTH, 1)
            val prevMax = candidate.getActualMaximum(Calendar.DAY_OF_MONTH)
            candidate.set(Calendar.DAY_OF_MONTH, day.coerceIn(1, prevMax))
        }

        return candidate.timeInMillis
    }
}
