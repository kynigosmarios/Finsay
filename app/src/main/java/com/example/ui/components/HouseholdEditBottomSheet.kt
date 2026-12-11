package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.FamilyMember
import com.example.data.model.ConnectedHouseholdUser
import com.example.data.model.Household
import com.example.data.model.HouseholdRole
import com.example.data.model.UserProfile
import com.example.ui.theme.Amber700
import com.example.ui.theme.Emerald700
import com.example.ui.theme.finsayColors
import com.example.ui.viewmodel.OikoNomosViewModel
import com.example.util.CurrencyFormatter
import com.example.util.DefaultPayerHelper
import com.example.util.Localization
import com.example.util.ProEntitlementHelper

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HouseholdEditBottomSheet(
    household: Household,
    isSelected: Boolean,
    isCreator: Boolean,
    householdRole: HouseholdRole,
    appLanguage: String,
    currentUserId: String,
    isGuestMode: Boolean,
    isPersonalPro: Boolean,
    allMembers: List<FamilyMember>,
    connectedUsers: List<ConnectedHouseholdUser>,
    lookupState: OikoNomosViewModel.VerifiedUserLookupState,
    resolvedUsersByUid: Map<String, UserProfile>,
    isGeneratingInvite: Boolean,
    onRename: (String) -> Unit,
    onUpdateHouseholdCurrency: ((String, String) -> Unit)?,
    onAssignDefaultPayer: (uid: String, memberId: Long?) -> Unit,
    onAssignDefaultPayers: (householdId: String, uid: String, memberIds: List<Long>) -> Unit,
    onSearchUser: (email: String, householdId: String) -> Unit,
    onClearLookup: () -> Unit,
    onAddSharedUser: (householdId: String, targetUser: UserProfile, role: HouseholdRole) -> Unit,
    onChangeSharedUserRole: (householdId: String, targetUid: String, targetEmail: String, newRole: HouseholdRole) -> Unit,
    onRemoveSharedUser: (householdId: String, targetUid: String, targetEmail: String) -> Unit,
    onSelectSharedProHousehold: ((String?) -> Unit)?,
    onGenerateInviteLink: ((Household, HouseholdRole) -> Unit)?,
    onDismiss: () -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val colors = MaterialTheme.finsayColors

    var nameInput by remember(household.id) { mutableStateOf(household.name) }
    var isShareExpanded by remember(household.id) { mutableStateOf(false) }
    var showCurrencyPicker by remember(household.id) { mutableStateOf(false) }

    val currencyOption = remember(household.currencyCode) {
        CurrencyFormatter.optionForCode(household.currencyCode)
    }
    val sharedCount = remember(household.memberUids, household.ownerId, currentUserId) {
        household.memberUids.count { it.isNotBlank() && it != household.ownerId && it != currentUserId }
    }
    val isSharedProActive = ProEntitlementHelper.isSharedProActiveOnHousehold(household)
    val isSharedProOwnedByMe = isSharedProActive && household.sharedProOwnerUid == currentUserId
    val trimmedName = nameInput.trim()
    val hasPendingNameChange = isCreator && trimmedName.isNotBlank() && trimmedName != household.name.trim()
    val displayTitle = Localization.translateHouseholdName(household.name, lang).ifBlank { household.name }

    FinsayBottomSheet(
        onDismissRequest = {
            onClearLookup()
            onDismiss()
        },
        title = Localization.tr(lang, "Edit Household", "Επεξεργασία Εξοδολογίου"),
        subtitle = displayTitle,
        closeContentDescription = Localization.close(lang)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("household_edit_bottom_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Status & Role pills (compact strip)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HouseholdRoleBadge(role = householdRole, lang = lang)

                    if (isSelected) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Emerald700
                        ) {
                            Text(
                                text = Localization.tr(lang, "ACTIVE", "ΕΝΕΡΓΟ"),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (isSharedProActive) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Amber700.copy(alpha = 0.16f),
                            border = BorderStroke(0.8.dp, Amber700.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = Amber700,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = Localization.tr(lang, "PRO HOME", "PRO ΣΠΙΤΙ"),
                                    color = Amber700,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // 1. Name
                if (isCreator) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = {
                            Text(
                                text = Localization.tr(lang, "Household name", "Όνομα εξοδολογίου"),
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Emerald700,
                            focusedLabelColor = Emerald700,
                            cursorColor = Emerald700,
                            unfocusedBorderColor = colors.hairlineBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_household_name_input")
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.subtleSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.brandSoft,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = null,
                                        tint = Emerald700,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            Text(
                                text = displayTitle,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 2. Currency
                val canEditCurrency = isCreator && onUpdateHouseholdCurrency != null
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.subtleSurface,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .then(
                            if (canEditCurrency) {
                                Modifier.clickable { showCurrencyPicker = true }
                            } else {
                                Modifier
                            }
                        )
                        .testTag("edit_household_currency_row_${household.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.brandSoft,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CurrencyExchange,
                                    contentDescription = null,
                                    tint = Emerald700,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Text(
                            text = Localization.tr(lang, "Currency", "Νόμισμα"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${currencyOption.symbol} ${currencyOption.code}",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Emerald700
                            )
                            if (canEditCurrency) {
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 3. Default Payer (for currently active household)
                if (isSelected && allMembers.isNotEmpty() && currentUserId.isNotBlank()) {
                    val myDefaultPayers = DefaultPayerHelper.resolveAssignedDefaultPayers(
                        uid = currentUserId,
                        household = household,
                        members = allMembers
                    )
                    DefaultPayerMultiSelectRow(
                        selectedMembers = myDefaultPayers,
                        allMembers = allMembers,
                        lang = lang,
                        testTag = "default_payer_self_details_${household.id}",
                        onSelectionChanged = { memberIds ->
                            onAssignDefaultPayers(household.id, currentUserId, memberIds)
                        }
                    )
                }

                // 4. Sharing (creator only, signed-in)
                if (isCreator && !isGuestMode) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isShareExpanded) colors.brandSoft else colors.subtleSurface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isShareExpanded) Emerald700.copy(alpha = 0.45f) else colors.hairlineBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onClearLookup()
                                    isShareExpanded = !isShareExpanded
                                }
                                .testTag("toggle_share_details_${household.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isShareExpanded) Emerald700 else colors.brandSoft,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = Localization.share(lang),
                                            tint = if (isShareExpanded) Color.White else Emerald700,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = Localization.share(lang),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (sharedCount > 0) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Emerald700.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "$sharedCount",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Emerald700,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = if (isShareExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = if (isShareExpanded) Emerald700 else colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = isShareExpanded,
                            enter = FinsayMotion.ExpandEnter,
                            exit = FinsayMotion.ShrinkExit
                        ) {
                            HouseholdShareMask(
                                household = household,
                                appLanguage = appLanguage,
                                lookupState = lookupState,
                                resolvedUsersByUid = resolvedUsersByUid,
                                currentUserId = currentUserId,
                                allMembers = if (isSelected) allMembers else emptyList(),
                                connectedUsers = connectedUsers,
                                onAssignDefaultPayer = onAssignDefaultPayer,
                                onAssignDefaultPayers = onAssignDefaultPayers,
                                onSearchUser = onSearchUser,
                                onClearLookup = onClearLookup,
                                onAddSharedUser = onAddSharedUser,
                                onChangeSharedUserRole = onChangeSharedUserRole,
                                onRemoveSharedUser = onRemoveSharedUser,
                                isGeneratingInvite = isGeneratingInvite,
                                onGenerateInviteLink = onGenerateInviteLink
                            )
                        }
                    }
                }

                // 5. 1 Pro for the Whole Household (personal Pro creators only)
                if (isPersonalPro && isCreator && !isGuestMode && onSelectSharedProHousehold != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSharedProOwnedByMe) colors.warningSoft else colors.subtleSurface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSharedProOwnedByMe) Amber700.copy(alpha = 0.42f) else colors.hairlineBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isSharedProOwnedByMe) Amber700.copy(alpha = 0.18f) else colors.elevatedSurface,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = if (isSharedProOwnedByMe) Amber700 else colors.textSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = Localization.tr(lang, "Pro for whole household", "1 Pro για όλο το Σπίτι"),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isSharedProOwnedByMe) {
                                        Localization.tr(lang, "Active for all members", "Ενεργό για όλα τα μέλη")
                                    } else {
                                        Localization.tr(lang, "Up to 1 household", "Έως 1 εξοδολόγιο")
                                    },
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = isSharedProOwnedByMe,
                                onCheckedChange = { checked ->
                                    onSelectSharedProHousehold(if (checked) household.id else null)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Amber700
                                ),
                                modifier = Modifier.testTag("shared_pro_toggle_details_${household.id}")
                            )
                        }
                    }
                }
            }

            // Bottom Action Button
            FinsayInsetDivider(modifier = Modifier.padding(vertical = 10.dp))
            Button(
                onClick = {
                    if (hasPendingNameChange) {
                        onRename(trimmedName)
                    }
                    onClearLookup()
                    onDismiss()
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasPendingNameChange) Emerald700 else colors.elevatedSurface,
                    contentColor = if (hasPendingNameChange) Color.White else colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .height(48.dp)
                    .testTag("household_edit_save_done_button")
            ) {
                Text(
                    text = if (hasPendingNameChange) {
                        Localization.save(lang)
                    } else {
                        Localization.tr(lang, "Done", "Τέλος")
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp
                )
            }
        }
    }

    if (showCurrencyPicker && onUpdateHouseholdCurrency != null) {
        HouseholdCurrencyPickerDialog(
            selectedCurrencyCode = household.currencyCode,
            lang = lang,
            onSelectCurrency = { option ->
                onUpdateHouseholdCurrency(household.id, option.code)
                showCurrencyPicker = false
            },
            onDismiss = { showCurrencyPicker = false }
        )
    }
}
