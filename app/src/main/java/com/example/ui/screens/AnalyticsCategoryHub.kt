package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.FinsayAmountText
import com.example.ui.components.FinsayCard
import com.example.ui.components.FinsayCustomIcons
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import kotlin.math.roundToInt

internal enum class AnalyticsSectionCategory(val testTagId: String) {
    OVERVIEW("overview"),
    BUDGETS("budgets"),
    INCOME("income"),
    MEMBERS("members"),
    PULSE("pulse"),
    EXPORT("export");

    fun label(lang: Localization.Language): String = when (this) {
        OVERVIEW -> Localization.tr(lang, "Overview", "Σύνοψη")
        BUDGETS -> Localization.tr(lang, "Budgets", "Προϋπολογισμός")
        INCOME -> Localization.tr(lang, "Income", "Έσοδα")
        MEMBERS -> Localization.tr(lang, "Members", "Μέλη")
        PULSE -> "Pulse"
        EXPORT -> Localization.tr(lang, "Export", "Εξαγωγή")
    }

    fun icon(): ImageVector = when (this) {
        OVERVIEW -> FinsayCustomIcons.StatsOverview
        BUDGETS -> FinsayCustomIcons.StatsWalletBudget
        INCOME -> FinsayCustomIcons.StatsIncomeGrowth
        MEMBERS -> FinsayCustomIcons.StatsMembers
        PULSE -> Icons.Default.AutoAwesome
        EXPORT -> FinsayCustomIcons.StatsDataExport
    }
}

internal data class AnalyticsHubSummary(
    val totalIncome: Double,
    val totalSpend: Double,
    val periodIncomesCount: Int,
    val activeSpendCategoriesCount: Int,
    val budgetedCategoriesCount: Int,
    val exceededBudgetsCount: Int,
    val warningBudgetsCount: Int,
    val savingsGoalsCount: Int,
    val membersCount: Int,
    val memberDeficitCount: Int,
    val pendingSettleTransfersCount: Int,
    val isPro: Boolean
)

/**
 * Sticky horizontal category pill rail pinned at the top of the Statistics screen.
 * Uses a lightweight horizontalScroll Row with direct Material 3 Surface(onClick)
 * targets for instantaneous, zero-lag tab switching and smooth visibility-only scrolling.
 */
@Composable
internal fun AnalyticsCategoryTabBar(
    selectedCategory: AnalyticsSectionCategory,
    lang: Localization.Language,
    onSelectCategory: (AnalyticsSectionCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val edgeMarginPx = with(density) { 16.dp.roundToPx() }
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    val pillBounds = remember { mutableStateMapOf<AnalyticsSectionCategory, Pair<Int, Int>>() }

    LaunchedEffect(selectedCategory, viewportWidthPx) {
        val bounds = pillBounds[selectedCategory] ?: return@LaunchedEffect
        if (viewportWidthPx <= 0) return@LaunchedEffect
        val (left, right) = bounds
        val visibleStart = scrollState.value
        val visibleEnd = visibleStart + viewportWidthPx
        val targetScroll = when {
            left - edgeMarginPx < visibleStart -> (left - edgeMarginPx).coerceAtLeast(0)
            right + edgeMarginPx > visibleEnd -> (right + edgeMarginPx - viewportWidthPx)
                .coerceIn(0, scrollState.maxValue)
            else -> null
        }
        if (targetScroll != null && targetScroll != scrollState.value) {
            scrollState.animateScrollTo(
                value = targetScroll,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { viewportWidthPx = it.width }
                .horizontalScroll(scrollState)
                .padding(vertical = 5.dp)
                .testTag("analytics_category_tab_bar"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.width(8.dp))
            AnalyticsSectionCategory.entries.forEach { category ->
                val isSelected = category == selectedCategory
                AnalyticsCategoryPill(
                    category = category,
                    label = category.label(lang),
                    selected = isSelected,
                    onClick = { onSelectCategory(category) },
                    modifier = Modifier.onGloballyPositioned { coords ->
                        val left = coords.positionInParent().x.roundToInt()
                        val right = left + coords.size.width
                        pillBounds[category] = left to right
                    }
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = colors.hairlineBorder.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun AnalyticsCategoryPill(
    category: AnalyticsSectionCategory,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.brand else colors.cardSurface,
        animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
        label = "analytics_pill_bg_${category.testTagId}"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else colors.textSecondary,
        animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
        label = "analytics_pill_fg_${category.testTagId}"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.brand else colors.hairlineBorder,
        animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
        label = "analytics_pill_border_${category.testTagId}"
    )

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier.testTag("analytics_cat_${category.testTagId}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = category.icon(),
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Interactive 2x2 Bento Grid displayed inside the Overview tab so users can see
 * live financial highlights across all sections at a glance and jump straight
 * into any detailed category with a single tap.
 */
@Composable
internal fun AnalyticsCategoryBentoHub(
    summary: AnalyticsHubSummary,
    lang: Localization.Language,
    onSelectCategory: (AnalyticsSectionCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("analytics_category_bento_hub"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Localization.tr(lang, "Explore sections", "Ενότητες στατιστικών"),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.textPrimary
            )
            Text(
                text = Localization.tr(lang, "Tap to open", "Πάτησε για ανάλυση"),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary
            )
        }

        // Row 1: Budgets & Goals  |  Income
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val budgetAccent = when {
                summary.exceededBudgetsCount > 0 -> colors.expense
                summary.warningBudgetsCount > 0 -> colors.warning
                else -> colors.brand
            }
            val budgetSoft = when {
                summary.exceededBudgetsCount > 0 -> colors.expenseSoft
                summary.warningBudgetsCount > 0 -> colors.warningSoft
                else -> colors.brandSoft
            }
            val budgetStatusText = when {
                summary.exceededBudgetsCount > 0 -> Localization.trFormat(
                    lang,
                    "%1\$d over limit",
                    if (summary.exceededBudgetsCount == 1) "%1\$d υπέρβαση" else "%1\$d υπερβάσεις",
                    summary.exceededBudgetsCount
                )
                summary.warningBudgetsCount > 0 -> Localization.trFormat(
                    lang,
                    "%1\$d near limit",
                    "%1\$d κοντά στο όριο",
                    summary.warningBudgetsCount
                )
                summary.budgetedCategoriesCount > 0 -> Localization.tr(lang, "All on track", "Εντός ορίου")
                summary.savingsGoalsCount > 0 -> Localization.trFormat(
                    lang,
                    "%1\$d goals active",
                    if (summary.savingsGoalsCount == 1) "%1\$d ενεργός στόχος" else "%1\$d ενεργοί στόχοι",
                    summary.savingsGoalsCount
                )
                else -> Localization.tr(lang, "Categories & limits", "Κατηγορίες & όρια")
            }

            AnalyticsBentoTile(
                title = Localization.tr(lang, "Budgets", "Προϋπολογισμός"),
                icon = FinsayCustomIcons.StatsWalletBudget,
                accentColor = budgetAccent,
                accentSoftColor = budgetSoft,
                hasAlertHighlight = summary.exceededBudgetsCount > 0 || summary.warningBudgetsCount > 0,
                statusText = budgetStatusText,
                testTagName = "analytics_bento_budgets",
                onClick = { onSelectCategory(AnalyticsSectionCategory.BUDGETS) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                metricContent = {
                    FinsayAmountText(
                        amount = summary.totalSpend,
                        currencySymbol = currencySymbol,
                        style = FinsayTextStyles.rowAmount.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary
                    )
                }
            )

            val incomeSubtitle = when {
                summary.periodIncomesCount == 1 -> Localization.trFormat(
                    lang,
                    "%1\$d entry",
                    "%1\$d καταχώρηση",
                    summary.periodIncomesCount
                )
                summary.periodIncomesCount > 1 -> Localization.trFormat(
                    lang,
                    "%1\$d entries",
                    "%1\$d καταχωρήσεις",
                    summary.periodIncomesCount
                )
                else -> Localization.tr(lang, "No income yet", "Χωρίς έσοδα")
            }

            AnalyticsBentoTile(
                title = Localization.tr(lang, "Income", "Έσοδα"),
                icon = FinsayCustomIcons.StatsIncomeGrowth,
                accentColor = colors.income,
                accentSoftColor = colors.incomeSoft,
                hasAlertHighlight = false,
                statusText = incomeSubtitle,
                testTagName = "analytics_bento_income",
                onClick = { onSelectCategory(AnalyticsSectionCategory.INCOME) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                metricContent = {
                    FinsayAmountText(
                        amount = summary.totalIncome,
                        currencySymbol = currencySymbol,
                        style = FinsayTextStyles.rowAmount.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (summary.totalIncome > 0.0) colors.income else colors.textPrimary
                    )
                }
            )
        }

        // Row 2: Members & Settle-Up  |  Export
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val membersAccent = when {
                summary.memberDeficitCount > 0 -> colors.expense
                summary.pendingSettleTransfersCount > 0 -> colors.warning
                else -> colors.info
            }
            val membersSoft = when {
                summary.memberDeficitCount > 0 -> colors.expenseSoft
                summary.pendingSettleTransfersCount > 0 -> colors.warningSoft
                else -> colors.infoSoft
            }
            val membersStatusText = when {
                summary.memberDeficitCount > 0 -> Localization.trFormat(
                    lang,
                    "%1\$d in deficit",
                    "%1\$d με έλλειμμα",
                    summary.memberDeficitCount
                )
                summary.pendingSettleTransfersCount > 0 -> Localization.trFormat(
                    lang,
                    "%1\$d to settle",
                    if (summary.pendingSettleTransfersCount == 1) "%1\$d εξόφληση" else "%1\$d εξοφλήσεις",
                    summary.pendingSettleTransfersCount
                )
                summary.membersCount >= 2 -> Localization.tr(lang, "All settled", "Ισοφαρισμένα")
                else -> Localization.tr(lang, "Spending split", "Κατανομή μελών")
            }
            val membersMetricLabel = if (summary.membersCount == 1) {
                Localization.trFormat(
                    lang,
                    "%1\$d member",
                    "%1\$d μέλος",
                    summary.membersCount
                )
            } else {
                Localization.trFormat(
                    lang,
                    "%1\$d members",
                    "%1\$d μέλη",
                    summary.membersCount
                )
            }

            AnalyticsBentoTile(
                title = Localization.tr(lang, "Members", "Μέλη & Εξόφληση"),
                icon = FinsayCustomIcons.StatsMembers,
                accentColor = membersAccent,
                accentSoftColor = membersSoft,
                hasAlertHighlight = summary.memberDeficitCount > 0,
                statusText = membersStatusText,
                testTagName = "analytics_bento_members",
                onClick = { onSelectCategory(AnalyticsSectionCategory.MEMBERS) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                metricContent = {
                    Text(
                        text = membersMetricLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )

            AnalyticsBentoTile(
                title = Localization.tr(lang, "Export", "Εξαγωγή"),
                icon = FinsayCustomIcons.StatsDataExport,
                accentColor = colors.brand,
                accentSoftColor = colors.brandSoft,
                hasAlertHighlight = false,
                statusText = if (summary.isPro) {
                    Localization.tr(lang, "Ready to share", "Έτοιμες αναφορές")
                } else {
                    Localization.tr(lang, "Pro reports", "Αναφορές Pro")
                },
                testTagName = "analytics_bento_export",
                onClick = { onSelectCategory(AnalyticsSectionCategory.EXPORT) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                metricContent = {
                    Text(
                        text = "CSV · Excel · PDF",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

@Composable
private fun AnalyticsBentoTile(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    accentSoftColor: Color,
    hasAlertHighlight: Boolean,
    statusText: String,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    metricContent: @Composable () -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val tileShape = RoundedCornerShape(20.dp)

    FinsayCard(
        shape = tileShape,
        borderColor = if (hasAlertHighlight) accentColor.copy(alpha = 0.36f) else colors.hairlineBorder,
        contentPadding = PaddingValues(14.dp),
        modifier = modifier
            .clip(tileShape)
            .clickable(onClick = onClick)
            .testTag(testTagName)
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentSoftColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(3.dp))

                metricContent()
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = CircleShape,
                color = accentSoftColor
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}
