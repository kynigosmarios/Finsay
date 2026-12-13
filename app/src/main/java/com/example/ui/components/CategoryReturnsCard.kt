package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.CategoryReturnHelper
import com.example.util.CurrencyFormatter
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Clean Material 3 card for "Ανταπόδοση" (Category Returns), shared between
 * Statistics -> Income (directly below "Income sources by category") and
 * Statistics -> Pulse (with executive overall summary header).
 *
 * Strictly zero gray subtitles under titles, dynamic brand color in Light & Dark mode,
 * and active household currency symbol.
 */
@Composable
fun CategoryReturnsCard(
    report: CategoryReturnHelper.CategoryReturnsReport,
    lang: Localization.Language,
    showOverallSummary: Boolean = false,
    testTagName: String = "category_returns_card",
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current
    val returnsTitle = Localization.tr(lang, "Returns", "Ανταπόδοση")

    FinsayCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTagName),
        shape = RoundedCornerShape(22.dp),
        borderColor = colors.brand.copy(alpha = 0.24f),
        contentPadding = PaddingValues(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Card header (Title + optional overall % pill when data exists)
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
                                imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                contentDescription = null,
                                tint = colors.brand,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = returnsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (report.hasAnyReturns && report.overallReturnPercent != null) {
                    val overallPctInt = report.overallReturnPercent.roundToInt()
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.brandSoft,
                        border = BorderStroke(1.dp, colors.brand.copy(alpha = 0.28f)),
                        modifier = Modifier.testTag("${testTagName}_overall_pct")
                    ) {
                        Text(
                            text = "$overallPctInt%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.brand,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                            ),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (!report.hasAnyReturns) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.elevatedSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${testTagName}_empty")
                ) {
                    Text(
                        text = Localization.tr(
                            lang,
                            "No income has been recorded yet as a return for an expense category",
                            "Δεν έχει καταχωρηθεί ακόμη κάποιο έσοδο ως ανταπόδοση σε κάποια κατηγορία εξόδου"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                if (showOverallSummary) {
                    CategoryReturnsOverallSummaryRow(
                        report = report,
                        currencySymbol = currencySymbol,
                        lang = lang,
                        returnsLabel = returnsTitle
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    report.items.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(color = colors.divider.copy(alpha = 0.45f))
                        }
                        CategoryReturnItemRow(
                            item = item,
                            currencySymbol = currencySymbol,
                            lang = lang,
                            returnsLabel = returnsTitle
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryReturnsOverallSummaryRow(
    report: CategoryReturnHelper.CategoryReturnsReport,
    currencySymbol: String,
    lang: Localization.Language,
    returnsLabel: String
) {
    val colors = MaterialTheme.finsayColors
    val netPositive = report.overallNet >= -0.005
    val netSign = if (netPositive) "+" else "−"
    val netColor = if (netPositive) colors.income else colors.expense

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.brandSoft,
        border = BorderStroke(1.dp, colors.brand.copy(alpha = 0.22f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("category_returns_overall_summary")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SummaryMetricColumn(
                label = Localization.expenses(lang),
                value = CurrencyFormatter.format(report.overallSpent, currencySymbol),
                valueColor = colors.textPrimary,
                alignment = Alignment.Start,
                modifier = Modifier.weight(1f)
            )
            SummaryMetricColumn(
                label = returnsLabel,
                value = "+${CurrencyFormatter.format(report.overallReturned, currencySymbol)}",
                valueColor = colors.brand,
                alignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            )
            SummaryMetricColumn(
                label = Localization.tr(lang, "Net", "Καθαρό"),
                value = "$netSign${CurrencyFormatter.format(abs(report.overallNet), currencySymbol)}",
                valueColor = netColor,
                alignment = Alignment.End,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SummaryMetricColumn(
    label: String,
    value: String,
    valueColor: Color,
    alignment: Alignment.Horizontal,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    Column(
        modifier = modifier,
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFeatureSettings = TABULAR_NUMBERS_FEATURE
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CategoryReturnItemRow(
    item: CategoryReturnHelper.CategoryReturnItem,
    currencySymbol: String,
    lang: Localization.Language,
    returnsLabel: String
) {
    val colors = MaterialTheme.finsayColors
    val catColor = Color(item.colorHex)
    val netPositive = item.netResult >= -0.005
    val netSign = if (netPositive) "+" else "−"
    val netColor = if (netPositive) colors.income else colors.expense
    val coverageProgress = when {
        item.returnPercent != null -> (item.returnPercent / 100.0).toFloat().coerceIn(0f, 1f)
        item.totalReturned > 0.0 -> 1f
        else -> 0f
    }
    val pctBadgeText = item.returnPercent?.let { "${it.roundToInt()}%" } ?: "100%+"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("category_return_row_${item.categoryId}"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(catColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CategoryIconHelper.getIcon(item.iconKey),
                        contentDescription = null,
                        tint = catColor,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = Localization.translateCategory(item.categoryName, lang),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "$netSign${CurrencyFormatter.format(abs(item.netResult), currencySymbol)}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = netColor,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                    ),
                    maxLines = 1
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (netPositive) colors.brandSoft else colors.elevatedSurface,
                    border = BorderStroke(
                        1.dp,
                        if (netPositive) colors.brand.copy(alpha = 0.25f) else colors.hairlineBorder
                    )
                ) {
                    Text(
                        text = pctBadgeText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (netPositive) colors.brand else colors.textPrimary,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                        ),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${Localization.expenses(lang)}: ${CurrencyFormatter.format(item.totalSpent, currencySymbol)}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$returnsLabel: +${CurrencyFormatter.format(item.totalReturned, currencySymbol)}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.brand,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                ),
                maxLines = 1
            )
        }

        LinearProgressIndicator(
            progress = { coverageProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape),
            color = colors.brand,
            trackColor = colors.elevatedSurface,
            strokeCap = StrokeCap.Round
        )
    }
}
