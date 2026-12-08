package com.example

import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.data.entity.SPLIT_SETTLEMENT
import com.example.util.SettleUpCalculator
import com.example.util.UpdateMode
import com.example.util.UpdatePolicyHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyHelperTest {

    // (a) current < min + Play available -> FORCE
    @Test
    fun forceUpdate_whenCurrentBelowMinAndPlayStoreHasNewerBuild() {
        val mode = UpdatePolicyHelper.evaluateUpdateMode(
            currentVersionCode = 14,
            minSupportedVersionCode = 15L,
            isPlayStoreUpdateAvailable = true,
            playStoreAvailableVersionCode = 16,
            isOfflineOrFetchFailed = false
        )
        assertEquals(UpdateMode.FORCE, mode)
    }

    @Test
    fun forceUpdate_whenCurrentBelowMinAndPlayAvailableWithNullVersionCode() {
        val mode = UpdatePolicyHelper.evaluateUpdateMode(
            currentVersionCode = 14,
            minSupportedVersionCode = 15L,
            isPlayStoreUpdateAvailable = true,
            playStoreAvailableVersionCode = null,
            isOfflineOrFetchFailed = false
        )
        assertEquals(UpdateMode.FORCE, mode)
    }

    // (b) current < min + Play NOT available yet -> NONE (never locks out user)
    @Test
    fun propagationSafe_returnsNoneWhenPlayStoreUpdateNotAvailableYet() {
        val mode = UpdatePolicyHelper.evaluateUpdateMode(
            currentVersionCode = 14,
            minSupportedVersionCode = 15L,
            isPlayStoreUpdateAvailable = false,
            playStoreAvailableVersionCode = null,
            isOfflineOrFetchFailed = false
        )
        assertEquals(UpdateMode.NONE, mode)
    }

    @Test
    fun propagationSafe_returnsNoneWhenPlayStoreVersionCodeNotGreaterThanCurrent() {
        val mode = UpdatePolicyHelper.evaluateUpdateMode(
            currentVersionCode = 14,
            minSupportedVersionCode = 15L,
            isPlayStoreUpdateAvailable = true,
            playStoreAvailableVersionCode = 14,
            isOfflineOrFetchFailed = false
        )
        assertEquals(UpdateMode.NONE, mode)
    }

    // (c) current < min + offline / fetch failed -> NONE (fail-open)
    @Test
    fun offlineFailOpen_returnsNoneEvenWhenCurrentBelowMin() {
        val mode = UpdatePolicyHelper.evaluateUpdateMode(
            currentVersionCode = 14,
            minSupportedVersionCode = 20L,
            isPlayStoreUpdateAvailable = true,
            playStoreAvailableVersionCode = 20,
            isOfflineOrFetchFailed = true
        )
        assertEquals(UpdateMode.NONE, mode)
    }

    // (d) current >= min + Play available -> SOFT
    @Test
    fun softUpdate_whenCurrentMeetsMinAndPlayAvailable() {
        val modeAtMin = UpdatePolicyHelper.evaluateUpdateMode(
            currentVersionCode = 14,
            minSupportedVersionCode = 14L,
            isPlayStoreUpdateAvailable = true,
            playStoreAvailableVersionCode = 15,
            isOfflineOrFetchFailed = false
        )
        assertEquals(UpdateMode.SOFT, modeAtMin)

        val modeWithDefaultZeroMin = UpdatePolicyHelper.evaluateUpdateMode(
            currentVersionCode = 14,
            minSupportedVersionCode = UpdatePolicyHelper.DEFAULT_MIN_SUPPORTED_VERSION_CODE,
            isPlayStoreUpdateAvailable = true,
            playStoreAvailableVersionCode = 15,
            isOfflineOrFetchFailed = false
        )
        assertEquals(UpdateMode.SOFT, modeWithDefaultZeroMin)
    }

    @Test
    fun noUpdate_whenUpToDateAndPlayHasNoUpdate() {
        val mode = UpdatePolicyHelper.evaluateUpdateMode(
            currentVersionCode = 14,
            minSupportedVersionCode = 14L,
            isPlayStoreUpdateAvailable = false,
            playStoreAvailableVersionCode = null,
            isOfflineOrFetchFailed = false
        )
        assertEquals(UpdateMode.NONE, mode)
    }

    // (e) Unknown splitType detected cleanly without crash in UpdatePolicyHelper & SettleUpCalculator
    @Test
    fun unknownSplitType_detectedSafelyWithoutCrashInSettleUp() {
        val alex = FamilyMember(id = 1L, name = "Alex", role = "Parent")
        val maria = FamilyMember(id = 2L, name = "Maria", role = "Parent")
        val members = listOf(alex, maria)

        val knownExpenses = listOf(
            Expense(
                id = 1L,
                title = "Groceries",
                amount = 50.0,
                categoryId = 1L,
                categoryName = "Supermarket",
                splitType = "ALL_FAMILY",
                payerMemberId = 1L,
                payerMemberName = "Alex"
            ),
            Expense(
                id = 2L,
                title = "Coffee",
                amount = 10.0,
                categoryId = 2L,
                categoryName = "Food & Coffee",
                splitType = "SPECIFIC_MEMBERS",
                memberIdsCsv = "2",
                memberNamesDisplay = "Maria",
                payerMemberId = 1L,
                payerMemberName = "Alex"
            ),
            Expense(
                id = 3L,
                title = "Settlement: Maria → Alex",
                amount = 20.0,
                categoryId = 0L,
                categoryName = "Other",
                splitType = SPLIT_SETTLEMENT,
                memberIdsCsv = "1",
                memberNamesDisplay = "Alex",
                payerMemberId = 2L,
                payerMemberName = "Maria"
            ),
            Expense(
                id = 4L,
                title = "Legacy blank split",
                amount = 10.0,
                categoryId = 1L,
                categoryName = "Other",
                splitType = "",
                payerMemberId = 2L,
                payerMemberName = "Maria"
            )
        )

        assertFalse(UpdatePolicyHelper.hasUnknownSplitTypes(knownExpenses))
        val knownResult = SettleUpCalculator.calculate(knownExpenses, members)
        assertFalse(knownResult.hasUnknownSplitTypes)

        val futureExpense = Expense(
            id = 5L,
            title = "Custom percentage dinner",
            amount = 100.0,
            categoryId = 2L,
            categoryName = "Food & Coffee",
            splitType = "CUSTOM_PERCENTAGE",
            memberIdsCsv = "1,2",
            memberNamesDisplay = "Alex, Maria",
            payerMemberId = 1L,
            payerMemberName = "Alex"
        )

        assertTrue(UpdatePolicyHelper.isUnknownSplitType(futureExpense.splitType))
        assertTrue(UpdatePolicyHelper.hasUnknownSplitTypes(knownExpenses + futureExpense))
        assertEquals(setOf("CUSTOM_PERCENTAGE"), UpdatePolicyHelper.findUnknownSplitTypes(knownExpenses + futureExpense))

        val resultWithUnknown = SettleUpCalculator.calculate(knownExpenses + futureExpense, members)
        assertTrue(resultWithUnknown.hasUnknownSplitTypes)
        assertEquals(170.0, resultWithUnknown.totalHouseholdExpenses, 0.01)
    }
}
