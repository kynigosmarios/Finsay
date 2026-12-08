package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.ui.viewmodel.OikoNomosViewModel
import com.example.util.DefaultPayerHelper
import com.example.util.Localization
import com.example.util.ProEntitlementHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExodologioDetailsDialog(
    currentHousehold: Household?,
    allHouseholds: List<Household>,
    isPremium: Boolean,
    isOwner: Boolean = true,
    isHouseholdOwner: (Household) -> Boolean = { isOwner },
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
    onRenameHousehold: (String) -> Unit,
    onRenameHouseholdById: ((String, String) -> Unit)? = null,
    onUpdateHouseholdCurrency: ((String, String) -> Unit)? = null,
    onSelectHousehold: (Household) -> Unit,
    onCreateNewHousehold: (String) -> Unit,
    onCreateNewHouseholdWithCurrency: ((String, String) -> Unit)? = null,
    onDeleteHousehold: ((Household) -> Unit)? = null,
    onManageMembers: () -> Unit = {},
    onShowPremiumPaywall: (String) -> Unit,
    onClearExpenses: () -> Unit,
    isGeneratingInvite: Boolean = false,
    isGuestMode: Boolean = false,
    isPersonalPro: Boolean = isPremium,
    onSelectSharedProHousehold: ((String?) -> Unit)? = null,
    onGenerateInviteLink: ((Household, HouseholdRole) -> Unit)? = null,
    onJoinHouseholdByCode: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)

    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinByCodeDialog by remember { mutableStateOf(false) }
    var newHouseholdName by remember { mutableStateOf("") }
    var newHouseholdCurrencyCode by remember { mutableStateOf("EUR") }
    var showCreateCurrencyPicker by remember { mutableStateOf(false) }
    var householdForCurrencyEdit by remember { mutableStateOf<Household?>(null) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var householdToDelete by remember { mutableStateOf<Household?>(null) }
    var householdToRename by remember { mutableStateOf<Household?>(null) }
    var renameInput by remember { mutableStateOf("") }

    val householdsList = if (allHouseholds.isNotEmpty()) allHouseholds else listOfNotNull(currentHousehold)
    var expandedShareHouseholdId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("exodologio_details_dialog")
    ) {
        // Page Header Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("exodologio_details_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = Localization.tr(lang, "Back", "Επιστροφή"),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Emerald700.copy(alpha = 0.12f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = Emerald700,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Localization.householdManager(lang),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isPersonalPro)
                            Localization.tr(lang, "Pro • Unlimited Households", "Pro • Απεριόριστα εξοδολόγια")
                        else
                            Localization.tr(lang, "Basic • 1 Household", "Βασικό • 1 εξοδολόγιο"),
                        fontSize = 11.5.sp,
                        color = if (isPersonalPro) Amber700 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Scrollable Content
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
                    // Section Title
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 2.dp)
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null, tint = Emerald700, modifier = Modifier.size(16.dp))
                        Text(
                            text = Localization.myHouseholdsHeader(lang, householdsList.size),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Emerald700,
                            letterSpacing = 0.5.sp
                        )
                    }

                    // Unified List of All Households
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        householdsList.forEach { household ->
                            val isSelected = household.id == currentHousehold?.id
                            val isCreator = isHouseholdOwner(household)
                            val householdRole = getHouseholdRole(household)
                            val isShareExpanded = !isGuestMode && isCreator && expandedShareHouseholdId == household.id
                            val sharedCount = household.memberUids
                                .count { it.isNotBlank() && it != household.ownerId && it != currentUserId }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) {
                                    Emerald700.copy(alpha = 0.08f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.2.dp else 0.8.dp,
                                    color = if (isSelected) {
                                        Emerald700.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Top Row: Selection + Title + Edit/Delete (or Leave)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (!isSelected) {
                                                    onSelectHousehold(household)
                                                    onDismiss()
                                                }
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (isSelected) Emerald700 else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )

                                        Text(
                                            text = Localization.translateHouseholdName(household.name, lang).ifBlank { household.name },
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )

                                        if (isCreator) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = Emerald700.copy(alpha = 0.12f),
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clickable {
                                                            householdToRename = household
                                                            renameInput = household.name
                                                        }
                                                        .testTag("edit_household_btn_${household.id}")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Default.Edit,
                                                            contentDescription = Localization.edit(lang),
                                                            tint = Emerald700,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }

                                                if (onDeleteHousehold != null) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = Color(0xFFEF4444).copy(alpha = 0.10f),
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clickable { householdToDelete = household }
                                                            .testTag("delete_household_details_btn_${household.id}")
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = Icons.Default.Delete,
                                                                contentDescription = Localization.tr(lang, "Delete Household", "Διαγραφή Εξοδολογίου"),
                                                                tint = Color(0xFFEF4444),
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Bottom Metadata Row: Role + ACTIVE badge + Share button
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        ) {
                                            HouseholdRoleBadge(role = householdRole, lang = lang)

                                            HouseholdCurrencyBadge(
                                                currencyCode = household.currencyCode,
                                                isEditable = isCreator && onUpdateHouseholdCurrency != null,
                                                onClick = { householdForCurrencyEdit = household }
                                            )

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

                                            if (ProEntitlementHelper.isSharedProActiveOnHousehold(household)) {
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

                                        if (isCreator && !isGuestMode) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isShareExpanded) Emerald700 else Emerald700.copy(alpha = 0.12f),
                                                modifier = Modifier
                                                    .align(Alignment.CenterVertically)
                                                    .clickable {
                                                        onClearLookup()
                                                        expandedShareHouseholdId =
                                                            if (isShareExpanded) null else household.id
                                                    }
                                                    .testTag("toggle_share_details_${household.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Share,
                                                        contentDescription = Localization.share(lang),
                                                        tint = if (isShareExpanded) Color.White else Emerald700,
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
                                                        color = if (isShareExpanded) Color.White else Emerald700,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                    Icon(
                                                        imageVector = if (isShareExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                        contentDescription = null,
                                                        tint = if (isShareExpanded) Color.White else Emerald700,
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
                                            testTag = "default_payer_self_details_${household.id}",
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
                                            color = if (isSharedProHere) Amber700.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                            border = BorderStroke(
                                                width = 0.8.dp,
                                                color = if (isSharedProHere) Amber700.copy(alpha = 0.42f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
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
                                                    imageVector = Icons.Default.Star,
                                                    contentDescription = null,
                                                    tint = if (isSharedProHere) Amber700 else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = Localization.tr(lang, "Pro for whole household", "1 Pro για όλο το Σπίτι"),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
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
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Switch(
                                                    checked = isSharedProHere,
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
                    }

                    // Button to create a new household (below the list)
                    if (!isGuestMode) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Amber700.copy(alpha = 0.09f),
                        border = BorderStroke(1.2.dp, Amber700.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isPersonalPro) {
                                    showCreateDialog = true
                                } else {
                                    onShowPremiumPaywall("multi_exodologio")
                                }
                            }
                            .testTag("add_new_exodologio_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = Localization.createNewExodologio(lang),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )

                            Spacer(modifier = Modifier.width(10.dp))

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Amber700.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, Amber700.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = Amber700,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "PRO",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Amber700
                                    )
                                }
                            }
                        }
                    }
                    }

                    // Join existing household via Invite Link / QR / Code
                    if (!isGuestMode && onJoinHouseholdByCode != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Emerald700.copy(alpha = 0.08f),
                            border = BorderStroke(1.1.dp, Emerald700.copy(alpha = 0.40f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showJoinByCodeDialog = true }
                                .testTag("join_exodologio_by_qr_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Emerald700.copy(alpha = 0.14f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.QrCodeScanner,
                                            contentDescription = null,
                                            tint = Emerald700,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = Localization.tr(lang, "Join via Link or QR", "Σύνδεση με Link ή QR"),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = Localization.tr(
                                            lang,
                                            "Scan a household QR code or paste an invite link",
                                            "Σκανάρετε κωδικό QR ή επικολλήστε link πρόσκλησης"
                                        ),
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Clear expenses button (only for owners)
                    if (isOwner) {
                        OutlinedButton(
                            onClick = { showClearConfirmDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth().height(42.dp)
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(Localization.clearAllExpenses(lang), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
    }

    // Rename Dialog
    if (householdToRename != null) {
        AlertDialog(
            onDismissRequest = { householdToRename = null },
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = Localization.tr(lang, "Rename Household", "Επεξεργασία Εξοδολογίου"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    placeholder = { Text(Localization.tr(lang, "Household name", "Όνομα εξοδολογίου")) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = householdToRename
                        val newName = renameInput.trim()
                        householdToRename = null
                        if (target != null && newName.isNotBlank()) {
                            if (target.id == currentHousehold?.id) {
                                onRenameHousehold(newName)
                            }
                            onRenameHouseholdById?.invoke(target.id, newName)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald700, contentColor = Color.White)
                ) {
                    Text(Localization.save(lang), fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { householdToRename = null }) {
                    Text(Localization.cancel(lang))
                }
            }
        )
    }

    // Create New Household Dialog
    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(Localization.tr(lang, "New Household", "Νέο Εξοδολόγιο"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newHouseholdName,
                        onValueChange = { newHouseholdName = it },
                        placeholder = { Text(Localization.tr(lang, "e.g. Home, Work, Trip", "π.χ. Σπίτι, Εργασία, Ταξίδι")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald700, contentColor = Color.White)
                ) {
                    Text(Localization.save(lang), fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text(Localization.cancel(lang)) }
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

    // Clear All Expenses Confirm Dialog
    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(Localization.clearAllExpensesConfirmTitle(lang), fontWeight = FontWeight.Bold) },
            text = { Text(Localization.clearAllExpensesConfirmMsg(lang)) },
            confirmButton = {
                Button(
                    onClick = {
                        onClearExpenses()
                        showClearConfirmDialog = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(Localization.delete(lang), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) { Text(Localization.cancel(lang)) }
            }
        )
    }

    // Delete Household Confirm Dialog
    if (householdToDelete != null) {
        AlertDialog(
            onDismissRequest = { householdToDelete = null },
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(24.dp)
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
                val hName = Localization.translateHouseholdName(householdToDelete?.name ?: "", lang)
                Text(
                    text = if (isSingle) {
                        Localization.trFormat(
                            lang,
                            "Are you sure you want to delete \"%1\$s\"? All its expenses, incomes, categories and members will be permanently removed, and a fresh new household will be created.",
                            "Είστε βέβαιοι ότι θέλετε να διαγράψετε οριστικά το εξοδολόγιο «%1\$s»; Όλα τα έσοδα, έξοδα, κατηγορίες και μέλη του θα διαγραφούν οριστικά και θα δημιουργηθεί ένα νέο κενό εξοδολόγιο.",
                            hName
                        )
                    } else {
                        Localization.trFormat(
                            lang,
                            "Are you sure you want to delete \"%1\$s\"? All its expenses, incomes, categories and members will be permanently removed.",
                            "Είστε βέβαιοι ότι θέλετε να διαγράψετε οριστικά το εξοδολόγιο «%1\$s»; Όλα τα έσοδα, έξοδα, κατηγορίες και μέλη του θα διαγραφούν οριστικά.",
                            hName
                        )
                    },
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = RoundedCornerShape(10.dp)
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
                showJoinByCodeDialog = false
                onJoinHouseholdByCode(code)
            },
            onDismiss = { showJoinByCodeDialog = false }
        )
    }
}
