package com.example.util

import android.content.Context
import android.util.Log
import com.example.data.AppDatabase
import com.example.data.entity.Expense
import com.example.data.entity.RecurringExpense
import com.example.data.repository.ExpenseRepository
import com.example.data.repository.FirestoreSyncRepository
import com.google.firebase.auth.FirebaseUser
import java.util.Calendar
import java.util.Locale

object RecurringExpenseAutoProcessor {
    private const val TAG = "RecurringAutoProcessor"

    fun resolveCloudEntityId(rawId: String): Long {
        val cleaned = rawId.trim().removePrefix("rec_")
        return cleaned.toLongOrNull()?.takeIf { it > 0L }
            ?: StartupSafety.safePositiveIdHash(rawId)
    }

    fun deduplicateRecurringExpenses(list: List<RecurringExpense>): List<RecurringExpense> {
        return list.distinctBy { rec ->
            val normTitle = GreekVoiceParser.normalizeGreek(rec.title.trim().lowercase())
            if (normTitle.isNotBlank()) {
                "$normTitle|${rec.frequency}|${rec.dayOfMonth}|${rec.anchorMonth}|${rec.reminderHour}:${rec.reminderMinute}"
            } else {
                "id_${rec.id}"
            }
        }
    }

    fun calculateTargetTimestamp(year: Int, monthZeroIndexed: Int, dayOfMonth: Int): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.YEAR, year)
        calendar.set(Calendar.MONTH, monthZeroIndexed)
        calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, calendar.getActualMaximum(Calendar.DAY_OF_MONTH)))
        calendar.set(Calendar.HOUR_OF_DAY, 9)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    fun deterministicCloudIdForPeriod(recurringId: Long, periodKey: String): String =
        "rec_${recurringId}_${periodKey.replace(Regex("[^A-Za-z0-9_-]"), "_")}"

    fun isAlreadyGeneratedForPeriod(
        recurring: RecurringExpense,
        periodKey: String,
        periodExpenses: List<Expense>
    ): Boolean {
        if (recurring.lastGeneratedMonth == periodKey) return true
        val normFreq = RecurringScheduleHelper.normalizeFrequency(recurring.frequency)
        if (normFreq == RecurringScheduleHelper.FREQ_MONTHLY &&
            recurring.lastGeneratedMonth.isNotBlank() &&
            recurring.lastGeneratedMonth.startsWith(periodKey.take(7))
        ) {
            return true
        }

        val deterministicId = deterministicCloudIdForPeriod(recurring.id, periodKey)
        return periodExpenses.any { expense ->
            expense.cloudId == deterministicId
        }
    }

    fun isAlreadyGeneratedForMonth(recurring: RecurringExpense, monthKey: String, monthExpenses: List<Expense>): Boolean =
        isAlreadyGeneratedForPeriod(recurring, monthKey, monthExpenses)

    suspend fun processDueRecurringExpenses(
        repository: ExpenseRepository,
        firestoreSyncRepo: FirestoreSyncRepository? = null,
        householdId: String = "",
        user: FirebaseUser? = null,
        cloudIdResolver: ((Long) -> String)? = null
    ): List<Expense> {
        val generatedList = mutableListOf<Expense>()
        try {
            val allRecurring = repository.getAllRecurringExpensesList()
            val activeRecurring = allRecurring.filter { it.isActive }
            if (activeRecurring.isEmpty()) return emptyList()

            val uniqueRecurring = deduplicateRecurringExpenses(activeRecurring)

            val nowMillis = System.currentTimeMillis()
            val calendar = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val currentYear = calendar.get(Calendar.YEAR)
            val currentMonth = calendar.get(Calendar.MONTH)

            val allExpenses = repository.getAllExpensesList()
            val currentMonthExpenses = allExpenses.filter { exp ->
                val cal = Calendar.getInstance().apply { timeInMillis = exp.timestamp }
                cal.get(Calendar.YEAR) == currentYear && cal.get(Calendar.MONTH) == currentMonth
            }.toMutableList()

            val processedKeys = mutableSetOf<String>()

            for (recurring in uniqueRecurring) {
                val normTitle = GreekVoiceParser.normalizeGreek(recurring.title.trim().lowercase())
                val dedupKey = "$normTitle|${recurring.frequency}|${recurring.dayOfMonth}|${recurring.anchorMonth}|${recurring.amount}"

                if (processedKeys.contains(dedupKey)) {
                    continue
                }

                if (RecurringScheduleHelper.isDueNow(recurring, nowMillis)) {
                    val periodKey = RecurringScheduleHelper.periodKeyFor(recurring, nowMillis)
                    val normFreq = RecurringScheduleHelper.normalizeFrequency(recurring.frequency)
                    val relevantExpenses = if (normFreq == RecurringScheduleHelper.FREQ_WEEKLY || normFreq == RecurringScheduleHelper.FREQ_BIWEEKLY) {
                        val windowMs = if (normFreq == RecurringScheduleHelper.FREQ_WEEKLY) 7L * 86_400_000L else 14L * 86_400_000L
                        allExpenses.filter { (nowMillis - it.timestamp) in 0L..windowMs }
                    } else {
                        currentMonthExpenses
                    }

                    val alreadyRecorded = isAlreadyGeneratedForPeriod(recurring, periodKey, relevantExpenses)
                    if (alreadyRecorded) {
                        processedKeys.add(dedupKey)
                        val isOneTime = RecurringScheduleHelper.isOnce(recurring.frequency)
                        if (recurring.lastGeneratedMonth != periodKey || (isOneTime && recurring.isActive)) {
                            val updatedRecurring = recurring.copy(
                                lastGeneratedMonth = periodKey,
                                isActive = if (isOneTime) false else recurring.isActive
                            )
                            repository.updateRecurringExpense(updatedRecurring)
                            syncUpdatedRecurringToCloud(firestoreSyncRepo, householdId, user, updatedRecurring, periodKey, cloudIdResolver)
                        }
                    } else {
                        val beneficiaryCount = recurring.memberIdsCsv
                            .split(",")
                            .mapNotNull { it.trim().toLongOrNull() }
                            .size
                            .coerceAtLeast(1)
                        val deterministicCloudId = deterministicCloudIdForPeriod(recurring.id, periodKey)
                        val targetTs = RecurringScheduleHelper.calculateTargetTimestampForPeriod(recurring, nowMillis)
                        val expense = Expense(
                            cloudId = deterministicCloudId,
                            title = recurring.title,
                            amount = recurring.amount,
                            categoryId = recurring.categoryId,
                            categoryName = recurring.categoryName,
                            timestamp = targetTs,
                            splitType = recurring.splitType,
                            memberIdsCsv = recurring.memberIdsCsv,
                            memberNamesDisplay = recurring.memberNamesDisplay,
                            splitAmountPerPerson = recurring.amount / beneficiaryCount,
                            note = recurring.note.ifBlank { recurring.title },
                            payerMemberId = recurring.payerMemberId,
                            payerMemberName = recurring.payerMemberName,
                            payerMemberIdsCsv = recurring.payerMemberIdsCsv,
                            payerAmountsCsv = recurring.payerAmountsCsv
                        )
                        val newId = repository.insertExpense(expense)
                        val insertedExpense = expense.copy(id = newId)
                        generatedList.add(insertedExpense)
                        currentMonthExpenses.add(insertedExpense)
                        processedKeys.add(dedupKey)

                        val isOneTime = RecurringScheduleHelper.isOnce(recurring.frequency)
                        val updatedRecurring = recurring.copy(
                            lastGeneratedMonth = periodKey,
                            isActive = if (isOneTime) false else recurring.isActive
                        )
                        repository.updateRecurringExpense(updatedRecurring)

                        if (user != null && householdId.isNotBlank() && householdId != com.example.ui.viewmodel.OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID && firestoreSyncRepo != null) {
                            try {
                                val fbExpense = com.example.data.model.FirebaseExpense(
                                    id = deterministicCloudId,
                                    householdId = householdId,
                                    title = insertedExpense.title,
                                    amount = insertedExpense.amount,
                                    categoryId = insertedExpense.categoryId,
                                    categoryName = insertedExpense.categoryName,
                                    timestamp = insertedExpense.timestamp,
                                    splitType = insertedExpense.splitType,
                                    memberIdsCsv = insertedExpense.memberIdsCsv,
                                    memberNamesDisplay = insertedExpense.memberNamesDisplay,
                                    note = insertedExpense.note,
                                    payerMemberId = insertedExpense.payerMemberId,
                                    payerMemberName = insertedExpense.payerMemberName,
                                    payerMemberIdsCsv = insertedExpense.payerMemberIdsCsv,
                                    payerAmountsCsv = insertedExpense.payerAmountsCsv,
                                    createdByUid = user?.uid.orEmpty(),
                                    createdByName = user?.displayName?.ifBlank { null } ?: "Finsay"
                                )
                                firestoreSyncRepo.syncExpense(fbExpense)
                            } catch (syncErr: Exception) {
                                Log.w(TAG, "Cloud sync for auto-generated recurring expense notice: ${syncErr.message}")
                            }
                            syncUpdatedRecurringToCloud(firestoreSyncRepo, householdId, user, updatedRecurring, periodKey, cloudIdResolver)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing recurring expenses: ${e.message}")
        }
        return generatedList
    }

    private suspend fun syncUpdatedRecurringToCloud(
        firestoreSyncRepo: FirestoreSyncRepository?,
        householdId: String,
        user: FirebaseUser?,
        updatedRecurring: RecurringExpense,
        periodKey: String,
        cloudIdResolver: ((Long) -> String)? = null
    ) {
        if (user == null || householdId.isBlank() || householdId == com.example.ui.viewmodel.OikoNomosViewModel.LOCAL_GUEST_HOUSEHOLD_ID || firestoreSyncRepo == null) return
        try {
            val resolvedCloudId = cloudIdResolver?.invoke(updatedRecurring.id)?.takeIf { it.isNotBlank() }
                ?: if (updatedRecurring.id > 0) updatedRecurring.id.toString() else updatedRecurring.title
            val fbRec = com.example.data.model.FirebaseRecurringExpense(
                id = resolvedCloudId,
                householdId = householdId,
                userId = user?.uid.orEmpty(),
                title = updatedRecurring.title,
                amount = updatedRecurring.amount,
                categoryId = updatedRecurring.categoryId,
                categoryName = updatedRecurring.categoryName,
                frequency = updatedRecurring.frequency,
                dayOfMonth = updatedRecurring.dayOfMonth,
                reminderHour = updatedRecurring.reminderHour,
                reminderMinute = updatedRecurring.reminderMinute,
                splitType = updatedRecurring.splitType,
                memberIdsCsv = updatedRecurring.memberIdsCsv,
                memberNamesDisplay = updatedRecurring.memberNamesDisplay,
                note = updatedRecurring.note,
                isActive = updatedRecurring.isActive,
                lastGeneratedMonth = periodKey,
                payerMemberId = updatedRecurring.payerMemberId,
                payerMemberName = updatedRecurring.payerMemberName,
                payerMemberIdsCsv = updatedRecurring.payerMemberIdsCsv,
                payerAmountsCsv = updatedRecurring.payerAmountsCsv,
                anchorMonth = updatedRecurring.anchorMonth
            )
            firestoreSyncRepo.syncRecurringExpense(householdId, fbRec)
        } catch (e: Exception) {
            Log.w(TAG, "Cloud sync for updated recurring schedule notice: ${e.message}")
        }
    }

    suspend fun processDueRecurringExpensesFromContext(context: Context): List<Expense> {
        val db = AppDatabase.getDatabase(context)
        val repository = ExpenseRepository(db.expenseDao(), context)
        return processDueRecurringExpenses(repository)
    }
}
