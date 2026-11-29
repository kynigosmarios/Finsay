package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.finsayColors
import com.example.util.Localization

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickActionChooserDialog(
    appLanguage: String = "EL",
    onVoiceClick: () -> Unit,
    onScanReceiptClick: () -> Unit = {},
    onManualClick: () -> Unit,
    onIncomeClick: () -> Unit = {},
    onOpenAppClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val colors = MaterialTheme.finsayColors

    FinsayBottomSheet(
        onDismissRequest = onDismiss,
        title = "Finsay",
        subtitle = Localization.tr(lang, "Quick actions", "Γρήγορες ενέργειες"),
        closeContentDescription = Localization.close(lang)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag("quick_action_chooser_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FinsayGroupedCard {
                // Voice Command
                QuickActionItem(
                    title = Localization.tr(lang, "Voice Command", "Φωνητική εντολή"),
                    icon = Icons.Rounded.Mic,
                    iconBgColor = colors.brandSoft,
                    iconTint = colors.brand,
                    testTag = "quick_action_voice_option",
                    onClick = {
                        onDismiss()
                        onVoiceClick()
                    }
                )

                FinsayInsetDivider(startIndent = 66.dp)

                // Scan Receipt
                QuickActionItem(
                    title = Localization.tr(lang, "Scan Receipt", "Σάρωση Απόδειξης"),
                    icon = Icons.Rounded.CameraAlt,
                    iconBgColor = colors.warningSoft,
                    iconTint = colors.warning,
                    testTag = "quick_action_scan_receipt_option",
                    onClick = {
                        onDismiss()
                        onScanReceiptClick()
                    }
                )

                FinsayInsetDivider(startIndent = 66.dp)

                // Add Expense
                QuickActionItem(
                    title = Localization.tr(lang, "Add Expense", "Καταχώρηση Εξόδου"),
                    icon = Icons.Rounded.FlashOn,
                    iconBgColor = colors.infoSoft,
                    iconTint = colors.info,
                    testTag = "quick_action_manual_option",
                    onClick = {
                        onDismiss()
                        onManualClick()
                    }
                )

                FinsayInsetDivider(startIndent = 66.dp)

                // Add Income
                QuickActionItem(
                    title = Localization.tr(lang, "Add Income", "Καταχώρηση Εσόδου"),
                    icon = Icons.Rounded.TrendingUp,
                    iconBgColor = colors.incomeSoft,
                    iconTint = colors.income,
                    testTag = "quick_action_income_option",
                    onClick = {
                        onDismiss()
                        onIncomeClick()
                    }
                )

                FinsayInsetDivider(startIndent = 66.dp)

                // Open App
                QuickActionItem(
                    title = Localization.tr(lang, "Open App", "Άνοιγμα εφαρμογής"),
                    icon = Icons.Rounded.Dashboard,
                    iconBgColor = colors.elevatedSurface,
                    iconTint = colors.textPrimary,
                    testTag = "quick_action_open_app_option",
                    onClick = {
                        onDismiss()
                        onOpenAppClick()
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun QuickActionItem(
    title: String,
    icon: ImageVector,
    iconBgColor: Color,
    iconTint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.finsayColors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = iconBgColor,
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(20.dp)
        )
    }
}
