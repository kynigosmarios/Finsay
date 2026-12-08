package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Centralized Free vs. Finsay Pro plan limits and pure quota helpers (v1.1.2).
 *
 * Manual expenses/incomes, Statistics, App Lock, 1 shared household with Settle-Up,
 * zero ads, and Voice Input remain 100% Free.
 */
object FreePlanLimitsHelper {

    const val IS_VOICE_UNLIMITED_ON_FREE: Boolean = true
    const val MAX_EXPENSE_CATEGORIES: Int = 8
    const val MAX_INCOME_CATEGORIES: Int = 5
    const val MAX_HOUSEHOLD_MEMBERS: Int = 4
    const val MAX_OWNED_HOUSEHOLDS: Int = 1
    const val MAX_MONTHLY_OCR_SCANS: Int = 10
    const val MAX_BATCH_RECEIPTS: Int = 10
    const val MAX_ACTIVE_RECURRING_EXPENSES: Int = 3
    const val MAX_ACTIVE_SAVINGS_GOALS: Int = 2

    data class BatchReceiptQuotaResult(
        val allowedCount: Int,
        val skippedCount: Int,
        val requiresProPaywall: Boolean
    )

    private const val PREF_MONTHLY_OCR_USAGE_PREFIX = "monthly_ocr_scan_usage_"

    fun currentYearMonthKey(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        return sdf.format(Date(nowMillis))
    }

    fun ocrQuotaPrefsKey(yearMonthKey: String): String =
        "$PREF_MONTHLY_OCR_USAGE_PREFIX${yearMonthKey.trim()}"

    fun ocrQuotaPrefsKeyForTimestamp(nowMillis: Long = System.currentTimeMillis()): String =
        ocrQuotaPrefsKey(currentYearMonthKey(nowMillis))

    fun canPerformReceiptScan(isPro: Boolean, usedThisMonth: Int): Boolean {
        if (isPro) return true
        return usedThisMonth.coerceAtLeast(0) < MAX_MONTHLY_OCR_SCANS
    }

    fun remainingReceiptScans(isPro: Boolean, usedThisMonth: Int): Int? {
        if (isPro) return null
        return (MAX_MONTHLY_OCR_SCANS - usedThisMonth.coerceAtLeast(0)).coerceAtLeast(0)
    }

    fun computeBatchReceiptQuota(
        isPro: Boolean,
        usedThisMonth: Int,
        requestedCount: Int
    ): BatchReceiptQuotaResult {
        val safeRequested = requestedCount.coerceAtLeast(0)
        if (safeRequested == 0) {
            return BatchReceiptQuotaResult(allowedCount = 0, skippedCount = 0, requiresProPaywall = false)
        }
        val cappedRequested = safeRequested.coerceAtMost(MAX_BATCH_RECEIPTS)
        val overflowOverMaxBatch = (safeRequested - cappedRequested).coerceAtLeast(0)
        if (isPro) {
            return BatchReceiptQuotaResult(
                allowedCount = cappedRequested,
                skippedCount = overflowOverMaxBatch,
                requiresProPaywall = false
            )
        }
        val remaining = remainingReceiptScans(isPro = false, usedThisMonth = usedThisMonth) ?: 0
        if (remaining <= 0) {
            return BatchReceiptQuotaResult(
                allowedCount = 0,
                skippedCount = safeRequested,
                requiresProPaywall = true
            )
        }
        val allowed = cappedRequested.coerceAtMost(remaining)
        val skipped = (safeRequested - allowed).coerceAtLeast(0)
        return BatchReceiptQuotaResult(
            allowedCount = allowed,
            skippedCount = skipped,
            requiresProPaywall = false
        )
    }

    fun canAddExpenseCategory(isPro: Boolean, currentCount: Int): Boolean =
        isPro || currentCount < MAX_EXPENSE_CATEGORIES

    fun canAddIncomeCategory(isPro: Boolean, currentCount: Int): Boolean =
        isPro || currentCount < MAX_INCOME_CATEGORIES

    fun canAddHouseholdMember(isPro: Boolean, currentCount: Int): Boolean =
        isPro || currentCount < MAX_HOUSEHOLD_MEMBERS

    fun canCreateAdditionalHousehold(canCreateMultiple: Boolean, currentOwnedCount: Int): Boolean =
        canCreateMultiple || currentOwnedCount < MAX_OWNED_HOUSEHOLDS

    fun canAddActiveRecurringExpense(isPro: Boolean, activeCount: Int): Boolean =
        isPro || activeCount < MAX_ACTIVE_RECURRING_EXPENSES

    fun canAddActiveSavingsGoal(isPro: Boolean, activeCount: Int): Boolean =
        isPro || activeCount < MAX_ACTIVE_SAVINGS_GOALS

    fun isSavingsGoalActive(targetAmount: Double, currentAmount: Double): Boolean =
        targetAmount <= 0.0 || currentAmount < targetAmount
}
