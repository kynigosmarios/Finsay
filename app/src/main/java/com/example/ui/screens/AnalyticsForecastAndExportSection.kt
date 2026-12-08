package com.example.ui.screens

import android.app.DatePickerDialog
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.ui.components.FinsayAmountText
import com.example.ui.components.FinsayBadgePill
import com.example.ui.components.FinsayBadgeTone
import com.example.ui.components.FinsayCard
import com.example.ui.components.FinsayCustomIcons
import com.example.ui.components.FinsayInsetDivider
import com.example.ui.components.FinsayMotion
import com.example.ui.components.FinsaySegmentedControl
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.AnalyticsForecastHelper
import com.example.util.ExpenseReportExporter
import com.example.util.HouseholdSplitConfig
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
internal fun AnalyticsMonthForecastCard(
    allExpenses: List<Expense>,
    allIncomes: List<Income>,
    recurringExpenses: List<RecurringExpense>,
    selectedYear: Int,
    selectedMonthZeroIndexed: Int,
    lang: Localization.Language
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current
    val result = remember(
        allExpenses,
        allIncomes,
        recurringExpenses,
        selectedYear,
        selectedMonthZeroIndexed
    ) {
        AnalyticsForecastHelper.calculate(
            allExpenses = allExpenses,
            allIncomes = allIncomes,
            recurringExpenses = recurringExpenses,
            selectedYear = selectedYear,
            selectedMonthZeroIndexed = selectedMonthZeroIndexed
        )
    }

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.testTag("analytics_month_forecast_card")
    ) {
        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsForecast,
            iconTint = colors.brand,
            iconContainerColor = colors.brandSoft,
            title = Localization.monthlyComparisonTitle(lang),
            trailing = if (result.isCurrentCalendarMonth) {
                {
                    FinsayBadgePill(
                        text = "${result.elapsedDaysInMonth}/${result.totalDaysInMonth}",
                        tone = FinsayBadgeTone.BRAND,
                        leadingIcon = Icons.Default.CalendarMonth
                    )
                }
            } else null
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val expIncreased = result.expenseDeltaAmount > 0.01
            val expDecreased = result.expenseDeltaAmount < -0.01
            val expAccent = when {
                expIncreased -> colors.expense
                expDecreased -> colors.income
                else -> colors.textSecondary
            }
            val expSoft = when {
                expIncreased -> colors.expenseSoft
                expDecreased -> colors.incomeSoft
                else -> colors.elevatedSurface
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = expSoft,
                border = BorderStroke(1.dp, expAccent.copy(alpha = 0.22f))
            ) {
                Column(modifier = Modifier.padding(13.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (expIncreased) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                            contentDescription = null,
                            tint = expAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = Localization.expenses(lang),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FinsayAmountText(
                        amount = result.expenseDeltaAmount,
                        currencySymbol = currencySymbol,
                        prefix = if (result.expenseDeltaAmount >= 0) "+" else "",
                        style = FinsayTextStyles.rowAmount.copy(fontWeight = FontWeight.Bold),
                        color = expAccent
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val pctText = result.expenseDeltaPercent?.let { pct ->
                        val pctSign = if (pct >= 0) "+" else ""
                        "$pctSign$pct% "
                    } ?: ""
                    Text(
                        text = "$pctText${Localization.tr(lang, "vs prev.", "vs προηγ.")}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val incIncreased = result.incomeDeltaAmount > 0.01
            val incDecreased = result.incomeDeltaAmount < -0.01
            val incAccent = when {
                incIncreased -> colors.income
                incDecreased -> colors.expense
                else -> colors.textSecondary
            }
            val incSoft = when {
                incIncreased -> colors.incomeSoft
                incDecreased -> colors.expenseSoft
                else -> colors.elevatedSurface
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                color = incSoft,
                border = BorderStroke(1.dp, incAccent.copy(alpha = 0.22f))
            ) {
                Column(modifier = Modifier.padding(13.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (incIncreased) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                            contentDescription = null,
                            tint = incAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = Localization.incomes(lang),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FinsayAmountText(
                        amount = result.incomeDeltaAmount,
                        currencySymbol = currencySymbol,
                        prefix = if (result.incomeDeltaAmount >= 0) "+" else "",
                        style = FinsayTextStyles.rowAmount.copy(fontWeight = FontWeight.Bold),
                        color = incAccent
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val pctText = result.incomeDeltaPercent?.let { pct ->
                        val pctSign = if (pct >= 0) "+" else ""
                        "$pctSign$pct% "
                    } ?: ""
                    Text(
                        text = "$pctText${Localization.tr(lang, "vs prev.", "vs προηγ.")}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (result.isCurrentCalendarMonth) {
            Spacer(modifier = Modifier.height(14.dp))
            FinsayInsetDivider()
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = Localization.forecastEndOfMonthTitle(lang),
                style = MaterialTheme.typography.titleSmall,
                color = colors.brand
            )
            Spacer(modifier = Modifier.height(8.dp))

            val monthProgressTarget = (result.elapsedDaysInMonth.toFloat() / result.totalDaysInMonth.toFloat()).coerceIn(0f, 1f)
            val monthProgress by animateFloatAsState(
                targetValue = monthProgressTarget,
                animationSpec = FinsayMotion.ProgressSpec,
                label = "month_forecast_progress"
            )
            LinearProgressIndicator(
                progress = { monthProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape),
                color = colors.brand,
                trackColor = colors.elevatedSurface,
                strokeCap = StrokeCap.Round
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Localization.projectedTotalLabel(lang),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                FinsayAmountText(
                    amount = result.projectedEndOfMonthExpenses,
                    currencySymbol = currencySymbol,
                    style = FinsayTextStyles.compactAmount.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }

            Spacer(modifier = Modifier.height(5.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Localization.remainingScheduledLabel(lang),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                FinsayAmountText(
                    amount = result.remainingScheduledRecurringTotal,
                    currencySymbol = currencySymbol,
                    style = FinsayTextStyles.compactAmount,
                    color = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val isSurplus = result.projectedEndOfMonthNet >= 0.0
            val netColor = if (isSurplus) colors.income else colors.expense
            val netSoft = if (isSurplus) colors.incomeSoft else colors.expenseSoft
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = netSoft,
                border = BorderStroke(1.dp, netColor.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSurplus) Localization.projectedSurplusLabel(lang) else Localization.projectedOverBudgetLabel(lang),
                        style = MaterialTheme.typography.labelLarge,
                        fontSize = 12.5.sp,
                        color = netColor
                    )
                    FinsayAmountText(
                        amount = result.projectedEndOfMonthNet,
                        currencySymbol = currencySymbol,
                        prefix = if (isSurplus) "+" else "",
                        style = FinsayTextStyles.rowAmount.copy(fontWeight = FontWeight.Bold),
                        color = netColor
                    )
                }
            }
        }
    }
}

@Composable
internal fun AnalyticsDataExportCard(
    expenses: List<Expense>,
    incomes: List<Income> = emptyList(),
    categories: List<ExpenseCategory>,
    members: List<FamilyMember>,
    isPro: Boolean,
    lang: Localization.Language,
    context: Context,
    splitConfig: HouseholdSplitConfig? = null,
    onShowPremiumPaywall: (String) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current
    var exportPeriodIndex by remember { mutableIntStateOf(0) }
    var exportRangeStart by remember {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, -30)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        mutableLongStateOf(cal.timeInMillis)
    }
    var exportRangeEnd by remember {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        mutableLongStateOf(cal.timeInMillis)
    }
    var selectedExportCategoryId by remember { mutableStateOf<Long?>(null) }
    var selectedExportMemberId by remember { mutableStateOf<Long?>(null) }
    var showCategoryDropdown by remember { mutableStateOf(false) }
    var showMemberDropdown by remember { mutableStateOf(false) }

    val dateSdf = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    val filteredExportExpenses = remember(
        expenses,
        exportPeriodIndex,
        exportRangeStart,
        exportRangeEnd,
        selectedExportCategoryId,
        selectedExportMemberId
    ) {
        val nowCal = Calendar.getInstance()
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH)
        val prevCal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
        val prevYear = prevCal.get(Calendar.YEAR)
        val prevMonth = prevCal.get(Calendar.MONTH)
        val reusableCal = Calendar.getInstance()

        expenses.filter { exp ->
            val matchesPeriod = when (exportPeriodIndex) {
                0 -> {
                    reusableCal.timeInMillis = exp.timestamp
                    reusableCal.get(Calendar.YEAR) == curYear && reusableCal.get(Calendar.MONTH) == curMonth
                }
                1 -> {
                    reusableCal.timeInMillis = exp.timestamp
                    reusableCal.get(Calendar.YEAR) == prevYear && reusableCal.get(Calendar.MONTH) == prevMonth
                }
                2 -> exp.timestamp in exportRangeStart..exportRangeEnd
                else -> true
            }
            val matchesCategory = selectedExportCategoryId == null || exp.categoryId == selectedExportCategoryId
            val matchesMember = selectedExportMemberId == null ||
                exp.payerMemberId == selectedExportMemberId ||
                exp.memberIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }.contains(selectedExportMemberId)

            matchesPeriod && matchesCategory && matchesMember
        }
    }

    val filteredExportIncomes = remember(
        incomes,
        exportPeriodIndex,
        exportRangeStart,
        exportRangeEnd,
        selectedExportMemberId
    ) {
        val nowCal = Calendar.getInstance()
        val curYear = nowCal.get(Calendar.YEAR)
        val curMonth = nowCal.get(Calendar.MONTH)
        val prevCal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
        val prevYear = prevCal.get(Calendar.YEAR)
        val prevMonth = prevCal.get(Calendar.MONTH)
        val reusableCal = Calendar.getInstance()

        incomes.filter { inc ->
            val matchesPeriod = when (exportPeriodIndex) {
                0 -> {
                    reusableCal.timeInMillis = inc.timestamp
                    reusableCal.get(Calendar.YEAR) == curYear && reusableCal.get(Calendar.MONTH) == curMonth
                }
                1 -> {
                    reusableCal.timeInMillis = inc.timestamp
                    reusableCal.get(Calendar.YEAR) == prevYear && reusableCal.get(Calendar.MONTH) == prevMonth
                }
                2 -> inc.timestamp in exportRangeStart..exportRangeEnd
                else -> true
            }
            val matchesMember = selectedExportMemberId == null || inc.memberId == selectedExportMemberId
            matchesPeriod && matchesMember
        }
    }

    val exportPeriodTitle = when (exportPeriodIndex) {
        0 -> Localization.tr(lang, "Current Month", "Τρέχων Μήνας")
        1 -> Localization.tr(lang, "Previous Month", "Προηγούμενος Μήνας")
        2 -> "${dateSdf.format(exportRangeStart)} - ${dateSdf.format(exportRangeEnd)}"
        else -> Localization.tr(lang, "All Expenses", "Όλα τα Έξοδα")
    }

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.testTag("analytics_export_data_card")
    ) {
        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsDataExport,
            iconTint = colors.brand,
            iconContainerColor = colors.brandSoft,
            title = Localization.tr(lang, "Data Export", "Εξαγωγή δεδομένων"),
            badge = {
                FinsayBadgePill(
                    text = "Pro",
                    tone = FinsayBadgeTone.WARNING
                )
            },
            trailing = {
                Text(
                    text = Localization.trFormat(lang, "%1\$d items", "%1\$d έξοδα", filteredExportExpenses.size),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                    ),
                    color = colors.textSecondary
                )
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        FinsaySegmentedControl(
            options = listOf(
                Localization.tr(lang, "Current", "Τρέχων"),
                Localization.tr(lang, "Prev", "Προηγ."),
                Localization.tr(lang, "Range", "Διάστημα"),
                Localization.tr(lang, "All", "Όλα")
            ),
            selectedIndex = exportPeriodIndex,
            onSelect = { exportPeriodIndex = it },
            activeContainerColor = colors.brand,
            activeContentColor = Color.White
        )

        AnimatedVisibility(
            visible = exportPeriodIndex == 2,
            enter = FinsayMotion.ExpandEnter,
            exit = FinsayMotion.ShrinkExit
        ) {
            Column {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .clickable {
                                val cal = Calendar.getInstance().apply { timeInMillis = exportRangeStart }
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        val newCal = Calendar.getInstance().apply {
                                            set(y, m, d, 0, 0, 0)
                                            set(Calendar.MILLISECOND, 0)
                                        }
                                        exportRangeStart = newCal.timeInMillis
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }
                    ) {
                        Text(
                            text = Localization.trFormat(lang, "From: %1\$s", "Από: %1\$s", dateSdf.format(exportRangeStart)),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.brand,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            textAlign = TextAlign.Center
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .clickable {
                                val cal = Calendar.getInstance().apply { timeInMillis = exportRangeEnd }
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        val newCal = Calendar.getInstance().apply {
                                            set(y, m, d, 23, 59, 59)
                                            set(Calendar.MILLISECOND, 999)
                                        }
                                        exportRangeEnd = newCal.timeInMillis
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }
                    ) {
                        Text(
                            text = Localization.trFormat(lang, "To: %1\$s", "Έως: %1\$s", dateSdf.format(exportRangeEnd)),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.brand,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                val catName = categories.find { it.id == selectedExportCategoryId }?.let {
                    Localization.translateCategory(it.name, lang)
                } ?: Localization.tr(lang, "All categories", "Όλες οι κατηγορίες")

                Surface(
                    shape = CircleShape,
                    color = colors.elevatedSurface,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .clickable { showCategoryDropdown = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = catName,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = showCategoryDropdown,
                    onDismissRequest = { showCategoryDropdown = false },
                    containerColor = colors.cardSurface
                ) {
                    DropdownMenuItem(
                        text = { Text(Localization.tr(lang, "All categories", "Όλες οι κατηγορίες"), fontSize = 13.sp) },
                        onClick = {
                            selectedExportCategoryId = null
                            showCategoryDropdown = false
                        }
                    )
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(Localization.translateCategory(cat.name, lang), fontSize = 13.sp) },
                            onClick = {
                                selectedExportCategoryId = cat.id
                                showCategoryDropdown = false
                            }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                val memName = members.find { it.id == selectedExportMemberId }?.name
                    ?: Localization.tr(lang, "All members", "Όλα τα μέλη")

                Surface(
                    shape = CircleShape,
                    color = colors.elevatedSurface,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .clickable { showMemberDropdown = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = memName,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = showMemberDropdown,
                    onDismissRequest = { showMemberDropdown = false },
                    containerColor = colors.cardSurface
                ) {
                    DropdownMenuItem(
                        text = { Text(Localization.tr(lang, "All members", "Όλα τα μέλη"), fontSize = 13.sp) },
                        onClick = {
                            selectedExportMemberId = null
                            showMemberDropdown = false
                        }
                    )
                    members.forEach { mem ->
                        DropdownMenuItem(
                            text = { Text(mem.name, fontSize = 13.sp) },
                            onClick = {
                                selectedExportMemberId = mem.id
                                showMemberDropdown = false
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    if (!isPro) {
                        onShowPremiumPaywall("export_report")
                    } else {
                        val hasFiltered = filteredExportExpenses.isNotEmpty() || filteredExportIncomes.isNotEmpty()
                        val targetList = if (hasFiltered) filteredExportExpenses else expenses
                        val targetIncomes = if (hasFiltered) filteredExportIncomes else incomes
                        val targetTitle = if (hasFiltered) exportPeriodTitle else Localization.tr(lang, "All Transactions", "Όλες οι Συναλλαγές")
                        val startMs = if (hasFiltered && exportPeriodIndex == 2) exportRangeStart else null
                        val endMs = if (hasFiltered && exportPeriodIndex == 2) exportRangeEnd else null
                        if (targetList.isEmpty() && targetIncomes.isEmpty()) {
                            Toast.makeText(context, Localization.tr(lang, "No transactions to export", "Δεν υπάρχουν καταχωρημένες συναλλαγές προς εξαγωγή"), Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, Localization.tr(lang, "Generating and sharing PDF...", "Δημιουργία και κοινοποίηση PDF..."), Toast.LENGTH_SHORT).show()
                            ExpenseReportExporter.exportPdf(
                                context = context,
                                expenses = targetList,
                                periodTitle = targetTitle,
                                startDateMillis = startMs,
                                endDateMillis = endMs,
                                incomes = targetIncomes,
                                members = members,
                                currencySymbol = currencySymbol,
                                lang = lang,
                                splitConfig = splitConfig
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.expense, contentColor = Color.White),
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 46.dp)
                    .testTag("export_pdf_button")
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = ".pdf",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(13.dp), tint = Color.White.copy(alpha = 0.85f))
            }

            Button(
                onClick = {
                    if (!isPro) {
                        onShowPremiumPaywall("export_report")
                    } else {
                        val hasFiltered = filteredExportExpenses.isNotEmpty() || filteredExportIncomes.isNotEmpty()
                        val targetList = if (hasFiltered) filteredExportExpenses else expenses
                        val targetIncomes = if (hasFiltered) filteredExportIncomes else incomes
                        val targetTitle = if (hasFiltered) exportPeriodTitle else Localization.tr(lang, "All Transactions", "Όλες οι Συναλλαγές")
                        val startMs = if (hasFiltered && exportPeriodIndex == 2) exportRangeStart else null
                        val endMs = if (hasFiltered && exportPeriodIndex == 2) exportRangeEnd else null
                        if (targetList.isEmpty() && targetIncomes.isEmpty()) {
                            Toast.makeText(context, Localization.tr(lang, "No transactions to export", "Δεν υπάρχουν καταχωρημένες συναλλαγές προς εξαγωγή"), Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, Localization.tr(lang, "Generating and sharing CSV...", "Δημιουργία και κοινοποίηση CSV..."), Toast.LENGTH_SHORT).show()
                            ExpenseReportExporter.exportCsv(
                                context = context,
                                expenses = targetList,
                                periodTitle = targetTitle,
                                startDateMillis = startMs,
                                endDateMillis = endMs,
                                incomes = targetIncomes,
                                members = members,
                                currencySymbol = currencySymbol,
                                lang = lang,
                                splitConfig = splitConfig
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.brand, contentColor = Color.White),
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 46.dp)
                    .testTag("export_csv_button")
            ) {
                Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(17.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = ".csv",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(13.dp), tint = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}
