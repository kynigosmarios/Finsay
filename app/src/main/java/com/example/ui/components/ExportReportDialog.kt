package com.example.ui.components

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.isSettlement
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.finsayColors
import com.example.util.ExpenseReportExporter
import com.example.util.HouseholdSplitConfig
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportReportDialog(
    expenses: List<Expense>,
    incomes: List<Income> = emptyList(),
    members: List<FamilyMember> = emptyList(),
    householdName: String = "",
    appLanguage: String = "EL",
    splitConfig: HouseholdSplitConfig? = null,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val currencySymbol = LocalCurrencySymbol.current
    val context = LocalContext.current
    val colors = MaterialTheme.finsayColors

    // 0: Current Month, 1: Specific Single Day, 2: Custom Date Range, 3: All Time
    var selectedFilterIndex by remember { mutableIntStateOf(0) }

    val dateSdf = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    var selectedSingleDayTimestamp by remember {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        mutableLongStateOf(cal.timeInMillis)
    }

    var rangeStartTimestamp by remember {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, -7)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        mutableLongStateOf(cal.timeInMillis)
    }

    var rangeEndTimestamp by remember {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        mutableLongStateOf(cal.timeInMillis)
    }

    val targetExpenses = remember(expenses, selectedFilterIndex, selectedSingleDayTimestamp, rangeStartTimestamp, rangeEndTimestamp) {
        when (selectedFilterIndex) {
            0 -> {
                val cal = Calendar.getInstance()
                val curYear = cal.get(Calendar.YEAR)
                val curMonth = cal.get(Calendar.MONTH)
                expenses.filter {
                    val expCal = Calendar.getInstance().apply { timeInMillis = it.timestamp }
                    expCal.get(Calendar.YEAR) == curYear && expCal.get(Calendar.MONTH) == curMonth
                }
            }
            1 -> {
                val dayStart = selectedSingleDayTimestamp
                val dayEnd = selectedSingleDayTimestamp + 24 * 60 * 60 * 1000L
                expenses.filter { it.timestamp in dayStart until dayEnd }
            }
            2 -> {
                expenses.filter { it.timestamp in rangeStartTimestamp..rangeEndTimestamp }
            }
            else -> expenses
        }
    }

    val targetIncomes = remember(incomes, selectedFilterIndex, selectedSingleDayTimestamp, rangeStartTimestamp, rangeEndTimestamp) {
        when (selectedFilterIndex) {
            0 -> {
                val cal = Calendar.getInstance()
                val curYear = cal.get(Calendar.YEAR)
                val curMonth = cal.get(Calendar.MONTH)
                incomes.filter {
                    val incCal = Calendar.getInstance().apply { timeInMillis = it.timestamp }
                    incCal.get(Calendar.YEAR) == curYear && incCal.get(Calendar.MONTH) == curMonth
                }
            }
            1 -> {
                val dayStart = selectedSingleDayTimestamp
                val dayEnd = selectedSingleDayTimestamp + 24 * 60 * 60 * 1000L
                incomes.filter { it.timestamp in dayStart until dayEnd }
            }
            2 -> {
                incomes.filter { it.timestamp in rangeStartTimestamp..rangeEndTimestamp }
            }
            else -> incomes
        }
    }

    val periodTitle = when (selectedFilterIndex) {
        0 -> Localization.tr(lang, "Current Month", "Τρέχων Μήνας")
        1 -> Localization.trFormat(lang, "Day: %1\$s", "Ημέρα: %1\$s", dateSdf.format(selectedSingleDayTimestamp))
        2 -> "${dateSdf.format(rangeStartTimestamp)} - ${dateSdf.format(rangeEndTimestamp)}"
        else -> Localization.tr(lang, "All Transactions", "Όλες οι Συναλλαγές")
    }

    val totalAmount = targetExpenses.filterNot { it.isSettlement }.sumOf { it.amount }
    val totalIncomeAmount = targetIncomes.sumOf { it.amount }
    val netBalance = totalIncomeAmount - totalAmount

    fun showSingleDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = selectedSingleDayTimestamp }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val newCal = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                selectedSingleDayTimestamp = newCal.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun showRangeStartDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = rangeStartTimestamp }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val newCal = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                rangeStartTimestamp = newCal.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun showRangeEndDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = rangeEndTimestamp }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val newCal = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 23, 59, 59)
                    set(Calendar.MILLISECOND, 999)
                }
                rangeEndTimestamp = newCal.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    FinsayBottomSheet(
        onDismissRequest = onDismiss,
        title = Localization.tr(lang, "Export Report", "Εξαγωγή Αναφοράς"),
        subtitle = periodTitle,
        closeContentDescription = Localization.close(lang)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag("export_report_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Period Selection: Clean 2x2 Pill Grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill(
                        title = Localization.tr(lang, "This Month", "Τρέχων Μήνας"),
                        isSelected = selectedFilterIndex == 0,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedFilterIndex = 0 }
                    )
                    FilterPill(
                        title = Localization.tr(lang, "Single Day", "Συγκεκριμένη Ημέρα"),
                        isSelected = selectedFilterIndex == 1,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedFilterIndex = 1 }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill(
                        title = Localization.tr(lang, "Date Range", "Χρονικό Διάστημα"),
                        isSelected = selectedFilterIndex == 2,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedFilterIndex = 2 }
                    )
                    FilterPill(
                        title = Localization.tr(lang, "All Time", "Όλα τα Έξοδα"),
                        isSelected = selectedFilterIndex == 3,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedFilterIndex = 3 }
                    )
                }
            }

            // Sub-selectors for Single Day or Date Range
            AnimatedVisibility(
                visible = selectedFilterIndex == 1,
                enter = FinsayMotion.ExpandEnter,
                exit = FinsayMotion.ShrinkExit
            ) {
                Column {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showSingleDatePicker() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = colors.brand,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Localization.tr(lang, "Select day:", "Επιλογή ημέρας:"),
                                    fontSize = 12.5.sp,
                                    color = colors.textSecondary
                                )
                            }
                            Text(
                                text = dateSdf.format(selectedSingleDayTimestamp),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.brand
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = selectedFilterIndex == 2,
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
                            shape = RoundedCornerShape(14.dp),
                            color = colors.elevatedSurface,
                            border = BorderStroke(1.dp, colors.hairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showRangeStartDatePicker() }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    text = Localization.tr(lang, "From", "Από"),
                                    fontSize = 11.sp,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = dateSdf.format(rangeStartTimestamp),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.brand
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.elevatedSurface,
                            border = BorderStroke(1.dp, colors.hairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showRangeEndDatePicker() }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    text = Localization.tr(lang, "To", "Έως"),
                                    fontSize = 11.sp,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = dateSdf.format(rangeEndTimestamp),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.brand
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Stats Preview Card
            FinsayCard(
                shape = RoundedCornerShape(18.dp),
                containerColor = colors.subtleSurface,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.tr(lang, "Period:", "Περίοδος:"),
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                    Text(
                        text = periodTitle,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.trFormat(lang, "Expenses (%1\$d):", "Έξοδα (%1\$d):", targetExpenses.size),
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                    FinsayAmountText(
                        amount = totalAmount,
                        currencySymbol = currencySymbol,
                        style = FinsayTextStyles.rowAmount.copy(fontSize = 13.5.sp),
                        color = colors.expense
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.trFormat(lang, "Incomes (%1\$d):", "Έσοδα (%1\$d):", targetIncomes.size),
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                    FinsayAmountText(
                        amount = totalIncomeAmount,
                        currencySymbol = currencySymbol,
                        prefix = "+",
                        style = FinsayTextStyles.rowAmount.copy(fontSize = 13.5.sp),
                        color = colors.income
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                FinsayInsetDivider()
                Spacer(modifier = Modifier.height(10.dp))

                val netColor = if (netBalance >= 0.0) colors.income else colors.expense
                val netPrefix = if (netBalance > 0.0) "+" else ""
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.tr(lang, "Net Balance:", "Καθαρό Υπόλοιπο:"),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    FinsayAmountText(
                        amount = netBalance,
                        currencySymbol = currencySymbol,
                        prefix = netPrefix,
                        style = FinsayTextStyles.kpiAmount.copy(fontSize = 16.sp),
                        color = netColor
                    )
                }

                if (members.size > 1 && targetExpenses.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = Localization.tr(lang, "Includes member Settle-Up breakdown & transfers", "Περιλαμβάνει εκκαθάριση μελών & προτεινόμενες μεταφορές"),
                        fontSize = 11.sp,
                        color = colors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            val exportStartMs = when (selectedFilterIndex) {
                1 -> selectedSingleDayTimestamp
                2 -> rangeStartTimestamp
                else -> null
            }
            val exportEndMs = when (selectedFilterIndex) {
                1 -> selectedSingleDayTimestamp
                2 -> rangeEndTimestamp
                else -> null
            }

            // Action Button 1: Full Excel Export
            Button(
                onClick = {
                    ExpenseReportExporter.exportExcel(
                        context = context,
                        expenses = targetExpenses,
                        periodTitle = periodTitle,
                        startDateMillis = exportStartMs,
                        endDateMillis = exportEndMs,
                        incomes = targetIncomes,
                        members = members,
                        currencySymbol = currencySymbol,
                        householdName = Localization.translateHouseholdName(householdName, lang),
                        lang = lang,
                        splitConfig = splitConfig
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.brand, contentColor = Color.White),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("export_excel_action_button")
            ) {
                Icon(Icons.Rounded.TableChart, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Localization.tr(lang, "Export to Excel (.xls)", "Εξαγωγή σε Excel (.xls)"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action Button 2: Full PDF Export
            Button(
                onClick = {
                    ExpenseReportExporter.exportPdf(
                        context = context,
                        expenses = targetExpenses,
                        periodTitle = periodTitle,
                        startDateMillis = exportStartMs,
                        endDateMillis = exportEndMs,
                        incomes = targetIncomes,
                        members = members,
                        currencySymbol = currencySymbol,
                        householdName = Localization.translateHouseholdName(householdName, lang),
                        lang = lang,
                        splitConfig = splitConfig
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.expense, contentColor = Color.White),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("export_pdf_action_button")
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Localization.tr(lang, "Export to PDF (.pdf)", "Εξαγωγή σε PDF (.pdf)"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action Button 3: Full CSV Export
            OutlinedButton(
                onClick = {
                    ExpenseReportExporter.exportCsv(
                        context = context,
                        expenses = targetExpenses,
                        periodTitle = periodTitle,
                        startDateMillis = exportStartMs,
                        endDateMillis = exportEndMs,
                        incomes = targetIncomes,
                        members = members,
                        currencySymbol = currencySymbol,
                        householdName = Localization.translateHouseholdName(householdName, lang),
                        lang = lang,
                        splitConfig = splitConfig
                    )
                    onDismiss()
                },
                shape = CircleShape,
                border = BorderStroke(1.dp, colors.brand.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("export_csv_action_button")
            ) {
                Icon(Icons.Rounded.TableChart, contentDescription = null, tint = colors.brand, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Localization.tr(lang, "Export to CSV (.csv)", "Εξαγωγή σε CSV (.csv)"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = colors.brand
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun FilterPill(
    title: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) colors.brand else colors.elevatedSurface,
        animationSpec = tween(180),
        label = "export_pill_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) colors.brand else colors.hairlineBorder,
        animationSpec = tween(180),
        label = "export_pill_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) Color.White else colors.textPrimary,
        animationSpec = tween(180),
        label = "export_pill_text"
    )

    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .defaultMinSize(minHeight = 42.dp)
            .clip(CircleShape)
            .clickable { onClick() }
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
