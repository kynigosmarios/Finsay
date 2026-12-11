package com.example

import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.util.MonthlyPulseHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MonthlyPulseHelperTest {

    private fun ts(year: Int, monthZero: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            clear()
            set(year, monthZero, day, 12, 0, 0)
        }.timeInMillis
    }

    @Test
    fun computesPreviousMonthSavingsCategoryDeltasAndMemberContributions() {
        val members = listOf(
            FamilyMember(id = 1L, name = "Nikos"),
            FamilyMember(id = 2L, name = "Eleni")
        )
        val incomes = listOf(
            Income(id = 1, title = "Salary", amount = 2000.0, memberId = 1, memberName = "Nikos", timestamp = ts(2026, Calendar.FEBRUARY, 1))
        )
        val expenses = listOf(
            // January (two months ago)
            Expense(id = 1, title = "Supermarket", amount = 300.0, categoryId = 1, categoryName = "Supermarket", timestamp = ts(2026, Calendar.JANUARY, 10), payerMemberId = 1, payerMemberName = "Nikos"),
            Expense(id = 2, title = "Cinema", amount = 200.0, categoryId = 6, categoryName = "Entertainment", timestamp = ts(2026, Calendar.JANUARY, 15), payerMemberId = 2, payerMemberName = "Eleni"),
            // February (previous completed month relative to March 1)
            Expense(id = 3, title = "Supermarket", amount = 450.0, categoryId = 1, categoryName = "Supermarket", timestamp = ts(2026, Calendar.FEBRUARY, 10), payerMemberId = 1, payerMemberName = "Nikos"),
            Expense(id = 4, title = "Cinema", amount = 100.0, categoryId = 6, categoryName = "Entertainment", timestamp = ts(2026, Calendar.FEBRUARY, 15), payerMemberId = 2, payerMemberName = "Eleni")
        )

        val pulse = MonthlyPulseHelper.buildPreviousMonthPulse(
            expenses = expenses,
            incomes = incomes,
            members = members,
            nowMillis = ts(2026, Calendar.MARCH, 1)
        )

        assertEquals("2026-02", pulse.monthKey)
        assertEquals(2000.0, pulse.totalIncome, 0.01)
        assertEquals(550.0, pulse.totalExpenses, 0.01)
        assertEquals(1450.0, pulse.netSaved, 0.01)
        assertEquals(73, pulse.savingsRatePercent)
        assertNotNull(pulse.topIncreaseCategory)
        assertEquals("Supermarket", pulse.topIncreaseCategory!!.categoryName)
        assertNotNull(pulse.topDecreaseCategory)
        assertEquals("Entertainment", pulse.topDecreaseCategory!!.categoryName)
        assertTrue(pulse.isMultiMemberHousehold)
        assertEquals(2, pulse.memberContributions.size)
    }

    @Test
    fun triggersOnlyOnFirstDaysOfMonthAndOncePerMonthKey() {
        val march1 = ts(2026, Calendar.MARCH, 1)
        val march15 = ts(2026, Calendar.MARCH, 15)

        assertTrue(MonthlyPulseHelper.shouldShowMonthlyPulse(nowMillis = march1, lastShownMonthKey = null, hasData = true))
        assertFalse(MonthlyPulseHelper.shouldShowMonthlyPulse(nowMillis = march1, lastShownMonthKey = "2026-02", hasData = true))
        assertFalse(MonthlyPulseHelper.shouldShowMonthlyPulse(nowMillis = march1, lastShownMonthKey = null, hasData = false))
        assertFalse(MonthlyPulseHelper.shouldShowMonthlyPulse(nowMillis = march15, lastShownMonthKey = null, hasData = true))
    }
}
