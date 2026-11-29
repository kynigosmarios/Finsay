package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.isSettlement
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import java.util.Calendar
import java.util.Locale

data class CategoryBudgetStatus(
    val category: ExpenseCategory,
    val spent: Double,
    val budget: Double,
    val percentage: Float,
    val isExact: Boolean = false,
    val isExceeded: Boolean = false,
    val isWarning: Boolean = false
)

fun calculateCategoryBudgetStatuses(
    expenses: List<Expense>,
    categories: List<ExpenseCategory>,
    nowMillis: Long = System.currentTimeMillis()
): List<CategoryBudgetStatus> {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val curYear = cal.get(Calendar.YEAR)
    val curMonth = cal.get(Calendar.MONTH)
    val expCal = Calendar.getInstance()
    val currentMonthRealExpenses = expenses.filter {
        if (it.isSettlement) return@filter false
        expCal.timeInMillis = it.timestamp
        expCal.get(Calendar.YEAR) == curYear && expCal.get(Calendar.MONTH) == curMonth
    }
    return categories.filter { it.monthlyBudget > 0 }.map { cat ->
        val spent = currentMonthRealExpenses.filter { it.categoryId == cat.id }.sumOf { it.amount }
        val budget = cat.monthlyBudget
        val percentage = (spent / budget).toFloat()
        val isExact = kotlin.math.abs(spent - budget) < 0.05 || (percentage >= 0.999f && percentage <= 1.001f)
        val isExceeded = spent > budget + 0.05
        val isWarning = !isExact && !isExceeded && percentage >= 0.80f
        CategoryBudgetStatus(
            category = cat,
            spent = spent,
            budget = budget,
            percentage = percentage,
            isExact = isExact,
            isExceeded = isExceeded,
            isWarning = isWarning
        )
    }.sortedByDescending { it.percentage }
}

@Composable
fun BudgetAlertsCard(
    expenses: List<Expense>,
    categories: List<ExpenseCategory>,
    appLanguage: String = "EL",
    onManageBudgets: () -> Unit = {},
    onCategoryClick: ((ExpenseCategory) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current
    val lang = Localization.Language.fromCode(appLanguage)

    val budgetStatuses = remember(expenses, categories) {
        calculateCategoryBudgetStatuses(expenses, categories)
    }

    val exceededCount = budgetStatuses.count { it.isExceeded }
    val warningCount = budgetStatuses.count { it.isWarning }

    val statusColor = when {
        exceededCount > 0 -> colors.expense
        warningCount > 0 -> colors.warning
        else -> colors.brand
    }
    val statusSoft = when {
        exceededCount > 0 -> colors.expenseSoft
        warningCount > 0 -> colors.warningSoft
        else -> colors.brandSoft
    }

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        borderColor = if (exceededCount > 0 || warningCount > 0) statusColor.copy(alpha = 0.35f) else colors.hairlineBorder,
        contentPadding = PaddingValues(18.dp),
        modifier = modifier.testTag("budget_alerts_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = statusSoft,
                    border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.16f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                exceededCount > 0 -> FinsayCustomIcons.StatsAlertCircle
                                warningCount > 0 -> FinsayCustomIcons.StatsAlertTriangle
                                else -> FinsayCustomIcons.StatsBellCheck
                            },
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = Localization.monthlyBudgetLimits(lang),
                        style = FinsayTextStyles.sectionTitle,
                        fontSize = 15.5.sp,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            exceededCount > 0 -> Localization.categoriesExceededLimit(lang, exceededCount)
                            warningCount > 0 -> Localization.categoriesApproachingLimit(lang, warningCount)
                            else -> Localization.allBudgetsHealthy(lang)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = colors.elevatedSurface,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onManageBudgets() }
            ) {
                Text(
                    text = Localization.tabCategories(lang),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.brand,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }

        if (budgetStatuses.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                budgetStatuses.take(4).forEach { status ->
                    val animatedProgress by animateFloatAsState(
                        targetValue = status.percentage.coerceIn(0f, 1f),
                        animationSpec = FinsayMotion.ProgressSpec,
                        label = "budget_alert_progress_${status.category.id}"
                    )
                    val barColor = when {
                        status.isExact -> colors.info
                        status.isExceeded -> colors.expense
                        status.isWarning -> colors.warning
                        else -> colors.brand
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .then(
                                if (onCategoryClick != null) {
                                    Modifier.clickable { onCategoryClick(status.category) }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(vertical = 3.dp, horizontal = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Localization.translateCategory(status.category.name, lang),
                                style = FinsayTextStyles.rowTitle,
                                fontSize = 13.sp,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", status.spent)}$currencySymbol / ${String.format(Locale.US, "%.0f", status.budget)}$currencySymbol (${(status.percentage * 100).toInt()}%)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                ),
                                fontWeight = if (status.isExceeded) FontWeight.Bold else FontWeight.Medium,
                                color = barColor
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            color = barColor,
                            trackColor = colors.elevatedSurface,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }
        }
    }
}
