package com.example

import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.Income
import com.example.data.entity.SPLIT_SETTLEMENT
import com.example.util.AnalyticsChartRange
import com.example.util.AnalyticsTimelineChartHelper
import com.example.util.Localization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AnalyticsTimelineChartTest {

    private fun ts(year: Int, monthOneBased: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthOneBased - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private val sampleCategories = listOf(
        ExpenseCategory(id = 1L, name = "Σούπερ Μάρκετ", iconKey = "shopping", monthlyBudget = 400.0, colorHex = 0xFF059669),
        ExpenseCategory(id = 2L, name = "Καφές & Φαγητό", iconKey = "coffee", monthlyBudget = 200.0, colorHex = 0xFFD97706),
        ExpenseCategory(id = 3L, name = "Λογαριασμοί", iconKey = "bolt", monthlyBudget = 300.0, colorHex = 0xFF2563EB)
    )

    @Test
    fun timelineBucketsAndTotalsRespectDayWeekMonthYearAllAndExcludeSettlements() {
        // Pinned "now": Wednesday, 15 April 2026, 15:00
        val now = ts(2026, 4, 15, 15, 0)

        val expenses = listOf(
            // Today (15 Apr 2026)
            Expense(id = 1L, title = "Coffee", amount = 10.0, categoryId = 2L, categoryName = "Καφές & Φαγητό", timestamp = ts(2026, 4, 15, 9, 0)),
            Expense(id = 2L, title = "Dinner", amount = 30.0, categoryId = 2L, categoryName = "Καφές & Φαγητό", timestamp = ts(2026, 4, 15, 20, 0)),
            // Split settlement today -> MUST be excluded!
            Expense(id = 3L, title = "Settlement", amount = 500.0, categoryId = 0L, categoryName = "Settlement", splitType = SPLIT_SETTLEMENT, timestamp = ts(2026, 4, 15, 14, 0)),
            // Earlier same week (Monday 13 Apr 2026)
            Expense(id = 4L, title = "Market", amount = 80.0, categoryId = 1L, categoryName = "Σούπερ Μάρκετ", timestamp = ts(2026, 4, 13, 11, 0)),
            // Earlier same month, different week (3 Apr 2026)
            Expense(id = 5L, title = "Power Bill", amount = 120.0, categoryId = 3L, categoryName = "Λογαριασμοί", timestamp = ts(2026, 4, 3, 10, 0)),
            // Earlier same year (10 Feb 2026)
            Expense(id = 6L, title = "Winter Market", amount = 200.0, categoryId = 1L, categoryName = "Σούπερ Μάρκετ", timestamp = ts(2026, 2, 10, 10, 0)),
            // Previous year (5 Nov 2025)
            Expense(id = 7L, title = "Old Expense", amount = 300.0, categoryId = 3L, categoryName = "Λογαριασμοί", timestamp = ts(2025, 11, 5, 10, 0))
        )

        val incomes = listOf(
            Income(id = 1L, title = "Bonus Today", amount = 100.0, memberId = 1L, memberName = "Me", category = "Bonus", timestamp = ts(2026, 4, 15, 13, 0)),
            Income(id = 2L, title = "Freelance Mon", amount = 250.0, memberId = 1L, memberName = "Me", category = "Freelance", timestamp = ts(2026, 4, 13, 16, 0)),
            Income(id = 3L, title = "Salary Apr", amount = 1500.0, memberId = 1L, memberName = "Me", category = "Salary", timestamp = ts(2026, 4, 1, 9, 0)),
            Income(id = 4L, title = "Salary Feb", amount = 1500.0, memberId = 1L, memberName = "Me", category = "Salary", timestamp = ts(2026, 2, 1, 9, 0)),
            Income(id = 5L, title = "Salary 2025", amount = 1400.0, memberId = 1L, memberName = "Me", category = "Salary", timestamp = ts(2025, 11, 1, 9, 0))
        )

        val el = Localization.Language.fromCode("EL")
        val en = Localization.Language.fromCode("EN")

        // DAY
        val dayData = AnalyticsTimelineChartHelper.buildTimelineChartData(expenses, incomes, AnalyticsChartRange.DAY, el, now)
        assertEquals(4, dayData.buckets.size)
        assertEquals(100.0, dayData.totalIncome, 0.01)
        assertEquals(40.0, dayData.totalExpense, 0.01) // 10 + 30 (500 settlement excluded)
        assertEquals(10.0, dayData.buckets[1].expense, 0.01) // 06-12
        assertEquals(100.0, dayData.buckets[2].income, 0.01) // 12-18
        assertEquals(30.0, dayData.buckets[3].expense, 0.01) // 18-24

        // WEEK (Mon 13 Apr .. Sun 19 Apr)
        val weekData = AnalyticsTimelineChartHelper.buildTimelineChartData(expenses, incomes, AnalyticsChartRange.WEEK, el, now)
        assertEquals(7, weekData.buckets.size)
        assertEquals(350.0, weekData.totalIncome, 0.01) // 100 + 250
        assertEquals(120.0, weekData.totalExpense, 0.01) // 80 + 10 + 30
        assertEquals(80.0, weekData.buckets[0].expense, 0.01) // Monday
        assertEquals(250.0, weekData.buckets[0].income, 0.01) // Monday
        assertEquals(40.0, weekData.buckets[2].expense, 0.01) // Wednesday

        // MONTH (April 2026 — DEFAULT)
        val monthData = AnalyticsTimelineChartHelper.buildTimelineChartData(expenses, incomes, AnalyticsChartRange.MONTH, el, now)
        assertEquals(4, monthData.buckets.size)
        assertEquals(listOf("1–7", "8–14", "15–21", "22–30"), monthData.buckets.map { it.label })
        assertEquals(1850.0, monthData.totalIncome, 0.01) // 1500 + 250 + 100
        assertEquals(240.0, monthData.totalExpense, 0.01) // 120 + 80 + 40
        assertEquals(1500.0, monthData.buckets[0].income, 0.01)
        assertEquals(120.0, monthData.buckets[0].expense, 0.01)
        assertEquals(80.0, monthData.buckets[1].expense, 0.01)
        assertEquals(40.0, monthData.buckets[2].expense, 0.01)

        // YEAR (2026)
        val yearData = AnalyticsTimelineChartHelper.buildTimelineChartData(expenses, incomes, AnalyticsChartRange.YEAR, en, now)
        assertEquals(12, yearData.buckets.size)
        assertEquals(3350.0, yearData.totalIncome, 0.01) // 1500 (Feb) + 1850 (Apr)
        assertEquals(440.0, yearData.totalExpense, 0.01) // 200 (Feb) + 240 (Apr)
        assertEquals(200.0, yearData.buckets[1].expense, 0.01) // Feb
        assertEquals(240.0, yearData.buckets[3].expense, 0.01) // Apr

        // ALL (spans 2025 & 2026 -> 2 year buckets)
        val allData = AnalyticsTimelineChartHelper.buildTimelineChartData(expenses, incomes, AnalyticsChartRange.ALL, en, now)
        assertEquals(listOf("2025", "2026"), allData.buckets.map { it.label })
        assertEquals(4750.0, allData.totalIncome, 0.01)
        assertEquals(740.0, allData.totalExpense, 0.01)
        assertEquals(300.0, allData.buckets[0].expense, 0.01)
        assertEquals(440.0, allData.buckets[1].expense, 0.01)
    }

    @Test
    fun categoryPieChartComputesAccurateSortedPercentagesAndHandlesFallbackCategories() {
        val now = ts(2026, 4, 15, 15, 0)
        val expenses = listOf(
            Expense(id = 1L, title = "Groceries", amount = 100.0, categoryId = 1L, categoryName = "Σούπερ Μάρκετ", timestamp = ts(2026, 4, 5)),
            Expense(id = 2L, title = "Power", amount = 250.0, categoryId = 3L, categoryName = "Λογαριασμοί", timestamp = ts(2026, 4, 10)),
            Expense(id = 3L, title = "Coffee", amount = 50.0, categoryId = 2L, categoryName = "Καφές & Φαγητό", timestamp = ts(2026, 4, 15)),
            Expense(id = 4L, title = "Legacy", amount = 100.0, categoryId = 999L, categoryName = "Ταξίδια", timestamp = ts(2026, 4, 12)),
            // Settlement excluded
            Expense(id = 5L, title = "Settle", amount = 500.0, categoryId = 0L, categoryName = "Settlement", splitType = SPLIT_SETTLEMENT, timestamp = ts(2026, 4, 12))
        )

        val pieData = AnalyticsTimelineChartHelper.buildCategoryPieData(
            expenses = expenses,
            categories = sampleCategories,
            range = AnalyticsChartRange.MONTH,
            lang = Localization.Language.fromCode("EL"),
            nowMillis = now
        )

        assertEquals(500.0, pieData.totalExpense, 0.01)
        assertEquals(4, pieData.slices.size)
        // Highest first: Λογαριασμοί 250 (50%)
        assertEquals("Λογαριασμοί", pieData.slices[0].rawName)
        assertEquals(50.0, pieData.slices[0].percentage, 0.01)
        // Total percentages add up to 100%
        assertEquals(100.0, pieData.slices.sumOf { it.percentage }, 0.01)
        // Unmatched category preserved
        assertTrue(pieData.slices.any { it.rawName == "Ταξίδια" && it.percentage == 20.0 })
    }

    @Test
    fun axisScaleAndCompactFormattersProduceCleanLabels() {
        assertEquals(100.0, AnalyticsTimelineChartHelper.computeNiceMaxY(0.0), 0.01)
        assertTrue(AnalyticsTimelineChartHelper.computeNiceMaxY(850.0) >= 850.0)
        assertEquals("0", AnalyticsTimelineChartHelper.formatCompactAxisAmount(0.0, "€"))
        assertEquals("500€", AnalyticsTimelineChartHelper.formatCompactAxisAmount(500.0, "€"))
        assertEquals("1.5k€", AnalyticsTimelineChartHelper.formatCompactAxisAmount(1500.0, "€"))
        assertEquals("12k€", AnalyticsTimelineChartHelper.formatCompactAxisAmount(12000.0, "€"))
    }

    @Test
    fun allTenLanguagesTranslateNewOverviewChartLabels() {
        val enLang = Localization.Language.fromCode("EN")
        val nlLang = Localization.Language.fromCode("NL")
        val keys = listOf(
            "Week" to "Εβδομάδα",
            "Income & Expenses Over Time" to "Έσοδα & Έξοδα στον Χρόνο",
            "Expenses by Category" to "Έξοδα ανά Κατηγορία",
            "No transactions recorded for this period." to "Δεν υπάρχουν κινήσεις σε αυτό το διάστημα."
        )
        Localization.Language.entries.forEach { lang ->
            keys.forEach { (en, el) ->
                val translated = Localization.tr(lang, en, el)
                assertTrue("Blank translation for $en in $lang", translated.isNotBlank())
                if (lang != enLang && !(lang == nlLang && en == "Week")) {
                    assertFalse(
                        "Missing translation for '$en' in $lang (fell back to English)",
                        translated == en
                    )
                }
            }
        }
    }
}
