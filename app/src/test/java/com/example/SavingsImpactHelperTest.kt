package com.example

import com.example.data.entity.Expense
import com.example.data.entity.Income
import com.example.data.entity.RecurringExpense
import com.example.data.entity.SPLIT_SETTLEMENT
import com.example.data.entity.SavingsGoal
import com.example.util.Localization
import com.example.util.SafeToSpendHelper
import com.example.util.SavingsGoalExpenseLinkHelper
import com.example.util.SavingsImpactHelper
import com.example.util.SavingsImpactStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar

class SavingsImpactHelperTest {

    private fun dateMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
        return Calendar.getInstance().apply {
            clear()
            set(year, monthZeroBased, day, hour, minute, 0)
        }.timeInMillis
    }

    private fun expense(
        id: Long,
        amount: Double,
        title: String,
        timestamp: Long,
        categoryId: Long = 1L,
        categoryName: String = "Food & Coffee",
        splitType: String = "ALL_FAMILY",
        note: String = "",
        cloudId: String = ""
    ) = Expense(
        id = id,
        cloudId = cloudId,
        title = title,
        amount = amount,
        categoryId = categoryId,
        categoryName = categoryName,
        timestamp = timestamp,
        splitType = splitType,
        note = note
    )

    private fun income(
        id: Long,
        amount: Double,
        timestamp: Long
    ) = Income(
        id = id,
        title = "Salary",
        amount = amount,
        memberId = 1L,
        memberName = "Alex",
        category = "Salary",
        timestamp = timestamp
    )

    @Test
    fun paceStreak_countsConsecutiveGreenDays_andZeroSpendDays() {
        // Thursday 2026-06-18 (Mon=15, Tue=16, Wed=17, Thu=18)
        val now = dateMillis(2026, Calendar.JUNE, 18, 18, 0)
        val incomes = listOf(income(1L, 1500.0, dateMillis(2026, Calendar.JUNE, 1, 9, 0)))
        // Daily limit ~99€/day; Sun June 14: 180€ (OVER_PACE -> breaks earlier streak);
        // Mon=15: 20€, Tue=16: 0€ (ZERO_SPEND), Wed=17: 15€, Thu=18: 10€ -> exact 4-day streak
        val expenses = listOf(
            expense(1L, 180.0, "Big dinner", dateMillis(2026, Calendar.JUNE, 14)),
            expense(2L, 20.0, "Groceries", dateMillis(2026, Calendar.JUNE, 15)),
            expense(3L, 15.0, "Lunch", dateMillis(2026, Calendar.JUNE, 17)),
            expense(4L, 10.0, "Coffee", dateMillis(2026, Calendar.JUNE, 18))
        )

        val summary = SavingsImpactHelper.calculateSummary(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )

        assertTrue(summary.hasDailyLimit)
        assertEquals(4, summary.currentStreakDays)
        assertEquals(7, summary.currentWeekDays.size)
        assertEquals(SavingsImpactHelper.DayPaceStatus.ON_PACE, summary.currentWeekDays[0].status)   // Mon
        assertEquals(SavingsImpactHelper.DayPaceStatus.ZERO_SPEND, summary.currentWeekDays[1].status) // Tue
        assertEquals(SavingsImpactHelper.DayPaceStatus.ON_PACE, summary.currentWeekDays[2].status)   // Wed
        assertEquals(SavingsImpactHelper.DayPaceStatus.ON_PACE, summary.currentWeekDays[3].status)   // Thu
        assertEquals(SavingsImpactHelper.DayPaceStatus.FUTURE, summary.currentWeekDays[4].status)    // Fri
        assertEquals(SavingsImpactHelper.DayPaceStatus.FUTURE, summary.currentWeekDays[5].status)    // Sat
        assertEquals(SavingsImpactHelper.DayPaceStatus.FUTURE, summary.currentWeekDays[6].status)    // Sun
    }

    @Test
    fun emptyNewUser_hasZeroStreakZeroSavingsAndNoFakeSurplus() {
        val now = dateMillis(2026, Calendar.JUNE, 18, 18, 0)
        val summary = SavingsImpactHelper.calculateSummary(
            allExpenses = emptyList(),
            allIncomes = emptyList(),
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )
        assertEquals(0, summary.currentStreakDays)
        assertEquals(0.0, summary.totalStayedInPocket, 0.001)
        assertFalse(summary.isWeeklySurplusEligibleForLock)
    }

    @Test
    fun paceStreak_fairDayRule_excludesFixedBillsSettlementsAndGoalDeposits() {
        // Wednesday 2026-06-17
        val now = dateMillis(2026, Calendar.JUNE, 17, 15, 0)
        val incomes = listOf(income(1L, 1800.0, dateMillis(2026, Calendar.JUNE, 1, 9, 0)))
        val rentRecurring = RecurringExpense(
            id = 10L,
            title = "Rent",
            amount = 650.0,
            categoryId = 2L,
            categoryName = "Bills",
            dayOfMonth = 16,
            isActive = true
        )
        val goalDepositCloudId = SavingsGoalExpenseLinkHelper.buildGoalDepositCloudId(
            goalCloudId = "goal_vacation",
            uniqueSuffix = "dep1"
        )
        val expenses = listOf(
            // Auto-detected regular monthly bill (Electricity in April, May, June)
            expense(1L, 95.0, "Electricity PPC", dateMillis(2026, Calendar.APRIL, 15), 2L, "Bills"),
            expense(2L, 98.0, "Electricity PPC", dateMillis(2026, Calendar.MAY, 15), 2L, "Bills"),
            expense(3L, 96.0, "Electricity PPC", dateMillis(2026, Calendar.JUNE, 15), 2L, "Bills"),
            // Official recurring Rent on June 16 (huge amount, must NOT break streak)
            expense(4L, 650.0, "Rent", dateMillis(2026, Calendar.JUNE, 16), 2L, "Bills"),
            // Settlement transfer on June 16 (must NOT break streak)
            expense(5L, 250.0, "Settled with partner", dateMillis(2026, Calendar.JUNE, 16), 9L, "Settle", splitType = SPLIT_SETTLEMENT),
            // Savings goal deposit on June 17 (must NOT break streak)
            expense(6L, 200.0, "Goal: Vacation", dateMillis(2026, Calendar.JUNE, 17), 8L, "Savings", cloudId = goalDepositCloudId),
            // Small elastic coffee on June 17
            expense(7L, 4.0, "Coffee", dateMillis(2026, Calendar.JUNE, 17))
        )

        val summary = SavingsImpactHelper.calculateSummary(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = listOf(rentRecurring),
            savingsGoals = emptyList(),
            nowMillis = now
        )

        assertTrue(summary.hasDailyLimit)
        assertTrue("Fixed bills, settlements, and goal deposits must not break streak", summary.currentStreakDays >= 3)
        assertEquals(SavingsImpactHelper.DayPaceStatus.ZERO_SPEND, summary.currentWeekDays[0].status) // Mon (only auto-detected bill)
        assertEquals(SavingsImpactHelper.DayPaceStatus.ZERO_SPEND, summary.currentWeekDays[1].status) // Tue (only rent + settlement)
        assertEquals(SavingsImpactHelper.DayPaceStatus.ON_PACE, summary.currentWeekDays[2].status)    // Wed (only 4€ coffee)
    }

    @Test
    fun paceStreak_breaksImmediatelyWhenTodayExceedsDailyLimit() {
        val now = dateMillis(2026, Calendar.JUNE, 18, 18, 0)
        val incomes = listOf(income(1L, 900.0, dateMillis(2026, Calendar.JUNE, 1, 9, 0)))
        val expenses = listOf(
            expense(1L, 10.0, "Coffee", dateMillis(2026, Calendar.JUNE, 16)),
            expense(2L, 10.0, "Coffee", dateMillis(2026, Calendar.JUNE, 17)),
            expense(3L, 180.0, "Electronics impulse buy", dateMillis(2026, Calendar.JUNE, 18))
        )

        val summary = SavingsImpactHelper.calculateSummary(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )

        assertEquals(0, summary.currentStreakDays)
        assertEquals(SavingsImpactHelper.DayPaceStatus.OVER_PACE, summary.currentWeekDays[3].status)
    }

    @Test
    fun stayedInPocket_requiresTwoPriorMonths_andNeverReturnsNegative() {
        val now = dateMillis(2026, Calendar.JUNE, 15, 12, 0) // Mid-June (15 / 30 days = 50%)

        // Case A: Only 1 prior month -> belowPaceSavings must be 0.0
        val oneMonthExpenses = listOf(
            expense(1L, 600.0, "Groceries May", dateMillis(2026, Calendar.MAY, 10)),
            expense(2L, 100.0, "Groceries June", dateMillis(2026, Calendar.JUNE, 10))
        )
        val summaryOneMonth = SavingsImpactHelper.calculateSummary(
            allExpenses = oneMonthExpenses,
            allIncomes = emptyList(),
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )
        assertFalse(summaryOneMonth.hasBelowPaceBaseline)
        assertEquals(0.0, summaryOneMonth.belowPaceSavings, 0.001)

        // Case B: 2 prior months (April 600€, May 600€ -> avg 600€ -> 50% pace = 300€), June spent 220€ -> saved 80€
        val twoMonthsBelow = listOf(
            expense(1L, 600.0, "Groceries April", dateMillis(2026, Calendar.APRIL, 12)),
            expense(2L, 600.0, "Groceries May", dateMillis(2026, Calendar.MAY, 12)),
            expense(3L, 220.0, "Groceries June", dateMillis(2026, Calendar.JUNE, 10))
        )
        val canceled = listOf(
            SavingsImpactHelper.CanceledSubscriptionEntry("streaming_plus", 12.0, now),
            SavingsImpactHelper.CanceledSubscriptionEntry("streaming_plus", 12.0, now) // duplicate key ignored
        )
        val summaryBelow = SavingsImpactHelper.calculateSummary(
            allExpenses = twoMonthsBelow,
            allIncomes = emptyList(),
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            canceledSubscriptions = canceled,
            nowMillis = now
        )
        assertTrue(summaryBelow.hasBelowPaceBaseline)
        assertEquals(80.0, summaryBelow.belowPaceSavings, 0.01)
        assertEquals(144.0, summaryBelow.canceledSubscriptionsAnnualSavings, 0.01)
        assertEquals(224.0, summaryBelow.totalStayedInPocket, 0.01)

        // Case C: Overspent current month (400€ vs 300€ pace) -> belowPaceSavings clamped to 0.0 (never negative)
        val twoMonthsOver = listOf(
            expense(1L, 600.0, "Groceries April", dateMillis(2026, Calendar.APRIL, 12)),
            expense(2L, 600.0, "Groceries May", dateMillis(2026, Calendar.MAY, 12)),
            expense(3L, 400.0, "Groceries June", dateMillis(2026, Calendar.JUNE, 10))
        )
        val summaryOver = SavingsImpactHelper.calculateSummary(
            allExpenses = twoMonthsOver,
            allIncomes = emptyList(),
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )
        assertEquals(0.0, summaryOver.belowPaceSavings, 0.001)
        assertEquals(0.0, summaryOver.totalStayedInPocket, 0.001)
    }

    @Test
    fun weeklySurplus_requiresAtLeast5Euro_andIsIdempotentPerWeekKey() {
        val now = dateMillis(2026, Calendar.JUNE, 18, 18, 0) // Thu (4 elapsed days in week)
        val incomes = listOf(income(1L, 1500.0, dateMillis(2026, Calendar.JUNE, 1, 9, 0)))
        val expenses = listOf(
            expense(1L, 20.0, "Supermarket", dateMillis(2026, Calendar.JUNE, 16))
        )
        val goal = SavingsGoal(id = 1L, title = "Emergency Fund", targetAmount = 1000.0, currentAmount = 200.0)
        val weekKey = SavingsImpactHelper.isoWeekKey(now)

        val unlocked = SavingsImpactHelper.calculateSummary(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = listOf(goal),
            lockedWeekKeys = emptySet(),
            nowMillis = now
        )
        assertTrue(unlocked.weeklySurplusAmount >= SavingsImpactHelper.MIN_SURPLUS_TO_LOCK)
        assertTrue(unlocked.isWeeklySurplusEligibleForLock)
        assertFalse(unlocked.isCurrentWeekLocked)

        val locked = SavingsImpactHelper.calculateSummary(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = listOf(goal),
            lockedWeekKeys = setOf(weekKey),
            nowMillis = now
        )
        assertTrue(locked.isCurrentWeekLocked)
        assertFalse("Already locked weekKey must not be eligible again", locked.isWeeklySurplusEligibleForLock)
    }

    @Test
    fun positiveWeeklyNotification_windowAndDeltaAndRateLimitWorkHonestly() {
        // Sunday 2026-06-21 18:00 -> valid window
        val sundayEvening = dateMillis(2026, Calendar.JUNE, 21, 18, 0)
        // Monday 2026-06-22 09:00 -> valid window (evaluates JUST-COMPLETED June 15..21 week!)
        val mondayMorning = dateMillis(2026, Calendar.JUNE, 22, 9, 0)
        // Wednesday 2026-06-17 14:00 -> outside window
        val wednesdayNoon = dateMillis(2026, Calendar.JUNE, 17, 14, 0)

        assertTrue(SavingsImpactHelper.isWeeklyPositiveNotificationWindow(sundayEvening))
        assertTrue(SavingsImpactHelper.isWeeklyPositiveNotificationWindow(mondayMorning))
        assertFalse(SavingsImpactHelper.isWeeklyPositiveNotificationWindow(wednesdayNoon))

        // Prior weeks: Week of June 1 (120€), Week of June 8 (100€) -> avg = 110€
        // Target week: Week of June 15 (76€) -> saved 34€ >= 5€!
        val expenses = listOf(
            expense(1L, 120.0, "Dining", dateMillis(2026, Calendar.JUNE, 3)),
            expense(2L, 100.0, "Shopping", dateMillis(2026, Calendar.JUNE, 10)),
            expense(3L, 76.0, "Groceries", dateMillis(2026, Calendar.JUNE, 17))
        )

        val sunResult = SavingsImpactHelper.calculateWeeklyPositiveDelta(expenses, emptyList(), sundayEvening)
        assertTrue(sunResult.qualifiesForNotification)
        assertEquals(34.0, sunResult.positiveSavingsDelta, 0.01)

        // Monday morning evaluates the SAME completed weekKey (so Sunday notification blocks Monday duplicate)
        val monResult = SavingsImpactHelper.calculateWeeklyPositiveDelta(expenses, emptyList(), mondayMorning)
        assertEquals(sunResult.targetWeekKey, monResult.targetWeekKey)
        assertTrue(monResult.qualifiesForNotification)
        assertEquals(34.0, monResult.positiveSavingsDelta, 0.01)

        // Rate limit blocks same weekKey and cooldown < 6 days
        assertFalse(
            SavingsImpactHelper.canSendWeeklyPositiveNotification(
                lastSentMs = sundayEvening,
                lastSentWeekKey = sunResult.targetWeekKey,
                targetWeekKey = monResult.targetWeekKey,
                nowMillis = mondayMorning
            )
        )
        // Next week (7 days later, new weekKey) is allowed
        val nextSunday = dateMillis(2026, Calendar.JUNE, 28, 18, 0)
        assertTrue(
            SavingsImpactHelper.canSendWeeklyPositiveNotification(
                lastSentMs = sundayEvening,
                lastSentWeekKey = sunResult.targetWeekKey,
                targetWeekKey = SavingsImpactHelper.isoWeekKey(nextSunday),
                nowMillis = nextSunday
            )
        )

        // Spending MORE than average -> must NEVER trigger positive notification
        val overspentExpenses = expenses + expense(4L, 90.0, "Extra dinner", dateMillis(2026, Calendar.JUNE, 19))
        val overResult = SavingsImpactHelper.calculateWeeklyPositiveDelta(overspentExpenses, emptyList(), sundayEvening)
        assertFalse(overResult.qualifiesForNotification)
        assertEquals(0.0, overResult.positiveSavingsDelta, 0.001)
    }

    @Test
    fun storeSerialization_deduplicatesAndHandlesEmptyCleanly() {
        val initial = emptyList<SavingsImpactHelper.CanceledSubscriptionEntry>()
        val step1 = SavingsImpactStore.upsertCanceledSubscription(initial, "netflix", 13.99, 1000L)
        val step2 = SavingsImpactStore.upsertCanceledSubscription(step1, "netflix", 13.99, 2000L) // duplicate ignored
        val step3 = SavingsImpactStore.upsertCanceledSubscription(step2, "spotify", 7.99, 3000L)
        assertEquals(2, step3.size)

        val serialized = SavingsImpactStore.serializeCanceledSubscriptions(step3)
        val restored = SavingsImpactStore.deserializeCanceledSubscriptions(serialized)
        assertEquals(2, restored.size)
        assertEquals("netflix", restored[0].normalizedKey)
        assertEquals(13.99, restored[0].monthlyAmount, 0.001)
        assertEquals("spotify", restored[1].normalizedKey)
        assertEquals(7.99, restored[1].monthlyAmount, 0.001)

        assertTrue(SavingsImpactStore.deserializeCanceledSubscriptions("").isEmpty())
    }

    @Test
    fun authDelegate_wipesSavingsImpactStoreOnSignOutResetAndAccountDeletion() {
        val candidates = listOf(
            File("src/main/java/com/example/ui/viewmodel/OikoNomosAuthDelegate.kt"),
            File("app/src/main/java/com/example/ui/viewmodel/OikoNomosAuthDelegate.kt")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("OikoNomosAuthDelegate.kt not found from cwd=${File(".").absolutePath}")
        val content = file.readText()

        val clearAllCount = Regex("""SavingsImpactStore\.clearAll\(""").findAll(content).count()
        val canceledResetCount = Regex("""vm\._canceledSubscriptions\.value\s*=\s*emptyList\(\)""").findAll(content).count()
        val lockedResetCount = Regex("""vm\._lockedSurplusWeekKeys\.value\s*=\s*emptySet\(\)""").findAll(content).count()

        assertTrue("Expected SavingsImpactStore.clearAll in signOut, factoryReset, and accountDeletion (found $clearAllCount)", clearAllCount >= 3)
        assertTrue("Expected _canceledSubscriptions reset in all 3 wipe flows (found $canceledResetCount)", canceledResetCount >= 3)
        assertTrue("Expected _lockedSurplusWeekKeys reset in all 3 wipe flows (found $lockedResetCount)", lockedResetCount >= 3)
    }

    @Test
    fun formatStreakDays_handlesZeroSingularAndPluralAcrossAllTenLanguages() {
        assertEquals("0 μέρες", SavingsImpactHelper.formatStreakDays(0, Localization.Language.GREEK))
        assertEquals("1 μέρα", SavingsImpactHelper.formatStreakDays(1, Localization.Language.GREEK))
        assertEquals("5 μέρες", SavingsImpactHelper.formatStreakDays(5, Localization.Language.GREEK))

        assertEquals("0 days", SavingsImpactHelper.formatStreakDays(0, Localization.Language.ENGLISH))
        assertEquals("1 day", SavingsImpactHelper.formatStreakDays(1, Localization.Language.ENGLISH))
        assertEquals("5 days", SavingsImpactHelper.formatStreakDays(5, Localization.Language.ENGLISH))

        assertEquals("1 Tag", SavingsImpactHelper.formatStreakDays(1, Localization.Language.GERMAN))
        assertEquals("5 Tage", SavingsImpactHelper.formatStreakDays(5, Localization.Language.GERMAN))

        assertEquals("1 dzień", SavingsImpactHelper.formatStreakDays(1, Localization.Language.POLISH))
        assertEquals("0 dni", SavingsImpactHelper.formatStreakDays(0, Localization.Language.POLISH))

        assertEquals("1 zi", SavingsImpactHelper.formatStreakDays(1, Localization.Language.ROMANIAN))
        assertEquals("0 zile", SavingsImpactHelper.formatStreakDays(0, Localization.Language.ROMANIAN))

        Localization.Language.entries.forEach { lang ->
            val zero = SavingsImpactHelper.formatStreakDays(0, lang)
            val one = SavingsImpactHelper.formatStreakDays(1, lang)
            val five = SavingsImpactHelper.formatStreakDays(5, lang)
            assertTrue("Zero label blank for $lang", zero.startsWith("0 "))
            assertTrue("Singular label blank for $lang", one.startsWith("1 "))
            assertTrue("Plural label blank for $lang", five.startsWith("5 "))
            assertTrue("Singular and plural should differ in $lang ($one vs $five)", one.substringAfter(" ") != five.substringAfter(" "))
        }
    }

    @Test
    fun calculateHomePaceSummary_returnsConsistentStreakAndSevenDays() {
        val now = dateMillis(2026, Calendar.JUNE, 18, 18, 0) // Thu
        val incomes = listOf(income(1L, 1500.0, dateMillis(2026, Calendar.JUNE, 1, 9, 0)))
        val expenses = listOf(
            expense(1L, 180.0, "Big dinner", dateMillis(2026, Calendar.JUNE, 14)),
            expense(2L, 20.0, "Groceries", dateMillis(2026, Calendar.JUNE, 15)),
            expense(3L, 10.0, "Coffee", dateMillis(2026, Calendar.JUNE, 18))
        )
        val safeToSpend = SafeToSpendHelper.calculate(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            savingsGoals = emptyList(),
            nowMillis = now
        )
        val homeSummary = SavingsImpactHelper.calculateHomePaceSummary(
            allExpenses = expenses,
            allIncomes = incomes,
            recurringExpenses = emptyList(),
            safeToSpend = safeToSpend,
            nowMillis = now
        )
        assertEquals(4, homeSummary.streakDays)
        assertEquals(7, homeSummary.weekDays.size)
        assertEquals(SavingsImpactHelper.DayPaceStatus.ON_PACE, homeSummary.weekDays[0].status)
        assertEquals(SavingsImpactHelper.DayPaceStatus.ZERO_SPEND, homeSummary.weekDays[1].status)
        assertEquals(SavingsImpactHelper.DayPaceStatus.ZERO_SPEND, homeSummary.weekDays[2].status)
        assertEquals(SavingsImpactHelper.DayPaceStatus.ON_PACE, homeSummary.weekDays[3].status)
        assertEquals(SavingsImpactHelper.DayPaceStatus.FUTURE, homeSummary.weekDays[4].status)
    }
}
