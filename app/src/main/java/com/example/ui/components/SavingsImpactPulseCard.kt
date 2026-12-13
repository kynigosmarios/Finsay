package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.SavingsGoal
import com.example.ui.theme.finsayColors
import com.example.util.CurrencyFormatter
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import com.example.util.SavingsImpactHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Top card in Statistics -> Pulse:
 * - Honest real-money "Stayed in your pocket" total (below-pace vs >=2 prior months + canceled subs x 12)
 * - Clean 7-circle Monday-Sunday Pace Streak strip
 * - 1-Tap "Lock Surplus" to Savings Goals (RBAC-aware, idempotent per ISO weekKey)
 *
 * Strictly zero gray subtitles, zero childish gamification, harmonized with dynamic colors.brand.
 */
@Composable
fun SavingsImpactPulseCard(
    summary: SavingsImpactHelper.SavingsImpactSummary,
    savingsGoals: List<SavingsGoal>,
    canManageStructure: Boolean,
    lang: Localization.Language,
    onLockWeeklySurplusToGoal: (SavingsGoal, Double, String) -> Unit,
    onOpenSavingsGoals: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current
    val activeGoals = remember(savingsGoals) {
        savingsGoals.filter { it.targetAmount > it.currentAmount + 0.01 }
    }

    var showMultiGoalPicker by remember { mutableStateOf(false) }

    val weekdayInitials = remember(lang) {
        val locale = Localization.getDateLocale(lang)
        val fmt = SimpleDateFormat("EEEEE", locale)
        // 2024-01-01 was a Monday
        val cal = Calendar.getInstance().apply {
            clear()
            set(2024, Calendar.JANUARY, 1)
        }
        List(7) {
            val label = fmt.format(cal.time).uppercase(locale).take(1)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            label
        }
    }

    val showMonetaryHero = summary.totalStayedInPocket > 0.01
    val roundedSurplus = ((summary.weeklySurplusAmount * 100.0).roundToInt() / 100.0)

    FinsayCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("savings_impact_pulse_card"),
        shape = RoundedCornerShape(22.dp),
        borderColor = colors.brand.copy(alpha = 0.24f),
        contentPadding = PaddingValues(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Header Row (Title + optional streak pill when >= 2 days)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.brandSoft,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Savings,
                                contentDescription = null,
                                tint = colors.brand,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = if (showMonetaryHero) {
                            Localization.tr(lang, "Stayed in your pocket", "Έμειναν στην τσέπη σου")
                        } else {
                            Localization.tr(lang, "Weekly Pace", "Εβδομαδιαίος Ρυθμός")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (summary.currentStreakDays >= SavingsImpactHelper.MIN_STREAK_DISPLAY_DAYS) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.brandSoft,
                        border = BorderStroke(1.dp, colors.brand.copy(alpha = 0.28f)),
                        modifier = Modifier.testTag("pulse_streak_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = colors.brand,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = SavingsImpactHelper.formatStreakDays(summary.currentStreakDays, lang),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.brand,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Monetary Hero & Honest Breakdown (only shown when total > 0)
            if (showMonetaryHero) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = CurrencyFormatter.format(summary.totalStayedInPocket, currencySymbol),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.brand,
                        modifier = Modifier.testTag("stayed_in_pocket_total")
                    )

                    if (summary.belowPaceSavings > 0.01) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Localization.tr(lang, "Below your usual pace", "Κάτω από τον ρυθμό σου"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "+${CurrencyFormatter.format(summary.belowPaceSavings, currencySymbol)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.brand
                            )
                        }
                    }

                    if (summary.canceledSubscriptionsAnnualSavings > 0.01) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Localization.tr(lang, "Canceled subscriptions", "Ακυρωμένες συνδρομές"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "+${CurrencyFormatter.format(summary.canceledSubscriptionsAnnualSavings, currencySymbol)}/${Localization.tr(lang, "yr", "έτος")}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.brand
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.divider.copy(alpha = 0.5f))
            }

            // 7-Day Mon-Sun Pace Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("weekly_pace_7day_strip"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                summary.currentWeekDays.forEachIndexed { index, day ->
                    val dayLetter = weekdayInitials.getOrElse(index) { "" }
                    val statusDesc = when (day.status) {
                        SavingsImpactHelper.DayPaceStatus.ZERO_SPEND -> "$dayLetter: 0"
                        SavingsImpactHelper.DayPaceStatus.ON_PACE -> "$dayLetter: OK"
                        SavingsImpactHelper.DayPaceStatus.OVER_PACE -> "$dayLetter: Over"
                        SavingsImpactHelper.DayPaceStatus.FUTURE -> dayLetter
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.semantics { contentDescription = statusDesc }
                    ) {
                        Text(
                            text = dayLetter,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        val isFilled = day.status == SavingsImpactHelper.DayPaceStatus.ON_PACE ||
                            day.status == SavingsImpactHelper.DayPaceStatus.ZERO_SPEND
                        Surface(
                            shape = CircleShape,
                            color = if (isFilled) colors.brand else Color.Transparent,
                            border = if (isFilled) {
                                null
                            } else {
                                BorderStroke(
                                    width = 1.25.dp,
                                    color = if (day.status == SavingsImpactHelper.DayPaceStatus.OVER_PACE) {
                                        colors.textSecondary.copy(alpha = 0.45f)
                                    } else {
                                        colors.hairlineBorder
                                    }
                                )
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when (day.status) {
                                    SavingsImpactHelper.DayPaceStatus.ZERO_SPEND -> {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    SavingsImpactHelper.DayPaceStatus.ON_PACE -> {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }

            // 1-Tap "Lock Surplus" to Savings Goal (RBAC-protected, >= 5€ surplus, idempotent per weekKey)
            if (canManageStructure && summary.isWeeklySurplusEligibleForLock && roundedSurplus >= SavingsImpactHelper.MIN_SURPLUS_TO_LOCK) {
                val surplusFormatted = CurrencyFormatter.format(roundedSurplus, currencySymbol)
                when {
                    activeGoals.size == 1 -> {
                        val goal = activeGoals.first()
                        Button(
                            onClick = {
                                onLockWeeklySurplusToGoal(goal, roundedSurplus, summary.currentWeekKey)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.brand,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("lock_surplus_single_goal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Savings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Localization.trFormat(
                                    lang,
                                    "Move +%1\$s to %2\$s",
                                    "Μεταφορά +%1\$s σε %2\$s",
                                    surplusFormatted,
                                    goal.title
                                ),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    activeGoals.size >= 2 -> {
                        Button(
                            onClick = { showMultiGoalPicker = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.brand,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("lock_surplus_choose_goal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Savings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Localization.trFormat(
                                    lang,
                                    "Move +%1\$s to a goal",
                                    "Μεταφορά +%1\$s σε στόχο",
                                    surplusFormatted
                                ),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    else -> {
                        OutlinedButton(
                            onClick = onOpenSavingsGoals,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.brand.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("lock_surplus_create_goal_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = colors.brand,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Localization.tr(lang, "Create a savings goal", "Δημιουργία στόχου αποταμίευσης"),
                                fontWeight = FontWeight.SemiBold,
                                color = colors.brand,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    // Compact multi-goal picker dialog with pre-filled editable amount
    if (showMultiGoalPicker && activeGoals.size >= 2) {
        var selectedGoalId by remember(activeGoals) { mutableLongStateOf(activeGoals.first().id) }
        var amountInput by remember(roundedSurplus) {
            mutableStateOf(String.format(Locale.US, "%.2f", roundedSurplus))
        }
        val parsedAmount = amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0
        val selectedGoal = activeGoals.firstOrNull { it.id == selectedGoalId } ?: activeGoals.first()

        AlertDialog(
            onDismissRequest = { showMultiGoalPicker = false },
            title = {
                Text(
                    text = Localization.tr(lang, "Lock weekly surplus", "Κλείδωμα εβδομαδιαίου πλεονάσματος"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { input ->
                            if (input.length <= 10 && input.all { it.isDigit() || it == '.' || it == ',' }) {
                                amountInput = input
                            }
                        },
                        label = {
                            Text(Localization.tr(lang, "Amount", "Ποσό"))
                        },
                        suffix = { Text(currencySymbol, fontWeight = FontWeight.Bold) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lock_surplus_amount_input")
                    )

                    activeGoals.forEach { goal ->
                        val isSelected = goal.id == selectedGoal.id
                        val remaining = (goal.targetAmount - goal.currentAmount).coerceAtLeast(0.0)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) colors.brandSoft else colors.subtleSurface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) colors.brand else colors.hairlineBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedGoalId = goal.id }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selectedGoalId = goal.id },
                                    colors = RadioButtonDefaults.colors(selectedColor = colors.brand)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = goal.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${CurrencyFormatter.format(goal.currentAmount, currencySymbol)} / ${CurrencyFormatter.format(goal.targetAmount, currencySymbol)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                                if (remaining > 0.01) {
                                    Text(
                                        text = "-${CurrencyFormatter.format(remaining, currencySymbol)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.brand
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = parsedAmount >= 0.01,
                    onClick = {
                        showMultiGoalPicker = false
                        onLockWeeklySurplusToGoal(selectedGoal, parsedAmount, summary.currentWeekKey)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brand,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("lock_surplus_confirm_button")
                ) {
                    Text(
                        text = Localization.tr(lang, "Transfer", "Μεταφορά"),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showMultiGoalPicker = false }) {
                    Text(Localization.cancel(lang))
                }
            }
        )
    }
}
