package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.Income
import com.example.data.entity.excludingSettlements
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

enum class AnalyticsChartRange {
    DAY,
    WEEK,
    MONTH,
    YEAR,
    ALL
}

data class TimelineBarBucket(
    val key: String,
    val label: String,
    val income: Double,
    val expense: Double
)

data class TimelineChartData(
    val buckets: List<TimelineBarBucket>,
    val totalIncome: Double,
    val totalExpense: Double,
    val maxAxisValue: Double,
    val periodSubtitle: String
)

data class CategoryPieSliceData(
    val key: String,
    val categoryId: Long?,
    val rawName: String,
    val amount: Double,
    val percentage: Double,
    val colorHex: Long
)

data class CategoryPieChartData(
    val slices: List<CategoryPieSliceData>,
    val totalExpense: Double,
    val periodSubtitle: String
)

/**
 * Pure, deterministic data aggregation helper for the Overview Income-vs-Expenses
 * timeline bar chart and the Category Expense percentage pie chart.
 *
 * Strictly excludes split settlements so totals stay 100% consistent with all
 * existing Finsay analytics screens.
 */
object AnalyticsTimelineChartHelper {

    /**
     * Curated 12-hue high-contrast FinTech categorical palette ordered so adjacent
     * slices sit on opposite sides of the color wheel and stay crisp in light & dark themes.
     */
    val DISTINCT_PIE_PALETTE = longArrayOf(
        0xFF2563EB, // Cobalt Blue
        0xFF10B981, // Emerald Mint
        0xFFF59E0B, // Warm Amber Gold
        0xFFF43F5E, // Coral Rose
        0xFF8B5CF6, // Electric Violet
        0xFF06B6D4, // Crisp Cyan
        0xFFEA580C, // Sunset Tangerine
        0xFFEC4899, // Magenta Berry
        0xFF14B8A6, // Deep Teal
        0xFF84CC16, // Fresh Lime
        0xFF6366F1, // Bright Indigo
        0xFFEAB308  // Sunny Marigold
    )

    fun buildTimelineChartData(
        expenses: List<Expense>,
        incomes: List<Income>,
        range: AnalyticsChartRange,
        lang: Localization.Language,
        nowMillis: Long = System.currentTimeMillis()
    ): TimelineChartData {
        val realExpenses = expenses.excludingSettlements()
        val locale = Localization.getDateLocale(lang)
        val (startMs, endMs) = resolveRangeWindow(range, nowMillis)

        val filteredExpenses = if (startMs != null && endMs != null) {
            realExpenses.filter { it.timestamp in startMs..endMs }
        } else {
            realExpenses
        }
        val filteredIncomes = if (startMs != null && endMs != null) {
            incomes.filter { it.timestamp in startMs..endMs }
        } else {
            incomes
        }

        val subtitle = formatRangeSubtitle(range, lang, locale, nowMillis, filteredExpenses, filteredIncomes)

        val buckets: List<TimelineBarBucket> = when (range) {
            AnalyticsChartRange.DAY -> buildDayBuckets(filteredExpenses, filteredIncomes)
            AnalyticsChartRange.WEEK -> buildWeekBuckets(filteredExpenses, filteredIncomes, locale, startMs!!)
            AnalyticsChartRange.MONTH -> buildMonthBuckets(filteredExpenses, filteredIncomes, nowMillis)
            AnalyticsChartRange.YEAR -> buildYearBuckets(filteredExpenses, filteredIncomes, locale, nowMillis)
            AnalyticsChartRange.ALL -> buildAllTimeBuckets(filteredExpenses, filteredIncomes, locale, nowMillis)
        }

        val totalIncome = filteredIncomes.sumOf { it.amount }
        val totalExpense = filteredExpenses.sumOf { it.amount }
        val rawMax = buckets.maxOfOrNull { maxOf(it.income, it.expense) } ?: 0.0
        val maxAxisValue = computeNiceMaxY(rawMax)

        return TimelineChartData(
            buckets = buckets,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            maxAxisValue = maxAxisValue,
            periodSubtitle = subtitle
        )
    }

    fun buildCategoryPieData(
        expenses: List<Expense>,
        categories: List<ExpenseCategory>,
        range: AnalyticsChartRange,
        lang: Localization.Language,
        nowMillis: Long = System.currentTimeMillis()
    ): CategoryPieChartData {
        val realExpenses = expenses.excludingSettlements()
        val locale = Localization.getDateLocale(lang)
        val (startMs, endMs) = resolveRangeWindow(range, nowMillis)

        val filteredExpenses = if (startMs != null && endMs != null) {
            realExpenses.filter { it.timestamp in startMs..endMs }
        } else {
            realExpenses
        }

        val subtitle = formatRangeSubtitle(range, lang, locale, nowMillis, filteredExpenses, emptyList())
        val totalExpense = filteredExpenses.sumOf { it.amount }
        if (filteredExpenses.isEmpty() || totalExpense <= 0.0) {
            return CategoryPieChartData(
                slices = emptyList(),
                totalExpense = 0.0,
                periodSubtitle = subtitle
            )
        }

        val expenseCategories = categories.filter { !it.isIncomeCategory }
        val categoryById = expenseCategories.associateBy { it.id }
        val categoryByNormName = expenseCategories.associateBy {
            GreekVoiceParser.normalizeGreek(it.name.trim().lowercase(Locale.ROOT))
        }

        data class Accumulator(
            val key: String,
            val categoryId: Long?,
            val rawName: String,
            var amount: Double = 0.0
        )

        val buckets = linkedMapOf<String, Accumulator>()

        filteredExpenses.forEach { exp ->
            val matchedCat = categoryById[exp.categoryId]
                ?: exp.categoryName.takeIf { it.isNotBlank() }?.let { raw ->
                    categoryByNormName[GreekVoiceParser.normalizeGreek(raw.trim().lowercase(Locale.ROOT))]
                }

            val key: String
            val catId: Long?
            val rawName: String

            if (matchedCat != null) {
                key = "cat_${matchedCat.id}"
                catId = matchedCat.id
                rawName = matchedCat.name
            } else {
                val fallbackName = exp.categoryName.trim().ifBlank { "Other" }
                key = "other_${GreekVoiceParser.normalizeGreek(fallbackName.lowercase(Locale.ROOT))}"
                catId = null
                rawName = fallbackName
            }

            val acc = buckets.getOrPut(key) {
                Accumulator(
                    key = key,
                    categoryId = catId,
                    rawName = rawName
                )
            }
            acc.amount += exp.amount
        }

        val slices = buckets.values
            .filter { it.amount > 0.001 }
            .sortedByDescending { it.amount }
            .mapIndexed { idx, acc ->
                CategoryPieSliceData(
                    key = acc.key,
                    categoryId = acc.categoryId,
                    rawName = acc.rawName,
                    amount = acc.amount,
                    percentage = (acc.amount / totalExpense) * 100.0,
                    colorHex = DISTINCT_PIE_PALETTE[idx % DISTINCT_PIE_PALETTE.size]
                )
            }

        return CategoryPieChartData(
            slices = slices,
            totalExpense = totalExpense,
            periodSubtitle = subtitle
        )
    }

    /**
     * Returns inclusive [startMs, endMs] for the given range anchored at [nowMillis],
     * or (null, null) for [AnalyticsChartRange.ALL].
     */
    fun resolveRangeWindow(range: AnalyticsChartRange, nowMillis: Long): Pair<Long?, Long?> {
        if (range == AnalyticsChartRange.ALL) return Pair(null, null)

        val startCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val endCal = Calendar.getInstance().apply { timeInMillis = nowMillis }

        when (range) {
            AnalyticsChartRange.DAY -> {
                setStartOfDay(startCal)
                setEndOfDay(endCal)
            }
            AnalyticsChartRange.WEEK -> {
                val dow = startCal.get(Calendar.DAY_OF_WEEK)
                val daysFromMonday = (dow + 5) % 7 // Mon->0, Tue->1, ..., Sun->6
                startCal.add(Calendar.DAY_OF_YEAR, -daysFromMonday)
                setStartOfDay(startCal)

                endCal.timeInMillis = startCal.timeInMillis
                endCal.add(Calendar.DAY_OF_YEAR, 6)
                setEndOfDay(endCal)
            }
            AnalyticsChartRange.MONTH -> {
                startCal.set(Calendar.DAY_OF_MONTH, 1)
                setStartOfDay(startCal)

                endCal.set(Calendar.DAY_OF_MONTH, endCal.getActualMaximum(Calendar.DAY_OF_MONTH))
                setEndOfDay(endCal)
            }
            AnalyticsChartRange.YEAR -> {
                startCal.set(Calendar.MONTH, Calendar.JANUARY)
                startCal.set(Calendar.DAY_OF_MONTH, 1)
                setStartOfDay(startCal)

                endCal.set(Calendar.MONTH, Calendar.DECEMBER)
                endCal.set(Calendar.DAY_OF_MONTH, 31)
                setEndOfDay(endCal)
            }
            AnalyticsChartRange.ALL -> return Pair(null, null)
        }
        return Pair(startCal.timeInMillis, endCal.timeInMillis)
    }

    fun computeNiceMaxY(rawMax: Double): Double {
        if (rawMax <= 0.0) return 100.0
        val padded = rawMax * 1.12
        val exponent = floor(log10(padded))
        val magnitude = 10.0.pow(exponent)
        val fraction = padded / magnitude
        val niceFraction = when {
            fraction <= 1.0 -> 1.0
            fraction <= 1.2 -> 1.2
            fraction <= 1.5 -> 1.5
            fraction <= 2.0 -> 2.0
            fraction <= 2.5 -> 2.5
            fraction <= 3.0 -> 3.0
            fraction <= 4.0 -> 4.0
            fraction <= 5.0 -> 5.0
            fraction <= 6.0 -> 6.0
            fraction <= 8.0 -> 8.0
            else -> 10.0
        }
        return ceil(niceFraction * magnitude)
    }

    fun formatCompactAxisAmount(value: Double, currencySymbol: String): String {
        if (value <= 0.0) return "0"
        return when {
            value >= 1_000_000.0 -> {
                val m = value / 1_000_000.0
                val text = if (m % 1.0 < 0.05) String.format(Locale.US, "%.0fM", m) else String.format(Locale.US, "%.1fM", m)
                "$text$currencySymbol"
            }
            value >= 10_000.0 -> "${String.format(Locale.US, "%.0f", value / 1_000.0)}k$currencySymbol"
            value >= 1_000.0 -> {
                val k = value / 1_000.0
                val text = if (k % 1.0 < 0.05) String.format(Locale.US, "%.0fk", k) else String.format(Locale.US, "%.1fk", k)
                "$text$currencySymbol"
            }
            else -> "${String.format(Locale.US, "%.0f", value)}$currencySymbol"
        }
    }

    private fun buildDayBuckets(
        expenses: List<Expense>,
        incomes: List<Income>
    ): List<TimelineBarBucket> {
        val labels = listOf("00–06", "06–12", "12–18", "18–24")
        val incSums = DoubleArray(4)
        val expSums = DoubleArray(4)
        val cal = Calendar.getInstance()

        incomes.forEach { inc ->
            cal.timeInMillis = inc.timestamp
            val idx = (cal.get(Calendar.HOUR_OF_DAY) / 6).coerceIn(0, 3)
            incSums[idx] += inc.amount
        }
        expenses.forEach { exp ->
            cal.timeInMillis = exp.timestamp
            val idx = (cal.get(Calendar.HOUR_OF_DAY) / 6).coerceIn(0, 3)
            expSums[idx] += exp.amount
        }

        return List(4) { idx ->
            TimelineBarBucket(
                key = "day_$idx",
                label = labels[idx],
                income = incSums[idx],
                expense = expSums[idx]
            )
        }
    }

    private fun buildWeekBuckets(
        expenses: List<Expense>,
        incomes: List<Income>,
        locale: Locale,
        mondayStartMs: Long
    ): List<TimelineBarBucket> {
        val dayFmt = SimpleDateFormat("EEE", locale)
        val incSums = DoubleArray(7)
        val expSums = DoubleArray(7)
        val cal = Calendar.getInstance()

        incomes.forEach { inc ->
            cal.timeInMillis = inc.timestamp
            val idx = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
            incSums[idx] += inc.amount
        }
        expenses.forEach { exp ->
            cal.timeInMillis = exp.timestamp
            val idx = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
            expSums[idx] += exp.amount
        }

        return List(7) { idx ->
            cal.timeInMillis = mondayStartMs
            cal.add(Calendar.DAY_OF_YEAR, idx)
            val shortLabel = dayFmt.format(cal.time)
                .trimEnd('.')
                .replaceFirstChar { it.uppercase(locale) }
                .take(3)
            TimelineBarBucket(
                key = "week_$idx",
                label = shortLabel,
                income = incSums[idx],
                expense = expSums[idx]
            )
        }
    }

    private fun buildMonthBuckets(
        expenses: List<Expense>,
        incomes: List<Income>,
        nowMillis: Long
    ): List<TimelineBarBucket> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val labels = listOf("1–7", "8–14", "15–21", "22–$maxDay")
        val incSums = DoubleArray(4)
        val expSums = DoubleArray(4)

        fun dayToBucket(dayOfMonth: Int): Int = when {
            dayOfMonth <= 7 -> 0
            dayOfMonth <= 14 -> 1
            dayOfMonth <= 21 -> 2
            else -> 3
        }

        incomes.forEach { inc ->
            cal.timeInMillis = inc.timestamp
            incSums[dayToBucket(cal.get(Calendar.DAY_OF_MONTH))] += inc.amount
        }
        expenses.forEach { exp ->
            cal.timeInMillis = exp.timestamp
            expSums[dayToBucket(cal.get(Calendar.DAY_OF_MONTH))] += exp.amount
        }

        return List(4) { idx ->
            TimelineBarBucket(
                key = "month_$idx",
                label = labels[idx],
                income = incSums[idx],
                expense = expSums[idx]
            )
        }
    }

    private fun buildYearBuckets(
        expenses: List<Expense>,
        incomes: List<Income>,
        locale: Locale,
        nowMillis: Long
    ): List<TimelineBarBucket> {
        val monthFmt = SimpleDateFormat("MMM", locale)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val year = cal.get(Calendar.YEAR)
        val incSums = DoubleArray(12)
        val expSums = DoubleArray(12)

        incomes.forEach { inc ->
            cal.timeInMillis = inc.timestamp
            incSums[cal.get(Calendar.MONTH).coerceIn(0, 11)] += inc.amount
        }
        expenses.forEach { exp ->
            cal.timeInMillis = exp.timestamp
            expSums[cal.get(Calendar.MONTH).coerceIn(0, 11)] += exp.amount
        }

        return List(12) { monthIdx ->
            cal.set(Calendar.YEAR, year)
            cal.set(Calendar.MONTH, monthIdx)
            cal.set(Calendar.DAY_OF_MONTH, 1)
            val shortLabel = monthFmt.format(cal.time)
                .trimEnd('.')
                .replaceFirstChar { it.uppercase(locale) }
                .take(4)
            TimelineBarBucket(
                key = "year_${year}_$monthIdx",
                label = shortLabel,
                income = incSums[monthIdx],
                expense = expSums[monthIdx]
            )
        }
    }

    private fun buildAllTimeBuckets(
        expenses: List<Expense>,
        incomes: List<Income>,
        locale: Locale,
        nowMillis: Long
    ): List<TimelineBarBucket> {
        val cal = Calendar.getInstance()
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentYear = nowCal.get(Calendar.YEAR)

        val allTimestamps = buildList {
            expenses.forEach { add(it.timestamp) }
            incomes.forEach { add(it.timestamp) }
        }
        if (allTimestamps.isEmpty()) {
            return listOf(
                TimelineBarBucket(
                    key = "all_$currentYear",
                    label = currentYear.toString(),
                    income = 0.0,
                    expense = 0.0
                )
            )
        }

        val years = allTimestamps.map { ts ->
            cal.timeInMillis = ts
            cal.get(Calendar.YEAR)
        }
        val minYear = years.min()
        val maxYear = years.max()

        if (maxYear > minYear) {
            val incByYear = mutableMapOf<Int, Double>()
            val expByYear = mutableMapOf<Int, Double>()
            incomes.forEach { inc ->
                cal.timeInMillis = inc.timestamp
                val y = cal.get(Calendar.YEAR)
                incByYear[y] = (incByYear[y] ?: 0.0) + inc.amount
            }
            expenses.forEach { exp ->
                cal.timeInMillis = exp.timestamp
                val y = cal.get(Calendar.YEAR)
                expByYear[y] = (expByYear[y] ?: 0.0) + exp.amount
            }
            return (minYear..maxYear).map { y ->
                TimelineBarBucket(
                    key = "all_y_$y",
                    label = y.toString(),
                    income = incByYear[y] ?: 0.0,
                    expense = expByYear[y] ?: 0.0
                )
            }
        } else {
            // Single year of history: group by month from first recorded month to last recorded month
            val months = allTimestamps.map { ts ->
                cal.timeInMillis = ts
                cal.get(Calendar.MONTH)
            }
            val minMonth = months.min().coerceIn(0, 11)
            val maxMonth = months.max().coerceIn(0, 11)
            val incByMonth = DoubleArray(12)
            val expByMonth = DoubleArray(12)

            incomes.forEach { inc ->
                cal.timeInMillis = inc.timestamp
                incByMonth[cal.get(Calendar.MONTH).coerceIn(0, 11)] += inc.amount
            }
            expenses.forEach { exp ->
                cal.timeInMillis = exp.timestamp
                expByMonth[cal.get(Calendar.MONTH).coerceIn(0, 11)] += exp.amount
            }

            val monthFmt = SimpleDateFormat("MMM", locale)
            return (minMonth..maxMonth).map { m ->
                cal.set(Calendar.YEAR, minYear)
                cal.set(Calendar.MONTH, m)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                val shortLabel = monthFmt.format(cal.time)
                    .trimEnd('.')
                    .replaceFirstChar { it.uppercase(locale) }
                    .take(4)
                TimelineBarBucket(
                    key = "all_m_${minYear}_$m",
                    label = shortLabel,
                    income = incByMonth[m],
                    expense = expByMonth[m]
                )
            }
        }
    }

    private fun formatRangeSubtitle(
        range: AnalyticsChartRange,
        lang: Localization.Language,
        locale: Locale,
        nowMillis: Long,
        filteredExpenses: List<Expense>,
        filteredIncomes: List<Income>
    ): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return when (range) {
            AnalyticsChartRange.DAY -> {
                val dateText = SimpleDateFormat("d MMM yyyy", locale).format(cal.time)
                "${Localization.tr(lang, "Today", "Σήμερα")} • $dateText"
            }
            AnalyticsChartRange.WEEK -> {
                val (startMs, endMs) = resolveRangeWindow(AnalyticsChartRange.WEEK, nowMillis)
                val fmt = SimpleDateFormat("d MMM", locale)
                "${fmt.format(Date(startMs!!))} – ${fmt.format(Date(endMs!!))}"
            }
            AnalyticsChartRange.MONTH -> {
                SimpleDateFormat("LLLL yyyy", locale).format(cal.time).replaceFirstChar { it.uppercase(locale) }
            }
            AnalyticsChartRange.YEAR -> {
                Localization.trFormat(lang, "Year %1\$s", "Έτος %1\$s", cal.get(Calendar.YEAR).toString())
            }
            AnalyticsChartRange.ALL -> {
                val allTs = buildList {
                    filteredExpenses.forEach { add(it.timestamp) }
                    filteredIncomes.forEach { add(it.timestamp) }
                }
                if (allTs.isEmpty()) {
                    Localization.tr(lang, "All Time", "Όλο το διάστημα")
                } else {
                    val c = Calendar.getInstance()
                    val years = allTs.map {
                        c.timeInMillis = it
                        c.get(Calendar.YEAR)
                    }
                    val minY = years.min()
                    val maxY = years.max()
                    if (minY == maxY) {
                        "${Localization.tr(lang, "All Time", "Όλο το διάστημα")} ($minY)"
                    } else {
                        "${Localization.tr(lang, "All Time", "Όλο το διάστημα")} ($minY–$maxY)"
                    }
                }
            }
        }
    }

    private fun setStartOfDay(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
    }

    private fun setEndOfDay(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
    }
}
