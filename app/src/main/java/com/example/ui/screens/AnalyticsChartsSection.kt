package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TrendingUp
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.FinsayAmountText
import com.example.ui.components.FinsayBadgePill
import com.example.ui.components.FinsayBadgeTone
import com.example.ui.components.FinsayCard
import com.example.ui.components.FinsayCustomIcons
import com.example.ui.components.FinsayInsetDivider
import com.example.ui.components.FinsaySegmentedControl
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.AnalyticsSpecialFilter
import com.example.util.HomeDrillDownRequest
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PieChartSlice(
    val label: String,
    val value: Double,
    val color: Color,
    val onClick: (() -> Unit)? = null
)

@Composable
internal fun AnalyticsSectionHeader(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color = MaterialTheme.finsayColors.textSecondary,
    iconContainerColor: Color = iconTint.copy(alpha = 0.12f),
    badge: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.finsayColors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = if (trailing != null) 8.dp else 0.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = iconContainerColor,
                border = BorderStroke(0.8.dp, iconTint.copy(alpha = 0.16f)),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = FinsayTextStyles.sectionTitle,
                        fontSize = 15.5.sp,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badge != null) {
                        badge()
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        style = FinsayTextStyles.rowSubtitle,
                        fontSize = 11.5.sp,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun PieChartView(
    slices: List<PieChartSlice>,
    totalAmount: Double,
    appLanguage: String = "EN",
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val lang = Localization.Language.fromCode(appLanguage)
    val currencySymbol = LocalCurrencySymbol.current
    val total = totalAmount.coerceAtLeast(1.0)
    val validSlices = remember(slices) {
        slices.filter { it.value > 0.001 }.sortedByDescending { it.value }
    }

    if (validSlices.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(120.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = Localization.noExpensesRegistered(lang),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        return
    }

    var sweepTarget by remember(validSlices) { mutableFloatStateOf(0f) }
    LaunchedEffect(validSlices) {
        sweepTarget = 1f
    }
    val animatedSweep by animateFloatAsState(
        targetValue = sweepTarget,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "donut_sweep"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(196.dp),
            contentAlignment = Alignment.Center
        ) {
            val trackColor = colors.elevatedSurface
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                val strokeWidth = 18.dp.toPx()
                val radius = (size.minDimension - strokeWidth) / 2f
                val centerOffset = Offset(size.width / 2f, size.height / 2f)
                val rect = Rect(
                    centerOffset.x - radius,
                    centerOffset.y - radius,
                    centerOffset.x + radius,
                    centerOffset.y + radius
                )

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = rect.topLeft,
                    size = rect.size,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                var startAngle = -90f
                val gap = if (validSlices.size > 1) 5f else 0f
                validSlices.forEach { slice ->
                    val rawSweep = ((slice.value / total) * 360f).toFloat() * animatedSweep
                    val effectiveSweep = (rawSweep - gap).coerceAtLeast(if (rawSweep > 0.5f) 1.5f else 0f)
                    if (effectiveSweep > 0f) {
                        drawArc(
                            color = slice.color,
                            startAngle = startAngle + (gap / 2f),
                            sweepAngle = effectiveSweep,
                            useCenter = false,
                            topLeft = rect.topLeft,
                            size = rect.size,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                    startAngle += rawSweep
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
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
                    amount = totalAmount,
                    currencySymbol = currencySymbol,
                    style = FinsayTextStyles.kpiAmount.copy(fontSize = 18.sp),
                    decimalStyle = FinsayTextStyles.compactAmount.copy(fontSize = 13.sp),
                    color = colors.textPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Clean ranked legend rows
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            validSlices.forEachIndexed { idx, slice ->
                val pct = ((slice.value / total) * 100).toInt()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (slice.onClick != null) {
                                Modifier.clickable { slice.onClick.invoke() }
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 7.dp)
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
                                .background(slice.color)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = slice.label,
                            style = FinsayTextStyles.rowTitle,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = slice.color.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = slice.color,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        FinsayAmountText(
                            amount = slice.value,
                            currencySymbol = currencySymbol,
                            style = FinsayTextStyles.compactAmount,
                            color = colors.textPrimary
                        )
                    }
                }
                if (idx < validSlices.lastIndex) {
                    FinsayInsetDivider(startIndent = 28.dp)
                }
            }
        }
    }
}

@Composable
internal fun ChartTypeToggle(
    selectedType: Int,
    onSelectType: (Int) -> Unit,
    activeColor: Color = MaterialTheme.finsayColors.brand,
    appLanguage: String = "EN",
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val lang = Localization.Language.fromCode(appLanguage)
    Surface(
        shape = CircleShape,
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.hairlineBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val barBg by animateColorAsState(
                targetValue = if (selectedType == 0) activeColor else Color.Transparent,
                animationSpec = tween(180),
                label = "chart_toggle_bar_bg"
            )
            val barTint by animateColorAsState(
                targetValue = if (selectedType == 0) Color.White else colors.textSecondary,
                animationSpec = tween(180),
                label = "chart_toggle_bar_tint"
            )
            Surface(
                shape = CircleShape,
                color = barBg,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable { onSelectType(0) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = Localization.barChartView(lang),
                        tint = barTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            val pieBg by animateColorAsState(
                targetValue = if (selectedType == 1) activeColor else Color.Transparent,
                animationSpec = tween(180),
                label = "chart_toggle_pie_bg"
            )
            val pieTint by animateColorAsState(
                targetValue = if (selectedType == 1) Color.White else colors.textSecondary,
                animationSpec = tween(180),
                label = "chart_toggle_pie_tint"
            )
            Surface(
                shape = CircleShape,
                color = pieBg,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable { onSelectType(1) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PieChart,
                        contentDescription = Localization.pieChartView(lang),
                        tint = pieTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun AnalyticsPeriodSelectorCard(
    filterScope: String,
    selectedPeriodKey: String,
    selectedYearKey: String,
    currentMonthKey: String,
    currentMonthLabel: String,
    currentYearKey: String,
    availableMonths: List<String>,
    availableYears: List<String>,
    periodExpensesCount: Int,
    periodIncomesCount: Int,
    lang: Localization.Language,
    getMonthLabel: (String) -> String,
    onFilterScopeChange: (String) -> Unit,
    onSelectedPeriodKeyChange: (String) -> Unit,
    onSelectedYearKeyChange: (String) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    var showPeriodDropdown by remember { mutableStateOf(false) }
    var showYearDropdown by remember { mutableStateOf(false) }

    val scopeKeys = remember { listOf("MONTH", "YEAR", "ALL") }
    val selectedScopeIdx = scopeKeys.indexOf(filterScope).coerceAtLeast(0)

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.testTag("analytics_month_selector_card")
    ) {
        FinsaySegmentedControl(
            options = listOf(
                Localization.tr(lang, "Month", "Μήνας"),
                Localization.tr(lang, "Year", "Χρονιά"),
                Localization.tr(lang, "Total", "Σύνολο")
            ),
            selectedIndex = selectedScopeIdx,
            onSelect = { idx -> onFilterScopeChange(scopeKeys[idx]) },
            activeContainerColor = colors.brand,
            activeContentColor = Color.White,
            itemTestTags = listOf(
                "analytics_filter_month",
                "analytics_filter_year",
                "analytics_filter_all"
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        when (filterScope) {
            "MONTH" -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier.size(38.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val effKey = if (selectedPeriodKey == "CURRENT_MONTH") currentMonthKey else selectedPeriodKey
                                try {
                                    val cal = Calendar.getInstance().apply {
                                        time = SimpleDateFormat("yyyy-MM", Locale.getDefault()).parse(effKey) ?: Date()
                                        add(Calendar.MONTH, -1)
                                    }
                                    val prevKey = SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(cal.time)
                                    onSelectedPeriodKeyChange(if (prevKey == currentMonthKey) "CURRENT_MONTH" else prevKey)
                                } catch (_: Exception) {
                                    onSelectedPeriodKeyChange("CURRENT_MONTH")
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = "Previous Month",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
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
                                .clickable { showPeriodDropdown = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = colors.brand,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (selectedPeriodKey == "CURRENT_MONTH" || selectedPeriodKey == currentMonthKey) currentMonthLabel else getMonthLabel(selectedPeriodKey),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = Localization.selectMonthYear(lang),
                                    tint = colors.brand,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showPeriodDropdown,
                            onDismissRequest = { showPeriodDropdown = false },
                            containerColor = colors.cardSurface
                        ) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = colors.brand, modifier = Modifier.size(16.dp))
                                },
                                text = {
                                    Text(
                                        text = "${Localization.currentMonth(lang)} ($currentMonthLabel)",
                                        fontWeight = if (selectedPeriodKey == "CURRENT_MONTH" || selectedPeriodKey == currentMonthKey) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onSelectedPeriodKeyChange("CURRENT_MONTH")
                                    showPeriodDropdown = false
                                }
                            )
                            availableMonths.filter { it != currentMonthKey }.forEach { monthKey ->
                                val label = getMonthLabel(monthKey)
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = colors.brand, modifier = Modifier.size(16.dp))
                                    },
                                    text = {
                                        Text(
                                            text = label,
                                            fontWeight = if (selectedPeriodKey == monthKey) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        onSelectedPeriodKeyChange(monthKey)
                                        showPeriodDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier.size(38.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val effKey = if (selectedPeriodKey == "CURRENT_MONTH") currentMonthKey else selectedPeriodKey
                                try {
                                    val cal = Calendar.getInstance().apply {
                                        time = SimpleDateFormat("yyyy-MM", Locale.getDefault()).parse(effKey) ?: Date()
                                        add(Calendar.MONTH, 1)
                                    }
                                    val nextKey = SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(cal.time)
                                    onSelectedPeriodKeyChange(if (nextKey == currentMonthKey) "CURRENT_MONTH" else nextKey)
                                } catch (_: Exception) {
                                    onSelectedPeriodKeyChange("CURRENT_MONTH")
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Next Month",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            "YEAR" -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier.size(38.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val curY = selectedYearKey.toIntOrNull() ?: currentYearKey.toInt()
                                onSelectedYearKeyChange((curY - 1).toString())
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = "Previous Year",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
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
                                .clickable { showYearDropdown = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DateRange,
                                    contentDescription = null,
                                    tint = colors.brand,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Localization.trFormat(lang, "Year %1\$s", "Έτος %1\$s", selectedYearKey),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                    ),
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = colors.brand,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showYearDropdown,
                            onDismissRequest = { showYearDropdown = false },
                            containerColor = colors.cardSurface
                        ) {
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
                                        onSelectedYearKeyChange(year)
                                        showYearDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier.size(38.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val curY = selectedYearKey.toIntOrNull() ?: currentYearKey.toInt()
                                onSelectedYearKeyChange((curY + 1).toString())
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Next Year",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            "ALL" -> {
                Surface(
                    shape = CircleShape,
                    color = colors.brandSoft,
                    border = BorderStroke(1.dp, colors.brand.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AllInclusive,
                            contentDescription = null,
                            tint = colors.brand,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Localization.trFormat(lang, "%1\$d expenses • %2\$d incomes", "%1\$d έξοδα • %2\$d έσοδα", periodExpensesCount, periodIncomesCount),
                            style = FinsayTextStyles.pillLabel.copy(
                                fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                            ),
                            color = colors.brand
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AnalyticsSummaryKpiCard(
    activePeriodDisplay: String,
    activeDrillDownPeriodKey: String,
    totalIncome: Double,
    totalSpend: Double,
    netBalance: Double,
    savingsRate: Double,
    periodIncomesCount: Int,
    periodExpensesCount: Int,
    dailyAverageExpense: Double,
    peakSpendingDayInfo: Triple<String, String, Double>?,
    lang: Localization.Language,
    onDrillDownToHome: (HomeDrillDownRequest) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current
    val netPositive = netBalance >= 0.0
    val netColor = if (netPositive) colors.income else colors.expense
    val netBg = if (netPositive) colors.incomeSoft else colors.expenseSoft

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp)
    ) {
        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsOverview,
            iconTint = colors.brand,
            iconContainerColor = colors.brandSoft,
            title = Localization.statisticalAnalysis(lang),
            subtitle = activePeriodDisplay
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Hero Net Balance Strip (spacious, legible in all 10 languages)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = netBg,
            border = BorderStroke(1.dp, netColor.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Localization.netBalanceTitle(lang),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    FinsayAmountText(
                        amount = netBalance,
                        currencySymbol = currencySymbol,
                        prefix = if (netPositive) "+" else "",
                        style = FinsayTextStyles.kpiAmount.copy(fontSize = 24.sp),
                        decimalStyle = FinsayTextStyles.rowAmount.copy(fontSize = 16.sp),
                        color = netColor
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FinsayBadgePill(
                    text = if (totalIncome > 0) Localization.savingsRateLabel(savingsRate.toInt(), lang) else Localization.balanceLabel(lang),
                    tone = if (netPositive) FinsayBadgeTone.INCOME else FinsayBadgeTone.EXPENSE
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2 spacious equal KPI tiles for Incomes & Expenses (clickable drill-downs)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        onDrillDownToHome(
                            HomeDrillDownRequest(
                                periodKey = activeDrillDownPeriodKey,
                                typeFilter = "INCOME"
                            )
                        )
                    },
                shape = RoundedCornerShape(16.dp),
                color = colors.elevatedSurface,
                border = BorderStroke(1.dp, colors.hairlineBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Localization.incomes(lang),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.income,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = colors.textTertiary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FinsayAmountText(
                        amount = totalIncome,
                        currencySymbol = currencySymbol,
                        prefix = "+",
                        style = FinsayTextStyles.rowAmount.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        color = colors.income
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = Localization.entriesCount(periodIncomesCount, lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        onDrillDownToHome(
                            HomeDrillDownRequest(
                                periodKey = activeDrillDownPeriodKey,
                                typeFilter = "EXPENSE"
                            )
                        )
                    },
                shape = RoundedCornerShape(16.dp),
                color = colors.elevatedSurface,
                border = BorderStroke(1.dp, colors.hairlineBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Localization.expenses(lang),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.expense,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = colors.textTertiary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FinsayAmountText(
                        amount = totalSpend,
                        currencySymbol = currencySymbol,
                        style = FinsayTextStyles.rowAmount.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        color = colors.expense
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = Localization.transactionsCount(periodExpensesCount, lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        FinsayInsetDivider()
        Spacer(modifier = Modifier.height(12.dp))

        // Secondary 3-column insight strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = colors.subtleSurface,
                border = BorderStroke(1.dp, colors.hairlineBorder)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = colors.brandSoft,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = colors.brand,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = Localization.dailyAverageTitle(lang),
                        style = MaterialTheme.typography.labelSmall,
                        lineHeight = 13.5.sp,
                        color = colors.textSecondary,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${String.format(Locale.US, "%.2f", dailyAverageExpense)} $currencySymbol",
                        style = FinsayTextStyles.compactAmount,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = colors.subtleSurface,
                border = BorderStroke(1.dp, colors.hairlineBorder)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = netBg,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = netColor,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = Localization.savingsRatioTitle(lang),
                        style = MaterialTheme.typography.labelSmall,
                        lineHeight = 13.5.sp,
                        color = colors.textSecondary,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (totalIncome > 0) String.format(Locale.US, "%s%.1f%%", if (savingsRate >= 0) "+" else "", savingsRate) else "0.0%",
                        style = FinsayTextStyles.compactAmount,
                        color = netColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .then(
                        if (peakSpendingDayInfo != null) {
                            Modifier.clickable {
                                onDrillDownToHome(
                                    HomeDrillDownRequest(
                                        periodKey = activeDrillDownPeriodKey,
                                        typeFilter = "EXPENSE",
                                        specialFilter = AnalyticsSpecialFilter(
                                            badgeLabel = "${Localization.peakDayTitle(lang)}: ${peakSpendingDayInfo.second}",
                                            exactDayKey = peakSpendingDayInfo.first
                                        )
                                    )
                                )
                            }
                        } else {
                            Modifier
                        }
                    ),
                shape = RoundedCornerShape(14.dp),
                color = colors.subtleSurface,
                border = BorderStroke(1.dp, colors.hairlineBorder)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = colors.warningSoft,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = colors.warning,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = Localization.peakDayTitle(lang),
                        style = MaterialTheme.typography.labelSmall,
                        lineHeight = 13.5.sp,
                        color = colors.textSecondary,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = peakSpendingDayInfo?.let { "${String.format(Locale.US, "%.0f", it.third)} $currencySymbol" } ?: "-",
                            style = FinsayTextStyles.compactAmount,
                            color = colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        val peakDateLabel = peakSpendingDayInfo?.second
                        if (!peakDateLabel.isNullOrBlank()) {
                            Text(
                                text = peakDateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.5.sp,
                                color = colors.textTertiary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .padding(bottom = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
