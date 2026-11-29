package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Household
import com.example.data.model.SyncStatusState
import com.example.ui.theme.finsayColors
import com.example.util.Localization

@Composable
fun HouseholdActiveBar(
    currentHousehold: Household?,
    households: List<Household>,
    appLanguage: String,
    isDarkTheme: Boolean,
    onSelectHousehold: (Household) -> Unit,
    onManageHouseholdsClick: () -> Unit,
    onCreateNewHouseholdClick: () -> Unit,
    onSwitchClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPro: Boolean = false,
    currentUserId: String = "",
    syncStatus: SyncStatusState = SyncStatusState.SYNCED,
    activityCount: Int = 0,
    onOpenActivity: (() -> Unit)? = null,
    onRefreshSync: (() -> Unit)? = null
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val colors = MaterialTheme.finsayColors
    val displayName = currentHousehold?.name
        ?.takeIf { it.isNotBlank() }
        ?.let { Localization.translateHouseholdName(it, lang) }
        ?: Localization.defaultHouseholdName(lang)

    val syncColor = when (syncStatus) {
        SyncStatusState.SYNCING -> colors.warning
        SyncStatusState.SYNCED -> colors.income
        SyncStatusState.OFFLINE -> colors.expense
    }
    val syncBg = when (syncStatus) {
        SyncStatusState.SYNCING -> colors.warningSoft
        SyncStatusState.SYNCED -> colors.incomeSoft
        SyncStatusState.OFFLINE -> colors.expenseSoft
    }
    val syncIcon = when (syncStatus) {
        SyncStatusState.OFFLINE -> Icons.Rounded.CloudOff
        SyncStatusState.SYNCING, SyncStatusState.SYNCED -> Icons.Rounded.CloudSync
    }
    val syncLabel = when (syncStatus) {
        SyncStatusState.SYNCING -> Localization.syncingStatus(lang)
        SyncStatusState.SYNCED -> Localization.syncedStatus(lang)
        SyncStatusState.OFFLINE -> Localization.offlineStatus(lang)
    }

    val householdInteraction = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: sleek pill switcher showing active household + live sync dot + PRO tag
        Surface(
            shape = CircleShape,
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.hairlineBorder),
            modifier = Modifier
                .weight(1f, fill = false)
                .defaultMinSize(minHeight = 36.dp)
                .finsayPressScale(householdInteraction, pressedScale = 0.97f)
                .clip(CircleShape)
                .clickable(
                    interactionSource = householdInteraction,
                    indication = ripple(),
                    onClick = onManageHouseholdsClick
                )
                .testTag("household_active_bar")
        ) {
            Row(
                modifier = Modifier.padding(start = 11.dp, end = 9.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(syncColor)
                )
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isPro) {
                    Surface(
                        shape = CircleShape,
                        color = colors.brandSoft
                    ) {
                        Text(
                            text = "PRO",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.brand,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = Localization.tr(lang, "Active Household", "Ενεργό Εξοδολόγιο"),
                    tint = colors.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Row(
            modifier = Modifier.padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Sync status circle
            Surface(
                shape = CircleShape,
                color = syncBg,
                border = BorderStroke(0.8.dp, syncColor.copy(alpha = 0.25f)),
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .then(
                        if (onRefreshSync != null) {
                            Modifier.clickable { onRefreshSync() }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("household_sync_status_pill")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = syncIcon,
                        contentDescription = syncLabel,
                        tint = syncColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Activity History circle
            if (onOpenActivity != null) {
                Surface(
                    shape = CircleShape,
                    color = colors.cardSurface,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable { onOpenActivity() }
                        .testTag("household_activity_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = Localization.activityHistoryTitle(lang),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // Quick switch household circle
            Surface(
                shape = CircleShape,
                color = colors.cardSurface,
                border = BorderStroke(1.dp, colors.hairlineBorder),
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onSwitchClick() }
                    .testTag("household_switch_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = Localization.tr(lang, "Switch Household", "Αλλαγή Εξοδολογίου"),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}
