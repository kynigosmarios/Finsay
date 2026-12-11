package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.excludingSettlements
import com.example.data.entity.getPayerShares
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure JVM helper computing the Monthly Review ("Finsay Pulse") summary
 * for the previous completed calendar month:
 * - Total income, total expenses, net savings, savings rate %
 * - Top increasing category & top decreasing category vs the month before it
 * - Family/household member contribution breakdown when >= 2 members
 */
object MonthlyPulseHelper {

    data class CategoryDelta(
        val categoryName: String,
        val previousMonthAmount: Double,
        val twoMonthsAgoAmount: Double,
        val deltaAmount: Double,
        val deltaPercent: Int?
    )

    data class MemberContributionSummary(
        val memberId: Long,
        val memberName: String,
        val totalPaid: Double,
        val sharePercent: Int
    )

    data class MonthlyPulseSummary(
        val year: Int,
        val monthZeroIndexed: Int,
        val monthKey: String, // "yyyy-MM"
        val totalIncome: Double,
        val totalExpenses: Double,
        val netSaved: Double,
        val savingsRatePercent: Int?,
        val topIncreaseCategory: CategoryDelta?,
        val topDecreaseCategory: CategoryDelta?,
        val memberContributions: List<MemberContributionSummary>,
        val isMultiMemberHousehold: Boolean
    ) {
        val hasData: Boolean
            get() = totalIncome > 0.0 || totalExpenses > 0.0
    }

    fun previousCompletedMonthKey(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -1)
        }
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun shouldShowMonthlyPulse(
        nowMillis: Long = System.currentTimeMillis(),
        lastShownMonthKey: String?,
        hasData: Boolean = true,
        onlyOnFirstDaysWindow: Int = 3
    ): Boolean {
        if (!hasData) return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        if (dayOfMonth > onlyOnFirstDaysWindow.coerceAtLeast(1)) return false
        val prevKey = previousCompletedMonthKey(nowMillis)
        return lastShownMonthKey.orEmpty().trim() != prevKey
    }

    fun buildPreviousMonthPulse(
        expenses: List<Expense>,
        incomes: List<Income>,
        members: List<FamilyMember>,
        nowMillis: Long = System.currentTimeMillis()
    ): MonthlyPulseSummary {
        val prevCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -1)
        }
        val targetYear = prevCal.get(Calendar.YEAR)
        val targetMonth = prevCal.get(Calendar.MONTH)
        return buildForMonth(targetYear, targetMonth, expenses, incomes, members)
    }

    fun buildForMonth(
        year: Int,
        monthZeroIndexed: Int,
        expenses: List<Expense>,
        incomes: List<Income>,
        members: List<FamilyMember>
    ): MonthlyPulseSummary {
        val monthKey = String.format(Locale.US, "%04d-%02d", year, monthZeroIndexed + 1)
        val priorCal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroIndexed.coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -1)
        }
        val priorYear = priorCal.get(Calendar.YEAR)
        val priorMonth = priorCal.get(Calendar.MONTH)

        val realExpenses = expenses.excludingSettlements().filter { it.amount > 0.0 }

        val targetExpenses = realExpenses.filter { isInYearMonth(it.timestamp, year, monthZeroIndexed) }
        val priorExpenses = realExpenses.filter { isInYearMonth(it.timestamp, priorYear, priorMonth) }
        val targetIncomes = incomes.filter { it.amount > 0.0 && isInYearMonth(it.timestamp, year, monthZeroIndexed) }

        val totalIncome = round2(targetIncomes.sumOf { it.amount })
        val totalExpenses = round2(targetExpenses.sumOf { it.amount })
        val netSaved = round2(totalIncome - totalExpenses)
        val savingsRate = if (totalIncome > 0.0) {
            ((netSaved / totalIncome) * 100.0).roundToInt()
        } else null

        // Category deltas vs month prior
        val targetByCat = targetExpenses.groupBy { it.categoryName.ifBlank { "Other" } }
            .mapValues { (_, list) -> round2(list.sumOf { it.amount }) }
        val priorByCat = priorExpenses.groupBy { it.categoryName.ifBlank { "Other" } }
            .mapValues { (_, list) -> round2(list.sumOf { it.amount }) }

        val allCats = (targetByCat.keys + priorByCat.keys).distinct()
        val deltas = allCats.map { catName ->
            val cur = targetByCat[catName] ?: 0.0
            val prev = priorByCat[catName] ?: 0.0
            val diff = round2(cur - prev)
            val pct = if (prev > 0.0) ((diff / prev) * 100.0).roundToInt() else null
            CategoryDelta(
                categoryName = catName,
                previousMonthAmount = cur,
                twoMonthsAgoAmount = prev,
                deltaAmount = diff,
                deltaPercent = pct
            )
        }

        val topIncrease = deltas
            .filter { it.deltaAmount > 0.01 }
            .maxByOrNull { it.deltaAmount }
        val topDecrease = deltas
            .filter { it.deltaAmount < -0.01 }
            .minByOrNull { it.deltaAmount }

        // Member breakdown for multi-member households
        val isMultiMember = members.size >= 2
        val memberTotals = mutableMapOf<Long, Pair<String, Double>>()
        if (isMultiMember && totalExpenses > 0.0) {
            for (exp in targetExpenses) {
                val shares = exp.getPayerShares(members)
                for (share in shares) {
                    val prevEntry = memberTotals[share.memberId]
                    val name = prevEntry?.first ?: share.memberName
                    val sum = (prevEntry?.second ?: 0.0) + share.amount
                    memberTotals[share.memberId] = name to sum
                }
            }
        }
        val memberSummaries = memberTotals.entries
            .filter { it.value.second > 0.0 }
            .sortedByDescending { it.value.second }
            .map { (id, pair) ->
                val amt = round2(pair.second)
                val pct = if (totalExpenses > 0.0) ((amt / totalExpenses) * 100.0).roundToInt() else 0
                MemberContributionSummary(
                    memberId = id,
                    memberName = pair.first,
                    totalPaid = amt,
                    sharePercent = pct
                )
            }

        return MonthlyPulseSummary(
            year = year,
            monthZeroIndexed = monthZeroIndexed,
            monthKey = monthKey,
            totalIncome = totalIncome,
            totalExpenses = totalExpenses,
            netSaved = netSaved,
            savingsRatePercent = savingsRate,
            topIncreaseCategory = topIncrease,
            topDecreaseCategory = topDecrease,
            memberContributions = memberSummaries,
            isMultiMemberHousehold = isMultiMember
        )
    }

    private fun isInYearMonth(ts: Long, year: Int, monthZeroIndexed: Int): Boolean {
        val c = Calendar.getInstance().apply { timeInMillis = ts }
        return c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) == monthZeroIndexed
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
}
