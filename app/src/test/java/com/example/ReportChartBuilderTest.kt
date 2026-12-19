package com.example

import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.SPLIT_SETTLEMENT
import com.example.util.ExpenseReportExporter
import com.example.util.Localization
import com.example.util.ReportChartBuilder
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportChartBuilderTest {

    private fun ts(year: Int, monthZeroIndexed: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroIndexed, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun emptyOrZeroOrNanInputs_produceNoChartsAndNeverCrashOrEmitNaN() {
        val emptyBundle = ReportChartBuilder.buildCharts(
            expenses = emptyList(),
            incomes = emptyList(),
            members = emptyList(),
            lang = Localization.Language.GREEK
        )
        assertFalse(emptyBundle.hasAnyChart)
        assertNull(emptyBundle.pieChart)
        assertNull(emptyBundle.barChart)
        assertEquals("", ReportChartBuilder.renderChartsHtmlSection(emptyBundle, "€", Localization.Language.GREEK))

        // Corrupt / NaN / Infinity / zero / settlement-only expenses must also safely yield empty bundle
        val dirtyExpenses = listOf(
            Expense(id = 1, title = "NaN", amount = Double.NaN, categoryId = 1L, categoryName = "Food", timestamp = ts(2026, 0, 10)),
            Expense(id = 2, title = "Inf", amount = Double.POSITIVE_INFINITY, categoryId = 1L, categoryName = "Food", timestamp = ts(2026, 0, 11)),
            Expense(id = 3, title = "Zero", amount = 0.0, categoryId = 1L, categoryName = "Food", timestamp = ts(2026, 0, 12)),
            Expense(
                id = 4,
                title = "Settlement",
                amount = 100.0,
                categoryId = 0L,
                categoryName = "Εξόφληση",
                splitType = SPLIT_SETTLEMENT,
                timestamp = ts(2026, 0, 12)
            )
        )
        val dirtyBundle = ReportChartBuilder.buildCharts(dirtyExpenses, emptyList(), emptyList(), Localization.Language.ENGLISH)
        assertFalse(dirtyBundle.hasAnyChart)
        assertNull(dirtyBundle.pieChart)
        assertNull(dirtyBundle.barChart)
    }

    @Test
    fun singleCategoryExpense_rendersValidCirclePieAndFallbackComparisonBar() {
        val expenses = listOf(
            Expense(id = 1, title = "Supermarket", amount = 85.50, categoryId = 1L, categoryName = "Σούπερ Μάρκετ", timestamp = ts(2026, 4, 15))
        )
        val incomes = listOf(
            Income(id = 1, title = "Salary", amount = 1200.0, memberId = 1L, memberName = "Alex", category = "Μισθός", timestamp = ts(2026, 4, 15))
        )

        val bundle = ReportChartBuilder.buildCharts(expenses, incomes, emptyList(), Localization.Language.ENGLISH)
        assertTrue(bundle.hasAnyChart)

        val pie = bundle.pieChart
        assertNotNull(pie)
        assertEquals(1, pie!!.slices.size)
        assertEquals(100.0, pie.slices.first().percentage, 0.01)
        assertEquals(85.50, pie.totalAmount, 0.01)

        val bar = bundle.barChart
        assertNotNull(bar)
        assertFalse(bar!!.isDualSeries)
        assertEquals(2, bar.items.size)
        assertTrue(bar.maxAxisValue >= 1200.0)

        val svgHtml = ReportChartBuilder.renderChartsHtmlSection(bundle, "$", Localization.Language.ENGLISH)
        assertTrue("Single slice pie must draw a full <circle>", svgHtml.contains("<circle "))
        assertTrue("Active currency symbol must appear in chart output", svgHtml.contains("$"))
        assertFalse("Must never contain NaN", svgHtml.contains("NaN"))
        assertFalse("Must never contain Infinity", svgHtml.contains("Infinity"))
    }

    @Test
    fun multiMonthExpensesAndIncomes_producePieAndDualSeriesMonthlyBarChart() {
        val expenses = listOf(
            Expense(id = 1, title = "Rent Jan", amount = 600.0, categoryId = 1L, categoryName = "Σπίτι", timestamp = ts(2026, 0, 5)),
            Expense(id = 2, title = "Food Jan", amount = 200.0, categoryId = 2L, categoryName = "Φαγητό", timestamp = ts(2026, 0, 12)),
            Expense(id = 3, title = "Rent Feb", amount = 600.0, categoryId = 1L, categoryName = "Σπίτι", timestamp = ts(2026, 1, 5)),
            Expense(id = 4, title = "Travel Mar", amount = 300.0, categoryId = 3L, categoryName = "Μετακίνηση", timestamp = ts(2026, 2, 10)),
            // Settlement must be excluded from both pie and bar totals
            Expense(id = 5, title = "Settle", amount = 500.0, categoryId = 0L, categoryName = "Εξόφληση", splitType = SPLIT_SETTLEMENT, timestamp = ts(2026, 2, 11))
        )
        val incomes = listOf(
            Income(id = 1, title = "Sal Jan", amount = 1500.0, memberId = 1L, memberName = "Alex", category = "Μισθός", timestamp = ts(2026, 0, 1)),
            Income(id = 2, title = "Sal Feb", amount = 1500.0, memberId = 1L, memberName = "Alex", category = "Μισθός", timestamp = ts(2026, 1, 1)),
            Income(id = 3, title = "Sal Mar", amount = 1600.0, memberId = 1L, memberName = "Alex", category = "Μισθός", timestamp = ts(2026, 2, 1))
        )

        val bundle = ReportChartBuilder.buildCharts(expenses, incomes, emptyList(), Localization.Language.GREEK)
        val pie = bundle.pieChart!!
        assertEquals(3, pie.slices.size)
        assertEquals(1700.0, pie.totalAmount, 0.01)
        assertEquals(1200.0, pie.slices.first().amount, 0.01)

        val bar = bundle.barChart!!
        assertTrue(bar.isDualSeries)
        assertEquals(3, bar.items.size)
        assertEquals(1500.0, bar.items[0].primaryValue, 0.01)
        assertEquals(800.0, bar.items[0].secondaryValue, 0.01)
        assertEquals(1600.0, bar.items[2].primaryValue, 0.01)
        assertEquals(300.0, bar.items[2].secondaryValue, 0.01)
    }

    @Test
    fun moreThanEightCategories_mergesRemainderIntoOtherSlice() {
        val expenses = (1..10).map { i ->
            Expense(
                id = i.toLong(),
                title = "Exp $i",
                amount = (100 - i * 5).toDouble(),
                categoryId = i.toLong(),
                categoryName = "Category $i",
                timestamp = ts(2026, 3, i)
            )
        }
        val bundle = ReportChartBuilder.buildCharts(expenses, emptyList(), emptyList(), Localization.Language.ENGLISH)
        val pie = bundle.pieChart!!
        assertEquals(8, pie.slices.size)
        assertEquals("Other", pie.slices.last().label)
        val sumPercentages = pie.slices.sumOf { it.percentage }
        assertEquals(100.0, sumPercentages, 0.05)
    }

    @Test
    fun generateExcelHtml_embedsChartsAndBlocksHtmlAndFormulaInjection() {
        val maliciousCategory = "=CMD|'/C calc'!A0<script>alert(1)</script>"
        val maliciousMember = "<img src=x onerror=alert(1)>"
        val members = listOf(
            FamilyMember(id = 1, name = maliciousMember),
            FamilyMember(id = 2, name = "Maria")
        )
        val expenses = listOf(
            Expense(
                id = 1,
                title = "=SUM(1,2)<svg onload=alert(1)>",
                amount = 50.0,
                categoryId = 1L,
                categoryName = maliciousCategory,
                payerMemberId = 1,
                payerMemberName = maliciousMember,
                memberIdsCsv = "1,2",
                memberNamesDisplay = "$maliciousMember, Maria",
                timestamp = ts(2026, 5, 10)
            )
        )

        val html = ExpenseReportExporter.generateExcelHtml(
            expenses = expenses,
            periodTitle = "June 2026",
            incomes = emptyList(),
            members = members,
            currencySymbol = "£",
            householdName = "My Home",
            lang = Localization.Language.ENGLISH
        )

        assertTrue("Excel HTML must include charts section", html.contains("class=\"charts-section\""))
        assertTrue("Excel HTML must include inline SVG charts", html.contains("<svg xmlns=\"http://www.w3.org/2000/svg\""))
        assertTrue("Excel HTML must use active currency symbol £", html.contains("£"))
        assertFalse("Raw <script> must never appear", html.contains("<script>"))
        assertFalse("Raw <img must never appear", html.contains("<img "))
        assertFalse("Raw <svg onload must never appear", html.contains("<svg onload"))
        assertFalse("Must never contain NaN", html.contains("NaN"))
        assertTrue("Formula payload must be neutralized with leading quote", html.contains("&#39;=CMD") || html.contains("'=CMD"))
    }
}
