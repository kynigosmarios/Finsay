package com.example

import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.SPLIT_SETTLEMENT
import com.example.util.Localization
import com.example.util.VoiceIntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceIncomeAndSettlementTest {

    private val members = listOf(
        FamilyMember(id = 1L, name = "Μάριος", voiceKeywords = "μαριος, marios"),
        FamilyMember(id = 2L, name = "Ελένη", voiceKeywords = "ελενη, eleni")
    )
    private val categories = listOf(
        ExpenseCategory(id = 1L, name = "Supermarket", iconKey = "cart", voiceKeywords = "σουπερ μαρκετ, supermarket")
    )
    private val incomeCategories = listOf(
        ExpenseCategory(id = 101L, name = "Salary", iconKey = "work", voiceKeywords = "μισθος, salary", categoryType = "INCOME")
    )

    @Test
    fun parsesGreekAndEnglishIncomeIntents() {
        val gr = VoiceIntentParser.parse(
            prompt = "Μπήκε μισθός 1400",
            categories = categories,
            incomeCategories = incomeCategories,
            allMembers = members,
            preferredDefaultPayers = listOf(members[0]),
            lang = Localization.Language.GREEK
        )
        assertTrue(gr is VoiceIntentParser.ParsedVoiceIntent.IncomeIntent)
        val grInc = (gr as VoiceIntentParser.ParsedVoiceIntent.IncomeIntent).income
        assertEquals(1400.0, grInc.amount, 0.01)
        assertEquals("Salary", grInc.category)

        val en = VoiceIntentParser.parse(
            prompt = "Received salary 2500",
            categories = categories,
            incomeCategories = incomeCategories,
            allMembers = members,
            preferredDefaultPayers = listOf(members[0]),
            lang = Localization.Language.ENGLISH
        )
        assertTrue(en is VoiceIntentParser.ParsedVoiceIntent.IncomeIntent)
        assertEquals(2500.0, (en as VoiceIntentParser.ParsedVoiceIntent.IncomeIntent).income.amount, 0.01)
    }

    @Test
    fun parsesSettlementIntentWithMemberMatchAndSafeFallback() {
        val matched = VoiceIntentParser.parse(
            prompt = "Έδωσα 40 στην Ελένη",
            categories = categories,
            incomeCategories = incomeCategories,
            allMembers = members,
            preferredDefaultPayers = listOf(members[0]),
            lang = Localization.Language.GREEK
        )
        assertTrue(matched is VoiceIntentParser.ParsedVoiceIntent.SettlementIntent)
        val settle = (matched as VoiceIntentParser.ParsedVoiceIntent.SettlementIntent).settlement
        assertEquals(40.0, settle.amount, 0.01)
        assertEquals(1L, settle.fromMember?.id)
        assertEquals(2L, settle.toMember?.id)
        assertFalse(settle.needsConfirmation)
        val expense = settle.toSettlementExpense(Localization.Language.GREEK)
        assertNotNull(expense)
        assertEquals(SPLIT_SETTLEMENT, expense!!.splitType)

        // Unknown recipient must safely keep toMember = null and needsConfirmation = true
        val unknown = VoiceIntentParser.parse(
            prompt = "Έδωσα 40 στον Κώστα",
            categories = categories,
            incomeCategories = incomeCategories,
            allMembers = members,
            preferredDefaultPayers = listOf(members[0]),
            lang = Localization.Language.GREEK
        )
        assertTrue(unknown is VoiceIntentParser.ParsedVoiceIntent.SettlementIntent)
        val unknownSettle = (unknown as VoiceIntentParser.ParsedVoiceIntent.SettlementIntent).settlement
        assertNull(unknownSettle.toMember)
        assertTrue(unknownSettle.needsConfirmation)
    }

    @Test
    fun preservesNormalExpenseIntent() {
        val exp = VoiceIntentParser.parse(
            prompt = "Σούπερ μάρκετ 45 ευρώ",
            categories = categories,
            incomeCategories = incomeCategories,
            allMembers = members,
            preferredDefaultPayers = listOf(members[0]),
            lang = Localization.Language.GREEK
        )
        assertTrue(exp is VoiceIntentParser.ParsedVoiceIntent.ExpenseIntent)
        val items = (exp as VoiceIntentParser.ParsedVoiceIntent.ExpenseIntent).expenses
        assertEquals(1, items.size)
        assertEquals(45.0, items.first().amount, 0.01)
    }
}
