package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SavingsGoal
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Self-contained JSON backup serializer and parser for Finsay.
 * Captures all household data (expenses, incomes, categories, members, recurring bills,
 * savings goals, household name/currency, and soft-deleted items) so users can safely
 * export and restore their data across devices without requiring a cloud account.
 */
object LocalBackupManager {

    const val BACKUP_APP_ID = "Finsay"
    const val CURRENT_SCHEMA_VERSION = 1
    const val MAX_BACKUP_BYTES = 25 * 1024 * 1024 // 25 MB safety guard

    data class FinsayBackupPayload(
        val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
        val exportedAt: Long = System.currentTimeMillis(),
        val householdName: String = "",
        val currencyCode: String = CurrencyFormatter.DEFAULT_CURRENCY_CODE,
        val defaultPayersCsv: String = "",
        val members: List<FamilyMember> = emptyList(),
        val categories: List<ExpenseCategory> = emptyList(),
        val expenses: List<Expense> = emptyList(),
        val incomes: List<Income> = emptyList(),
        val recurringExpenses: List<RecurringExpense> = emptyList(),
        val savingsGoals: List<SavingsGoal> = emptyList(),
        val deletedMembers: List<FamilyMember> = emptyList(),
        val deletedCategories: List<ExpenseCategory> = emptyList()
    )

    fun defaultBackupFileName(nowMs: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
        return "finsay_backup_${sdf.format(Date(nowMs))}.json"
    }

    fun serializeToJson(payload: FinsayBackupPayload): String {
        val root = JSONObject()
        root.put("app", BACKUP_APP_ID)
        root.put("schemaVersion", payload.schemaVersion)
        root.put("exportedAt", payload.exportedAt)

        val householdObj = JSONObject()
        householdObj.put("name", payload.householdName)
        householdObj.put("currencyCode", payload.currencyCode)
        householdObj.put("defaultPayersCsv", payload.defaultPayersCsv)
        root.put("household", householdObj)

        root.put("members", serializeMembers(payload.members))
        root.put("categories", serializeCategories(payload.categories))
        root.put("expenses", serializeExpenses(payload.expenses))
        root.put("incomes", serializeIncomes(payload.incomes))
        root.put("recurringExpenses", serializeRecurringExpenses(payload.recurringExpenses))
        root.put("savingsGoals", serializeSavingsGoals(payload.savingsGoals))
        root.put("deletedMembers", serializeMembers(payload.deletedMembers))
        root.put("deletedCategories", serializeCategories(payload.deletedCategories))

        return root.toString(2)
    }

    fun parseFromJson(rawJson: String): Result<FinsayBackupPayload> {
        return try {
            val trimmed = rawJson.trim().removePrefix("\uFEFF")
            if (trimmed.isBlank()) {
                return Result.failure(IllegalArgumentException("Empty backup file"))
            }
            val root = JSONObject(trimmed)
            val app = root.optString("app", "")
            if (!app.equals(BACKUP_APP_ID, ignoreCase = true)) {
                return Result.failure(IllegalArgumentException("Unrecognized backup format"))
            }
            val schemaVersion = root.optInt("schemaVersion", 0)
            if (schemaVersion <= 0 || schemaVersion > CURRENT_SCHEMA_VERSION + 5) {
                return Result.failure(IllegalArgumentException("Unsupported backup version"))
            }

            val exportedAt = root.optLong("exportedAt", System.currentTimeMillis())
            val householdObj = root.optJSONObject("household")
            val householdName = householdObj?.optString("name", "").orEmpty()
            val currencyCode = householdObj?.optString("currencyCode", CurrencyFormatter.DEFAULT_CURRENCY_CODE)
                ?.takeIf { it.isNotBlank() } ?: CurrencyFormatter.DEFAULT_CURRENCY_CODE
            val defaultPayersCsv = householdObj?.optString("defaultPayersCsv", "").orEmpty()

            val members = parseMembers(root.optJSONArray("members"))
            val categories = parseCategories(root.optJSONArray("categories"))
            val expenses = parseExpenses(root.optJSONArray("expenses"))
            val incomes = parseIncomes(root.optJSONArray("incomes"))
            val recurringExpenses = parseRecurringExpenses(root.optJSONArray("recurringExpenses"))
            val savingsGoals = parseSavingsGoals(root.optJSONArray("savingsGoals"))
            val deletedMembers = parseMembers(root.optJSONArray("deletedMembers"))
            val deletedCategories = parseCategories(root.optJSONArray("deletedCategories"))

            Result.success(
                FinsayBackupPayload(
                    schemaVersion = schemaVersion,
                    exportedAt = exportedAt,
                    householdName = householdName,
                    currencyCode = currencyCode,
                    defaultPayersCsv = defaultPayersCsv,
                    members = members,
                    categories = categories,
                    expenses = expenses,
                    incomes = incomes,
                    recurringExpenses = recurringExpenses,
                    savingsGoals = savingsGoals,
                    deletedMembers = deletedMembers,
                    deletedCategories = deletedCategories
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun serializeMembers(list: List<FamilyMember>): JSONArray {
        val arr = JSONArray()
        for (m in list) {
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("role", m.role)
                    put("avatarColorHex", m.avatarColorHex)
                    put("voiceKeywords", m.voiceKeywords)
                    put("isDefault", m.isDefault)
                    put("sortOrder", m.sortOrder)
                    put("linkedUserUid", m.linkedUserUid)
                }
            )
        }
        return arr
    }

    private fun parseMembers(arr: JSONArray?): List<FamilyMember> {
        if (arr == null) return emptyList()
        val list = mutableListOf<FamilyMember>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name", "").trim()
            if (name.isBlank()) continue
            list.add(
                FamilyMember(
                    id = o.optLong("id", (i + 1).toLong()).coerceAtLeast(1L),
                    name = name,
                    role = o.optString("role", "Μονοπρόσωπο"),
                    avatarColorHex = o.optLong("avatarColorHex", 0xFF059669L),
                    voiceKeywords = o.optString("voiceKeywords", ""),
                    isDefault = o.optBoolean("isDefault", i == 0),
                    sortOrder = o.optInt("sortOrder", i),
                    linkedUserUid = o.optString("linkedUserUid", "")
                )
            )
        }
        return list.distinctBy { it.id }
    }

    private fun serializeCategories(list: List<ExpenseCategory>): JSONArray {
        val arr = JSONArray()
        for (c in list) {
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("iconKey", c.iconKey)
                    put("monthlyBudget", c.monthlyBudget)
                    put("colorHex", c.colorHex)
                    put("voiceKeywords", c.voiceKeywords)
                    put("sortOrder", c.sortOrder)
                    put("fontColorHex", c.fontColorHex)
                    put("categoryType", c.categoryType)
                }
            )
        }
        return arr
    }

    private fun parseCategories(arr: JSONArray?): List<ExpenseCategory> {
        if (arr == null) return emptyList()
        val list = mutableListOf<ExpenseCategory>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name", "").trim()
            if (name.isBlank()) continue
            val rawType = o.optString("categoryType", "EXPENSE").uppercase(Locale.ROOT)
            val categoryType = if (rawType == "INCOME") "INCOME" else "EXPENSE"
            list.add(
                ExpenseCategory(
                    id = o.optLong("id", (i + 1).toLong()).coerceAtLeast(1L),
                    name = name,
                    iconKey = o.optString("iconKey", "other"),
                    monthlyBudget = o.optDouble("monthlyBudget", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                    colorHex = o.optLong("colorHex", 0xFF059669L),
                    voiceKeywords = o.optString("voiceKeywords", ""),
                    sortOrder = o.optInt("sortOrder", i),
                    fontColorHex = o.optLong("fontColorHex", 0L),
                    categoryType = categoryType
                )
            )
        }
        return list.distinctBy { it.id }
    }

    private fun serializeExpenses(list: List<Expense>): JSONArray {
        val arr = JSONArray()
        for (e in list) {
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("cloudId", e.cloudId)
                    put("title", e.title)
                    put("amount", e.amount)
                    put("categoryId", e.categoryId)
                    put("categoryName", e.categoryName)
                    put("timestamp", e.timestamp)
                    put("splitType", e.splitType)
                    put("memberIdsCsv", e.memberIdsCsv)
                    put("memberNamesDisplay", e.memberNamesDisplay)
                    put("splitAmountPerPerson", e.splitAmountPerPerson)
                    put("originalVoicePrompt", e.originalVoicePrompt)
                    put("note", e.note)
                    put("payerMemberId", e.payerMemberId)
                    put("payerMemberName", e.payerMemberName)
                    put("payerMemberIdsCsv", e.payerMemberIdsCsv)
                    put("payerAmountsCsv", e.payerAmountsCsv)
                }
            )
        }
        return arr
    }

    private fun parseExpenses(arr: JSONArray?): List<Expense> {
        if (arr == null) return emptyList()
        val list = mutableListOf<Expense>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val amount = o.optDouble("amount", Double.NaN)
            if (!amount.isFinite() || amount < 0.0) continue
            list.add(
                Expense(
                    id = o.optLong("id", 0L).coerceAtLeast(0L),
                    cloudId = o.optString("cloudId", ""),
                    title = o.optString("title", ""),
                    amount = amount,
                    categoryId = o.optLong("categoryId", 0L),
                    categoryName = o.optString("categoryName", ""),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    splitType = o.optString("splitType", "ALL_FAMILY"),
                    memberIdsCsv = o.optString("memberIdsCsv", ""),
                    memberNamesDisplay = o.optString("memberNamesDisplay", ""),
                    splitAmountPerPerson = o.optDouble("splitAmountPerPerson", 0.0).takeIf { it.isFinite() } ?: 0.0,
                    originalVoicePrompt = o.optString("originalVoicePrompt", ""),
                    note = o.optString("note", ""),
                    payerMemberId = o.optLong("payerMemberId", 0L),
                    payerMemberName = o.optString("payerMemberName", ""),
                    payerMemberIdsCsv = o.optString("payerMemberIdsCsv", ""),
                    payerAmountsCsv = o.optString("payerAmountsCsv", "")
                )
            )
        }
        return list
    }

    private fun serializeIncomes(list: List<Income>): JSONArray {
        val arr = JSONArray()
        for (inc in list) {
            arr.put(
                JSONObject().apply {
                    put("id", inc.id)
                    put("cloudId", inc.cloudId)
                    put("title", inc.title)
                    put("amount", inc.amount)
                    put("memberId", inc.memberId)
                    put("memberName", inc.memberName)
                    put("category", inc.category)
                    put("timestamp", inc.timestamp)
                    put("note", inc.note)
                    put("linkedExpenseCategoryId", inc.linkedExpenseCategoryId)
                    put("linkedExpenseCategoryName", inc.linkedExpenseCategoryName)
                }
            )
        }
        return arr
    }

    private fun parseIncomes(arr: JSONArray?): List<Income> {
        if (arr == null) return emptyList()
        val list = mutableListOf<Income>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val amount = o.optDouble("amount", Double.NaN)
            if (!amount.isFinite() || amount < 0.0) continue
            list.add(
                Income(
                    id = o.optLong("id", 0L).coerceAtLeast(0L),
                    cloudId = o.optString("cloudId", ""),
                    title = o.optString("title", ""),
                    amount = amount,
                    memberId = o.optLong("memberId", 0L),
                    memberName = o.optString("memberName", ""),
                    category = o.optString("category", ""),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    note = o.optString("note", ""),
                    linkedExpenseCategoryId = o.optString("linkedExpenseCategoryId", ""),
                    linkedExpenseCategoryName = o.optString("linkedExpenseCategoryName", "")
                )
            )
        }
        return list
    }

    private fun serializeRecurringExpenses(list: List<RecurringExpense>): JSONArray {
        val arr = JSONArray()
        for (r in list) {
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("amount", r.amount)
                    put("categoryId", r.categoryId)
                    put("categoryName", r.categoryName)
                    put("frequency", r.frequency)
                    put("dayOfMonth", r.dayOfMonth)
                    put("reminderHour", r.reminderHour)
                    put("reminderMinute", r.reminderMinute)
                    put("splitType", r.splitType)
                    put("memberIdsCsv", r.memberIdsCsv)
                    put("memberNamesDisplay", r.memberNamesDisplay)
                    put("note", r.note)
                    put("isActive", r.isActive)
                    put("lastGeneratedMonth", r.lastGeneratedMonth)
                    put("payerMemberId", r.payerMemberId)
                    put("payerMemberName", r.payerMemberName)
                    put("payerMemberIdsCsv", r.payerMemberIdsCsv)
                    put("payerAmountsCsv", r.payerAmountsCsv)
                    put("anchorMonth", r.anchorMonth)
                }
            )
        }
        return arr
    }

    private fun parseRecurringExpenses(arr: JSONArray?): List<RecurringExpense> {
        if (arr == null) return emptyList()
        val list = mutableListOf<RecurringExpense>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val amount = o.optDouble("amount", Double.NaN)
            if (!amount.isFinite() || amount < 0.0) continue
            list.add(
                RecurringExpense(
                    id = o.optLong("id", 0L).coerceAtLeast(0L),
                    title = o.optString("title", ""),
                    amount = amount,
                    categoryId = o.optLong("categoryId", 0L),
                    categoryName = o.optString("categoryName", ""),
                    frequency = o.optString("frequency", "MONTHLY"),
                    dayOfMonth = o.optInt("dayOfMonth", 1).coerceIn(1, 31),
                    reminderHour = o.optInt("reminderHour", 9).coerceIn(0, 23),
                    reminderMinute = o.optInt("reminderMinute", 0).coerceIn(0, 59),
                    splitType = o.optString("splitType", "ALL_FAMILY"),
                    memberIdsCsv = o.optString("memberIdsCsv", ""),
                    memberNamesDisplay = o.optString("memberNamesDisplay", ""),
                    note = o.optString("note", ""),
                    isActive = o.optBoolean("isActive", true),
                    lastGeneratedMonth = o.optString("lastGeneratedMonth", ""),
                    payerMemberId = o.optLong("payerMemberId", 0L),
                    payerMemberName = o.optString("payerMemberName", ""),
                    payerMemberIdsCsv = o.optString("payerMemberIdsCsv", ""),
                    payerAmountsCsv = o.optString("payerAmountsCsv", ""),
                    anchorMonth = o.optInt("anchorMonth", 0)
                )
            )
        }
        return list
    }

    private fun serializeSavingsGoals(list: List<SavingsGoal>): JSONArray {
        val arr = JSONArray()
        for (g in list) {
            arr.put(
                JSONObject().apply {
                    put("id", g.id)
                    put("title", g.title)
                    put("targetAmount", g.targetAmount)
                    put("currentAmount", g.currentAmount)
                    put("deadlineDate", g.deadlineDate)
                    put("iconKey", g.iconKey)
                    put("colorHex", g.colorHex)
                    put("note", g.note)
                }
            )
        }
        return arr
    }

    private fun parseSavingsGoals(arr: JSONArray?): List<SavingsGoal> {
        if (arr == null) return emptyList()
        val list = mutableListOf<SavingsGoal>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val target = o.optDouble("targetAmount", Double.NaN)
            val current = o.optDouble("currentAmount", 0.0)
            if (!target.isFinite() || target < 0.0) continue
            list.add(
                SavingsGoal(
                    id = o.optLong("id", 0L).coerceAtLeast(0L),
                    title = o.optString("title", ""),
                    targetAmount = target,
                    currentAmount = current.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                    deadlineDate = o.optString("deadlineDate", ""),
                    iconKey = o.optString("iconKey", "vacation"),
                    colorHex = o.optLong("colorHex", 0xFF059669L),
                    note = o.optString("note", "")
                )
            )
        }
        return list
    }
}
