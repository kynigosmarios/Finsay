package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.ui.components.FinsayAmountText
import com.example.ui.components.FinsayBadgePill
import com.example.ui.components.FinsayBadgeTone
import com.example.ui.components.FinsayBottomSheet
import com.example.ui.components.FinsayCard
import com.example.ui.components.FinsayCustomIcons
import com.example.ui.components.FinsayInsetDivider
import com.example.ui.components.UnknownFeatureNoticeBanner
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.AnalyticsExpenseFilterHelper
import com.example.util.AnalyticsSpecialFilter
import com.example.util.AppUpdateChecker
import com.example.util.HomeDrillDownRequest
import com.example.util.HouseholdSplitConfig
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import com.example.util.SettleUpCalculator
import com.example.util.SettleUpShareFormatter
import com.example.util.SettlementTransfer
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnalyticsSettleUpCard(
    periodExpenses: List<Expense>,
    members: List<FamilyMember>,
    activeDrillDownPeriodKey: String,
    settlePeriodTimestamp: Long,
    lang: Localization.Language,
    splitConfig: HouseholdSplitConfig? = null,
    householdName: String = "",
    periodLabel: String = "",
    currencyCode: String = "EUR",
    onDrillDownToHome: (HomeDrillDownRequest) -> Unit,
    onSettleTransfer: (FamilyMember, FamilyMember, Double, Long) -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val currencySymbol = LocalCurrencySymbol.current
    val settleUpResult = remember(periodExpenses, members, splitConfig) {
        SettleUpCalculator.calculate(periodExpenses, members, splitConfig)
    }
    var pendingSettlement by remember { mutableStateOf<SettlementTransfer?>(null) }

    FinsayCard(
        shape = RoundedCornerShape(22.dp),
        borderColor = colors.brand.copy(alpha = 0.28f),
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.testTag("settle_up_analytics_card")
    ) {
        AnalyticsSectionHeader(
            icon = FinsayCustomIcons.StatsSettleSwap,
            iconTint = colors.brand,
            iconContainerColor = colors.brandSoft,
            title = Localization.tr(lang, "Expense Settle-Up", "Εκκαθάριση Εξόδων"),
            badge = {
                FinsayBadgePill(
                    text = if (settleUpResult.isBalanced) {
                        Localization.tr(lang, "BALANCED", "ΙΣΟΣΚΕΛΙΣΜΕΝΟ")
                    } else {
                        Localization.trFormat(lang, "%1\$d transfers", "%1\$d μεταφορές", settleUpResult.transfers.size)
                    },
                    tone = if (settleUpResult.isBalanced) FinsayBadgeTone.INCOME else FinsayBadgeTone.WARNING
                )
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (settleUpResult.hasUnknownSplitTypes) {
            UnknownFeatureNoticeBanner(
                lang = lang,
                onUpdateClick = { AppUpdateChecker.openPlayStoreForUpdate(context) }
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (settleUpResult.transfers.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.incomeSoft,
                border = BorderStroke(1.dp, colors.income.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.income,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = Localization.tr(lang, "All member shares are balanced!", "Όλα τα μερίδια είναι τακτοποιημένα!"),
                        style = MaterialTheme.typography.labelLarge,
                        fontSize = 13.sp,
                        color = colors.income
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                settleUpResult.transfers.forEach { t ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.warningSoft,
                        border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                val hasDirectPairExpenses = periodExpenses.any { exp ->
                                    AnalyticsExpenseFilterHelper.matchesPayer(exp, t.toMember.id, members) &&
                                        AnalyticsExpenseFilterHelper.resolveSettleUpBeneficiaries(exp, members)
                                            .any { it.id == t.fromMember.id }
                                }
                                onDrillDownToHome(
                                    HomeDrillDownRequest(
                                        periodKey = activeDrillDownPeriodKey,
                                        typeFilter = "EXPENSE",
                                        specialFilter = if (hasDirectPairExpenses) {
                                            AnalyticsSpecialFilter(
                                                badgeLabel = "${t.toMember.name} → ${t.fromMember.name}",
                                                payerMemberId = t.toMember.id,
                                                debtorMemberId = t.fromMember.id
                                            )
                                        } else {
                                            AnalyticsSpecialFilter(
                                                badgeLabel = "${Localization.tr(lang, "Paid by", "Πλήρωσε")}: ${t.toMember.name}",
                                                payerMemberId = t.toMember.id
                                            )
                                        }
                                    )
                                )
                            }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = t.fromMember.name,
                                        style = FinsayTextStyles.rowTitle,
                                        fontSize = 13.5.sp,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = colors.warning,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = t.toMember.name,
                                        style = FinsayTextStyles.rowTitle,
                                        fontSize = 13.5.sp,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FinsayAmountText(
                                    amount = t.amount,
                                    currencySymbol = currencySymbol,
                                    style = FinsayTextStyles.rowAmount.copy(fontWeight = FontWeight.Bold),
                                    color = colors.warning
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                FilledTonalButton(
                                    onClick = { pendingSettlement = t },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = colors.brand,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 36.dp)
                                        .testTag("settle_now_${t.fromMember.id}_${t.toMember.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = Localization.settleNowAction(lang),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        FinsayInsetDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = Localization.tr(lang, "Per-Member Breakdown:", "Ανάλυση ανά Μέλος:"),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            settleUpResult.memberSummaries.forEach { s ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onDrillDownToHome(
                                HomeDrillDownRequest(
                                    periodKey = activeDrillDownPeriodKey,
                                    typeFilter = "EXPENSE",
                                    specialFilter = AnalyticsSpecialFilter(
                                        badgeLabel = "${Localization.tr(lang, "Paid by", "Πλήρωσε")}: ${s.member.name}",
                                        payerMemberId = s.member.id
                                    )
                                )
                            )
                        }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(s.member.avatarColorHex),
                            modifier = Modifier.size(10.dp)
                        ) {}
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = s.member.name,
                            style = FinsayTextStyles.rowTitle,
                            fontSize = 13.sp,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${Localization.tr(lang, "Paid", "Πλ.")} ${String.format(Locale.GERMANY, "%.0f", s.totalPaid)}$currencySymbol • ${Localization.tr(lang, "Share", "Μερ.")} ${String.format(Locale.GERMANY, "%.0f", s.totalShare)}$currencySymbol",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                            ),
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val isPositive = s.netBalance > 0.01
                        val isNegative = s.netBalance < -0.01
                        Text(
                            text = when {
                                isPositive -> "+${String.format(Locale.GERMANY, "%.2f", s.netBalance)} $currencySymbol"
                                isNegative -> "-${String.format(Locale.GERMANY, "%.2f", kotlin.math.abs(s.netBalance))} $currencySymbol"
                                else -> "0,00 $currencySymbol"
                            },
                            style = FinsayTextStyles.compactAmount,
                            color = when {
                                isPositive -> colors.income
                                isNegative -> colors.expense
                                else -> colors.textSecondary
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val text = SettleUpShareFormatter.formatShareText(
                        householdName = householdName.ifBlank { Localization.tr(lang, "Household", "Εξοδολόγιο") },
                        periodLabel = periodLabel,
                        result = settleUpResult,
                        currencyCode = currencyCode,
                        lang = lang
                    )
                    clipboardManager.setText(AnnotatedString(text))
                },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("copy_settle_up_analytics_button"),
                shape = CircleShape,
                border = BorderStroke(1.dp, colors.hairlineBorder)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = Localization.tr(lang, "Copy", "Αντιγραφή"),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = {
                    val shareText = SettleUpShareFormatter.formatShareText(
                        householdName = householdName.ifBlank { Localization.tr(lang, "Household", "Εξοδολόγιο") },
                        periodLabel = periodLabel,
                        result = settleUpResult,
                        currencyCode = currencyCode,
                        lang = lang
                    )
                    val chooserTitle = Localization.tr(lang, "Share Settlement", "Κοινοποίηση εκκαθάρισης")
                    try {
                        context.startActivity(SettleUpShareFormatter.createShareIntent(shareText, chooserTitle))
                    } catch (_: Throwable) {
                        clipboardManager.setText(AnnotatedString(shareText))
                    }
                },
                modifier = Modifier
                    .weight(1.35f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("share_settle_up_analytics_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.brand,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = Localization.tr(lang, "Share Settlement", "Κοινοποίηση εκκαθάρισης"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    pendingSettlement?.let { targetTransfer ->
        val formattedAmt = "${String.format(Locale.US, "%.2f", targetTransfer.amount)} $currencySymbol"
        FinsayBottomSheet(
            onDismissRequest = { pendingSettlement = null },
            title = Localization.settleConfirmTitle(lang),
            closeContentDescription = Localization.cancel(lang)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = Localization.settleConfirmMessage(
                        lang = lang,
                        from = targetTransfer.fromMember.name,
                        to = targetTransfer.toMember.name,
                        formattedAmount = formattedAmt
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { pendingSettlement = null },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(Localization.cancel(lang), color = colors.textPrimary)
                    }
                    Button(
                        onClick = {
                            onSettleTransfer(
                                targetTransfer.fromMember,
                                targetTransfer.toMember,
                                targetTransfer.amount,
                                settlePeriodTimestamp
                            )
                            pendingSettlement = null
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.brand,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("confirm_settle_transfer_button")
                    ) {
                        Text(Localization.settleNowAction(lang), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
