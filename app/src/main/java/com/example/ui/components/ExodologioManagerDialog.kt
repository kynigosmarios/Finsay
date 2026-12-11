package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.FamilyMember
import com.example.data.model.ConnectedHouseholdUser
import com.example.data.model.Household
import com.example.data.model.HouseholdRole
import com.example.data.model.UserProfile
import com.example.ui.theme.finsayColors
import com.example.ui.viewmodel.OikoNomosViewModel
import com.example.util.DefaultPayerHelper
import com.example.util.Localization
import com.example.util.ProEntitlementHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExodologioManagerDialog(
    currentHousehold: Household?,
    allHouseholds: List<Household>,
    isPremium: Boolean,
    isHouseholdOwner: (Household) -> Boolean = { true },
    getHouseholdRole: (Household) -> HouseholdRole = { if (isHouseholdOwner(it)) HouseholdRole.CREATOR else HouseholdRole.REGISTAR },
    lookupState: OikoNomosViewModel.VerifiedUserLookupState = OikoNomosViewModel.VerifiedUserLookupState.Idle,
    resolvedUsersByUid: Map<String, UserProfile> = emptyMap(),
    allMembers: List<FamilyMember> = emptyList(),
    connectedUsers: List<ConnectedHouseholdUser> = emptyList(),
    onAssignDefaultPayer: (uid: String, memberId: Long?) -> Unit = { _, _ -> },
    onAssignDefaultPayers: (householdId: String, uid: String, memberIds: List<Long>) -> Unit = { _, uid, ids ->
        onAssignDefaultPayer(uid, ids.firstOrNull())
    },
    onSearchUser: (email: String, householdId: String) -> Unit = { _, _ -> },
    onClearLookup: () -> Unit = {},
    onAddSharedUser: (householdId: String, targetUser: UserProfile, role: HouseholdRole) -> Unit = { _, _, _ -> },
    onChangeSharedUserRole: (householdId: String, targetUid: String, targetEmail: String, newRole: HouseholdRole) -> Unit = { _, _, _, _ -> },
    onRemoveSharedUser: (householdId: String, targetUid: String, targetEmail: String) -> Unit = { _, _, _ -> },
    @Suppress("UNUSED_PARAMETER") onLeaveHousehold: ((Household) -> Unit)? = null,
    appLanguage: String = "EL",
    currentUserId: String = "",
    onSelectHousehold: (Household) -> Unit,
    onCreateNewHousehold: (String) -> Unit,
    onCreateNewHouseholdWithCurrency: ((String, String) -> Unit)? = null,
    onUpdateHouseholdCurrency: ((String, String) -> Unit)? = null,
    onDeleteHousehold: ((Household) -> Unit)? = null,
    onShowPremiumPaywall: (String) -> Unit,
    isGeneratingInvite: Boolean = false,
    isGuestMode: Boolean = false,
    isPersonalPro: Boolean = isPremium,
    onSelectSharedProHousehold: ((String?) -> Unit)? = null,
    onGenerateInviteLink: ((Household, HouseholdRole) -> Unit)? = null,
    onJoinHouseholdByCode: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val colors = MaterialTheme.finsayColors

    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinByCodeDialog by remember { mutableStateOf(false) }
    var newHouseholdName by remember { mutableStateOf("") }
    var newHouseholdCurrencyCode by remember { mutableStateOf("EUR") }
    var showCreateCurrencyPicker by remember { mutableStateOf(false) }
    var householdForCurrencyEdit by remember { mutableStateOf<Household?>(null) }
    var householdToDelete by remember { mutableStateOf<Household?>(null) }
    var expandedShareHouseholdId by remember { mutableStateOf<String?>(null) }

    FinsayBottomSheet(
        onDismissRequest = onDismiss,
        title = Localization.householdManager(lang),
        subtitle = if (isPersonalPro) {
            Localization.tr(lang, "Pro (Unlimited households)", "Pro (Απεριόριστα εξοδολόγια)")
        } else {
            Localization.tr(lang, "Basic (1 household)", "Βασικό (1 εξοδολόγιο)")
        },
        closeContentDescription = Localization.close(lang)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 20.dp)
                .testTag("exodologio_manager_dialog")
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            // Scrollable content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val myHouseholds = allHouseholds

                // Section Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = null,
                            tint = colors.brand,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = Localization.tr(lang, "MY HOUSEHOLDS", "ΤΑ ΕΞΟΔΟΛΟΓΙΑ ΜΟΥ"),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.brand,
                            letterSpacing = 0.6.sp
                        )
                    }
                    FinsayBadgePill(
                        text = "${myHouseholds.size}",
                        tone = FinsayBadgeTone.BRAND
                    )
                }

                myHouseholds.forEach { household ->
                    val isSelected = household.id == currentHousehold?.id
                    val isCreator = isHouseholdOwner(household)
                    val householdRole = getHouseholdRole(household)
                    val isShareExpanded = !isGuestMode && isCreator && expandedShareHouseholdId == household.id
                    val sharedCount = household.memberUids
                        .count { it.isNotBlank() && it != household.ownerId && it != currentUserId }

                    FinsayCard(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = if (isSelected) colors.brandSoft.copy(alpha = 0.55f) else colors.subtleSurface,
                        borderColor = if (isSelected) colors.brand.copy(alpha = 0.50f) else colors.hairlineBorder,
                        borderWidth = if (isSelected) 1.2.dp else 1.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectHousehold(household)
                                        onDismiss()
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = Localization.translateHouseholdName(household.name, lang),
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (household.memberUids.size <= 1)
                                            Localization.tr(lang, "1 member", "1 μέλος")
                                        else
                                            Localization.trFormat(lang, "%1\$d members", "%1\$d μέλη", household.memberUids.size),
                                        fontSize = 12.sp,
                                        color = colors.textSecondary
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isSelected) {
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.brand,
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = Localization.tr(lang, "Selected", "Επιλεγμένο"),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (isCreator && onDeleteHousehold != null) {
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.expenseSoft,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .clickable { householdToDelete = household }
                                                .testTag("delete_household_btn_${household.id}")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = Localization.tr(lang, "Delete Household", "Διαγραφή Εξοδολογίου"),
                                                    tint = colors.expense,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HouseholdRoleBadge(role = householdRole, lang = lang)

                                HouseholdCurrencyBadge(
                                    currencyCode = household.currencyCode,
                                    isEditable = isCreator && onUpdateHouseholdCurrency != null,
                                    onClick = { householdForCurrencyEdit = household }
                                )

                                if (ProEntitlementHelper.isSharedProActiveOnHousehold(household)) {
                                    FinsayBadgePill(
                                        text = Localization.tr(lang, "PRO HOME", "PRO ΣΠΙΤΙ"),
                                        tone = FinsayBadgeTone.WARNING,
                                        leadingIcon = Icons.Rounded.Star
                                    )
                                }

                                Spacer(modifier = Modifier.weight(1f))

                                if (isCreator && !isGuestMode) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isShareExpanded) colors.brand else colors.brandSoft,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                onClearLookup()
                                                expandedShareHouseholdId =
                                                    if (isShareExpanded) null else household.id
                                            }
                                            .testTag("toggle_share_manager_${household.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = Localization.share(lang),
                                                tint = if (isShareExpanded) Color.White else colors.brand,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (sharedCount > 0) {
                                                    "${Localization.share(lang)} ($sharedCount)"
                                                } else {
                                                    Localization.share(lang)
                                                },
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isShareExpanded) Color.White else colors.brand,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Icon(
                                                imageVector = if (isShareExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = null,
                                                tint = if (isShareExpanded) Color.White else colors.brand,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Current user's own multi-select default payer picker (available to CREATOR, EDITOR & REGISTAR)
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
                                    testTag = "default_payer_self_manager_${household.id}",
                                    onSelectionChanged = { memberIds ->
                                        onAssignDefaultPayers(household.id, currentUserId, memberIds)
                                    }
                                )
                            }

                            // 1 Pro for the Whole Household toggle (personal Pro creators only; max 1 household)
                            if (isPersonalPro && isCreator && !isGuestMode && onSelectSharedProHousehold != null) {
                                val isSharedProHere = ProEntitlementHelper.isSharedProActiveOnHousehold(household) &&
                                    household.sharedProOwnerUid == currentUserId
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSharedProHere) colors.warningSoft else colors.elevatedSurface,
                                    border = BorderStroke(
                                        width = 0.8.dp,
                                        color = if (isSharedProHere) colors.warning.copy(alpha = 0.40f) else colors.hairlineBorder
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = if (isSharedProHere) colors.warning else colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = Localization.tr(lang, "Pro for whole household", "1 Pro για όλο το Σπίτι"),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = if (isSharedProHere) {
                                                    Localization.tr(
                                                        lang,
                                                        "Active: all invited members get Pro here.",
                                                        "Ενεργό: όλα τα προσκεκλημένα μέλη έχουν Pro εδώ."
                                                    )
                                                } else {
                                                    Localization.tr(
                                                        lang,
                                                        "Share your Pro with all members (1 household max).",
                                                        "Μοιράσου το Pro με όλα τα μέλη (έως 1 εξοδολόγιο)."
                                                    )
                                                },
                                                fontSize = 10.5.sp,
                                                color = colors.textSecondary
                                            )
                                        }
                                        Switch(
                                            checked = isSharedProHere,
                                            onCheckedChange = { checked ->
                                                onSelectSharedProHousehold(if (checked) household.id else null)
                                            },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = colors.warning
                                            ),
                                            modifier = Modifier.testTag("shared_pro_toggle_manager_${household.id}")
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
                                    allMembers = if (household.id == currentHousehold?.id) allMembers else emptyList(),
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
                }

                // Action 1: Add New Exodologio
                if (!isGuestMode) {
                FinsayCard(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = if (isPersonalPro) colors.brandSoft else colors.warningSoft,
                    borderColor = if (isPersonalPro) colors.brand.copy(alpha = 0.30f) else colors.warning.copy(alpha = 0.35f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onClick = {
                        if (isPersonalPro) {
                            newHouseholdName = ""
                            showCreateDialog = true
                        } else {
                            onShowPremiumPaywall("multi_exodologio")
                        }
                    },
                    modifier = Modifier.testTag("add_new_exodologio_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = Localization.createNewExodologio(lang),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        FinsayBadgePill(
                            text = "PRO",
                            tone = FinsayBadgeTone.WARNING,
                            leadingIcon = Icons.Rounded.Star
                        )
                    }
                }
                }

                // Action 2: Join existing household via Invite Link / QR / Code
                if (!isGuestMode && onJoinHouseholdByCode != null) {
                    FinsayCard(
                        shape = RoundedCornerShape(16.dp),
                        containerColor = colors.subtleSurface,
                        borderColor = colors.brand.copy(alpha = 0.32f),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        onClick = { showJoinByCodeDialog = true },
                        modifier = Modifier.testTag("manager_join_exodologio_by_qr_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.brandSoft,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCodeScanner,
                                        contentDescription = null,
                                        tint = colors.brand,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = Localization.tr(lang, "Join via Link or QR", "Σύνδεση με Link ή QR"),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = Localization.tr(
                                        lang,
                                        "Scan a household QR code or paste an invite link",
                                        "Σκανάρετε κωδικό QR ή επικολλήστε link πρόσκλησης"
                                    ),
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }

            // Sticky Bottom Close Action
            FinsayInsetDivider(modifier = Modifier.padding(vertical = 12.dp))
            Button(
                onClick = onDismiss,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.elevatedSurface,
                    contentColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .height(48.dp)
            ) {
                Text(Localization.close(lang), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.cardSurface,
            title = {
                Text(
                    text = Localization.tr(lang, "New Household", "Νέο Εξοδολόγιο"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newHouseholdName,
                        onValueChange = { newHouseholdName = it },
                        placeholder = {
                            Text(Localization.tr(lang, "e.g. Home, Work, Travel", "π.χ. Σπίτι, Εργασία, Ταξίδι"))
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = Localization.tr(lang, "Currency", "Νόμισμα"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        HouseholdCurrencyBadge(
                            currencyCode = newHouseholdCurrencyCode,
                            isEditable = true,
                            onClick = { showCreateCurrencyPicker = true }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newHouseholdName.isNotBlank()) {
                            val trimmed = newHouseholdName.trim()
                            if (onCreateNewHouseholdWithCurrency != null) {
                                onCreateNewHouseholdWithCurrency(trimmed, newHouseholdCurrencyCode)
                            } else {
                                onCreateNewHousehold(trimmed)
                            }
                            showCreateDialog = false
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.brand, contentColor = Color.White),
                    shape = CircleShape
                ) {
                    Text(Localization.tr(lang, "Create", "Δημιουργία"), fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(Localization.cancel(lang))
                }
            }
        )
    }

    if (showCreateCurrencyPicker) {
        HouseholdCurrencyPickerDialog(
            selectedCurrencyCode = newHouseholdCurrencyCode,
            lang = lang,
            onSelectCurrency = { option ->
                newHouseholdCurrencyCode = option.code
                showCreateCurrencyPicker = false
            },
            onDismiss = { showCreateCurrencyPicker = false }
        )
    }

    householdForCurrencyEdit?.let { targetHousehold ->
        HouseholdCurrencyPickerDialog(
            selectedCurrencyCode = targetHousehold.currencyCode,
            lang = lang,
            onSelectCurrency = { option ->
                onUpdateHouseholdCurrency?.invoke(targetHousehold.id, option.code)
                householdForCurrencyEdit = null
            },
            onDismiss = { householdForCurrencyEdit = null }
        )
    }

    if (householdToDelete != null) {
        AlertDialog(
            onDismissRequest = { householdToDelete = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.cardSurface,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = colors.expense,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = Localization.tr(lang, "Delete Household", "Διαγραφή Εξοδολογίου"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                val isSingle = allHouseholds.size <= 1
                val displayName = Localization.translateHouseholdName(householdToDelete?.name.orEmpty(), lang)
                Text(
                    text = if (isSingle) {
                        Localization.trFormat(
                            lang,
                            "Are you sure you want to delete \"%1\$s\"? All its expenses, incomes, categories and members will be permanently removed, and a fresh new household will be created.",
                            "Είστε βέβαιοι ότι θέλετε να διαγράψετε οριστικά το εξοδολόγιο «%1\$s»; Όλα τα έσοδα, έξοδα, κατηγορίες και μέλη του θα διαγραφούν οριστικά και θα δημιουργηθεί ένα νέο κενό εξοδολόγιο.",
                            displayName
                        )
                    } else {
                        Localization.trFormat(
                            lang,
                            "Are you sure you want to delete \"%1\$s\"? All its expenses, incomes, categories and members will be permanently removed.",
                            "Είστε βέβαιοι ότι θέλετε να διαγράψετε οριστικά το εξοδολόγιο «%1\$s»; Όλα τα έσοδα, έξοδα, κατηγορίες και μέλη του θα διαγραφούν οριστικά.",
                            displayName
                        )
                    },
                    fontSize = 14.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = householdToDelete
                        householdToDelete = null
                        if (target != null) {
                            onDeleteHousehold?.invoke(target)
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.expense, contentColor = Color.White),
                    shape = CircleShape
                ) {
                    Text(
                        text = Localization.delete(lang),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { householdToDelete = null }) {
                    Text(text = Localization.cancel(lang))
                }
            }
        )
    }

    if (showJoinByCodeDialog && onJoinHouseholdByCode != null) {
        JoinHouseholdByCodeOrQrDialog(
            appLanguage = appLanguage,
            onJoinWithCode = { code ->
                onJoinHouseholdByCode(code)
                onDismiss()
            },
            onDismiss = { showJoinByCodeDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumPaywallDialog(
    reason: String, // "multi_exodologio" or "invite_member" or "profile_upgrade"
    appLanguage: String = "EL",
    proPlanPrices: com.example.billing.BillingManager.ProPlanPrices = com.example.billing.BillingManager.ProPlanPrices(),
    onUnlockPro: (planId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val colors = MaterialTheme.finsayColors

    val paywallSubtitle = when (reason) {
        "category_limit" -> Localization.tr(lang, "Free edition allows up to 8 expense categories", "Η δωρεάν έκδοση επιτρέπει έως 8 κατηγορίες εξόδων")
        "income_category_limit" -> Localization.tr(lang, "Free edition allows up to 5 income categories", "Η δωρεάν έκδοση επιτρέπει έως 5 κατηγορίες εσόδων")
        "savings_goal_limit" -> Localization.tr(lang, "Free edition supports up to 2 active Savings Goals", "Η δωρεάν έκδοση υποστηρίζει έως 2 ενεργούς Στόχους Αποταμίευσης")
        "recurring_expense_limit" -> Localization.tr(lang, "Free edition supports up to 3 active Recurring Expenses", "Η δωρεάν έκδοση υποστηρίζει έως 3 ενεργές Πάγιες Εντολές")
        "multi_exodologio" -> Localization.tr(lang, "Unlock unlimited independent households", "Ξεκλειδώστε απεριόριστα ανεξάρτητα εξοδολόγια")
        "ocr_receipt" -> Localization.tr(lang, "Free edition includes 10 receipt scans per month. Upgrade to Pro for unlimited scans.", "Η δωρεάν έκδοση περιλαμβάνει 10 σαρώσεις αποδείξεων τον μήνα. Αναβαθμίστε σε Pro για απεριόριστες.")
        "bank_auto_catcher" -> Localization.tr(lang, "Automatic Bank Reader is a Pro feature", "Ο Αυτόματος Αναγνώστης Τραπεζών είναι δυνατότητα Pro")
        "export_report" -> Localization.tr(lang, "Exporting reports to PDF & CSV is a Pro feature", "Η εξαγωγή αναφορών σε PDF & CSV είναι δυνατότητα Pro")
        "expense_split" -> Localization.tr(lang, "Proportional Expense Split (e.g. 60%-40%) is a Pro feature", "Ο Αναλογικός Επιμερισμός Εξόδων (π.χ. 60%-40%) είναι δυνατότητα Pro")
        "shared_pro_household" -> Localization.tr(lang, "Share your Finsay Pro with all members of one household", "Μοιράσου το Finsay Pro με όλα τα μέλη ενός εξοδολογίου")
        else -> null
    }

    FinsayBottomSheet(
        onDismissRequest = onDismiss,
        title = "Finsay Pro",
        subtitle = paywallSubtitle,
        closeContentDescription = Localization.close(lang)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag("premium_paywall_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (paywallSubtitle != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.warningSoft,
                    border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = colors.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = paywallSubtitle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.warning,
                            textAlign = TextAlign.Start
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // 3 Simple Direct Activation Buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Button 1: Monthly
                Button(
                    onClick = {
                        onUnlockPro(com.example.billing.BillingManager.SUB_MONTHLY)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.elevatedSurface,
                        contentColor = colors.textPrimary
                    ),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("activate_monthly_pro")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Localization.tr(lang, "Monthly", "Μηνιαία"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = proPlanPrices.monthlyPrice?.let {
                                "$it / ${Localization.tr(lang, "month", "μήνα")}"
                            } ?: Localization.tr(lang, "2.99€ / month", "2,99€ / μήνα"),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp,
                            color = colors.warning
                        )
                    }
                }

                // Button 2: Yearly - Highlighted
                Button(
                    onClick = {
                        onUnlockPro(com.example.billing.BillingManager.SUB_YEARLY)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.warning,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("activate_yearly_pro")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = Localization.tr(lang, "Yearly", "Ετήσια"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.24f)
                            ) {
                                Text(
                                    text = Localization.tr(lang, "POPULAR", "ΔΗΜΟΦΙΛΕΣ"),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = proPlanPrices.yearlyPrice?.let {
                                "$it / ${Localization.tr(lang, "year", "έτος")}"
                            } ?: Localization.tr(lang, "29€ / year", "29€ / έτος"),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    }
                }

                // Button 3: Lifetime
                Button(
                    onClick = {
                        onUnlockPro(com.example.billing.BillingManager.INAPP_LIFETIME)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.elevatedSurface,
                        contentColor = colors.textPrimary
                    ),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("activate_lifetime_pro")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Localization.tr(lang, "Lifetime", "Lifetime"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = proPlanPrices.lifetimePrice ?: "49€",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp,
                            color = colors.warning
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = Localization.tr(
                    lang,
                    "Subscriptions auto-renew via Google Play unless cancelled in Google Play Settings before the end of the current period. Lifetime is a one-time payment.",
                    "Οι συνδρομές ανανεώνονται αυτόματα μέσω Google Play εκτός αν ακυρωθούν στις Ρυθμίσεις Google Play πριν τη λήξη της τρέχουσας περιόδου. Το Lifetime είναι εφάπαξ πληρωμή."
                ),
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Benefit List
            FinsayCard(
                shape = RoundedCornerShape(18.dp),
                containerColor = colors.subtleSurface,
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = Localization.tr(lang, "What Pro includes:", "Τι περιλαμβάνει το Finsay Pro:"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )

                    BenefitRowItem(
                        title = Localization.tr(lang, "Unlimited Expense & Income Categories", "Απεριόριστες Κατηγορίες Εξόδων & Εσόδων")
                    )
                    BenefitRowItem(
                        title = Localization.tr(lang, "Unlimited Receipt OCR & AADE QR Scans", "Απεριόριστες Σαρώσεις Αποδείξεων (OCR & QR)")
                    )
                    BenefitRowItem(
                        title = Localization.tr(lang, "Bank Notifications Auto-Catcher", "Αυτόματος Αναγνώστης Τραπεζών")
                    )
                    BenefitRowItem(
                        title = Localization.tr(lang, "Multiple Households", "Πολλαπλά Εξοδολόγια")
                    )
                    BenefitRowItem(
                        title = Localization.tr(lang, "Unlimited Goals & Recurring Expenses", "Απεριόριστοι Στόχοι & Πάγιες Εντολές")
                    )
                    BenefitRowItem(
                        title = Localization.tr(lang, "Export Reports to PDF & CSV", "Εξαγωγή Αναφορών σε PDF & CSV")
                    )
                    BenefitRowItem(
                        title = Localization.tr(lang, "Proportional Expense Split (e.g. 60%-40%)", "Αναλογικός Επιμερισμός Εξόδων (π.χ. 60%-40%)")
                    )
                    BenefitRowItem(
                        title = Localization.tr(lang, "1 Pro for the whole household", "1 Pro για όλο το Σπίτι")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("dismiss_paywall_button")
            ) {
                Text(
                    text = Localization.tr(lang, "Not now", "Όχι τώρα"),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun BenefitRowItem(
    title: String
) {
    val colors = MaterialTheme.finsayColors

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = CircleShape,
            color = colors.warningSoft,
            modifier = Modifier.size(20.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colors.warning,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary
        )
    }
}
