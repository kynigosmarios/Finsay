package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.data.entity.isSettlement
import com.example.data.entity.resolveReconciledBeneficiaries
import com.example.data.model.Household
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class HouseholdSplitConfig(
    val defaultPercentages: Map<Long, Double> = emptyMap(),
    val monthlyPercentages: Map<String, Map<Long, Double>> = emptyMap()
) {
    fun hasAnyCustomRules(): Boolean =
        ExpenseSplitRulesHelper.validatePercentages(defaultPercentages) ||
            monthlyPercentages.values.any { ExpenseSplitRulesHelper.validatePercentages(it) }

    fun toFirestoreDefaultMap(): Map<String, Double> =
        defaultPercentages.entries
            .filter { it.key > 0L && it.value.isFinite() && it.value >= 0.0 }
            .associate { it.key.toString() to ExpenseSplitRulesHelper.round2(it.value) }

    fun toFirestoreMonthlyMap(): Map<String, Map<String, Double>> =
        monthlyPercentages.entries
            .filter { ExpenseSplitRulesHelper.isValidMonthKey(it.key) && ExpenseSplitRulesHelper.validatePercentages(it.value) }
            .associate { (monthKey, map) ->
                monthKey to map.entries
                    .filter { it.key > 0L && it.value.isFinite() && it.value >= 0.0 }
                    .associate { it.key.toString() to ExpenseSplitRulesHelper.round2(it.value) }
            }
}

fun Household.toSplitConfig(): HouseholdSplitConfig {
    val defaultMap = expenseSplitDefault.entries.mapNotNull { (k, v) ->
        val id = k.trim().toLongOrNull()
        if (id != null && id > 0L && v.isFinite() && v in 0.0..100.0) id to v else null
    }.toMap()

    val monthlyMap = expenseSplitByMonth.entries.mapNotNull { (monthKey, rawInner) ->
        val cleanMonth = monthKey.trim()
        if (!ExpenseSplitRulesHelper.isValidMonthKey(cleanMonth)) return@mapNotNull null
        val parsedInner = rawInner.entries.mapNotNull { (k, v) ->
            val id = k.trim().toLongOrNull()
            if (id != null && id > 0L && v.isFinite() && v in 0.0..100.0) id to v else null
        }.toMap()
        if (ExpenseSplitRulesHelper.validatePercentages(parsedInner)) cleanMonth to parsedInner else null
    }.toMap()

    return HouseholdSplitConfig(
        defaultPercentages = if (ExpenseSplitRulesHelper.validatePercentages(defaultMap)) defaultMap else emptyMap(),
        monthlyPercentages = monthlyMap
    )
}

object ExpenseSplitRulesHelper {

    private val MONTH_KEY_REGEX = Regex("^\\d{4}-(0[1-9]|1[0-2])$")

    fun isValidMonthKey(monthKey: String): Boolean = MONTH_KEY_REGEX.matches(monthKey.trim())

    fun validatePercentages(percentages: Map<Long, Double>): Boolean {
        if (percentages.isEmpty()) return false
        var sum = 0.0
        for ((id, pct) in percentages) {
            if (id <= 0L) return false
            if (!pct.isFinite() || pct < 0.0 || pct > 100.0) return false
            sum += pct
        }
        return abs(sum - 100.0) <= 0.01
    }

    fun monthKeyForTimestamp(timestampMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        return sdf.format(Date(timestampMillis))
    }

    fun resolveEffectivePercentagesForMonth(
        config: HouseholdSplitConfig?,
        monthKey: String
    ): Map<Long, Double>? {
        if (config == null) return null
        val monthly = config.monthlyPercentages[monthKey]
        if (monthly != null && validatePercentages(monthly)) {
            return monthly
        }
        if (validatePercentages(config.defaultPercentages)) {
            return config.defaultPercentages
        }
        return null
    }

    fun isCommonHouseholdExpense(
        expense: Expense,
        activeMembers: List<FamilyMember>
    ): Boolean {
        if (expense.isSettlement) return false
        val splitType = expense.splitType
        if (splitType == "ALL_FAMILY" || splitType == "ALL" || splitType.isBlank()) {
            return true
        }
        val reconciled = expense.resolveReconciledBeneficiaries(activeMembers)
        return reconciled.isEmpty()
    }

    /**
     * Allocates a common household expense across [activeMembers] using the effective
     * split percentages for the expense's month (monthly override -> default -> equal)
     * with exact integer-cent precision (Largest Remainder Method) so there is zero
     * rounding drift and sum(allocatedShares) == round2(amount).
     * Members assigned 0% strictly receive 0.0. If a previously configured member was
     * deleted, remaining positive weights are normalized to 100% of [amount].
     */
    fun allocateCommonExpense(
        amount: Double,
        timestampMillis: Long,
        activeMembers: List<FamilyMember>,
        splitConfig: HouseholdSplitConfig?
    ): Map<Long, Double> {
        if (activeMembers.isEmpty() || amount <= 0.0 || !amount.isFinite()) return emptyMap()
        val totalCents = (amount * 100.0).roundToLong()
        if (totalCents <= 0L) {
            return activeMembers.associate { it.id to 0.0 }
        }

        val monthKey = monthKeyForTimestamp(timestampMillis)
        val effectivePercentages = resolveEffectivePercentagesForMonth(splitConfig, monthKey)

        val rawWeights: Map<Long, Double> = if (effectivePercentages == null) {
            activeMembers.associate { it.id to 1.0 }
        } else {
            val mapped = activeMembers.associate { m ->
                m.id to (effectivePercentages[m.id] ?: 0.0).coerceAtLeast(0.0)
            }
            if (mapped.values.sum() <= 0.001) {
                activeMembers.associate { it.id to 1.0 }
            } else {
                mapped
            }
        }

        val positiveEntries = activeMembers.mapIndexedNotNull { index, member ->
            val w = rawWeights[member.id] ?: 0.0
            if (w > 0.0) Triple(index, member.id, w) else null
        }
        val totalWeight = positiveEntries.sumOf { it.third }
        if (positiveEntries.isEmpty() || totalWeight <= 0.0) {
            return activeMembers.associate { it.id to 0.0 }
        }

        val centsByMember = linkedMapOf<Long, Long>()
        activeMembers.forEach { centsByMember[it.id] = 0L }

        data class FractionalAllocation(
            val originalIndex: Int,
            val memberId: Long,
            val floorCents: Long,
            val remainder: Double
        )

        val allocations = positiveEntries.map { (idx, memberId, weight) ->
            val exactCents = totalCents.toDouble() * (weight / totalWeight)
            val nearestLong = exactCents.roundToLong()
            val floorCents = if (abs(exactCents - nearestLong) < 1e-9) {
                nearestLong
            } else {
                kotlin.math.floor(exactCents).toLong()
            }.coerceAtLeast(0L)
            val remainder = (exactCents - floorCents).coerceAtLeast(0.0)
            FractionalAllocation(idx, memberId, floorCents, remainder)
        }

        var assignedCents = 0L
        allocations.forEach { alloc ->
            centsByMember[alloc.memberId] = alloc.floorCents
            assignedCents += alloc.floorCents
        }

        var leftover = totalCents - assignedCents
        if (leftover > 0L) {
            val ranked = allocations.sortedWith(
                compareByDescending<FractionalAllocation> { it.remainder }
                    .thenBy { it.originalIndex }
            )
            var cursor = 0
            while (leftover > 0L) {
                val target = ranked[cursor % ranked.size]
                centsByMember[target.memberId] = (centsByMember[target.memberId] ?: 0L) + 1L
                leftover--
                cursor++
            }
        } else if (leftover < 0L) {
            val ranked = allocations.sortedWith(
                compareBy<FractionalAllocation> { it.remainder }
                    .thenByDescending { it.originalIndex }
            )
            var cursor = 0
            while (leftover < 0L && cursor < ranked.size * 2) {
                val target = ranked[cursor % ranked.size]
                val current = centsByMember[target.memberId] ?: 0L
                if (current > 0L) {
                    centsByMember[target.memberId] = current - 1L
                    leftover++
                }
                cursor++
            }
        }

        return activeMembers.associate { member ->
            member.id to ((centsByMember[member.id] ?: 0L) / 100.0)
        }
    }

    fun buildEqualPercentages(members: List<FamilyMember>): Map<Long, Double> {
        if (members.isEmpty()) return emptyMap()
        val count = members.size
        val base = ((10000.0 / count).toLong()) / 100.0
        val result = linkedMapOf<Long, Double>()
        var assigned = 0.0
        members.forEachIndexed { idx, member ->
            if (idx == count - 1) {
                result[member.id] = round2((100.0 - assigned).coerceAtLeast(0.0))
            } else {
                result[member.id] = base
                assigned += base
            }
        }
        return result
    }

    fun buildParentsOnlyPercentages(members: List<FamilyMember>): Map<Long, Double> {
        if (members.isEmpty()) return emptyMap()
        val nonChildren = members.filter { Localization.canonicalRoleKey(it.role) != "CHILD" }
        val earners = if (nonChildren.isNotEmpty()) nonChildren else members
        val earnerShares = buildEqualPercentages(earners)
        return members.associate { m -> m.id to (earnerShares[m.id] ?: 0.0) }
    }

    fun serializeForPrefs(config: HouseholdSplitConfig): String {
        val defPart = config.toFirestoreDefaultMap().entries.joinToString(",") { "${it.key}:${it.value}" }
        val monthlyPart = config.toFirestoreMonthlyMap().entries.joinToString(";") { (month, inner) ->
            val pairs = inner.entries.joinToString(",") { "${it.key}:${it.value}" }
            "$month=$pairs"
        }
        return "D|$defPart\nM|$monthlyPart"
    }

    fun deserializeFromPrefs(raw: String?): HouseholdSplitConfig {
        if (raw.isNullOrBlank()) return HouseholdSplitConfig()
        var defaultMap = emptyMap<Long, Double>()
        val monthlyMap = mutableMapOf<String, Map<Long, Double>>()
        for (line in raw.lines()) {
            when {
                line.startsWith("D|") -> {
                    val parsed = parsePairCsv(line.removePrefix("D|"))
                    if (validatePercentages(parsed)) defaultMap = parsed
                }
                line.startsWith("M|") -> {
                    val body = line.removePrefix("M|")
                    if (body.isNotBlank()) {
                        for (entry in body.split(";")) {
                            val eq = entry.indexOf('=')
                            if (eq <= 0) continue
                            val monthKey = entry.substring(0, eq).trim()
                            val inner = parsePairCsv(entry.substring(eq + 1))
                            if (isValidMonthKey(monthKey) && validatePercentages(inner)) {
                                monthlyMap[monthKey] = inner
                            }
                        }
                    }
                }
            }
        }
        return HouseholdSplitConfig(defaultPercentages = defaultMap, monthlyPercentages = monthlyMap)
    }

    private fun parsePairCsv(csv: String): Map<Long, Double> {
        if (csv.isBlank()) return emptyMap()
        val map = linkedMapOf<Long, Double>()
        for (token in csv.split(",")) {
            val parts = token.split(":")
            if (parts.size != 2) continue
            val id = parts[0].trim().toLongOrNull() ?: continue
            val pct = parts[1].trim().toDoubleOrNull() ?: continue
            if (id > 0L && pct.isFinite() && pct in 0.0..100.0) {
                map[id] = pct
            }
        }
        return map
    }

    internal fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
