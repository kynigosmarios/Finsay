package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.FinsayCustomIcons
import com.example.ui.theme.Emerald700
import com.example.ui.theme.finsayColors
import com.example.util.AnalyticsSpecialFilter
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import com.example.util.SafeToSpendBaseSource
import com.example.util.SafeToSpendResult
import com.example.util.SavingsImpactHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val EMPTY_WEEK_PACE_DAYS: List<SavingsImpactHelper.WeekDayPace> = List(7) { idx ->
    SavingsImpactHelper.WeekDayPace(
        isoDayOfWeek = idx + 1,
        dayOfMonth = idx + 1,
        status = SavingsImpactHelper.DayPaceStatus.FUTURE,
        elasticSpent = 0.0
    )
}

@Composable
internal fun ExpensesHeroDashboardCard(
    selectedTypeFilter: String,
    netBalance: Double,
    isWithinBudget: Boolean,
    totalIncomesAmount: Double,
    totalExpensesAmount: Double,
    heroExpensesCount: Int,
    heroIncomesCount: Int,
    totalBudget: Double,
    budgetPercent: Int,
    animatedBudgetProgress: Float,
    safeToSpend: SafeToSpendResult,
    paceStreakDays: Int,
    weekPaceDays: List<SavingsImpactHelper.WeekDayPace>,
    lang: Localization.Language,
    onTypeFilterChange: (String) -> Unit,
    onOpenPulse: () -> Unit
) {
    val currencySymbol = LocalCurrencySymbol.current
    val finsayColors = MaterialTheme.finsayColors
    var showSafeToSpendInfoDialog by remember { mutableStateOf(false) }

    val infoBtnDesc = Localization.tr(
        lang,
        "How suggested daily limit is calculated",
        "Πώς υπολογίζεται το προτεινόμενο ημερήσιο όριο"
    )
    val weekdayInitials = remember(lang) {
        val locale = Localization.getDateLocale(lang)
        val fmt = SimpleDateFormat("EEEEE", locale)
        val cal = Calendar.getInstance().apply {
            clear()
            set(2024, Calendar.JANUARY, 1) // Monday
        }
        List(7) {
            val letter = fmt.format(cal.time).uppercase(locale).take(1)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            letter
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("hero_balance_card"),
        shape = RoundedCornerShape(26.dp),
        color = finsayColors.heroGradientLowerMid,
        border = BorderStroke(
            1.2.dp,
            Brush.linearGradient(
                listOf(
                    finsayColors.heroBorderAccent.copy(alpha = 0.5f),
                    finsayColors.brand.copy(alpha = 0.3f),
                    finsayColors.heroBorderAccent.copy(alpha = 0.2f)
                )
            )
        ),
        tonalElevation = 8.dp,
        shadowElevation = 4.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            finsayColors.heroGradientTop,
                            finsayColors.heroGradientUpperMid,
                            finsayColors.heroGradientLowerMid,
                            finsayColors.heroGradientBottom
                        )
                    )
                )
        ) {
            Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = Localization.tr(lang, "NET BALANCE", "ΚΑΘΑΡΟ ΥΠΟΛΟΙΠΟ"),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = finsayColors.heroMutedOnSurface,
                        letterSpacing = 0.8.sp
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "${String.format(Locale.US, "%s%.2f", if (netBalance >= 0) "+" else "", netBalance)} $currencySymbol",
                        fontSize = 35.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )

                    if (totalBudget > 0.0) {
                        Spacer(modifier = Modifier.height(8.dp))

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = finsayColors.heroCardAccent.copy(alpha = 0.75f),
                            border = BorderStroke(1.dp, finsayColors.heroBorderAccent.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                    contentDescription = null,
                                    tint = if (isWithinBudget) finsayColors.heroMutedOnSurface else Color(0xFFFCA5A5),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isWithinBudget) {
                                        Localization.tr(lang, "Within budget", "Εντός προϋπολογισμού")
                                    } else {
                                        Localization.tr(lang, "Over budget", "Εκτός προϋπολογισμού")
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isWithinBudget) finsayColors.heroMutedOnSurface else Color(0xFFFCA5A5)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onTypeFilterChange("INCOME") },
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF065F46).copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF059669),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Column {
                                    Text(
                                        text = Localization.income(lang),
                                        fontSize = 12.sp,
                                        color = Color(0xFFA7F3D0)
                                    )
                                    Text(
                                        text = "${String.format(Locale.US, "%.2f", totalIncomesAmount)} $currencySymbol",
                                        fontSize = 17.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onTypeFilterChange("EXPENSE") },
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF451A1A).copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF7F1D1D),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDownward,
                                            contentDescription = null,
                                            tint = Color(0xFFFCA5A5),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Column {
                                    Text(
                                        text = Localization.expenses(lang),
                                        fontSize = 12.sp,
                                        color = Color(0xFFFCA5A5)
                                    )
                                    Text(
                                        text = "${String.format(Locale.US, "%.2f", totalExpensesAmount)} $currencySymbol",
                                        fontSize = 17.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val expenseTabBg by androidx.compose.animation.animateColorAsState(
                        targetValue = if (selectedTypeFilter == "EXPENSE") finsayColors.heroTabActive else Color.Transparent,
                        animationSpec = androidx.compose.animation.core.tween(180),
                        label = "expense_tab_bg"
                    )
                    val incomeTabBg by androidx.compose.animation.animateColorAsState(
                        targetValue = if (selectedTypeFilter == "INCOME") finsayColors.heroTabActive else Color.Transparent,
                        animationSpec = androidx.compose.animation.core.tween(180),
                        label = "income_tab_bg"
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = finsayColors.heroTabTrack,
                        border = BorderStroke(1.dp, finsayColors.heroCardAccent.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onTypeFilterChange("EXPENSE") },
                                shape = RoundedCornerShape(12.dp),
                                color = expenseTabBg
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${Localization.expenses(lang)} ($heroExpensesCount)",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selectedTypeFilter == "EXPENSE") Color.White else finsayColors.heroMutedOnSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onTypeFilterChange("INCOME") },
                                shape = RoundedCornerShape(12.dp),
                                color = incomeTabBg
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${Localization.income(lang)} ($heroIncomesCount)",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selectedTypeFilter == "INCOME") Color.White else finsayColors.heroMutedOnSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${String.format(Locale.US, "%.2f", totalExpensesAmount)} $currencySymbol / ${String.format(Locale.US, "%.2f", totalBudget)} $currencySymbol",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = finsayColors.heroCardAccent.copy(alpha = 0.8f)
                        ) {
                            val remaining = totalBudget - totalExpensesAmount
                            Text(
                                text = if (totalBudget > 0.0) {
                                    "$budgetPercent% (${String.format(Locale.US, "%s%.2f", if (remaining >= 0) "+" else "", remaining)} $currencySymbol)"
                                } else {
                                    "0%"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (totalExpensesAmount <= totalBudget) finsayColors.heroMutedOnSurface else Color(0xFFFCA5A5),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LinearProgressIndicator(
                        progress = { animatedBudgetProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = finsayColors.heroProgressFill,
                        trackColor = finsayColors.heroCardAccent.copy(alpha = 0.7f),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Suggested daily limit + X-days badge + 7 weekday letters flush inside the unified hero card,
                    // harmonized in scale and rhythm with the budget row & progress bar directly above.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("safe_to_spend_strip")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showSafeToSpendInfoDialog = true },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Text(
                                    text = Localization.tr(
                                        lang,
                                        "Suggested daily limit:",
                                        "Προτεινόμενο ημερήσιο όριο:"
                                    ),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = finsayColors.heroMutedOnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                val stripDisplayValue = if (safeToSpend.hasBaseData) {
                                    "${String.format(Locale.US, "%.2f", safeToSpend.suggestedDailyLimitToday)} $currencySymbol"
                                } else {
                                    "—"
                                }
                                Text(
                                    text = stripDisplayValue,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (safeToSpend.hasBaseData) Color.White else finsayColors.heroMutedOnSurface.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                            }

                            // "X days" badge harmonized with the budget percentage badge directly above
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = finsayColors.heroCardAccent.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showSafeToSpendInfoDialog = true }
                                    .semantics { contentDescription = infoBtnDesc }
                                    .testTag("home_pace_streak_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = finsayColors.heroMutedOnSurface,
                                        modifier = Modifier.size(11.5.dp)
                                    )
                                    Text(
                                        text = SavingsImpactHelper.formatStreakDays(paceStreakDays, lang),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = finsayColors.heroMutedOnSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 7 weekday letters only: filled for successful days, transparent outlined for others
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenPulse)
                                .testTag("home_pace_strip_pulse_target"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val daysToRender = if (weekPaceDays.size == 7) {
                                weekPaceDays
                            } else {
                                EMPTY_WEEK_PACE_DAYS
                            }
                            daysToRender.forEachIndexed { idx, day ->
                                val letter = weekdayInitials.getOrElse(idx) { "" }
                                val isSuccess = day.status == SavingsImpactHelper.DayPaceStatus.ON_PACE ||
                                    day.status == SavingsImpactHelper.DayPaceStatus.ZERO_SPEND
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isSuccess) finsayColors.heroTabActive else Color.Transparent,
                                    border = if (isSuccess) {
                                        null
                                    } else {
                                        BorderStroke(
                                            0.85.dp,
                                            Color.White.copy(
                                                alpha = if (day.status == SavingsImpactHelper.DayPaceStatus.OVER_PACE) 0.38f else 0.20f
                                            )
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(18.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = letter,
                                            fontSize = 10.5.sp,
                                            lineHeight = 11.sp,
                                            fontWeight = if (isSuccess) FontWeight.ExtraBold else FontWeight.Medium,
                                            color = if (isSuccess) {
                                                Color.White
                                            } else {
                                                Color.White.copy(
                                                    alpha = if (day.status == SavingsImpactHelper.DayPaceStatus.OVER_PACE) 0.62f else 0.42f
                                                )
                                            },
                                            style = TextStyle(
                                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                                lineHeightStyle = LineHeightStyle(
                                                    alignment = LineHeightStyle.Alignment.Center,
                                                    trim = LineHeightStyle.Trim.Both
                                                )
                                            ),
                                            maxLines = 1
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

    if (showSafeToSpendInfoDialog) {
        SafeToSpendBreakdownDialog(
            safeToSpend = safeToSpend,
            paceStreakDays = paceStreakDays,
            currencySymbol = currencySymbol,
            lang = lang,
            onDismiss = { showSafeToSpendInfoDialog = false }
        )
    }
}

@Composable
private fun SafeToSpendBreakdownDialog(
    safeToSpend: SafeToSpendResult,
    paceStreakDays: Int,
    currencySymbol: String,
    lang: Localization.Language,
    onDismiss: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val positiveColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    val warningColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val negativeColor = if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)
    val neutralText = MaterialTheme.colorScheme.onSurface
    val mutedText = MaterialTheme.colorScheme.onSurfaceVariant

    val locale = Localization.getDateLocale(lang)
    val cycleRangeText = remember(safeToSpend.cycleStartMillis, safeToSpend.cycleEndMillis, locale) {
        val df = SimpleDateFormat("d MMM", locale)
        "${df.format(Date(safeToSpend.cycleStartMillis))} – ${df.format(Date(safeToSpend.cycleEndMillis))}"
    }

    val statusColor = if (!safeToSpend.hasBaseData) mutedText else neutralText

    fun fmt(amount: Double): String = "${String.format(Locale.US, "%.2f", amount)} $currencySymbol"

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.tr(lang, "Suggested daily limit", "Προτεινόμενο ημερήσιο όριο"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = statusColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = if (safeToSpend.hasBaseData) fmt(safeToSpend.suggestedDailyLimitToday) else "—",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                val cycleLabel = if (safeToSpend.isAutoPaydayCycle) {
                    Localization.trFormat(
                        lang,
                        "Auto payday cycle: %1\$s",
                        "Αυτόματος κύκλος μισθοδοσίας: %1\$s",
                        cycleRangeText
                    )
                } else {
                    Localization.trFormat(
                        lang,
                        "Active period: %1\$s",
                        "Ενεργή περίοδος: %1\$s",
                        cycleRangeText
                    )
                }
                Text(
                    text = cycleLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = positiveColor
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = Localization.tr(
                            lang,
                            "Calculated automatically from your income and expense history — no manual setup needed. It detects your typical payday cycle, sets aside upcoming fixed bills, regular recurring expenses and savings goals, and subtracts today's spending live.",
                            "Υπολογίζεται αυτόματα από το ιστορικό εσόδων και εξόδων σου, χωρίς καμία ρύθμιση. Αναγνωρίζει πότε πληρώνεσαι συνήθως, κρατάει στην άκρη επερχόμενα πάγια, τακτικούς λογαριασμούς και στόχους, και αφαιρεί άμεσα όσα ξοδεύεις μέσα στη μέρα."
                        ),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = mutedText,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (!safeToSpend.hasBaseData) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = positiveColor.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, positiveColor.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = Localization.tr(
                                    lang,
                                    "Add your income or set a monthly category budget to activate your suggested daily limit.",
                                    "Καταχώρησε το εισόδημά σου ή έναν μηνιαίο προϋπολογισμό για να ενεργοποιηθεί το προτεινόμενο ημερήσιο όριο."
                                ),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 17.sp,
                                color = neutralText
                            )
                            Text(
                                text = Localization.tr(
                                    lang,
                                    "Once you start logging entries, the app uses your current period right away and refines predictions automatically over the first 1–2 months.",
                                    "Μόλις ξεκινήσεις τις καταχωρήσεις, ο υπολογισμός ενεργοποιείται άμεσα για την τρέχουσα περίοδο και βελτιώνεται αυτόματα μέσα στους πρώτους 1–2 μήνες."
                                ),
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = mutedText
                            )
                        }
                    }
                } else {
                    if (safeToSpend.isInitialEstimate) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = warningColor.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, warningColor.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = Localization.tr(
                                    lang,
                                    "Initial estimate: During the first month, this is based on your current entries. After 1–2 months of use, accuracy improves automatically as the app learns your payday and regular bills.",
                                    "Αρχική εκτίμηση: Τον πρώτο μήνα ο υπολογισμός βασίζεται στις τρέχουσες καταχωρήσεις σου. Μετά από 1–2 μήνες χρήσης, η ακρίβεια βελτιώνεται αυτόματα καθώς η εφαρμογή μαθαίνει τη μισθοδοσία και τους τακτικούς σου λογαριασμούς."
                                ),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = neutralText,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when (safeToSpend.baseSource) {
                        SafeToSpendBaseSource.CYCLE_INCOME -> {
                            SafeToSpendBreakdownRow(
                                label = Localization.tr(lang, "Period income", "Έσοδα περιόδου"),
                                value = fmt(safeToSpend.actualCycleIncome),
                                valueColor = positiveColor,
                                labelColor = neutralText
                            )
                        }
                        SafeToSpendBaseSource.CYCLE_PLUS_EXPECTED -> {
                            if (safeToSpend.actualCycleIncome > 0.0) {
                                SafeToSpendBreakdownRow(
                                    label = Localization.tr(lang, "Period income", "Έσοδα περιόδου"),
                                    value = fmt(safeToSpend.actualCycleIncome),
                                    valueColor = positiveColor,
                                    labelColor = neutralText
                                )
                            }
                            SafeToSpendBreakdownRow(
                                label = Localization.tr(
                                    lang,
                                    "Expected income (from history)",
                                    "Αναμενόμενα έσοδα (από ιστορικό)"
                                ),
                                value = "+ ${fmt(safeToSpend.expectedUpcomingIncome)}",
                                valueColor = positiveColor,
                                labelColor = neutralText
                            )
                        }
                        SafeToSpendBaseSource.PREVIOUS_CYCLE_SURPLUS -> {
                            SafeToSpendBreakdownRow(
                                label = Localization.tr(
                                    lang,
                                    "Previous period surplus",
                                    "Υπόλοιπο προηγούμενης περιόδου"
                                ),
                                value = fmt(safeToSpend.previousCycleSurplusUsed),
                                valueColor = positiveColor,
                                labelColor = neutralText
                            )
                        }
                        SafeToSpendBaseSource.MONTHLY_BUDGET -> {
                            SafeToSpendBreakdownRow(
                                label = Localization.tr(lang, "Monthly budget", "Μηνιαίος προϋπολογισμός"),
                                value = fmt(safeToSpend.totalCycleBase),
                                valueColor = positiveColor,
                                labelColor = neutralText
                            )
                        }
                        SafeToSpendBaseSource.NONE -> {
                            SafeToSpendBreakdownRow(
                                label = Localization.tr(lang, "Period income", "Έσοδα περιόδου"),
                                value = fmt(0.0),
                                valueColor = mutedText,
                                labelColor = neutralText
                            )
                        }
                    }

                    val priorAndFixedSpent = safeToSpend.spentBeforeTodayInCycle + safeToSpend.fixedOrGoalSpentToday
                    val spentPriorLabel = if (safeToSpend.fixedOrGoalSpentToday > 0.0) {
                        Localization.tr(
                            lang,
                            "Spent before today (+ fixed bills today)",
                            "Έξοδα έως χθες (+ πάγια σήμερα)"
                        )
                    } else {
                        Localization.tr(lang, "Spent before today", "Έξοδα έως χθες")
                    }
                    SafeToSpendBreakdownRow(
                        label = spentPriorLabel,
                        value = "− ${fmt(priorAndFixedSpent)}",
                        valueColor = if (priorAndFixedSpent > 0.0) negativeColor else mutedText,
                        labelColor = mutedText
                    )

                    SafeToSpendBreakdownRow(
                        label = Localization.tr(lang, "Upcoming fixed bills", "Επερχόμενα πάγια"),
                        value = "− ${fmt(safeToSpend.officialUpcomingRecurring)}",
                        valueColor = if (safeToSpend.officialUpcomingRecurring > 0.0) negativeColor else mutedText,
                        labelColor = mutedText
                    )

                    if (safeToSpend.detectedUpcomingBills > 0.0) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SafeToSpendBreakdownRow(
                                label = Localization.tr(
                                    lang,
                                    "Estimated regular bills",
                                    "Εκτιμώμενοι τακτικοί λογαριασμοί"
                                ),
                                value = "− ${fmt(safeToSpend.detectedUpcomingBills)}",
                                valueColor = negativeColor,
                                labelColor = mutedText
                            )
                            if (safeToSpend.detectedUpcomingBillNames.isNotEmpty()) {
                                Text(
                                    text = safeToSpend.detectedUpcomingBillNames.joinToString(", "),
                                    fontSize = 11.sp,
                                    color = mutedText.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    SafeToSpendBreakdownRow(
                        label = Localization.tr(lang, "Savings goals reserve", "Στόχοι αποταμίευσης"),
                        value = "− ${fmt(safeToSpend.remainingSavingsReserve)}",
                        valueColor = if (safeToSpend.remainingSavingsReserve > 0.0) positiveColor else mutedText,
                        labelColor = mutedText
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    val remainingPrefix = if (safeToSpend.remainingPoolStartOfDay < -0.005) "− " else ""
                    SafeToSpendBreakdownRow(
                        label = Localization.tr(
                            lang,
                            "Remaining pool (start of day)",
                            "Υπόλοιπο περιόδου (αρχή ημέρας)"
                        ),
                        value = "$remainingPrefix${fmt(kotlin.math.abs(safeToSpend.remainingPoolStartOfDay))}",
                        valueColor = if (safeToSpend.isCycleOverspent) negativeColor else neutralText,
                        labelColor = neutralText,
                        isBold = true
                    )
                    SafeToSpendBreakdownRow(
                        label = Localization.tr(lang, "Remaining days (incl. today)", "Υπόλοιπες ημέρες (μαζί με σήμερα)"),
                        value = "÷ ${safeToSpend.remainingDaysIncludingToday}",
                        valueColor = neutralText,
                        labelColor = mutedText
                    )
                    SafeToSpendBreakdownRow(
                        label = Localization.tr(lang, "Start-of-day daily limit", "Όριο στην αρχή της ημέρας"),
                        value = fmt(safeToSpend.dailyLimitStartOfDay),
                        valueColor = neutralText,
                        labelColor = mutedText
                    )

                    if (safeToSpend.variableSpentToday > 0.0) {
                        SafeToSpendBreakdownRow(
                            label = Localization.tr(lang, "Spent today", "Ξοδέψατε σήμερα"),
                            value = "− ${fmt(safeToSpend.variableSpentToday)}",
                            valueColor = negativeColor,
                            labelColor = mutedText
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    SafeToSpendBreakdownRow(
                        label = Localization.tr(lang, "Suggested daily limit", "Προτεινόμενο ημερήσιο όριο"),
                        value = fmt(safeToSpend.suggestedDailyLimitToday),
                        valueColor = statusColor,
                        labelColor = neutralText,
                        isBold = true
                    )
                }

                    val footnote = when {
                        safeToSpend.isCycleOverspent -> Localization.tr(
                            lang,
                            "Expenses and upcoming commitments exceed the available funds for this period.",
                            "Οι δαπάνες και οι επερχόμενες υποχρεώσεις υπερβαίνουν τα διαθέσιμα αυτής της περιόδου."
                        )
                        safeToSpend.isTodayLimitExceeded -> Localization.tr(
                            lang,
                            "You have exceeded today's limit, while remaining within your period funds. Tomorrow morning the daily limit will smoothly readjust across the remaining days.",
                            "Ξεπέρασες το σημερινό όριο, αλλά παραμένεις εντός των διαθεσίμων της περιόδου. Αύριο το πρωί το όριο θα αναπροσαρμοστεί ομαλά στις υπόλοιπες ημέρες."
                        )
                        else -> Localization.tr(
                            lang,
                            "Split settlements are excluded automatically. Paying a fixed bill or adding to a savings goal today won't wipe out your daily spending limit.",
                            "Οι συμψηφισμοί εξόδων εξαιρούνται αυτόματα. Πάγια ή καταθέσεις σε στόχους που γίνονται σήμερα δεν μηδενίζουν το ημερήσιο όριό σου."
                        )
                    }
                    Text(
                        text = footnote,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = mutedText
                    )
                }

                Text(
                    text = Localization.trFormat(
                        lang,
                        "Daily pace (%1\$s): Each day you stay within your daily limit fills its weekday letter. Fixed bills, settlements, and savings goal deposits never break your pace.",
                        "Ημερήσιος ρυθμός (%1\$s): Κάθε μέρα που μένεις εντός ημερήσιου ορίου γεμίζει το γράμμα της. Πάγια, εξοφλήσεις και καταθέσεις σε στόχους δεν χαλάνε τον ρυθμό σου.",
                        SavingsImpactHelper.formatStreakDays(paceStreakDays, lang)
                    ),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = mutedText
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("safe_to_spend_dialog_close")
            ) {
                Text(
                    text = Localization.tr(lang, "Got it", "Κατάλαβα"),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Composable
private fun SafeToSpendBreakdownRow(
    label: String,
    value: String,
    valueColor: Color,
    labelColor: Color,
    isBold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = if (isBold) 13.5.sp else 13.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = labelColor,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = value,
            fontSize = if (isBold) 14.sp else 13.sp,
            fontWeight = if (isBold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}

@Composable
internal fun HomeQuickActionCirclesRow(
    lang: Localization.Language,
    onAddExpense: () -> Unit,
    onAddIncome: () -> Unit,
    onScanReceipt: () -> Unit,
    onVoiceEntry: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .testTag("home_quick_actions_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        HomeQuickActionCircleItem(
            label = Localization.tr(lang, "Expense", "Έξοδο"),
            icon = FinsayCustomIcons.QuickExpense,
            accentColor = if (isDark) Color(0xFFF87171) else Color(0xFFDC2626),
            isDark = isDark,
            testTag = "home_quick_expense_btn",
            onClick = onAddExpense,
            modifier = Modifier.weight(1f)
        )
        HomeQuickActionCircleItem(
            label = Localization.tr(lang, "Income", "Έσοδο"),
            icon = FinsayCustomIcons.QuickIncome,
            accentColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669),
            isDark = isDark,
            testTag = "home_quick_income_btn",
            onClick = onAddIncome,
            modifier = Modifier.weight(1f)
        )
        HomeQuickActionCircleItem(
            label = Localization.tr(lang, "Receipt", "Απόδειξη"),
            icon = FinsayCustomIcons.QuickReceipt,
            accentColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
            isDark = isDark,
            testTag = "home_quick_receipt_btn",
            onClick = onScanReceipt,
            modifier = Modifier.weight(1f)
        )
        HomeQuickActionCircleItem(
            label = Localization.tr(lang, "Voice", "Φωνή"),
            icon = FinsayCustomIcons.QuickVoice,
            accentColor = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
            isDark = isDark,
            testTag = "home_quick_voice_btn",
            onClick = onVoiceEntry,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun HomeQuickActionCircleItem(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    isDark: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.2.dp,
                color = accentColor.copy(alpha = if (isDark) 0.38f else 0.30f)
            ),
            shadowElevation = 2.dp,
            modifier = Modifier
                .size(64.dp)
                .testTag(testTag)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(accentColor.copy(alpha = if (isDark) 0.16f else 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor,
                    modifier = Modifier.size(31.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun ExpensesSearchBar(
    searchQuery: String,
    lang: Localization.Language,
    onSearchQueryChange: (String) -> Unit,
    activeAdvancedFilterCount: Int = 0,
    onOpenAdvancedFilters: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = Localization.searchExpensesPlaceholder(lang),
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = Color(0xFF059669),
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = Emerald700,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            ),
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("expenses_search_input")
        )

        if (onOpenAdvancedFilters != null) {
            val isActive = activeAdvancedFilterCount > 0
            Box(contentAlignment = Alignment.TopEnd) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isActive) Emerald700 else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isActive) Emerald700 else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpenAdvancedFilters() }
                        .testTag("open_advanced_filters_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = Localization.tr(lang, "Advanced Filters", "Προηγμένα Φίλτρα"),
                            tint = if (isActive) Color.White else Emerald700,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                if (isActive) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFEF4444),
                        modifier = Modifier.size(18.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = activeAdvancedFilterCount.toString(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ActiveSpecialFilterBadge(
    activeSpecialFilter: AnalyticsSpecialFilter,
    lang: Localization.Language,
    onClearSpecialFilter: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Emerald700.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, Emerald700.copy(alpha = 0.35f)),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { onClearSpecialFilter() }
                .testTag("active_drilldown_filter_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = Emerald700,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = activeSpecialFilter.badgeLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Emerald700
                )
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = Localization.tr(lang, "Clear filter", "Καθαρισμός φίλτρου"),
                    tint = Emerald700,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
internal fun MonthlySummaryExpandableCard(
    currentMonthDisplay: String,
    itemsCount: Int,
    displayTotalAmount: Double,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    val currencySymbol = LocalCurrencySymbol.current
    val chevronRotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = androidx.compose.animation.core.tween(200),
        label = "monthly_chevron"
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable { onToggleExpanded() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFD1FAE5),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = Color(0xFF059669),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = currentMonthDisplay,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "$itemsCount",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${String.format(Locale.US, "%.2f", displayTotalAmount)} $currencySymbol",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF047857)
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation)
                )
            }
        }
    }
}
