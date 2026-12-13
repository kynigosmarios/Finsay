package com.example.util

import android.content.Context
import android.content.SharedPreferences

/**
 * Local-only (0€ cloud cost, 0 Room schema changes, 0 PII) store for Real-Money Value Loop state:
 * - Canceled subscriptions marked from Smart Financial Radar (scoped per householdId)
 * - Locked surplus week keys (idempotent per householdId + ISO weekKey)
 * - Weekly positive radar notification rate-limit (at most 1x/week)
 *
 * Wiped completely on Sign-Out, Factory Reset, and Account Deletion via clearAll().
 */
object SavingsImpactStore {
    private const val PREFS_NAME = "finsay_savings_impact_prefs"
    private const val KEY_CANCELED_SUBS_PREFIX = "canceled_subs_"
    private const val KEY_LOCKED_WEEKS_PREFIX = "locked_weeks_"
    private const val KEY_LAST_POSITIVE_NOTIFY_MS = "last_positive_weekly_notify_ms"
    private const val KEY_LAST_POSITIVE_NOTIFY_WEEK = "last_positive_weekly_notify_week"
    private const val DEFAULT_HOUSEHOLD_SCOPE = "local_guest_household"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun normalizedScope(householdId: String?): String {
        val trimmed = householdId?.trim().orEmpty()
        return if (trimmed.isBlank()) DEFAULT_HOUSEHOLD_SCOPE else trimmed
    }

    fun getCanceledSubscriptions(
        context: Context,
        householdId: String?
    ): List<SavingsImpactHelper.CanceledSubscriptionEntry> {
        val raw = prefs(context).getString(KEY_CANCELED_SUBS_PREFIX + normalizedScope(householdId), "").orEmpty()
        return deserializeCanceledSubscriptions(raw)
    }

    fun recordCanceledSubscription(
        context: Context,
        householdId: String?,
        normalizedKey: String,
        monthlyAmount: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): List<SavingsImpactHelper.CanceledSubscriptionEntry> {
        val cleanKey = normalizedKey.trim()
        if (cleanKey.isBlank() || monthlyAmount <= 0.0) {
            return getCanceledSubscriptions(context, householdId)
        }
        val scope = normalizedScope(householdId)
        val current = getCanceledSubscriptions(context, scope)
        val updated = upsertCanceledSubscription(current, cleanKey, monthlyAmount, nowMillis)
        prefs(context).edit()
            .putString(KEY_CANCELED_SUBS_PREFIX + scope, serializeCanceledSubscriptions(updated))
            .apply()
        return updated
    }

    fun getLockedWeekKeys(context: Context, householdId: String?): Set<String> {
        val scope = normalizedScope(householdId)
        return prefs(context).getStringSet(KEY_LOCKED_WEEKS_PREFIX + scope, emptySet())
            ?.toSet()
            ?: emptySet()
    }

    fun isWeekLocked(context: Context, householdId: String?, weekKey: String): Boolean {
        if (weekKey.isBlank()) return false
        return getLockedWeekKeys(context, householdId).contains(weekKey)
    }

    fun markWeekLocked(
        context: Context,
        householdId: String?,
        weekKey: String
    ): Set<String> {
        val cleanWeek = weekKey.trim()
        val scope = normalizedScope(householdId)
        if (cleanWeek.isBlank()) return getLockedWeekKeys(context, scope)
        val updated = getLockedWeekKeys(context, scope).toMutableSet().apply { add(cleanWeek) }
        prefs(context).edit()
            .putStringSet(KEY_LOCKED_WEEKS_PREFIX + scope, updated)
            .apply()
        return updated.toSet()
    }

    fun canSendWeeklyPositiveNotification(
        context: Context,
        targetWeekKey: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val p = prefs(context)
        val lastMs = p.getLong(KEY_LAST_POSITIVE_NOTIFY_MS, 0L)
        val lastWeek = p.getString(KEY_LAST_POSITIVE_NOTIFY_WEEK, null)
        return SavingsImpactHelper.canSendWeeklyPositiveNotification(
            lastSentMs = lastMs,
            lastSentWeekKey = lastWeek,
            targetWeekKey = targetWeekKey,
            nowMillis = nowMillis
        )
    }

    fun recordWeeklyPositiveNotificationSent(
        context: Context,
        targetWeekKey: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (targetWeekKey.isBlank()) return
        prefs(context).edit()
            .putLong(KEY_LAST_POSITIVE_NOTIFY_MS, nowMillis)
            .putString(KEY_LAST_POSITIVE_NOTIFY_WEEK, targetWeekKey)
            .apply()
    }

    /**
     * Full privacy wipe invoked on Sign-Out, Factory Reset, and Account Deletion.
     */
    fun clearAll(context: Context) {
        prefs(context).edit().clear().commit()
    }

    // --- Pure JVM-testable serialization & idempotency helpers ---

    internal fun upsertCanceledSubscription(
        existing: List<SavingsImpactHelper.CanceledSubscriptionEntry>,
        normalizedKey: String,
        monthlyAmount: Double,
        nowMillis: Long
    ): List<SavingsImpactHelper.CanceledSubscriptionEntry> {
        val cleanKey = normalizedKey.trim().replace("|", "_").replace("\n", " ")
        if (cleanKey.isBlank() || monthlyAmount <= 0.0) return existing
        if (existing.any { it.normalizedKey == cleanKey }) {
            return existing
        }
        return existing + SavingsImpactHelper.CanceledSubscriptionEntry(
            normalizedKey = cleanKey,
            monthlyAmount = monthlyAmount,
            canceledAtMs = nowMillis
        )
    }

    internal fun serializeCanceledSubscriptions(
        entries: List<SavingsImpactHelper.CanceledSubscriptionEntry>
    ): String {
        if (entries.isEmpty()) return ""
        return entries.joinToString(separator = "\n") { entry ->
            val safeKey = entry.normalizedKey.replace("|", "_").replace("\n", " ")
            "$safeKey|${entry.monthlyAmount}|${entry.canceledAtMs}"
        }
    }

    internal fun deserializeCanceledSubscriptions(
        raw: String
    ): List<SavingsImpactHelper.CanceledSubscriptionEntry> {
        if (raw.isBlank()) return emptyList()
        val seen = HashSet<String>()
        val result = ArrayList<SavingsImpactHelper.CanceledSubscriptionEntry>()
        raw.lineSequence().forEach { line ->
            val parts = line.split("|")
            if (parts.size >= 2) {
                val key = parts[0].trim()
                val amount = parts[1].toDoubleOrNull() ?: 0.0
                val ts = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                if (key.isNotBlank() && amount > 0.0 && seen.add(key)) {
                    result.add(
                        SavingsImpactHelper.CanceledSubscriptionEntry(
                            normalizedKey = key,
                            monthlyAmount = amount,
                            canceledAtMs = ts
                        )
                    )
                }
            }
        }
        return result
    }
}
