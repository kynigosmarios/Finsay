package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.Amber700
import com.example.ui.theme.Emerald700
import com.example.ui.theme.finsayColors
import com.example.util.CurrencyFormatter
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import com.example.util.MonthlyPulseHelper
import java.text.SimpleDateFormat
import java.util.Calendar

private val PulseCoral = Color(0xFFEF4444)

private fun formatPulseMonthLabel(year: Int, monthZeroIndexed: Int, lang: Localization.Language): String {
    val cal = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroIndexed.coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, 1)
    }
    return SimpleDateFormat("LLLL yyyy", Localization.getDateLocale(lang))
        .format(cal.time)
        .replaceFirstChar { it.uppercase() }
}

/**
 * Compact banner card shown in Analytics Overview so users can revisit
 * their previous month's "Finsay Pulse" review anytime.
 */
@Composable
fun FinsayPulseBannerCard(
    pulse: MonthlyPulseHelper.MonthlyPulseSummary,
    lang: Localization.Language,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!pulse.hasData) return
    val currencySymbol = LocalCurrencySymbol.current
    val brandColor = MaterialTheme.finsayColors.brand
    val monthLabel = remember(pulse.year, pulse.monthZeroIndexed, lang) {
        formatPulseMonthLabel(pulse.year, pulse.monthZeroIndexed, lang)
    }
    val netStr = CurrencyFormatter.format(pulse.netSaved, currencySymbol, signed = true)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = brandColor.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, brandColor.copy(alpha = 0.30f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("finsay_pulse_banner_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = brandColor.copy(alpha = 0.16f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = brandColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = Localization.trFormat(
                        lang,
                        "Finsay Pulse • %1\$s",
                        "Finsay Pulse • %1\$s",
                        monthLabel
                    ),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Localization.trFormat(
                        lang,
                        "Net saved: %1\$s • Tap for monthly review",
                        "Καθαρή αποταμίευση: %1\$s • Πατήστε για ανασκόπηση",
                        netStr
                    ),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = brandColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * 30-second Monthly Review ("Finsay Pulse") modal.
 */
@Composable
fun FinsayPulseDialog(
    pulse: MonthlyPulseHelper.MonthlyPulseSummary,
    lang: Localization.Language,
    onDismiss: () -> Unit
) {
    val currencySymbol = LocalCurrencySymbol.current
    val monthLabel = remember(pulse.year, pulse.monthZeroIndexed, lang) {
        formatPulseMonthLabel(pulse.year, pulse.monthZeroIndexed, lang)
    }
    val incomeStr = CurrencyFormatter.format(pulse.totalIncome, currencySymbol)
    val expenseStr = CurrencyFormatter.format(pulse.totalExpenses, currencySymbol)
    val netStr = CurrencyFormatter.format(pulse.netSaved, currencySymbol, signed = true)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("finsay_pulse_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Emerald700.copy(alpha = 0.14f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Emerald700,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = Localization.tr(lang, "Monthly Review", "Μηνιαία Ανασκόπηση"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Emerald700
                        )
                        Text(
                            text = Localization.trFormat(
                                lang,
                                "Finsay Pulse • %1\$s",
                                "Finsay Pulse • %1\$s",
                                monthLabel
                            ),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Hero Net Savings Card
                val isPositive = pulse.netSaved >= 0.0
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isPositive) Emerald700.copy(alpha = 0.12f) else PulseCoral.copy(alpha = 0.10f),
                    border = BorderStroke(
                        1.dp,
                        if (isPositive) Emerald700.copy(alpha = 0.30f) else PulseCoral.copy(alpha = 0.30f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Localization.tr(lang, "Net Saved", "Καθαρή Αποταμίευση"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            pulse.savingsRatePercent?.let { rate ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (rate >= 0) Emerald700.copy(alpha = 0.20f) else PulseCoral.copy(alpha = 0.20f)
                                ) {
                                    Text(
                                        text = Localization.trFormat(
                                            lang,
                                            "%1\$d%% saved",
                                            "%1\$d%% αποταμίευση",
                                            rate
                                        ),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (rate >= 0) Emerald700 else PulseCoral,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = netStr,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isPositive) Emerald700 else PulseCoral
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = Localization.trFormat(lang, "Income: %1\$s", "Έσοδα: %1\$s", incomeStr),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Localization.trFormat(lang, "Expenses: %1\$s", "Έξοδα: %1\$s", expenseStr),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Category Highlights (Top Increase & Top Decrease)
                if (pulse.topIncreaseCategory != null || pulse.topDecreaseCategory != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pulse.topIncreaseCategory?.let { inc ->
                            val diffStr = CurrencyFormatter.format(inc.deltaAmount, currencySymbol, signed = true)
                            PulseDeltaRow(
                                icon = Icons.AutoMirrored.Filled.TrendingUp,
                                tint = Amber700,
                                label = Localization.tr(lang, "Biggest Increase", "Μεγαλύτερη Αύξηση"),
                                category = Localization.translateCategory(inc.categoryName, lang),
                                valueText = if (inc.deltaPercent != null) "$diffStr (+${inc.deltaPercent}%)" else diffStr
                            )
                        }
                        pulse.topDecreaseCategory?.let { dec ->
                            val diffStr = CurrencyFormatter.format(dec.deltaAmount, currencySymbol, signed = true)
                            PulseDeltaRow(
                                icon = Icons.AutoMirrored.Filled.TrendingDown,
                                tint = Emerald700,
                                label = Localization.tr(lang, "Biggest Drop", "Μεγαλύτερη Μείωση"),
                                category = Localization.translateCategory(dec.categoryName, lang),
                                valueText = if (dec.deltaPercent != null) "$diffStr (${dec.deltaPercent}%)" else diffStr
                            )
                        }
                    }
                }

                // Multi-Member Household Contributions
                if (pulse.isMultiMemberHousehold && pulse.memberContributions.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Group,
                                contentDescription = null,
                                tint = Emerald700,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = Localization.tr(lang, "Household Contributions", "Συμμετοχή Μελών"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        pulse.memberContributions.take(5).forEach { member ->
                            val paidStr = CurrencyFormatter.format(member.totalPaid, currencySymbol)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = member.memberName,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$paidStr (${member.sharePercent}%)",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Emerald700
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (member.sharePercent / 100f).coerceIn(0f, 1f) },
                                    color = Emerald700,
                                    trackColor = Emerald700.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("finsay_pulse_done_button")
                ) {
                    Text(
                        text = Localization.tr(lang, "Got it", "Εντάξει"),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun PulseDeltaRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    label: String,
    category: String,
    valueText: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = category,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = valueText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tint
            )
        }
    }
}
