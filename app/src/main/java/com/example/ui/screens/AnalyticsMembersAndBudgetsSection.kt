package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.SavingsGoal
import com.example.ui.components.CategoryIconHelper
import com.example.ui.components.FinsayAmountText
import com.example.ui.components.FinsayBadgePill
import com.example.ui.components.FinsayBadgeTone
import com.example.ui.components.FinsayCard
import com.example.ui.components.FinsayCustomIcons
import com.example.ui.components.FinsayMotion
import com.example.ui.components.FinsaySegmentedControl
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.AnalyticsSpecialFilter
import com.example.util.HomeDrillDownRequest
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import com.example.util.SavingsGoalExpenseLinkHelper
import java.util.Locale

@Composable
internal fun AnalyticsMembersBreakdownCard(
    displayedMembers: List<FamilyMember>,
    memberSpendMap: Map<FamilyMember, Double>,
    individualSpendMap: Map<FamilyMember, Double>,
    payerSpendMap: Map<FamilyMember, Double>,
    memberIncomeMap: Map<FamilyMember, Double>,
    hasFamilyWithKids: Boolean,
    splitMode: Int,
    chartTypeMembers: Int,
    activeDrillDownPeriodKey: String,
    appLanguage: String,
    lang: Localization.Language,
    onSplitModeChange: (Int) -> Unit,
    onChartTypeMembersChange: (Int) -> Unit,
    onDrillDownToHome: (HomeDrillDownRequest) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp)
    ) {
        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsMembers,
            iconTint = colors.brand,
            iconContainerColor = colors.brandSoft,
            title = Localization.breakdownByMember(lang),
            trailing = {
                ChartTypeToggle(
                    selectedType = chartTypeMembers,
                    onSelectType = onChartTypeMembersChange,
                    activeColor = colors.brand,
                    appLanguage = appLanguage
                )
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        val availableModes = if (hasFamilyWithKids) {
            listOf(
                0 to Localization.individualMode(lang),
                1 to Localization.parentsMode(lang),
                2 to Localization.kidsMode(lang),
                3 to Localization.tr(lang, "Who Paid", "Ποιος Πλήρωσε")
            )
        } else {
            listOf(
                0 to Localization.individualMode(lang),
                3 to Localization.tr(lang, "Who Paid", "Ποιος Πλήρωσε")
            )
        }

        val selectedTabIdx = availableModes.indexOfFirst { it.first == splitMode }.coerceAtLeast(0)
        FinsaySegmentedControl(
            options = availableModes.map { it.second },
            selectedIndex = selectedTabIdx,
            onSelect = { idx -> onSplitModeChange(availableModes[idx].first) },
            activeContainerColor = colors.brand,
            activeContentColor = Color.White,
            itemTestTags = availableModes.map { "split_mode_tab_${it.first}" }
        )

        Spacer(modifier = Modifier.height(14.dp))

        val triggerMemberBreakdownDrillDown: (FamilyMember) -> Unit = { member ->
            val req = when (splitMode) {
                3 -> HomeDrillDownRequest(
                    periodKey = activeDrillDownPeriodKey,
                    typeFilter = "EXPENSE",
                    specialFilter = AnalyticsSpecialFilter(
                        badgeLabel = "${Localization.tr(lang, "Paid by", "Πλήρωσε")}: ${member.name}",
                        payerMemberId = member.id
                    )
                )
                2 -> HomeDrillDownRequest(
                    periodKey = activeDrillDownPeriodKey,
                    typeFilter = "EXPENSE",
                    memberId = member.id,
                    specialFilter = AnalyticsSpecialFilter(
                        badgeLabel = member.name,
                        exactMemberId = member.id
                    )
                )
                else -> HomeDrillDownRequest(
                    periodKey = activeDrillDownPeriodKey,
                    typeFilter = "EXPENSE",
                    memberId = member.id
                )
            }
            onDrillDownToHome(req)
        }

        if (displayedMembers.isEmpty()) {
            Text(
                text = if (splitMode == 2) Localization.noKidsRegisteredHint(lang) else Localization.noMembersInCategoryHint(lang),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        } else {
            AnimatedContent(
                targetState = chartTypeMembers,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                label = "members_chart_type"
            ) { activeChart ->
                if (activeChart == 1) {
                    val memberSlices = displayedMembers.map { m ->
                        PieChartSlice(
                            label = m.name,
                            value = memberSpendMap[m] ?: 0.0,
                            color = Color(m.avatarColorHex),
                            onClick = { triggerMemberBreakdownDrillDown(m) }
                        )
                    }

                    val displayedTotal = memberSpendMap.values.sum()
                    PieChartView(
                        slices = memberSlices,
                        totalAmount = displayedTotal,
                        appLanguage = appLanguage
                    )
                } else {
                    val safeMax = memberSpendMap.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        displayedMembers.forEach { member ->
                            val spend = memberSpendMap[member] ?: 0.0
                            val ind = individualSpendMap[member] ?: 0.0
                            val com = (spend - ind).coerceAtLeast(0.0)
                            val progress by animateFloatAsState(
                                targetValue = (spend / safeMax).toFloat().coerceIn(0f, 1f),
                                animationSpec = FinsayMotion.ProgressSpec,
                                label = "member_spend_progress_${member.id}"
                            )
                            val avatarColor = Color(member.avatarColorHex)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { triggerMemberBreakdownDrillDown(member) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(avatarColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = member.name.take(1).uppercase(),
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = member.name,
                                                    style = FinsayTextStyles.rowTitle,
                                                    fontSize = 14.sp,
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                val mPaid = payerSpendMap[member] ?: 0.0
                                                val mInc = memberIncomeMap[member] ?: 0.0
                                                if (mPaid > mInc && (mPaid > 0.0 || mInc > 0.0)) {
                                                    FinsayBadgePill(
                                                        text = Localization.expensesExceedIncomeTag(lang),
                                                        tone = FinsayBadgeTone.EXPENSE
                                                    )
                                                }
                                            }
                                            val subtitle = when (splitMode) {
                                                0 -> if (com > 0.01) {
                                                    Localization.trFormat(
                                                        lang,
                                                        "Direct: %1\$s • Shared: %2\$s",
                                                        "Ατομικά: %1\$s • Κοινό: %2\$s",
                                                        "${String.format(Locale.US, "%.1f", ind)}$currencySymbol",
                                                        "${String.format(Locale.US, "%.1f", com)}$currencySymbol"
                                                    )
                                                } else {
                                                    Localization.translateRole(member.role, lang)
                                                }
                                                else -> Localization.translateRole(member.role, lang)
                                            }
                                            Text(
                                                text = subtitle,
                                                style = FinsayTextStyles.rowSubtitle.copy(
                                                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                                ),
                                                fontSize = 11.sp,
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    FinsayAmountText(
                                        amount = spend,
                                        currencySymbol = currencySymbol,
                                        style = FinsayTextStyles.rowAmount.copy(fontSize = 14.5.sp),
                                        color = colors.textPrimary
                                    )
                                }

                                Spacer(modifier = Modifier.height(7.dp))

                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape),
                                    color = avatarColor,
                                    trackColor = colors.elevatedSurface,
                                    strokeCap = StrokeCap.Round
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
internal fun AnalyticsCategoryBudgetsCard(
    categories: List<ExpenseCategory>,
    categorySpendMap: Map<ExpenseCategory, Double>,
    budgetMultiplier: Int,
    filterScope: String,
    activeDrillDownPeriodKey: String,
    lang: Localization.Language,
    onDrillDownToHome: (HomeDrillDownRequest) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp)
    ) {
        val scopeSubtitle = if (budgetMultiplier > 1) {
            if (filterScope == "YEAR") {
                Localization.tr(lang, "Yearly (x12 months)", "Ετήσιο (x12 μήνες)")
            } else {
                Localization.trFormat(lang, "Total (x%1\$d months)", "Σύνολο (x%1\$d μήνες)", budgetMultiplier)
            }
        } else null

        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsWalletBudget,
            iconTint = colors.brand,
            iconContainerColor = colors.brandSoft,
            title = Localization.budgetMonitoring(lang),
            subtitle = scopeSubtitle,
            subtitleColor = colors.brand,
            trailing = {
                FinsayBadgePill(
                    text = Localization.categoriesCount(categories.size, lang),
                    tone = FinsayBadgeTone.NEUTRAL
                )
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        val activeCategories = categories
            .filter { (categorySpendMap[it] ?: 0.0) > 0.01 || it.monthlyBudget > 0.01 }
            .sortedWith(
                compareByDescending<ExpenseCategory> { cat ->
                    val spent = categorySpendMap[cat] ?: 0.0
                    val budget = cat.monthlyBudget * budgetMultiplier
                    if (budget > 0.0) spent / budget else 0.0
                }.thenByDescending { categorySpendMap[it] ?: 0.0 }
            )
        val displayedCats = if (activeCategories.isNotEmpty()) {
            activeCategories
        } else {
            categories.sortedWith(
                compareByDescending<ExpenseCategory> { cat ->
                    val spent = categorySpendMap[cat] ?: 0.0
                    val budget = cat.monthlyBudget * budgetMultiplier
                    if (budget > 0.0) spent / budget else 0.0
                }.thenByDescending { categorySpendMap[it] ?: 0.0 }
            ).take(6)
        }

        if (displayedCats.isEmpty()) {
            Text(
                text = Localization.tr(lang, "No expenses recorded for this period.", "Δεν υπάρχουν καταγεγραμμένα έξοδα για αυτή την περίοδο."),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                displayedCats.forEach { cat ->
                    val spent = categorySpendMap[cat] ?: 0.0
                    val budget = cat.monthlyBudget * budgetMultiplier
                    val ratio = if (budget > 0) spent / budget else 0.0
                    val progress by animateFloatAsState(
                        targetValue = ratio.toFloat().coerceIn(0f, 1f),
                        animationSpec = FinsayMotion.ProgressSpec,
                        label = "cat_budget_progress_${cat.id}"
                    )

                    val isExact = budget > 0 && (kotlin.math.abs(spent - budget) < 0.05 || (ratio >= 0.999 && ratio <= 1.001))
                    val isExceeded = budget > 0 && spent > budget + 0.05
                    val isWarning = budget > 0 && !isExact && !isExceeded && ratio >= 0.75

                    val barColor = when {
                        isExceeded -> colors.expense
                        isWarning -> colors.warning
                        else -> colors.brand
                    }
                    val badgeTone = when {
                        isExceeded -> FinsayBadgeTone.EXPENSE
                        isWarning -> FinsayBadgeTone.WARNING
                        else -> FinsayBadgeTone.BRAND
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onDrillDownToHome(
                                    HomeDrillDownRequest(
                                        periodKey = activeDrillDownPeriodKey,
                                        typeFilter = "EXPENSE",
                                        categoryId = cat.id
                                    )
                                )
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(cat.colorHex).copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = CategoryIconHelper.getIcon(cat.iconKey),
                                        contentDescription = null,
                                        tint = Color(cat.colorHex),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = Localization.translateCategory(cat.name, lang),
                                    style = FinsayTextStyles.rowTitle,
                                    fontSize = 13.5.sp,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (budget > 0) {
                                    val budgetFormatted = if (budget % 1.0 == 0.0) "${String.format(Locale.US, "%.0f", budget)}$currencySymbol" else "${String.format(Locale.US, "%.2f", budget)}$currencySymbol"
                                    Text(
                                        text = "${String.format(Locale.US, "%.2f", spent)}$currencySymbol / $budgetFormatted",
                                        style = FinsayTextStyles.compactAmount.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = colors.textSecondary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    FinsayBadgePill(
                                        text = "${(ratio * 100).toInt()}%",
                                        tone = badgeTone
                                    )
                                } else {
                                    FinsayAmountText(
                                        amount = spent,
                                        currencySymbol = currencySymbol,
                                        style = FinsayTextStyles.compactAmount,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }

                        if (budget > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = barColor,
                                trackColor = colors.elevatedSurface,
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AnalyticsSavingsGoalsCard(
    savingsGoals: List<SavingsGoal>,
    periodExpenses: List<Expense>,
    categories: List<ExpenseCategory>,
    activeDrillDownPeriodKey: String,
    lang: Localization.Language,
    onOpenSavingsGoals: () -> Unit,
    onDrillDownToHome: (HomeDrillDownRequest) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current
    val savingsCategory = SavingsGoalExpenseLinkHelper.findSavingsCategory(categories)
    val periodGoalDeposits = periodExpenses.filter { exp ->
        SavingsGoalExpenseLinkHelper.isGoalDepositExpense(exp) ||
            (savingsCategory != null && exp.categoryId == savingsCategory.id)
    }
    val periodDepositedTotal = periodGoalDeposits.sumOf { it.amount }
    val totalSavedAcrossGoals = savingsGoals.sumOf { it.currentAmount.coerceAtLeast(0.0) }
    val totalTargetAcrossGoals = savingsGoals.sumOf { it.targetAmount.coerceAtLeast(0.0) }

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.testTag("analytics_savings_goals_card")
    ) {
        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsSavingsTarget,
            iconTint = colors.brand,
            iconContainerColor = colors.brandSoft,
            title = Localization.tr(lang, "Savings Goals", "Στόχοι Αποταμίευσης"),
            subtitle = if (totalTargetAcrossGoals > 0.0) {
                "${String.format(Locale.US, "%.0f", totalSavedAcrossGoals)}$currencySymbol / ${String.format(Locale.US, "%.0f", totalTargetAcrossGoals)}$currencySymbol"
            } else null,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { onOpenSavingsGoals() }
                .padding(vertical = 2.dp),
            trailing = {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.brandSoft,
            border = BorderStroke(1.dp, colors.brand.copy(alpha = 0.2f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = periodDepositedTotal > 0.0) {
                    onDrillDownToHome(
                        HomeDrillDownRequest(
                            periodKey = activeDrillDownPeriodKey,
                            typeFilter = "EXPENSE",
                            categoryId = savingsCategory?.id
                        )
                    )
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Localization.tr(lang, "Deposits to goals (period)", "Καταθέσεις σε στόχους (περίοδος)"),
                        style = MaterialTheme.typography.labelLarge,
                        fontSize = 13.sp,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (periodGoalDeposits.isNotEmpty()) {
                            Localization.trFormat(lang, "%1\$d deposits", "%1\$d καταθέσεις", periodGoalDeposits.size)
                        } else {
                            Localization.tr(lang, "No deposits", "Καμία κατάθεση")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FinsayAmountText(
                    amount = periodDepositedTotal,
                    currencySymbol = currencySymbol,
                    style = FinsayTextStyles.rowAmount,
                    color = colors.brand
                )
            }
        }

        if (savingsGoals.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                savingsGoals.forEach { goal ->
                    val target = goal.targetAmount.coerceAtLeast(0.0)
                    val saved = goal.currentAmount.coerceAtLeast(0.0)
                    val ratio = if (target > 0.0) (saved / target).toFloat().coerceIn(0f, 1f) else 0f
                    val animatedRatio by animateFloatAsState(
                        targetValue = ratio,
                        animationSpec = FinsayMotion.ProgressSpec,
                        label = "goal_progress_${goal.id}"
                    )
                    val pct = (ratio * 100f).toInt().coerceIn(0, 100)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenSavingsGoals() }
                            .padding(vertical = 3.dp, horizontal = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = goal.title,
                                style = FinsayTextStyles.rowTitle,
                                fontSize = 13.5.sp,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${String.format(Locale.US, "%.0f", saved)}$currencySymbol / ${String.format(Locale.US, "%.0f", target)}$currencySymbol ($pct%)",
                                style = FinsayTextStyles.compactAmount.copy(fontSize = 12.sp),
                                color = colors.brand
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { animatedRatio },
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
            }
        }
    }
}
