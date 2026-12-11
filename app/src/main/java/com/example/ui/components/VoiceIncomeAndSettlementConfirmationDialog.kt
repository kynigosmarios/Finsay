package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.ui.theme.Amber700
import com.example.ui.theme.Emerald700
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import com.example.util.VoiceIntentParser
import java.util.Locale

@Composable
fun VoiceIncomeConfirmationDialog(
    pendingIncome: VoiceIntentParser.ParsedVoiceIncome,
    incomeCategories: List<ExpenseCategory>,
    members: List<FamilyMember>,
    appLanguage: String = "EL",
    onConfirm: (
        title: String,
        amount: Double,
        category: String,
        memberId: Long,
        memberName: String,
        timestamp: Long,
        note: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val currencySymbol = LocalCurrencySymbol.current

    var title by remember(pendingIncome) { mutableStateOf(pendingIncome.title) }
    var amountText by remember(pendingIncome) {
        mutableStateOf(
            if (pendingIncome.amount > 0.0) String.format(Locale.US, "%.2f", pendingIncome.amount) else ""
        )
    }
    var selectedCategory by remember(pendingIncome) { mutableStateOf(pendingIncome.category) }
    var selectedMemberId by remember(pendingIncome) { mutableStateOf(pendingIncome.memberId) }
    var selectedMemberName by remember(pendingIncome) { mutableStateOf(pendingIncome.memberName) }

    val availableCategoryNames = remember(incomeCategories, pendingIncome, lang) {
        val base = incomeCategories.map { it.name }.ifEmpty {
            listOf(
                Localization.translateCategory("Salary", lang),
                Localization.translateCategory("Rent", lang),
                Localization.translateCategory("Business / Freelance", lang),
                Localization.translateCategory("Bonus / Gift", lang),
                Localization.translateCategory("Other", lang)
            )
        }
        if (selectedCategory.isNotBlank() && base.none { it.equals(selectedCategory, ignoreCase = true) }) {
            listOf(selectedCategory) + base
        } else {
            base
        }
    }

    val parsedAmount = amountText.replace(",", ".").trim().toDoubleOrNull() ?: 0.0
    val canSave = title.isNotBlank() && parsedAmount > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("voice_income_confirm_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.AccountBalanceWallet,
                contentDescription = null,
                tint = Emerald700,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = Localization.tr(lang, "Confirm Voice Income", "Επιβεβαίωση Φωνητικού Εσόδου"),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (pendingIncome.originalPrompt.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Emerald700.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "\"${pendingIncome.originalPrompt}\"",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(Localization.tr(lang, "Title", "Τίτλος")) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_income_title_input")
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        val cleaned = input.filter { it.isDigit() || it == '.' || it == ',' }
                        if (cleaned.count { it == '.' || it == ',' } <= 1) amountText = cleaned
                    },
                    label = { Text(Localization.tr(lang, "Amount", "Ποσό")) },
                    suffix = { Text(currencySymbol, fontWeight = FontWeight.Bold) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_income_amount_input")
                )

                // Category chips
                Text(
                    text = Localization.tr(lang, "Income Category", "Κατηγορία Εσόδου"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableCategoryNames.forEach { catName ->
                        val isSelected = selectedCategory.equals(catName, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = catName },
                            label = {
                                Text(
                                    text = Localization.translateCategory(catName, lang),
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Emerald700.copy(alpha = 0.16f),
                                selectedLabelColor = Emerald700
                            )
                        )
                    }
                }

                // Member chips
                if (members.isNotEmpty()) {
                    Text(
                        text = Localization.tr(lang, "Member", "Μέλος"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        members.forEach { member ->
                            val isSelected = selectedMemberId == member.id
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedMemberId = member.id
                                    selectedMemberName = member.name
                                },
                                label = { Text(member.name, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Emerald700.copy(alpha = 0.16f),
                                    selectedLabelColor = Emerald700
                                )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (canSave) {
                        onConfirm(
                            title.trim(),
                            parsedAmount,
                            selectedCategory.ifBlank { Localization.translateCategory("Salary", lang) },
                            selectedMemberId,
                            selectedMemberName.ifBlank { Localization.familyShared(lang) },
                            pendingIncome.timestamp,
                            pendingIncome.originalPrompt
                        )
                    }
                },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("voice_income_save_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(Localization.save(lang), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(Localization.cancel(lang))
            }
        }
    )
}

@Composable
fun VoiceSettlementConfirmationDialog(
    pendingSettlement: VoiceIntentParser.ParsedVoiceSettlement,
    members: List<FamilyMember>,
    appLanguage: String = "EL",
    onConfirm: (fromMember: FamilyMember, toMember: FamilyMember, amount: Double, timestamp: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val currencySymbol = LocalCurrencySymbol.current

    var fromMember by remember(pendingSettlement, members) {
        mutableStateOf(pendingSettlement.fromMember ?: members.firstOrNull())
    }
    var toMember by remember(pendingSettlement, members) {
        mutableStateOf(pendingSettlement.toMember)
    }
    var amountText by remember(pendingSettlement) {
        mutableStateOf(
            if (pendingSettlement.amount > 0.0) String.format(Locale.US, "%.2f", pendingSettlement.amount) else ""
        )
    }

    val parsedAmount = amountText.replace(",", ".").trim().toDoubleOrNull() ?: 0.0
    val isValidPair = fromMember != null && toMember != null && fromMember!!.id != toMember!!.id
    val canSave = isValidPair && parsedAmount > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("voice_settlement_confirm_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.SwapHoriz,
                contentDescription = null,
                tint = Emerald700,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = Localization.tr(lang, "Confirm Voice Settlement", "Επιβεβαίωση Φωνητικής Εξόφλησης"),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (pendingSettlement.originalPrompt.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Emerald700.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "\"${pendingSettlement.originalPrompt}\"",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                if (members.size < 2) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Amber700.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Amber700.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = Localization.tr(
                                lang,
                                "Add at least 2 members to record a settlement transfer.",
                                "Προσθέστε τουλάχιστον 2 μέλη για καταχώρηση εξόφλησης."
                            ),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    // Summary arrow badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = fromMember?.name ?: "?",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Emerald700,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = toMember?.name ?: Localization.tr(lang, "Select recipient", "Επιλέξτε παραλήπτη"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = if (toMember != null) Emerald700 else Amber700
                        )
                    }

                    // From member chips
                    Text(
                        text = Localization.tr(lang, "Paid by", "Πλήρωσε"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        members.forEach { m ->
                            val selected = fromMember?.id == m.id
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    fromMember = m
                                    if (toMember?.id == m.id) toMember = null
                                },
                                label = { Text(m.name, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Emerald700.copy(alpha = 0.16f),
                                    selectedLabelColor = Emerald700
                                )
                            )
                        }
                    }

                    // To member chips
                    Text(
                        text = Localization.tr(lang, "Paid to", "Προς"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (toMember == null) Amber700 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        members.filter { it.id != fromMember?.id }.forEach { m ->
                            val selected = toMember?.id == m.id
                            FilterChip(
                                selected = selected,
                                onClick = { toMember = m },
                                label = { Text(m.name, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Emerald700.copy(alpha = 0.16f),
                                    selectedLabelColor = Emerald700
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { input ->
                            val cleaned = input.filter { it.isDigit() || it == '.' || it == ',' }
                            if (cleaned.count { it == '.' || it == ',' } <= 1) amountText = cleaned
                        },
                        label = { Text(Localization.tr(lang, "Settlement Amount", "Ποσό Εξόφλησης")) },
                        suffix = { Text(currencySymbol, fontWeight = FontWeight.Bold) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_settlement_amount_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val f = fromMember
                    val t = toMember
                    if (f != null && t != null && f.id != t.id && parsedAmount > 0.0) {
                        onConfirm(f, t, parsedAmount, pendingSettlement.timestamp)
                    }
                },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("voice_settlement_save_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(Localization.save(lang), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(Localization.cancel(lang))
            }
        }
    )
}
