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
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.TrackChanges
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
import com.example.data.entity.ExpenseCategory
import com.example.ui.components.CategoryIconHelper
import com.example.ui.components.FinsayBadgePill
import com.example.ui.components.FinsayBadgeTone
import com.example.ui.components.FinsayBottomSheet
import com.example.ui.components.FinsayCard
import com.example.ui.components.FinsayEmptyState
import com.example.ui.components.FinsaySegmentedControl
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    categories: List<ExpenseCategory>,
    incomeCategories: List<ExpenseCategory> = emptyList(),
    appLanguage: String,
    canManage: Boolean = true,
    isPro: Boolean = false,
    deletedCategories: List<ExpenseCategory> = emptyList(),
    onAddCategory: (String) -> Unit,
    onEditCategory: (ExpenseCategory) -> Unit,
    onDeleteCategory: (ExpenseCategory) -> Unit,
    onRestoreCategory: (ExpenseCategory) -> Unit = {},
    onPermanentDeleteCategory: (ExpenseCategory) -> Unit = {},
    onMoveCategoryUp: (ExpenseCategory) -> Unit,
    onMoveCategoryDown: (ExpenseCategory) -> Unit,
    onSeedStandardCategories: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val currencySymbol = LocalCurrencySymbol.current
    val colors = MaterialTheme.finsayColors

    var selectedCategoryType by remember { mutableStateOf("EXPENSE") }
    var categoryToDelete by remember { mutableStateOf<ExpenseCategory?>(null) }
    var showDeletedCategoriesDialog by remember { mutableStateOf(false) }
    var categoryToPermanentlyDelete by remember { mutableStateOf<ExpenseCategory?>(null) }

    val isIncomeTab = selectedCategoryType == "INCOME"
    val displayedCategories = if (isIncomeTab) incomeCategories else categories
    val displayedDeletedCategories = remember(deletedCategories, isIncomeTab) {
        deletedCategories.filter { it.isIncomeCategory == isIncomeTab }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        // Expense / Income Category Type Switcher
        FinsaySegmentedControl(
            options = listOf(
                Localization.expenses(lang),
                Localization.incomes(lang)
            ),
            selectedIndex = if (isIncomeTab) 1 else 0,
            onSelect = { idx ->
                selectedCategoryType = if (idx == 1) "INCOME" else "EXPENSE"
            },
            itemTestTags = listOf("categories_tab_expense", "categories_tab_income"),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        // Categories Header Card
        FinsayCard(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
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
                        text = if (isIncomeTab) {
                            Localization.tr(lang, "Income Categories", "Κατηγορίες εσόδων")
                        } else {
                            Localization.tr(lang, "Expense Categories", "Κατηγορίες εξόδων")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    if (!isPro && isIncomeTab) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = Localization.trFormat(
                                lang,
                                "%1\$d/5 in Free plan • Pro for unlimited",
                                "%1\$d/5 στη δωρεάν έκδοση • Pro για απεριόριστες",
                                displayedCategories.size
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                if (canManage) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onAddCategory(selectedCategoryType) },
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("add_category_button"),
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

        if (displayedCategories.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    FinsayEmptyState(
                        icon = Icons.Rounded.Category,
                        title = Localization.tr(lang, "No categories found", "Δεν υπάρχουν κατηγορίες")
                    )

                    if (canManage) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onAddCategory(selectedCategoryType) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.brand, contentColor = Color.White),
                                modifier = Modifier
                                    .height(46.dp)
                                    .testTag("empty_add_category_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = Localization.tr(lang, "Add Category", "Προσθήκη"),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            }

                            OutlinedButton(
                                onClick = { onSeedStandardCategories(selectedCategoryType) },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.hairlineBorder),
                                modifier = Modifier
                                    .height(46.dp)
                                    .testTag("empty_seed_categories_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.brand, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = Localization.tr(lang, "Load Defaults", "Έτοιμες Κατηγορίες"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        OutlinedButton(
                            onClick = { showDeletedCategoriesDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("empty_deleted_categories_button"),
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
                                text = Localization.trFormat(lang, "Deleted Categories (%1\$d)", "Διαγραμμένες Κατηγορίες (%1\$d)", displayedDeletedCategories.size),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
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
                    Spacer(modifier = Modifier.height(4.dp))
                }

                itemsIndexed(
                    items = displayedCategories,
                    key = { _, c -> if (c.id > 0) "cat_${c.categoryType}_${c.id}" else "cat_tmp_${c.categoryType}_${c.name}" },
                    contentType = { _, _ -> "category_card" }
                ) { index, category ->
                    val color = if (category.colorHex != 0L) Color(category.colorHex) else colors.brand

                    FinsayCard(
                        modifier = Modifier
                            .animateItem()
                            .testTag("category_card_${category.id}"),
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
                                    .clickable(enabled = canManage) { onEditCategory(category) }
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = color.copy(alpha = 0.14f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = CategoryIconHelper.getIcon(category.iconKey),
                                            contentDescription = null,
                                            tint = color,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = Localization.translateCategory(category.name, lang),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!category.isIncomeCategory && category.monthlyBudget > 0.0) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        FinsayBadgePill(
                                            text = "${String.format(Locale.US, "%.2f", category.monthlyBudget)} $currencySymbol",
                                            tone = FinsayBadgeTone.BRAND,
                                            leadingIcon = Icons.Rounded.TrackChanges
                                        )
                                    }
                                }
                            }

                            if (canManage) {
                                Spacer(modifier = Modifier.width(4.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (displayedCategories.size > 1) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(if (index > 0) colors.elevatedSurface else Color.Transparent)
                                                .clickable(enabled = index > 0) { onMoveCategoryUp(category) }
                                                .testTag("move_up_cat_${category.id}"),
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
                                                .background(if (index < displayedCategories.size - 1) colors.elevatedSurface else Color.Transparent)
                                                .clickable(enabled = index < displayedCategories.size - 1) { onMoveCategoryDown(category) }
                                                .testTag("move_down_cat_${category.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowDownward,
                                                contentDescription = "Move Down",
                                                modifier = Modifier.size(15.dp),
                                                tint = if (index < displayedCategories.size - 1) colors.textSecondary else Color.Transparent
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(colors.brandSoft)
                                            .clickable { onEditCategory(category) }
                                            .testTag("edit_cat_${category.id}"),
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
                                            .clickable { categoryToDelete = category }
                                            .testTag("delete_cat_${category.id}"),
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

                if (canManage) {
                    item(key = "deleted_categories_btn", contentType = "footer_button") {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { showDeletedCategoriesDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("deleted_categories_button"),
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
                                text = Localization.trFormat(lang, "Deleted Categories (%1\$d)", "Διαγραμμένες Κατηγορίες (%1\$d)", displayedDeletedCategories.size),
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

    // 1. Soft-Delete Confirmation Dialog
    if (categoryToDelete != null) {
        val cat = categoryToDelete!!
        val catDisplayName = Localization.translateCategory(cat.name, lang)
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.cardSurface,
            title = {
                Text(
                    text = Localization.tr(lang, "Delete Category?", "Διαγραφή Κατηγορίας;"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = Localization.trFormat(
                        lang,
                        "\"%1\$s\" will move to Deleted Categories. Existing expenses and stats remain intact.",
                        "«%1\$s» θα μεταφερθεί στις Διαγραμμένες. Τα έξοδα και στατιστικά διατηρούνται.",
                        catDisplayName
                    ),
                    fontSize = 13.5.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCategory(cat)
                        categoryToDelete = null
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
                TextButton(onClick = { categoryToDelete = null }) {
                    Text(Localization.cancel(lang))
                }
            }
        )
    }

    // 2. Recycle Bin Bottom Sheet ("Διαγραμμένες Κατηγορίες")
    if (showDeletedCategoriesDialog) {
        FinsayBottomSheet(
            onDismissRequest = { showDeletedCategoriesDialog = false },
            title = Localization.tr(lang, "Deleted Categories", "Διαγραμμένες Κατηγορίες"),
            closeContentDescription = Localization.close(lang)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .testTag("deleted_categories_dialog"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (displayedDeletedCategories.isEmpty()) {
                    FinsayEmptyState(
                        icon = Icons.Rounded.DeleteOutline,
                        title = Localization.tr(lang, "No deleted categories.", "Δεν υπάρχουν διεγραμμένες κατηγορίες.")
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((displayedDeletedCategories.size * 68).coerceAtMost(320).dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(displayedDeletedCategories, key = { _, c -> "del_cat_${c.categoryType}_${c.id}_${c.name}" }) { _, cat ->
                            val catColor = Color(cat.colorHex)
                            val iconVector = CategoryIconHelper.getIcon(cat.iconKey)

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
                                            color = catColor.copy(alpha = 0.16f),
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = iconVector,
                                                    contentDescription = null,
                                                    tint = catColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = Localization.translateCategory(cat.name, lang),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            if (!cat.isIncomeCategory && cat.monthlyBudget > 0.0) {
                                                Text(
                                                    text = "${String.format(Locale.US, "%.2f", cat.monthlyBudget)} $currencySymbol",
                                                    fontSize = 11.sp,
                                                    color = colors.textSecondary,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                                    )
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Button(
                                            onClick = { onRestoreCategory(cat) },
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
                                                .clickable { categoryToPermanentlyDelete = cat }
                                                .testTag("perm_del_cat_${cat.id}"),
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
                                "Deleting a category preserves all historical statistics and recorded expenses.",
                                "Η διαγραφή κατηγορίας δεν αλλοιώνει τα παλαιότερα στατιστικά και καταχωρημένα έξοδα."
                            ),
                            fontSize = 11.5.sp,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }

    // 3. Permanent Category Deletion Confirmation
    if (categoryToPermanentlyDelete != null) {
        val target = categoryToPermanentlyDelete!!
        val targetDisplayName = Localization.translateCategory(target.name, lang)
        AlertDialog(
            onDismissRequest = { categoryToPermanentlyDelete = null },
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
                        "Are you sure you want to permanently remove category \"%1\$s\"? Historical expenses and stats will remain intact.",
                        "Είστε βέβαιοι ότι θέλετε να καταργήσετε οριστικά την κατηγορία «%1\$s»; Τα ιστορικά έξοδα και τα στατιστικά δεν θα αλλοιωθούν.",
                        targetDisplayName
                    ),
                    fontSize = 13.5.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPermanentDeleteCategory(target)
                        categoryToPermanentlyDelete = null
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
                TextButton(onClick = { categoryToPermanentlyDelete = null }) {
                    Text(Localization.cancel(lang))
                }
            }
        )
    }
}
