package com.example

import com.example.data.entity.Expense
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.util.CashflowCalendarHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CashflowCalendarHelperTest {

    private fun ts(year: Int, monthZero: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            clear()
            set(year, monthZero, day, 10, 0, 0)
        }.timeInMillis
    }

    @Test
    fun computesDailyRunningBalanceAndFlagsNegativeCashflowDay() {
        val incomes = listOf(
            Income(id = 1, title = "Salary", amount = 1000.0, memberId = 1, memberName = "Nikos", timestamp = ts(2026, Calendar.MARCH, 1))
        )
        val expenses = listOf(
            Expense(id = 1, title = "Supermarket", amount = 400.0, categoryId = 1, categoryName = "Supermarket", timestamp = ts(2026, Calendar.MARCH, 5))
        )
        val recurring = listOf(
            RecurringExpense(id = 10, title = "Rent", amount = 750.0, categoryId = 3, categoryName = "Bills", dayOfMonth = 22, isActive = true)
        )

        val cal = CashflowCalendarHelper.buildMonthCalendar(
            year = 2026,
            monthZeroIndexed = Calendar.MARCH,
            expenses = expenses,
            incomes = incomes,
            recurringExpenses = recurring,
            nowMillis = ts(2026, Calendar.MARCH, 10)
        )

        assertEquals(31, cal.days.size)
        assertEquals(1000.0, cal.days[0].projectedRunningBalance, 0.01)
        assertEquals(600.0, cal.days[4].projectedRunningBalance, 0.01)
        val day22 = cal.days[21]
        assertEquals(-150.0, day22.projectedRunningBalance, 0.01)
        assertTrue(day22.isNegativeDay)
        assertEquals(22, cal.firstLowOrNegativeDay)
    }

    @Test
    fun avoidsDoubleCountingRecurringBillAlreadyRecordedThisMonth() {
        val incomes = listOf(
            Income(id = 1, title = "Salary", amount = 1500.0, memberId = 1, memberName = "Nikos", timestamp = ts(2026, Calendar.APRIL, 1))
        )
        val expenses = listOf(
            Expense(id = 1, title = "Rent", amount = 500.0, categoryId = 3, categoryName = "Bills", timestamp = ts(2026, Calendar.APRIL, 3))
        )
        val recurring = listOf(
            RecurringExpense(id = 10, title = "Rent", amount = 500.0, categoryId = 3, categoryName = "Bills", dayOfMonth = 15, isActive = true)
        )

        val cal = CashflowCalendarHelper.buildMonthCalendar(
            year = 2026,
            monthZeroIndexed = Calendar.APRIL,
            expenses = expenses,
            incomes = incomes,
            recurringExpenses = recurring,
            nowMillis = ts(2026, Calendar.APRIL, 5)
        )

        assertEquals(1000.0, cal.days[14].projectedRunningBalance, 0.01)
        assertFalse(cal.days[14].hasExpenseOrBill)
    }

    @Test
    fun handlesLeapYearFebruaryDayCount() {
        val cal2024 = CashflowCalendarHelper.buildMonthCalendar(
            year = 2024,
            monthZeroIndexed = Calendar.FEBRUARY,
            expenses = emptyList(),
            incomes = emptyList(),
            recurringExpenses = emptyList(),
            nowMillis = ts(2024, Calendar.FEBRUARY, 1)
        )
        val cal2025 = CashflowCalendarHelper.buildMonthCalendar(
            year = 2025,
            monthZeroIndexed = Calendar.FEBRUARY,
            expenses = emptyList(),
            incomes = emptyList(),
            recurringExpenses = emptyList(),
            nowMillis = ts(2025, Calendar.FEBRUARY, 1)
        )
        assertEquals(29, cal2024.days.size)
        assertEquals(28, cal2025.days.size)
    }
}
