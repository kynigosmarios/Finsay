package com.example

import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SPLIT_SETTLEMENT
import com.example.data.entity.excludingSettlements
import com.example.data.entity.isSettlement
import com.example.data.entity.totalRealExpenses
import com.example.ui.components.calculateCategoryBudgetStatuses
import com.example.util.AnalyticsForecastHelper
import com.example.util.ExpenseReportExporter
import com.example.util.Localization
import com.example.util.SavingsGoalAdvisorHelper
import com.example.util.SettleUpCalculator
import com.example.util.SettleUpShareFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SettleUpAccountingTest {

    private val memberA = FamilyMember(id = 1L, name = "Άννα", role = "Γονέας")
    private val memberB = FamilyMember(id = 2L, name = "Βασίλης", role = "Γονέας")
    private val members = listOf(memberA, memberB)

    private val groceriesCategory = ExpenseCategory(
        id = 10L,
        name = "Σούπερ Μάρκετ",
        iconKey = "cart",
        monthlyBudget = 120.0
    )
    private val otherCategory = ExpenseCategory(
        id = 7L,
        name = "Άλλο",
        iconKey = "other",
        monthlyBudget = 80.0
    )

    private fun currentMonthTimestamp(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 10)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `isSettlement identifies new SPLIT_SETTLEMENT and legacy transfers without false positives`() {
        val ts = currentMonthTimestamp()

        val newSettlement = Expense(
            id = 1L,
            title = "Εξόφληση: Άννα → Βασίλης",
            amount = 50.0,
            categoryId = otherCategory.id,
            categoryName = otherCategory.name,
            timestamp = ts,
            splitType = SPLIT_SETTLEMENT,
            memberIdsCsv = "2",
            memberNamesDisplay = "Βασίλης",
            payerMemberId = 1L,
            payerMemberName = "Άννα"
        )
        assertTrue(newSettlement.isSettlement)

        val legacySettlement = Expense(
            id = 2L,
            title = "Εξόφληση: Άννα → Βασίλης",
            amount = 50.0,
            categoryId = otherCategory.id,
            categoryName = otherCategory.name,
            timestamp = ts,
            splitType = "SPECIFIC_MEMBERS",
            memberIdsCsv = "2",
            memberNamesDisplay = "Βασίλης",
            note = "Εξόφληση οφειλής",
            payerMemberId = 1L,
            payerMemberName = "Άννα"
        )
        assertTrue(legacySettlement.isSettlement)

        val regularSharedExpense = Expense(
            id = 3L,
            title = "Σούπερ Μάρκετ",
            amount = 100.0,
            categoryId = groceriesCategory.id,
            categoryName = groceriesCategory.name,
            timestamp = ts,
            splitType = "ALL_FAMILY",
            payerMemberId = 2L,
            payerMemberName = "Βασίλης"
        )
        assertFalse(regularSharedExpense.isSettlement)

        val regularSpecificExpense = Expense(
            id = 4L,
            title = "Δώρο για Άννα",
            amount = 40.0,
            categoryId = otherCategory.id,
            categoryName = otherCategory.name,
            timestamp = ts,
            splitType = "SPECIFIC_MEMBERS",
            memberIdsCsv = "1",
            memberNamesDisplay = "Άννα",
            note = "Γενέθλια",
            payerMemberId = 2L,
            payerMemberName = "Βασίλης"
        )
        assertFalse(regularSpecificExpense.isSettlement)
    }

    @Test
    fun `when B pays 100 split 50-50 and A settles 50 to B, SettleUp shows 0 debt while totals, budgets, analytics and exports show 100`() {
        val ts = currentMonthTimestamp()
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)

        // Member B pays 100€ for shared groceries (50/50 with Member A)
        val groceriesExpense = Expense(
            id = 100L,
            title = "Σούπερ Μάρκετ",
            amount = 100.0,
            categoryId = groceriesCategory.id,
            categoryName = groceriesCategory.name,
            timestamp = ts,
            splitType = "ALL_FAMILY",
            memberIdsCsv = "1,2",
            memberNamesDisplay = "Όλα τα μέλη",
            splitAmountPerPerson = 50.0,
            payerMemberId = memberB.id,
            payerMemberName = memberB.name,
            payerMemberIdsCsv = "${memberB.id}",
            payerAmountsCsv = "${memberB.id}:100.00"
        )

        // Member A settles 50€ back to Member B
        val settlementTransfer = Expense(
            id = 101L,
            title = "Εξόφληση: Άννα → Βασίλης",
            amount = 50.0,
            categoryId = otherCategory.id,
            categoryName = otherCategory.name,
            timestamp = ts,
            splitType = SPLIT_SETTLEMENT,
            memberIdsCsv = "${memberB.id}",
            memberNamesDisplay = memberB.name,
            splitAmountPerPerson = 50.0,
            note = "Εξόφληση οφειλής",
            payerMemberId = memberA.id,
            payerMemberName = memberA.name,
            payerMemberIdsCsv = "${memberA.id}",
            payerAmountsCsv = "${memberA.id}:50.00"
        )

        val allRecords = listOf(groceriesExpense, settlementTransfer)
        val incomes = listOf(
            Income(
                id = 1L,
                title = "Μισθός",
                amount = 1000.0,
                memberId = memberA.id,
                memberName = memberA.name,
                category = "Μισθός",
                timestamp = ts
            )
        )

        // (a) Before settlement: A owes B 50€
        val beforeSettle = SettleUpCalculator.calculate(listOf(groceriesExpense), members)
        assertFalse(beforeSettle.isBalanced)
        assertEquals(1, beforeSettle.transfers.size)
        assertEquals(memberA.id, beforeSettle.transfers[0].fromMember.id)
        assertEquals(memberB.id, beforeSettle.transfers[0].toMember.id)
        assertEquals(50.0, beforeSettle.transfers[0].amount, 0.01)

        // (a) After settlement: SettleUpCalculator shows 0€ debt (balanced) AND totalHouseholdExpenses == 100€
        val afterSettle = SettleUpCalculator.calculate(allRecords, members)
        assertTrue(afterSettle.isBalanced)
        assertTrue(afterSettle.transfers.isEmpty())
        assertEquals(0.0, afterSettle.memberSummaries.first { it.member.id == memberA.id }.netBalance, 0.01)
        assertEquals(0.0, afterSettle.memberSummaries.first { it.member.id == memberB.id }.netBalance, 0.01)
        assertEquals(100.0, afterSettle.totalHouseholdExpenses, 0.01)

        // (b) Total Expenses, Net Balance & Savings Rate show 100€ (NOT 150€)
        val totalExpenses = allRecords.totalRealExpenses()
        val realExpenses = allRecords.excludingSettlements()
        assertEquals(1, realExpenses.size)
        assertEquals(100.0, totalExpenses, 0.01)
        val totalIncome = incomes.sumOf { it.amount }
        val netBalance = totalIncome - totalExpenses
        val savingsRate = (netBalance / totalIncome) * 100.0
        assertEquals(900.0, netBalance, 0.01)
        assertEquals(90.0, savingsRate, 0.01)

        // (b) Budgets: Groceries == 100€, Other ("Άλλο" where settlement was placed) == 0€ (NOT 50€)
        val budgetStatuses = calculateCategoryBudgetStatuses(
            expenses = allRecords,
            categories = listOf(groceriesCategory, otherCategory),
            nowMillis = ts
        )
        val groceriesBudget = budgetStatuses.first { it.category.id == groceriesCategory.id }
        val otherBudget = budgetStatuses.first { it.category.id == otherCategory.id }
        assertEquals(100.0, groceriesBudget.spent, 0.01)
        assertEquals(0.0, otherBudget.spent, 0.01)
        assertFalse(otherBudget.isWarning)
        assertFalse(otherBudget.isExceeded)

        // (b) Analytics Forecast shows selectedMonthExpenses == 100€ (NOT 150€)
        val forecast = AnalyticsForecastHelper.calculate(
            allExpenses = allRecords,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            selectedYear = year,
            selectedMonthZeroIndexed = month,
            nowMillis = ts
        )
        assertEquals(100.0, forecast.selectedMonthExpenses, 0.01)

        // (b) Savings Goal Advisor shows currentMonthExpenses == 100€ (NOT 150€)
        val advisor = SavingsGoalAdvisorHelper.calculateSummary(
            allExpenses = allRecords,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = ts
        )
        assertEquals(100.0, advisor.currentMonthExpenses, 0.01)
        assertEquals(900.0, advisor.currentMonthRawBalance, 0.01)

        // (b) CSV Export shows Total Expenses == 100.00 (NOT 150.00), lists Settlement separately, and shows balanced Settle-Up
        val csv = ExpenseReportExporter.generateCsv(
            expenses = allRecords,
            periodTitle = "Test Month",
            incomes = incomes,
            members = members,
            currencySymbol = "€",
            lang = Localization.Language.ENGLISH
        )
        assertTrue(csv.contains("\"Total Expenses\",100.00"))
        assertTrue(csv.contains("\"Net Balance\",900.00"))
        assertTrue(csv.contains("EXPENSES (1)"))
        assertTrue(csv.contains("TOTAL EXPENSES,,,,,100.00,"))
        assertTrue(csv.contains("Settlements (Excluded from Total Expenses) (1)"))
        assertTrue(csv.contains("All balances are settled up!"))
        assertFalse(csv.contains("150.00"))
    }

    @Test
    fun `settlement badge translation exists in all 10 supported languages`() {
        for (lang in Localization.Language.entries) {
            val badge = Localization.tr(lang, "Settlement", "Εξόφληση")
            assertTrue("Missing Settlement badge for ${lang.code}", badge.isNotBlank())
            if (lang != Localization.Language.ENGLISH) {
                assertTrue(
                    "Settlement badge for ${lang.code} should be localized, got $badge",
                    badge != "Settlement"
                )
            }
        }
    }

    @Test
    fun `settlement adjusts netBalance without inflating totalPaid or totalShare and unknown payer is not credited to first member`() {
        val ts = currentMonthTimestamp()
        val groceriesExpense = Expense(
            id = 200L,
            title = "Σούπερ Μάρκετ",
            amount = 100.0,
            categoryId = groceriesCategory.id,
            categoryName = groceriesCategory.name,
            timestamp = ts,
            splitType = "ALL_FAMILY",
            memberIdsCsv = "1,2",
            memberNamesDisplay = "Όλα τα μέλη",
            splitAmountPerPerson = 50.0,
            payerMemberId = memberB.id,
            payerMemberName = memberB.name
        )
        val settlementTransfer = Expense(
            id = 201L,
            title = "Εξόφληση: Άννα → Βασίλης",
            amount = 50.0,
            categoryId = otherCategory.id,
            categoryName = otherCategory.name,
            timestamp = ts,
            splitType = SPLIT_SETTLEMENT,
            memberIdsCsv = "${memberB.id}",
            memberNamesDisplay = memberB.name,
            splitAmountPerPerson = 50.0,
            payerMemberId = memberA.id,
            payerMemberName = memberA.name
        )

        val afterSettle = SettleUpCalculator.calculate(listOf(groceriesExpense, settlementTransfer), members)
        val summaryA = afterSettle.memberSummaries.first { it.member.id == memberA.id }
        val summaryB = afterSettle.memberSummaries.first { it.member.id == memberB.id }

        // Real expense totals stay strictly on real expenses (A paid 0, B paid 100, each share 50)
        assertEquals(0.0, summaryA.totalPaid, 0.01)
        assertEquals(50.0, summaryA.totalShare, 0.01)
        assertEquals(0.0, summaryA.netBalance, 0.01)

        assertEquals(100.0, summaryB.totalPaid, 0.01)
        assertEquals(50.0, summaryB.totalShare, 0.01)
        assertEquals(0.0, summaryB.netBalance, 0.01)

        // Deleted/unknown explicit payer (id = 999L) must NOT be attributed to memberA (first member)
        val orphanPayerExpense = Expense(
            id = 202L,
            title = "Παλιό έξοδο",
            amount = 60.0,
            categoryId = otherCategory.id,
            categoryName = otherCategory.name,
            timestamp = ts,
            splitType = "ALL_FAMILY",
            memberIdsCsv = "1,2",
            payerMemberId = 999L,
            payerMemberName = "Διαγραμμένο Μέλος"
        )
        val orphanResult = SettleUpCalculator.calculate(listOf(orphanPayerExpense), members)
        val orphanSummaryA = orphanResult.memberSummaries.first { it.member.id == memberA.id }
        assertEquals(0.0, orphanSummaryA.totalPaid, 0.01)
    }

    @Test
    fun `forecast excludes already-paid monthly recurring rent from variable pace so end-of-month projection is not inflated`() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.OCTOBER) // 31 days
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val day1Ts = cal.timeInMillis

        val rentRecurring = RecurringExpense(
            id = 10L,
            title = "Ενοίκιο",
            amount = 600.0,
            categoryId = otherCategory.id,
            categoryName = otherCategory.name,
            frequency = "MONTHLY",
            dayOfMonth = 1,
            isActive = true
        )
        val rentExpenseDay1 = Expense(
            id = 301L,
            title = "Ενοίκιο",
            amount = 600.0,
            categoryId = otherCategory.id,
            categoryName = otherCategory.name,
            timestamp = day1Ts
        )
        val coffeeExpenseDay1 = Expense(
            id = 302L,
            title = "Καφές",
            amount = 10.0,
            categoryId = groceriesCategory.id,
            categoryName = groceriesCategory.name,
            timestamp = day1Ts
        )

        val forecast = AnalyticsForecastHelper.calculate(
            allExpenses = listOf(rentExpenseDay1, coffeeExpenseDay1),
            allIncomes = emptyList(),
            recurringExpenses = listOf(rentRecurring),
            selectedYear = 2026,
            selectedMonthZeroIndexed = Calendar.OCTOBER,
            nowMillis = day1Ts
        )

        // Variable pace is 10€/day (excluding 600€ rent), so projected = 610 + 10 * 30 = 910€ (NOT 610 * 31 = 18,910€)
        assertEquals(610.0, forecast.selectedMonthExpenses, 0.01)
        assertEquals(910.0, forecast.projectedEndOfMonthExpenses, 0.01)
    }

    @Test
    fun `csv export neutralizes spreadsheet formula injection payloads`() {
        val ts = currentMonthTimestamp()
        val maliciousExpense = Expense(
            id = 401L,
            title = "=HYPERLINK(\"https://evil.example\",\"Click\")",
            amount = 12.5,
            categoryId = groceriesCategory.id,
            categoryName = "+SUM(A1:A5)",
            timestamp = ts,
            note = "@cmd|calc"
        )
        val csv = ExpenseReportExporter.generateCsv(
            expenses = listOf(maliciousExpense),
            periodTitle = "Test",
            incomes = emptyList(),
            members = members,
            currencySymbol = "€",
            lang = Localization.Language.ENGLISH
        )
        assertTrue(csv.contains("\"'=HYPERLINK("))
        assertTrue(csv.contains("\"'+SUM(A1:A5)\""))
        assertTrue(csv.contains("\"'@cmd|calc\""))
    }

    @Test
    fun `settle up share formatter outputs clean localized summary for shared household`() {
        val ts = currentMonthTimestamp()
        val sharedExpense = Expense(
            id = 501L,
            title = "Σούπερ Μάρκετ",
            amount = 80.0,
            categoryId = groceriesCategory.id,
            categoryName = groceriesCategory.name,
            timestamp = ts,
            splitType = "ALL_FAMILY",
            memberIdsCsv = "1,2",
            payerMemberId = memberB.id,
            payerMemberName = memberB.name
        )
        val result = SettleUpCalculator.calculate(listOf(sharedExpense), members)
        val text = SettleUpShareFormatter.formatShareText(
            householdName = "Οικογένεια",
            periodLabel = "Μάιος 2026",
            result = result,
            currencyCode = "EUR",
            lang = Localization.Language.GREEK
        )
        assertTrue(text.contains("Οικογένεια"))
        assertTrue(text.contains("Μάιος 2026"))
        assertTrue(text.contains("Άννα → Βασίλης"))
        assertTrue(text.contains("40,00 €"))
    }
}
