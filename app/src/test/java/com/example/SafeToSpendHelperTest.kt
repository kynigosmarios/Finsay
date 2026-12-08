package com.example

import com.example.data.entity.Expense
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SPLIT_SETTLEMENT
import com.example.data.entity.SavingsGoal
import com.example.util.Localization
import com.example.util.SafeToSpendBaseSource
import com.example.util.SafeToSpendHelper
import com.example.util.SavingsGoalExpenseLinkHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SafeToSpendHelperTest {

    private fun millis(year: Int, monthZeroIndexed: Int, day: Int, hour: Int = 12): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroIndexed, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun autoDetectsPaydayOn11thAndCalculatesRemainingDaysBeforeNextPayday() {
        // User gets paid on the 11th every month (Sep, Oct, Nov). Today is Dec 5 (before Dec 11 payday!).
        val now = millis(2026, Calendar.DECEMBER, 5)
        val incomes = listOf(
            Income(title = "Salary", amount = 1400.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.SEPTEMBER, 11)),
            Income(title = "Salary", amount = 1400.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.OCTOBER, 11)),
            Income(title = "Salary", amount = 1400.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.NOVEMBER, 11))
        )
        // Spent 1100 inside Nov 11..Dec 4, plus 10 today (Dec 5)
        val expenses = listOf(
            Expense(title = "Living", amount = 1100.0, categoryId = 1L, categoryName = "General", timestamp = millis(2026, Calendar.NOVEMBER, 20)),
            Expense(title = "Lunch", amount = 10.0, categoryId = 1L, categoryName = "Food", timestamp = millis(2026, Calendar.DECEMBER, 5))
        )

        val result = SafeToSpendHelper.calculate(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )

        assertTrue(result.isAutoPaydayCycle)
        assertEquals(11, result.cycleStartDay)
        assertEquals(SafeToSpendBaseSource.CYCLE_INCOME, result.baseSource)
        assertEquals(1400.0, result.actualCycleIncome, 0.001)
        // Remaining days: Dec 5, 6, 7, 8, 9, 10 -> 6 days!
        assertEquals(6, result.remainingDaysIncludingToday)
        // Start of day pool = 1400 - 1100 = 300 -> 300 / 6 = 50.00 morning limit -> minus 10.00 today = 40.00!
        assertEquals(300.0, result.remainingPoolStartOfDay, 0.001)
        assertEquals(50.0, result.dailyLimitStartOfDay, 0.001)
        assertEquals(10.0, result.variableSpentToday, 0.001)
        assertEquals(40.0, result.suggestedDailyLimitToday, 0.001)
        assertFalse(result.isTodayLimitExceeded)
        assertFalse(result.isCycleOverspent)
    }

    @Test
    fun twoSalaryCouplePredictsSecondPaycheckAndEnforcesGraceGuardrail() {
        val incomes = listOf(
            // Sep, Oct, Nov: 1st = 1000, 15th = 1000 (total 2000/month)
            Income(title = "Salary A", amount = 1000.0, memberId = 1L, memberName = "A", timestamp = millis(2026, Calendar.SEPTEMBER, 1)),
            Income(title = "Salary B", amount = 1000.0, memberId = 2L, memberName = "B", timestamp = millis(2026, Calendar.SEPTEMBER, 15)),
            Income(title = "Salary A", amount = 1000.0, memberId = 1L, memberName = "A", timestamp = millis(2026, Calendar.OCTOBER, 1)),
            Income(title = "Salary B", amount = 1000.0, memberId = 2L, memberName = "B", timestamp = millis(2026, Calendar.OCTOBER, 15)),
            Income(title = "Salary A", amount = 1000.0, memberId = 1L, memberName = "A", timestamp = millis(2026, Calendar.NOVEMBER, 1)),
            Income(title = "Salary B", amount = 1000.0, memberId = 2L, memberName = "B", timestamp = millis(2026, Calendar.NOVEMBER, 15)),
            // Dec: only Salary A has arrived so far on Dec 1
            Income(title = "Salary A", amount = 1000.0, memberId = 1L, memberName = "A", timestamp = millis(2026, Calendar.DECEMBER, 1))
        )

        // On Dec 5 (before 15th): expects remaining 1000 -> totalCycleBase = 2000
        val earlyResult = SafeToSpendHelper.calculate(
            allExpenses = emptyList(),
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = millis(2026, Calendar.DECEMBER, 5)
        )
        assertEquals(SafeToSpendBaseSource.CYCLE_PLUS_EXPECTED, earlyResult.baseSource)
        assertEquals(1000.0, earlyResult.actualCycleIncome, 0.001)
        assertEquals(1000.0, earlyResult.expectedUpcomingIncome, 0.001)
        assertEquals(2000.0, earlyResult.totalCycleBase, 0.001)

        // On Dec 20 (past 15th + 3 grace days, and 2nd salary still didn't arrive): stops predicting!
        val lateResult = SafeToSpendHelper.calculate(
            allExpenses = emptyList(),
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = millis(2026, Calendar.DECEMBER, 20)
        )
        assertEquals(SafeToSpendBaseSource.CYCLE_INCOME, lateResult.baseSource)
        assertEquals(0.0, lateResult.expectedUpcomingIncome, 0.001)
        assertEquals(1000.0, lateResult.totalCycleBase, 0.001)
    }

    @Test
    fun autoDetectsRegularMonthlyBillsButIgnoresFrequentCoffeeAndPaidBills() {
        val now = millis(2026, Calendar.DECEMBER, 12) // 20 days remaining (12..31)
        val incomes = listOf(
            Income(title = "Salary", amount = 2000.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.OCTOBER, 1)),
            Income(title = "Salary", amount = 2000.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.NOVEMBER, 1)),
            Income(title = "Salary", amount = 2000.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.DECEMBER, 1))
        )

        val expenses = mutableListOf(
            // Regular monthly bill NOT in RecurringExpense: "Ενοίκιο" paid around 20th in Oct & Nov
            Expense(title = "Ενοίκιο Οκτωβρίου", amount = 500.0, categoryId = 1L, categoryName = "Housing", timestamp = millis(2026, Calendar.OCTOBER, 20)),
            Expense(title = "Ενοίκιο Νοεμβρίου", amount = 500.0, categoryId = 1L, categoryName = "Housing", timestamp = millis(2026, Calendar.NOVEMBER, 20)),
            // Regular monthly bill "ΔΕΗ" around 22nd in Oct & Nov
            Expense(title = "ΔΕΗ 10/2026", amount = 100.0, categoryId = 2L, categoryName = "Bills", timestamp = millis(2026, Calendar.OCTOBER, 22)),
            Expense(title = "ΔΕΗ 11/2026", amount = 100.0, categoryId = 2L, categoryName = "Bills", timestamp = millis(2026, Calendar.NOVEMBER, 22)),
            // One-off large expense only in Nov -> must NOT be treated as recurring!
            Expense(title = "Service Αυτοκινήτου", amount = 450.0, categoryId = 3L, categoryName = "Car", timestamp = millis(2026, Calendar.NOVEMBER, 25))
        )
        // Frequent coffee (4x/month) -> must NOT be treated as fixed bill!
        for (d in listOf(3, 10, 17, 24)) {
            expenses.add(Expense(title = "Καφές", amount = 20.0, categoryId = 4L, categoryName = "Cafe", timestamp = millis(2026, Calendar.OCTOBER, d)))
            expenses.add(Expense(title = "Καφές", amount = 20.0, categoryId = 4L, categoryName = "Cafe", timestamp = millis(2026, Calendar.NOVEMBER, d)))
        }

        val beforePaid = SafeToSpendHelper.calculate(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )

        // Should detect Ενοίκιο (500) + ΔΕΗ (100) = 600, ignoring Καφές and Service
        assertEquals(600.0, beforePaid.detectedUpcomingBills, 0.001)
        assertEquals(2, beforePaid.detectedUpcomingBillNames.size)
        // 2000 - 600 = 1400 / 20 = 70.00/day
        assertEquals(70.0, beforePaid.suggestedDailyLimitToday, 0.001)

        // Now user pays Ενοίκιο Δεκεμβρίου (500) TODAY (Dec 12):
        // It must leave detectedUpcomingBills AND NOT wipe out today's 70.00 discretionary envelope!
        expenses.add(Expense(title = "Ενοίκιο Δεκεμβρίου", amount = 500.0, categoryId = 1L, categoryName = "Housing", timestamp = millis(2026, Calendar.DECEMBER, 12)))
        val afterPaidToday = SafeToSpendHelper.calculate(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )

        assertEquals(100.0, afterPaidToday.detectedUpcomingBills, 0.001) // only ΔΕΗ left
        assertEquals(500.0, afterPaidToday.fixedOrGoalSpentToday, 0.001)
        assertEquals(0.0, afterPaidToday.variableSpentToday, 0.001)
        assertEquals(70.0, afterPaidToday.suggestedDailyLimitToday, 0.001)
    }

    @Test
    fun excludesSettlementsAndDeduplicatesGoalDeposits() {
        val now = millis(2026, Calendar.DECEMBER, 12) // 20 days remaining
        val incomes = listOf(
            Income(title = "Salary", amount = 1000.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.DECEMBER, 1))
        )
        val depositExpense = Expense(
            cloudId = SavingsGoalExpenseLinkHelper.buildGoalDepositCloudId("goal_1", "abc"),
            title = "Goal: Vacation",
            amount = 150.0,
            categoryId = 5L,
            categoryName = "Savings & Goals",
            timestamp = millis(2026, Calendar.DECEMBER, 8)
        )
        val settlement = Expense(
            title = "Settlement",
            amount = 300.0,
            categoryId = 0L,
            categoryName = "Settlement",
            splitType = SPLIT_SETTLEMENT,
            timestamp = millis(2026, Calendar.DECEMBER, 9)
        )
        // Goal needs 1200 over 6 months (200/month). 150 already deposited -> only 50 reserve left
        val goals = listOf(
            SavingsGoal(title = "Vacation", targetAmount = 1350.0, currentAmount = 150.0, deadlineDate = "05/2027")
        )

        val result = SafeToSpendHelper.calculate(
            allExpenses = listOf(depositExpense, settlement),
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = goals,
            nowMillis = now
        )

        assertEquals(150.0, result.spentBeforeTodayInCycle, 0.001)
        assertEquals(150.0, result.alreadyDepositedToGoalsInCycle, 0.001)
        assertEquals(50.0, result.remainingSavingsReserve, 0.001)
        // 1000 - 150 - 50 = 800 / 20 = 40.0
        assertEquals(800.0, result.remainingPoolStartOfDay, 0.001)
        assertEquals(40.0, result.suggestedDailyLimitToday, 0.001)
    }

    @Test
    fun todayLimitExceededShowsZeroTodayWhileRemainingWithinCycle() {
        val now = millis(2026, Calendar.DECEMBER, 22) // 10 days remaining
        val incomes = listOf(
            Income(title = "Salary", amount = 1000.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.DECEMBER, 1))
        )
        val expenses = listOf(
            Expense(title = "Supermarket", amount = 120.0, categoryId = 1L, categoryName = "Food", timestamp = millis(2026, Calendar.DECEMBER, 22))
        )

        val result = SafeToSpendHelper.calculate(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )

        // Morning limit = 1000 / 10 = 100. Spent 120 today -> 0 today, NOT cycle overspent!
        assertEquals(100.0, result.dailyLimitStartOfDay, 0.001)
        assertEquals(120.0, result.variableSpentToday, 0.001)
        assertEquals(0.0, result.suggestedDailyLimitToday, 0.001)
        assertTrue(result.isTodayLimitExceeded)
        assertFalse(result.isCycleOverspent)
    }

    @Test
    fun previousCycleSurplusFallbackWorksWhenNoIncomeOrExpectedPaydayExists() {
        // Freelancer got paid once on Nov 2 (1000), spent 400 -> +600 surplus.
        // Today is Dec 20 (past Nov 2 + 3 grace days, so expectedUpcomingIncome = 0), no Dec income yet.
        val now = millis(2026, Calendar.DECEMBER, 20) // 12 days remaining (20..31)
        val incomes = listOf(
            Income(title = "Invoice", amount = 1000.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.NOVEMBER, 2))
        )
        val expenses = listOf(
            Expense(title = "Nov Living", amount = 400.0, categoryId = 1L, categoryName = "General", timestamp = millis(2026, Calendar.NOVEMBER, 10))
        )

        val result = SafeToSpendHelper.calculate(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )

        assertEquals(SafeToSpendBaseSource.PREVIOUS_CYCLE_SURPLUS, result.baseSource)
        assertEquals(600.0, result.previousCycleSurplusUsed, 0.001)
        assertEquals(50.0, result.suggestedDailyLimitToday, 0.001) // 600 / 12 = 50.0
    }

    @Test
    fun fallsBackToMonthlyBudgetAndHandlesEmptyDataGracefully() {
        val now = millis(2026, Calendar.DECEMBER, 22) // 10 days remaining
        val withBudget = SafeToSpendHelper.calculate(
            allExpenses = listOf(
                Expense(title = "Market", amount = 250.0, categoryId = 1L, categoryName = "Food", timestamp = millis(2026, Calendar.DECEMBER, 5))
            ),
            allIncomes = emptyList(),
            recurringExpenses = listOf(
                RecurringExpense(title = "Internet", amount = 50.0, categoryId = 2L, categoryName = "Bills", frequency = "MONTHLY", dayOfMonth = 25, isActive = true)
            ),
            savingsGoals = emptyList(),
            totalMonthlyBudget = 1000.0,
            nowMillis = now
        )

        assertEquals(SafeToSpendBaseSource.MONTHLY_BUDGET, withBudget.baseSource)
        // 1000 - 250 - 50 = 700 / 10 = 70.0
        assertEquals(70.0, withBudget.suggestedDailyLimitToday, 0.001)

        val empty = SafeToSpendHelper.calculate(
            allExpenses = emptyList(),
            allIncomes = emptyList(),
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            totalMonthlyBudget = 0.0,
            nowMillis = now
        )
        assertEquals(SafeToSpendBaseSource.NONE, empty.baseSource)
        assertFalse(empty.hasBaseData)
        assertFalse(empty.isInitialEstimate)
        assertEquals(0.0, empty.suggestedDailyLimitToday, 0.001)
    }

    @Test
    fun flagsFirstMonthAsInitialEstimateAndClearsOnceHistoryIsEstablished() {
        // 1) First month user with income logged today -> hasBaseData=true, isInitialEstimate=true
        val dec10 = millis(2026, Calendar.DECEMBER, 10)
        val firstMonth = SafeToSpendHelper.calculate(
            allExpenses = listOf(
                Expense(title = "Coffee", amount = 5.0, categoryId = 1L, categoryName = "Food", timestamp = dec10)
            ),
            allIncomes = listOf(
                Income(title = "Salary", amount = 1200.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.DECEMBER, 1))
            ),
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = dec10
        )
        assertTrue(firstMonth.hasBaseData)
        assertFalse(firstMonth.hasHistoricalCycleData)
        assertTrue(firstMonth.isInitialEstimate)

        // 2) Brand-new user who joined Nov 28 and is now on Dec 2 (only 4 days of history crossing month boundary) -> still initial estimate!
        val dec2 = millis(2026, Calendar.DECEMBER, 2)
        val crossMonthNewUser = SafeToSpendHelper.calculate(
            allExpenses = listOf(
                Expense(title = "Coffee", amount = 4.0, categoryId = 1L, categoryName = "Food", timestamp = millis(2026, Calendar.NOVEMBER, 28))
            ),
            allIncomes = listOf(
                Income(title = "Salary", amount = 1200.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.DECEMBER, 1))
            ),
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = dec2
        )
        assertTrue(crossMonthNewUser.hasBaseData)
        assertFalse(crossMonthNewUser.hasHistoricalCycleData)
        assertTrue(crossMonthNewUser.isInitialEstimate)

        // 3) Established user with prior cycle activity >= 21 days ago -> no longer initial estimate
        val established = SafeToSpendHelper.calculate(
            allExpenses = listOf(
                Expense(title = "Groceries", amount = 80.0, categoryId = 1L, categoryName = "Food", timestamp = millis(2026, Calendar.NOVEMBER, 5))
            ),
            allIncomes = listOf(
                Income(title = "Salary", amount = 1200.0, memberId = 1L, memberName = "Alex", timestamp = millis(2026, Calendar.DECEMBER, 1))
            ),
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = dec10
        )
        assertTrue(established.hasBaseData)
        assertTrue(established.hasHistoricalCycleData)
        assertFalse(established.isInitialEstimate)
    }

    @Test
    fun allTenLanguagesTranslateSuggestedDailyLimitKeys() {
        val codes = listOf("EN", "EL", "DE", "ES", "FR", "IT", "NL", "PL", "PT", "RO")
        val initialEstimateEn = "Initial estimate: During the first month, this is based on your current entries. After 1–2 months of use, accuracy improves automatically as the app learns your payday and regular bills."
        val initialEstimateEl = "Αρχική εκτίμηση: Τον πρώτο μήνα ο υπολογισμός βασίζεται στις τρέχουσες καταχωρήσεις σου. Μετά από 1–2 μήνες χρήσης, η ακρίβεια βελτιώνεται αυτόματα καθώς η εφαρμογή μαθαίνει τη μισθοδοσία και τους τακτικούς σου λογαριασμούς."
        val onboardingEn = "Once you start logging entries, the app uses your current period right away and refines predictions automatically over the first 1–2 months."
        val onboardingEl = "Μόλις ξεκινήσεις τις καταχωρήσεις, ο υπολογισμός ενεργοποιείται άμεσα για την τρέχουσα περίοδο και βελτιώνεται αυτόματα μέσα στους πρώτους 1–2 μήνες."
        for (code in codes) {
            val lang = Localization.Language.fromCode(code)
            val label = Localization.tr(lang, "Suggested daily limit:", "Προτεινόμενο ημερήσιο όριο:")
            assertTrue("Missing label for $code", label.isNotBlank())
            if (code != "EN") {
                assertNotEquals("Untranslated label for $code", "Suggested daily limit:", label)
            }
            val bills = Localization.tr(lang, "Estimated regular bills", "Εκτιμώμενοι τακτικοί λογαριασμοί")
            assertTrue("Missing bills label for $code", bills.isNotBlank())
            if (code != "EN") {
                assertNotEquals("Untranslated bills label for $code", "Estimated regular bills", bills)
            }
            val initialNotice = Localization.tr(lang, initialEstimateEn, initialEstimateEl)
            assertTrue("Missing initial estimate notice for $code", initialNotice.isNotBlank())
            if (code != "EN") {
                assertNotEquals("Untranslated initial estimate notice for $code", initialEstimateEn, initialNotice)
            }
            val onboardingNotice = Localization.tr(lang, onboardingEn, onboardingEl)
            assertTrue("Missing onboarding notice for $code", onboardingNotice.isNotBlank())
            if (code != "EN") {
                assertNotEquals("Untranslated onboarding notice for $code", onboardingEn, onboardingNotice)
            }
        }
    }
}
