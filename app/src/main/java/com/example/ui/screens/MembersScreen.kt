package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.entity.Expense
import com.example.data.entity.FamilyMember
import com.example.data.model.Household
import com.example.ui.components.ExpenseSplitSection
import com.example.ui.components.FinsayBadgePill
import com.example.ui.components.FinsayBadgeTone
import com.example.ui.components.FinsayBottomSheet
import com.example.ui.components.FinsayCard
import com.example.ui.components.FinsayEmptyState
import com.example.ui.components.FinsaySegmentedControl
import com.example.ui.theme.finsayColors
import com.example.util.HouseholdSplitConfig
import com.example.util.Localization
import com.example.util.toSplitConfig
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MembersScreen(
    members: List<FamilyMember>,
    currentHousehold: Household?,
    isPremium: Boolean,
    appLanguage: String,
    canManage: Boolean = true,
    currentUserEmail: String = "",
    deletedMembers: List<FamilyMember> = emptyList(),
    expenses: List<Expense> = emptyList(),
    onAddMember: () -> Unit,
    onEditMember: (FamilyMember) -> Unit,
    onDeleteMember: (FamilyMember) -> Unit,
    onRestoreMember: (FamilyMember) -> Unit = {},
    onPermanentDeleteMember: (FamilyMember) -> Unit = {},
    onRemoveInvitedEmail: ((String) -> Unit)? = null,
    onUpdateMemberColor: (FamilyMember, Long) -> Unit,
    onMoveMemberUp: (FamilyMember) -> Unit,
    onMoveMemberDown: (FamilyMember) -> Unit,
    onShowPremiumPaywall: (String) -> Unit,
    onSaveSplitConfig: (HouseholdSplitConfig) -> Unit = {},
    onShareInviteCode: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val colors = MaterialTheme.finsayColors

    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Members, 1 = Expense Split
    var memberToDelete by remember { mutableStateOf<FamilyMember?>(null) }
    var showDeletedMembersDialog by remember { mutableStateOf(false) }
    var memberToPermanentlyDelete by remember { mutableStateOf<FamilyMember?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        FinsayCard(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Localization.tr(lang, "Household Members", "Μέλη Εξοδολογίου"),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (members.size == 1) {
                            Localization.tr(lang, "1 member", "1 μέλος")
                        } else {
                            Localization.trFormat(lang, "%1\$d members", "%1\$d μέλη", members.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                if (canManage) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            if (!isPremium && members.size >= 4) {
                                onShowPremiumPaywall("members_limit")
                            } else {
                                onAddMember()
                            }
                        },
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("add_member_button"),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.brand,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = Localization.tr(lang, "Add", "Προσθήκη"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        FinsaySegmentedControl(
            options = listOf(
                Localization.tabMembers(lang),
                Localization.tr(lang, "Expense Split", "Επιμερισμός")
            ),
            selectedIndex = selectedSection,
            onSelect = { selectedSection = it },
            itemTestTags = listOf("members_tab_list", "members_tab_expense_split"),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        if (selectedSection == 1) {
            ExpenseSplitSection(
                members = members,
                splitConfig = currentHousehold?.toSplitConfig() ?: HouseholdSplitConfig(),
                isPremium = isPremium,
                canManage = canManage,
                appLanguage = appLanguage,
                onSaveSplitConfig = onSaveSplitConfig,
                onShowPremiumPaywall = onShowPremiumPaywall
            )
        } else if (members.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FinsayEmptyState(
                        icon = Icons.Rounded.Group,
                        title = Localization.tr(lang, "No members added", "Δεν υπάρχουν μέλη")
                    )
                    if (canManage) {
                        Button(
                            onClick = onAddMember,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.brand, contentColor = Color.White),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("empty_add_member_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Localization.tr(lang, "Add Member", "Προσθήκη Μέλους"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "top_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(2.dp))
                }

                itemsIndexed(
                    items = members,
                    key = { _, m -> if (m.id > 0) "member_${m.id}" else "mem_tmp_${m.name}" },
                    contentType = { _, _ -> "member_card" }
                ) { index, member ->
                    val avatarColor = Color(member.avatarColorHex)

                    FinsayCard(
                        modifier = Modifier
                            .animateItem()
                            .testTag("member_card_${member.id}"),
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = canManage) { onEditMember(member) }
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = avatarColor,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = member.name.take(1).uppercase(Locale.getDefault()),
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = member.name,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = avatarColor.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = Localization.translateRole(member.role, lang),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = avatarColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (member.isDefault) {
                                            FinsayBadgePill(
                                                text = Localization.tr(lang, "Default", "Προεπιλογή"),
                                                tone = FinsayBadgeTone.BRAND,
                                                leadingIcon = Icons.Rounded.Star
                                            )
                                        }
                                    }
                                }
                            }

                            if (canManage) {
                                Spacer(modifier = Modifier.width(4.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (members.size > 1) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(if (index > 0) colors.elevatedSurface else Color.Transparent)
                                                .clickable(enabled = index > 0) { onMoveMemberUp(member) }
                                                .testTag("move_up_mem_${member.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = "Move Up",
                                                modifier = Modifier.size(15.dp),
                                                tint = if (index > 0) colors.textSecondary else Color.Transparent
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(if (index < members.size - 1) colors.elevatedSurface else Color.Transparent)
                                                .clickable(enabled = index < members.size - 1) { onMoveMemberDown(member) }
                                                .testTag("move_down_mem_${member.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowDownward,
                                                contentDescription = "Move Down",
                                                modifier = Modifier.size(15.dp),
                                                tint = if (index < members.size - 1) colors.textSecondary else Color.Transparent
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(colors.brandSoft)
                                            .clickable { onEditMember(member) }
                                            .testTag("edit_mem_${member.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit",
                                            modifier = Modifier.size(15.dp),
                                            tint = colors.brand
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(colors.expenseSoft)
                                            .clickable { memberToDelete = member }
                                            .testTag("delete_mem_${member.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete",
                                            modifier = Modifier.size(15.dp),
                                            tint = colors.expense
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Recycle Bin / Soft-deleted members access button at the bottom
                if (canManage) {
                    item(key = "deleted_members_btn", contentType = "footer_button") {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { showDeletedMembersDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("deleted_members_button"),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, colors.hairlineBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Localization.trFormat(lang, "Deleted Members (%1\$d)", "Διαγραμμένα Μέλη (%1\$d)", deletedMembers.size),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                item(key = "bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(92.dp))
                }
            }
        }
    }

    // 1. Soft-Delete Member Confirmation Dialog
    if (memberToDelete != null) {
        val m = memberToDelete!!
        AlertDialog(
            onDismissRequest = { memberToDelete = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.cardSurface,
            title = {
                Text(
                    text = Localization.tr(lang, "Delete Member?", "Διαγραφή Μέλους;"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = Localization.trFormat(
                        lang,
                        "\"%1\$s\" will move to Deleted Members. Existing expenses and stats remain intact.",
                        "«%1\$s» θα μεταφερθεί στα Διαγραμμένα. Τα έξοδα και στατιστικά διατηρούνται.",
                        m.name
                    ),
                    fontSize = 13.5.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteMember(m)
                        memberToDelete = null
                    }
                ) {
                    Text(
                        text = Localization.delete(lang),
                        color = colors.expense,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { memberToDelete = null }) {
                    Text(Localization.cancel(lang))
                }
            }
        )
    }

    // 2. Recycle Bin Bottom Sheet ("Διαγραμμένα Μέλη")
    if (showDeletedMembersDialog) {
        FinsayBottomSheet(
            onDismissRequest = { showDeletedMembersDialog = false },
            title = Localization.tr(lang, "Deleted Members", "Διαγραμμένα Μέλη"),
            closeContentDescription = Localization.close(lang)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .testTag("deleted_members_dialog"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (deletedMembers.isEmpty()) {
                    FinsayEmptyState(
                        icon = Icons.Rounded.DeleteOutline,
                        title = Localization.tr(lang, "No deleted members.", "Δεν υπάρχουν διεγραμμένα μέλη.")
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((deletedMembers.size * 68).coerceAtMost(320).dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(deletedMembers, key = { _, m -> "del_mem_${m.id}_${m.name}" }) { _, member ->
                            FinsayCard(
                                shape = RoundedCornerShape(16.dp),
                                containerColor = colors.subtleSurface,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(member.avatarColorHex),
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = member.name.take(1).uppercase(Locale.getDefault()),
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = member.name,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = Localization.translateRole(member.role, lang),
                                                fontSize = 11.sp,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Button(
                                            onClick = { onRestoreMember(member) },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.brand, contentColor = Color.White),
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Restore,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = Localization.tr(lang, "Restore", "Επαναφορά"),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(colors.expenseSoft)
                                                .clickable { memberToPermanentlyDelete = member }
                                                .testTag("perm_del_${member.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Permanent Delete",
                                                modifier = Modifier.size(15.dp),
                                                tint = colors.expense
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.elevatedSurface
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = colors.info,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = Localization.tr(
                                lang,
                                "Deleting a member preserves all historical statistics and recorded expenses.",
                                "Η διαγραφή μέλους δεν αλλοιώνει τα παλαιότερα στατιστικά και καταχωρημένα έξοδα."
                            ),
                            fontSize = 11.5.sp,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }

    // 3. Permanent Member Deletion Confirmation
    if (memberToPermanentlyDelete != null) {
        val target = memberToPermanentlyDelete!!
        AlertDialog(
            onDismissRequest = { memberToPermanentlyDelete = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.cardSurface,
            title = {
                Text(
                    text = Localization.tr(lang, "Permanently Delete?", "Οριστική Διαγραφή;"),
                    fontWeight = FontWeight.Bold,
                    color = colors.expense
                )
            },
            text = {
                Text(
                    text = Localization.trFormat(
                        lang,
                        "Are you sure you want to permanently remove member \"%1\$s\"? Historical expenses and stats will remain intact.",
                        "Είστε βέβαιοι ότι θέλετε να καταργήσετε οριστικά το μέλος «%1\$s»; Τα ιστορικά έξοδα και τα στατιστικά δεν θα αλλοιωθούν.",
                        target.name
                    ),
                    fontSize = 13.5.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPermanentDeleteMember(target)
                        memberToPermanentlyDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.expense, contentColor = Color.White),
                    shape = CircleShape
                ) {
                    Text(
                        text = Localization.tr(lang, "Permanently Delete", "Οριστική Διαγραφή"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { memberToPermanentlyDelete = null }) {
                    Text(Localization.cancel(lang))
                }
            }
        )
    }
}
