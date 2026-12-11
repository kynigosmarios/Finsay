package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.excludingSettlements
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure JVM helper computing a day-by-day Cashflow Calendar (1..28/29/30/31) for any month.
 * Combines actual recorded incomes, actual recorded expenses (excluding settlements),
 * and upcoming active recurring bills (without double-counting already recorded bills)
 * to calculate the projected daily running balance and flag low/negative cashflow days.
 */
object CashflowCalendarHelper {

    data class CashflowDayItem(
        val id: String,
        val title: String,
        val amount: Double,
        val isIncome: Boolean,
        val isProjectedRecurring: Boolean,
        val categoryLabel: String
    )

    data class CashflowDayCell(
        val dayOfMonth: Int,
        val dayOfWeekIso: Int, // 1=Mon .. 7=Sun
        val incomeTotal: Double,
        val expenseTotal: Double,
        val projectedRecurringTotal: Double,
        val netDayDelta: Double,
        val projectedRunningBalance: Double,
        val isLowBalanceDay: Boolean,
        val isNegativeDay: Boolean,
        val isToday: Boolean,
        val items: List<CashflowDayItem>
    ) {
        val hasIncome: Boolean get() = incomeTotal > 0.0
        val hasExpenseOrBill: Boolean get() = (expenseTotal + projectedRecurringTotal) > 0.0
    }

    data class MonthlyCashflowCalendar(
        val year: Int,
        val monthZeroIndexed: Int,
        val firstDayOffsetMondayZero: Int, // 0=Mon .. 6=Sun
        val days: List<CashflowDayCell>,
        val totalIncome: Double,
        val totalOutflow: Double,
        val lowestProjectedBalance: Double,
        val firstLowOrNegativeDay: Int?
    )

    fun buildMonthCalendar(
        year: Int,
        monthZeroIndexed: Int,
        expenses: List<Expense>,
        incomes: List<Income>,
        recurringExpenses: List<RecurringExpense>,
        openingBalance: Double = 0.0,
        lowBalanceThresholdRatio: Double = 0.10,
        nowMillis: Long = System.currentTimeMillis()
    ): MonthlyCashflowCalendar {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroIndexed.coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstIso = calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
        val firstOffset = (firstIso - 1).coerceIn(0, 6)

        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isCurrentMonth = nowCal.get(Calendar.YEAR) == year && nowCal.get(Calendar.MONTH) == monthZeroIndexed
        val isFutureMonth = (year * 12 + monthZeroIndexed) > (nowCal.get(Calendar.YEAR) * 12 + nowCal.get(Calendar.MONTH))
        val todayDom = if (isCurrentMonth) nowCal.get(Calendar.DAY_OF_MONTH) else if (isFutureMonth) 0 else 99

        val monthExpenses = expenses.excludingSettlements().filter { exp ->
            val c = Calendar.getInstance().apply { timeInMillis = exp.timestamp }
            c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) == monthZeroIndexed && exp.amount > 0.0
        }
        val monthIncomes = incomes.filter { inc ->
            val c = Calendar.getInstance().apply { timeInMillis = inc.timestamp }
            c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) == monthZeroIndexed && inc.amount > 0.0
        }

        val expensesByDay = monthExpenses.groupBy { exp ->
            Calendar.getInstance().apply { timeInMillis = exp.timestamp }.get(Calendar.DAY_OF_MONTH)
        }
        val incomesByDay = monthIncomes.groupBy { inc ->
            Calendar.getInstance().apply { timeInMillis = inc.timestamp }.get(Calendar.DAY_OF_MONTH)
        }

        val recordedTitleKeysThisMonth = monthExpenses
            .map { SubscriptionAndAnomalyRadarHelper.normalizeMerchantKey(it.title) }
            .filter { it.isNotBlank() }
            .toSet()

        // Project active recurring bills onto their scheduled day(s) of this month (skip if already recorded this month)
        val projectedByDay = mutableMapOf<Int, MutableList<RecurringExpense>>()
        if (isCurrentMonth || isFutureMonth) {
            for (rec in recurringExpenses) {
                if (!rec.isActive || rec.amount <= 0.0) continue
                val recKey = SubscriptionAndAnomalyRadarHelper.normalizeMerchantKey(rec.title)
                val alreadyRecorded = isCurrentMonth && recKey.isNotBlank() && recordedTitleKeysThisMonth.contains(recKey)
                if (alreadyRecorded) continue

                val dueDays = computeRecurringDaysInMonth(rec, year, monthZeroIndexed, daysInMonth)
                for (d in dueDays) {
                    if (isCurrentMonth && d < todayDom) continue
                    projectedByDay.getOrPut(d) { mutableListOf() }.add(rec)
                }
            }
        }

        val totalMonthlyIncome = monthIncomes.sumOf { it.amount }
        val lowThreshold = (totalMonthlyIncome * lowBalanceThresholdRatio).coerceAtLeast(50.0)

        var runningBalance = openingBalance
        var totalOutflow = 0.0
        var lowestBalance = Double.MAX_VALUE
        var firstWarningDay: Int? = null
        val cells = mutableListOf<CashflowDayCell>()

        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            val isoDow = calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))

            val dayIncs = incomesByDay[day].orEmpty()
            val dayExps = expensesByDay[day].orEmpty()
            val dayRecs = projectedByDay[day].orEmpty()

            val incTotal = dayIncs.sumOf { it.amount }
            val expTotal = dayExps.sumOf { it.amount }
            val recTotal = dayRecs.sumOf { it.amount }

            val delta = incTotal - expTotal - recTotal
            runningBalance = ((runningBalance + delta) * 100.0).roundToInt() / 100.0
            totalOutflow += (expTotal + recTotal)

            val hasActivitySoFar = totalMonthlyIncome > 0.0 || totalOutflow > 0.0 || openingBalance != 0.0
            val isNegative = hasActivitySoFar && runningBalance < 0.0
            val isLow = hasActivitySoFar && !isNegative && totalMonthlyIncome > 0.0 && runningBalance < lowThreshold && (expTotal + recTotal) > 0.0

            if (runningBalance < lowestBalance) {
                lowestBalance = runningBalance
            }
            if (firstWarningDay == null && (isNegative || isLow)) {
                firstWarningDay = day
            }

            val items = buildList {
                dayIncs.forEach { inc ->
                    add(
                        CashflowDayItem(
                            id = "inc_${inc.id}_${inc.timestamp}",
                            title = inc.title,
                            amount = inc.amount,
                            isIncome = true,
                            isProjectedRecurring = false,
                            categoryLabel = inc.category
                        )
                    )
                }
                dayExps.forEach { exp ->
                    add(
                        CashflowDayItem(
                            id = "exp_${exp.id}_${exp.timestamp}",
                            title = exp.title,
                            amount = exp.amount,
                            isIncome = false,
                            isProjectedRecurring = false,
                            categoryLabel = exp.categoryName
                        )
                    )
                }
                dayRecs.forEach { rec ->
                    add(
                        CashflowDayItem(
                            id = "rec_${rec.id}_$day",
                            title = rec.title,
                            amount = rec.amount,
                            isIncome = false,
                            isProjectedRecurring = true,
                            categoryLabel = rec.categoryName
                        )
                    )
                }
            }

            cells.add(
                CashflowDayCell(
                    dayOfMonth = day,
                    dayOfWeekIso = isoDow,
                    incomeTotal = ((incTotal * 100.0).roundToInt() / 100.0),
                    expenseTotal = ((expTotal * 100.0).roundToInt() / 100.0),
                    projectedRecurringTotal = ((recTotal * 100.0).roundToInt() / 100.0),
                    netDayDelta = ((delta * 100.0).roundToInt() / 100.0),
                    projectedRunningBalance = runningBalance,
                    isLowBalanceDay = isLow,
                    isNegativeDay = isNegative,
                    isToday = isCurrentMonth && day == todayDom,
                    items = items
                )
            )
        }

        return MonthlyCashflowCalendar(
            year = year,
            monthZeroIndexed = monthZeroIndexed,
            firstDayOffsetMondayZero = firstOffset,
            days = cells,
            totalIncome = ((totalMonthlyIncome * 100.0).roundToInt() / 100.0),
            totalOutflow = ((totalOutflow * 100.0).roundToInt() / 100.0),
            lowestProjectedBalance = if (lowestBalance == Double.MAX_VALUE) 0.0 else lowestBalance,
            firstLowOrNegativeDay = firstWarningDay
        )
    }

    private fun computeRecurringDaysInMonth(
        rec: RecurringExpense,
        year: Int,
        monthZeroIndexed: Int,
        daysInMonth: Int
    ): List<Int> {
        val freq = rec.frequency.uppercase(Locale.ROOT)
        return when (freq) {
            RecurringScheduleHelper.FREQ_WEEKLY, RecurringScheduleHelper.FREQ_BIWEEKLY -> {
                val targetDow = rec.dayOfMonth.coerceIn(1, 7)
                val out = mutableListOf<Int>()
                val c = Calendar.getInstance().apply {
                    clear()
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, monthZeroIndexed)
                }
                for (d in 1..daysInMonth) {
                    c.set(Calendar.DAY_OF_MONTH, d)
                    val iso = calendarDayToIso(c.get(Calendar.DAY_OF_WEEK))
                    if (iso == targetDow) {
                        if (freq == RecurringScheduleHelper.FREQ_WEEKLY ||
                            (c.get(Calendar.WEEK_OF_YEAR) % 2 == (rec.anchorMonth % 2))
                        ) {
                            out.add(d)
                        }
                    }
                }
                out
            }
            RecurringScheduleHelper.FREQ_QUARTERLY -> {
                val monthDiff = ((monthZeroIndexed - rec.anchorMonth) % 12 + 12) % 12
                if (monthDiff % 3 == 0) listOf(rec.dayOfMonth.coerceIn(1, daysInMonth)) else emptyList()
            }
            RecurringScheduleHelper.FREQ_YEARLY -> {
                if (monthZeroIndexed == rec.anchorMonth.coerceIn(0, 11)) {
                    listOf(rec.dayOfMonth.coerceIn(1, daysInMonth))
                } else emptyList()
            }
            else -> listOf(rec.dayOfMonth.coerceIn(1, daysInMonth))
        }
    }

    private fun calendarDayToIso(calDayOfWeek: Int): Int = when (calDayOfWeek) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }
}
