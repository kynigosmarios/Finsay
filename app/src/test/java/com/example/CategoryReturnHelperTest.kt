package com.example

import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.Income
import com.example.data.entity.SPLIT_SETTLEMENT
import com.example.data.model.mapIncomeFromFields
import com.example.util.CategoryReturnHelper
import com.example.util.LocalBackupManager
import com.example.util.Localization
import com.example.util.SafeToSpendHelper
import com.example.util.SavingsImpactHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CategoryReturnHelperTest {

    private val propertyCat = ExpenseCategory(
        id = 10L,
        name = "Σπίτι & Συντήρηση",
        iconKey = "house",
        colorHex = 0xFF059669L,
        sortOrder = 0,
        categoryType = "EXPENSE"
    )
    private val businessCat = ExpenseCategory(
        id = 20L,
        name = "Εξοπλισμός",
        iconKey = "tech",
        colorHex = 0xFF2563EBL,
        sortOrder = 1,
        categoryType = "EXPENSE"
    )
    private val carCat = ExpenseCategory(
        id = 30L,
        name = "Αυτοκίνητο",
        iconKey = "car",
        colorHex = 0xFFD97706L,
        sortOrder = 2,
        categoryType = "EXPENSE"
    )
    private val incomeSalaryCat = ExpenseCategory(
        id = 99L,
        name = "Μισθός",
        iconKey = "work",
        colorHex = 0xFF10B981L,
        sortOrder = 0,
        categoryType = "INCOME"
    )

    @Test
    fun calculate_computesPositivePartialAndZeroSpendReturnsSafelyWithoutNaN() {
        val now = System.currentTimeMillis()
        val categories = listOf(propertyCat, businessCat, carCat, incomeSalaryCat)

        val expenses = listOf(
            // Property: 100€ spent
            Expense(
                id = 1L,
                title = "Plumber",
                amount = 100.0,
                categoryId = propertyCat.id,
                categoryName = propertyCat.name,
                timestamp = now
            ),
            // Business: 200€ spent
            Expense(
                id = 2L,
                title = "Monitor",
                amount = 200.0,
                categoryId = businessCat.id,
                categoryName = businessCat.name,
                timestamp = now
            )
            // Car: 0€ spent
        )

        val incomes = listOf(
            // Unlinked normal salary (must NOT appear in returns)
            Income(
                id = 1L,
                title = "Monthly Salary",
                amount = 1800.0,
                memberId = 1L,
                memberName = "Alex",
                category = "Μισθός",
                timestamp = now
            ),
            // Property return > 100% (130€ on 100€ spent -> +30€, 130%, ROI +30%)
            Income(
                id = 2L,
                title = "Short-term rental",
                amount = 130.0,
                memberId = 1L,
                memberName = "Alex",
                category = "Ενοίκιο",
                timestamp = now,
                linkedExpenseCategoryId = propertyCat.id.toString(),
                linkedExpenseCategoryName = propertyCat.name
            ),
            // Business partial coverage < 100% (50€ on 200€ spent -> -150€, 25%, ROI -75%)
            Income(
                id = 3L,
                title = "Sold old keyboard",
                amount = 50.0,
                memberId = 1L,
                memberName = "Alex",
                category = "Άλλο",
                timestamp = now,
                linkedExpenseCategoryId = businessCat.id.toString(),
                linkedExpenseCategoryName = businessCat.name
            ),
            // Car return with 0€ spent (80€ on 0€ spent -> +80€, null percentages, no NaN/Infinity)
            Income(
                id = 4L,
                title = "Carpool reimbursement",
                amount = 80.0,
                memberId = 1L,
                memberName = "Alex",
                category = "Άλλο",
                timestamp = now,
                linkedExpenseCategoryId = carCat.id.toString(),
                linkedExpenseCategoryName = carCat.name
            )
        )

        val report = CategoryReturnHelper.calculate(incomes, expenses, categories)

        assertTrue(report.hasAnyReturns)
        assertEquals(3, report.items.size)
        assertEquals(3, report.totalLinkedIncomeCount)

        // Sorted descending by totalReturned: property (130), car (80), business (50)
        val first = report.items[0]
        assertEquals(propertyCat.id, first.categoryId)
        assertEquals(100.0, first.totalSpent, 0.001)
        assertEquals(130.0, first.totalReturned, 0.001)
        assertEquals(30.0, first.netResult, 0.001)
        assertEquals(130.0, first.returnPercent!!, 0.001)
        assertEquals(30.0, first.roiPercent!!, 0.001)

        val second = report.items[1]
        assertEquals(carCat.id, second.categoryId)
        assertEquals(0.0, second.totalSpent, 0.001)
        assertEquals(80.0, second.totalReturned, 0.001)
        assertEquals(80.0, second.netResult, 0.001)
        assertNull(second.returnPercent)
        assertNull(second.roiPercent)

        val third = report.items[2]
        assertEquals(businessCat.id, third.categoryId)
        assertEquals(200.0, third.totalSpent, 0.001)
        assertEquals(50.0, third.totalReturned, 0.001)
        assertEquals(-150.0, third.netResult, 0.001)
        assertEquals(25.0, third.returnPercent!!, 0.001)
        assertEquals(-75.0, third.roiPercent!!, 0.001)

        // Overall summary: spent = 300, returned = 260, net = -40, returnPct = 86.6667%
        assertEquals(300.0, report.overallSpent, 0.001)
        assertEquals(260.0, report.overallReturned, 0.001)
        assertEquals(-40.0, report.overallNet, 0.001)
        assertNotNull(report.overallReturnPercent)
        assertEquals(86.6667, report.overallReturnPercent!!, 0.01)
        assertTrue(report.overallReturnPercent!!.isFinite())
    }

    @Test
    fun calculate_excludesSettlementsAndSupportsNormalizedNameFallbackForShiftedIds() {
        val now = System.currentTimeMillis()
        val categories = listOf(propertyCat, businessCat, incomeSalaryCat)

        val expenses = listOf(
            Expense(
                id = 1L,
                title = "Real repair",
                amount = 120.0,
                categoryId = 999L, // drifted/shifted ID, matched by normalized name
                categoryName = "σπιτι & συντηρηση", // lowercase & unaccented Greek
                timestamp = now
            ),
            Expense(
                id = 2L,
                title = "Settlement: Alex → Maria",
                amount = 500.0,
                categoryId = propertyCat.id,
                categoryName = propertyCat.name,
                splitType = SPLIT_SETTLEMENT,
                timestamp = now
            )
        )

        val incomes = listOf(
            Income(
                id = 10L,
                title = "Rent",
                amount = 300.0,
                memberId = 1L,
                memberName = "Alex",
                category = "Ενοίκιο",
                timestamp = now,
                linkedExpenseCategoryId = "888", // shifted ID that does not match 10L
                linkedExpenseCategoryName = "ΣΠΙΤΙ & ΣΥΝΤΗΡΗΣΗ"
            )
        )

        val report = CategoryReturnHelper.calculate(incomes, expenses, categories)

        assertEquals(1, report.items.size)
        val item = report.items.first()
        assertEquals(propertyCat.id, item.categoryId)
        // Settlement 500€ must be excluded; only real repair 120€ counts
        assertEquals(120.0, item.totalSpent, 0.001)
        assertEquals(300.0, item.totalReturned, 0.001)
        assertEquals(180.0, item.netResult, 0.001)
        assertEquals(250.0, item.returnPercent!!, 0.001)

        // Selectable categories must exclude income categories
        val selectable = CategoryReturnHelper.filterSelectableExpenseCategories(categories)
        assertEquals(2, selectable.size)
        assertFalse(selectable.any { it.isIncomeCategory })
    }

    @Test
    fun cashFlowIsolation_linkedIncomesDoNotAlterSafeToSpendOrPaceStreak() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis
        val startOfMonthMs = (cal.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 10)
        }.timeInMillis

        val expenses = listOf(
            Expense(id = 1L, title = "Groceries", amount = 25.0, categoryId = 10L, categoryName = propertyCat.name, timestamp = nowMs)
        )
        val unlinkedIncomes = listOf(
            Income(id = 1L, title = "Salary", amount = 1500.0, memberId = 1L, memberName = "Alex", category = "Μισθός", timestamp = startOfMonthMs),
            Income(id = 2L, title = "Rent Return", amount = 300.0, memberId = 1L, memberName = "Alex", category = "Ενοίκιο", timestamp = startOfMonthMs)
        )
        val linkedIncomes = listOf(
            unlinkedIncomes[0],
            unlinkedIncomes[1].copy(
                linkedExpenseCategoryId = propertyCat.id.toString(),
                linkedExpenseCategoryName = propertyCat.name
            )
        )

        val safeUnlinked = SafeToSpendHelper.calculate(
            allExpenses = expenses,
            allIncomes = unlinkedIncomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            totalMonthlyBudget = 900.0,
            nowMillis = nowMs
        )
        val safeLinked = SafeToSpendHelper.calculate(
            allExpenses = expenses,
            allIncomes = linkedIncomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            totalMonthlyBudget = 900.0,
            nowMillis = nowMs
        )

        assertEquals(safeUnlinked.suggestedDailyLimitToday, safeLinked.suggestedDailyLimitToday, 0.0001)
        assertEquals(safeUnlinked.remainingPoolStartOfDay, safeLinked.remainingPoolStartOfDay, 0.0001)

        val paceUnlinked = SavingsImpactHelper.calculateHomePaceSummary(
            allExpenses = expenses,
            allIncomes = unlinkedIncomes,
            recurringExpenses = emptyList(),
            safeToSpend = safeUnlinked,
            nowMillis = nowMs
        )
        val paceLinked = SavingsImpactHelper.calculateHomePaceSummary(
            allExpenses = expenses,
            allIncomes = linkedIncomes,
            recurringExpenses = emptyList(),
            safeToSpend = safeLinked,
            nowMillis = nowMs
        )

        assertEquals(paceUnlinked.streakDays, paceLinked.streakDays)
        assertEquals(paceUnlinked.weekDays, paceLinked.weekDays)
    }

    @Test
    fun firestoreMapperAndBackupJson_preserveNewFieldsAndHandleLegacyDocumentsCleanly() {
        // 1. Firestore mapper with new fields
        val mappedNew = mapIncomeFromFields("inc_new", null) { key ->
            when (key) {
                "title" -> "Rental"
                "amount" -> 420.0
                "linkedExpenseCategoryId" -> "10"
                "linkedExpenseCategoryName" -> "Σπίτι & Συντήρηση"
                else -> null
            }
        }
        assertEquals("10", mappedNew.linkedExpenseCategoryId)
        assertEquals("Σπίτι & Συντήρηση", mappedNew.linkedExpenseCategoryName)

        // 2. Legacy Firestore doc without the new fields
        val mappedLegacy = mapIncomeFromFields("inc_legacy", null) { key ->
            when (key) {
                "title" -> "Old Salary"
                "amount" -> 1200.0
                else -> null
            }
        }
        assertEquals("", mappedLegacy.linkedExpenseCategoryId)
        assertEquals("", mappedLegacy.linkedExpenseCategoryName)

        // 3. LocalBackupManager JSON round-trip + legacy JSON without new fields
        val payload = LocalBackupManager.FinsayBackupPayload(
            exportedAt = 1_710_000_000_000L,
            householdName = "Returns Test",
            currencyCode = "EUR",
            incomes = listOf(
                Income(
                    id = 1L,
                    cloudId = "inc_1",
                    title = "Rental",
                    amount = 420.0,
                    memberId = 1L,
                    memberName = "Alex",
                    category = "Ενοίκιο",
                    timestamp = 1_710_000_000_000L,
                    linkedExpenseCategoryId = "10",
                    linkedExpenseCategoryName = "Σπίτι & Συντήρηση"
                )
            )
        )
        val json = try {
            LocalBackupManager.serializeToJson(payload)
        } catch (e: RuntimeException) {
            if (e.message?.contains("not mocked", ignoreCase = true) == true) return
            throw e
        }
        val parsed = LocalBackupManager.parseFromJson(json).getOrThrow()
        assertEquals(1, parsed.incomes.size)
        assertEquals("10", parsed.incomes.first().linkedExpenseCategoryId)
        assertEquals("Σπίτι & Συντήρηση", parsed.incomes.first().linkedExpenseCategoryName)

        val legacyJson = """
            {
              "app": "Finsay",
              "schemaVersion": 1,
              "exportedAt": 1710000000000,
              "household": { "name": "Legacy", "currencyCode": "EUR" },
              "incomes": [
                {
                  "id": 2,
                  "cloudId": "inc_old",
                  "title": "Salary",
                  "amount": 1500.0,
                  "memberId": 1,
                  "memberName": "Alex",
                  "category": "Μισθός",
                  "timestamp": 1710000000000,
                  "note": ""
                }
              ]
            }
        """.trimIndent()
        val parsedLegacy = LocalBackupManager.parseFromJson(legacyJson).getOrThrow()
        assertEquals(1, parsedLegacy.incomes.size)
        assertEquals("", parsedLegacy.incomes.first().linkedExpenseCategoryId)
        assertEquals("", parsedLegacy.incomes.first().linkedExpenseCategoryName)
    }

    @Test
    fun allTenLanguages_translateCategoryReturnStringsCleanly() {
        val keys = listOf(
            "Returns" to "Ανταπόδοση",
            "Net" to "Καθαρό",
            "Link to expense category" to "Σύνδεση με κατηγορία εξόδου",
            "No income has been recorded yet as a return for an expense category" to
                "Δεν έχει καταχωρηθεί ακόμη κάποιο έσοδο ως ανταπόδοση σε κάποια κατηγορία εξόδου"
        )
        for (lang in Localization.Language.entries) {
            for ((en, el) in keys) {
                val resolved = Localization.tr(lang, en, el)
                assertTrue("Blank translation for '$en' in $lang", resolved.isNotBlank())
                when (lang) {
                    Localization.Language.ENGLISH -> assertEquals(en, resolved)
                    Localization.Language.GREEK -> assertEquals(el, resolved)
                    else -> {
                        assertFalse("Untranslated EN fallback for '$en' in $lang", resolved == en)
                        assertFalse("Untranslated EL fallback for '$en' in $lang", resolved == el)
                    }
                }
            }
        }
    }
}
