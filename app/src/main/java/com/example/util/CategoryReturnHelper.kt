package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.Income
import com.example.data.entity.isSettlement
import java.util.Locale

/**
 * Pure Kotlin local calculation engine for Category Returns ("Ανταπόδοση").
 *
 * Strictly analytical: linking an income to an expense category never mutates
 * total Income, total Expenses, Net Balance, Safe-to-Spend, Pace Streak, or Settle-Up.
 */
object CategoryReturnHelper {

    data class CategoryReturnItem(
        val categoryId: Long,
        val categoryName: String,
        val iconKey: String,
        val colorHex: Long,
        val totalSpent: Double,
        val totalReturned: Double,
        val netResult: Double,
        val returnPercent: Double?,
        val roiPercent: Double?,
        val linkedIncomeCount: Int
    )

    data class CategoryReturnsReport(
        val items: List<CategoryReturnItem>,
        val overallSpent: Double,
        val overallReturned: Double,
        val overallNet: Double,
        val overallReturnPercent: Double?,
        val overallRoiPercent: Double?,
        val totalLinkedIncomeCount: Int
    ) {
        val hasAnyReturns: Boolean get() = items.isNotEmpty()

        companion object {
            val EMPTY = CategoryReturnsReport(
                items = emptyList(),
                overallSpent = 0.0,
                overallReturned = 0.0,
                overallNet = 0.0,
                overallReturnPercent = null,
                overallRoiPercent = null,
                totalLinkedIncomeCount = 0
            )
        }
    }

    private data class ResolvedGroupKey(
        val key: String,
        val categoryId: Long,
        val categoryName: String,
        val iconKey: String,
        val colorHex: Long,
        val normalizedName: String
    )

    fun normalizeCategoryName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return GreekVoiceParser.normalizeGreek(trimmed.lowercase(Locale.ROOT))
    }

    /**
     * Filters categories to user-selectable expense categories (excluding income categories
     * and any internal/system settlement pseudo-categories).
     */
    fun filterSelectableExpenseCategories(categories: List<ExpenseCategory>): List<ExpenseCategory> {
        return categories
            .filter { cat ->
                !cat.isIncomeCategory &&
                    cat.name.isNotBlank() &&
                    !cat.iconKey.equals("settlement", ignoreCase = true)
            }
            .sortedWith(compareBy<ExpenseCategory> { it.sortOrder }.thenBy { it.id })
    }

    /**
     * Resolves an income's optional expense-category link against active expense categories,
     * matching first by stored ID and falling back to normalized category name for
     * cross-device / backup-restore resilience.
     */
    fun resolveLinkedCategory(
        linkedExpenseCategoryId: String,
        linkedExpenseCategoryName: String,
        expenseCategories: List<ExpenseCategory>
    ): ExpenseCategory? {
        val cleanId = linkedExpenseCategoryId.trim()
        val cleanName = linkedExpenseCategoryName.trim()
        if (cleanId.isEmpty() && cleanName.isEmpty()) return null

        val numericId = cleanId.toLongOrNull()
        if (numericId != null && numericId > 0L) {
            expenseCategories.firstOrNull { !it.isIncomeCategory && it.id == numericId }?.let { return it }
        }
        val normName = normalizeCategoryName(cleanName)
        if (normName.isNotEmpty()) {
            expenseCategories.firstOrNull {
                !it.isIncomeCategory && normalizeCategoryName(it.name) == normName
            }?.let { return it }
        }
        return null
    }

    fun calculate(
        periodIncomes: List<Income>,
        periodExpenses: List<Expense>,
        categories: List<ExpenseCategory>
    ): CategoryReturnsReport {
        val linkedIncomes = periodIncomes.filter { inc ->
            inc.amount.isFinite() &&
                inc.amount > 0.0 &&
                (inc.linkedExpenseCategoryId.isNotBlank() || inc.linkedExpenseCategoryName.isNotBlank())
        }
        if (linkedIncomes.isEmpty()) return CategoryReturnsReport.EMPTY

        val expenseCategories = categories.filter { !it.isIncomeCategory }
        val realExpenses = periodExpenses.filter { exp ->
            !exp.isSettlement && exp.amount.isFinite() && exp.amount > 0.0
        }

        // Pre-normalize expense category names once for O(1) lookup per expense
        val expenseNormalizedNames = realExpenses.map { normalizeCategoryName(it.categoryName) }

        val groupMeta = LinkedHashMap<String, ResolvedGroupKey>()
        val groupReturned = HashMap<String, Double>()
        val groupCount = HashMap<String, Int>()

        for (inc in linkedIncomes) {
            val matchedCat = resolveLinkedCategory(
                linkedExpenseCategoryId = inc.linkedExpenseCategoryId,
                linkedExpenseCategoryName = inc.linkedExpenseCategoryName,
                expenseCategories = expenseCategories
            )
            val resolvedGroup = if (matchedCat != null) {
                ResolvedGroupKey(
                    key = "cat_id_${matchedCat.id}",
                    categoryId = matchedCat.id,
                    categoryName = matchedCat.name,
                    iconKey = matchedCat.iconKey,
                    colorHex = matchedCat.colorHex,
                    normalizedName = normalizeCategoryName(matchedCat.name)
                )
            } else {
                val fallbackName = inc.linkedExpenseCategoryName.trim()
                val fallbackId = inc.linkedExpenseCategoryId.trim().toLongOrNull()?.takeIf { it > 0L } ?: 0L
                val normFallback = normalizeCategoryName(fallbackName)
                val groupKey = when {
                    normFallback.isNotEmpty() -> "cat_name_$normFallback"
                    fallbackId > 0L -> "cat_orphan_id_$fallbackId"
                    else -> continue
                }
                ResolvedGroupKey(
                    key = groupKey,
                    categoryId = fallbackId,
                    categoryName = fallbackName.ifBlank { "#$fallbackId" },
                    iconKey = "other",
                    colorHex = 0xFF059669L,
                    normalizedName = normFallback
                )
            }

            groupMeta.putIfAbsent(resolvedGroup.key, resolvedGroup)
            groupReturned[resolvedGroup.key] = (groupReturned[resolvedGroup.key] ?: 0.0) + inc.amount
            groupCount[resolvedGroup.key] = (groupCount[resolvedGroup.key] ?: 0) + 1
        }

        if (groupMeta.isEmpty()) return CategoryReturnsReport.EMPTY

        val items = groupMeta.values.map { meta ->
            var spent = 0.0
            for (i in realExpenses.indices) {
                val exp = realExpenses[i]
                val matchesById = meta.categoryId > 0L && exp.categoryId == meta.categoryId
                val matchesByName = meta.normalizedName.isNotEmpty() && expenseNormalizedNames[i] == meta.normalizedName
                if (matchesById || matchesByName) {
                    spent += exp.amount
                }
            }
            val returned = groupReturned[meta.key] ?: 0.0
            val count = groupCount[meta.key] ?: 0
            val net = returned - spent
            val returnPct = if (spent > 0.0001) {
                ((returned / spent) * 100.0).takeIf { it.isFinite() }
            } else {
                null
            }
            val roiPct = if (spent > 0.0001) {
                (((returned - spent) / spent) * 100.0).takeIf { it.isFinite() }
            } else {
                null
            }
            CategoryReturnItem(
                categoryId = meta.categoryId,
                categoryName = meta.categoryName,
                iconKey = meta.iconKey,
                colorHex = meta.colorHex,
                totalSpent = spent,
                totalReturned = returned,
                netResult = net,
                returnPercent = returnPct,
                roiPercent = roiPct,
                linkedIncomeCount = count
            )
        }.sortedWith(
            compareByDescending<CategoryReturnItem> { it.totalReturned }
                .thenByDescending { it.netResult }
                .thenBy { it.categoryName.lowercase(Locale.ROOT) }
        )

        val overallSpent = items.sumOf { it.totalSpent }
        val overallReturned = items.sumOf { it.totalReturned }
        val overallNet = overallReturned - overallSpent
        val overallReturnPct = if (overallSpent > 0.0001) {
            ((overallReturned / overallSpent) * 100.0).takeIf { it.isFinite() }
        } else {
            null
        }
        val overallRoiPct = if (overallSpent > 0.0001) {
            (((overallReturned - overallSpent) / overallSpent) * 100.0).takeIf { it.isFinite() }
        } else {
            null
        }

        return CategoryReturnsReport(
            items = items,
            overallSpent = overallSpent,
            overallReturned = overallReturned,
            overallNet = overallNet,
            overallReturnPercent = overallReturnPct,
            overallRoiPercent = overallRoiPct,
            totalLinkedIncomeCount = items.sumOf { it.linkedIncomeCount }
        )
    }
}
