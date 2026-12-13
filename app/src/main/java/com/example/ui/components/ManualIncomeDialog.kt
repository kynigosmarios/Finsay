package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.CategoryReturnHelper
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DEFAULT_INCOME_CATEGORIES_EL = listOf(
    "Μισθός",
    "Ενοίκιο",
    "Επιχείρηση / Freelance",
    "Επιδότηση",
    "Bonus / Δώρο",
    "Επενδύσεις",
    "Άλλο"
)

private val DEFAULT_INCOME_CATEGORIES_EN = listOf(
    "Salary",
    "Rent",
    "Business / Freelance",
    "Subsidy / Allowance",
    "Bonus / Gift",
    "Investments",
    "Other"
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ManualIncomeDialog(
    incomeToEdit: Income?,
    members: List<FamilyMember>,
    incomeCategories: List<ExpenseCategory> = emptyList(),
    expenseCategories: List<ExpenseCategory> = emptyList(),
    appLanguage: String = "EL",
    onDismiss: () -> Unit,
    onSave: (
        id: Long,
        title: String,
        amount: Double,
        memberId: Long,
        memberName: String,
        category: String,
        timestamp: Long,
        note: String,
        linkedExpenseCategoryId: String,
        linkedExpenseCategoryName: String
    ) -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val currencySymbol = LocalCurrencySymbol.current
    val colors = MaterialTheme.finsayColors

    val effectiveIncomeCategories = remember(incomeCategories, lang) {
        if (incomeCategories.isNotEmpty()) {
            incomeCategories
        } else {
            DEFAULT_INCOME_CATEGORIES_EL.mapIndexed { idx, canonicalName ->
                val localizedName = Localization.translateCategory(canonicalName, lang)
                ExpenseCategory(
                    id = -(idx + 1).toLong(),
                    name = localizedName,
                    iconKey = when (idx) {
                        0 -> "work"
                        1 -> "house"
                        2 -> "tech"
                        3 -> "loan"
                        4 -> "gift"
                        5 -> "savings"
                        else -> "other"
                    },
                    monthlyBudget = 0.0,
                    colorHex = 0xFF059669L,
                    sortOrder = idx,
                    categoryType = "INCOME"
                )
            }
        }
    }

    var title by remember(incomeToEdit) { mutableStateOf(incomeToEdit?.title ?: "") }
    var amountText by remember(incomeToEdit) {
        mutableStateOf(incomeToEdit?.let { String.format(Locale.US, "%.2f", it.amount) } ?: "")
    }
    var selectedCategory by remember(incomeToEdit, effectiveIncomeCategories) {
        mutableStateOf(
            incomeToEdit?.category?.takeIf { it.isNotBlank() }
                ?: effectiveIncomeCategories.firstOrNull()?.name
                ?: "Μισθός"
        )
    }
    var selectedMemberId by remember(incomeToEdit, members) {
        val initialId = if (incomeToEdit != null) {
            if (incomeToEdit.memberId == 0L || incomeToEdit.memberName.isBlank()) 0L
            else if (members.any { it.id == incomeToEdit.memberId }) incomeToEdit.memberId
            else 0L
        } else {
            members.firstOrNull()?.id ?: 0L
        }
        mutableStateOf(initialId)
    }
    var selectedTimestamp by remember(incomeToEdit) {
        mutableLongStateOf(incomeToEdit?.timestamp ?: System.currentTimeMillis())
    }
    var note by remember(incomeToEdit) { mutableStateOf(incomeToEdit?.note ?: "") }

    val selectableExpenseCategories = remember(expenseCategories) {
        CategoryReturnHelper.filterSelectableExpenseCategories(expenseCategories)
    }
    var linkedExpenseCategoryId by remember(incomeToEdit, selectableExpenseCategories) {
        val resolved = incomeToEdit?.let {
            CategoryReturnHelper.resolveLinkedCategory(
                it.linkedExpenseCategoryId,
                it.linkedExpenseCategoryName,
                selectableExpenseCategories
            )
        }
        mutableStateOf(
            resolved?.id?.toString()
                ?: incomeToEdit?.linkedExpenseCategoryId?.trim().orEmpty()
        )
    }
    var linkedExpenseCategoryName by remember(incomeToEdit, selectableExpenseCategories) {
        val resolved = incomeToEdit?.let {
            CategoryReturnHelper.resolveLinkedCategory(
                it.linkedExpenseCategoryId,
                it.linkedExpenseCategoryName,
                selectableExpenseCategories
            )
        }
        mutableStateOf(
            resolved?.name
                ?: incomeToEdit?.linkedExpenseCategoryName?.trim().orEmpty()
        )
    }
    var linkedCategoryDropdownExpanded by remember { mutableStateOf(false) }

    var showDatePicker by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = selectedTimestamp
    )

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { utcMillis ->
                        val cal = java.util.Calendar.getInstance()
                        val curHour = cal.get(java.util.Calendar.HOUR_OF_DAY)
                        val curMinute = cal.get(java.util.Calendar.MINUTE)
                        val curSecond = cal.get(java.util.Calendar.SECOND)

                        val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                            timeInMillis = utcMillis
                        }

                        val targetCal = java.util.Calendar.getInstance().apply {
                            set(java.util.Calendar.YEAR, utcCal.get(java.util.Calendar.YEAR))
                            set(java.util.Calendar.MONTH, utcCal.get(java.util.Calendar.MONTH))
                            set(java.util.Calendar.DAY_OF_MONTH, utcCal.get(java.util.Calendar.DAY_OF_MONTH))
                            set(java.util.Calendar.HOUR_OF_DAY, curHour)
                            set(java.util.Calendar.MINUTE, curMinute)
                            set(java.util.Calendar.SECOND, curSecond)
                        }
                        selectedTimestamp = targetCal.timeInMillis
                    }
                    showDatePicker = false
                }) {
                    Text(Localization.select(lang), color = colors.income, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(Localization.cancel(lang))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    FinsayBottomSheet(
        onDismissRequest = onDismiss,
        title = if (incomeToEdit == null) Localization.recordIncomeTitle(lang) else Localization.editIncomeTitle(lang),
        closeContentDescription = Localization.close(lang),
        preventAccidentalSwipeDismiss = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 20.dp)
                .testTag("manual_income_dialog")
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .gentleVerticalScroll(
                        state = rememberScrollState(),
                        blockParentPullToDismiss = true
                    )
            ) {
                // Title Input
                OutlinedTextField(
                    value = title,
                    onValueChange = { rawInput ->
                        title = if (title.isEmpty() && rawInput.isNotEmpty() && rawInput[0].isLowerCase()) {
                            rawInput.replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) }
                        } else {
                            rawInput
                        }
                        errorMessage = null
                    },
                    label = { Text(Localization.incomeDescLabel(lang)) },
                    placeholder = { Text(Localization.incomeDescPlaceholder(lang)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.income,
                        unfocusedBorderColor = colors.hairlineBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("income_title_input")
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Amount Input
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.replace(',', '.')
                        errorMessage = null
                    },
                    label = { Text(Localization.incomeAmountLabel(lang)) },
                    placeholder = { Text("0.00") },
                    leadingIcon = {
                        Text(
                            text = currencySymbol,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.income
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("income_amount_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.income,
                        unfocusedBorderColor = colors.hairlineBorder
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Member Selection (Who brought the income)
                Text(
                    text = Localization.memberWhoContributed(lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary
                )

                Spacer(modifier = Modifier.height(2.dp))

                if (members.isEmpty()) {
                    Text(
                        text = Localization.noMembersIncomeHint(lang),
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        members.forEach { member ->
                            val isSelected = member.id == selectedMemberId
                            val interactionSource = remember(member.id) { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null,
                                        role = Role.RadioButton
                                    ) {
                                        selectedMemberId = if (isSelected) 0L else member.id
                                    }
                                    .testTag("income_member_chip_${member.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 35.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) colors.incomeSoft else Color.Transparent)
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) colors.income.copy(alpha = 0.65f) else colors.hairlineBorder,
                                            shape = CircleShape
                                        )
                                        .indication(interactionSource, ripple())
                                        .padding(horizontal = 13.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(Color(member.avatarColorHex))
                                    )
                                    Text(
                                        text = member.name,
                                        fontSize = 12.6.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) colors.income else colors.textPrimary,
                                        softWrap = true
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Income Category Selection
                Text(
                    text = Localization.incomeCategoryLabel(lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary
                )

                Spacer(modifier = Modifier.height(2.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    effectiveIncomeCategories.forEach { cat ->
                        val isSelected = cat.name.equals(selectedCategory, ignoreCase = true)
                        val chipColor = Color(cat.colorHex)
                        val interactionSource = remember(cat.id, cat.name) { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.RadioButton
                                ) {
                                    selectedCategory = if (isSelected) "" else cat.name
                                }
                                .testTag("income_category_chip_${cat.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 35.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) chipColor.copy(alpha = 0.14f) else Color.Transparent)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) chipColor.copy(alpha = 0.65f) else colors.hairlineBorder,
                                        shape = CircleShape
                                    )
                                    .indication(interactionSource, ripple())
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = CategoryIconHelper.getIcon(cat.iconKey),
                                    contentDescription = null,
                                    tint = if (isSelected) chipColor else colors.textSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = Localization.translateCategory(cat.name, lang),
                                    fontSize = 12.6.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) chipColor else colors.textPrimary,
                                    softWrap = true
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Optional Link to Expense Category ("Ανταπόδοση") — last under Income Category, right above Date
                val selectedLinkedCategory = remember(
                    linkedExpenseCategoryId,
                    linkedExpenseCategoryName,
                    selectableExpenseCategories
                ) {
                    CategoryReturnHelper.resolveLinkedCategory(
                        linkedExpenseCategoryId = linkedExpenseCategoryId,
                        linkedExpenseCategoryName = linkedExpenseCategoryName,
                        expenseCategories = selectableExpenseCategories
                    )
                }
                val noneLabel = Localization.tr(lang, "None", "Καμία")
                val linkFieldDisplay = when {
                    selectedLinkedCategory != null -> Localization.translateCategory(selectedLinkedCategory.name, lang)
                    linkedExpenseCategoryName.isNotBlank() -> Localization.translateCategory(linkedExpenseCategoryName, lang)
                    else -> noneLabel
                }

                ExposedDropdownMenuBox(
                    expanded = linkedCategoryDropdownExpanded,
                    onExpandedChange = { linkedCategoryDropdownExpanded = !linkedCategoryDropdownExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = linkFieldDisplay,
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = {
                            Text(
                                Localization.tr(
                                    lang,
                                    "Link to expense category",
                                    "Σύνδεση με κατηγορία εξόδου"
                                )
                            )
                        },
                        leadingIcon = {
                            if (selectedLinkedCategory != null) {
                                Icon(
                                    imageVector = CategoryIconHelper.getIcon(selectedLinkedCategory.iconKey),
                                    contentDescription = null,
                                    tint = Color(selectedLinkedCategory.colorHex),
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = linkedCategoryDropdownExpanded)
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.brand,
                            unfocusedBorderColor = colors.hairlineBorder
                        ),
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                            .fillMaxWidth()
                            .testTag("income_linked_expense_category_dropdown")
                    )

                    ExposedDropdownMenu(
                        expanded = linkedCategoryDropdownExpanded,
                        onDismissRequest = { linkedCategoryDropdownExpanded = false }
                    ) {
                        val isNoneSelected = linkedExpenseCategoryId.isBlank() && linkedExpenseCategoryName.isBlank()
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = noneLabel,
                                    fontWeight = if (isNoneSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isNoneSelected) colors.brand else colors.textPrimary
                                )
                            },
                            trailingIcon = if (isNoneSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = colors.brand,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                linkedExpenseCategoryId = ""
                                linkedExpenseCategoryName = ""
                                linkedCategoryDropdownExpanded = false
                            },
                            modifier = Modifier.testTag("income_linked_category_option_none")
                        )

                        selectableExpenseCategories.forEach { expCat ->
                            val isCatSelected = selectedLinkedCategory?.id == expCat.id
                            val catColor = Color(expCat.colorHex)
                            DropdownMenuItem(
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(catColor.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = CategoryIconHelper.getIcon(expCat.iconKey),
                                            contentDescription = null,
                                            tint = catColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                text = {
                                    Text(
                                        text = Localization.translateCategory(expCat.name, lang),
                                        fontWeight = if (isCatSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCatSelected) colors.brand else colors.textPrimary
                                    )
                                },
                                trailingIcon = if (isCatSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = colors.brand,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    linkedExpenseCategoryId = expCat.id.toString()
                                    linkedExpenseCategoryName = expCat.name
                                    linkedCategoryDropdownExpanded = false
                                },
                                modifier = Modifier.testTag("income_linked_category_option_${expCat.id}")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Date Picker trigger
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.elevatedSurface,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showDatePicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = colors.income, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            val dateStr = SimpleDateFormat("dd MMMM yyyy", Localization.getDateLocale(lang)).format(Date(selectedTimestamp))
                            Text(text = dateStr, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = Localization.changeAction(lang),
                            tint = colors.textTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Note
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(Localization.noteLabel(lang)) },
                    placeholder = { Text(Localization.notePlaceholder(lang)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.income,
                        unfocusedBorderColor = colors.hairlineBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage!!,
                        color = colors.expense,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            FinsayInsetDivider(modifier = Modifier.padding(bottom = 12.dp))

            // Save Button
            Button(
                onClick = {
                    val parsedAmount = amountText.toDoubleOrNull()
                    if (title.isBlank()) {
                        errorMessage = Localization.fillDescriptionError(lang)
                        return@Button
                    }
                    if (parsedAmount == null || parsedAmount <= 0.0) {
                        errorMessage = Localization.fillAmountError(lang)
                        return@Button
                    }

                    val member = members.find { it.id == selectedMemberId }
                    val memberName = member?.name ?: ""
                    val todayCal = java.util.Calendar.getInstance()
                    val selectedCal = java.util.Calendar.getInstance().apply { timeInMillis = selectedTimestamp }
                    val isSelectedDateToday = todayCal.get(java.util.Calendar.YEAR) == selectedCal.get(java.util.Calendar.YEAR) &&
                        todayCal.get(java.util.Calendar.DAY_OF_YEAR) == selectedCal.get(java.util.Calendar.DAY_OF_YEAR)
                    val finalTimestamp = if (isSelectedDateToday && (incomeToEdit == null || incomeToEdit.id == 0L)) {
                        System.currentTimeMillis()
                    } else {
                        selectedTimestamp
                    }

                    onSave(
                        incomeToEdit?.id ?: 0L,
                        title.trim(),
                        parsedAmount,
                        selectedMemberId,
                        memberName,
                        selectedCategory,
                        finalTimestamp,
                        note.trim(),
                        linkedExpenseCategoryId,
                        linkedExpenseCategoryName
                    )
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.income, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .height(50.dp)
                    .testTag("save_income_button")
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (incomeToEdit == null) Localization.recordNewIncome(lang) else Localization.save(lang),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = Color.White
                )
            }
        }
    }
}
