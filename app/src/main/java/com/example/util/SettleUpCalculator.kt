package com.example.util

import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.data.entity.getPayerShares
import com.example.data.entity.isSettlement
import com.example.data.entity.resolveReconciledBeneficiaries
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong

data class MemberBalanceSummary(
    val member: FamilyMember,
    val totalPaid: Double,
    val totalShare: Double,
    val netBalance: Double // > 0 means creditor (owed money), < 0 means debtor (owes money)
)

data class SettlementTransfer(
    val fromMember: FamilyMember,
    val toMember: FamilyMember,
    val amount: Double
)

data class SettleUpResult(
    val memberSummaries: List<MemberBalanceSummary>,
    val transfers: List<SettlementTransfer>,
    val totalHouseholdExpenses: Double,
    val isBalanced: Boolean,
    val hasUnknownSplitTypes: Boolean = false
)

object SettleUpCalculator {

    fun calculate(
        expenses: List<Expense>,
        members: List<FamilyMember>,
        splitConfig: HouseholdSplitConfig? = null
    ): SettleUpResult {
        val unknownSplitDetected = UpdatePolicyHelper.hasUnknownSplitTypes(expenses)
        if (members.isEmpty() || expenses.isEmpty()) {
            return SettleUpResult(
                memberSummaries = members.map {
                    MemberBalanceSummary(
                        member = it,
                        totalPaid = 0.0,
                        totalShare = 0.0,
                        netBalance = 0.0
                    )
                },
                transfers = emptyList(),
                totalHouseholdExpenses = 0.0,
                isBalanced = true,
                hasUnknownSplitTypes = unknownSplitDetected
            )
        }

        val activeMembers = members
        val memberMap = activeMembers.associateBy { it.id }

        // 1. Tally payments, fair shares, and settlement adjustments separately
        val paidMap = mutableMapOf<Long, Double>()
        val shareMap = mutableMapOf<Long, Double>()
        val settlementDeltaMap = mutableMapOf<Long, Double>()
        activeMembers.forEach { m ->
            paidMap[m.id] = 0.0
            shareMap[m.id] = 0.0
            settlementDeltaMap[m.id] = 0.0
        }

        var totalExpenses = 0.0

        for (expense in expenses) {
            val amount = expense.amount
            if (amount <= 0.0) continue
            val isSettlementTransfer = expense.isSettlement
            if (!isSettlementTransfer) {
                totalExpenses += amount
            }

            // A. Credit payer(s)
            val targetCreditMap = if (isSettlementTransfer) settlementDeltaMap else paidMap
            val payerShares = expense.getPayerShares(activeMembers)
            if (payerShares.isNotEmpty()) {
                for (share in payerShares) {
                    val payerId = share.memberId
                    if (targetCreditMap.containsKey(payerId)) {
                        targetCreditMap[payerId] = (targetCreditMap[payerId] ?: 0.0) + share.amount
                    } else {
                        // Fallback: match by name only; do not attribute deleted/unknown payers to an unrelated member
                        val found = activeMembers.find { it.name.equals(share.memberName, ignoreCase = true) }
                        if (found != null) {
                            targetCreditMap[found.id] = (targetCreditMap[found.id] ?: 0.0) + share.amount
                        }
                    }
                }
            } else if (expense.payerMemberId != 0L) {
                if (targetCreditMap.containsKey(expense.payerMemberId)) {
                    targetCreditMap[expense.payerMemberId] = (targetCreditMap[expense.payerMemberId] ?: 0.0) + amount
                } else if (expense.payerMemberName.isNotBlank()) {
                    val found = activeMembers.find { it.name.equals(expense.payerMemberName, ignoreCase = true) }
                    if (found != null) {
                        targetCreditMap[found.id] = (targetCreditMap[found.id] ?: 0.0) + amount
                    }
                }
            } else if (!isSettlementTransfer && activeMembers.isNotEmpty()) {
                // Legacy expense with no payer assigned at all
                val fallbackId = activeMembers.first().id
                targetCreditMap[fallbackId] = (targetCreditMap[fallbackId] ?: 0.0) + amount
            }

            // B. Debit beneficiary shares (or settlement recipients)
            if (isSettlementTransfer) {
                val beneficiaries = resolveBeneficiaries(expense, activeMembers)
                if (beneficiaries.isNotEmpty()) {
                    val perPerson = amount / beneficiaries.size
                    for (beneficiary in beneficiaries) {
                        settlementDeltaMap[beneficiary.id] = (settlementDeltaMap[beneficiary.id] ?: 0.0) - perPerson
                    }
                }
            } else if (ExpenseSplitRulesHelper.isCommonHouseholdExpense(expense, activeMembers)) {
                val allocations = ExpenseSplitRulesHelper.allocateCommonExpense(
                    amount = amount,
                    timestampMillis = expense.timestamp,
                    activeMembers = activeMembers,
                    splitConfig = splitConfig
                )
                for ((memberId, shareAmount) in allocations) {
                    shareMap[memberId] = (shareMap[memberId] ?: 0.0) + shareAmount
                }
            } else {
                val beneficiaries = resolveBeneficiaries(expense, activeMembers)
                if (beneficiaries.isNotEmpty()) {
                    val perPerson = amount / beneficiaries.size
                    for (beneficiary in beneficiaries) {
                        shareMap[beneficiary.id] = (shareMap[beneficiary.id] ?: 0.0) + perPerson
                    }
                } else {
                    val perPerson = amount / activeMembers.size
                    for (m in activeMembers) {
                        shareMap[m.id] = (shareMap[m.id] ?: 0.0) + perPerson
                    }
                }
            }
        }

        // 2. Compute net balances
        val summaries = activeMembers.map { member ->
            val paid = round2(paidMap[member.id] ?: 0.0)
            val share = round2(shareMap[member.id] ?: 0.0)
            val settlementDelta = settlementDeltaMap[member.id] ?: 0.0
            val net = round2(paid - share + settlementDelta)
            MemberBalanceSummary(
                member = member,
                totalPaid = paid,
                totalShare = share,
                netBalance = net
            )
        }

        // 3. Greedy Debt Simplification
        val debtors = mutableListOf<Pair<FamilyMember, Double>>()
        val creditors = mutableListOf<Pair<FamilyMember, Double>>()

        for (summary in summaries) {
            if (summary.netBalance < -0.01) {
                debtors.add(Pair(summary.member, abs(summary.netBalance)))
            } else if (summary.netBalance > 0.01) {
                creditors.add(Pair(summary.member, summary.netBalance))
            }
        }

        debtors.sortByDescending { it.second }
        creditors.sortByDescending { it.second }

        val transfers = mutableListOf<SettlementTransfer>()
        var dIndex = 0
        var cIndex = 0

        while (dIndex < debtors.size && cIndex < creditors.size) {
            val (debtor, debtAmount) = debtors[dIndex]
            val (creditor, creditAmount) = creditors[cIndex]

            val settleAmount = round2(min(debtAmount, creditAmount))
            if (settleAmount > 0.01) {
                transfers.add(
                    SettlementTransfer(
                        fromMember = debtor,
                        toMember = creditor,
                        amount = settleAmount
                    )
                )
            }

            val remainingDebt = round2(debtAmount - settleAmount)
            val remainingCredit = round2(creditAmount - settleAmount)

            if (remainingDebt <= 0.01) {
                dIndex++
            } else {
                debtors[dIndex] = Pair(debtor, remainingDebt)
            }

            if (remainingCredit <= 0.01) {
                cIndex++
            } else {
                creditors[cIndex] = Pair(creditor, remainingCredit)
            }
        }

        return SettleUpResult(
            memberSummaries = summaries,
            transfers = transfers,
            totalHouseholdExpenses = round2(totalExpenses),
            isBalanced = transfers.isEmpty(),
            hasUnknownSplitTypes = unknownSplitDetected
        )
    }

    private fun resolveBeneficiaries(
        expense: Expense,
        activeMembers: List<FamilyMember>
    ): List<FamilyMember> {
        val splitType = expense.splitType
        if (splitType == "ALL_FAMILY" || splitType == "ALL") {
            return activeMembers
        }
        val reconciled = expense.resolveReconciledBeneficiaries(activeMembers)
        if (reconciled.isNotEmpty()) return reconciled
        return activeMembers
    }

    fun formatSummaryText(
        result: SettleUpResult,
        householdTitle: String,
        isGreek: Boolean = true,
        currencySymbol: String = CurrencyFormatter.currentSymbol
    ): String = formatSummaryText(
        result = result,
        householdTitle = householdTitle,
        lang = if (isGreek) Localization.Language.GREEK else Localization.Language.ENGLISH,
        currencySymbol = currencySymbol
    )

    fun formatSummaryText(
        result: SettleUpResult,
        householdTitle: String,
        lang: Localization.Language,
        currencySymbol: String = CurrencyFormatter.currentSymbol
    ): String {
        val locale = if (lang == Localization.Language.ENGLISH) Locale.US else Localization.getDateLocale(lang)
        val sb = StringBuilder()
        sb.appendLine(
            Localization.trFormat(
                lang,
                "📊 EXPENSE SETTLEMENT - %1\$s",
                "📊 ΕΚΚΑΘΑΡΙΣΗ ΕΞΟΔΩΝ - %1\$s",
                householdTitle
            )
        )
        sb.appendLine("────────────────────────────")
        sb.appendLine(
            Localization.trFormat(
                lang,
                "Total Expenses: %1\$s %2\$s",
                "Σύνολο Εξόδων: %1\$s %2\$s",
                String.format(locale, "%.2f", result.totalHouseholdExpenses),
                currencySymbol
            )
        )
        sb.appendLine()
        sb.appendLine(Localization.tr(lang, "👤 Member Breakdown:", "👤 Συνοπτική Εικόνα:"))
        for (s in result.memberSummaries) {
            val status = when {
                s.netBalance > 0.01 -> Localization.trFormat(
                    lang,
                    "(+%1\$s %2\$s get back)",
                    "(+%1\$s %2\$s επιστροφή)",
                    String.format(locale, "%.2f", s.netBalance),
                    currencySymbol
                )
                s.netBalance < -0.01 -> Localization.trFormat(
                    lang,
                    "(-%1\$s %2\$s owes)",
                    "(-%1\$s %2\$s οφειλή)",
                    String.format(locale, "%.2f", abs(s.netBalance)),
                    currencySymbol
                )
                else -> Localization.tr(lang, "(settled)", "(τακτοποιημένο)")
            }
            sb.appendLine(
                Localization.trFormat(
                    lang,
                    "• %1\$s: Paid %2\$s %3\$s | Share %4\$s %3\$s %5\$s",
                    "• %1\$s: Πλήρωσε %2\$s %3\$s | Μερίδιο %4\$s %3\$s %5\$s",
                    s.member.name,
                    String.format(locale, "%.2f", s.totalPaid),
                    currencySymbol,
                    String.format(locale, "%.2f", s.totalShare),
                    status
                )
            )
        }
        sb.appendLine()
        if (result.transfers.isEmpty()) {
            sb.appendLine(Localization.tr(lang, "✅ All balances are settled up!", "✅ Όλοι οι λογαριασμοί είναι απόλυτα ισοσκελισμένοι!"))
        } else {
            sb.appendLine(Localization.tr(lang, "🤝 Recommended Transfers:", "🤝 Προτεινόμενες Μεταφορές:"))
            for (t in result.transfers) {
                sb.appendLine("👉 ${t.fromMember.name} ➜ ${t.toMember.name}: ${String.format(locale, "%.2f", t.amount)} $currencySymbol")
            }
        }
        sb.appendLine("────────────────────────────")
        sb.appendLine(Localization.tr(lang, "Calculated automatically via Finsay", "Υπολογίστηκε αυτόματα από το Finsay"))
        return sb.toString()
    }

    private fun round2(v: Double): Double {
        return (v * 100.0).roundToLong() / 100.0
    }
}
