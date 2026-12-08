package com.example

import com.example.billing.BillingManager
import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.data.model.Household
import com.example.util.ExpenseSplitRulesHelper
import com.example.util.FreePlanLimitsHelper
import com.example.util.HouseholdSplitConfig
import com.example.util.ProEntitlementHelper
import com.example.util.SettleUpCalculator
import com.example.util.toSplitConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExpenseSplitAndSharedProTest {

    private fun ts(year: Int, month1Based: Int, day: Int = 15): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun member(id: Long, name: String, role: String = "PARENT") = FamilyMember(
        id = id,
        name = name,
        role = role,
        avatarColorHex = 0xFF0F766E
    )

    private fun commonExpense(
        id: Long,
        amount: Double,
        payerId: Long,
        timestamp: Long = ts(2026, 6, 10)
    ) = Expense(
        id = id,
        title = "Groceries",
        amount = amount,
        categoryId = 1L,
        categoryName = "Food",
        timestamp = timestamp,
        splitType = "ALL_FAMILY",
        memberIdsCsv = "",
        memberNamesDisplay = "All",
        payerMemberId = payerId,
        payerMemberName = "Payer$payerId",
        payerMemberIdsCsv = payerId.toString()
    )

    private fun personalExpense(
        id: Long,
        amount: Double,
        beneficiaryId: Long,
        payerId: Long,
        timestamp: Long = ts(2026, 6, 12)
    ) = Expense(
        id = id,
        title = "Personal",
        amount = amount,
        categoryId = 2L,
        categoryName = "Personal",
        timestamp = timestamp,
        splitType = "SPECIFIC_MEMBERS",
        memberIdsCsv = beneficiaryId.toString(),
        memberNamesDisplay = "Member$beneficiaryId",
        payerMemberId = payerId,
        payerMemberName = "Payer$payerId",
        payerMemberIdsCsv = payerId.toString()
    )

    @Test
    fun `60-40 default split applies to common expenses and Settle-Up transfers`() {
        val nikos = member(1L, "Nikos")
        val maria = member(2L, "Maria")
        val members = listOf(nikos, maria)

        val splitConfig = HouseholdSplitConfig(
            defaultPercentages = mapOf(1L to 60.0, 2L to 40.0)
        )
        val expenses = listOf(commonExpense(1L, 100.0, payerId = 1L))

        val result = SettleUpCalculator.calculate(expenses, members, splitConfig)
        val nikosBal = result.memberSummaries.first { it.member.id == 1L }
        val mariaBal = result.memberSummaries.first { it.member.id == 2L }

        assertEquals(100.0, nikosBal.totalPaid, 0.01)
        assertEquals(60.0, nikosBal.totalShare, 0.01)
        assertEquals(40.0, nikosBal.netBalance, 0.01)

        assertEquals(0.0, mariaBal.totalPaid, 0.01)
        assertEquals(40.0, mariaBal.totalShare, 0.01)
        assertEquals(-40.0, mariaBal.netBalance, 0.01)

        assertEquals(1, result.transfers.size)
        assertEquals(2L, result.transfers[0].fromMember.id)
        assertEquals(1L, result.transfers[0].toMember.id)
        assertEquals(40.0, result.transfers[0].amount, 0.01)
    }

    @Test
    fun `50-50-0-0 family split assigns 0 share to children and splits common expenses between parents`() {
        val mom = member(1L, "Mom", "PARENT")
        val dad = member(2L, "Dad", "PARENT")
        val kid1 = member(3L, "Kid 1", "CHILD")
        val kid2 = member(4L, "Kid 2", "CHILD")
        val members = listOf(mom, dad, kid1, kid2)

        val parentsOnly = ExpenseSplitRulesHelper.buildParentsOnlyPercentages(members)
        assertTrue(ExpenseSplitRulesHelper.validatePercentages(parentsOnly))
        assertEquals(50.0, parentsOnly[1L] ?: -1.0, 0.01)
        assertEquals(50.0, parentsOnly[2L] ?: -1.0, 0.01)
        assertEquals(0.0, parentsOnly[3L] ?: -1.0, 0.01)
        assertEquals(0.0, parentsOnly[4L] ?: -1.0, 0.01)

        val config = HouseholdSplitConfig(defaultPercentages = parentsOnly)
        val expenses = listOf(commonExpense(1L, 200.0, payerId = 1L))
        val result = SettleUpCalculator.calculate(expenses, members, config)

        assertEquals(100.0, result.memberSummaries.first { it.member.id == 1L }.totalShare, 0.01)
        assertEquals(100.0, result.memberSummaries.first { it.member.id == 2L }.totalShare, 0.01)
        assertEquals(0.0, result.memberSummaries.first { it.member.id == 3L }.totalShare, 0.01)
        assertEquals(0.0, result.memberSummaries.first { it.member.id == 4L }.totalShare, 0.01)

        assertEquals(1, result.transfers.size)
        assertEquals(2L, result.transfers[0].fromMember.id)
        assertEquals(1L, result.transfers[0].toMember.id)
        assertEquals(100.0, result.transfers[0].amount, 0.01)
    }

    @Test
    fun `month-specific rules preserve historical months when agreement changes`() {
        val nikos = member(1L, "Nikos")
        val maria = member(2L, "Maria")
        val members = listOf(nikos, maria)

        val config = HouseholdSplitConfig(
            defaultPercentages = mapOf(1L to 50.0, 2L to 50.0),
            monthlyPercentages = mapOf(
                "2026-05" to mapOf(1L to 50.0, 2L to 50.0),
                "2026-06" to mapOf(1L to 60.0, 2L to 40.0),
                "2026-07" to mapOf(1L to 60.0, 2L to 40.0),
                "2026-08" to mapOf(1L to 60.0, 2L to 40.0)
            )
        )

        val mayShare = ExpenseSplitRulesHelper.allocateCommonExpense(100.0, ts(2026, 5, 10), members, config)
        val juneShare = ExpenseSplitRulesHelper.allocateCommonExpense(100.0, ts(2026, 6, 10), members, config)
        val aprilShare = ExpenseSplitRulesHelper.allocateCommonExpense(100.0, ts(2026, 4, 10), members, config)

        assertEquals(50.0, mayShare[1L] ?: -1.0, 0.01)
        assertEquals(50.0, mayShare[2L] ?: -1.0, 0.01)

        assertEquals(60.0, juneShare[1L] ?: -1.0, 0.01)
        assertEquals(40.0, juneShare[2L] ?: -1.0, 0.01)

        // April falls back cleanly to default (50-50)
        assertEquals(50.0, aprilShare[1L] ?: -1.0, 0.01)
        assertEquals(50.0, aprilShare[2L] ?: -1.0, 0.01)

        // Combined calculation across May + June sums exact per-month fair shares: Nikos 110, Maria 90
        val combined = SettleUpCalculator.calculate(
            expenses = listOf(
                commonExpense(1L, 100.0, payerId = 1L, timestamp = ts(2026, 5, 10)),
                commonExpense(2L, 100.0, payerId = 1L, timestamp = ts(2026, 6, 10))
            ),
            members = members,
            splitConfig = config
        )
        assertEquals(110.0, combined.memberSummaries.first { it.member.id == 1L }.totalShare, 0.01)
        assertEquals(90.0, combined.memberSummaries.first { it.member.id == 2L }.totalShare, 0.01)
    }

    @Test
    fun `individual member expenses and settlements are NOT altered by proportional split rules`() {
        val nikos = member(1L, "Nikos")
        val maria = member(2L, "Maria")
        val members = listOf(nikos, maria)
        val config = HouseholdSplitConfig(defaultPercentages = mapOf(1L to 70.0, 2L to 30.0))

        // Maria's personal 50€ expense paid by Nikos + 100€ common expense paid by Nikos
        val expenses = listOf(
            commonExpense(1L, 100.0, payerId = 1L),
            personalExpense(2L, 50.0, beneficiaryId = 2L, payerId = 1L)
        )
        val result = SettleUpCalculator.calculate(expenses, members, config)
        // Common 100€ -> Nikos 70€, Maria 30€. Personal 50€ -> 100% Maria.
        // Expected fair share: Nikos 70€, Maria 80€.
        assertEquals(70.0, result.memberSummaries.first { it.member.id == 1L }.totalShare, 0.01)
        assertEquals(80.0, result.memberSummaries.first { it.member.id == 2L }.totalShare, 0.01)
        assertEquals(80.0, result.transfers.first().amount, 0.01)

        // Adding an 80€ settlement from Maria to Nikos zeroes out transfers without distorting fair share
        val settlement = Expense(
            id = 3L,
            title = "Settlement",
            amount = 80.0,
            categoryId = 0L,
            categoryName = "SETTLEMENT",
            timestamp = ts(2026, 6, 20),
            splitType = "SETTLEMENT",
            memberIdsCsv = "1",
            memberNamesDisplay = "Nikos",
            payerMemberId = 2L,
            payerMemberName = "Maria",
            payerMemberIdsCsv = "2"
        )
        val settled = SettleUpCalculator.calculate(expenses + settlement, members, config)
        assertEquals(70.0, settled.memberSummaries.first { it.member.id == 1L }.totalShare, 0.01)
        assertEquals(80.0, settled.memberSummaries.first { it.member.id == 2L }.totalShare, 0.01)
        assertTrue(settled.transfers.isEmpty())
    }

    @Test
    fun `percentage validation rejects invalid sums and renormalizes cleanly if a member is deleted`() {
        assertFalse(ExpenseSplitRulesHelper.validatePercentages(emptyMap()))
        assertFalse(ExpenseSplitRulesHelper.validatePercentages(mapOf(1L to 60.0, 2L to 30.0)))
        assertFalse(ExpenseSplitRulesHelper.validatePercentages(mapOf(1L to -10.0, 2L to 110.0)))
        assertTrue(ExpenseSplitRulesHelper.validatePercentages(mapOf(1L to 100.0, 2L to 0.0)))

        // Config has 3 members (60 / 20 / 20), but member 3 was soft-deleted
        val config = HouseholdSplitConfig(
            defaultPercentages = mapOf(1L to 60.0, 2L to 20.0, 3L to 20.0)
        )
        val active = listOf(member(1L, "Nikos"), member(2L, "Maria"))
        val shares = ExpenseSplitRulesHelper.allocateCommonExpense(100.0, ts(2026, 6, 1), active, config)
        assertEquals(75.0, shares[1L] ?: -1.0, 0.01)
        assertEquals(25.0, shares[2L] ?: -1.0, 0.01)
    }

    @Test
    fun `guest prefs serialization and Household toSplitConfig round-trip cleanly`() {
        val original = HouseholdSplitConfig(
            defaultPercentages = mapOf(1L to 60.0, 2L to 40.0),
            monthlyPercentages = mapOf(
                "2026-05" to mapOf(1L to 50.0, 2L to 50.0)
            )
        )
        val serialized = ExpenseSplitRulesHelper.serializeForPrefs(original)
        val restored = ExpenseSplitRulesHelper.deserializeFromPrefs(serialized)
        assertEquals(original, restored)

        val household = Household(
            id = "h1",
            ownerId = "owner_1",
            expenseSplitDefault = original.toFirestoreDefaultMap(),
            expenseSplitByMonth = original.toFirestoreMonthlyMap()
        )
        assertEquals(original, household.toSplitConfig())
    }

    @Test
    fun `One-Pro-Household grants Pro to invited member ONLY inside designated Pro household`() {
        val proHousehold = Household(
            id = "h_pro",
            name = "Our Home",
            ownerId = "owner_pro",
            memberUids = listOf("owner_pro", "member_free"),
            sharedProActive = true,
            sharedProOwnerUid = "owner_pro"
        )
        val memberPersonalFreeHousehold = Household(
            id = "h_personal",
            name = "My Personal",
            ownerId = "member_free",
            memberUids = listOf("member_free"),
            sharedProActive = false,
            sharedProOwnerUid = ""
        )

        // Invited free member inside the designated Pro household -> Pro features unlocked, NO unlimited personal households
        val inSharedPro = ProEntitlementHelper.evaluateEntitlement(
            currentUid = "member_free",
            hasPersonalPro = false,
            currentHousehold = proHousehold
        )
        assertTrue(inSharedPro.isEffectivePro)
        assertTrue(inSharedPro.hasSharedHouseholdPro)
        assertFalse(inSharedPro.hasPersonalPro)
        assertFalse(inSharedPro.canCreateAdditionalHouseholds)
        assertEquals("h_pro", inSharedPro.sharedProHouseholdId)

        // Same invited member switches to their own free household -> loses Pro immediately!
        val inPersonalFree = ProEntitlementHelper.evaluateEntitlement(
            currentUid = "member_free",
            hasPersonalPro = false,
            currentHousehold = memberPersonalFreeHousehold
        )
        assertFalse(inPersonalFree.isEffectivePro)
        assertFalse(inPersonalFree.hasSharedHouseholdPro)
        assertFalse(inPersonalFree.canCreateAdditionalHouseholds)
        assertNull(inPersonalFree.sharedProHouseholdId)

        // Tampered household where sharedProOwnerUid != ownerId -> rejected
        val tampered = proHousehold.copy(sharedProOwnerUid = "someone_else")
        val tamperedState = ProEntitlementHelper.evaluateEntitlement(
            currentUid = "member_free",
            hasPersonalPro = false,
            currentHousehold = tampered
        )
        assertFalse(tamperedState.isEffectivePro)
    }

    @Test
    fun `switching One-Pro-Household moves shared Pro atomically and enforces max 1 household`() {
        val h1 = Household(
            id = "h1",
            ownerId = "owner_pro",
            memberUids = listOf("owner_pro", "partner"),
            sharedProActive = true,
            sharedProOwnerUid = "owner_pro"
        )
        val h2 = Household(
            id = "h2",
            ownerId = "owner_pro",
            memberUids = listOf("owner_pro", "roommate"),
            sharedProActive = false,
            sharedProOwnerUid = ""
        )
        val foreignHousehold = Household(
            id = "h_other",
            ownerId = "another_creator",
            memberUids = listOf("another_creator", "owner_pro"),
            sharedProActive = false,
            sharedProOwnerUid = ""
        )

        // Switching from h1 -> h2 disables h1 and enables h2
        val switchPlan = ProEntitlementHelper.computeSharedProSwitchPlan(
            ownerUid = "owner_pro",
            hasPersonalPro = true,
            ownedHouseholds = listOf(h1, h2, foreignHousehold),
            targetHouseholdId = "h2"
        )
        assertTrue(switchPlan.isValid)
        assertEquals("h2", switchPlan.targetHouseholdId)
        assertEquals(listOf("h1"), switchPlan.householdIdsToDisable)

        // Disabling shared Pro altogether (target = null) disables h1
        val disablePlan = ProEntitlementHelper.computeSharedProSwitchPlan(
            ownerUid = "owner_pro",
            hasPersonalPro = true,
            ownedHouseholds = listOf(h1, h2),
            targetHouseholdId = null
        )
        assertTrue(disablePlan.isValid)
        assertNull(disablePlan.targetHouseholdId)
        assertEquals(listOf("h1"), disablePlan.householdIdsToDisable)

        // Non-owner cannot enable shared Pro on foreignHousehold
        val foreignPlan = ProEntitlementHelper.computeSharedProSwitchPlan(
            ownerUid = "owner_pro",
            hasPersonalPro = true,
            ownedHouseholds = listOf(h1, foreignHousehold),
            targetHouseholdId = "h_other"
        )
        assertFalse(foreignPlan.isValid)

        // Non-personal-Pro user cannot enable shared Pro even on their own household
        val freeUserPlan = ProEntitlementHelper.computeSharedProSwitchPlan(
            ownerUid = "owner_pro",
            hasPersonalPro = false,
            ownedHouseholds = listOf(h1, h2),
            targetHouseholdId = "h2"
        )
        assertFalse(freeUserPlan.isValid)
    }

    @Test
    fun `legacy finsay_pro_lifetime SKU remains recognized as personal Pro`() {
        assertTrue(BillingManager.isProProduct(listOf(BillingManager.INAPP_LIFETIME)))
        assertTrue(BillingManager.isProProduct(listOf("finsay_pro_lifetime")))
        assertTrue(BillingManager.isProProduct(listOf(BillingManager.SUB_MONTHLY)))
        assertTrue(BillingManager.isProProduct(listOf(BillingManager.SUB_YEARLY)))
        assertFalse(BillingManager.isProProduct(listOf("unknown_sku")))
    }

    @Test
    fun `v1_1_2 Free vs Pro limits match canonical table and monthly OCR quota rolls over per calendar month`() {
        // Voice Input is 100% unlimited on Free
        assertTrue(FreePlanLimitsHelper.IS_VOICE_UNLIMITED_ON_FREE)

        // Expense Categories: Free 8 | Pro unlimited
        assertEquals(8, FreePlanLimitsHelper.MAX_EXPENSE_CATEGORIES)
        assertTrue(FreePlanLimitsHelper.canAddExpenseCategory(isPro = false, currentCount = 7))
        assertFalse(FreePlanLimitsHelper.canAddExpenseCategory(isPro = false, currentCount = 8))
        assertTrue(FreePlanLimitsHelper.canAddExpenseCategory(isPro = true, currentCount = 50))

        // Income Categories: Free 5 | Pro unlimited
        assertEquals(5, FreePlanLimitsHelper.MAX_INCOME_CATEGORIES)
        assertTrue(FreePlanLimitsHelper.canAddIncomeCategory(isPro = false, currentCount = 4))
        assertFalse(FreePlanLimitsHelper.canAddIncomeCategory(isPro = false, currentCount = 5))
        assertTrue(FreePlanLimitsHelper.canAddIncomeCategory(isPro = true, currentCount = 25))

        // Household Members: Free 4 | Pro unlimited
        assertEquals(4, FreePlanLimitsHelper.MAX_HOUSEHOLD_MEMBERS)
        assertTrue(FreePlanLimitsHelper.canAddHouseholdMember(isPro = false, currentCount = 3))
        assertFalse(FreePlanLimitsHelper.canAddHouseholdMember(isPro = false, currentCount = 4))
        assertTrue(FreePlanLimitsHelper.canAddHouseholdMember(isPro = true, currentCount = 12))

        // Owned Households: Free 1 | Personal Pro unlimited
        assertEquals(1, FreePlanLimitsHelper.MAX_OWNED_HOUSEHOLDS)
        assertTrue(FreePlanLimitsHelper.canCreateAdditionalHousehold(canCreateMultiple = false, currentOwnedCount = 0))
        assertFalse(FreePlanLimitsHelper.canCreateAdditionalHousehold(canCreateMultiple = false, currentOwnedCount = 1))
        assertTrue(FreePlanLimitsHelper.canCreateAdditionalHousehold(canCreateMultiple = true, currentOwnedCount = 5))

        // Recurring Expenses (Bill Reminders): Free 3 active | Pro unlimited
        assertEquals(3, FreePlanLimitsHelper.MAX_ACTIVE_RECURRING_EXPENSES)
        assertTrue(FreePlanLimitsHelper.canAddActiveRecurringExpense(isPro = false, activeCount = 2))
        assertFalse(FreePlanLimitsHelper.canAddActiveRecurringExpense(isPro = false, activeCount = 3))
        assertTrue(FreePlanLimitsHelper.canAddActiveRecurringExpense(isPro = true, activeCount = 20))

        // Savings Goals: Free 2 active | Pro unlimited (completed goals do not consume active slots)
        assertEquals(2, FreePlanLimitsHelper.MAX_ACTIVE_SAVINGS_GOALS)
        assertTrue(FreePlanLimitsHelper.canAddActiveSavingsGoal(isPro = false, activeCount = 1))
        assertFalse(FreePlanLimitsHelper.canAddActiveSavingsGoal(isPro = false, activeCount = 2))
        assertTrue(FreePlanLimitsHelper.canAddActiveSavingsGoal(isPro = true, activeCount = 15))
        assertTrue(FreePlanLimitsHelper.isSavingsGoalActive(targetAmount = 500.0, currentAmount = 499.99))
        assertFalse(FreePlanLimitsHelper.isSavingsGoalActive(targetAmount = 500.0, currentAmount = 500.0))
        assertFalse(FreePlanLimitsHelper.isSavingsGoalActive(targetAmount = 500.0, currentAmount = 650.0))

        // Receipt Scanning (OCR & QR): Free 10/month | Pro unlimited
        assertEquals(10, FreePlanLimitsHelper.MAX_MONTHLY_OCR_SCANS)
        assertTrue(FreePlanLimitsHelper.canPerformReceiptScan(isPro = false, usedThisMonth = 0))
        assertTrue(FreePlanLimitsHelper.canPerformReceiptScan(isPro = false, usedThisMonth = 9))
        assertFalse(FreePlanLimitsHelper.canPerformReceiptScan(isPro = false, usedThisMonth = 10))
        assertFalse(FreePlanLimitsHelper.canPerformReceiptScan(isPro = false, usedThisMonth = 14))
        assertTrue(FreePlanLimitsHelper.canPerformReceiptScan(isPro = true, usedThisMonth = 999))

        assertEquals(10, FreePlanLimitsHelper.remainingReceiptScans(isPro = false, usedThisMonth = 0))
        assertEquals(1, FreePlanLimitsHelper.remainingReceiptScans(isPro = false, usedThisMonth = 9))
        assertEquals(0, FreePlanLimitsHelper.remainingReceiptScans(isPro = false, usedThisMonth = 10))
        assertEquals(0, FreePlanLimitsHelper.remainingReceiptScans(isPro = false, usedThisMonth = 25))
        assertNull(FreePlanLimitsHelper.remainingReceiptScans(isPro = true, usedThisMonth = 10))

        // Calendar-month key rolls over cleanly across months and years
        val mayKey = FreePlanLimitsHelper.ocrQuotaPrefsKeyForTimestamp(ts(2026, 5, 31))
        val juneKey = FreePlanLimitsHelper.ocrQuotaPrefsKeyForTimestamp(ts(2026, 6, 1))
        val nextYearJanKey = FreePlanLimitsHelper.ocrQuotaPrefsKeyForTimestamp(ts(2027, 1, 1))
        assertEquals("monthly_ocr_scan_usage_2026-05", mayKey)
        assertEquals("monthly_ocr_scan_usage_2026-06", juneKey)
        assertEquals("monthly_ocr_scan_usage_2027-01", nextYearJanKey)
        assertTrue(mayKey != juneKey && juneKey != nextYearJanKey)
    }

    @Test
    fun `cent-exact Largest Remainder allocation eliminates rounding drift and preserves strict 0 percent shares`() {
        val m1 = member(1L, "Alice")
        val m2 = member(2L, "Bob")
        val m3 = member(3L, "Charlie")
        val m4 = member(4L, "Child", "CHILD")

        // 100.00 / 3 equal -> 33.34 + 33.33 + 33.33 = 100.00 exactly
        val threeWay = ExpenseSplitRulesHelper.allocateCommonExpense(
            amount = 100.00,
            timestampMillis = ts(2026, 6, 15),
            activeMembers = listOf(m1, m2, m3),
            splitConfig = null
        )
        assertEquals(33.34, threeWay[1L] ?: -1.0, 0.0001)
        assertEquals(33.33, threeWay[2L] ?: -1.0, 0.0001)
        assertEquals(33.33, threeWay[3L] ?: -1.0, 0.0001)
        assertEquals(10000L, kotlin.math.round(threeWay.values.sum() * 100.0).toLong())

        // 10.01 / 50-50 -> 5.01 + 5.00 = 10.01 exactly
        val oddCent = ExpenseSplitRulesHelper.allocateCommonExpense(
            amount = 10.01,
            timestampMillis = ts(2026, 6, 15),
            activeMembers = listOf(m1, m2),
            splitConfig = HouseholdSplitConfig(defaultPercentages = mapOf(1L to 50.0, 2L to 50.0))
        )
        assertEquals(5.01, oddCent[1L] ?: -1.0, 0.0001)
        assertEquals(5.00, oddCent[2L] ?: -1.0, 0.0001)
        assertEquals(1001L, kotlin.math.round(oddCent.values.sum() * 100.0).toLong())

        // 0.01 with 50-50-0-0 -> 0%-weight members strictly receive 0.0, total is exact 0.01
        val pennyFamily = ExpenseSplitRulesHelper.allocateCommonExpense(
            amount = 0.01,
            timestampMillis = ts(2026, 6, 15),
            activeMembers = listOf(m1, m2, m3, m4),
            splitConfig = HouseholdSplitConfig(
                defaultPercentages = mapOf(1L to 50.0, 2L to 50.0, 3L to 0.0, 4L to 0.0)
            )
        )
        assertEquals(0.01, pennyFamily[1L] ?: -1.0, 0.0001)
        assertEquals(0.0, pennyFamily[2L] ?: -1.0, 0.0001)
        assertEquals(0.0, pennyFamily[3L] ?: -1.0, 0.0001)
        assertEquals(0.0, pennyFamily[4L] ?: -1.0, 0.0001)
        assertEquals(1L, kotlin.math.round(pennyFamily.values.sum() * 100.0).toLong())
    }

    @Test
    fun `Shared Pro switch plan suppresses redundant Firestore writes when state already matches`() {
        val h1Active = Household(
            id = "h1",
            ownerId = "owner_pro",
            memberUids = listOf("owner_pro", "partner"),
            sharedProActive = true,
            sharedProOwnerUid = "owner_pro"
        )
        val h2Inactive = Household(
            id = "h2",
            ownerId = "owner_pro",
            memberUids = listOf("owner_pro", "roommate"),
            sharedProActive = false,
            sharedProOwnerUid = ""
        )

        // Selecting already-active h1 when profile also points to h1 -> NO changes (no Firestore write)
        val noOpEnable = ProEntitlementHelper.computeSharedProSwitchPlan(
            ownerUid = "owner_pro",
            hasPersonalPro = true,
            ownedHouseholds = listOf(h1Active, h2Inactive),
            targetHouseholdId = "h1",
            currentProfileSharedProHouseholdId = "h1"
        )
        assertTrue(noOpEnable.isValid)
        assertFalse(noOpEnable.hasChanges)
        assertTrue(noOpEnable.householdIdsToDisable.isEmpty())

        // Selecting already-active h1 when profile is out of sync ("") -> hasChanges = true to heal profile
        val healProfile = ProEntitlementHelper.computeSharedProSwitchPlan(
            ownerUid = "owner_pro",
            hasPersonalPro = true,
            ownedHouseholds = listOf(h1Active, h2Inactive),
            targetHouseholdId = "h1",
            currentProfileSharedProHouseholdId = ""
        )
        assertTrue(healProfile.isValid)
        assertTrue(healProfile.hasChanges)

        // Disabling when nothing is active and profile is already empty -> NO changes
        val noOpDisable = ProEntitlementHelper.computeSharedProSwitchPlan(
            ownerUid = "owner_pro",
            hasPersonalPro = true,
            ownedHouseholds = listOf(h2Inactive),
            targetHouseholdId = null,
            currentProfileSharedProHouseholdId = ""
        )
        assertTrue(noOpDisable.isValid)
        assertFalse(noOpDisable.hasChanges)
    }
}
