package com.example

import com.example.util.BackNavigationPolicy
import com.example.util.BackNavigationPolicy.Destination
import com.example.util.BackNavigationPolicy.HistoryTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Finsay's 3-step smart Back navigation state machine
 * (1st Back: exact previous destination -> 2nd Back: Home -> 3rd Back: Exit).
 */
class BackNavigationPolicyTest {

    private val analyticsOverview = Destination(tabIndex = 1, analyticsSectionKey = "OVERVIEW")
    private val analyticsIncome = Destination(tabIndex = 1, analyticsSectionKey = "INCOME")
    private val analyticsPulse = Destination(tabIndex = 1, analyticsSectionKey = "PULSE")
    private val membersTab = Destination(tabIndex = 2)
    private val categoriesTab = Destination(tabIndex = 3)
    private val settingsSubPage = Destination(tabIndex = 1, subPageKey = "SETTINGS")
    private val profileSubPage = Destination(tabIndex = 2, subPageKey = "PROFILE")

    @Test
    fun deepNavigation_threeStepBack_returnsPreviousThenHomeThenExits() {
        val tracker = HistoryTracker()
        tracker.navigateTo(analyticsOverview)
        tracker.navigateTo(membersTab)
        tracker.navigateTo(categoriesTab)

        // 1st Back -> exact previous destination (Members)
        val first = tracker.onBackPressed()
        assertFalse(first.shouldExit)
        assertEquals(membersTab, first.destination)
        assertEquals(1, tracker.consecutiveBackPresses)

        // 2nd Back -> straight to Home, clearing history and counter
        val second = tracker.onBackPressed()
        assertFalse(second.shouldExit)
        assertEquals(Destination.HOME, second.destination)
        assertTrue(tracker.isOnHome)
        assertEquals(0, tracker.consecutiveBackPresses)
        assertEquals(0, tracker.historySize)

        // 3rd Back -> already on Home -> exit cleanly
        val third = tracker.onBackPressed()
        assertTrue(third.shouldExit)
        assertEquals(Destination.HOME, third.destination)
    }

    @Test
    fun shallowNavigation_twoStepBack_returnsHomeThenExits() {
        val tracker = HistoryTracker()
        tracker.navigateTo(membersTab)

        // 1st Back -> previous is already Home, so lands on Home with counter reset
        val first = tracker.onBackPressed()
        assertFalse(first.shouldExit)
        assertEquals(Destination.HOME, first.destination)
        assertTrue(tracker.isOnHome)
        assertEquals(0, tracker.consecutiveBackPresses)
        assertEquals(0, tracker.historySize)

        // 2nd Back -> already on Home -> exit cleanly
        val second = tracker.onBackPressed()
        assertTrue(second.shouldExit)
        assertEquals(Destination.HOME, second.destination)
    }

    @Test
    fun newExplicitNavigationAfterFirstBack_resetsConsecutiveBackCounter() {
        val tracker = HistoryTracker()
        tracker.navigateTo(analyticsOverview)
        tracker.navigateTo(membersTab)
        tracker.navigateTo(categoriesTab)

        // 1st Back -> Members (consecutiveBackPresses = 1)
        val firstBack = tracker.onBackPressed()
        assertEquals(membersTab, firstBack.destination)
        assertEquals(1, tracker.consecutiveBackPresses)

        // Explicit user navigation -> resets consecutiveBackPresses to 0
        tracker.navigateTo(profileSubPage)
        assertEquals(0, tracker.consecutiveBackPresses)

        // Next Back counts as a fresh 1st Back -> returns to Members (NOT Home)
        val backAfterNav = tracker.onBackPressed()
        assertFalse(backAfterNav.shouldExit)
        assertEquals(membersTab, backAfterNav.destination)
        assertEquals(1, tracker.consecutiveBackPresses)

        // 2nd consecutive Back -> Home
        val secondBack = tracker.onBackPressed()
        assertFalse(secondBack.shouldExit)
        assertEquals(Destination.HOME, secondBack.destination)
        assertEquals(0, tracker.consecutiveBackPresses)

        // 3rd Back -> Exit
        val thirdBack = tracker.onBackPressed()
        assertTrue(thirdBack.shouldExit)
    }

    @Test
    fun analyticsSectionsAndSubPage_backReturnsExactSectionThenHomeThenExits() {
        val tracker = HistoryTracker()
        tracker.navigateTo(analyticsOverview)
        tracker.navigateTo(analyticsIncome)
        tracker.navigateTo(analyticsPulse)
        tracker.navigateTo(settingsSubPage)

        // 1st Back -> exact Analytics Pulse section before opening Settings
        val first = tracker.onBackPressed()
        assertFalse(first.shouldExit)
        assertEquals(analyticsPulse, first.destination)
        assertEquals(1, tracker.consecutiveBackPresses)

        // 2nd Back -> Home
        val second = tracker.onBackPressed()
        assertFalse(second.shouldExit)
        assertEquals(Destination.HOME, second.destination)

        // 3rd Back -> Exit
        val third = tracker.onBackPressed()
        assertTrue(third.shouldExit)
    }

    @Test
    fun consecutiveDuplicatesAreIgnored_andHistoryCappedAtMaxSize() {
        val tracker = HistoryTracker()

        // Duplicate navigations do not create duplicate entries
        tracker.navigateTo(membersTab)
        tracker.navigateTo(membersTab)
        tracker.navigateTo(membersTab)
        assertEquals(1, tracker.historySize)

        // Exceed MAX_HISTORY_SIZE (20) with alternating destinations
        for (i in 1..40) {
            tracker.navigateTo(Destination(tabIndex = 1, analyticsSectionKey = "SECTION_$i"))
        }
        assertEquals(BackNavigationPolicy.MAX_HISTORY_SIZE, tracker.historySize)
        assertEquals(Destination(tabIndex = 1, analyticsSectionKey = "SECTION_40"), tracker.current)

        // 1st Back returns exact previous (SECTION_39), 2nd Back jumps to Home
        val first = tracker.onBackPressed()
        assertEquals(Destination(tabIndex = 1, analyticsSectionKey = "SECTION_39"), first.destination)
        val second = tracker.onBackPressed()
        assertEquals(Destination.HOME, second.destination)
        assertEquals(0, tracker.historySize)
    }

    @Test
    fun backFromHomeImmediatelyExits_andResetToHomeClearsHistory() {
        val tracker = HistoryTracker()
        val immediateExit = tracker.onBackPressed()
        assertTrue(immediateExit.shouldExit)

        tracker.navigateTo(analyticsOverview)
        tracker.navigateTo(membersTab)
        tracker.resetToHome()
        assertTrue(tracker.isOnHome)
        assertEquals(0, tracker.historySize)
        assertEquals(0, tracker.consecutiveBackPresses)
        assertTrue(tracker.onBackPressed().shouldExit)
    }
}
