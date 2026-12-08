package com.example

import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.util.GreekVoiceParser
import com.example.util.Localization
import com.example.util.VoiceDateExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class VoiceMultiExpenseAndDateTest {

    private val categories = listOf(
        ExpenseCategory(id = 1L, name = "Καφέδες", voiceKeywords = "καφέδες, καφές, coffee"),
        ExpenseCategory(id = 2L, name = "Δώρα", voiceKeywords = "δώρο, δώρα, γενεθλίων, gift"),
        ExpenseCategory(id = 3L, name = "Φαγητό", voiceKeywords = "γύρος, φαγητό, delivery, σουβλάκι, dinner"),
        ExpenseCategory(id = 4L, name = "Σούπερ μάρκετ", voiceKeywords = "σούπερ μάρκετ, σουπερ μαρκετ, groceries")
    )

    private val members = listOf(
        FamilyMember(id = 1L, name = "Γιώργος", role = "Γονέας"),
        FamilyMember(id = 2L, name = "Μαρία", role = "Γονέας"),
        FamilyMember(id = 3L, name = "Νίκος", role = "Παιδί")
    )

    private fun calMillis(year: Int, month1Based: Int, day: Int, hour: Int = 12): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun extractYmd(millis: Long): Triple<Int, Int, Int> {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun parsesExactThreeExpenseGreekPromptWithDatesAndCleanTitlesAndPeople() {
        val now = calMillis(2026, 12, 2)
        val prompt =
            "4€ καφέδες 29 Νοεμβρίου Γιώργος Μαρία για Γιώργος Μαρία, " +
                "26€ δώρο γενεθλίων για την Μαρία 30 Νοεμβρίου Γιώργος για Μαρία, " +
                "12€ γύρος, 30 Νοεμβρίου Γιώργος Μαρία, αφορά τον γιώργο Μαρία"

        val results = GreekVoiceParser.parseMultiple(
            prompt = prompt,
            categories = categories,
            allMembers = members,
            nowMillis = now
        )

        assertEquals("Expected exactly 3 expenses", 3, results.size)

        // Expense 1: 4€ καφέδες 29 Νοεμβρίου Γιώργος Μαρία για Γιώργος Μαρία
        val e1 = results[0]
        assertEquals(4.0, e1.amount, 0.01)
        assertEquals(Triple(2026, 11, 29), extractYmd(e1.timestamp))
        assertFalse("Date leak in e1 title: '${e1.title}'", e1.title.contains("29") || e1.title.contains("Νοεμ", ignoreCase = true))
        assertTrue("Expected coffee in e1 title: '${e1.title}'", e1.title.contains("Καφέ", ignoreCase = true))
        assertEquals("1,2", e1.payerMemberIdsCsv)
        assertEquals(setOf(1L, 2L), e1.memberIds.toSet())

        // Expense 2: 26€ δώρο γενεθλίων για την Μαρία 30 Νοεμβρίου Γιώργος για Μαρία
        val e2 = results[1]
        assertEquals(26.0, e2.amount, 0.01)
        assertEquals(Triple(2026, 11, 30), extractYmd(e2.timestamp))
        assertFalse("Date leak in e2 title: '${e2.title}'", e2.title.contains("30") || e2.title.contains("Νοεμ", ignoreCase = true))
        assertTrue("Expected birthday gift in e2 title: '${e2.title}'", e2.title.contains("Δώρο", ignoreCase = true))
        assertEquals(1L, e2.payerMemberId)
        assertEquals("Γιώργος", e2.payerMemberName)
        assertEquals(listOf(2L), e2.memberIds)
        assertEquals("Μαρία", e2.memberNamesDisplay)

        // Expense 3: 12€ γύρος, 30 Νοεμβρίου Γιώργος Μαρία, αφορά τον γιώργο Μαρία
        val e3 = results[2]
        assertEquals(12.0, e3.amount, 0.01)
        assertEquals(Triple(2026, 11, 30), extractYmd(e3.timestamp))
        assertFalse("Date leak in e3 title: '${e3.title}'", e3.title.contains("30") || e3.title.contains("Νοεμ", ignoreCase = true))
        assertTrue("Expected gyros in e3 title: '${e3.title}'", e3.title.contains("Γύρος", ignoreCase = true))
        assertEquals("1,2", e3.payerMemberIdsCsv)
        assertEquals(setOf(1L, 2L), e3.memberIds.toSet())
    }

    @Test
    fun parsesTwoGreekExpensesTrailingAmountsJoinedByKai() {
        val now = calMillis(2026, 12, 2)
        val results = GreekVoiceParser.parseMultiple(
            prompt = "καφές 3,5 και σούπερ μάρκετ 42",
            categories = categories,
            allMembers = members,
            nowMillis = now
        )

        assertEquals(2, results.size)
        assertEquals(3.50, results[0].amount, 0.01)
        assertEquals(42.0, results[1].amount, 0.01)
        assertEquals(1L, results[0].categoryId)
        assertEquals(4L, results[1].categoryId)
    }

    @Test
    fun parsesTwoEnglishExpensesWithRelativeAndCalendarDates() {
        val now = calMillis(2026, 12, 2)
        val results = GreekVoiceParser.parseMultiple(
            prompt = "coffee 4.50 yesterday and groceries 38 November 29",
            categories = categories,
            allMembers = members,
            lang = Localization.Language.ENGLISH,
            nowMillis = now
        )

        assertEquals(2, results.size)
        assertEquals(4.50, results[0].amount, 0.01)
        assertEquals(Triple(2026, 12, 1), extractYmd(results[0].timestamp))
        assertFalse("Yesterday leaked in title: '${results[0].title}'", results[0].title.contains("yesterday", ignoreCase = true))

        assertEquals(38.0, results[1].amount, 0.01)
        assertEquals(Triple(2026, 11, 29), extractYmd(results[1].timestamp))
        assertFalse("Date leaked in title: '${results[1].title}'", results[1].title.contains("29") || results[1].title.contains("November", ignoreCase = true))
    }

    @Test
    fun singleExpensesNeverFalseSplit() {
        val now = calMillis(2026, 12, 2)

        val r1 = GreekVoiceParser.parseMultiple("15€ φαγητό Γιώργος και Μαρία", categories, members, nowMillis = now)
        assertEquals(1, r1.size)
        assertEquals(15.0, r1[0].amount, 0.01)

        val r2 = GreekVoiceParser.parseMultiple("3,50€ καφές", categories, members, nowMillis = now)
        assertEquals(1, r2.size)
        assertEquals(3.50, r2[0].amount, 0.01)

        val r3 = GreekVoiceParser.parseMultiple("4 ευρώ και 30 λεπτά καφές", categories, members, nowMillis = now)
        assertEquals(1, r3.size)
        assertEquals(4.30, r3[0].amount, 0.01)
    }

    @Test
    fun dateBeforeAmountDoesNotConfuseAmountAndStripsFromTitle() {
        val now = calMillis(2026, 12, 2)
        val result = GreekVoiceParser.parse(
            prompt = "29 Νοεμβρίου 4€ καφές",
            categories = categories,
            allMembers = members,
            nowMillis = now
        )

        assertEquals(4.0, result.amount, 0.01)
        assertEquals(Triple(2026, 11, 29), extractYmd(result.timestamp))
        assertFalse("Date leaked into title: '${result.title}'", result.title.contains("29") || result.title.contains("Νοεμ", ignoreCase = true))
        assertTrue("Expected coffee in title: '${result.title}'", result.title.contains("Καφέ", ignoreCase = true))
    }

    @Test
    fun smartYearRolloverWhenSpokenDateIsOver30DaysInFuture() {
        // Spoken on January 10, 2026: "29 Νοεμβρίου" should resolve to Nov 29, 2025
        val jan10_2026 = calMillis(2026, 1, 10)
        val extracted = VoiceDateExtractor.extract("29 Νοεμβρίου 4€ καφές", nowMillis = jan10_2026)

        assertTrue(extracted.hasExplicitDate)
        assertEquals(Triple(2025, 11, 29), extractYmd(extracted.timestamp))
        assertFalse(extracted.cleanedOriginal.contains("29"))
        assertFalse(extracted.cleanedOriginal.contains("Νοεμ", ignoreCase = true))
    }

    @Test
    fun supportsNumericAndMultiLanguageRelativeDates() {
        val now = calMillis(2026, 5, 15)

        val numeric = VoiceDateExtractor.extract("12/05 18€ pizza", nowMillis = now)
        assertTrue(numeric.hasExplicitDate)
        assertEquals(Triple(2026, 5, 12), extractYmd(numeric.timestamp))
        assertEquals("18€ pizza", numeric.cleanedOriginal)

        val spanish = VoiceDateExtractor.extract("ayer 12€ cena", nowMillis = now)
        assertTrue(spanish.hasExplicitDate)
        assertEquals(Triple(2026, 5, 14), extractYmd(spanish.timestamp))
        assertFalse(spanish.cleanedOriginal.contains("ayer", ignoreCase = true))

        val german = VoiceDateExtractor.extract("gestern 9€ kaffee", nowMillis = now)
        assertTrue(german.hasExplicitDate)
        assertEquals(Triple(2026, 5, 14), extractYmd(german.timestamp))
        assertFalse(german.cleanedOriginal.contains("gestern", ignoreCase = true))

        val french = VoiceDateExtractor.extract("29 novembre 25€ restaurant", nowMillis = calMillis(2026, 12, 2))
        assertTrue(french.hasExplicitDate)
        assertEquals(Triple(2026, 11, 29), extractYmd(french.timestamp))
        assertFalse(french.cleanedOriginal.contains("novembre", ignoreCase = true))
    }
}
