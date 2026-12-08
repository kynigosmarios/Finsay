package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.FamilyMember
import com.example.ui.theme.finsayColors
import com.example.util.ExpenseSplitRulesHelper
import com.example.util.HouseholdSplitConfig
import com.example.util.Localization
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Proportional Expense Split editor & summary card inside MembersScreen (v1.1.2).
 *
 * Allows CREATOR & EDITOR (with Finsay Pro) to define per-member percentage shares
 * summing to 100% (including 0% for non-contributing members such as children),
 * either for all months (default) or for specific months (YYYY-MM).
 */
@Composable
fun ExpenseSplitSection(
    members: List<FamilyMember>,
    splitConfig: HouseholdSplitConfig,
    isPremium: Boolean,
    canManage: Boolean,
    appLanguage: String,
    onSaveSplitConfig: (HouseholdSplitConfig) -> Unit,
    onShowPremiumPaywall: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val colors = MaterialTheme.finsayColors
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("expense_split_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (members.size < 2) {
            FinsayCard(
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.brandSoft,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Percent,
                                contentDescription = null,
                                tint = colors.brand,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Localization.tr(lang, "Proportional Expense Split", "Αναλογικός Επιμερισμός Εξόδων"),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = Localization.tr(
                                lang,
                                "Add at least 2 members to configure custom expense splits.",
                                "Προσθέστε τουλάχιστον 2 μέλη για να ορίσετε επιμερισμό εξόδων."
                            ),
                            fontSize = 12.5.sp,
                            color = colors.textSecondary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(92.dp))
            return
        }

        // Pro gate card when user does not have Pro in this household
        if (!isPremium) {
            FinsayCard(
                shape = RoundedCornerShape(20.dp),
                containerColor = colors.warningSoft.copy(alpha = 0.55f),
                borderColor = colors.warning.copy(alpha = 0.35f),
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.testTag("expense_split_pro_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Percent,
                                contentDescription = null,
                                tint = colors.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = Localization.tr(lang, "Proportional Expense Split", "Αναλογικός Επιμερισμός Εξόδων"),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                        FinsayBadgePill(
                            text = "PRO",
                            tone = FinsayBadgeTone.WARNING,
                            leadingIcon = Icons.Rounded.Star
                        )
                    }

                    Text(
                        text = Localization.tr(
                            lang,
                            "Split common household expenses by custom percentages (e.g. 60%-40% or 50%-50%-0%-0%) across all months or specific months.",
                            "Επιμερίστε τα κοινά έξοδα του εξοδολογίου με προσαρμοσμένα ποσοστά (π.χ. 60%-40% ή 50%-50%-0%-0%) για όλους τους μήνες ή συγκεκριμένους μήνες."
                        ),
                        fontSize = 12.5.sp,
                        color = colors.textSecondary,
                        lineHeight = 18.sp
                    )

                    if (canManage) {
                        Button(
                            onClick = { onShowPremiumPaywall("expense_split") },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.warning,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("expense_split_unlock_pro_button")
                        ) {
                            Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Localization.tr(lang, "Unlock with Finsay Pro", "Ξεκλείδωμα με Finsay Pro"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                }
            }

            ActiveRulesSummaryCard(
                members = members,
                splitConfig = splitConfig,
                canEdit = false,
                lang = lang,
                onEditMonth = {},
                onDeleteMonth = {},
                onResetDefault = {}
            )

            Spacer(modifier = Modifier.height(92.dp))
            return
        }

        // Read-only view for REGISTAR (cannot manage split rules)
        if (!canManage) {
            FinsayCard(
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = colors.brand,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = Localization.tr(
                            lang,
                            "Only the Creator and Editors can edit expense split rules.",
                            "Μόνο ο Δημιουργός και οι Διαχειριστές μπορούν να επεξεργαστούν τον επιμερισμό."
                        ),
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                }
            }
            ActiveRulesSummaryCard(
                members = members,
                splitConfig = splitConfig,
                canEdit = false,
                lang = lang,
                onEditMonth = {},
                onDeleteMonth = {},
                onResetDefault = {}
            )
            Spacer(modifier = Modifier.height(92.dp))
            return
        }

        // Editable Pro view for CREATOR & EDITOR
        val nowCal = remember { Calendar.getInstance() }
        var scopeIndex by remember { mutableIntStateOf(0) } // 0 = All months, 1 = Specific months
        var pickerYear by remember { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
        var selectedMonthKeys by remember {
            mutableStateOf(
                setOf(
                    String.format(
                        Locale.US,
                        "%04d-%02d",
                        nowCal.get(Calendar.YEAR),
                        nowCal.get(Calendar.MONTH) + 1
                    )
                )
            )
        }

        // Draft text map keyed by member.id
        var draftInputs by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }

        fun loadDraftFromPercentages(source: Map<Long, Double>) {
            val base = if (source.isNotEmpty()) {
                source
            } else {
                ExpenseSplitRulesHelper.buildEqualPercentages(members)
            }
            draftInputs = members.associate { m ->
                val value = base[m.id] ?: 0.0
                m.id to formatPercentInput(value)
            }
        }

        // Sync draft whenever members list, saved config, or scope changes
        LaunchedEffect(members, splitConfig, scopeIndex) {
            if (scopeIndex == 0) {
                loadDraftFromPercentages(splitConfig.defaultPercentages)
            } else {
                val firstSelected = selectedMonthKeys.sorted().firstOrNull()
                val existing = firstSelected?.let { splitConfig.monthlyPercentages[it] }
                loadDraftFromPercentages(existing ?: splitConfig.defaultPercentages)
            }
        }

        val parsedPercentages = remember(draftInputs, members) {
            members.associate { m ->
                val raw = draftInputs[m.id].orEmpty().replace(',', '.').trim()
                val parsed = raw.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                m.id to parsed
            }
        }
        val totalPercent = remember(parsedPercentages) { parsedPercentages.values.sum() }
        val isSumValid = abs(totalPercent - 100.0) <= 0.01
        val hasParentsAndChildren = remember(members) {
            members.any { Localization.canonicalRoleKey(it.role) != "CHILD" } &&
                members.any { Localization.canonicalRoleKey(it.role) == "CHILD" }
        }

        // Card 1: Scope Selector (All months vs Specific months)
        FinsayCard(
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = Localization.tr(lang, "Applies to", "Ισχύει για"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                FinsaySegmentedControl(
                    options = listOf(
                        Localization.tr(lang, "All months", "Όλοι οι μήνες"),
                        Localization.tr(lang, "Specific months", "Συγκεκριμένοι μήνες")
                    ),
                    selectedIndex = scopeIndex,
                    onSelect = { scopeIndex = it },
                    itemTestTags = listOf("split_scope_all_months", "split_scope_specific_months")
                )

                if (scopeIndex == 1) {
                    // Year switcher
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { pickerYear -= 1 },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("split_year_prev")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = Localization.tr(lang, "Previous year", "Προηγούμενο έτος"),
                                tint = colors.textPrimary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = colors.brand,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = pickerYear.toString(),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                        IconButton(
                            onClick = { pickerYear += 1 },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("split_year_next")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = Localization.tr(lang, "Next year", "Επόμενο έτος"),
                                tint = colors.textPrimary
                            )
                        }
                    }

                    // 4x3 Month selection grid
                    val dateLocale = remember(lang) { Localization.getDateLocale(lang) }
                    val shortMonthLabels = remember(lang) {
                        val cal = Calendar.getInstance()
                        val sdf = SimpleDateFormat("MMM", dateLocale)
                        (0..11).map { m ->
                            cal.set(Calendar.DAY_OF_MONTH, 1)
                            cal.set(Calendar.MONTH, m)
                            sdf.format(cal.time).replaceFirstChar {
                                if (it.isLowerCase()) it.titlecase(dateLocale) else it.toString()
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (row in 0 until 3) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (col in 0 until 4) {
                                    val monthNumber = row * 4 + col + 1
                                    val monthKey = String.format(Locale.US, "%04d-%02d", pickerYear, monthNumber)
                                    val isSelected = monthKey in selectedMonthKeys
                                    val hasSavedOverride = splitConfig.monthlyPercentages.containsKey(monthKey)

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = when {
                                            isSelected -> colors.brand
                                            hasSavedOverride -> colors.brandSoft
                                            else -> colors.elevatedSurface
                                        },
                                        border = BorderStroke(
                                            width = if (isSelected || hasSavedOverride) 1.dp else 0.7.dp,
                                            color = when {
                                                isSelected -> colors.brand
                                                hasSavedOverride -> colors.brand.copy(alpha = 0.45f)
                                                else -> colors.hairlineBorder
                                            }
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                val updated = if (isSelected) {
                                                    selectedMonthKeys - monthKey
                                                } else {
                                                    selectedMonthKeys + monthKey
                                                }
                                                selectedMonthKeys = updated
                                                if (!isSelected && hasSavedOverride && updated.size == 1) {
                                                    loadDraftFromPercentages(
                                                        splitConfig.monthlyPercentages[monthKey].orEmpty()
                                                    )
                                                }
                                            }
                                            .testTag("split_month_chip_$monthKey")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = shortMonthLabels[monthNumber - 1],
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected || hasSavedOverride) FontWeight.Bold else FontWeight.Medium,
                                                color = when {
                                                    isSelected -> Color.White
                                                    hasSavedOverride -> colors.brand
                                                    else -> colors.textPrimary
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = Localization.tr(
                            lang,
                            "Select one or more months. Past months with different rules stay unchanged.",
                            "Επιλέξτε έναν ή περισσότερους μήνες. Οι παλαιότεροι μήνες δεν επηρεάζονται."
                        ),
                        fontSize = 11.5.sp,
                        color = colors.textSecondary
                    )
                }
            }
        }

        // Card 2: Member Percentages Editor
        FinsayCard(
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.tr(lang, "Member Shares (%)", "Ποσοστά Μελών (%)"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )

                    val totalFormatted = formatPercentDisplay(totalPercent)
                    FinsayBadgePill(
                        text = "$totalFormatted%",
                        tone = if (isSumValid) FinsayBadgeTone.INCOME else FinsayBadgeTone.EXPENSE,
                        leadingIcon = if (isSumValid) Icons.Rounded.CheckCircle else null
                    )
                }

                // Quick Preset Chips (Equal / Parents Only)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                loadDraftFromPercentages(
                                    ExpenseSplitRulesHelper.buildEqualPercentages(members)
                                )
                            }
                            .testTag("split_preset_equal")
                    ) {
                        Text(
                            text = Localization.tr(lang, "Equal", "Ισόποσα"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }

                    if (hasParentsAndChildren) {
                        Surface(
                            shape = CircleShape,
                            color = colors.brandSoft,
                            border = BorderStroke(1.dp, colors.brand.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    loadDraftFromPercentages(
                                        ExpenseSplitRulesHelper.buildParentsOnlyPercentages(members)
                                    )
                                }
                                .testTag("split_preset_parents_only")
                        ) {
                            Text(
                                text = Localization.tr(lang, "Parents only", "Μόνο Γονείς"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.brand,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Member rows
                members.forEach { member ->
                    val avatarColor = Color(member.avatarColorHex)
                    val textVal = draftInputs[member.id] ?: "0"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = avatarColor,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = member.name.take(1).uppercase(Locale.getDefault()),
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = Localization.translateRole(member.role, lang),
                                fontSize = 11.5.sp,
                                color = colors.textSecondary
                            )
                        }

                        OutlinedTextField(
                            value = textVal,
                            onValueChange = { input ->
                                val filtered = sanitizePercentInput(input)
                                draftInputs = draftInputs.toMutableMap().apply {
                                    put(member.id, filtered)
                                }
                            },
                            singleLine = true,
                            suffix = {
                                Text(
                                    text = "%",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textSecondary
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.brand,
                                unfocusedBorderColor = colors.hairlineBorder
                            ),
                            modifier = Modifier
                                .width(92.dp)
                                .testTag("split_percent_input_${member.id}")
                        )
                    }
                }

                if (!isSumValid) {
                    Text(
                        text = Localization.tr(
                            lang,
                            "Total must equal 100% (0% is allowed per member).",
                            "Το άθροισμα πρέπει να είναι 100% (επιτρέπεται και 0% ανά μέλος)."
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.expense
                    )
                }

                Text(
                    text = Localization.tr(
                        lang,
                        "Applies only to common household expenses. Individual member expenses remain unchanged.",
                        "Ισχύει μόνο για τα κοινά έξοδα του εξοδολογίου. Τα ατομικά έξοδα κάθε μέλους δεν αλλάζουν."
                    ),
                    fontSize = 11.5.sp,
                    color = colors.textSecondary,
                    lineHeight = 16.sp
                )

                val canSave = isSumValid && (scopeIndex == 0 || selectedMonthKeys.isNotEmpty())
                Button(
                    onClick = {
                        val cleaned = parsedPercentages.mapValues { (_, v) ->
                            ((v * 100.0).roundToInt() / 100.0).coerceIn(0.0, 100.0)
                        }
                        val nextConfig = if (scopeIndex == 0) {
                            splitConfig.copy(defaultPercentages = cleaned)
                        } else {
                            val updatedMonthly = splitConfig.monthlyPercentages.toMutableMap()
                            selectedMonthKeys.forEach { monthKey ->
                                updatedMonthly[monthKey] = cleaned
                            }
                            splitConfig.copy(monthlyPercentages = updatedMonthly)
                        }
                        onSaveSplitConfig(nextConfig)
                    },
                    enabled = canSave,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brand,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_expense_split_button")
                ) {
                    Text(
                        text = if (scopeIndex == 0) {
                            Localization.tr(lang, "Save Default Split", "Αποθήκευση Προεπιλεγμένου Επιμερισμού")
                        } else {
                            Localization.trFormat(
                                lang,
                                "Save for %1\$d month(s)",
                                "Αποθήκευση για %1\$d μήνα/ες",
                                selectedMonthKeys.size
                            )
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                }
            }
        }

        // Card 3: Active Rules Summary (Default & Per-Month Overrides)
        ActiveRulesSummaryCard(
            members = members,
            splitConfig = splitConfig,
            canEdit = true,
            lang = lang,
            onEditMonth = { monthKey ->
                val parts = monthKey.split("-")
                val year = parts.getOrNull(0)?.toIntOrNull()
                if (year != null) pickerYear = year
                selectedMonthKeys = setOf(monthKey)
                scopeIndex = 1
                loadDraftFromPercentages(splitConfig.monthlyPercentages[monthKey].orEmpty())
            },
            onDeleteMonth = { monthKey ->
                val updatedMonthly = splitConfig.monthlyPercentages.toMutableMap().apply {
                    remove(monthKey)
                }
                onSaveSplitConfig(splitConfig.copy(monthlyPercentages = updatedMonthly))
            },
            onResetDefault = {
                onSaveSplitConfig(splitConfig.copy(defaultPercentages = emptyMap()))
            }
        )

        Spacer(modifier = Modifier.height(92.dp))
    }
}

@Composable
private fun ActiveRulesSummaryCard(
    members: List<FamilyMember>,
    splitConfig: HouseholdSplitConfig,
    canEdit: Boolean,
    lang: Localization.Language,
    onEditMonth: (String) -> Unit,
    onDeleteMonth: (String) -> Unit,
    onResetDefault: () -> Unit
) {
    val colors = MaterialTheme.finsayColors

    FinsayCard(
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = Localization.tr(lang, "Active Split Rules", "Ενεργοί Κανόνες Επιμερισμού"),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            // Default rule row
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.subtleSurface,
                border = BorderStroke(0.8.dp, colors.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Localization.tr(lang, "All months (Default)", "Όλοι οι μήνες (Προεπιλογή)"),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val equalPreview = remember(members) {
                            ExpenseSplitRulesHelper.buildEqualPercentages(members)
                        }
                        Text(
                            text = if (splitConfig.defaultPercentages.isNotEmpty()) {
                                formatRuleSummary(members, splitConfig.defaultPercentages)
                            } else {
                                "${Localization.tr(lang, "Equal split (automatic)", "Ισόποσος επιμερισμός (αυτόματο)")} • ${formatRuleSummary(members, equalPreview)}"
                            },
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    }

                    if (canEdit && splitConfig.defaultPercentages.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onResetDefault,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, colors.hairlineBorder),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("reset_default_split_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = Localization.tr(lang, "Equal", "Ισόποσα"),
                                fontSize = 11.5.sp,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Monthly override rows
            val sortedMonths = remember(splitConfig.monthlyPercentages) {
                splitConfig.monthlyPercentages.keys.sortedDescending()
            }
            sortedMonths.forEach { monthKey ->
                val map = splitConfig.monthlyPercentages[monthKey].orEmpty()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.brandSoft.copy(alpha = 0.45f),
                    border = BorderStroke(0.8.dp, colors.brand.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("saved_split_month_$monthKey")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatMonthKeyLabel(monthKey, lang),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.brand
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = formatRuleSummary(members, map),
                                fontSize = 12.sp,
                                color = colors.textPrimary
                            )
                        }

                        if (canEdit) {
                            IconButton(
                                onClick = { onEditMonth(monthKey) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("edit_split_month_$monthKey")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = Localization.edit(lang),
                                    tint = colors.brand,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteMonth(monthKey) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("delete_split_month_$monthKey")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = Localization.delete(lang),
                                    tint = colors.expense,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sanitizePercentInput(raw: String): String {
    val normalized = raw.replace(',', '.')
    val sb = StringBuilder()
    var hasDot = false
    for (ch in normalized) {
        if (ch.isDigit()) {
            sb.append(ch)
        } else if (ch == '.' && !hasDot) {
            hasDot = true
            sb.append(ch)
        }
        if (sb.length >= 6) break
    }
    val str = sb.toString()
    val num = str.toDoubleOrNull()
    if (num != null && num > 100.0) return "100"
    return str
}

private fun formatPercentInput(value: Double): String {
    val rounded = (value * 100.0).roundToInt() / 100.0
    return if (abs(rounded - rounded.roundToInt()) < 0.005) {
        rounded.roundToInt().toString()
    } else {
        String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
    }
}

private fun formatPercentDisplay(value: Double): String = formatPercentInput(value)

private fun formatRuleSummary(
    members: List<FamilyMember>,
    percentages: Map<Long, Double>
): String {
    return members.joinToString(" • ") { m ->
        val pct = percentages[m.id] ?: 0.0
        "${m.name} ${formatPercentDisplay(pct)}%"
    }
}

private fun formatMonthKeyLabel(monthKey: String, lang: Localization.Language): String {
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return monthKey
    val month = parts.getOrNull(1)?.toIntOrNull() ?: return monthKey
    if (month !in 1..12) return monthKey
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    return Localization.formatMonthYear(cal.timeInMillis, lang)
}
