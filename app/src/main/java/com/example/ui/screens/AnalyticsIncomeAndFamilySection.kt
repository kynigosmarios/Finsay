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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.ui.components.FinsayAmountText
import com.example.ui.components.FinsayBadgePill
import com.example.ui.components.FinsayBadgeTone
import com.example.ui.components.FinsayCard
import com.example.ui.components.FinsayCustomIcons
import com.example.ui.components.FinsayInsetDivider
import com.example.ui.components.FinsayMotion
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.AnalyticsSpecialFilter
import com.example.util.HomeDrillDownRequest
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnalyticsFamilyIncomeCard(
    periodIncomes: List<Income>,
    members: List<FamilyMember>,
    memberIncomeMap: Map<FamilyMember, Double>,
    unassignedMemberIncomes: Double,
    categoryIncomeMap: List<Pair<String, Double>>,
    totalIncome: Double,
    chartTypeIncome: Int,
    activeDrillDownPeriodKey: String,
    appLanguage: String,
    lang: Localization.Language,
    onSelectChartTypeIncome: (Int) -> Unit,
    onDrillDownToHome: (HomeDrillDownRequest) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp)
    ) {
        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsIncomeGrowth,
            iconTint = colors.income,
            iconContainerColor = colors.incomeSoft,
            title = Localization.familyIncome(lang),
            trailing = {
                ChartTypeToggle(
                    selectedType = chartTypeIncome,
                    onSelectType = onSelectChartTypeIncome,
                    activeColor = colors.income,
                    appLanguage = appLanguage
                )
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (periodIncomes.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.elevatedSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = Localization.noIncomesYet(lang),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            val safeTotalIncome = totalIncome.coerceAtLeast(1.0)

            AnimatedContent(
                targetState = chartTypeIncome,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                label = "income_chart_type"
            ) { activeChartType ->
                if (activeChartType == 1) {
                    val incomeSlices = members.mapNotNull { m ->
                        val inc = memberIncomeMap[m] ?: 0.0
                        if (inc > 0.001) {
                            PieChartSlice(
                                label = m.name,
                                value = inc,
                                color = Color(m.avatarColorHex),
                                onClick = {
                                    onDrillDownToHome(
                                        HomeDrillDownRequest(
                                            periodKey = activeDrillDownPeriodKey,
                                            typeFilter = "INCOME",
                                            memberId = m.id,
                                            specialFilter = AnalyticsSpecialFilter(
                                                badgeLabel = "${Localization.income(lang)}: ${m.name}",
                                                exactMemberId = m.id
                                            )
                                        )
                                    )
                                }
                            )
                        } else null
                    } + if (unassignedMemberIncomes > 0.001) {
                        listOf(
                            PieChartSlice(
                                label = Localization.commonOther(lang),
                                value = unassignedMemberIncomes,
                                color = colors.income,
                                onClick = {
                                    onDrillDownToHome(
                                        HomeDrillDownRequest(
                                            periodKey = activeDrillDownPeriodKey,
                                            typeFilter = "INCOME",
                                            memberId = -1L,
                                            specialFilter = AnalyticsSpecialFilter(
                                                badgeLabel = Localization.commonOtherIncome(lang),
                                                exactMemberId = -1L
                                            )
                                        )
                                    )
                                }
                            )
                        )
                    } else emptyList()

                    PieChartView(
                        slices = incomeSlices,
                        totalAmount = totalIncome,
                        appLanguage = appLanguage
                    )
                } else {
                    val maxIncome = (memberIncomeMap.values + unassignedMemberIncomes).maxOrNull()?.coerceAtLeast(1.0) ?: 1.0

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        members.forEach { member ->
                            val inc = memberIncomeMap[member] ?: 0.0
                            val percent = ((inc / safeTotalIncome) * 100).toInt()
                            val progress by animateFloatAsState(
                                targetValue = (inc / maxIncome).toFloat().coerceIn(0f, 1f),
                                animationSpec = FinsayMotion.ProgressSpec,
                                label = "income_progress_${member.id}"
                            )
                            val avatarColor = Color(member.avatarColorHex)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onDrillDownToHome(
                                            HomeDrillDownRequest(
                                                periodKey = activeDrillDownPeriodKey,
                                                typeFilter = "INCOME",
                                                memberId = member.id,
                                                specialFilter = AnalyticsSpecialFilter(
                                                    badgeLabel = "${Localization.income(lang)}: ${member.name}",
                                                    exactMemberId = member.id
                                                )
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
                                            Text(
                                                text = member.name,
                                                style = FinsayTextStyles.rowTitle,
                                                fontSize = 14.sp,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${Localization.translateRole(member.role, lang)} • $percent%",
                                                style = FinsayTextStyles.rowSubtitle.copy(
                                                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                                ),
                                                fontSize = 11.5.sp,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }

                                    FinsayAmountText(
                                        amount = inc,
                                        currencySymbol = currencySymbol,
                                        prefix = "+",
                                        style = FinsayTextStyles.rowAmount.copy(fontSize = 14.5.sp),
                                        color = if (inc > 0) colors.income else colors.textTertiary
                                    )
                                }

                                Spacer(modifier = Modifier.height(7.dp))

                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape),
                                    color = if (inc > 0) avatarColor else Color.Transparent,
                                    trackColor = colors.elevatedSurface,
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }

                        if (unassignedMemberIncomes > 0.01) {
                            val unassignedPct = ((unassignedMemberIncomes / safeTotalIncome) * 100).toInt()
                            val unassignedProgress by animateFloatAsState(
                                targetValue = (unassignedMemberIncomes / maxIncome).toFloat().coerceIn(0f, 1f),
                                animationSpec = FinsayMotion.ProgressSpec,
                                label = "income_progress_unassigned"
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onDrillDownToHome(
                                            HomeDrillDownRequest(
                                                periodKey = activeDrillDownPeriodKey,
                                                typeFilter = "INCOME",
                                                memberId = -1L,
                                                specialFilter = AnalyticsSpecialFilter(
                                                    badgeLabel = Localization.commonOtherIncome(lang),
                                                    exactMemberId = -1L
                                                )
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
                                                .background(colors.income),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.Person,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = Localization.commonOtherIncome(lang),
                                                style = FinsayTextStyles.rowTitle,
                                                fontSize = 14.sp,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = "$unassignedPct%",
                                                style = FinsayTextStyles.rowSubtitle.copy(
                                                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                                ),
                                                fontSize = 11.5.sp,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }

                                    FinsayAmountText(
                                        amount = unassignedMemberIncomes,
                                        currencySymbol = currencySymbol,
                                        prefix = "+",
                                        style = FinsayTextStyles.rowAmount.copy(fontSize = 14.5.sp),
                                        color = colors.income
                                    )
                                }

                                Spacer(modifier = Modifier.height(7.dp))

                                LinearProgressIndicator(
                                    progress = { unassignedProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape),
                                    color = colors.income,
                                    trackColor = colors.elevatedSurface,
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }

            if (categoryIncomeMap.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                FinsayInsetDivider()
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = Localization.incomeSourcesByCategory(lang),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )

                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categoryIncomeMap.forEach { (catName, amount) ->
                        val catPct = ((amount / safeTotalIncome) * 100).toInt()
                        Surface(
                            shape = CircleShape,
                            color = colors.incomeSoft,
                            border = BorderStroke(1.dp, colors.income.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    onDrillDownToHome(
                                        HomeDrillDownRequest(
                                            periodKey = activeDrillDownPeriodKey,
                                            typeFilter = "INCOME",
                                            specialFilter = AnalyticsSpecialFilter(
                                                badgeLabel = "${Localization.income(lang)}: ${Localization.translateCategory(catName, lang)}",
                                                incomeCategory = catName
                                            )
                                        )
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Localization.translateCategory(catName, lang),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "+${String.format(Locale.US, "%.2f", amount)}$currencySymbol ($catPct%)",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.income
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
internal fun AnalyticsMemberDeficitAlertCard(
    membersWithDeficit: List<Triple<FamilyMember, Double, Double>>,
    lang: Localization.Language
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        borderColor = colors.expense.copy(alpha = 0.35f),
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.testTag("members_deficit_alert_card")
    ) {
        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsDeficitAlert,
            iconTint = colors.expense,
            iconContainerColor = colors.expenseSoft,
            title = Localization.memberIncomeDeficitTitle(lang)
        )

        Spacer(modifier = Modifier.height(14.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            membersWithDeficit.forEach { (m, paid, income) ->
                val deficit = paid - income
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.expenseSoft,
                    border = BorderStroke(1.dp, colors.expense.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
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
                                    .background(Color(m.avatarColorHex)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = m.name.take(1).uppercase(),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = m.name,
                                    style = FinsayTextStyles.rowTitle,
                                    fontSize = 14.sp,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Localization.incomes(lang)}: ${String.format(Locale.US, "%.1f", income)}$currencySymbol • ${Localization.expenses(lang)}: ${String.format(Locale.US, "%.1f", paid)}$currencySymbol",
                                    style = FinsayTextStyles.rowSubtitle.copy(
                                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                    ),
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = colors.expense
                        ) {
                            Text(
                                text = "-${String.format(Locale.US, "%.2f", deficit)} $currencySymbol",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                ),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AnalyticsFamilyVsKidsCard(
    parentsTotalSpend: Double,
    kidsSpend: Double,
    totalSpend: Double,
    chartTypeFamily: Int,
    activeDrillDownPeriodKey: String,
    appLanguage: String,
    lang: Localization.Language,
    onSelectChartTypeFamily: (Int) -> Unit,
    onDrillDownToHome: (HomeDrillDownRequest) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp)
    ) {
        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsFamilySplit,
            iconTint = colors.info,
            iconContainerColor = colors.infoSoft,
            title = Localization.expenseDistribution(lang),
            trailing = {
                ChartTypeToggle(
                    selectedType = chartTypeFamily,
                    onSelectType = onSelectChartTypeFamily,
                    activeColor = colors.brand,
                    appLanguage = appLanguage
                )
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        val safeTotal = totalSpend.coerceAtLeast(1.0)
        val parentsPercent = ((parentsTotalSpend / safeTotal) * 100).toInt()
        val kidsPercent = ((kidsSpend / safeTotal) * 100).toInt()

        AnimatedContent(
            targetState = chartTypeFamily,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
            label = "family_chart_type"
        ) { activeFamilyChart ->
            if (activeFamilyChart == 1) {
                PieChartView(
                    slices = listOf(
                        PieChartSlice(
                            label = Localization.parents(lang),
                            value = parentsTotalSpend,
                            color = colors.info,
                            onClick = {
                                onDrillDownToHome(
                                    HomeDrillDownRequest(
                                        periodKey = activeDrillDownPeriodKey,
                                        typeFilter = "EXPENSE",
                                        specialFilter = AnalyticsSpecialFilter(
                                            badgeLabel = Localization.parents(lang),
                                            roleGroupFilter = "PARENTS"
                                        )
                                    )
                                )
                            }
                        ),
                        PieChartSlice(
                            label = Localization.children(lang),
                            value = kidsSpend,
                            color = colors.income,
                            onClick = {
                                onDrillDownToHome(
                                    HomeDrillDownRequest(
                                        periodKey = activeDrillDownPeriodKey,
                                        typeFilter = "EXPENSE",
                                        specialFilter = AnalyticsSpecialFilter(
                                            badgeLabel = Localization.children(lang),
                                            roleGroupFilter = "KIDS"
                                        )
                                    )
                                )
                            }
                        )
                    ),
                    totalAmount = totalSpend,
                    appLanguage = appLanguage
                )
            } else {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(colors.elevatedSurface)
                    ) {
                        if (parentsTotalSpend > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(parentsTotalSpend.toFloat().coerceAtLeast(0.001f))
                                    .fillMaxSize()
                                    .background(colors.info)
                                    .clickable {
                                        onDrillDownToHome(
                                            HomeDrillDownRequest(
                                                periodKey = activeDrillDownPeriodKey,
                                                typeFilter = "EXPENSE",
                                                specialFilter = AnalyticsSpecialFilter(
                                                    badgeLabel = Localization.parents(lang),
                                                    roleGroupFilter = "PARENTS"
                                                )
                                            )
                                        )
                                    }
                            )
                        }
                        if (kidsSpend > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(kidsSpend.toFloat().coerceAtLeast(0.001f))
                                    .fillMaxSize()
                                    .background(colors.income)
                                    .clickable {
                                        onDrillDownToHome(
                                            HomeDrillDownRequest(
                                                periodKey = activeDrillDownPeriodKey,
                                                typeFilter = "EXPENSE",
                                                specialFilter = AnalyticsSpecialFilter(
                                                    badgeLabel = Localization.children(lang),
                                                    roleGroupFilter = "KIDS"
                                                )
                                            )
                                        )
                                    }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.elevatedSurface,
                            border = BorderStroke(1.dp, colors.hairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onDrillDownToHome(
                                        HomeDrillDownRequest(
                                            periodKey = activeDrillDownPeriodKey,
                                            typeFilter = "EXPENSE",
                                            specialFilter = AnalyticsSpecialFilter(
                                                badgeLabel = Localization.parents(lang),
                                                roleGroupFilter = "PARENTS"
                                            )
                                        )
                                    )
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(colors.info))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${Localization.parents(lang)} ($parentsPercent%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                FinsayAmountText(
                                    amount = parentsTotalSpend,
                                    currencySymbol = currencySymbol,
                                    style = FinsayTextStyles.rowAmount,
                                    color = colors.info
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.elevatedSurface,
                            border = BorderStroke(1.dp, colors.hairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onDrillDownToHome(
                                        HomeDrillDownRequest(
                                            periodKey = activeDrillDownPeriodKey,
                                            typeFilter = "EXPENSE",
                                            specialFilter = AnalyticsSpecialFilter(
                                                badgeLabel = Localization.children(lang),
                                                roleGroupFilter = "KIDS"
                                            )
                                        )
                                    )
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(colors.income))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${Localization.children(lang)} ($kidsPercent%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                FinsayAmountText(
                                    amount = kidsSpend,
                                    currencySymbol = currencySymbol,
                                    style = FinsayTextStyles.rowAmount,
                                    color = colors.income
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
internal fun AnalyticsParentsForKidsCard(
    kidsMembers: List<FamilyMember>,
    individualSpendMap: Map<FamilyMember, Double>,
    kidsSpend: Double,
    activeDrillDownPeriodKey: String,
    lang: Localization.Language,
    onDrillDownToHome: (HomeDrillDownRequest) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val currencySymbol = LocalCurrencySymbol.current

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.testTag("kids_spending_highlight_card")
    ) {
        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsKidsCare,
            iconTint = colors.info,
            iconContainerColor = colors.infoSoft,
            title = Localization.tr(lang, "Parents' Expenses for Children", "Έξοδα Γονέων για τα Παιδιά"),
            trailing = {
                FinsayBadgePill(
                    text = "${String.format(Locale.US, "%.2f", kidsSpend)} $currencySymbol",
                    tone = FinsayBadgeTone.INFO
                )
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (kidsMembers.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.elevatedSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = Localization.noKidsRegisteredHint(lang),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                kidsMembers.forEach { kid ->
                    val kidSpend = individualSpendMap[kid] ?: 0.0
                    val kidPercent = if (kidsSpend > 0) (kidSpend / kidsSpend).toFloat().coerceIn(0f, 1f) else 0f
                    val kidColor = Color(kid.avatarColorHex)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.subtleSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                onDrillDownToHome(
                                    HomeDrillDownRequest(
                                        periodKey = activeDrillDownPeriodKey,
                                        typeFilter = "EXPENSE",
                                        memberId = kid.id,
                                        specialFilter = AnalyticsSpecialFilter(
                                            badgeLabel = kid.name,
                                            exactMemberId = kid.id
                                        )
                                    )
                                )
                            }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(kidColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = kid.name.take(1).uppercase(),
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = kid.name,
                                            style = FinsayTextStyles.rowTitle,
                                            fontSize = 14.sp,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.VerifiedUser,
                                                contentDescription = null,
                                                tint = colors.brand,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = Localization.tr(lang, "100% Covered by parents", "100% Κάλυψη από γονείς"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.brand
                                            )
                                        }
                                    }
                                }

                                FinsayAmountText(
                                    amount = kidSpend,
                                    currencySymbol = currencySymbol,
                                    style = FinsayTextStyles.rowAmount,
                                    color = colors.textPrimary
                                )
                            }

                            if (kidsSpend > 0) {
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { kidPercent },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape),
                                    color = kidColor,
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
