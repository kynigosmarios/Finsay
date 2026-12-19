package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SavingsGoal
import com.example.data.entity.excludingSettlements
import com.example.data.entity.getPayerShares
import com.example.ui.components.BudgetAlertsCard
import com.example.ui.components.CashflowCalendarCard
import com.example.ui.components.CategoryReturnsCard
import com.example.ui.components.FinancialRadarCard
import com.example.ui.components.FinsayPulseBannerCard
import com.example.ui.components.SavingsImpactPulseCard
import com.example.ui.components.calculateCategoryBudgetStatuses
import com.example.ui.theme.finsayColors
import com.example.util.AnalyticsExpenseFilterHelper
import com.example.util.AnalyticsSpecialFilter
import com.example.util.CategoryReturnHelper
import com.example.util.ExpenseSplitRulesHelper
import com.example.util.GreekVoiceParser
import com.example.util.HomeDrillDownRequest
import com.example.util.HouseholdSplitConfig
import com.example.util.Localization
import com.example.util.MonthlyPulseHelper
import com.example.util.SavingsGoalExpenseLinkHelper
import com.example.util.SavingsImpactHelper
import com.example.util.SettleUpCalculator
import com.example.util.SubscriptionAndAnomalyRadarHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private data class SpendCalculationResult(
    val individualSpendMap: Map<FamilyMember, Double>,
    val commonHouseholdSpend: Double,
    val directParentsSpend: Double,
    val kidsSpend: Double,
    val payerSpendMap: Map<FamilyMember, Double>,
    val memberSpendMap: Map<FamilyMember, Double>
)

@Composable
fun AnalyticsScreen(
    expenses: List<Expense>,
    incomes: List<Income> = emptyList(),
    categories: List<ExpenseCategory>,
    members: List<FamilyMember>,
    recurringExpenses: List<RecurringExpense> = emptyList(),
    savingsGoals: List<SavingsGoal> = emptyList(),
    appLanguage: String = "EN",
    isPro: Boolean = false,
    canManageStructure: Boolean = true,
    splitConfig: HouseholdSplitConfig? = null,
    onShowPremiumPaywall: (String) -> Unit = {},
    onExportReport: () -> Unit = {},
    onManageCategories: () -> Unit = {},
    onOpenSavingsGoals: () -> Unit = {},
    onDrillDownToHome: (HomeDrillDownRequest) -> Unit = {},
    onSettleTransfer: (FamilyMember, FamilyMember, Double, Long) -> Unit = { _, _, _, _ -> },
    initialFilterScope: String = "MONTH",
    initialPeriodKey: String = "CURRENT_MONTH",
    initialYearKey: String? = null,
    initialSplitMode: Int = 0,
    onAnalyticsStateChange: (filterScope: String, periodKey: String, yearKey: String, splitMode: Int) -> Unit = { _, _, _, _ -> },
    householdName: String = "",
    currencyCode: String = "EUR",
    dismissedRadarKeys: Set<String> = emptySet(),
    onDismissRadarInsight: (String) -> Unit = {},
    onConvertRadarToRecurring: (SubscriptionAndAnomalyRadarHelper.HiddenSubscriptionCandidate) -> Unit = {},
    onMarkRadarSubscriptionCanceled: (SubscriptionAndAnomalyRadarHelper.HiddenSubscriptionCandidate) -> Unit = {},
    canceledSubscriptions: List<SavingsImpactHelper.CanceledSubscriptionEntry> = emptyList(),
    lockedSurplusWeekKeys: Set<String> = emptySet(),
    onboardingMonthlyBudgetBaseline: Double = 0.0,
    onLockWeeklySurplusToGoal: (SavingsGoal, Double, String) -> Unit = { _, _, _ -> },
    previousMonthPulse: MonthlyPulseHelper.MonthlyPulseSummary? = null,
    onOpenMonthlyPulse: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    requestedCategoryName: String? = null,
    onRequestedCategoryHandled: () -> Unit = {},
    onSelectedCategoryChange: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val context = LocalContext.current
    var splitMode by remember { mutableIntStateOf(initialSplitMode) }
    var chartTypeFamily by remember { mutableIntStateOf(0) }
    var chartTypeMembers by remember { mutableIntStateOf(0) }
    var chartTypeIncome by remember { mutableIntStateOf(0) }

    val filterScope = initialFilterScope

    val currentMonthKey = remember { SimpleDateFormat("yyyy-MM", Locale.ROOT).format(Date()) }
    val currentMonthLabel = remember(lang) {
        val cal = Calendar.getInstance()
        SimpleDateFormat("LLLL yyyy", Localization.getDateLocale(lang)).format(cal.time).replaceFirstChar { it.uppercase() }
    }

    val availableMonths = remember(expenses, incomes) {
        val set = linkedSetOf<String>()
        set.add(currentMonthKey)
        val fmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
        expenses.forEach { exp -> set.add(fmt.format(Date(exp.timestamp))) }
        incomes.forEach { inc -> set.add(fmt.format(Date(inc.timestamp))) }
        set.toList().sortedDescending()
    }

    val currentYearKey = remember { SimpleDateFormat("yyyy", Locale.ROOT).format(Date()) }
    val availableYears = remember(expenses, incomes) {
        val set = linkedSetOf<String>()
        set.add(currentYearKey)
        val fmt = SimpleDateFormat("yyyy", Locale.ROOT)
        expenses.forEach { exp -> set.add(fmt.format(Date(exp.timestamp))) }
        incomes.forEach { inc -> set.add(fmt.format(Date(inc.timestamp))) }
        set.toList().sortedDescending()
    }

    val selectedPeriodKey = initialPeriodKey
    val selectedYearKey = initialYearKey ?: currentYearKey

    val activeDrillDownPeriodKey = when (filterScope) {
        "ALL" -> "ALL"
        "YEAR" -> "YEAR:$selectedYearKey"
        else -> if (selectedPeriodKey == "CURRENT_MONTH") currentMonthKey else selectedPeriodKey
    }

    LaunchedEffect(filterScope, selectedPeriodKey, selectedYearKey, splitMode) {
        onAnalyticsStateChange(filterScope, selectedPeriodKey, selectedYearKey, splitMode)
    }

    val getMonthLabel: (String) -> String = remember(lang) {
        val parseFmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
        val displayFmt = SimpleDateFormat("LLLL yyyy", Localization.getDateLocale(lang))
        val cache = HashMap<String, String>()
        val resolver: (String) -> String = { key ->
            cache.getOrPut(key) {
                try {
                    val date = parseFmt.parse(key) ?: Date()
                    displayFmt.format(date).replaceFirstChar { it.uppercase() }
                } catch (_: Exception) {
                    key
                }
            }
        }
        resolver
    }

    val activePeriodDisplay = remember(
        filterScope,
        selectedPeriodKey,
        selectedYearKey,
        currentMonthKey,
        currentMonthLabel,
        lang,
        getMonthLabel
    ) {
        when (filterScope) {
            "ALL" -> Localization.allMonthsCombined(lang)
            "YEAR" -> Localization.trFormat(lang, "Year %1\$s", "Έτος %1\$s", selectedYearKey)
            else -> if (selectedPeriodKey == "CURRENT_MONTH" || selectedPeriodKey == currentMonthKey) currentMonthLabel else getMonthLabel(selectedPeriodKey)
        }
    }

    val selectedMonthYearPair = remember(selectedPeriodKey, currentMonthKey) {
        val effKey = if (selectedPeriodKey == "CURRENT_MONTH") currentMonthKey else selectedPeriodKey
        val parts = effKey.split("-")
        val nowCal = Calendar.getInstance()
        val year = parts.getOrNull(0)?.toIntOrNull() ?: nowCal.get(Calendar.YEAR)
        val monthOneBased = parts.getOrNull(1)?.toIntOrNull() ?: (nowCal.get(Calendar.MONTH) + 1)
        Pair(year, (monthOneBased - 1).coerceIn(0, 11))
    }

    val settlePeriodTimestamp = remember(filterScope, selectedPeriodKey, selectedYearKey, currentMonthKey, currentYearKey) {
        val now = System.currentTimeMillis()
        when (filterScope) {
            "MONTH" -> {
                val effKey = if (selectedPeriodKey == "CURRENT_MONTH") currentMonthKey else selectedPeriodKey
                if (effKey == currentMonthKey) now
                else {
                    try {
                        val cal = Calendar.getInstance()
                        cal.time = SimpleDateFormat("yyyy-MM", Locale.ROOT).parse(effKey) ?: Date(now)
                        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                        cal.set(Calendar.HOUR_OF_DAY, 12)
                        cal.set(Calendar.MINUTE, 0)
                        cal.timeInMillis
                    } catch (_: Exception) {
                        now
                    }
                }
            }
            "YEAR" -> {
                if (selectedYearKey == currentYearKey) now
                else {
                    val y = selectedYearKey.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
                    Calendar.getInstance().apply {
                        set(Calendar.YEAR, y)
                        set(Calendar.MONTH, Calendar.DECEMBER)
                        set(Calendar.DAY_OF_MONTH, 31)
                        set(Calendar.HOUR_OF_DAY, 12)
                        set(Calendar.MINUTE, 0)
                    }.timeInMillis
                }
            }
            else -> now
        }
    }

    val periodExpenses = remember(expenses, filterScope, selectedPeriodKey, selectedYearKey) {
        when (filterScope) {
            "ALL" -> expenses
            "YEAR" -> {
                val yearFmt = SimpleDateFormat("yyyy", Locale.ROOT)
                expenses.filter { yearFmt.format(Date(it.timestamp)) == selectedYearKey }
            }
            else -> {
                val effKey = if (selectedPeriodKey == "CURRENT_MONTH") currentMonthKey else selectedPeriodKey
                val monthFmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
                expenses.filter { monthFmt.format(Date(it.timestamp)) == effKey }
            }
        }
    }

    val periodIncomes = remember(incomes, filterScope, selectedPeriodKey, selectedYearKey) {
        when (filterScope) {
            "ALL" -> incomes
            "YEAR" -> {
                val yearFmt = SimpleDateFormat("yyyy", Locale.ROOT)
                incomes.filter { yearFmt.format(Date(it.timestamp)) == selectedYearKey }
            }
            else -> {
                val effKey = if (selectedPeriodKey == "CURRENT_MONTH") currentMonthKey else selectedPeriodKey
                val monthFmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
                incomes.filter { monthFmt.format(Date(it.timestamp)) == effKey }
            }
        }
    }

    val periodRealExpenses = remember(periodExpenses) { periodExpenses.excludingSettlements() }
    val allRealExpenses = remember(expenses) { expenses.excludingSettlements() }
    val radarReport = remember(allRealExpenses, recurringExpenses, dismissedRadarKeys) {
        SubscriptionAndAnomalyRadarHelper.analyze(
            expenses = allRealExpenses,
            activeRecurring = recurringExpenses,
            dismissedKeys = dismissedRadarKeys
        )
    }

    val totalSpend = remember(periodRealExpenses) { periodRealExpenses.sumOf { it.amount } }
    val totalIncome = remember(periodIncomes) { periodIncomes.sumOf { it.amount } }
    val netBalance = totalIncome - totalSpend
    val savingsRate = if (totalIncome > 0) ((netBalance / totalIncome) * 100.0) else 0.0

    val activeRecordedMonthsCount = remember(allRealExpenses, incomes) {
        val fmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
        val recordedMonths = mutableSetOf<String>()
        allRealExpenses.forEach { recordedMonths.add(fmt.format(Date(it.timestamp))) }
        incomes.forEach { recordedMonths.add(fmt.format(Date(it.timestamp))) }
        recordedMonths.size.coerceAtLeast(1)
    }

    val budgetMultiplier = remember(filterScope, activeRecordedMonthsCount) {
        when (filterScope) {
            "YEAR" -> 12
            "ALL" -> activeRecordedMonthsCount
            else -> 1
        }
    }

    val daysInActivePeriod = remember(filterScope, selectedPeriodKey, selectedYearKey, periodRealExpenses) {
        val cal = Calendar.getInstance()
        when (filterScope) {
            "ALL" -> {
                if (periodRealExpenses.isEmpty()) 1 else {
                    val minTs = periodRealExpenses.minOf { it.timestamp }
                    val maxTs = periodRealExpenses.maxOf { it.timestamp }
                    maxOf(1, ((maxTs - minTs) / (1000L * 60 * 60 * 24)).toInt() + 1)
                }
            }
            "YEAR" -> {
                val curYear = SimpleDateFormat("yyyy", Locale.ROOT).format(cal.time)
                if (selectedYearKey == curYear) {
                    maxOf(1, cal.get(Calendar.DAY_OF_YEAR))
                } else {
                    val y = selectedYearKey.toIntOrNull() ?: 2026
                    val isLeap = (y % 4 == 0 && y % 100 != 0) || (y % 400 == 0)
                    if (isLeap) 366 else 365
                }
            }
            else -> {
                if (selectedPeriodKey == "CURRENT_MONTH" || selectedPeriodKey == currentMonthKey) {
                    maxOf(1, cal.get(Calendar.DAY_OF_MONTH))
                } else {
                    try {
                        val date = SimpleDateFormat("yyyy-MM", Locale.ROOT).parse(selectedPeriodKey) ?: Date()
                        cal.time = date
                        cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                    } catch (_: Exception) {
                        30
                    }
                }
            }
        }
    }
    val dailyAverageExpense = if (daysInActivePeriod > 0) totalSpend / daysInActivePeriod else 0.0

    val peakSpendingDayInfo = remember(periodRealExpenses, lang) {
        if (periodRealExpenses.isEmpty()) null else {
            val fmtKey = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val dayMap = periodRealExpenses.groupBy { fmtKey.format(Date(it.timestamp)) }
            val peak = dayMap.maxByOrNull { entry -> entry.value.sumOf { it.amount } }
            peak?.let { entry ->
                val daySum = entry.value.sumOf { it.amount }
                val parsedDate = try { fmtKey.parse(entry.key) ?: Date() } catch (_: Exception) { Date() }
                val disp = SimpleDateFormat("dd MMM", Localization.getDateLocale(lang)).format(parsedDate)
                Triple(entry.key, disp, daySum)
            }
        }
    }

    val memberIncomeMap = remember(members, periodIncomes) {
        members.associateWith { member ->
            periodIncomes.filter { it.memberId == member.id }.sumOf { it.amount }
        }
    }
    val unassignedMemberIncomes = remember(members, periodIncomes) {
        periodIncomes.filter { inc -> members.none { it.id == inc.memberId } }.sumOf { it.amount }
    }

    val categoryIncomeMap = remember(periodIncomes) {
        periodIncomes.groupBy { it.category }
            .mapValues { entry -> entry.value.sumOf { it.amount } }
            .toList()
            .sortedByDescending { it.second }
    }

    val parentsList = remember(members) { members.filter { Localization.canonicalRoleKey(it.role) == "PARENT" } }
    val kidsMembers = remember(members) { members.filter { Localization.canonicalRoleKey(it.role) == "CHILD" } }
    val hasFamilyWithKids = remember(parentsList, kidsMembers) { parentsList.isNotEmpty() && kidsMembers.isNotEmpty() }

    val displayedMembers = remember(splitMode, hasFamilyWithKids, members, parentsList, kidsMembers) {
        when {
            splitMode == 3 -> members
            splitMode == 1 && hasFamilyWithKids -> parentsList
            splitMode == 2 && hasFamilyWithKids -> kidsMembers
            else -> members
        }
    }

    val (individualSpendMap, commonHouseholdSpend, directParentsSpend, kidsSpend, payerSpendMap, memberSpendMap) = remember(
        periodRealExpenses, members, displayedMembers, splitMode, hasFamilyWithKids, parentsList, splitConfig
    ) {
        val indSpendMap = members.associateWith { 0.0 }.toMutableMap()
        val proportionalCommonByMember = members.associateWith { 0.0 }.toMutableMap()
        var commonSpend = 0.0
        val hasCustomSplitRules = splitConfig?.hasAnyCustomRules() == true

        val memberById = members.associateBy { it.id }

        periodRealExpenses.forEach { exp ->
            val assigned = AnalyticsExpenseFilterHelper.resolveMembersForExpense(exp, members)
            if (assigned.isEmpty()) {
                commonSpend += exp.amount
                if (hasCustomSplitRules) {
                    val monthKey = ExpenseSplitRulesHelper.monthKeyForTimestamp(exp.timestamp)
                    val hasRuleForMonth = ExpenseSplitRulesHelper.resolveEffectivePercentagesForMonth(splitConfig, monthKey) != null
                    if (hasRuleForMonth) {
                        val allocated = ExpenseSplitRulesHelper.allocateCommonExpense(
                            amount = exp.amount,
                            timestampMillis = exp.timestamp,
                            activeMembers = members,
                            splitConfig = splitConfig
                        )
                        allocated.forEach { (memberId, share) ->
                            val member = memberById[memberId] ?: return@forEach
                            proportionalCommonByMember[member] = (proportionalCommonByMember[member] ?: 0.0) + share
                        }
                    } else if (hasFamilyWithKids && parentsList.isNotEmpty()) {
                        val perParent = exp.amount / parentsList.size
                        parentsList.forEach { p ->
                            proportionalCommonByMember[p] = (proportionalCommonByMember[p] ?: 0.0) + perParent
                        }
                    } else if (members.isNotEmpty()) {
                        val perMember = exp.amount / members.size
                        members.forEach { m ->
                            proportionalCommonByMember[m] = (proportionalCommonByMember[m] ?: 0.0) + perMember
                        }
                    }
                }
            } else {
                val perPerson = exp.amount / assigned.size
                assigned.forEach { m ->
                    indSpendMap[m] = (indSpendMap[m] ?: 0.0) + perPerson
                }
            }
        }

        var dirParents = 0.0
        var kSpend = 0.0
        members.forEach { m ->
            val spend = indSpendMap[m] ?: 0.0
            if (Localization.canonicalRoleKey(m.role) == "CHILD") {
                kSpend += spend
            } else {
                dirParents += spend
            }
        }

        val pSpendMap = members.associateWith { 0.0 }.toMutableMap()
        periodRealExpenses.forEach { exp ->
            val shares = exp.getPayerShares(members)
            shares.forEach { share ->
                val payer = members.find { it.id == share.memberId }
                    ?: members.find { it.name.equals(share.memberName, ignoreCase = true) }
                    ?: members.firstOrNull { Localization.canonicalRoleKey(it.role) == "PARENT" }
                    ?: members.firstOrNull()
                if (payer != null) {
                    pSpendMap[payer] = (pSpendMap[payer] ?: 0.0) + share.amount
                }
            }
        }

        val mSpendMap = displayedMembers.associateWith { member ->
            if (splitMode == 3) {
                pSpendMap[member] ?: 0.0
            } else {
                val ind = indSpendMap[member] ?: 0.0
                val comShare = when {
                    splitMode == 2 -> 0.0
                    hasCustomSplitRules -> proportionalCommonByMember[member] ?: 0.0
                    hasFamilyWithKids -> {
                        if (Localization.canonicalRoleKey(member.role) == "PARENT" && parentsList.isNotEmpty()) {
                            commonSpend / parentsList.size
                        } else if (parentsList.isEmpty() && members.isNotEmpty()) {
                            commonSpend / members.size
                        } else {
                            0.0
                        }
                    }
                    else -> if (members.isNotEmpty()) commonSpend / members.size else 0.0
                }
                ind + comShare
            }
        }

        SpendCalculationResult(indSpendMap, commonSpend, dirParents, kSpend, pSpendMap, mSpendMap)
    }

    val parentsTotalSpend = directParentsSpend + commonHouseholdSpend

    val categorySpendMap = remember(categories, periodRealExpenses) {
        categories.associateWith { cat ->
            val catNorm = GreekVoiceParser.normalizeGreek(cat.name.trim().lowercase())
            periodRealExpenses.filter { exp ->
                exp.categoryId == cat.id ||
                    (exp.categoryName.isNotBlank() && GreekVoiceParser.normalizeGreek(exp.categoryName.trim().lowercase()) == catNorm)
            }.sumOf { it.amount }
        }
    }

    val membersWithDeficit = remember(members, payerSpendMap, memberIncomeMap) {
        members.mapNotNull { m ->
            val paid = payerSpendMap[m] ?: 0.0
            val income = memberIncomeMap[m] ?: 0.0
            val deficit = paid - income
            if (deficit > 0.01 && (paid > 0.0 || income > 0.0)) Triple(m, paid, income) else null
        }
    }

    val hasPeriodGoalDeposits = remember(periodRealExpenses) {
        periodRealExpenses.any { SavingsGoalExpenseLinkHelper.isGoalDepositExpense(it) }
    }

    val (exceededBudgetsCount, warningBudgetsCount, budgetedCategoriesCount) = remember(periodRealExpenses, categories) {
        val statuses = calculateCategoryBudgetStatuses(periodRealExpenses, categories)
        Triple(
            statuses.count { it.isExceeded },
            statuses.count { it.isWarning },
            statuses.size
        )
    }

    val pendingSettleTransfersCount = remember(periodExpenses, members, splitConfig) {
        if (members.size >= 2) {
            SettleUpCalculator.calculate(periodExpenses, members, splitConfig).transfers.size
        } else {
            0
        }
    }

    val activeSpendCategoriesCount = remember(categorySpendMap) {
        categorySpendMap.count { it.value > 0.0 }
    }

    val hubSummary = remember(
        totalIncome,
        totalSpend,
        periodIncomes.size,
        activeSpendCategoriesCount,
        budgetedCategoriesCount,
        exceededBudgetsCount,
        warningBudgetsCount,
        savingsGoals.size,
        members.size,
        membersWithDeficit.size,
        pendingSettleTransfersCount,
        isPro
    ) {
        AnalyticsHubSummary(
            totalIncome = totalIncome,
            totalSpend = totalSpend,
            periodIncomesCount = periodIncomes.size,
            activeSpendCategoriesCount = activeSpendCategoriesCount,
            budgetedCategoriesCount = budgetedCategoriesCount,
            exceededBudgetsCount = exceededBudgetsCount,
            warningBudgetsCount = warningBudgetsCount,
            savingsGoalsCount = savingsGoals.size,
            membersCount = members.size,
            memberDeficitCount = membersWithDeficit.size,
            pendingSettleTransfersCount = pendingSettleTransfersCount,
            isPro = isPro
        )
    }

    var selectedCategoryName by rememberSaveable { mutableStateOf(AnalyticsSectionCategory.OVERVIEW.name) }
    LaunchedEffect(requestedCategoryName) {
        if (!requestedCategoryName.isNullOrBlank()) {
            val target = AnalyticsSectionCategory.entries.find { it.name == requestedCategoryName }
            if (target != null) {
                selectedCategoryName = target.name
            }
            onRequestedCategoryHandled()
        }
    }
    val selectedCategory = remember(selectedCategoryName) {
        AnalyticsSectionCategory.entries.find { it.name == selectedCategoryName }
            ?: AnalyticsSectionCategory.OVERVIEW
    }
    val contentAlpha = remember { Animatable(1f) }
    val colors = MaterialTheme.finsayColors

    val baseMonthlyBudgetForPulse = remember(categories) { categories.sumOf { it.monthlyBudget } }
    val savingsImpactSummary = remember(
        expenses,
        incomes,
        recurringExpenses,
        savingsGoals,
        baseMonthlyBudgetForPulse,
        onboardingMonthlyBudgetBaseline,
        canceledSubscriptions,
        lockedSurplusWeekKeys
    ) {
        SavingsImpactHelper.calculateSummary(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = recurringExpenses,
            savingsGoals = savingsGoals,
            totalMonthlyBudget = if (baseMonthlyBudgetForPulse > 0.0) baseMonthlyBudgetForPulse else onboardingMonthlyBudgetBaseline,
            canceledSubscriptions = canceledSubscriptions,
            lockedWeekKeys = lockedSurplusWeekKeys
        )
    }

    val categoryReturnsReport = remember(periodIncomes, periodRealExpenses, categories) {
        CategoryReturnHelper.calculate(
            periodIncomes = periodIncomes,
            periodExpenses = periodRealExpenses,
            categories = categories
        )
    }

    var previousSelectedCategory by remember { mutableStateOf(selectedCategory) }
    LaunchedEffect(selectedCategory) {
        if (previousSelectedCategory != selectedCategory) {
            previousSelectedCategory = selectedCategory
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.scrollToItem(0)
            }
            contentAlpha.snapTo(0.86f)
            contentAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
            )
        }
    }

    fun selectCategory(target: AnalyticsSectionCategory) {
        if (target.name == selectedCategoryName) return
        selectedCategoryName = target.name
        onSelectedCategoryChange(target.name)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .testTag("analytics_screen")
    ) {
        AnalyticsCategoryTabBar(
            selectedCategory = selectedCategory,
            lang = lang,
            onSelectCategory = ::selectCategory
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
                .graphicsLayer { alpha = contentAlpha.value },
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (selectedCategory) {
                AnalyticsSectionCategory.OVERVIEW -> {
                    item(key = "summary_kpi", contentType = "summary_kpi") {
                        AnalyticsSummaryKpiCard(
                            activePeriodDisplay = activePeriodDisplay,
                            activeDrillDownPeriodKey = activeDrillDownPeriodKey,
                            totalIncome = totalIncome,
                            totalSpend = totalSpend,
                            netBalance = netBalance,
                            savingsRate = savingsRate,
                            periodIncomesCount = periodIncomes.size,
                            periodExpensesCount = periodRealExpenses.size,
                            dailyAverageExpense = dailyAverageExpense,
                            peakSpendingDayInfo = peakSpendingDayInfo,
                            lang = lang,
                            onDrillDownToHome = onDrillDownToHome
                        )
                    }

                    item(key = "income_expense_timeline_chart", contentType = "income_expense_timeline_chart") {
                        AnalyticsIncomeExpenseTimelineCard(
                            allExpenses = allRealExpenses,
                            allIncomes = incomes,
                            topFilterScope = filterScope,
                            topSelectedPeriodKey = selectedPeriodKey,
                            topSelectedYearKey = selectedYearKey,
                            currentMonthKey = currentMonthKey,
                            currentMonthLabel = currentMonthLabel,
                            currentYearKey = currentYearKey,
                            availableMonths = availableMonths,
                            availableYears = availableYears,
                            lang = lang
                        )
                    }

                    item(key = "category_expense_pie_chart", contentType = "category_expense_pie_chart") {
                        AnalyticsCategoryExpensePieCard(
                            allExpenses = allRealExpenses,
                            categories = categories,
                            topFilterScope = filterScope,
                            topSelectedPeriodKey = selectedPeriodKey,
                            topSelectedYearKey = selectedYearKey,
                            currentMonthKey = currentMonthKey,
                            currentMonthLabel = currentMonthLabel,
                            currentYearKey = currentYearKey,
                            availableMonths = availableMonths,
                            availableYears = availableYears,
                            lang = lang,
                            onDrillDownToHome = onDrillDownToHome
                        )
                    }

                    if (filterScope == "MONTH") {
                        item(key = "cashflow_calendar", contentType = "cashflow_calendar") {
                            CashflowCalendarCard(
                                year = selectedMonthYearPair.first,
                                monthZeroIndexed = selectedMonthYearPair.second,
                                expenses = allRealExpenses,
                                incomes = incomes,
                                recurringExpenses = recurringExpenses,
                                lang = lang
                            )
                        }

                        item(key = "month_forecast", contentType = "month_forecast") {
                            AnalyticsMonthForecastCard(
                                allExpenses = allRealExpenses,
                                allIncomes = incomes,
                                recurringExpenses = recurringExpenses,
                                selectedYear = selectedMonthYearPair.first,
                                selectedMonthZeroIndexed = selectedMonthYearPair.second,
                                lang = lang
                            )
                        }
                    }
                }

                AnalyticsSectionCategory.BUDGETS -> {
                    item(key = "budget_alerts", contentType = "budget_alerts") {
                        BudgetAlertsCard(
                            expenses = periodRealExpenses,
                            categories = categories,
                            appLanguage = appLanguage,
                            onManageBudgets = if (canManageStructure) onManageCategories else ({}),
                            onCategoryClick = { cat ->
                                onDrillDownToHome(
                                    HomeDrillDownRequest(
                                        periodKey = currentMonthKey,
                                        typeFilter = "EXPENSE",
                                        categoryId = cat.id
                                    )
                                )
                            }
                        )
                    }

                    item(key = "category_budgets", contentType = "category_budgets") {
                        AnalyticsCategoryBudgetsCard(
                            categories = categories,
                            categorySpendMap = categorySpendMap,
                            budgetMultiplier = budgetMultiplier,
                            filterScope = filterScope,
                            activeDrillDownPeriodKey = activeDrillDownPeriodKey,
                            lang = lang,
                            onDrillDownToHome = onDrillDownToHome
                        )
                    }

                    if (savingsGoals.isNotEmpty() || hasPeriodGoalDeposits) {
                        item(key = "savings_goals", contentType = "savings_goals") {
                            AnalyticsSavingsGoalsCard(
                                savingsGoals = savingsGoals,
                                periodExpenses = periodRealExpenses,
                                categories = categories,
                                activeDrillDownPeriodKey = activeDrillDownPeriodKey,
                                lang = lang,
                                onOpenSavingsGoals = onOpenSavingsGoals,
                                onDrillDownToHome = onDrillDownToHome
                            )
                        }
                    }
                }

                AnalyticsSectionCategory.INCOME -> {
                    item(key = "family_income", contentType = "family_income") {
                        AnalyticsFamilyIncomeCard(
                            periodIncomes = periodIncomes,
                            members = members,
                            memberIncomeMap = memberIncomeMap,
                            unassignedMemberIncomes = unassignedMemberIncomes,
                            categoryIncomeMap = categoryIncomeMap,
                            totalIncome = totalIncome,
                            chartTypeIncome = chartTypeIncome,
                            activeDrillDownPeriodKey = activeDrillDownPeriodKey,
                            appLanguage = appLanguage,
                            lang = lang,
                            onSelectChartTypeIncome = { chartTypeIncome = it },
                            onDrillDownToHome = onDrillDownToHome
                        )
                    }

                    item(key = "income_category_returns", contentType = "category_returns") {
                        CategoryReturnsCard(
                            report = categoryReturnsReport,
                            lang = lang,
                            showOverallSummary = false,
                            testTagName = "income_category_returns_card"
                        )
                    }

                    if (membersWithDeficit.isNotEmpty()) {
                        item(key = "member_deficit_alert_income", contentType = "member_deficit_alert") {
                            AnalyticsMemberDeficitAlertCard(
                                membersWithDeficit = membersWithDeficit,
                                lang = lang
                            )
                        }
                    }
                }

                AnalyticsSectionCategory.MEMBERS -> {
                    if (membersWithDeficit.isNotEmpty()) {
                        item(key = "member_deficit_alert", contentType = "member_deficit_alert") {
                            AnalyticsMemberDeficitAlertCard(
                                membersWithDeficit = membersWithDeficit,
                                lang = lang
                            )
                        }
                    }

                    item(key = "members_breakdown", contentType = "members_breakdown") {
                        AnalyticsMembersBreakdownCard(
                            displayedMembers = displayedMembers,
                            memberSpendMap = memberSpendMap,
                            individualSpendMap = individualSpendMap,
                            payerSpendMap = payerSpendMap,
                            memberIncomeMap = memberIncomeMap,
                            hasFamilyWithKids = hasFamilyWithKids,
                            splitMode = splitMode,
                            chartTypeMembers = chartTypeMembers,
                            activeDrillDownPeriodKey = activeDrillDownPeriodKey,
                            appLanguage = appLanguage,
                            lang = lang,
                            onSplitModeChange = { splitMode = it },
                            onChartTypeMembersChange = { chartTypeMembers = it },
                            onDrillDownToHome = onDrillDownToHome
                        )
                    }

                    if (members.size >= 2) {
                        item(key = "settle_up", contentType = "settle_up") {
                            AnalyticsSettleUpCard(
                                periodExpenses = periodExpenses,
                                members = members,
                                activeDrillDownPeriodKey = activeDrillDownPeriodKey,
                                settlePeriodTimestamp = settlePeriodTimestamp,
                                lang = lang,
                                splitConfig = splitConfig,
                                householdName = householdName,
                                periodLabel = activePeriodDisplay,
                                currencyCode = currencyCode,
                                onDrillDownToHome = onDrillDownToHome,
                                onSettleTransfer = onSettleTransfer
                            )
                        }
                    }

                    if (hasFamilyWithKids) {
                        item(key = "family_vs_kids", contentType = "family_vs_kids") {
                            AnalyticsFamilyVsKidsCard(
                                parentsTotalSpend = parentsTotalSpend,
                                kidsSpend = kidsSpend,
                                totalSpend = totalSpend,
                                chartTypeFamily = chartTypeFamily,
                                activeDrillDownPeriodKey = activeDrillDownPeriodKey,
                                appLanguage = appLanguage,
                                lang = lang,
                                onSelectChartTypeFamily = { chartTypeFamily = it },
                                onDrillDownToHome = onDrillDownToHome
                            )
                        }

                        item(key = "parents_for_kids", contentType = "parents_for_kids") {
                            AnalyticsParentsForKidsCard(
                                kidsMembers = kidsMembers,
                                individualSpendMap = individualSpendMap,
                                kidsSpend = kidsSpend,
                                activeDrillDownPeriodKey = activeDrillDownPeriodKey,
                                lang = lang,
                                onDrillDownToHome = onDrillDownToHome
                            )
                        }
                    }
                }

                AnalyticsSectionCategory.PULSE -> {
                    val hasRadarCard = canManageStructure && radarReport.hasAnyInsights

                    item(key = "savings_impact_pulse_card", contentType = "savings_impact_pulse") {
                        SavingsImpactPulseCard(
                            summary = savingsImpactSummary,
                            savingsGoals = savingsGoals,
                            canManageStructure = canManageStructure,
                            lang = lang,
                            onLockWeeklySurplusToGoal = onLockWeeklySurplusToGoal,
                            onOpenSavingsGoals = onOpenSavingsGoals
                        )
                    }

                    item(key = "pulse_category_returns_card", contentType = "category_returns") {
                        CategoryReturnsCard(
                            report = categoryReturnsReport,
                            lang = lang,
                            showOverallSummary = true,
                            testTagName = "pulse_category_returns_card"
                        )
                    }

                    if (previousMonthPulse != null && previousMonthPulse.hasData && onOpenMonthlyPulse != null) {
                        item(key = "finsay_pulse_banner", contentType = "finsay_pulse_banner") {
                            FinsayPulseBannerCard(
                                pulse = previousMonthPulse,
                                lang = lang,
                                onClick = onOpenMonthlyPulse
                            )
                        }
                    }

                    if (hasRadarCard) {
                        item(key = "financial_radar", contentType = "financial_radar") {
                            FinancialRadarCard(
                                report = radarReport,
                                lang = lang,
                                onConvertToRecurring = onConvertRadarToRecurring,
                                onDismissInsight = onDismissRadarInsight,
                                onMarkSubscriptionCanceled = onMarkRadarSubscriptionCanceled
                            )
                        }
                    }
                }

                AnalyticsSectionCategory.EXPORT -> {
                    item(key = "data_export", contentType = "data_export") {
                        AnalyticsDataExportCard(
                            expenses = expenses,
                            incomes = incomes,
                            categories = categories,
                            members = members,
                            isPro = isPro,
                            lang = lang,
                            context = context,
                            splitConfig = splitConfig,
                            onShowPremiumPaywall = onShowPremiumPaywall
                        )
                    }
                }
            }
        }
    }
}
