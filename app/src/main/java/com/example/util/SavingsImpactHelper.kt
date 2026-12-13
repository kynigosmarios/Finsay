package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SavingsGoal
import com.example.data.entity.isSettlement
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Pure Kotlin, 100% local (0€ cloud cost) Real-Money Value Loop engine for Finsay v1.2.0:
 * 1. Pace Streak ("Green Days") using the Fair Day rule (elastic/daily spend only).
 * 2. Honest "Stayed in your pocket" calculation (below-pace vs >=2 prior months + canceled subs x 12).
 * 3. Weekly surplus calculation under the daily limit pace for 1-tap Lock Surplus to Savings Goals.
 * 4. Positive Weekly Radar voice (Sun afternoon / Mon morning, 1x/week, strictly positive delta >= 5€).
 */
object SavingsImpactHelper {

    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val MAX_STREAK_LOOKBACK_DAYS = 60
    const val MIN_SURPLUS_TO_LOCK = 5.0
    const val MIN_WEEKLY_POSITIVE_DELTA = 5.0
    const val MIN_STREAK_DISPLAY_DAYS = 2
    const val WEEKLY_NOTIFICATION_COOLDOWN_MS = 6L * DAY_MS

    enum class DayPaceStatus {
        ZERO_SPEND,
        ON_PACE,
        OVER_PACE,
        FUTURE
    }

    data class WeekDayPace(
        val isoDayOfWeek: Int, // 1 = Mon .. 7 = Sun
        val dayOfMonth: Int,
        val status: DayPaceStatus,
        val elasticSpent: Double
    )

    data class CanceledSubscriptionEntry(
        val normalizedKey: String,
        val monthlyAmount: Double,
        val canceledAtMs: Long = 0L
    )

    data class SavingsImpactSummary(
        val dailyLimit: Double,
        val hasDailyLimit: Boolean,
        val currentStreakDays: Int,
        val currentWeekDays: List<WeekDayPace>,
        val currentWeekKey: String,
        val belowPaceSavings: Double,
        val hasBelowPaceBaseline: Boolean,
        val canceledSubscriptionsAnnualSavings: Double,
        val canceledSubscriptionsCount: Int,
        val totalStayedInPocket: Double,
        val weeklyElasticSpent: Double,
        val weeklyPaceBudget: Double,
        val weeklySurplusAmount: Double,
        val isCurrentWeekLocked: Boolean,
        val isWeeklySurplusEligibleForLock: Boolean
    )

    data class WeeklyPositivePulseResult(
        val targetWeekKey: String,
        val targetWeekElasticSpent: Double,
        val baselineWeeklyAverage: Double,
        val positiveSavingsDelta: Double,
        val qualifiesForNotification: Boolean
    )

    data class HomePaceSummary(
        val streakDays: Int,
        val weekDays: List<WeekDayPace>
    )

    /**
     * Localized singular/plural streak label across all 10 languages:
     * 0 -> "0 days" / "0 μέρες", 1 -> "1 day" / "1 μέρα", 5 -> "5 days" / "5 μέρες".
     */
    fun formatStreakDays(days: Int, lang: Localization.Language): String {
        val safeDays = days.coerceAtLeast(0)
        return if (safeDays == 1) {
            Localization.trFormat(lang, "%1\$d day", "%1\$d μέρα", safeDays)
        } else {
            Localization.trFormat(lang, "%1\$d days", "%1\$d μέρες", safeDays)
        }
    }

    /**
     * Fast single-pass entry-point for Home Hero card: returns both the current consecutive
     * green days and the 7-day Mon-Sun week pace strip using the Fair Day rule.
     */
    fun calculateHomePaceSummary(
        allExpenses: List<Expense>,
        allIncomes: List<Income>,
        recurringExpenses: List<RecurringExpense>,
        safeToSpend: SafeToSpendResult,
        nowMillis: Long = System.currentTimeMillis()
    ): HomePaceSummary {
        val activeRecurring = recurringExpenses.filter { it.isActive && it.amount > 0.0 }
        val elasticExpenses = filterElasticExpenses(allExpenses, activeRecurring)
        val dailyElasticMap = buildDailyElasticMap(elasticExpenses)
        val earliestDayStart = findEarliestActivityDayStart(allExpenses, allIncomes, nowMillis)

        val hasDailyLimit = safeToSpend.hasBaseData &&
            !safeToSpend.isCycleOverspent &&
            safeToSpend.dailyLimitStartOfDay > 0.0
        val dailyLimit = if (hasDailyLimit) safeToSpend.dailyLimitStartOfDay else 0.0

        val streakDays = if (hasDailyLimit && earliestDayStart != null) {
            computeStreakDays(
                dailyElasticMap = dailyElasticMap,
                dailyLimit = dailyLimit,
                earliestActivityDayStart = earliestDayStart,
                nowMillis = nowMillis
            )
        } else {
            0
        }

        val todayStart = startOfDayMillis(nowMillis)
        val mondayStart = startOfIsoWeekMillis(nowMillis)
        val weekDays = ArrayList<WeekDayPace>(7)
        val cursor = Calendar.getInstance().apply { timeInMillis = mondayStart }
        for (isoDay in 1..7) {
            val dayStart = cursor.timeInMillis
            val dayOfMonth = cursor.get(Calendar.DAY_OF_MONTH)
            val spent = dailyElasticMap[dayStart] ?: 0.0
            val status = when {
                dayStart > todayStart -> DayPaceStatus.FUTURE
                earliestDayStart == null || dayStart < earliestDayStart -> DayPaceStatus.FUTURE
                !hasDailyLimit -> {
                    if (spent <= 0.005) DayPaceStatus.ZERO_SPEND else DayPaceStatus.ON_PACE
                }
                spent <= 0.005 -> DayPaceStatus.ZERO_SPEND
                spent <= dailyLimit + 0.005 -> DayPaceStatus.ON_PACE
                else -> DayPaceStatus.OVER_PACE
            }
            weekDays.add(
                WeekDayPace(
                    isoDayOfWeek = isoDay,
                    dayOfMonth = dayOfMonth,
                    status = status,
                    elasticSpent = spent
                )
            )
            cursor.add(Calendar.DAY_OF_YEAR, 1)
        }

        return HomePaceSummary(
            streakDays = streakDays,
            weekDays = weekDays
        )
    }

    /**
     * Fast entry-point for Home Hero micro-pill: returns current consecutive green days
     * using the Fair Day rule and SafeToSpend's dailyLimitStartOfDay.
     */
    fun calculatePaceStreakDays(
        allExpenses: List<Expense>,
        allIncomes: List<Income>,
        recurringExpenses: List<RecurringExpense>,
        safeToSpend: SafeToSpendResult,
        nowMillis: Long = System.currentTimeMillis()
    ): Int = calculateHomePaceSummary(
        allExpenses = allExpenses,
        allIncomes = allIncomes,
        recurringExpenses = recurringExpenses,
        safeToSpend = safeToSpend,
        nowMillis = nowMillis
    ).streakDays

    /**
     * Full summary used in Statistics -> Pulse.
     */
    fun calculateSummary(
        allExpenses: List<Expense>,
        allIncomes: List<Income>,
        recurringExpenses: List<RecurringExpense>,
        savingsGoals: List<SavingsGoal>,
        totalMonthlyBudget: Double = 0.0,
        canceledSubscriptions: List<CanceledSubscriptionEntry> = emptyList(),
        lockedWeekKeys: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis(),
        precomputedSafeToSpend: SafeToSpendResult? = null
    ): SavingsImpactSummary {
        val safeToSpend = precomputedSafeToSpend ?: SafeToSpendHelper.calculate(
            allExpenses = allExpenses,
            allIncomes = allIncomes,
            recurringExpenses = recurringExpenses,
            savingsGoals = savingsGoals,
            totalMonthlyBudget = totalMonthlyBudget,
            nowMillis = nowMillis
        )

        val activeRecurring = recurringExpenses.filter { it.isActive && it.amount > 0.0 }
        val elasticExpenses = filterElasticExpenses(allExpenses, activeRecurring)
        val dailyElasticMap = buildDailyElasticMap(elasticExpenses)
        val earliestDayStart = findEarliestActivityDayStart(allExpenses, allIncomes, nowMillis)

        val hasDailyLimit = safeToSpend.hasBaseData &&
            !safeToSpend.isCycleOverspent &&
            safeToSpend.dailyLimitStartOfDay > 0.0
        val dailyLimit = if (hasDailyLimit) safeToSpend.dailyLimitStartOfDay else 0.0

        val currentStreakDays = if (hasDailyLimit && earliestDayStart != null) {
            computeStreakDays(
                dailyElasticMap = dailyElasticMap,
                dailyLimit = dailyLimit,
                earliestActivityDayStart = earliestDayStart,
                nowMillis = nowMillis
            )
        } else {
            0
        }

        val currentWeekKey = isoWeekKey(nowMillis)
        val todayStart = startOfDayMillis(nowMillis)
        val mondayStart = startOfIsoWeekMillis(nowMillis)

        var weeklyElasticSpent = 0.0
        var activeElapsedDaysInWeek = 0
        val weekDays = ArrayList<WeekDayPace>(7)
        val cursor = Calendar.getInstance().apply { timeInMillis = mondayStart }

        for (isoDay in 1..7) {
            val dayStart = cursor.timeInMillis
            val dayOfMonth = cursor.get(Calendar.DAY_OF_MONTH)
            val spent = dailyElasticMap[dayStart] ?: 0.0

            val status = when {
                dayStart > todayStart -> DayPaceStatus.FUTURE
                earliestDayStart == null || dayStart < earliestDayStart -> DayPaceStatus.FUTURE
                !hasDailyLimit -> {
                    if (spent <= 0.005) DayPaceStatus.ZERO_SPEND else DayPaceStatus.ON_PACE
                }
                spent <= 0.005 -> DayPaceStatus.ZERO_SPEND
                spent <= dailyLimit + 0.005 -> DayPaceStatus.ON_PACE
                else -> DayPaceStatus.OVER_PACE
            }

            if (dayStart <= todayStart && earliestDayStart != null && dayStart >= earliestDayStart) {
                weeklyElasticSpent += spent
                activeElapsedDaysInWeek += 1
            }

            weekDays.add(
                WeekDayPace(
                    isoDayOfWeek = isoDay,
                    dayOfMonth = dayOfMonth,
                    status = status,
                    elasticSpent = spent
                )
            )
            cursor.add(Calendar.DAY_OF_YEAR, 1)
        }

        // Below-pace savings: requires >= 2 prior calendar months with elastic spend > 0
        val (belowPaceSavings, hasBelowPaceBaseline) = computeBelowPaceSavings(
            elasticExpenses = elasticExpenses,
            nowMillis = nowMillis
        )

        // Canceled subscriptions: sum of distinct normalized keys * 12 months
        val distinctCanceled = canceledSubscriptions
            .filter { it.normalizedKey.isNotBlank() && it.monthlyAmount > 0.0 }
            .distinctBy { it.normalizedKey }
        val canceledAnnual = distinctCanceled.sumOf { it.monthlyAmount * 12.0 }
        val totalStayedInPocket = (belowPaceSavings + canceledAnnual).coerceAtLeast(0.0)

        // Weekly surplus under daily limit pace (honest: only active elapsed days in current week,
        // and only when the user has real recorded activity rather than a brand-new empty Day-1 state)
        val hasEstablishedActivity = earliestDayStart != null &&
            (weeklyElasticSpent > 0.005 || earliestDayStart < todayStart)
        val weeklyPaceBudget = if (hasDailyLimit && hasEstablishedActivity && activeElapsedDaysInWeek > 0) {
            dailyLimit * activeElapsedDaysInWeek.toDouble()
        } else {
            0.0
        }
        val weeklySurplusAmount = if (weeklyPaceBudget > 0.0) {
            (weeklyPaceBudget - weeklyElasticSpent).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val isCurrentWeekLocked = lockedWeekKeys.contains(currentWeekKey)
        val isWeeklySurplusEligibleForLock = hasDailyLimit &&
            hasEstablishedActivity &&
            weeklySurplusAmount >= MIN_SURPLUS_TO_LOCK &&
            !isCurrentWeekLocked

        return SavingsImpactSummary(
            dailyLimit = dailyLimit,
            hasDailyLimit = hasDailyLimit,
            currentStreakDays = currentStreakDays,
            currentWeekDays = weekDays,
            currentWeekKey = currentWeekKey,
            belowPaceSavings = belowPaceSavings,
            hasBelowPaceBaseline = hasBelowPaceBaseline,
            canceledSubscriptionsAnnualSavings = canceledAnnual,
            canceledSubscriptionsCount = distinctCanceled.size,
            totalStayedInPocket = totalStayedInPocket,
            weeklyElasticSpent = weeklyElasticSpent,
            weeklyPaceBudget = weeklyPaceBudget,
            weeklySurplusAmount = weeklySurplusAmount,
            isCurrentWeekLocked = isCurrentWeekLocked,
            isWeeklySurplusEligibleForLock = isWeeklySurplusEligibleForLock
        )
    }

    /**
     * Positive Weekly Radar Voice window:
     * Sunday afternoon (>= 16:00) OR Monday morning (< 12:00).
     */
    fun isWeeklyPositiveNotificationWindow(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return (dow == Calendar.SUNDAY && hour >= 16) || (dow == Calendar.MONDAY && hour < 12)
    }

    /**
     * Evaluates whether the user genuinely spent less (elastic expenses) in the completed/ending
     * week than their historical weekly average by at least MIN_WEEKLY_POSITIVE_DELTA (5€).
     *
     * - On Sunday afternoon: evaluates the current Mon..Sun week (all 7 days).
     * - On Monday morning: evaluates the just-completed Mon..Sun week (prev Mon..Sun) so Monday
     *   morning never compares 8 hours of spend against a 7-day average.
     * - Requires >= 2 prior full weeks with elastic spend > 0 and targetWeekElasticSpent > 0
     *   so inactive/empty weeks never produce false congratulations.
     */
    fun calculateWeeklyPositiveDelta(
        allExpenses: List<Expense>,
        recurringExpenses: List<RecurringExpense>,
        nowMillis: Long = System.currentTimeMillis()
    ): WeeklyPositivePulseResult {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val currentMondayStart = startOfIsoWeekMillis(nowMillis)

        val targetWeekStart = if (dow == Calendar.MONDAY) {
            Calendar.getInstance().apply {
                timeInMillis = currentMondayStart
                add(Calendar.WEEK_OF_YEAR, -1)
            }.timeInMillis
        } else {
            currentMondayStart
        }
        val targetWeekEndExclusive = Calendar.getInstance().apply {
            timeInMillis = targetWeekStart
            add(Calendar.WEEK_OF_YEAR, 1)
        }.timeInMillis
        val targetWeekKey = isoWeekKey(targetWeekStart + DAY_MS)

        val activeRecurring = recurringExpenses.filter { it.isActive && it.amount > 0.0 }
        val elasticExpenses = filterElasticExpenses(allExpenses, activeRecurring)

        var targetWeekSpent = 0.0
        val priorWeekTotals = ArrayList<Double>(8)

        // Precompute boundaries for up to 8 prior full weeks
        val priorWeekStarts = LongArray(8)
        val priorWeekEnds = LongArray(8)
        for (i in 0 until 8) {
            val startCal = Calendar.getInstance().apply {
                timeInMillis = targetWeekStart
                add(Calendar.WEEK_OF_YEAR, -(i + 1))
            }
            val endCal = Calendar.getInstance().apply {
                timeInMillis = targetWeekStart
                add(Calendar.WEEK_OF_YEAR, -i)
            }
            priorWeekStarts[i] = startCal.timeInMillis
            priorWeekEnds[i] = endCal.timeInMillis
        }
        val priorSums = DoubleArray(8)

        for (exp in elasticExpenses) {
            val ts = exp.timestamp
            if (ts >= targetWeekStart && ts < targetWeekEndExclusive) {
                targetWeekSpent += exp.amount
            } else if (ts < targetWeekStart && ts >= priorWeekStarts[7]) {
                for (i in 0 until 8) {
                    if (ts >= priorWeekStarts[i] && ts < priorWeekEnds[i]) {
                        priorSums[i] += exp.amount
                        break
                    }
                }
            }
        }

        for (i in 0 until 8) {
            if (priorSums[i] > 0.005) {
                priorWeekTotals.add(priorSums[i])
            }
        }

        if (priorWeekTotals.size < 2 || targetWeekSpent <= 0.005) {
            return WeeklyPositivePulseResult(
                targetWeekKey = targetWeekKey,
                targetWeekElasticSpent = targetWeekSpent,
                baselineWeeklyAverage = 0.0,
                positiveSavingsDelta = 0.0,
                qualifiesForNotification = false
            )
        }

        val baselineAvg = priorWeekTotals.average()
        val delta = (baselineAvg - targetWeekSpent).coerceAtLeast(0.0)
        return WeeklyPositivePulseResult(
            targetWeekKey = targetWeekKey,
            targetWeekElasticSpent = targetWeekSpent,
            baselineWeeklyAverage = baselineAvg,
            positiveSavingsDelta = delta,
            qualifiesForNotification = delta >= MIN_WEEKLY_POSITIVE_DELTA
        )
    }

    /**
     * Pure rate-limit check for weekly positive notification (at most 1x/week and distinct weekKey).
     */
    fun canSendWeeklyPositiveNotification(
        lastSentMs: Long,
        lastSentWeekKey: String?,
        targetWeekKey: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (targetWeekKey.isBlank()) return false
        if (lastSentWeekKey == targetWeekKey) return false
        if (lastSentMs > 0L && (nowMillis - lastSentMs) < WEEKLY_NOTIFICATION_COOLDOWN_MS) return false
        return true
    }

    /**
     * Fair Day Rule: keeps ONLY elastic/daily spending.
     * Excludes settlements, savings goal deposits, official active recurring bills,
     * and auto-detected regular monthly bills.
     */
    fun filterElasticExpenses(
        allExpenses: List<Expense>,
        activeRecurring: List<RecurringExpense>
    ): List<Expense> {
        val realExpenses = allExpenses.filter { exp ->
            exp.amount > 0.0 &&
                exp.timestamp > 0L &&
                !exp.isSettlement &&
                !SavingsGoalExpenseLinkHelper.isGoalDepositExpense(exp)
        }
        if (realExpenses.isEmpty()) return emptyList()

        val detectedMonthlyBillKeys = detectRegularMonthlyBillKeys(realExpenses)

        return realExpenses.filter { exp ->
            val matchesOfficial = activeRecurring.any { rec -> expenseMatchesOfficialRecurring(exp, rec) }
            if (matchesOfficial) return@filter false
            val normKey = SafeToSpendHelper.normalizeBillKey(exp.title.ifBlank { exp.categoryName })
            val matchesDetectedBill = normKey.isNotBlank() && detectedMonthlyBillKeys.contains(normKey)
            !matchesDetectedBill
        }
    }

    /**
     * ISO-like week identifier (Monday start, e.g. "2026-W50").
     */
    fun isoWeekKey(timestampMs: Long): String {
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            timeInMillis = timestampMs
        }
        val weekYear = cal.weekYear
        val weekOfYear = cal.get(Calendar.WEEK_OF_YEAR)
        return String.format(Locale.US, "%04d-W%02d", weekYear, weekOfYear)
    }

    fun startOfDayMillis(timestampMs: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timestampMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun startOfIsoWeekMillis(timestampMs: Long): Long {
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            timeInMillis = startOfDayMillis(timestampMs)
        }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val daysFromMonday = when (dow) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }
        cal.add(Calendar.DAY_OF_YEAR, -daysFromMonday)
        return cal.timeInMillis
    }

    private fun computeStreakDays(
        dailyElasticMap: Map<Long, Double>,
        dailyLimit: Double,
        earliestActivityDayStart: Long,
        nowMillis: Long
    ): Int {
        val cursor = Calendar.getInstance().apply { timeInMillis = startOfDayMillis(nowMillis) }
        var streak = 0
        var steps = 0
        while (steps < MAX_STREAK_LOOKBACK_DAYS) {
            val dayStart = cursor.timeInMillis
            if (dayStart < earliestActivityDayStart) break
            val spent = dailyElasticMap[dayStart] ?: 0.0
            if (spent <= dailyLimit + 0.005) {
                streak += 1
            } else {
                break
            }
            cursor.add(Calendar.DAY_OF_YEAR, -1)
            steps += 1
        }
        return streak
    }

    private fun computeBelowPaceSavings(
        elasticExpenses: List<Expense>,
        nowMillis: Long
    ): Pair<Double, Boolean> {
        if (elasticExpenses.isEmpty()) return 0.0 to false

        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH)
        val curDayOfMonth = nowCal.get(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
        val daysInCurrentMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(28)
        val currentMonthIndex = curYear * 12 + curMonth

        val monthlyTotals = HashMap<Int, Double>()
        val cal = Calendar.getInstance()
        for (exp in elasticExpenses) {
            if (exp.timestamp > nowMillis) continue
            cal.timeInMillis = exp.timestamp
            val monthIndex = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
            monthlyTotals[monthIndex] = (monthlyTotals[monthIndex] ?: 0.0) + exp.amount
        }

        // Gather up to the last 3 strictly prior calendar months with elastic spend > 0
        val priorMonthSpends = ArrayList<Double>(3)
        for (offset in 1..6) {
            val total = monthlyTotals[currentMonthIndex - offset] ?: 0.0
            if (total > 0.005) {
                priorMonthSpends.add(total)
                if (priorMonthSpends.size == 3) break
            }
        }
        if (priorMonthSpends.size < 2) {
            return 0.0 to false
        }

        val currentMonthElastic = monthlyTotals[currentMonthIndex] ?: 0.0
        if (currentMonthElastic <= 0.005 && curDayOfMonth < 2) {
            return 0.0 to true
        }

        val avgPriorMonthlyElastic = priorMonthSpends.average()
        val expectedPaceToDate = avgPriorMonthlyElastic * (curDayOfMonth.toDouble() / daysInCurrentMonth.toDouble())
        val savings = (expectedPaceToDate - currentMonthElastic).coerceAtLeast(0.0)
        return savings to true
    }

    private fun findEarliestActivityDayStart(
        allExpenses: List<Expense>,
        allIncomes: List<Income>,
        nowMillis: Long
    ): Long? {
        var minTs = Long.MAX_VALUE
        for (exp in allExpenses) {
            if (exp.amount > 0.0 && exp.timestamp > 0L && exp.timestamp <= nowMillis && !exp.isSettlement) {
                if (exp.timestamp < minTs) minTs = exp.timestamp
            }
        }
        for (inc in allIncomes) {
            if (inc.amount > 0.0 && inc.timestamp > 0L && inc.timestamp <= nowMillis) {
                if (inc.timestamp < minTs) minTs = inc.timestamp
            }
        }
        return if (minTs == Long.MAX_VALUE) null else startOfDayMillis(minTs)
    }

    private fun buildDailyElasticMap(elasticExpenses: List<Expense>): Map<Long, Double> {
        if (elasticExpenses.isEmpty()) return emptyMap()
        val map = HashMap<Long, Double>()
        for (exp in elasticExpenses) {
            val dayStart = startOfDayMillis(exp.timestamp)
            map[dayStart] = (map[dayStart] ?: 0.0) + exp.amount
        }
        return map
    }

    private fun expenseMatchesOfficialRecurring(exp: Expense, rec: RecurringExpense): Boolean {
        if (rec.amount <= 0.0 || exp.amount <= 0.0) return false
        val recKey = SafeToSpendHelper.normalizeBillKey(rec.title)
        val expDescKey = SafeToSpendHelper.normalizeBillKey(exp.title)
        val amountTolerance = abs(exp.amount - rec.amount) / rec.amount.coerceAtLeast(1.0) <= 0.45

        if (recKey.isNotBlank() && expDescKey.isNotBlank() &&
            (expDescKey == recKey || expDescKey.contains(recKey) || recKey.contains(expDescKey)) &&
            amountTolerance
        ) {
            return true
        }
        val sameCategory = (rec.categoryId > 0L && exp.categoryId == rec.categoryId) ||
            (rec.categoryName.isNotBlank() && exp.categoryName.equals(rec.categoryName, ignoreCase = true))
        return sameCategory && abs(exp.amount - rec.amount) / rec.amount.coerceAtLeast(1.0) <= 0.12
    }

    private fun detectRegularMonthlyBillKeys(realExpenses: List<Expense>): Set<String> {
        val grouped = HashMap<String, MutableList<Expense>>()
        for (exp in realExpenses) {
            val key = SafeToSpendHelper.normalizeBillKey(exp.title.ifBlank { exp.categoryName })
            if (key.length < 3) continue
            grouped.getOrPut(key) { mutableListOf() }.add(exp)
        }
        if (grouped.isEmpty()) return emptySet()

        val result = HashSet<String>()
        val cal = Calendar.getInstance()
        for ((key, list) in grouped) {
            if (list.size < 2) continue
            val monthsCount = HashMap<Int, Int>()
            for (exp in list) {
                cal.timeInMillis = exp.timestamp
                val ym = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
                monthsCount[ym] = (monthsCount[ym] ?: 0) + 1
            }
            if (monthsCount.size < 2) continue
            // Regular monthly bills appear 1-2 times per month, not daily habits (coffee/groceries)
            if (monthsCount.values.any { it > 2 }) continue

            val sortedAmounts = list.map { it.amount }.sorted()
            val median = sortedAmounts[sortedAmounts.size / 2].coerceAtLeast(1.0)
            val allConsistent = list.all { abs(it.amount - median) / median <= 0.40 }
            if (allConsistent) {
                result.add(key)
            }
        }
        return result
    }
}
