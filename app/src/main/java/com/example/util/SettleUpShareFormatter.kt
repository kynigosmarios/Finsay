package com.example.util

import android.content.Intent
import java.util.Locale

/**
 * Formats a clean, Viber / WhatsApp / Signal-ready Settle-Up summary across all 10 languages.
 */
object SettleUpShareFormatter {

    fun formatShareText(
        householdName: String,
        periodLabel: String,
        result: SettleUpResult,
        currencyCode: String = "EUR",
        lang: Localization.Language = Localization.Language.GREEK
    ): String {
        val homeCode = CurrencyFormatter.optionForCode(currencyCode).code
        val homeSymbol = CurrencyFormatter.symbolForCode(homeCode)
        val safeTitle = householdName.ifBlank { Localization.myExodologio(lang) }
        val sb = StringBuilder()

        sb.append(
            Localization.trFormat(
                lang,
                "Finsay Settlement — %1\$s",
                "Εκκαθάριση Finsay — %1\$s",
                safeTitle
            )
        )
        if (periodLabel.isNotBlank()) {
            sb.append(" (").append(periodLabel).append(")")
        }
        sb.append("\n")

        sb.append(
            Localization.trFormat(
                lang,
                "Total expenses: %1\$s",
                "Σύνολο εξόδων: %1\$s",
                formatAmount(result.totalHouseholdExpenses, homeSymbol)
            )
        )
        sb.append("\n\n")

        if (result.transfers.isEmpty()) {
            sb.append(
                Localization.tr(
                    lang,
                    "All settled! Nobody owes anything.",
                    "Όλα ισοφαρισμένα! Κανείς δεν χρωστάει σε κανέναν."
                )
            )
        } else {
            sb.append(
                Localization.tr(
                    lang,
                    "Transfers to settle:",
                    "Μεταφορές για ισοφάριση:"
                )
            )
            sb.append("\n")
            for (transfer in result.transfers) {
                val amtLabel = formatAmount(transfer.amount, homeSymbol)
                sb.append("• ")
                    .append(transfer.fromMember.name)
                    .append(" → ")
                    .append(transfer.toMember.name)
                    .append(": ")
                    .append(amtLabel)
                    .append("\n")
            }
        }

        return sb.toString().trim()
    }

    private fun formatAmount(amount: Double, symbol: String): String =
        "${String.format(Locale.GERMANY, "%.2f", amount)} $symbol"

    fun createShareIntent(
        shareText: String,
        chooserTitle: String
    ): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        return Intent.createChooser(sendIntent, chooserTitle)
    }
}
