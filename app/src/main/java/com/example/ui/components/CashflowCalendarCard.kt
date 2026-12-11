package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.Expense
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.ui.theme.Amber700
import com.example.ui.theme.Emerald700
import com.example.util.CashflowCalendarHelper
import com.example.util.CurrencyFormatter
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import java.text.SimpleDateFormat
import java.util.Calendar

private val CoralOutflow = Color(0xFFEF4444)

@Composable
fun CashflowCalendarCard(
    year: Int,
    monthZeroIndexed: Int,
    expenses: List<Expense>,
    incomes: List<Income>,
    recurringExpenses: List<RecurringExpense>,
    lang: Localization.Language,
    modifier: Modifier = Modifier
) {
    val currencySymbol = LocalCurrencySymbol.current
    val calendarData = remember(year, monthZeroIndexed, expenses, incomes, recurringExpenses) {
        CashflowCalendarHelper.buildMonthCalendar(
            year = year,
            monthZeroIndexed = monthZeroIndexed,
            expenses = expenses,
            incomes = incomes,
            recurringExpenses = recurringExpenses
        )
    }

    val defaultSelectedDay = remember(calendarData) {
        calendarData.days.firstOrNull { it.isToday }?.dayOfMonth
            ?: calendarData.firstLowOrNegativeDay
            ?: calendarData.days.firstOrNull { it.items.isNotEmpty() }?.dayOfMonth
            ?: 1
    }
    var selectedDay by remember(year, monthZeroIndexed) { mutableIntStateOf(defaultSelectedDay) }
    val selectedCell = remember(calendarData, selectedDay) {
        calendarData.days.find { it.dayOfMonth == selectedDay } ?: calendarData.days.firstOrNull()
    }

    val weekdayLabels = remember(lang) {
        val locale = Localization.getDateLocale(lang)
        val fmt = SimpleDateFormat("EE", locale)
        val c = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.JUNE)
            set(Calendar.DAY_OF_MONTH, 1) // 2026-06-01 is Monday
        }
        List(7) { idx ->
            val label = fmt.format(c.time).take(2).replaceFirstChar { it.uppercase(locale) }
            c.add(Calendar.DAY_OF_MONTH, 1)
            label
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cashflow_calendar_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Emerald700.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = Emerald700,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Localization.tr(lang, "Cashflow Calendar", "Ημερολόγιο Ταμειακής Ροής"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = Localization.tr(
                            lang,
                            "Tap a day for movements & balance",
                            "Πατήστε ημέρα για κινήσεις & υπόλοιπο"
                        ),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Compact Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDotLabel(
                    color = Emerald700,
                    label = Localization.tr(lang, "Income", "Έσοδα")
                )
                LegendDotLabel(
                    color = CoralOutflow,
                    label = Localization.tr(lang, "Bills & Expenses", "Πάγια & Έξοδα")
                )
                LegendDotLabel(
                    color = Amber700,
                    label = Localization.tr(lang, "Low balance", "Χαμηλό υπόλοιπο")
                )
            }

            // First low / negative day alert banner
            val warnDay = calendarData.firstLowOrNegativeDay
            if (warnDay != null) {
                val warnCell = calendarData.days.find { it.dayOfMonth == warnDay }
                val warnBalance = CurrencyFormatter.format(warnCell?.projectedRunningBalance ?: 0.0, currencySymbol)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Amber700.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Amber700.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedDay = warnDay }
                        .testTag("cashflow_low_balance_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = Amber700,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Localization.trFormat(
                                lang,
                                "Balance dips on day %1\$d (%2\$s)",
                                "Το υπόλοιπο πέφτει στις %1\$d του μήνα (%2\$s)",
                                warnDay,
                                warnBalance
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Weekday Header Row (Mon..Sun)
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayLabels.forEach { dayName ->
                    Text(
                        text = dayName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Calendar Grid Rows
            val leadingEmpty = calendarData.firstDayOffsetMondayZero
            val totalSlots = leadingEmpty + calendarData.days.size
            val rowCount = (totalSlots + 6) / 7

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (rowIdx in 0 until rowCount) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (colIdx in 0 until 7) {
                            val slotIndex = rowIdx * 7 + colIdx
                            val dayIndex = slotIndex - leadingEmpty
                            val cell = calendarData.days.getOrNull(dayIndex)
                            if (cell == null) {
                                Spacer(modifier = Modifier.weight(1f).height(44.dp))
                            } else {
                                val isSelected = cell.dayOfMonth == selectedDay
                                val bgColor = when {
                                    isSelected -> Emerald700.copy(alpha = 0.16f)
                                    cell.isNegativeDay -> CoralOutflow.copy(alpha = 0.12f)
                                    cell.isLowBalanceDay -> Amber700.copy(alpha = 0.12f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                }
                                val borderColor = when {
                                    isSelected -> Emerald700
                                    cell.isNegativeDay -> CoralOutflow.copy(alpha = 0.65f)
                                    cell.isLowBalanceDay -> Amber700.copy(alpha = 0.65f)
                                    cell.isToday -> Emerald700.copy(alpha = 0.45f)
                                    else -> Color.Transparent
                                }

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = bgColor,
                                    border = if (borderColor != Color.Transparent) BorderStroke(1.2.dp, borderColor) else null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedDay = cell.dayOfMonth }
                                        .testTag("cashflow_day_${cell.dayOfMonth}")
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(2.dp)
                                    ) {
                                        Text(
                                            text = cell.dayOfMonth.toString(),
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected || cell.isToday) FontWeight.ExtraBold else FontWeight.Medium,
                                            color = when {
                                                isSelected -> Emerald700
                                                cell.isNegativeDay -> CoralOutflow
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (cell.hasIncome) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(Emerald700)
                                                )
                                            }
                                            if (cell.hasExpenseOrBill) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (cell.projectedRecurringTotal > 0.0 && cell.expenseTotal == 0.0) {
                                                                Amber700
                                                            } else {
                                                                CoralOutflow
                                                            }
                                                        )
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

            // Selected Day Details Panel
            if (selectedCell != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                val formattedRunning = CurrencyFormatter.format(selectedCell.projectedRunningBalance, currencySymbol)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.trFormat(
                            lang,
                            "Day %1\$d",
                            "Ημέρα %1\$d",
                            selectedCell.dayOfMonth
                        ),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = Localization.trFormat(
                            lang,
                            "Est. balance: %1\$s",
                            "Εκτ. υπόλοιπο: %1\$s",
                            formattedRunning
                        ),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedCell.projectedRunningBalance >= 0.0) Emerald700 else CoralOutflow,
                        modifier = Modifier.testTag("cashflow_selected_day_balance")
                    )
                }

                if (selectedCell.items.isEmpty()) {
                    Text(
                        text = Localization.tr(
                            lang,
                            "No movements or scheduled bills on this day",
                            "Δεν υπάρχουν κινήσεις ή πάγια αυτή την ημέρα"
                        ),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        selectedCell.items.take(6).forEach { item ->
                            val sign = if (item.isIncome) "+" else "-"
                            val amountStr = CurrencyFormatter.format(item.amount, currencySymbol)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    item.isIncome -> Emerald700
                                                    item.isProjectedRecurring -> Amber700
                                                    else -> CoralOutflow
                                                }
                                            )
                                    )
                                    Text(
                                        text = item.title.ifBlank { Localization.translateCategory(item.categoryLabel, lang) },
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (item.isProjectedRecurring) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Amber700.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = Localization.tr(lang, "Planned", "Πάγιο"),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Amber700,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$sign$amountStr",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.isIncome) Emerald700 else CoralOutflow
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDotLabel(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
