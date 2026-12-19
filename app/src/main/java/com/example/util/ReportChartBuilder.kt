package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.isSettlement
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

data class ReportPieSlice(
    val label: String,
    val amount: Double,
    val percentage: Double,
    val colorHex: Long
)

data class ReportPieChart(
    val title: String,
    val slices: List<ReportPieSlice>,
    val totalAmount: Double
)

data class ReportBarItem(
    val label: String,
    val primaryValue: Double,
    val secondaryValue: Double = 0.0,
    val primaryColorHex: Long = ReportChartBuilder.COLOR_INCOME,
    val secondaryColorHex: Long = ReportChartBuilder.COLOR_EXPENSE
)

data class ReportBarChart(
    val title: String,
    val items: List<ReportBarItem>,
    val maxAxisValue: Double,
    val primarySeriesLabel: String,
    val secondarySeriesLabel: String? = null,
    val isDualSeries: Boolean = false
)

data class ReportChartBundle(
    val pieChart: ReportPieChart?,
    val barChart: ReportBarChart?
) {
    val hasAnyChart: Boolean
        get() = pieChart != null || barChart != null
}

/**
 * Pure-Kotlin, 100% local chart builder and SVG renderer for Finsay exported reports
 * (PDF vector Canvas & Excel/HTML inline SVG).
 *
 * - Strictly excludes settlement transfers from expense breakdowns.
 * - Guards against empty, zero, negative, NaN, and Infinity inputs.
 * - Escapes every dynamic text label and currency symbol for HTML/SVG safety.
 */
object ReportChartBuilder {

    const val COLOR_INCOME: Long = 0xFF059669L
    const val COLOR_EXPENSE: Long = 0xFFDC2626L
    const val COLOR_PAID: Long = 0xFF2563EBL
    const val COLOR_SHARE: Long = 0xFF0D9488L
    private const val COLOR_OTHER: Long = 0xFF94A3B8L

    private const val MAX_PIE_SLICES = 8
    private const val MAX_BAR_ITEMS = 12

    fun buildCharts(
        expenses: List<Expense>,
        incomes: List<Income> = emptyList(),
        members: List<FamilyMember> = emptyList(),
        lang: Localization.Language = Localization.Language.GREEK,
        splitConfig: HouseholdSplitConfig? = null
    ): ReportChartBundle {
        val validExpenses = expenses.filter { !it.isSettlement && it.amount.isFinite() && it.amount > 0.0 }
        val validIncomes = incomes.filter { it.amount.isFinite() && it.amount > 0.0 }

        val pieChart = buildCategoryPieChart(validExpenses, lang)
        val barChart = buildComparativeBarChart(
            allExpenses = expenses,
            validExpenses = validExpenses,
            validIncomes = validIncomes,
            members = members,
            lang = lang,
            splitConfig = splitConfig
        )

        return ReportChartBundle(
            pieChart = pieChart,
            barChart = barChart
        )
    }

    private fun buildCategoryPieChart(
        validExpenses: List<Expense>,
        lang: Localization.Language
    ): ReportPieChart? {
        if (validExpenses.isEmpty()) return null

        val fallbackOther = Localization.tr(lang, "Other", "Άλλο")
        val grouped = LinkedHashMap<String, Double>()
        for (expense in validExpenses) {
            val rawName = expense.categoryName.trim().ifBlank { fallbackOther }
            val displayName = Localization.translateCategory(rawName, lang).trim().ifBlank { fallbackOther }
            grouped[displayName] = (grouped[displayName] ?: 0.0) + expense.amount
        }

        val sorted = grouped.entries
            .filter { it.value.isFinite() && it.value > 0.0001 }
            .sortedByDescending { it.value }
        if (sorted.isEmpty()) return null

        val total = sorted.sumOf { it.value }
        if (!total.isFinite() || total <= 0.0001) return null

        val palette = AnalyticsTimelineChartHelper.DISTINCT_PIE_PALETTE
        val slices = ArrayList<ReportPieSlice>()
        if (sorted.size <= MAX_PIE_SLICES) {
            sorted.forEachIndexed { idx, entry ->
                slices.add(
                    ReportPieSlice(
                        label = entry.key,
                        amount = entry.value,
                        percentage = ((entry.value / total) * 100.0).coerceIn(0.0, 100.0),
                        colorHex = palette[idx % palette.size]
                    )
                )
            }
        } else {
            val top = sorted.take(MAX_PIE_SLICES - 1)
            val remainder = sorted.drop(MAX_PIE_SLICES - 1).sumOf { it.value }
            top.forEachIndexed { idx, entry ->
                slices.add(
                    ReportPieSlice(
                        label = entry.key,
                        amount = entry.value,
                        percentage = ((entry.value / total) * 100.0).coerceIn(0.0, 100.0),
                        colorHex = palette[idx % palette.size]
                    )
                )
            }
            if (remainder > 0.0001) {
                slices.add(
                    ReportPieSlice(
                        label = fallbackOther,
                        amount = remainder,
                        percentage = ((remainder / total) * 100.0).coerceIn(0.0, 100.0),
                        colorHex = COLOR_OTHER
                    )
                )
            }
        }

        return ReportPieChart(
            title = Localization.tr(lang, "Expenses by Category", "Έξοδα ανά Κατηγορία"),
            slices = slices,
            totalAmount = total
        )
    }

    private fun buildComparativeBarChart(
        allExpenses: List<Expense>,
        validExpenses: List<Expense>,
        validIncomes: List<Income>,
        members: List<FamilyMember>,
        lang: Localization.Language,
        splitConfig: HouseholdSplitConfig?
    ): ReportBarChart? {
        if (validExpenses.isEmpty() && validIncomes.isEmpty()) return null

        val dateLocale = Localization.getDateLocale(lang)
        val monthKeyFmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
        val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)

        val monthKeys = linkedSetOf<String>()
        validExpenses.forEach { monthKeys.add(monthKeyFmt.format(Date(it.timestamp))) }
        validIncomes.forEach { monthKeys.add(monthKeyFmt.format(Date(it.timestamp))) }

        val incomeLabel = Localization.tr(lang, "Income", "Έσοδα")
        val expenseLabel = Localization.tr(lang, "Expenses", "Έξοδα")

        // 1. Multi-month timeline -> Monthly Income vs Expenses bar chart
        if (monthKeys.size >= 2) {
            val sortedMonths = monthKeys.sorted().takeLast(MAX_BAR_ITEMS)
            val distinctYears = sortedMonths.map { it.substringBefore("-") }.toSet()
            val monthDisplayFmt = SimpleDateFormat(if (distinctYears.size > 1) "MMM yy" else "MMM", dateLocale)

            val incByMonth = validIncomes.groupBy { monthKeyFmt.format(Date(it.timestamp)) }
                .mapValues { e -> e.value.sumOf { it.amount } }
            val expByMonth = validExpenses.groupBy { monthKeyFmt.format(Date(it.timestamp)) }
                .mapValues { e -> e.value.sumOf { it.amount } }

            val items = sortedMonths.map { mk ->
                val parsed = try { monthKeyFmt.parse(mk) } catch (_: Exception) { null }
                val label = if (parsed != null) {
                    monthDisplayFmt.format(parsed).replaceFirstChar { it.uppercase(dateLocale) }
                } else mk
                ReportBarItem(
                    label = label,
                    primaryValue = incByMonth[mk] ?: 0.0,
                    secondaryValue = expByMonth[mk] ?: 0.0,
                    primaryColorHex = COLOR_INCOME,
                    secondaryColorHex = COLOR_EXPENSE
                )
            }
            val rawMax = items.maxOfOrNull { maxOf(it.primaryValue, it.secondaryValue) } ?: 0.0
            if (rawMax > 0.0) {
                return ReportBarChart(
                    title = "${Localization.incomes(lang)} vs ${Localization.expenses(lang)}",
                    items = items,
                    maxAxisValue = computeNiceAxisMax(rawMax),
                    primarySeriesLabel = incomeLabel,
                    secondarySeriesLabel = expenseLabel,
                    isDualSeries = true
                )
            }
        }

        // 2. Single-month multi-day timeline -> Daily or Weekly buckets bar chart
        val dayKeys = linkedSetOf<String>()
        validExpenses.forEach { dayKeys.add(dayKeyFmt.format(Date(it.timestamp))) }
        validIncomes.forEach { dayKeys.add(dayKeyFmt.format(Date(it.timestamp))) }

        if (dayKeys.size >= 2) {
            val items: List<ReportBarItem> = if (dayKeys.size <= MAX_BAR_ITEMS) {
                val sortedDays = dayKeys.sorted()
                val dayDisplayFmt = SimpleDateFormat("dd/MM", Locale.ROOT)
                val incByDay = validIncomes.groupBy { dayKeyFmt.format(Date(it.timestamp)) }
                    .mapValues { e -> e.value.sumOf { it.amount } }
                val expByDay = validExpenses.groupBy { dayKeyFmt.format(Date(it.timestamp)) }
                    .mapValues { e -> e.value.sumOf { it.amount } }

                sortedDays.map { dk ->
                    val parsed = try { dayKeyFmt.parse(dk) } catch (_: Exception) { null }
                    val label = if (parsed != null) dayDisplayFmt.format(parsed) else dk.takeLast(5)
                    ReportBarItem(
                        label = label,
                        primaryValue = incByDay[dk] ?: 0.0,
                        secondaryValue = expByDay[dk] ?: 0.0,
                        primaryColorHex = COLOR_INCOME,
                        secondaryColorHex = COLOR_EXPENSE
                    )
                }
            } else {
                // Group into 5 clean week ranges within the month (1-7, 8-14, 15-21, 22-28, 29-31)
                val bucketLabels = listOf("1-7", "8-14", "15-21", "22-28", "29-31")
                val incBuckets = DoubleArray(5)
                val expBuckets = DoubleArray(5)
                val cal = Calendar.getInstance()
                for (inc in validIncomes) {
                    cal.timeInMillis = inc.timestamp
                    val idx = ((cal.get(Calendar.DAY_OF_MONTH) - 1) / 7).coerceIn(0, 4)
                    incBuckets[idx] += inc.amount
                }
                for (exp in validExpenses) {
                    cal.timeInMillis = exp.timestamp
                    val idx = ((cal.get(Calendar.DAY_OF_MONTH) - 1) / 7).coerceIn(0, 4)
                    expBuckets[idx] += exp.amount
                }
                bucketLabels.indices.map { i ->
                    ReportBarItem(
                        label = bucketLabels[i],
                        primaryValue = incBuckets[i],
                        secondaryValue = expBuckets[i],
                        primaryColorHex = COLOR_INCOME,
                        secondaryColorHex = COLOR_EXPENSE
                    )
                }.filterIndexed { idx, item -> idx < 4 || item.primaryValue > 0.0 || item.secondaryValue > 0.0 }
            }

            val rawMax = items.maxOfOrNull { maxOf(it.primaryValue, it.secondaryValue) } ?: 0.0
            if (rawMax > 0.0) {
                return ReportBarChart(
                    title = "${Localization.incomes(lang)} vs ${Localization.expenses(lang)}",
                    items = items,
                    maxAxisValue = computeNiceAxisMax(rawMax),
                    primarySeriesLabel = incomeLabel,
                    secondarySeriesLabel = expenseLabel,
                    isDualSeries = true
                )
            }
        }

        // 3. Multi-member comparison (Paid vs Fair Share)
        if (members.size > 1 && validExpenses.isNotEmpty()) {
            val settleResult = SettleUpCalculator.calculate(allExpenses, members, splitConfig)
            val memberItems = settleResult.memberSummaries
                .filter { it.totalPaid > 0.001 || it.totalShare > 0.001 }
                .take(MAX_BAR_ITEMS)
                .map { s ->
                    ReportBarItem(
                        label = s.member.name.ifBlank { "-" },
                        primaryValue = s.totalPaid.coerceAtLeast(0.0),
                        secondaryValue = s.totalShare.coerceAtLeast(0.0),
                        primaryColorHex = COLOR_PAID,
                        secondaryColorHex = COLOR_SHARE
                    )
                }
            val rawMax = memberItems.maxOfOrNull { maxOf(it.primaryValue, it.secondaryValue) } ?: 0.0
            if (memberItems.isNotEmpty() && rawMax > 0.0) {
                return ReportBarChart(
                    title = Localization.tr(lang, "Member Settlement (Settle Up)", "Εκκαθάριση Μελών"),
                    items = memberItems,
                    maxAxisValue = computeNiceAxisMax(rawMax),
                    primarySeriesLabel = Localization.tr(lang, "Paid", "Πλήρωσε"),
                    secondarySeriesLabel = Localization.tr(lang, "Fair Share", "Μερίδιο"),
                    isDualSeries = true
                )
            }
        }

        // 4. Fallback: Income vs Expenses totals comparison
        val totalIncome = validIncomes.sumOf { it.amount }
        val totalExpense = validExpenses.sumOf { it.amount }
        val rawMax = maxOf(totalIncome, totalExpense)
        if (!rawMax.isFinite() || rawMax <= 0.0) return null

        val items = listOf(
            ReportBarItem(
                label = incomeLabel,
                primaryValue = totalIncome,
                primaryColorHex = COLOR_INCOME
            ),
            ReportBarItem(
                label = expenseLabel,
                primaryValue = totalExpense,
                primaryColorHex = COLOR_EXPENSE
            )
        )
        return ReportBarChart(
            title = "${Localization.incomes(lang)} vs ${Localization.expenses(lang)}",
            items = items,
            maxAxisValue = computeNiceAxisMax(rawMax),
            primarySeriesLabel = Localization.tr(lang, "Amount", "Ποσό"),
            secondarySeriesLabel = null,
            isDualSeries = false
        )
    }

    fun computeNiceAxisMax(rawMax: Double): Double {
        if (!rawMax.isFinite() || rawMax <= 0.0) return 10.0
        val magnitude = 10.0.pow(floor(log10(rawMax)))
        val normalized = rawMax / magnitude
        val niceFactor = when {
            normalized <= 1.0 -> 1.0
            normalized <= 1.5 -> 1.5
            normalized <= 2.0 -> 2.0
            normalized <= 3.0 -> 3.0
            normalized <= 5.0 -> 5.0
            normalized <= 7.5 -> 7.5
            else -> 10.0
        }
        val result = ceil(niceFactor * magnitude)
        return if (result.isFinite() && result > 0.0) result else 10.0
    }

    fun toCssHex(argb: Long): String {
        val rgb = argb and 0x00FFFFFFL
        return String.format(Locale.US, "#%06X", rgb)
    }

    fun formatCompactAxisAmount(value: Double, currencySymbol: String): String {
        if (!value.isFinite() || value <= 0.001) return "0$currencySymbol"
        return when {
            value >= 1_000_000.0 -> String.format(Locale.US, "%.1fM%s", value / 1_000_000.0, currencySymbol)
            value >= 10_000.0 -> String.format(Locale.US, "%.0fk%s", value / 1_000.0, currencySymbol)
            value >= 1_000.0 -> {
                val k = value / 1_000.0
                if (kotlin.math.abs(k - kotlin.math.round(k)) < 0.05) {
                    String.format(Locale.US, "%.0fk%s", k, currencySymbol)
                } else {
                    String.format(Locale.US, "%.1fk%s", k, currencySymbol)
                }
            }
            value >= 10.0 -> String.format(Locale.US, "%.0f%s", value, currencySymbol)
            else -> String.format(Locale.US, "%.1f%s", value, currencySymbol)
        }
    }

    fun clipLabel(text: String, maxChars: Int): String {
        val cleaned = text.replace("\r", " ").replace("\n", " ").trim()
        return if (cleaned.length > maxChars) cleaned.take((maxChars - 1).coerceAtLeast(1)) + "…" else cleaned
    }

    fun escapeSvgText(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }

    /**
     * Renders self-contained inline SVG charts (Pie + Bar) suitable for embedding at the bottom
     * of Excel/HTML financial reports without any network calls or JavaScript.
     */
    fun renderChartsHtmlSection(
        bundle: ReportChartBundle,
        currencySymbol: String,
        lang: Localization.Language,
        cellEscape: (String) -> String = ::escapeSvgText
    ): String {
        if (!bundle.hasAnyChart) return ""

        val safeEscape: (String) -> String = { raw ->
            // Ensure apostrophes are also escaped after cellEscape for attribute/text safety
            cellEscape(raw).replace("'", "&#39;")
        }
        val safeCurr = escapeSvgText(currencySymbol)
        val sb = StringBuilder()

        sb.append("<div class=\"charts-section\" style=\"margin-top:24px;\">\n")
        sb.append("<h3>${escapeSvgText(Localization.analyticsStatisticalAnalysis(lang))}</h3>\n")

        bundle.pieChart?.let { pie ->
            sb.append(renderPieChartSvg(pie, currencySymbol, safeCurr, lang, safeEscape))
        }

        bundle.barChart?.let { bar ->
            sb.append(renderBarChartSvg(bar, currencySymbol, safeCurr, safeEscape))
        }

        sb.append("</div>\n")
        return sb.toString()
    }

    private fun renderPieChartSvg(
        pie: ReportPieChart,
        rawCurrencySymbol: String,
        safeCurr: String,
        lang: Localization.Language,
        safeEscape: (String) -> String
    ): String {
        val width = 640
        val height = 260
        val cx = 128.0
        val cy = 142.0
        val outerR = 86.0
        val innerR = 48.0
        val sb = StringBuilder()

        sb.append("<div style=\"border:1px solid #cbd5e1;border-radius:10px;padding:12px;margin-bottom:16px;background:#ffffff;\">\n")
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"$width\" height=\"$height\" viewBox=\"0 0 $width $height\" role=\"img\" aria-label=\"${escapeSvgText(pie.title)}\">\n")
        sb.append("<rect x=\"0\" y=\"0\" width=\"$width\" height=\"$height\" fill=\"#ffffff\"/>\n")
        sb.append("<text x=\"16\" y=\"26\" font-family=\"Arial,sans-serif\" font-size=\"14\" font-weight=\"bold\" fill=\"#047857\">${escapeSvgText(pie.title)}</text>\n")

        if (pie.slices.size == 1) {
            val single = pie.slices.first()
            val midR = (outerR + innerR) / 2.0
            val strokeW = outerR - innerR
            sb.append(
                String.format(
                    Locale.US,
                    "<circle cx=\"%.2f\" cy=\"%.2f\" r=\"%.2f\" fill=\"none\" stroke=\"%s\" stroke-width=\"%.2f\"/>\n",
                    cx, cy, midR, toCssHex(single.colorHex), strokeW
                )
            )
        } else {
            var currentAngleDeg = -90.0
            for (slice in pie.slices) {
                val sweepDeg = ((slice.amount / pie.totalAmount) * 360.0).coerceIn(0.0, 359.95)
                if (sweepDeg <= 0.05) continue
                val startRad = currentAngleDeg * PI / 180.0
                val endRad = (currentAngleDeg + sweepDeg) * PI / 180.0
                val largeArc = if (sweepDeg > 180.0) 1 else 0

                val x1 = cx + outerR * cos(startRad)
                val y1 = cy + outerR * sin(startRad)
                val x2 = cx + outerR * cos(endRad)
                val y2 = cy + outerR * sin(endRad)
                val x3 = cx + innerR * cos(endRad)
                val y3 = cy + innerR * sin(endRad)
                val x4 = cx + innerR * cos(startRad)
                val y4 = cy + innerR * sin(startRad)

                sb.append(
                    String.format(
                        Locale.US,
                        "<path d=\"M %.2f %.2f A %.2f %.2f 0 %d 1 %.2f %.2f L %.2f %.2f A %.2f %.2f 0 %d 0 %.2f %.2f Z\" fill=\"%s\" stroke=\"#ffffff\" stroke-width=\"1.5\"/>\n",
                        x1, y1, outerR, outerR, largeArc, x2, y2,
                        x3, y3, innerR, innerR, largeArc, x4, y4,
                        toCssHex(slice.colorHex)
                    )
                )
                currentAngleDeg += sweepDeg
            }
        }

        // Center total readout
        val totalHeader = escapeSvgText(Localization.total(lang).uppercase())
        val totalFormatted = escapeSvgText(String.format(Locale.US, "%.2f %s", pie.totalAmount, rawCurrencySymbol))
        sb.append(
            String.format(
                Locale.US,
                "<text x=\"%.2f\" y=\"%.2f\" text-anchor=\"middle\" font-family=\"Arial,sans-serif\" font-size=\"10\" font-weight=\"bold\" fill=\"#64748b\">%s</text>\n",
                cx, cy - 5.0, totalHeader
            )
        )
        sb.append(
            String.format(
                Locale.US,
                "<text x=\"%.2f\" y=\"%.2f\" text-anchor=\"middle\" font-family=\"Arial,sans-serif\" font-size=\"12\" font-weight=\"bold\" fill=\"#0f172a\">%s</text>\n",
                cx, cy + 12.0, totalFormatted
            )
        )

        // Right-side ranked legend
        val legendX = 252
        var rowY = 58
        for (slice in pie.slices) {
            val pctText = String.format(Locale.US, "%.1f%%", slice.percentage)
            val amtText = String.format(Locale.US, "%.2f %s", slice.amount, safeCurr)
            val labelText = safeEscape(clipLabel(slice.label, 24))
            sb.append("<rect x=\"$legendX\" y=\"${rowY - 10}\" width=\"11\" height=\"11\" rx=\"3\" fill=\"${toCssHex(slice.colorHex)}\"/>\n")
            sb.append("<text x=\"${legendX + 18}\" y=\"$rowY\" font-family=\"Arial,sans-serif\" font-size=\"11.5\" fill=\"#0f172a\">$labelText</text>\n")
            sb.append("<text x=\"520\" y=\"$rowY\" text-anchor=\"end\" font-family=\"Arial,sans-serif\" font-size=\"11\" font-weight=\"bold\" fill=\"${toCssHex(slice.colorHex)}\">$pctText</text>\n")
            sb.append("<text x=\"624\" y=\"$rowY\" text-anchor=\"end\" font-family=\"Arial,sans-serif\" font-size=\"11.5\" font-weight=\"bold\" fill=\"#0f172a\">$amtText</text>\n")
            rowY += 24
        }

        sb.append("</svg>\n</div>\n")
        return sb.toString()
    }

    private fun renderBarChartSvg(
        bar: ReportBarChart,
        rawCurrencySymbol: String,
        safeCurr: String,
        safeEscape: (String) -> String
    ): String {
        val width = 640
        val height = 270
        val plotLeft = 68.0
        val plotRight = 620.0
        val plotTop = 58.0
        val plotBottom = 228.0
        val plotW = plotRight - plotLeft
        val plotH = plotBottom - plotTop
        val sb = StringBuilder()

        sb.append("<div style=\"border:1px solid #cbd5e1;border-radius:10px;padding:12px;margin-bottom:16px;background:#ffffff;\">\n")
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"$width\" height=\"$height\" viewBox=\"0 0 $width $height\" role=\"img\" aria-label=\"${escapeSvgText(bar.title)}\">\n")
        sb.append("<rect x=\"0\" y=\"0\" width=\"$width\" height=\"$height\" fill=\"#ffffff\"/>\n")
        sb.append("<text x=\"16\" y=\"26\" font-family=\"Arial,sans-serif\" font-size=\"14\" font-weight=\"bold\" fill=\"#047857\">${escapeSvgText(bar.title)}</text>\n")

        // Legend for dual-series
        if (bar.isDualSeries && bar.secondarySeriesLabel != null && bar.items.isNotEmpty()) {
            val first = bar.items.first()
            sb.append("<rect x=\"410\" y=\"15\" width=\"10\" height=\"10\" rx=\"2\" fill=\"${toCssHex(first.primaryColorHex)}\"/>\n")
            sb.append("<text x=\"425\" y=\"24\" font-family=\"Arial,sans-serif\" font-size=\"11\" fill=\"#334155\">${escapeSvgText(bar.primarySeriesLabel)}</text>\n")
            sb.append("<rect x=\"515\" y=\"15\" width=\"10\" height=\"10\" rx=\"2\" fill=\"${toCssHex(first.secondaryColorHex)}\"/>\n")
            sb.append("<text x=\"530\" y=\"24\" font-family=\"Arial,sans-serif\" font-size=\"11\" fill=\"#334155\">${escapeSvgText(bar.secondarySeriesLabel)}</text>\n")
        }

        // Y-axis gridlines & labels (4 steps: 100%, 67%, 33%, 0%)
        val steps = 3
        for (i in 0..steps) {
            val ratio = (steps - i).toDouble() / steps.toDouble()
            val y = plotTop + (plotH * i.toDouble() / steps.toDouble())
            val tickValue = bar.maxAxisValue * ratio
            val tickLabel = escapeSvgText(formatCompactAxisAmount(tickValue, rawCurrencySymbol))
            val dashAttr = if (i == steps) "" else " stroke-dasharray=\"4,4\""
            val strokeColor = if (i == steps) "#94a3b8" else "#e2e8f0"
            sb.append(
                String.format(
                    Locale.US,
                    "<line x1=\"%.1f\" y1=\"%.1f\" x2=\"%.1f\" y2=\"%.1f\" stroke=\"%s\" stroke-width=\"1\"%s/>\n",
                    plotLeft, y, plotRight, y, strokeColor, dashAttr
                )
            )
            sb.append(
                String.format(
                    Locale.US,
                    "<text x=\"%.1f\" y=\"%.1f\" text-anchor=\"end\" font-family=\"Arial,sans-serif\" font-size=\"10\" fill=\"#64748b\">%s</text>\n",
                    plotLeft - 8.0, y + 3.5, tickLabel
                )
            )
        }

        // Bars + X-axis labels
        val count = bar.items.size.coerceAtLeast(1)
        val slotW = plotW / count.toDouble()
        val safeMax = if (bar.maxAxisValue.isFinite() && bar.maxAxisValue > 0.0) bar.maxAxisValue else 1.0

        bar.items.forEachIndexed { idx, item ->
            val slotCenterX = plotLeft + slotW * (idx + 0.5)
            if (bar.isDualSeries) {
                val barW = ((slotW * 0.34).coerceIn(6.0, 22.0))
                val gap = 3.0
                val pairW = barW * 2.0 + gap
                val startX = slotCenterX - pairW / 2.0

                if (item.primaryValue.isFinite() && item.primaryValue > 0.001) {
                    val h = ((item.primaryValue / safeMax).coerceIn(0.0, 1.0) * plotH).coerceAtLeast(2.5)
                    sb.append(
                        String.format(
                            Locale.US,
                            "<rect x=\"%.2f\" y=\"%.2f\" width=\"%.2f\" height=\"%.2f\" rx=\"2.5\" fill=\"%s\"/>\n",
                            startX, plotBottom - h, barW, h, toCssHex(item.primaryColorHex)
                        )
                    )
                }
                if (item.secondaryValue.isFinite() && item.secondaryValue > 0.001) {
                    val h = ((item.secondaryValue / safeMax).coerceIn(0.0, 1.0) * plotH).coerceAtLeast(2.5)
                    sb.append(
                        String.format(
                            Locale.US,
                            "<rect x=\"%.2f\" y=\"%.2f\" width=\"%.2f\" height=\"%.2f\" rx=\"2.5\" fill=\"%s\"/>\n",
                            startX + barW + gap, plotBottom - h, barW, h, toCssHex(item.secondaryColorHex)
                        )
                    )
                }
            } else {
                val barW = ((slotW * 0.42).coerceIn(14.0, 56.0))
                val startX = slotCenterX - barW / 2.0
                if (item.primaryValue.isFinite() && item.primaryValue > 0.001) {
                    val h = ((item.primaryValue / safeMax).coerceIn(0.0, 1.0) * plotH).coerceAtLeast(2.5)
                    sb.append(
                        String.format(
                            Locale.US,
                            "<rect x=\"%.2f\" y=\"%.2f\" width=\"%.2f\" height=\"%.2f\" rx=\"3\" fill=\"%s\"/>\n",
                            startX, plotBottom - h, barW, h, toCssHex(item.primaryColorHex)
                        )
                    )
                    val valueLabel = String.format(Locale.US, "%.2f %s", item.primaryValue, safeCurr)
                    sb.append(
                        String.format(
                            Locale.US,
                            "<text x=\"%.2f\" y=\"%.2f\" text-anchor=\"middle\" font-family=\"Arial,sans-serif\" font-size=\"10.5\" font-weight=\"bold\" fill=\"#0f172a\">%s</text>\n",
                            slotCenterX, (plotBottom - h - 6.0).coerceAtLeast(plotTop + 8.0), valueLabel
                        )
                    )
                }
            }

            val maxLabelChars = if (count > 8) 8 else 14
            val xLabel = safeEscape(clipLabel(item.label, maxLabelChars))
            sb.append(
                String.format(
                    Locale.US,
                    "<text x=\"%.2f\" y=\"%.1f\" text-anchor=\"middle\" font-family=\"Arial,sans-serif\" font-size=\"10\" fill=\"#334155\">%s</text>\n",
                    slotCenterX, plotBottom + 18.0, xLabel
                )
            )
        }

        sb.append("</svg>\n</div>\n")
        return sb.toString()
    }
}
