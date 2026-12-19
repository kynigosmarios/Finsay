package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.Income
import com.example.ui.components.FinsayAmountText
import com.example.ui.components.FinsayCard
import com.example.ui.components.FinsayInsetDivider
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.AnalyticsChartRange
import com.example.util.AnalyticsSpecialFilter
import com.example.util.AnalyticsTimelineChartHelper
import com.example.util.HomeDrillDownRequest
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import com.example.util.TimelineBarBucket
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun resolveChartAnchorMillis(
    range: AnalyticsChartRange,
    selectedMonthKey: String,
    currentMonthKey: String,
    selectedYearKey: String
): Long {
    val now = System.currentTimeMillis()
    return when (range) {
        AnalyticsChartRange.MONTH -> {
            val effKey = if (selectedMonthKey == "CURRENT_MONTH") currentMonthKey else selectedMonthKey
            if (effKey == currentMonthKey) {
                now
            } else {
                try {
                    val parsed = SimpleDateFormat("yyyy-MM", Locale.ROOT).parse(effKey)
                    if (parsed != null) {
                        Calendar.getInstance().apply {
                            time = parsed
                            set(Calendar.DAY_OF_MONTH, 15)
                            set(Calendar.HOUR_OF_DAY, 12)
                            set(Calendar.MINUTE, 0)
                        }.timeInMillis
                    } else now
                } catch (_: Exception) {
                    now
                }
            }
        }
        AnalyticsChartRange.YEAR -> {
            val yearInt = selectedYearKey.toIntOrNull()
            if (yearInt != null) {
                Calendar.getInstance().apply {
                    set(Calendar.YEAR, yearInt)
                    set(Calendar.MONTH, Calendar.JUNE)
                    set(Calendar.DAY_OF_MONTH, 15)
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                }.timeInMillis
            } else now
        }
        AnalyticsChartRange.DAY,
        AnalyticsChartRange.WEEK,
        AnalyticsChartRange.ALL -> now
    }
}

private fun shiftMonthKey(monthKey: String, currentMonthKey: String, deltaMonths: Int): String {
    val effKey = if (monthKey == "CURRENT_MONTH") currentMonthKey else monthKey
    return try {
        val cal = Calendar.getInstance().apply {
            time = SimpleDateFormat("yyyy-MM", Locale.ROOT).parse(effKey) ?: Date()
            add(Calendar.MONTH, deltaMonths)
        }
        val nextKey = SimpleDateFormat("yyyy-MM", Locale.ROOT).format(cal.time)
        if (nextKey == currentMonthKey) "CURRENT_MONTH" else nextKey
    } catch (_: Exception) {
        "CURRENT_MONTH"
    }
}

private fun formatChartMonthLabel(monthKey: String, currentMonthKey: String, currentMonthLabel: String, lang: Localization.Language): String {
    if (monthKey == "CURRENT_MONTH" || monthKey == currentMonthKey) return currentMonthLabel
    return try {
        val date = SimpleDateFormat("yyyy-MM", Locale.ROOT).parse(monthKey) ?: Date()
        SimpleDateFormat("LLLL yyyy", Localization.getDateLocale(lang))
            .format(date)
            .replaceFirstChar { it.uppercase(Localization.getDateLocale(lang)) }
    } catch (_: Exception) {
        monthKey
    }
}

@Composable
private fun CompactChartPeriodNavigator(
    range: AnalyticsChartRange,
    selectedMonthKey: String,
    selectedYearKey: String,
    currentMonthKey: String,
    currentMonthLabel: String,
    currentYearKey: String,
    availableMonths: List<String>,
    availableYears: List<String>,
    lang: Localization.Language,
    tagPrefix: String,
    onSelectMonthKey: (String) -> Unit,
    onSelectYearKey: (String) -> Unit
) {
    if (range != AnalyticsChartRange.MONTH && range != AnalyticsChartRange.YEAR) return

    val colors = MaterialTheme.finsayColors
    var showDropdown by remember { mutableStateOf(false) }

    Spacer(modifier = Modifier.height(10.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = colors.elevatedSurface,
            border = BorderStroke(1.dp, colors.hairlineBorder),
            modifier = Modifier.size(34.dp)
        ) {
            IconButton(
                onClick = {
                    if (range == AnalyticsChartRange.MONTH) {
                        onSelectMonthKey(shiftMonthKey(selectedMonthKey, currentMonthKey, -1))
                    } else {
                        val curY = selectedYearKey.toIntOrNull() ?: currentYearKey.toInt()
                        onSelectYearKey((curY - 1).toString())
                    }
                },
                modifier = Modifier.testTag("${tagPrefix}_prev_period")
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = if (range == AnalyticsChartRange.MONTH) "Previous Month" else "Previous Year",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = colors.brandSoft,
                border = BorderStroke(1.dp, colors.brand.copy(alpha = 0.22f)),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { showDropdown = true }
                    .testTag("${tagPrefix}_period_dropdown")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (range == AnalyticsChartRange.MONTH) Icons.Default.CalendarMonth else Icons.Default.DateRange,
                        contentDescription = null,
                        tint = colors.brand,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (range == AnalyticsChartRange.MONTH) {
                            formatChartMonthLabel(selectedMonthKey, currentMonthKey, currentMonthLabel, lang)
                        } else {
                            Localization.trFormat(lang, "Year %1\$s", "Έτος %1\$s", selectedYearKey)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = Localization.selectMonthYear(lang),
                        tint = colors.brand,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = showDropdown,
                onDismissRequest = { showDropdown = false },
                containerColor = colors.cardSurface
            ) {
                if (range == AnalyticsChartRange.MONTH) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = colors.brand, modifier = Modifier.size(16.dp))
                        },
                        text = {
                            Text(
                                text = "${Localization.currentMonth(lang)} ($currentMonthLabel)",
                                fontWeight = if (selectedMonthKey == "CURRENT_MONTH" || selectedMonthKey == currentMonthKey) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            onSelectMonthKey("CURRENT_MONTH")
                            showDropdown = false
                        }
                    )
                    availableMonths.filter { it != currentMonthKey }.forEach { monthKey ->
                        val label = formatChartMonthLabel(monthKey, currentMonthKey, currentMonthLabel, lang)
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = colors.brand, modifier = Modifier.size(16.dp))
                            },
                            text = {
                                Text(
                                    text = label,
                                    fontWeight = if (selectedMonthKey == monthKey) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSelectMonthKey(monthKey)
                                showDropdown = false
                            }
                        )
                    }
                } else {
                    availableYears.forEach { year ->
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.Default.DateRange, contentDescription = null, tint = colors.brand, modifier = Modifier.size(16.dp))
                            },
                            text = {
                                Text(
                                    text = Localization.trFormat(lang, "Year %1\$s", "Έτος %1\$s", year),
                                    fontWeight = if (selectedYearKey == year) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSelectYearKey(year)
                                showDropdown = false
                            }
                        )
                    }
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = colors.elevatedSurface,
            border = BorderStroke(1.dp, colors.hairlineBorder),
            modifier = Modifier.size(34.dp)
        ) {
            IconButton(
                onClick = {
                    if (range == AnalyticsChartRange.MONTH) {
                        onSelectMonthKey(shiftMonthKey(selectedMonthKey, currentMonthKey, 1))
                    } else {
                        val curY = selectedYearKey.toIntOrNull() ?: currentYearKey.toInt()
                        onSelectYearKey((curY + 1).toString())
                    }
                },
                modifier = Modifier.testTag("${tagPrefix}_next_period")
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = if (range == AnalyticsChartRange.MONTH) "Next Month" else "Next Year",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AnalyticsChartRangeSelector(
    selectedRange: AnalyticsChartRange,
    lang: Localization.Language,
    tagPrefix: String,
    onSelectRange: (AnalyticsChartRange) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val ranges = remember {
        listOf(
            AnalyticsChartRange.DAY,
            AnalyticsChartRange.WEEK,
            AnalyticsChartRange.MONTH,
            AnalyticsChartRange.YEAR,
            AnalyticsChartRange.ALL
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ranges.forEach { range ->
            val isSelected = range == selectedRange
            val label = when (range) {
                AnalyticsChartRange.DAY -> Localization.tr(lang, "Day", "Μέρα")
                AnalyticsChartRange.WEEK -> Localization.tr(lang, "Week", "Εβδομάδα")
                AnalyticsChartRange.MONTH -> Localization.tr(lang, "Month", "Μήνας")
                AnalyticsChartRange.YEAR -> Localization.tr(lang, "Year", "Χρόνος")
                AnalyticsChartRange.ALL -> Localization.tr(lang, "All", "Όλα")
            }
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) colors.brand else colors.elevatedSurface,
                animationSpec = tween(durationMillis = 180),
                label = "range_bg_${range.name}"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) Color.White else colors.textSecondary,
                animationSpec = tween(durationMillis = 180),
                label = "range_text_${range.name}"
            )
            val borderColor = if (isSelected) colors.brand else colors.hairlineBorder

            Surface(
                shape = CircleShape,
                color = bgColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .clip(CircleShape)
                    .clickable { onSelectRange(range) }
                    .testTag("${tagPrefix}_range_${range.name.lowercase(Locale.ROOT)}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
internal fun AnalyticsIncomeExpenseTimelineCard(
    allExpenses: List<Expense>,
    allIncomes: List<Income>,
    topFilterScope: String,
    topSelectedPeriodKey: String,
    topSelectedYearKey: String,
    currentMonthKey: String,
    currentMonthLabel: String,
    currentYearKey: String,
    availableMonths: List<String>,
    availableYears: List<String>,
    lang: Localization.Language,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current
    var selectedRangeName by rememberSaveable {
        mutableStateOf(
            when (topFilterScope) {
                "YEAR" -> AnalyticsChartRange.YEAR.name
                "ALL" -> AnalyticsChartRange.ALL.name
                else -> AnalyticsChartRange.MONTH.name
            }
        )
    }
    var chartMonthKey by rememberSaveable { mutableStateOf(topSelectedPeriodKey) }
    var chartYearKey by rememberSaveable { mutableStateOf(topSelectedYearKey) }

    // Keep chart synced whenever the user changes the top Analytics period selector
    // (rememberSaveable guarantees sync even if LazyColumn recycled this item while scrolled up)
    var lastSyncedTopScope by rememberSaveable { mutableStateOf(topFilterScope) }
    var lastSyncedTopPeriodKey by rememberSaveable { mutableStateOf(topSelectedPeriodKey) }
    var lastSyncedTopYearKey by rememberSaveable { mutableStateOf(topSelectedYearKey) }
    LaunchedEffect(topFilterScope, topSelectedPeriodKey, topSelectedYearKey) {
        if (topFilterScope != lastSyncedTopScope ||
            topSelectedPeriodKey != lastSyncedTopPeriodKey ||
            topSelectedYearKey != lastSyncedTopYearKey
        ) {
            lastSyncedTopScope = topFilterScope
            lastSyncedTopPeriodKey = topSelectedPeriodKey
            lastSyncedTopYearKey = topSelectedYearKey
            chartMonthKey = topSelectedPeriodKey
            chartYearKey = topSelectedYearKey
            selectedRangeName = when (topFilterScope) {
                "YEAR" -> AnalyticsChartRange.YEAR.name
                "ALL" -> AnalyticsChartRange.ALL.name
                else -> AnalyticsChartRange.MONTH.name
            }
        }
    }

    val selectedRange = remember(selectedRangeName) {
        AnalyticsChartRange.entries.find { it.name == selectedRangeName } ?: AnalyticsChartRange.MONTH
    }
    var selectedBucketKey by remember(selectedRange, chartMonthKey, chartYearKey) { mutableStateOf<String?>(null) }

    val anchorMillis = remember(selectedRange, chartMonthKey, currentMonthKey, chartYearKey) {
        resolveChartAnchorMillis(selectedRange, chartMonthKey, currentMonthKey, chartYearKey)
    }

    val timelineData = remember(allExpenses, allIncomes, selectedRange, anchorMillis, lang) {
        AnalyticsTimelineChartHelper.buildTimelineChartData(
            expenses = allExpenses,
            incomes = allIncomes,
            range = selectedRange,
            lang = lang,
            nowMillis = anchorMillis
        )
    }

    val selectedBucket = remember(timelineData.buckets, selectedBucketKey) {
        timelineData.buckets.find { it.key == selectedBucketKey }
    }

    val barAnimationKey = "${selectedRange.name}|$chartMonthKey|$chartYearKey|${timelineData.buckets.size}"
    var lastAnimatedBarKey by rememberSaveable { mutableStateOf("") }
    val barProgressAnim = remember { Animatable(if (lastAnimatedBarKey == barAnimationKey) 1f else 0f) }
    LaunchedEffect(barAnimationKey) {
        if (lastAnimatedBarKey != barAnimationKey) {
            lastAnimatedBarKey = barAnimationKey
            barProgressAnim.snapTo(0f)
            barProgressAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing)
            )
        } else if (barProgressAnim.value < 1f) {
            barProgressAnim.snapTo(1f)
        }
    }

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp),
        modifier = modifier.testTag("analytics_income_expense_bar_card")
    ) {
        AnalyticsSectionHeader(
            icon = Icons.Default.BarChart,
            iconTint = colors.brand,
            iconContainerColor = colors.brandSoft,
            title = Localization.tr(lang, "At a Glance", "Με μια ματιά"),
            subtitle = null
        )

        Spacer(modifier = Modifier.height(12.dp))

        AnalyticsChartRangeSelector(
            selectedRange = selectedRange,
            lang = lang,
            tagPrefix = "timeline_bar",
            onSelectRange = { range -> selectedRangeName = range.name }
        )

        CompactChartPeriodNavigator(
            range = selectedRange,
            selectedMonthKey = chartMonthKey,
            selectedYearKey = chartYearKey,
            currentMonthKey = currentMonthKey,
            currentMonthLabel = currentMonthLabel,
            currentYearKey = currentYearKey,
            availableMonths = availableMonths,
            availableYears = availableYears,
            lang = lang,
            tagPrefix = "timeline_bar",
            onSelectMonthKey = { chartMonthKey = it },
            onSelectYearKey = { chartYearKey = it }
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Legend & totals strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = colors.incomeSoft,
                border = BorderStroke(1.dp, colors.income.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(colors.income)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Localization.incomes(lang),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    FinsayAmountText(
                        amount = timelineData.totalIncome,
                        currencySymbol = currencySymbol,
                        style = FinsayTextStyles.compactAmount,
                        color = colors.income
                    )
                }
            }

            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = colors.expenseSoft,
                border = BorderStroke(1.dp, colors.expense.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(colors.expense)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Localization.expenses(lang),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    FinsayAmountText(
                        amount = timelineData.totalExpense,
                        currencySymbol = currencySymbol,
                        style = FinsayTextStyles.compactAmount,
                        color = colors.expense
                    )
                }
            }
        }

        // Interactive callout for tapped bucket
        AnimatedVisibility(
            visible = selectedBucket != null,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(140))
        ) {
            selectedBucket?.let { bucket ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.subtleSurface,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bucket.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FinsayAmountText(
                                amount = bucket.income,
                                currencySymbol = currencySymbol,
                                prefix = "+",
                                style = FinsayTextStyles.compactAmount,
                                color = colors.income
                            )
                            FinsayAmountText(
                                amount = bucket.expense,
                                currencySymbol = currencySymbol,
                                prefix = "-",
                                style = FinsayTextStyles.compactAmount,
                                color = colors.expense
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (timelineData.totalIncome <= 0.001 && timelineData.totalExpense <= 0.001) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = Localization.tr(
                        lang,
                        "No transactions recorded for this period.",
                        "Δεν υπάρχουν κινήσεις σε αυτό το διάστημα."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            GroupedIncomeExpenseBarChart(
                buckets = timelineData.buckets,
                maxAxisValue = timelineData.maxAxisValue,
                currencySymbol = currencySymbol,
                selectedRange = selectedRange,
                isCurrentYearSelected = chartYearKey == currentYearKey,
                selectedBucketKey = selectedBucketKey,
                barProgressProvider = { barProgressAnim.value },
                onSelectBucket = { key ->
                    selectedBucketKey = if (selectedBucketKey == key) null else key
                }
            )
        }
    }
}

@Composable
private fun GroupedIncomeExpenseBarChart(
    buckets: List<TimelineBarBucket>,
    maxAxisValue: Double,
    currencySymbol: String,
    selectedRange: AnalyticsChartRange,
    isCurrentYearSelected: Boolean,
    selectedBucketKey: String?,
    barProgressProvider: () -> Float,
    onSelectBucket: (String) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val chartHeight = 168.dp
    val labelHeight = 24.dp
    val yAxisWidth = 48.dp
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    // When viewing current year (12 months), scroll gently so the current month is in view
    LaunchedEffect(selectedRange, isCurrentYearSelected, buckets.size) {
        if (selectedRange == AnalyticsChartRange.YEAR && isCurrentYearSelected && buckets.size == 12) {
            val currentMonthIdx = Calendar.getInstance().get(Calendar.MONTH)
            val targetPx = with(density) { ((currentMonthIdx - 3).coerceAtLeast(0) * 46).dp.roundToPx() }
            scrollState.scrollTo(targetPx)
        } else {
            scrollState.scrollTo(0)
        }
    }

    val tickValues = remember(maxAxisValue) {
        listOf(
            maxAxisValue,
            maxAxisValue * (2.0 / 3.0),
            maxAxisValue * (1.0 / 3.0),
            0.0
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        // Pinned Vertical Amount Axis (Y-axis)
        Column(
            modifier = Modifier
                .width(yAxisWidth)
                .height(chartHeight),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            tickValues.forEach { tick ->
                Text(
                    text = AnalyticsTimelineChartHelper.formatCompactAxisAmount(tick, currencySymbol),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                    ),
                    color = colors.textTertiary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
        }

        // Plot Area (paired Green Income & Red Expense bars + X-axis labels)
        BoxWithConstraints(
            modifier = Modifier.weight(1f)
        ) {
            val needsHorizontalScroll = buckets.size > 7
            val perBucketWidth = if (needsHorizontalScroll) {
                46.dp
            } else {
                (maxWidth / buckets.size.coerceAtLeast(1)).coerceAtLeast(36.dp)
            }
            val totalContentWidth = if (needsHorizontalScroll) {
                perBucketWidth * buckets.size
            } else {
                maxWidth
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (needsHorizontalScroll) Modifier.horizontalScroll(scrollState) else Modifier)
            ) {
                Box(
                    modifier = Modifier
                        .width(totalContentWidth)
                        .height(chartHeight + labelHeight)
                ) {
                    // Horizontal gridlines behind bars
                    val gridColor = colors.hairlineBorder.copy(alpha = 0.7f)
                    val baselineColor = colors.hairlineBorder
                    val gridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight)
                    ) {
                        val steps = 3
                        for (i in 0..steps) {
                            val y = (size.height / steps) * i
                            drawLine(
                                color = if (i == steps) baselineColor else gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = if (i == steps) 1.2.dp.toPx() else 0.8.dp.toPx(),
                                pathEffect = if (i == steps) null else gridDashEffect
                            )
                        }
                    }

                    // Bar columns + X-axis labels
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        buckets.forEach { bucket ->
                            val isSelected = selectedBucketKey == bucket.key
                            val barWidthDp = when {
                                buckets.size <= 4 -> 14.dp
                                buckets.size <= 7 -> 10.dp
                                else -> 11.dp
                            }

                            Column(
                                modifier = Modifier
                                    .width(perBucketWidth)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) colors.brandSoft.copy(alpha = 0.55f) else Color.Transparent
                                    )
                                    .clickable { onSelectBucket(bucket.key) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(chartHeight)
                                        .padding(horizontal = 4.dp)
                                ) {
                                    val barW = barWidthDp.toPx().coerceAtMost((size.width - 6.dp.toPx()) / 2f)
                                    val gap = 3.dp.toPx()
                                    val pairWidth = barW * 2f + gap
                                    val startX = (size.width - pairWidth) / 2f
                                    val cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                    val minVisibleBarPx = 3.dp.toPx()
                                    val usableHeight = (size.height - 4.dp.toPx()).coerceAtLeast(1f)

                                    val barProgress = barProgressProvider()
                                    if (bucket.income > 0.001 && maxAxisValue > 0.0) {
                                        val rawH = ((bucket.income / maxAxisValue).toFloat().coerceIn(0f, 1f)) * usableHeight * barProgress
                                        val h = rawH.coerceAtLeast(minVisibleBarPx * barProgress)
                                        drawRoundRect(
                                            color = colors.income,
                                            topLeft = Offset(startX, size.height - h),
                                            size = Size(barW, h),
                                            cornerRadius = cornerRadius
                                        )
                                    }

                                    if (bucket.expense > 0.001 && maxAxisValue > 0.0) {
                                        val rawH = ((bucket.expense / maxAxisValue).toFloat().coerceIn(0f, 1f)) * usableHeight * barProgress
                                        val h = rawH.coerceAtLeast(minVisibleBarPx * barProgress)
                                        drawRoundRect(
                                            color = colors.expense,
                                            topLeft = Offset(startX + barW + gap, size.height - h),
                                            size = Size(barW, h),
                                            cornerRadius = cornerRadius
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(labelHeight),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = bucket.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                        ),
                                        color = if (isSelected) colors.textPrimary else colors.textSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AnalyticsCategoryExpensePieCard(
    allExpenses: List<Expense>,
    categories: List<ExpenseCategory>,
    topFilterScope: String,
    topSelectedPeriodKey: String,
    topSelectedYearKey: String,
    currentMonthKey: String,
    currentMonthLabel: String,
    currentYearKey: String,
    availableMonths: List<String>,
    availableYears: List<String>,
    lang: Localization.Language,
    onDrillDownToHome: (HomeDrillDownRequest) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current
    var selectedRangeName by rememberSaveable {
        mutableStateOf(
            when (topFilterScope) {
                "YEAR" -> AnalyticsChartRange.YEAR.name
                "ALL" -> AnalyticsChartRange.ALL.name
                else -> AnalyticsChartRange.MONTH.name
            }
        )
    }
    var chartMonthKey by rememberSaveable { mutableStateOf(topSelectedPeriodKey) }
    var chartYearKey by rememberSaveable { mutableStateOf(topSelectedYearKey) }

    // Keep pie chart synced whenever the user changes the top Analytics period selector
    // (rememberSaveable guarantees sync even if LazyColumn recycled this item while scrolled up)
    var lastSyncedTopScope by rememberSaveable { mutableStateOf(topFilterScope) }
    var lastSyncedTopPeriodKey by rememberSaveable { mutableStateOf(topSelectedPeriodKey) }
    var lastSyncedTopYearKey by rememberSaveable { mutableStateOf(topSelectedYearKey) }
    LaunchedEffect(topFilterScope, topSelectedPeriodKey, topSelectedYearKey) {
        if (topFilterScope != lastSyncedTopScope ||
            topSelectedPeriodKey != lastSyncedTopPeriodKey ||
            topSelectedYearKey != lastSyncedTopYearKey
        ) {
            lastSyncedTopScope = topFilterScope
            lastSyncedTopPeriodKey = topSelectedPeriodKey
            lastSyncedTopYearKey = topSelectedYearKey
            chartMonthKey = topSelectedPeriodKey
            chartYearKey = topSelectedYearKey
            selectedRangeName = when (topFilterScope) {
                "YEAR" -> AnalyticsChartRange.YEAR.name
                "ALL" -> AnalyticsChartRange.ALL.name
                else -> AnalyticsChartRange.MONTH.name
            }
        }
    }

    val selectedRange = remember(selectedRangeName) {
        AnalyticsChartRange.entries.find { it.name == selectedRangeName } ?: AnalyticsChartRange.MONTH
    }
    var selectedSliceKey by remember(selectedRange, chartMonthKey, chartYearKey) { mutableStateOf<String?>(null) }

    val anchorMillis = remember(selectedRange, chartMonthKey, currentMonthKey, chartYearKey) {
        resolveChartAnchorMillis(selectedRange, chartMonthKey, currentMonthKey, chartYearKey)
    }

    val pieData = remember(allExpenses, categories, selectedRange, anchorMillis, lang) {
        AnalyticsTimelineChartHelper.buildCategoryPieData(
            expenses = allExpenses,
            categories = categories,
            range = selectedRange,
            lang = lang,
            nowMillis = anchorMillis
        )
    }

    val selectedSlice = remember(pieData.slices, selectedSliceKey) {
        pieData.slices.find { it.key == selectedSliceKey }
    }

    val pieAnimationKey = "${selectedRange.name}|$chartMonthKey|$chartYearKey|${pieData.slices.size}"
    var lastAnimatedPieKey by rememberSaveable { mutableStateOf("") }
    val pieSweepAnim = remember { Animatable(if (lastAnimatedPieKey == pieAnimationKey) 1f else 0f) }
    LaunchedEffect(pieAnimationKey) {
        if (lastAnimatedPieKey != pieAnimationKey) {
            lastAnimatedPieKey = pieAnimationKey
            pieSweepAnim.snapTo(0f)
            pieSweepAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            )
        } else if (pieSweepAnim.value < 1f) {
            pieSweepAnim.snapTo(1f)
        }
    }

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp),
        modifier = modifier.testTag("analytics_category_pie_card")
    ) {
        AnalyticsSectionHeader(
            icon = Icons.Default.PieChart,
            iconTint = colors.expense,
            iconContainerColor = colors.expenseSoft,
            title = Localization.tr(lang, "Expenses by Category", "Έξοδα ανά Κατηγορία"),
            subtitle = null
        )

        Spacer(modifier = Modifier.height(12.dp))

        AnalyticsChartRangeSelector(
            selectedRange = selectedRange,
            lang = lang,
            tagPrefix = "category_pie",
            onSelectRange = { range -> selectedRangeName = range.name }
        )

        CompactChartPeriodNavigator(
            range = selectedRange,
            selectedMonthKey = chartMonthKey,
            selectedYearKey = chartYearKey,
            currentMonthKey = currentMonthKey,
            currentMonthLabel = currentMonthLabel,
            currentYearKey = currentYearKey,
            availableMonths = availableMonths,
            availableYears = availableYears,
            lang = lang,
            tagPrefix = "category_pie",
            onSelectMonthKey = { chartMonthKey = it },
            onSelectYearKey = { chartYearKey = it }
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (pieData.slices.isEmpty() || pieData.totalExpense <= 0.001) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = Localization.noExpensesRegistered(lang),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(204.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = colors.elevatedSurface
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        val baseStroke = 22.dp.toPx()
                        val selectedStroke = 27.dp.toPx()
                        val radius = (size.minDimension - selectedStroke) / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val rect = Rect(
                            center.x - radius,
                            center.y - radius,
                            center.x + radius,
                            center.y + radius
                        )

                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = rect.topLeft,
                            size = rect.size,
                            style = Stroke(width = baseStroke, cap = StrokeCap.Butt)
                        )

                        var startAngle = -90f
                        val gap = if (pieData.slices.size > 1) 2.2f else 0f
                        val currentSweep = pieSweepAnim.value
                        pieData.slices.forEach { slice ->
                            val rawSweep = ((slice.amount / pieData.totalExpense) * 360.0).toFloat() * currentSweep
                            val effectiveSweep = (rawSweep - gap).coerceAtLeast(if (rawSweep > 0.5f) 1.5f else 0f)
                            val isHighlighted = selectedSliceKey == null || selectedSliceKey == slice.key
                            val isSelected = selectedSliceKey == slice.key
                            val sliceColor = Color(slice.colorHex).copy(alpha = if (isHighlighted) 1f else 0.28f)

                            if (effectiveSweep > 0f) {
                                drawArc(
                                    color = sliceColor,
                                    startAngle = startAngle + (gap / 2f),
                                    sweepAngle = effectiveSweep,
                                    useCenter = false,
                                    topLeft = rect.topLeft,
                                    size = rect.size,
                                    style = Stroke(
                                        width = if (isSelected) selectedStroke else baseStroke,
                                        cap = StrokeCap.Butt
                                    )
                                )
                            }
                            startAngle += rawSweep
                        }
                    }

                    // Center KPI readout (Total or tapped Category)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 28.dp)
                    ) {
                        if (selectedSlice != null) {
                            val sliceColor = Color(selectedSlice.colorHex)
                            Text(
                                text = Localization.translateCategory(selectedSlice.rawName, lang),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = formatPiePercent(selectedSlice.percentage),
                                style = FinsayTextStyles.kpiAmount.copy(
                                    fontSize = 18.sp,
                                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                ),
                                color = sliceColor,
                                maxLines = 1
                            )
                            FinsayAmountText(
                                amount = selectedSlice.amount,
                                currencySymbol = currencySymbol,
                                style = FinsayTextStyles.compactAmount.copy(fontSize = 12.sp),
                                color = colors.textPrimary
                            )
                        } else {
                            Text(
                                text = Localization.total(lang).uppercase(),
                                style = FinsayTextStyles.eyebrow,
                                fontSize = 10.sp,
                                color = colors.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            FinsayAmountText(
                                amount = pieData.totalExpense,
                                currencySymbol = currencySymbol,
                                style = FinsayTextStyles.kpiAmount.copy(fontSize = 18.sp),
                                decimalStyle = FinsayTextStyles.compactAmount.copy(fontSize = 13.sp),
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Ranked Category Breakdown Legend (Click-to-Filter to Home)
                val pieDrillDownPeriodKey = remember(selectedRange, chartMonthKey, chartYearKey, currentMonthKey) {
                    when (selectedRange) {
                        AnalyticsChartRange.ALL -> "ALL"
                        AnalyticsChartRange.YEAR -> "YEAR:$chartYearKey"
                        AnalyticsChartRange.MONTH -> if (chartMonthKey == "CURRENT_MONTH") currentMonthKey else chartMonthKey
                        AnalyticsChartRange.DAY,
                        AnalyticsChartRange.WEEK -> currentMonthKey
                    }
                }
                val pieDaySpecialFilter = remember(selectedRange, anchorMillis, lang) {
                    if (selectedRange == AnalyticsChartRange.DAY) {
                        AnalyticsSpecialFilter(
                            badgeLabel = Localization.tr(lang, "Today", "Σήμερα"),
                            exactDayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(anchorMillis))
                        )
                    } else null
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    pieData.slices.forEachIndexed { idx, slice ->
                        val sliceColor = Color(slice.colorHex)
                        val isSelected = selectedSliceKey == slice.key
                        val displayName = Localization.translateCategory(slice.rawName, lang)
                        val resolvedCategoryId = remember(slice.categoryId, slice.rawName, displayName, categories, lang) {
                            slice.categoryId ?: categories.find {
                                it.name.equals(slice.rawName, ignoreCase = true) ||
                                    Localization.translateCategory(it.name, lang).equals(displayName, ignoreCase = true)
                            }?.id
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) sliceColor.copy(alpha = 0.10f) else Color.Transparent
                                )
                                .clickable {
                                    selectedSliceKey = slice.key
                                    onDrillDownToHome(
                                        HomeDrillDownRequest(
                                            periodKey = pieDrillDownPeriodKey,
                                            typeFilter = "EXPENSE",
                                            categoryId = resolvedCategoryId,
                                            searchQuery = if (resolvedCategoryId == null) slice.rawName else "",
                                            specialFilter = pieDaySpecialFilter
                                        )
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .testTag("overview_category_row_${slice.key}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(sliceColor)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = displayName,
                                    style = FinsayTextStyles.rowTitle,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = sliceColor.copy(alpha = 0.13f)
                                ) {
                                    Text(
                                        text = formatPiePercent(slice.percentage),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                        ),
                                        fontWeight = FontWeight.SemiBold,
                                        color = sliceColor,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                FinsayAmountText(
                                    amount = slice.amount,
                                    currencySymbol = currencySymbol,
                                    style = FinsayTextStyles.compactAmount,
                                    color = colors.textPrimary
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        if (idx < pieData.slices.lastIndex) {
                            FinsayInsetDivider(startIndent = 28.dp)
                        }
                    }
                }
            }
        }
    }
}

private fun formatPiePercent(percentage: Double): String {
    return when {
        percentage <= 0.0 -> "0%"
        percentage < 0.1 -> "<0.1%"
        else -> String.format(Locale.US, "%.1f%%", percentage)
    }
}
