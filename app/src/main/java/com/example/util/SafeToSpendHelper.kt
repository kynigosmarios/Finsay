package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SavingsGoal
import com.example.data.entity.isSettlement
import java.text.Normalizer
import java.util.Calendar
import kotlin.math.abs

enum class SafeToSpendBaseSource {
    CYCLE_INCOME,
    CYCLE_PLUS_EXPECTED,
    PREVIOUS_CYCLE_SURPLUS,
    MONTHLY_BUDGET,
    NONE
}

data class SafeToSpendResult(
    val cycleStartMillis: Long,
    val cycleEndMillis: Long,
    val cycleStartDay: Int,
    val isAutoPaydayCycle: Boolean,
    val baseSource: SafeToSpendBaseSource,
    val actualCycleIncome: Double,
    val expectedUpcomingIncome: Double,
    val previousCycleSurplusUsed: Double,
    val totalCycleBase: Double,
    val spentBeforeTodayInCycle: Double,
    val fixedOrGoalSpentToday: Double,
    val variableSpentToday: Double,
    val totalSpentInCycle: Double,
    val officialUpcomingRecurring: Double,
    val detectedUpcomingBills: Double,
    val detectedUpcomingBillNames: List<String>,
    val remainingSavingsReserve: Double,
    val alreadyDepositedToGoalsInCycle: Double,
    val remainingPoolStartOfDay: Double,
    val remainingPoolNow: Double,
    val remainingDaysIncludingToday: Int,
    val dailyLimitStartOfDay: Double,
    val suggestedDailyLimitToday: Double,
    val isCycleOverspent: Boolean,
    val isTodayLimitExceeded: Boolean,
    val hasHistoricalCycleData: Boolean = false
) {
    val hasBaseData: Boolean
        get() = baseSource != SafeToSpendBaseSource.NONE && totalCycleBase > 0.0

    val isInitialEstimate: Boolean
        get() = hasBaseData && !hasHistoricalCycleData

    val totalUpcomingBills: Double
        get() = officialUpcomingRecurring + detectedUpcomingBills
}

private data class CycleWindow(
    val startMillis: Long,
    val endMillis: Long,
    val startYear: Int,
    val startMonth: Int,
    val startDay: Int,
    val endYear: Int,
    val endMonth: Int,
    val endDay: Int,
    val totalDays: Int
)

private data class DetectedBillCandidate(
    val normalizedKey: String,
    val displayTitle: String,
    val medianAmount: Double,
    val typicalOffsetDay: Int
)

/**
 * Pure, zero-setup smart cashflow calculator for "Suggested daily limit".
 *
 * Automatically adapts to the user's real history without requiring manual configuration:
 * 1. Auto-detects consistent non-1st payday cycles (e.g. 11th -> 10th) from recent income history.
 * 2. Estimates remaining expected income inside the active cycle (e.g. 2nd household salary or
 *    payday morning before logging) with a strict +3 day grace guardrail so missed paychecks never
 *    create false optimism.
 * 3. Falls back to previous cycle's positive surplus (for irregular/freelance earners living off
 *    last cycle's cushion) or total monthly category budgets (for brand-new users).
 * 4. Reserves both official active recurring expenses AND auto-detected regular monthly bills
 *    (appearing in >=2 of last 3 cycles with consistent timing/amount, excluding frequent variable
 *    spending like coffee/groceries and never double-counting paid or official recurring bills).
 * 5. Reserves deadline-based savings goals minus goal deposits already made in the cycle.
 * 6. Uses Today's Envelope math: morning limit minus today's variable spending 1-to-1, while fixed
 *    bills or goal deposits paid today stay in cycle commitments so they don't zero out today's food/coffee.
 */
object SafeToSpendHelper {

    private const val DAY_MS = 86_400_000L
    private const val MIN_PRIMARY_INCOME_AMOUNT = 100.0
    private const val MIN_DETECTED_BILL_AMOUNT = 15.0
    private const val INCOME_GRACE_DAYS = 3

    private val MONTH_NOISE_WORDS = setOf(
        "ιαν", "ιανουαριος", "ιανουαριου", "φεβ", "φεβρουαριος", "φεβρουαριου",
        "μαρ", "μαρτιος", "μαρτιου", "απρ", "απριλιος", "απριλιου",
        "μαι", "μαιος", "μαιου", "ιουν", "ιουνιος", "ιουνιου",
        "ιουλ", "ιουλιος", "ιουλιου", "αυγ", "αυγουστος", "αυγουστου",
        "σεπ", "σεπτεμβριος", "σεπτεμβριου", "οκτ", "οκτωβριος", "οκτωβριου",
        "νοε", "νοεμβριος", "νοεμβριου", "δεκ", "δεκεμβριος", "δεκεμβριου",
        "jan", "january", "feb", "february", "mar", "march", "apr", "april",
        "may", "jun", "june", "jul", "july", "aug", "august",
        "sep", "sept", "september", "oct", "october", "nov", "november", "dec", "december"
    )

    fun calculate(
        allExpenses: List<Expense>,
        allIncomes: List<Income>,
        recurringExpenses: List<RecurringExpense>,
        savingsGoals: List<SavingsGoal>,
        totalMonthlyBudget: Double = 0.0,
        nowMillis: Long = System.currentTimeMillis()
    ): SafeToSpendResult {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayYear = nowCal.get(Calendar.YEAR)
        val todayMonth = nowCal.get(Calendar.MONTH)
        val todayDom = nowCal.get(Calendar.DAY_OF_MONTH)

        val startOfToday = Calendar.getInstance().apply {
            set(todayYear, todayMonth, todayDom, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val endOfToday = Calendar.getInstance().apply {
            set(todayYear, todayMonth, todayDom, 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        // Only inspect non-future incomes for pattern detection
        val pastAndCurrentIncomes = allIncomes.filter { it.timestamp in 1L..endOfToday && it.amount > 0.0 }
        val realExpenses = allExpenses.filter { !it.isSettlement && it.timestamp > 0L && it.amount > 0.0 }

        // 1. Auto-detect payday cycle start day (returns null -> calendar month starting day 1)
        val detectedPayday = detectConsistentPayday(pastAndCurrentIncomes, nowMillis)
        val cycleStartDay = detectedPayday ?: 1
        val isAutoPaydayCycle = detectedPayday != null

        val activeCycle = buildCycleContaining(todayYear, todayMonth, todayDom, cycleStartDay)
        val prev1Cycle = buildPreviousCycle(activeCycle, cycleStartDay)
        val prev2Cycle = buildPreviousCycle(prev1Cycle, cycleStartDay)
        val prev3Cycle = buildPreviousCycle(prev2Cycle, cycleStartDay)
        val historicalCycles = listOf(prev1Cycle, prev2Cycle, prev3Cycle)

        val todayOffsetInCycle = daysBetweenInclusive(
            activeCycle.startYear, activeCycle.startMonth, activeCycle.startDay,
            todayYear, todayMonth, todayDom
        ) - 1
        val remainingDaysIncludingToday = daysBetweenInclusive(
            todayYear, todayMonth, todayDom,
            activeCycle.endYear, activeCycle.endMonth, activeCycle.endDay
        ).coerceAtLeast(1)

        // 2. Active cycle incomes & expenses
        val cycleIncomes = allIncomes.filter { it.timestamp in activeCycle.startMillis..activeCycle.endMillis && it.amount > 0.0 }
        val actualCycleIncome = cycleIncomes.sumOf { it.amount }

        val cycleExpenses = realExpenses.filter { it.timestamp in activeCycle.startMillis..activeCycle.endMillis }
        val expensesBeforeToday = cycleExpenses.filter { it.timestamp < startOfToday }
        val expensesToday = cycleExpenses.filter { it.timestamp in startOfToday..endOfToday }

        val spentBeforeToday = expensesBeforeToday.sumOf { it.amount }

        // 3. Expected remaining income in this cycle (with strict grace guardrail)
        val expectedUpcomingIncome = estimateRemainingCycleIncome(
            actualCycleIncome = actualCycleIncome,
            todayOffsetInCycle = todayOffsetInCycle,
            allIncomes = pastAndCurrentIncomes,
            historicalCycles = historicalCycles
        )

        // 4. Previous cycle positive surplus (used only as cushion when no cycle income & no expected income exist)
        val prev1Income = pastAndCurrentIncomes
            .filter { it.timestamp in prev1Cycle.startMillis..prev1Cycle.endMillis }
            .sumOf { it.amount }
        val prev1Expenses = realExpenses
            .filter { it.timestamp in prev1Cycle.startMillis..prev1Cycle.endMillis }
            .sumOf { it.amount }
        val prev1Surplus = (prev1Income - prev1Expenses).coerceAtLeast(0.0)

        val safeBudget = totalMonthlyBudget.coerceAtLeast(0.0)
        val baseSource: SafeToSpendBaseSource
        val totalCycleBase: Double
        val previousCycleSurplusUsed: Double

        when {
            actualCycleIncome > 0.0 && expectedUpcomingIncome > 0.01 -> {
                baseSource = SafeToSpendBaseSource.CYCLE_PLUS_EXPECTED
                totalCycleBase = actualCycleIncome + expectedUpcomingIncome
                previousCycleSurplusUsed = 0.0
            }
            actualCycleIncome > 0.0 -> {
                baseSource = SafeToSpendBaseSource.CYCLE_INCOME
                totalCycleBase = actualCycleIncome
                previousCycleSurplusUsed = 0.0
            }
            expectedUpcomingIncome > 0.01 -> {
                baseSource = SafeToSpendBaseSource.CYCLE_PLUS_EXPECTED
                totalCycleBase = expectedUpcomingIncome
                previousCycleSurplusUsed = 0.0
            }
            prev1Surplus > 0.01 -> {
                baseSource = SafeToSpendBaseSource.PREVIOUS_CYCLE_SURPLUS
                totalCycleBase = prev1Surplus
                previousCycleSurplusUsed = prev1Surplus
            }
            safeBudget > 0.0 -> {
                baseSource = SafeToSpendBaseSource.MONTHLY_BUDGET
                totalCycleBase = safeBudget
                previousCycleSurplusUsed = 0.0
            }
            else -> {
                baseSource = SafeToSpendBaseSource.NONE
                totalCycleBase = 0.0
                previousCycleSurplusUsed = 0.0
            }
        }

        val activeRecurring = recurringExpenses.filter { it.isActive && it.amount > 0.0 }

        // 5. Auto-detect regular monthly bills from last 3 completed cycles
        val regularBillCandidates = detectRegularBillsFromHistory(
            realExpenses = realExpenses,
            historicalCycles = historicalCycles
        )

        // 6. Classify today's expenses: fixed bills or savings goal deposits logged today should NOT
        //    subtract 1:1 from today's discretionary coffee/food envelope.
        var fixedOrGoalSpentToday = 0.0
        var variableSpentToday = 0.0
        for (exp in expensesToday) {
            val isGoalDeposit = SavingsGoalExpenseLinkHelper.isGoalDepositExpense(exp)
            val matchesOfficialRecurring = activeRecurring.any { rec -> expenseMatchesRecurring(exp, rec) }
            val matchesDetectedBill = regularBillCandidates.any { cand -> expenseMatchesCandidate(exp, cand) }
            if (isGoalDeposit || matchesOfficialRecurring || matchesDetectedBill) {
                fixedOrGoalSpentToday += exp.amount
            } else {
                variableSpentToday += exp.amount
            }
        }
        val totalSpentInCycle = spentBeforeToday + fixedOrGoalSpentToday + variableSpentToday

        // 7. Official upcoming active recurring bills in [today..cycleEnd]
        //    - For dates strictly AFTER today: count every scheduled occurrence.
        //    - For TODAY itself: reserve ONLY if not already logged today / not already generated for this period.
        val officialUpcomingRecurring = calculateUpcomingOfficialRecurring(
            activeRecurring = activeRecurring,
            cycleExpenses = cycleExpenses,
            todayYear = todayYear,
            todayMonth = todayMonth,
            todayDom = todayDom,
            activeCycle = activeCycle
        )

        // 8. Auto-detected upcoming regular bills not already covered by official recurring or already paid in this cycle
        val upcomingDetectedBills = regularBillCandidates.filter { cand ->
            val alreadyInOfficial = activeRecurring.any { rec -> recurringMatchesCandidate(rec, cand) }
            val alreadyPaidInCycle = cycleExpenses.any { exp -> expenseMatchesCandidate(exp, cand) }
            val isStillUpcomingOrDueNow = cand.typicalOffsetDay >= (todayOffsetInCycle - 2) &&
                cand.typicalOffsetDay < activeCycle.totalDays
            !alreadyInOfficial && !alreadyPaidInCycle && isStillUpcomingOrDueNow
        }
        val detectedUpcomingBillsTotal = upcomingDetectedBills.sumOf { it.medianAmount }
        val detectedUpcomingBillNames = upcomingDetectedBills
            .sortedByDescending { it.medianAmount }
            .map { it.displayTitle }
            .distinct()
            .take(4)

        // 9. Deadline-based Savings Goals reserve (minus goal deposits already made in this cycle)
        val alreadyDepositedToGoalsInCycle = cycleExpenses
            .asSequence()
            .filter { SavingsGoalExpenseLinkHelper.isGoalDepositExpense(it) }
            .sumOf { it.amount }

        val totalMonthlyGoalTarget = savingsGoals.sumOf { goal ->
            val remaining = (goal.targetAmount - goal.currentAmount).coerceAtLeast(0.0)
            if (remaining <= 0.01) {
                0.0
            } else {
                val parsedYm = parseDeadlineYearMonth(goal.deadlineDate)
                if (parsedYm != null) {
                    val (targetYear, targetMonthZeroIndexed) = parsedYm
                    val monthsInclusive = ((targetYear - todayYear) * 12 +
                        (targetMonthZeroIndexed - todayMonth) + 1).coerceAtLeast(1)
                    remaining / monthsInclusive.toDouble()
                } else {
                    0.0
                }
            }
        }
        val remainingSavingsReserve = (totalMonthlyGoalTarget - alreadyDepositedToGoalsInCycle)
            .coerceAtLeast(0.0)

        // 10. Today's Envelope final math
        val hasBase = baseSource != SafeToSpendBaseSource.NONE && totalCycleBase > 0.0
        val remainingPoolStartOfDay = if (hasBase) {
            totalCycleBase -
                spentBeforeToday -
                fixedOrGoalSpentToday -
                officialUpcomingRecurring -
                detectedUpcomingBillsTotal -
                remainingSavingsReserve
        } else {
            0.0
        }
        val remainingPoolNow = if (hasBase) remainingPoolStartOfDay - variableSpentToday else 0.0

        val rawDailyStart = if (hasBase) {
            remainingPoolStartOfDay / remainingDaysIncludingToday.toDouble()
        } else {
            0.0
        }
        val dailyLimitStartOfDay = rawDailyStart.coerceAtLeast(0.0)
        val suggestedDailyLimitToday = if (hasBase) {
            (dailyLimitStartOfDay - variableSpentToday).coerceAtLeast(0.0)
        } else {
            0.0
        }

        val isCycleOverspent = hasBase && remainingPoolStartOfDay < -0.005
        val isTodayLimitExceeded = hasBase && !isCycleOverspent && variableSpentToday > dailyLimitStartOfDay + 0.005

        val hasPriorCycleData = pastAndCurrentIncomes.any { it.timestamp < activeCycle.startMillis } ||
            realExpenses.any { it.timestamp < activeCycle.startMillis }
        val earliestTxMillis = sequence {
            pastAndCurrentIncomes.forEach { yield(it.timestamp) }
            realExpenses.forEach { yield(it.timestamp) }
        }.minOrNull()
        val hasAtLeastThreeWeeksHistory = earliestTxMillis != null &&
            (nowMillis - earliestTxMillis) >= 21L * DAY_MS
        val hasHistoricalCycleData = (hasPriorCycleData && hasAtLeastThreeWeeksHistory) ||
            isAutoPaydayCycle ||
            detectedUpcomingBillsTotal > 0.0

        return SafeToSpendResult(
            cycleStartMillis = activeCycle.startMillis,
            cycleEndMillis = activeCycle.endMillis,
            cycleStartDay = cycleStartDay,
            isAutoPaydayCycle = isAutoPaydayCycle,
            baseSource = baseSource,
            actualCycleIncome = actualCycleIncome,
            expectedUpcomingIncome = if (baseSource == SafeToSpendBaseSource.CYCLE_PLUS_EXPECTED) expectedUpcomingIncome else 0.0,
            previousCycleSurplusUsed = previousCycleSurplusUsed,
            totalCycleBase = totalCycleBase,
            spentBeforeTodayInCycle = spentBeforeToday,
            fixedOrGoalSpentToday = fixedOrGoalSpentToday,
            variableSpentToday = variableSpentToday,
            totalSpentInCycle = totalSpentInCycle,
            officialUpcomingRecurring = officialUpcomingRecurring,
            detectedUpcomingBills = detectedUpcomingBillsTotal,
            detectedUpcomingBillNames = detectedUpcomingBillNames,
            remainingSavingsReserve = remainingSavingsReserve,
            alreadyDepositedToGoalsInCycle = alreadyDepositedToGoalsInCycle,
            remainingPoolStartOfDay = remainingPoolStartOfDay,
            remainingPoolNow = remainingPoolNow,
            remainingDaysIncludingToday = remainingDaysIncludingToday,
            dailyLimitStartOfDay = dailyLimitStartOfDay,
            suggestedDailyLimitToday = suggestedDailyLimitToday,
            isCycleOverspent = isCycleOverspent,
            isTodayLimitExceeded = isTodayLimitExceeded,
            hasHistoricalCycleData = hasHistoricalCycleData
        )
    }

    /**
     * Looks at the last 6 calendar months of incomes to detect if the household's primary paycheck
     * consistently arrives on a non-1st day of the month (days 4..27, spread <= 4 days across >= 2 months).
     */
    private fun detectConsistentPayday(incomes: List<Income>, nowMillis: Long): Int? {
        if (incomes.size < 2) return null

        val cutoffCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.MONTH, -6)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val recent = incomes.filter { it.timestamp >= cutoffCal.timeInMillis && it.timestamp <= nowMillis }
        if (recent.size < 2) return null

        val cal = Calendar.getInstance()
        val byYearMonth = recent.groupBy { inc ->
            cal.timeInMillis = inc.timestamp
            cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
        }

        val primaryDays = mutableListOf<Int>()
        for ((_, monthIncomes) in byYearMonth) {
            val monthTotal = monthIncomes.sumOf { it.amount }
            val largest = monthIncomes.maxByOrNull { it.amount } ?: continue
            if (largest.amount < MIN_PRIMARY_INCOME_AMOUNT) continue
            if (monthTotal > 0.0 && largest.amount / monthTotal < 0.35) continue
            cal.timeInMillis = largest.timestamp
            primaryDays.add(cal.get(Calendar.DAY_OF_MONTH))
        }

        if (primaryDays.size < 2) return null

        // Check if days cluster tightly (allow at most 1 outlier if we have >= 4 months)
        val sorted = primaryDays.sorted()
        val med = medianInt(sorted)
        val clustered = sorted.filter { abs(it - med) <= 3 }
        if (clustered.size < 2) return null
        if (sorted.size <= 3 && clustered.size < sorted.size) return null
        if (sorted.size >= 4 && clustered.size.toDouble() / sorted.size < 0.66) return null

        val clusterMedian = medianInt(clustered)
        // Days 1..3 or 28..31 naturally align with the standard calendar month (1..end)
        return if (clusterMedian in 4..27) clusterMedian else null
    }

    /**
     * Estimates additional income expected later in the active cycle based on the last 3 completed cycles.
     * Protected by a strict +INCOME_GRACE_DAYS guardrail after the latest typical income offset so
     * missed or reduced paychecks never cause false optimism.
     */
    private fun estimateRemainingCycleIncome(
        actualCycleIncome: Double,
        todayOffsetInCycle: Int,
        allIncomes: List<Income>,
        historicalCycles: List<CycleWindow>
    ): Double {
        val cycleTotals = mutableListOf<Double>()
        val latestOffsets = mutableListOf<Int>()

        for (cycle in historicalCycles) {
            val incs = allIncomes.filter { it.timestamp in cycle.startMillis..cycle.endMillis }
            if (incs.isEmpty()) continue
            val total = incs.sumOf { it.amount }
            if (total <= 0.0) continue
            cycleTotals.add(total)

            // Find the latest meaningful income arrival offset in this cycle (>= 15% of cycle total or >= 100)
            val significantOffsets = incs
                .filter { it.amount >= MIN_PRIMARY_INCOME_AMOUNT || it.amount >= total * 0.15 }
                .map { inc -> dayOffsetInCycle(cycle, inc.timestamp) }
            val latestOff = significantOffsets.maxOrNull() ?: dayOffsetInCycle(cycle, incs.maxOf { it.timestamp })
            latestOffsets.add(latestOff)
        }

        if (cycleTotals.isEmpty()) return 0.0
        // Require >= 2 historical cycles when we already have partial income in the current cycle,
        // or >= 1 completed cycle when current cycle has 0 income (e.g. start of month before payday).
        if (actualCycleIncome > 0.0 && cycleTotals.size < 2) return 0.0

        val medianExpectedTotal = medianDouble(cycleTotals)
        val typicalLatestOffset = medianInt(latestOffsets)

        // Guardrail: once we're past the latest typical payday + 3 days, stop predicting missing income
        if (todayOffsetInCycle > typicalLatestOffset + INCOME_GRACE_DAYS) {
            return 0.0
        }

        return (medianExpectedTotal - actualCycleIncome).coerceAtLeast(0.0)
    }

    /**
     * Scans the last 3 completed cycles to detect regular fixed bills (e.g. rent, electricity, internet)
     * that users log manually rather than registering under Recurring Expenses.
     * Excludes frequent variable spending (coffee, groceries) by requiring <= 1.5 avg occurrences per cycle.
     */
    private fun detectRegularBillsFromHistory(
        realExpenses: List<Expense>,
        historicalCycles: List<CycleWindow>
    ): List<DetectedBillCandidate> {
        data class CycleHit(
            val cycleIndex: Int,
            val title: String,
            val amount: Double,
            val offsetDay: Int
        )

        val hitsByKey = mutableMapOf<String, MutableList<CycleHit>>()

        historicalCycles.forEachIndexed { cycleIdx, cycle ->
            val cycleExps = realExpenses.filter {
                it.timestamp in cycle.startMillis..cycle.endMillis &&
                    !SavingsGoalExpenseLinkHelper.isGoalDepositExpense(it)
            }
            for (exp in cycleExps) {
                val key = normalizeBillKey(exp.title)
                if (key.length < 3) continue
                val offset = dayOffsetInCycle(cycle, exp.timestamp)
                hitsByKey.getOrPut(key) { mutableListOf() }.add(
                    CycleHit(
                        cycleIndex = cycleIdx,
                        title = exp.title.trim(),
                        amount = exp.amount,
                        offsetDay = offset
                    )
                )
            }
        }

        val candidates = mutableListOf<DetectedBillCandidate>()
        for ((key, hits) in hitsByKey) {
            val distinctCycles = hits.map { it.cycleIndex }.toSet()
            if (distinctCycles.size < 2) continue

            // Distinguish fixed monthly bills (1x/cycle) from frequent variable habits (coffee/supermarket)
            val avgPerCycle = hits.size.toDouble() / distinctCycles.size.toDouble()
            if (avgPerCycle > 1.5) continue

            val amounts = hits.map { it.amount }
            val medAmount = medianDouble(amounts)
            if (medAmount < MIN_DETECTED_BILL_AMOUNT) continue

            // Check reasonable amount consistency (within +/- 50% of median)
            val consistentAmounts = amounts.count { abs(it - medAmount) <= medAmount * 0.50 }
            if (consistentAmounts < 2) continue

            val offsets = hits.map { it.offsetDay }
            val medOffset = medianInt(offsets)
            val offsetSpread = (offsets.maxOrNull() ?: 0) - (offsets.minOrNull() ?: 0)
            if (offsetSpread > 10) continue

            // Prefer most recent cycle's original title for clean display
            val displayTitle = hits.minByOrNull { it.cycleIndex }?.title.orEmpty().ifBlank { key }
            candidates.add(
                DetectedBillCandidate(
                    normalizedKey = key,
                    displayTitle = displayTitle,
                    medianAmount = medAmount,
                    typicalOffsetDay = medOffset
                )
            )
        }

        return candidates
    }

    /**
     * Sums active official recurring expenses occurring from today through cycle end (inclusive).
     * Today's due bills are reserved only if not already logged/generated in this cycle.
     */
    private fun calculateUpcomingOfficialRecurring(
        activeRecurring: List<RecurringExpense>,
        cycleExpenses: List<Expense>,
        todayYear: Int,
        todayMonth: Int,
        todayDom: Int,
        activeCycle: CycleWindow
    ): Double {
        if (activeRecurring.isEmpty()) return 0.0

        val probeCal = Calendar.getInstance().apply {
            set(todayYear, todayMonth, todayDom, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            set(activeCycle.endYear, activeCycle.endMonth, activeCycle.endDay, 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
        }

        var total = 0.0
        for (rec in activeRecurring) {
            val freq = RecurringScheduleHelper.normalizeFrequency(rec.frequency)
            val cal = probeCal.clone() as Calendar
            var isFirstDay = true
            var safetySteps = 0

            while (cal.timeInMillis <= endCal.timeInMillis && safetySteps < 40) {
                safetySteps++
                val dayMatches = isScheduledOnDate(rec, freq, cal)
                if (dayMatches) {
                    val periodKey = RecurringScheduleHelper.periodKeyFor(rec, cal.timeInMillis)
                    val alreadyGenerated = rec.lastGeneratedMonth == periodKey
                    val alreadyLoggedInCycle = if (isFirstDay) {
                        cycleExpenses.any { expenseMatchesRecurring(it, rec) }
                    } else {
                        false
                    }
                    if (!alreadyGenerated && !alreadyLoggedInCycle) {
                        total += rec.amount
                    }
                }
                cal.add(Calendar.DAY_OF_MONTH, 1)
                isFirstDay = false
            }
        }
        return total
    }

    private fun isScheduledOnDate(rec: RecurringExpense, freq: String, cal: Calendar): Boolean {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH)
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return when (freq) {
            RecurringScheduleHelper.FREQ_ONCE -> {
                val (ty, tm) = RecurringScheduleHelper.decodeOnceAnchor(rec.anchorMonth, cal.timeInMillis)
                y == ty && m == tm && d == rec.dayOfMonth.coerceIn(1, maxDay)
            }
            RecurringScheduleHelper.FREQ_WEEKLY -> {
                val targetDow = RecurringScheduleHelper.isoToCalendarDow(rec.dayOfMonth.coerceIn(1, 7))
                cal.get(Calendar.DAY_OF_WEEK) == targetDow
            }
            RecurringScheduleHelper.FREQ_BIWEEKLY -> {
                val targetDow = RecurringScheduleHelper.isoToCalendarDow(rec.dayOfMonth.coerceIn(1, 7))
                if (cal.get(Calendar.DAY_OF_WEEK) != targetDow) {
                    false
                } else {
                    val dayStart = Calendar.getInstance().apply {
                        set(y, m, d, 0, 0, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val epochMonday = Calendar.getInstance().apply {
                        set(2024, Calendar.JANUARY, 1, 0, 0, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val diffWeeks = ((dayStart.timeInMillis - epochMonday.timeInMillis) / (7L * DAY_MS)).coerceAtLeast(0L)
                    (diffWeeks % 2L) == 0L
                }
            }
            RecurringScheduleHelper.FREQ_QUARTERLY, RecurringScheduleHelper.FREQ_YEARLY -> {
                RecurringScheduleHelper.isMatchingScheduledMonth(rec, m) &&
                    d == rec.dayOfMonth.coerceIn(1, maxDay)
            }
            else -> d == rec.dayOfMonth.coerceIn(1, maxDay)
        }
    }

    private fun expenseMatchesRecurring(exp: Expense, rec: RecurringExpense): Boolean {
        val expKey = normalizeBillKey(exp.title)
        val recKey = normalizeBillKey(rec.title)
        val titleMatches = expKey.isNotEmpty() && recKey.isNotEmpty() &&
            (expKey == recKey || (recKey.length >= 4 && expKey.contains(recKey)) || (expKey.length >= 4 && recKey.contains(expKey)))
        val amountMatches = rec.amount <= 0.0 || abs(exp.amount - rec.amount) <= (rec.amount * 0.20).coerceAtLeast(1.0)
        return titleMatches && amountMatches
    }

    private fun expenseMatchesCandidate(exp: Expense, cand: DetectedBillCandidate): Boolean {
        val expKey = normalizeBillKey(exp.title)
        val titleMatches = expKey.isNotEmpty() &&
            (expKey == cand.normalizedKey ||
                (cand.normalizedKey.length >= 4 && expKey.contains(cand.normalizedKey)) ||
                (expKey.length >= 4 && cand.normalizedKey.contains(expKey)))
        val amountMatches = abs(exp.amount - cand.medianAmount) <= (cand.medianAmount * 0.50).coerceAtLeast(2.0)
        return titleMatches && amountMatches
    }

    private fun recurringMatchesCandidate(rec: RecurringExpense, cand: DetectedBillCandidate): Boolean {
        val recKey = normalizeBillKey(rec.title)
        val titleMatches = recKey.isNotEmpty() &&
            (recKey == cand.normalizedKey ||
                (cand.normalizedKey.length >= 4 && recKey.contains(cand.normalizedKey)) ||
                (recKey.length >= 4 && cand.normalizedKey.contains(recKey)))
        val amountMatches = abs(rec.amount - cand.medianAmount) <= (cand.medianAmount * 0.35).coerceAtLeast(2.0)
        return titleMatches && amountMatches
    }

    private fun buildCycleContaining(year: Int, monthZero: Int, dom: Int, cycleStartDay: Int): CycleWindow {
        if (cycleStartDay <= 1) {
            val cal = Calendar.getInstance().apply {
                set(year, monthZero, 1, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val endCal = Calendar.getInstance().apply {
                set(year, monthZero, maxDay, 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
            }
            return CycleWindow(
                startMillis = cal.timeInMillis,
                endMillis = endCal.timeInMillis,
                startYear = year,
                startMonth = monthZero,
                startDay = 1,
                endYear = year,
                endMonth = monthZero,
                endDay = maxDay,
                totalDays = maxDay
            )
        }

        val startCal = Calendar.getInstance().apply {
            set(year, monthZero, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            if (dom < cycleStartDay) {
                add(Calendar.MONTH, -1)
            }
            val startMax = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, cycleStartDay.coerceIn(1, startMax))
        }
        return buildCycleStartingAt(
            startYear = startCal.get(Calendar.YEAR),
            startMonth = startCal.get(Calendar.MONTH),
            cycleStartDay = cycleStartDay
        )
    }

    private fun buildPreviousCycle(current: CycleWindow, cycleStartDay: Int): CycleWindow {
        val prevStart = Calendar.getInstance().apply {
            set(current.startYear, current.startMonth, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, -1)
        }
        return buildCycleStartingAt(
            startYear = prevStart.get(Calendar.YEAR),
            startMonth = prevStart.get(Calendar.MONTH),
            cycleStartDay = cycleStartDay
        )
    }

    private fun buildCycleStartingAt(startYear: Int, startMonth: Int, cycleStartDay: Int): CycleWindow {
        val startCal = Calendar.getInstance().apply {
            set(startYear, startMonth, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            val maxStart = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, cycleStartDay.coerceIn(1, maxStart))
        }
        val endCal = if (cycleStartDay <= 1) {
            Calendar.getInstance().apply {
                set(startYear, startMonth, startCal.getActualMaximum(Calendar.DAY_OF_MONTH), 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
            }
        } else {
            Calendar.getInstance().apply {
                set(startYear, startMonth, 1, 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
                add(Calendar.MONTH, 1)
                val nextMax = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, cycleStartDay.coerceIn(1, nextMax))
                add(Calendar.DAY_OF_MONTH, -1)
            }
        }

        val sy = startCal.get(Calendar.YEAR)
        val sm = startCal.get(Calendar.MONTH)
        val sd = startCal.get(Calendar.DAY_OF_MONTH)
        val ey = endCal.get(Calendar.YEAR)
        val em = endCal.get(Calendar.MONTH)
        val ed = endCal.get(Calendar.DAY_OF_MONTH)

        return CycleWindow(
            startMillis = startCal.timeInMillis,
            endMillis = endCal.timeInMillis,
            startYear = sy,
            startMonth = sm,
            startDay = sd,
            endYear = ey,
            endMonth = em,
            endDay = ed,
            totalDays = daysBetweenInclusive(sy, sm, sd, ey, em, ed)
        )
    }

    private fun dayOffsetInCycle(cycle: CycleWindow, timestampMillis: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        return (daysBetweenInclusive(
            cycle.startYear, cycle.startMonth, cycle.startDay,
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)
        ) - 1).coerceAtLeast(0)
    }

    private fun daysBetweenInclusive(
        startYear: Int,
        startMonth: Int,
        startDay: Int,
        endYear: Int,
        endMonth: Int,
        endDay: Int
    ): Int {
        val c1 = Calendar.getInstance().apply {
            set(startYear, startMonth, startDay, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val c2 = Calendar.getInstance().apply {
            set(endYear, endMonth, endDay, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diff = ((c2.timeInMillis - c1.timeInMillis) / DAY_MS).toInt()
        return (diff + 1).coerceAtLeast(1)
    }

    internal fun normalizeBillKey(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFD)
        val noAccents = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val cleaned = noAccents.replace(Regex("[^a-zα-ω ]"), " ")
        val tokens = cleaned
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in MONTH_NOISE_WORDS }
        return tokens.joinToString(" ").trim()
    }

    private fun medianDouble(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    private fun medianInt(values: List<Int>): Int {
        if (values.isEmpty()) return 0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    /**
     * Parses numeric deadline dates into (year, monthZeroIndexed).
     * Supports dd/MM/yyyy, dd-MM-yyyy, dd.MM.yyyy, yyyy-MM-dd, yyyy/MM/dd, MM/yyyy, MM-yyyy, yyyy-MM, yyyy/MM.
     */
    internal fun parseDeadlineYearMonth(raw: String): Pair<Int, Int>? {
        val text = raw.trim()
        if (text.isBlank()) return null

        val ymd = Regex("""^(\d{4})[-/.](\d{1,2})(?:[-/.](\d{1,2}))?$""").matchEntire(text)
        if (ymd != null) {
            val year = ymd.groupValues[1].toIntOrNull() ?: return null
            val month = ymd.groupValues[2].toIntOrNull() ?: return null
            if (year in 2000..2100 && month in 1..12) {
                return year to (month - 1)
            }
        }

        val dmy = Regex("""^(\d{1,2})[-/.](\d{1,2})[-/.](\d{4})$""").matchEntire(text)
        if (dmy != null) {
            val day = dmy.groupValues[1].toIntOrNull() ?: return null
            val month = dmy.groupValues[2].toIntOrNull() ?: return null
            val year = dmy.groupValues[3].toIntOrNull() ?: return null
            if (year in 2000..2100 && month in 1..12 && day in 1..31) {
                return year to (month - 1)
            }
        }

        val my = Regex("""^(\d{1,2})[-/.](\d{4})$""").matchEntire(text)
        if (my != null) {
            val month = my.groupValues[1].toIntOrNull() ?: return null
            val year = my.groupValues[2].toIntOrNull() ?: return null
            if (year in 2000..2100 && month in 1..12) {
                return year to (month - 1)
            }
        }

        return null
    }
}
