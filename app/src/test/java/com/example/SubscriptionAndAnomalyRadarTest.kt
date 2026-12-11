package com.example

import com.example.data.entity.Expense
import com.example.data.entity.RecurringExpense
import com.example.util.SubscriptionAndAnomalyRadarHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SubscriptionAndAnomalyRadarTest {

    private fun ts(year: Int, monthZero: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            clear()
            set(year, monthZero, day, 12, 0, 0)
        }.timeInMillis
    }

    @Test
    fun detectsHiddenMonthlySubscriptionAndRespectsDismissAndActiveRecurring() {
        val expenses = listOf(
            Expense(id = 1, title = "Spotify Family", amount = 12.99, categoryId = 6, categoryName = "Entertainment", timestamp = ts(2026, Calendar.JANUARY, 15)),
            Expense(id = 2, title = "Spotify Family", amount = 13.49, categoryId = 6, categoryName = "Entertainment", timestamp = ts(2026, Calendar.FEBRUARY, 14)),
            Expense(id = 3, title = "Netflix", amount = 11.99, categoryId = 6, categoryName = "Entertainment", timestamp = ts(2026, Calendar.JANUARY, 10)),
            Expense(id = 4, title = "Netflix", amount = 11.99, categoryId = 6, categoryName = "Entertainment", timestamp = ts(2026, Calendar.FEBRUARY, 10))
        )
        val activeRecurring = listOf(
            RecurringExpense(id = 10, title = "Netflix", amount = 11.99, categoryId = 6, categoryName = "Entertainment", dayOfMonth = 10, isActive = true)
        )

        val report = SubscriptionAndAnomalyRadarHelper.analyze(
            expenses = expenses,
            activeRecurring = activeRecurring,
            dismissedKeys = emptySet(),
            nowMillis = ts(2026, Calendar.FEBRUARY, 20)
        )

        assertEquals(1, report.hiddenSubscriptions.size)
        val cand = report.hiddenSubscriptions.first()
        assertEquals("Spotify Family", cand.displayTitle)
        assertEquals(14, cand.suggestedDayOfMonth)

        val dismissedReport = SubscriptionAndAnomalyRadarHelper.analyze(
            expenses = expenses,
            activeRecurring = activeRecurring,
            dismissedKeys = setOf(cand.normalizedKey),
            nowMillis = ts(2026, Calendar.FEBRUARY, 20)
        )
        assertTrue(dismissedReport.hiddenSubscriptions.isEmpty())
    }

    @Test
    fun detectsBillShockOnlyWithAtLeast3PriorMonthsHistory() {
        // 3 prior months averaging 100 EUR -> current month 140 EUR (+40% >= +25%)
        val enoughHistory = listOf(
            Expense(id = 1, title = "DEI", amount = 100.0, categoryId = 3, categoryName = "Bills & Home", timestamp = ts(2025, Calendar.NOVEMBER, 5)),
            Expense(id = 2, title = "DEI", amount = 95.0, categoryId = 3, categoryName = "Bills & Home", timestamp = ts(2025, Calendar.DECEMBER, 5)),
            Expense(id = 3, title = "DEI", amount = 105.0, categoryId = 3, categoryName = "Bills & Home", timestamp = ts(2026, Calendar.JANUARY, 5)),
            Expense(id = 4, title = "DEI", amount = 140.0, categoryId = 3, categoryName = "Bills & Home", timestamp = ts(2026, Calendar.FEBRUARY, 5))
        )
        val report = SubscriptionAndAnomalyRadarHelper.analyze(
            expenses = enoughHistory,
            activeRecurring = emptyList(),
            nowMillis = ts(2026, Calendar.FEBRUARY, 10)
        )
        assertEquals(1, report.billShocks.size)
        assertEquals(40, report.billShocks.first().increasePercent)

        // Only 2 prior months -> must NOT emit false positive
        val shortHistory = enoughHistory.drop(1)
        val shortReport = SubscriptionAndAnomalyRadarHelper.analyze(
            expenses = shortHistory,
            activeRecurring = emptyList(),
            nowMillis = ts(2026, Calendar.FEBRUARY, 10)
        )
        assertTrue(shortReport.billShocks.isEmpty())
    }

    @Test
    fun computesUpcoming7DayRenewalsCorrectly() {
        val recurring = listOf(
            RecurringExpense(id = 1, title = "Rent", amount = 600.0, categoryId = 3, categoryName = "Bills", dayOfMonth = 15, isActive = true),
            RecurringExpense(id = 2, title = "Gym", amount = 35.0, categoryId = 5, categoryName = "Health", dayOfMonth = 18, isActive = true),
            RecurringExpense(id = 3, title = "Far Bill", amount = 80.0, categoryId = 3, categoryName = "Bills", dayOfMonth = 28, isActive = true),
            RecurringExpense(id = 4, title = "Paused", amount = 50.0, categoryId = 3, categoryName = "Bills", dayOfMonth = 14, isActive = false)
        )
        val report = SubscriptionAndAnomalyRadarHelper.analyze(
            expenses = emptyList(),
            activeRecurring = recurring,
            nowMillis = ts(2026, Calendar.MARCH, 12)
        )
        assertEquals(2, report.upcomingRenewals7Days.size)
        assertEquals(635.0, report.upcomingRenewalsTotalAmount, 0.01)
    }
}
