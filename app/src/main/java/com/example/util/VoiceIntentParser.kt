package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.SPLIT_SETTLEMENT
import java.util.Locale

/**
 * 100% on-device voice intent classifier & parser supporting:
 * 1. INCOME ("Μπήκε μισθός 1400", "Salary 2000", "Gehalt 2500", ...)
 * 2. SETTLEMENT ("Έδωσα 40 στην Ελένη", "Paid 40 to Maria", "I paid John 30", ...)
 * 3. EXPENSE (delegates cleanly to existing GreekVoiceParser)
 */
object VoiceIntentParser {

    enum class IntentType {
        EXPENSE,
        INCOME,
        SETTLEMENT
    }

    data class ParsedVoiceIncome(
        val title: String,
        val amount: Double,
        val category: String,
        val memberId: Long,
        val memberName: String,
        val timestamp: Long,
        val originalPrompt: String
    )

    data class ParsedVoiceSettlement(
        val fromMember: FamilyMember?,
        val toMember: FamilyMember?,
        val amount: Double,
        val timestamp: Long,
        val originalPrompt: String,
        val needsConfirmation: Boolean
    ) {
        fun toSettlementExpense(lang: Localization.Language = Localization.Language.GREEK): Expense? {
            val from = fromMember ?: return null
            val to = toMember ?: return null
            if (from.id == to.id || amount <= 0.0) return null
            val prefix = Localization.tr(lang, "Settlement", "Εξόφληση")
            return Expense(
                id = 0L,
                title = "$prefix: ${from.name} → ${to.name}",
                amount = amount,
                categoryId = 0L,
                categoryName = prefix,
                timestamp = timestamp,
                splitType = SPLIT_SETTLEMENT,
                memberIdsCsv = "${to.id}",
                memberNamesDisplay = to.name,
                splitAmountPerPerson = amount,
                originalVoicePrompt = originalPrompt,
                note = Localization.tr(lang, "Debt settlement transfer", "Εξόφληση οφειλής"),
                payerMemberId = from.id,
                payerMemberName = from.name,
                payerMemberIdsCsv = "${from.id}",
                payerAmountsCsv = "${from.id}:${String.format(Locale.US, "%.2f", amount)}"
            )
        }
    }

    sealed class ParsedVoiceIntent {
        data class ExpenseIntent(val expenses: List<ParsedVoiceExpense>) : ParsedVoiceIntent()
        data class IncomeIntent(val income: ParsedVoiceIncome) : ParsedVoiceIntent()
        data class SettlementIntent(val settlement: ParsedVoiceSettlement) : ParsedVoiceIntent()
    }

    private val INCOME_KEYWORDS = listOf(
        // Greek
        "μισθος", "μισθοδοσια", "μπηκε μισθος", "μπηκαν", "μπηκε", "εσοδο", "εσοδα",
        "πληρωθηκα", "επιδομα", "επιδοτηση", "μπονους", "δωρο χριστουγεννων", "δωρο πασχα",
        "ενοικιο που πηρα", "εισπραξη", "εισεπραξα", "μερισμα", "επιστροφη φορου",
        // English
        "salary", "paycheck", "income", "received salary", "got paid", "bonus", "dividend", "tax refund", "freelance payment",
        // German
        "gehalt", "einkommen", "lohn", "bonus", "ruckerstattung",
        // Spanish
        "salario", "sueldo", "nomina", "ingreso", "ingresos",
        // French
        "salaire", "revenu", "revenus", "prime",
        // Italian
        "stipendio", "entrata", "entrate", "reddito",
        // Dutch
        "salaris", "inkomen", "inkomsten", "loon",
        // Polish
        "wyplata", "wynagrodzenie", "pensja", "przychod", "dochod",
        // Portuguese
        "salario", "receita", "rendimento", "ordenado",
        // Romanian
        "salariu", "venit", "venituri"
    )

    private val SETTLEMENT_VERB_PHRASES = listOf(
        // Greek
        "εδωσα", "εστειλα", "μετεφερα", "εξοφλησα", "ξεχρεωσα", "εβαλα στον", "εβαλα στην", "εβαλα στο",
        // English
        "settled", "settle", "paid back", "repaid", "transferred to", "sent to", "gave to", "paid to",
        // German
        "uberwiesen", "zuruckgezahlt", "ausgeglichen", "gegeben an",
        // Spanish
        "pague a", "envie a", "transferi a", "liquide",
        // French
        "rembourse", "vire a", "envoye a", "paye a",
        // Italian
        "rimborsato", "inviato a", "trasferito a", "pagato a",
        // Dutch
        "terugbetaald", "overgemaakt aan", "betaald aan",
        // Polish
        "oddalem", "oddalam", "przelalem", "przelalam", "rozliczylem",
        // Portuguese
        "paguei a", "transferi para", "enviei para", "acertei",
        // Romanian
        "am platit lui", "am transferat lui", "am trimis lui", "am dat lui"
    )

    private val RECIPIENT_PREPOSITIONS = listOf(
        "στον", "στην", "στη", "στο", "προς",
        "to", "an", "a", "para", "aan", "lui", "dla"
    )

    fun parse(
        prompt: String,
        categories: List<ExpenseCategory>,
        incomeCategories: List<ExpenseCategory> = emptyList(),
        allMembers: List<FamilyMember> = emptyList(),
        preferredDefaultPayers: List<FamilyMember> = emptyList(),
        lang: Localization.Language = Localization.Language.GREEK,
        nowMillis: Long = System.currentTimeMillis()
    ): ParsedVoiceIntent {
        val trimmed = prompt.trim()
        val norm = GreekVoiceParser.normalizeGreek(trimmed)
        val dateExtraction = GreekVoiceParser.extractDate(norm, nowMillis)
        val amount = extractVoiceAmount(dateExtraction.cleanedNorm)

        // 1. Check SETTLEMENT first if explicit settlement verb + recipient cues (and >= 2 members OR explicit verb)
        if (amount > 0.0 && isSettlementPhrase(dateExtraction.cleanedNorm, allMembers)) {
            val defaultFrom = preferredDefaultPayers.firstOrNull() ?: allMembers.firstOrNull()
            val (fromMember, toMember) = resolveSettlementMembers(
                cleanedNorm = dateExtraction.cleanedNorm,
                allMembers = allMembers,
                defaultFrom = defaultFrom
            )
            val needsConfirm = toMember == null || fromMember == null || fromMember.id == toMember.id
            return ParsedVoiceIntent.SettlementIntent(
                ParsedVoiceSettlement(
                    fromMember = fromMember,
                    toMember = toMember,
                    amount = amount,
                    timestamp = dateExtraction.timestamp,
                    originalPrompt = trimmed,
                    needsConfirmation = needsConfirm
                )
            )
        }

        // 2. Check INCOME intent
        if (amount > 0.0 && isIncomePhrase(dateExtraction.cleanedNorm)) {
            val matchedIncomeCat = matchIncomeCategory(dateExtraction.cleanedNorm, incomeCategories, lang)
            val matchedMember = matchSingleMember(dateExtraction.cleanedNorm, allMembers)
                ?: preferredDefaultPayers.firstOrNull()
                ?: allMembers.firstOrNull()
            val cleanTitle = buildCleanIncomeTitle(trimmed, matchedIncomeCat)
            return ParsedVoiceIntent.IncomeIntent(
                ParsedVoiceIncome(
                    title = cleanTitle,
                    amount = amount,
                    category = matchedIncomeCat,
                    memberId = matchedMember?.id ?: 0L,
                    memberName = matchedMember?.name ?: Localization.familyShared(lang),
                    timestamp = dateExtraction.timestamp,
                    originalPrompt = trimmed
                )
            )
        }

        // 3. Default: EXPENSE (existing GreekVoiceParser pipeline, 100% preserved)
        val expenses = GreekVoiceParser.parseMultiple(
            prompt = trimmed,
            categories = categories,
            allMembers = allMembers,
            preferredDefaultPayers = preferredDefaultPayers,
            lang = lang
        )
        return ParsedVoiceIntent.ExpenseIntent(expenses)
    }

    private fun isIncomePhrase(norm: String): Boolean {
        return INCOME_KEYWORDS.any { kw ->
            if (kw.contains(' ')) norm.contains(kw) else GreekVoiceParser.containsWord(norm, kw)
        }
    }

    private fun isSettlementPhrase(norm: String, allMembers: List<FamilyMember>): Boolean {
        val hasSettlementVerb = SETTLEMENT_VERB_PHRASES.any { phrase ->
            if (phrase.contains(' ')) norm.contains(phrase) else GreekVoiceParser.containsWord(norm, phrase)
        }
        if (!hasSettlementVerb) return false
        val hasRecipientCue = RECIPIENT_PREPOSITIONS.any { prep -> GreekVoiceParser.containsWord(norm, prep) }
        val mentionsAnyMember = allMembers.any { memberMatches(norm, it) }
        return hasRecipientCue || mentionsAnyMember
    }

    private fun resolveSettlementMembers(
        cleanedNorm: String,
        allMembers: List<FamilyMember>,
        defaultFrom: FamilyMember?
    ): Pair<FamilyMember?, FamilyMember?> {
        if (allMembers.isEmpty()) return defaultFrom to null

        // Look for a member name specifically AFTER a recipient preposition ("στην Ελένη", "to Maria")
        var toMember: FamilyMember? = null
        for (prep in RECIPIENT_PREPOSITIONS) {
            val idx = Regex("(?:^|\\s)${Regex.escape(prep)}\\s+").find(cleanedNorm)?.range?.last
            if (idx != null && idx + 1 < cleanedNorm.length) {
                val afterPrep = cleanedNorm.substring(idx + 1)
                val foundAfter = allMembers.firstOrNull { memberMatchesAtStartOrNear(afterPrep, it) }
                if (foundAfter != null) {
                    toMember = foundAfter
                    break
                }
            }
        }

        // If no preposition match, look for any mentioned member different from defaultFrom
        val mentioned = allMembers.filter { memberMatches(cleanedNorm, it) }
        if (toMember == null && mentioned.size == 1) {
            val candidate = mentioned.first()
            if (defaultFrom == null || candidate.id != defaultFrom.id) {
                toMember = candidate
            }
        } else if (toMember == null && mentioned.size >= 2) {
            // Order of appearance in text: first = from, second = to
            val sortedByPos = mentioned.sortedBy { m -> firstMemberMatchIndex(cleanedNorm, m) }
            return sortedByPos[0] to sortedByPos[1]
        }

        // Determine fromMember: if another member was mentioned before the recipient, use them; else defaultFrom
        val fromMember = mentioned.firstOrNull { m -> toMember == null || m.id != toMember.id }
            ?: defaultFrom?.takeIf { toMember == null || it.id != toMember.id }
            ?: allMembers.firstOrNull { toMember == null || it.id != toMember.id }

        return fromMember to toMember
    }

    private fun memberMatches(normText: String, member: FamilyMember): Boolean {
        val tokens = buildMemberSearchTokens(member)
        return tokens.any { tok ->
            tok.length >= 2 && (
                GreekVoiceParser.containsWord(normText, tok) ||
                    (tok.length >= 4 && normText.contains(tok.dropLast(1)))
                )
        }
    }

    private fun memberMatchesAtStartOrNear(afterPrep: String, member: FamilyMember): Boolean {
        val snippet = afterPrep.trim().split(Regex("\\s+")).take(3).joinToString(" ")
        return memberMatches(snippet, member)
    }

    private fun firstMemberMatchIndex(normText: String, member: FamilyMember): Int {
        val tokens = buildMemberSearchTokens(member)
        var best = Int.MAX_VALUE
        for (tok in tokens) {
            if (tok.length < 2) continue
            val stem = if (tok.length >= 4) tok.dropLast(1) else tok
            val idx = normText.indexOf(stem)
            if (idx in 0 until best) best = idx
        }
        return best
    }

    private fun buildMemberSearchTokens(member: FamilyMember): List<String> {
        val list = mutableListOf<String>()
        val nameNorm = GreekVoiceParser.normalizeGreek(member.name).trim()
        if (nameNorm.isNotBlank()) list.add(nameNorm)
        member.voiceKeywords.split(",", ";")
            .map { GreekVoiceParser.normalizeGreek(it).trim() }
            .filter { it.isNotBlank() }
            .forEach { list.add(it) }
        return list.distinct()
    }

    private fun matchSingleMember(normText: String, allMembers: List<FamilyMember>): FamilyMember? {
        return allMembers.firstOrNull { memberMatches(normText, it) }
    }

    private fun matchIncomeCategory(
        norm: String,
        incomeCategories: List<ExpenseCategory>,
        lang: Localization.Language
    ): String {
        for (cat in incomeCategories) {
            val catNorm = GreekVoiceParser.normalizeGreek(cat.name)
            if (catNorm.length >= 3 && GreekVoiceParser.containsWord(norm, catNorm)) {
                return cat.name
            }
            val kws = cat.voiceKeywords.split(",", ";")
                .map { GreekVoiceParser.normalizeGreek(it).trim() }
                .filter { it.length >= 3 }
            if (kws.any { GreekVoiceParser.containsWord(norm, it) }) {
                return cat.name
            }
        }
        return when {
            listOf("μισθ", "salary", "paycheck", "gehalt", "salario", "salaire", "stipendio", "salaris", "wyplat", "salariu")
                .any { norm.contains(it) } -> Localization.translateCategory("Salary", lang)
            listOf("ενοικ", "rent", "miete", "loyer", "affitto", "alquiler", "chirie")
                .any { norm.contains(it) } -> Localization.translateCategory("Rent", lang)
            listOf("μπονους", "bonus", "δωρ", "gift", "prime", "geschenk")
                .any { norm.contains(it) } -> Localization.translateCategory("Bonus / Gift", lang)
            listOf("επιδομ", "επιδοτ", "subsid", "allowance", "zuschuss", "toeslag")
                .any { norm.contains(it) } -> Localization.translateCategory("Subsidy / Allowance", lang)
            listOf("μερισμ", "dividend", "επενδ", "invest")
                .any { norm.contains(it) } -> Localization.translateCategory("Investments", lang)
            else -> incomeCategories.firstOrNull()?.name ?: Localization.translateCategory("Salary", lang)
        }
    }

    private fun buildCleanIncomeTitle(original: String, fallbackCategory: String): String {
        val cleaned = original
            .replace(Regex("""\b\d+(?:[.,]\d{1,2})?\b"""), "")
            .replace(Regex("""[€$£]"""), "")
            .replace(Regex("""\b(ευρω|ευρώ|euro|euros|dollars|pounds)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return if (cleaned.length >= 2) cleaned.replaceFirstChar { it.uppercase() } else fallbackCategory
    }

    private fun extractVoiceAmount(norm: String): Double {
        val numericMatch = Regex("""\b(\d+(?:\.\d{1,2})?)\b""").find(norm)
        val parsedNum = numericMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        if (parsedNum != null && parsedNum > 0.0) return parsedNum

        // Fallback to GreekVoiceParser for spoken number words (e.g. "πενήντα ευρώ")
        val fallback = GreekVoiceParser.parse(norm, emptyList(), emptyList())
        return fallback.amount.coerceAtLeast(0.0)
    }
}
