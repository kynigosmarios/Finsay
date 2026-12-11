package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.RecurringExpense
import com.example.data.entity.excludingSettlements
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 100% on-device Financial Radar engine (0€ cloud/AI cost).
 * Detects:
 * 1. Hidden recurring charges (~26..35 days apart, >= 2 occurrences, ±15% amount tolerance)
 *    not already tracked as an active RecurringExpense.
 * 2. Bill shock / price hikes (>= +25% vs 3..6 month historical average, requiring >= 3 prior months).
 * 3. Upcoming renewals in the next 7 days (count + total amount, linked to Safe-to-Spend).
 */
object SubscriptionAndAnomalyRadarHelper {

    private const val MIN_INTERVAL_DAYS = 26
    private const val MAX_INTERVAL_DAYS = 35
    private const val AMOUNT_TOLERANCE_RATIO = 0.15
    private const val BILL_SHOCK_THRESHOLD_RATIO = 0.25
    private const val MIN_HISTORICAL_MONTHS_FOR_SHOCK = 3
    private const val MAX_HISTORICAL_MONTHS_FOR_SHOCK = 6
    private const val UPCOMING_WINDOW_DAYS = 7

    data class HiddenSubscriptionCandidate(
        val normalizedKey: String,
        val displayTitle: String,
        val averageAmount: Double,
        val latestAmount: Double,
        val suggestedDayOfMonth: Int,
        val occurrencesCount: Int,
        val averageIntervalDays: Int,
        val categoryId: Long,
        val categoryName: String,
        val latestTimestamp: Long
    ) {
        fun toSuggestedRecurringExpense(): RecurringExpense = RecurringExpense(
            id = 0L,
            title = displayTitle,
            amount = ((latestAmount * 100.0).roundToInt() / 100.0),
            categoryId = categoryId,
            categoryName = categoryName,
            frequency = RecurringScheduleHelper.FREQ_MONTHLY,
            dayOfMonth = suggestedDayOfMonth.coerceIn(1, 31),
            reminderHour = 9,
            reminderMinute = 0,
            splitType = "ALL_FAMILY",
            isActive = true
        )
    }

    data class BillShockAlert(
        val normalizedKey: String,
        val label: String,
        val categoryId: Long,
        val currentMonthTotal: Double,
        val historicalMonthlyAverage: Double,
        val increasePercent: Int,
        val historicalMonthsCount: Int
    )

    data class UpcomingRenewalItem(
        val recurringId: Long,
        val title: String,
        val amount: Double,
        val categoryName: String,
        val dueTimestamp: Long,
        val daysUntilDue: Int
    )

    data class FinancialRadarReport(
        val hiddenSubscriptions: List<HiddenSubscriptionCandidate> = emptyList(),
        val billShocks: List<BillShockAlert> = emptyList(),
        val upcomingRenewals7Days: List<UpcomingRenewalItem> = emptyList(),
        val upcomingRenewalsTotalAmount: Double = 0.0
    ) {
        val hasAnyInsights: Boolean
            get() = hiddenSubscriptions.isNotEmpty() || billShocks.isNotEmpty() || upcomingRenewals7Days.isNotEmpty()
    }

    fun normalizeMerchantKey(raw: String): String {
        val norm = GreekVoiceParser.normalizeGreek(raw)
            .replace(Regex("[^\\p{L}\\p{Nd}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return norm
    }

    fun analyze(
        expenses: List<Expense>,
        activeRecurring: List<RecurringExpense>,
        dismissedKeys: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis()
    ): FinancialRadarReport {
        val realExpenses = expenses
            .excludingSettlements()
            .filter { it.amount > 0.0 && it.timestamp > 0L && it.timestamp <= nowMillis + 86_400_000L }

        val hidden = detectHiddenSubscriptions(
            expenses = realExpenses,
            activeRecurring = activeRecurring,
            dismissedKeys = dismissedKeys
        )
        val shocks = detectBillShocks(
            expenses = realExpenses,
            dismissedKeys = dismissedKeys,
            nowMillis = nowMillis
        )
        val upcoming = computeUpcomingRenewals(
            recurringExpenses = activeRecurring,
            nowMillis = nowMillis,
            windowDays = UPCOMING_WINDOW_DAYS
        )
        val upcomingTotal = ((upcoming.sumOf { it.amount } * 100.0).roundToInt() / 100.0)

        return FinancialRadarReport(
            hiddenSubscriptions = hidden,
            billShocks = shocks,
            upcomingRenewals7Days = upcoming,
            upcomingRenewalsTotalAmount = upcomingTotal
        )
    }

    internal fun detectHiddenSubscriptions(
        expenses: List<Expense>,
        activeRecurring: List<RecurringExpense>,
        dismissedKeys: Set<String>
    ): List<HiddenSubscriptionCandidate> {
        val activeRecurringKeys = activeRecurring
            .filter { it.isActive }
            .map { normalizeMerchantKey(it.title) }
            .filter { it.isNotBlank() }
            .toSet()

        val grouped = expenses
            .filter { it.title.isNotBlank() }
            .groupBy { normalizeMerchantKey(it.title) }
            .filterKeys { key ->
                key.length >= 2 &&
                    !dismissedKeys.contains("sub:$key") &&
                    !dismissedKeys.contains(key) &&
                    activeRecurringKeys.none { activeKey ->
                        activeKey == key ||
                            (activeKey.length >= 4 && key.length >= 4 && (activeKey.contains(key) || key.contains(activeKey)))
                    }
            }

        val results = mutableListOf<HiddenSubscriptionCandidate>()
        for ((key, items) in grouped) {
            if (items.size < 2) continue
            val sorted = items.sortedBy { it.timestamp }
            // Keep at most one representative per 15-day window to ignore duplicate same-day splits
            val distinctCycles = mutableListOf<Expense>()
            for (exp in sorted) {
                val prev = distinctCycles.lastOrNull()
                if (prev == null || ((exp.timestamp - prev.timestamp) / 86_400_000L) >= 15L) {
                    distinctCycles.add(exp)
                }
            }
            if (distinctCycles.size < 2) continue

            // Evaluate recent chain (up to last 6 occurrences)
            val recent = distinctCycles.takeLast(6)
            val intervals = mutableListOf<Int>()
            var allIntervalsMonthly = true
            for (i in 1 until recent.size) {
                val days = ((recent[i].timestamp - recent[i - 1].timestamp).toDouble() / 86_400_000.0).roundToInt()
                if (days < MIN_INTERVAL_DAYS || days > MAX_INTERVAL_DAYS) {
                    allIntervalsMonthly = false
                    break
                }
                intervals.add(days)
            }
            if (!allIntervalsMonthly || intervals.isEmpty()) continue

            val avgAmount = recent.map { it.amount }.average()
            if (avgAmount <= 0.0) continue
            val allAmountsWithinTolerance = recent.all { exp ->
                abs(exp.amount - avgAmount) / avgAmount <= AMOUNT_TOLERANCE_RATIO
            }
            if (!allAmountsWithinTolerance) continue

            val latest = recent.last()
            val cal = Calendar.getInstance().apply { timeInMillis = latest.timestamp }
            val suggestedDay = cal.get(Calendar.DAY_OF_MONTH).coerceIn(1, 31)

            results.add(
                HiddenSubscriptionCandidate(
                    normalizedKey = "sub:$key",
                    displayTitle = latest.title.trim(),
                    averageAmount = ((avgAmount * 100.0).roundToInt() / 100.0),
                    latestAmount = latest.amount,
                    suggestedDayOfMonth = suggestedDay,
                    occurrencesCount = recent.size,
                    averageIntervalDays = intervals.average().roundToInt(),
                    categoryId = latest.categoryId,
                    categoryName = latest.categoryName,
                    latestTimestamp = latest.timestamp
                )
            )
        }
        return results.sortedByDescending { it.latestAmount }
    }

    internal fun detectBillShocks(
        expenses: List<Expense>,
        dismissedKeys: Set<String>,
        nowMillis: Long
    ): List<BillShockAlert> {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentYear = nowCal.get(Calendar.YEAR)
        val currentMonth = nowCal.get(Calendar.MONTH)
        val currentMonthIndex = currentYear * 12 + currentMonth

        // Build allowed historical month indices: 1..6 months prior to current month
        val minHistIndex = currentMonthIndex - MAX_HISTORICAL_MONTHS_FOR_SHOCK
        val maxHistIndex = currentMonthIndex - 1

        // Group by categoryName (normalized) so utilities/groceries/bills are cleanly compared
        val byCategory = expenses
            .filter { it.categoryName.isNotBlank() }
            .groupBy { normalizeMerchantKey(it.categoryName) }
            .filterKeys { it.isNotBlank() }

        val alerts = mutableListOf<BillShockAlert>()
        for ((catKey, catExpenses) in byCategory) {
            val alertKey = "shock:$catKey:${String.format(Locale.US, "%04d-%02d", currentYear, currentMonth + 1)}"
            if (dismissedKeys.contains(alertKey) || dismissedKeys.contains("shock:$catKey")) continue

            val monthlyTotals = mutableMapOf<Int, Double>()
            for (exp in catExpenses) {
                val c = Calendar.getInstance().apply { timeInMillis = exp.timestamp }
                val idx = c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)
                monthlyTotals[idx] = (monthlyTotals[idx] ?: 0.0) + exp.amount
            }

            val currentTotal = monthlyTotals[currentMonthIndex] ?: continue
            if (currentTotal <= 0.0) continue

            val historicalEntries = monthlyTotals
                .filterKeys { it in minHistIndex..maxHistIndex }
                .values
                .filter { it > 0.0 }

            if (historicalEntries.size < MIN_HISTORICAL_MONTHS_FOR_SHOCK) continue

            val avg = historicalEntries.average()
            if (avg <= 0.0) continue

            val ratioIncrease = (currentTotal - avg) / avg
            if (ratioIncrease >= BILL_SHOCK_THRESHOLD_RATIO) {
                val sample = catExpenses.maxByOrNull { it.timestamp } ?: catExpenses.first()
                alerts.add(
                    BillShockAlert(
                        normalizedKey = alertKey,
                        label = sample.categoryName,
                        categoryId = sample.categoryId,
                        currentMonthTotal = ((currentTotal * 100.0).roundToInt() / 100.0),
                        historicalMonthlyAverage = ((avg * 100.0).roundToInt() / 100.0),
                        increasePercent = (ratioIncrease * 100.0).roundToInt(),
                        historicalMonthsCount = historicalEntries.size
                    )
                )
            }
        }
        return alerts.sortedByDescending { it.increasePercent }
    }

    fun computeUpcomingRenewals(
        recurringExpenses: List<RecurringExpense>,
        nowMillis: Long = System.currentTimeMillis(),
        windowDays: Int = UPCOMING_WINDOW_DAYS
    ): List<UpcomingRenewalItem> {
        if (windowDays <= 0) return emptyList()
        val startOfToday = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val windowEndMs = startOfToday.timeInMillis + (windowDays.toLong() * 86_400_000L)

        val upcoming = mutableListOf<UpcomingRenewalItem>()
        for (rec in recurringExpenses) {
            if (!rec.isActive || rec.amount <= 0.0) continue
            val nextDue = findNextOccurrenceWithinWindow(rec, startOfToday, windowDays, windowEndMs) ?: continue
            val daysUntil = ((nextDue - startOfToday.timeInMillis) / 86_400_000L).toInt().coerceIn(0, windowDays)
            upcoming.add(
                UpcomingRenewalItem(
                    recurringId = rec.id,
                    title = rec.title,
                    amount = rec.amount,
                    categoryName = rec.categoryName,
                    dueTimestamp = nextDue,
                    daysUntilDue = daysUntil
                )
            )
        }
        return upcoming.sortedBy { it.dueTimestamp }
    }

    private fun findNextOccurrenceWithinWindow(
        rec: RecurringExpense,
        startOfToday: Calendar,
        windowDays: Int,
        windowEndMs: Long
    ): Long? {
        val freq = rec.frequency.uppercase(Locale.ROOT)
        for (offset in 0..windowDays) {
            val probe = (startOfToday.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            if (probe.timeInMillis > windowEndMs) break
            val dom = probe.get(Calendar.DAY_OF_MONTH)
            val maxDom = probe.getActualMaximum(Calendar.DAY_OF_MONTH)
            val month = probe.get(Calendar.MONTH)
            val targetDom = rec.dayOfMonth.coerceIn(1, maxDom)

            val matches = when (freq) {
                RecurringScheduleHelper.FREQ_WEEKLY -> {
                    val dowIso = calendarDayToIso(probe.get(Calendar.DAY_OF_WEEK))
                    dowIso == rec.dayOfMonth.coerceIn(1, 7)
                }
                RecurringScheduleHelper.FREQ_BIWEEKLY -> {
                    val dowIso = calendarDayToIso(probe.get(Calendar.DAY_OF_WEEK))
                    val weekOfYear = probe.get(Calendar.WEEK_OF_YEAR)
                    dowIso == rec.dayOfMonth.coerceIn(1, 7) && (weekOfYear % 2 == (rec.anchorMonth % 2))
                }
                RecurringScheduleHelper.FREQ_QUARTERLY -> {
                    val monthDiff = ((month - rec.anchorMonth) % 12 + 12) % 12
                    dom == targetDom && (monthDiff % 3 == 0)
                }
                RecurringScheduleHelper.FREQ_YEARLY -> {
                    dom == targetDom && month == rec.anchorMonth.coerceIn(0, 11)
                }
                else -> { // MONTHLY
                    dom == targetDom
                }
            }
            if (matches) {
                return probe.timeInMillis
            }
        }
        return null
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
