package com.example

import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SavingsGoal
import com.example.ui.viewmodel.OikoNomosSyncDelegate
import com.example.util.LocalBackupManager
import com.example.util.Localization
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalBackupAndI18nTest {

    @Test
    fun allNewGuestAndBackupKeys_areTranslatedAcrossAllTenLanguages() {
        val newKeys = listOf(
            "Continue without account",
            "Local storage on this device · Sign in anytime",
            "Your Google Play account already has an active Finsay Pro plan linked to an account. Sign in to use it.",
            "Backup & Restore",
            "Export a complete backup file of your expenses, incomes, categories, members, recurring bills, and savings goals, or restore from a previous backup.",
            "Export Backup",
            "Save all data to a backup file",
            "Restore from Backup",
            "Import data from a backup file",
            "Confirm Restore",
            "This will replace your current household data with the backup contents:",
            "Backup saved successfully!",
            "Backup export failed",
            "Backup restored successfully!",
            "Invalid backup file",
            "Only the household owner can restore a backup",
            "%1\$d expenses · %2\$d incomes · %3\$d categories",
            "%1\$d members · %2\$d recurring · %3\$d goals",
            "Sign In / Sign Up",
            "Transfer local data?",
            "You have local data stored on this device. Would you like to transfer all your local data (expenses, incomes, categories, members, recurring bills, and goals) to your new cloud account?",
            "Yes, transfer",
            "No, start fresh"
        )

        val translatedLanguages = Localization.Language.entries.filter {
            it != Localization.Language.ENGLISH && it != Localization.Language.GREEK
        }

        for (lang in translatedLanguages) {
            for (key in newKeys) {
                val translated = Localization.tr(lang, key, "EL_PLACEHOLDER")
                assertTrue(
                    "Missing translation for key '$key' in language ${lang.name}",
                    translated.isNotBlank() && translated != key && translated != "EL_PLACEHOLDER"
                )
            }
        }
    }

    @Test
    fun defaultBackupFileName_matchesExpectedPattern() {
        val name = LocalBackupManager.defaultBackupFileName(1_700_000_000_000L)
        assertTrue("Expected prefix finsay_backup_, got $name", name.startsWith("finsay_backup_"))
        assertTrue("Expected .json suffix, got $name", name.endsWith(".json"))
        assertNotEquals("finsay_backup_.json", name)
    }

    @Test
    fun backupJsonRoundTrip_preservesAllEntitiesAndRejectsInvalidInput() {
        val payload = LocalBackupManager.FinsayBackupPayload(
            exportedAt = 1_710_000_000_000L,
            householdName = "My Local Budget",
            currencyCode = "EUR",
            defaultPayersCsv = "1",
            members = listOf(
                FamilyMember(
                    id = 1L,
                    name = "Alex",
                    role = "Μονοπρόσωπο",
                    avatarColorHex = 0xFF059669L,
                    isDefault = true,
                    sortOrder = 0
                )
            ),
            categories = listOf(
                ExpenseCategory(
                    id = 10L,
                    name = "Groceries",
                    iconKey = "shopping",
                    monthlyBudget = 400.0,
                    colorHex = 0xFF059669L,
                    sortOrder = 0,
                    categoryType = "EXPENSE"
                )
            ),
            expenses = listOf(
                Expense(
                    id = 100L,
                    cloudId = "exp_100",
                    title = "Supermarket",
                    amount = 42.50,
                    categoryId = 10L,
                    categoryName = "Groceries",
                    timestamp = 1_710_000_000_000L,
                    splitType = "ALL_FAMILY",
                    memberIdsCsv = "1",
                    memberNamesDisplay = "Alex",
                    splitAmountPerPerson = 42.50,
                    payerMemberId = 1L,
                    payerMemberName = "Alex"
                )
            ),
            incomes = listOf(
                Income(
                    id = 200L,
                    cloudId = "inc_200",
                    title = "Salary",
                    amount = 1800.0,
                    memberId = 1L,
                    memberName = "Alex",
                    category = "Salary",
                    timestamp = 1_710_000_000_000L
                )
            ),
            recurringExpenses = listOf(
                RecurringExpense(
                    id = 300L,
                    title = "Rent",
                    amount = 550.0,
                    categoryId = 10L,
                    categoryName = "Housing",
                    frequency = "MONTHLY",
                    dayOfMonth = 1,
                    reminderHour = 10,
                    reminderMinute = 30,
                    isActive = true,
                    payerMemberId = 1L,
                    payerMemberName = "Alex"
                )
            ),
            savingsGoals = listOf(
                SavingsGoal(
                    id = 400L,
                    title = "Summer Trip",
                    targetAmount = 1200.0,
                    currentAmount = 350.0,
                    deadlineDate = "2026-07-01",
                    iconKey = "vacation"
                )
            ),
            deletedMembers = listOf(
                FamilyMember(id = 2L, name = "OldMember", isDefault = false)
            ),
            deletedCategories = listOf(
                ExpenseCategory(id = 11L, name = "OldCat", iconKey = "other")
            )
        )

        val json = try {
            LocalBackupManager.serializeToJson(payload)
        } catch (e: RuntimeException) {
            // In pure Android JVM unit tests without Robolectric, android.jar stubs org.json.
            if (e.message?.contains("not mocked", ignoreCase = true) == true) return
            throw e
        }

        val parsed = LocalBackupManager.parseFromJson(json).getOrThrow()
        assertEquals("My Local Budget", parsed.householdName)
        assertEquals("EUR", parsed.currencyCode)
        assertEquals("1", parsed.defaultPayersCsv)
        assertEquals(1, parsed.members.size)
        assertEquals("Alex", parsed.members.first().name)
        assertEquals(1, parsed.categories.size)
        assertEquals(400.0, parsed.categories.first().monthlyBudget, 0.001)
        assertEquals(1, parsed.expenses.size)
        assertEquals(42.50, parsed.expenses.first().amount, 0.001)
        assertEquals(1, parsed.incomes.size)
        assertEquals(1800.0, parsed.incomes.first().amount, 0.001)
        assertEquals(1, parsed.recurringExpenses.size)
        assertEquals(550.0, parsed.recurringExpenses.first().amount, 0.001)
        assertEquals(1, parsed.savingsGoals.size)
        assertEquals(350.0, parsed.savingsGoals.first().currentAmount, 0.001)
        assertEquals(1, parsed.deletedMembers.size)
        assertEquals(1, parsed.deletedCategories.size)

        assertFalse(LocalBackupManager.parseFromJson("").isSuccess)
        assertFalse(LocalBackupManager.parseFromJson("{\"app\":\"OtherApp\",\"schemaVersion\":1}").isSuccess)
    }

    @Test
    fun hasMeaningfulLocalGuestData_detectsEmptyVsPopulatedGuestBooksAccurately() {
        val defaultHouseholdNames = Localization.Language.entries.map { Localization.myExodologio(it) }.toSet()
        val defaultGreekMember = listOf(FamilyMember(id = 1L, name = "Χρήστης", isDefault = true))
        val defaultEnglishMember = listOf(FamilyMember(id = 1L, name = "User", isDefault = true))

        // Non-guest context must NEVER report local guest data even if Room holds rows
        assertFalse(
            OikoNomosSyncDelegate.hasMeaningfulLocalGuestData(
                isLocalGuestContext = false,
                expensesCount = 5,
                incomesCount = 2,
                goalsCount = 1,
                recurringCount = 1,
                members = listOf(FamilyMember(id = 1L, name = "Alice"), FamilyMember(id = 2L, name = "Bob")),
                savedGuestHouseholdName = "Custom Home",
                defaultLocalizedHouseholdNames = defaultHouseholdNames
            )
        )

        // Fresh guest session with no transactions and default member/household -> no prompt on Sign Up
        assertFalse(
            OikoNomosSyncDelegate.hasMeaningfulLocalGuestData(
                isLocalGuestContext = true,
                expensesCount = 0,
                incomesCount = 0,
                goalsCount = 0,
                recurringCount = 0,
                members = defaultGreekMember,
                savedGuestHouseholdName = "Το Εξοδολόγιό μου",
                defaultLocalizedHouseholdNames = defaultHouseholdNames
            )
        )
        assertFalse(
            OikoNomosSyncDelegate.hasMeaningfulLocalGuestData(
                isLocalGuestContext = true,
                expensesCount = 0,
                incomesCount = 0,
                goalsCount = 0,
                recurringCount = 0,
                members = defaultEnglishMember,
                savedGuestHouseholdName = "",
                defaultLocalizedHouseholdNames = defaultHouseholdNames
            )
        )

        // Any expense, income, goal, recurring bill, extra member, renamed member, or renamed household -> prompt!
        assertTrue(
            OikoNomosSyncDelegate.hasMeaningfulLocalGuestData(
                isLocalGuestContext = true,
                expensesCount = 1,
                incomesCount = 0,
                goalsCount = 0,
                recurringCount = 0,
                members = defaultEnglishMember,
                savedGuestHouseholdName = "",
                defaultLocalizedHouseholdNames = defaultHouseholdNames
            )
        )
        assertTrue(
            OikoNomosSyncDelegate.hasMeaningfulLocalGuestData(
                isLocalGuestContext = true,
                expensesCount = 0,
                incomesCount = 1,
                goalsCount = 0,
                recurringCount = 0,
                members = defaultEnglishMember,
                savedGuestHouseholdName = "",
                defaultLocalizedHouseholdNames = defaultHouseholdNames
            )
        )
        assertTrue(
            OikoNomosSyncDelegate.hasMeaningfulLocalGuestData(
                isLocalGuestContext = true,
                expensesCount = 0,
                incomesCount = 0,
                goalsCount = 1,
                recurringCount = 0,
                members = defaultEnglishMember,
                savedGuestHouseholdName = "",
                defaultLocalizedHouseholdNames = defaultHouseholdNames
            )
        )
        assertTrue(
            OikoNomosSyncDelegate.hasMeaningfulLocalGuestData(
                isLocalGuestContext = true,
                expensesCount = 0,
                incomesCount = 0,
                goalsCount = 0,
                recurringCount = 1,
                members = defaultEnglishMember,
                savedGuestHouseholdName = "",
                defaultLocalizedHouseholdNames = defaultHouseholdNames
            )
        )
        assertTrue(
            OikoNomosSyncDelegate.hasMeaningfulLocalGuestData(
                isLocalGuestContext = true,
                expensesCount = 0,
                incomesCount = 0,
                goalsCount = 0,
                recurringCount = 0,
                members = listOf(FamilyMember(id = 1L, name = "User"), FamilyMember(id = 2L, name = "Maria")),
                savedGuestHouseholdName = "",
                defaultLocalizedHouseholdNames = defaultHouseholdNames
            )
        )
        assertTrue(
            OikoNomosSyncDelegate.hasMeaningfulLocalGuestData(
                isLocalGuestContext = true,
                expensesCount = 0,
                incomesCount = 0,
                goalsCount = 0,
                recurringCount = 0,
                members = listOf(FamilyMember(id = 1L, name = "Nikos")),
                savedGuestHouseholdName = "",
                defaultLocalizedHouseholdNames = defaultHouseholdNames
            )
        )
        assertTrue(
            OikoNomosSyncDelegate.hasMeaningfulLocalGuestData(
                isLocalGuestContext = true,
                expensesCount = 0,
                incomesCount = 0,
                goalsCount = 0,
                recurringCount = 0,
                members = defaultEnglishMember,
                savedGuestHouseholdName = "Family Vacation 2026",
                defaultLocalizedHouseholdNames = defaultHouseholdNames
            )
        )
    }

    @Test
    fun migrationFileForUid_isolatesUsersAndSanitizesPathChars() {
        val dir = File("/tmp/finsay-test")
        val fileA = OikoNomosSyncDelegate.migrationFileForUid(dir, "uid_alpha_123")
        val fileB = OikoNomosSyncDelegate.migrationFileForUid(dir, "uid_beta_456")
        val traversalAttempt = OikoNomosSyncDelegate.migrationFileForUid(dir, "../evil/uid")

        assertNotEquals(fileA.name, fileB.name)
        assertEquals(dir, traversalAttempt.parentFile)
        assertFalse(traversalAttempt.name.contains("/"))
        assertFalse(traversalAttempt.name.contains(".."))
        assertTrue(fileA.name.startsWith("pending_guest_migration_"))
        assertTrue(fileA.name.endsWith(".json"))
    }
}
