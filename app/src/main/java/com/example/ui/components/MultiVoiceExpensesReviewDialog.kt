package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import com.example.util.CurrencyFormatter
import com.example.util.LocalCurrencySymbol
import com.example.util.Localization
import com.example.util.ParsedVoiceExpense
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Review sheet displayed when a single voice prompt contains 2 or more expenses.
 * Allows inspecting every recognized expense, editing any item via [ManualExpenseDialog],
 * removing individual items, or saving all at once.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MultiVoiceExpensesReviewDialog(
    pendingExpenses: List<ParsedVoiceExpense>,
    categories: List<ExpenseCategory>,
    appLanguage: String = "EL",
    onEditItem: (Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onSaveAll: () -> Unit,
    onCancel: () -> Unit
) {
    if (pendingExpenses.isEmpty()) return

    val lang = Localization.Language.fromCode(appLanguage)
    val currencySymbol = LocalCurrencySymbol.current
    val colors = MaterialTheme.finsayColors
    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val totalAmount = remember(pendingExpenses) { pendingExpenses.sumOf { it.amount } }
    val categoryColorMap = remember(categories) { categories.associate { it.id to Color(it.colorHex) } }

    FinsayBottomSheet(
        onDismissRequest = onCancel,
        title = Localization.trFormat(
            lang,
            "%1\$d expenses recognized",
            "Αναγνωρίστηκαν %1\$d έξοδα",
            pendingExpenses.size
        ),
        closeContentDescription = Localization.close(lang)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 20.dp)
                .testTag("multi_voice_review_dialog")
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Subtle summary pill
            Surface(
                color = colors.subtleSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FinsayBadgePill(
                        text = Localization.tr(lang, "Voice", "Φωνή"),
                        tone = FinsayBadgeTone.BRAND,
                        leadingIcon = Icons.Rounded.AutoAwesome
                    )
                    Text(
                        text = Localization.tr(
                            lang,
                            "Review, edit or remove items before saving.",
                            "Ελέγξτε, επεξεργαστείτε ή αφαιρέστε έξοδα πριν την αποθήκευση."
                        ),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                itemsIndexed(
                    items = pendingExpenses,
                    key = { index, item -> "${index}_${item.title}_${item.amount}_${item.timestamp}" }
                ) { index, item ->
                    val catColor = categoryColorMap[item.categoryId] ?: colors.brand
                    val formattedDate = dateFormatter.format(Date(item.timestamp))
                    val displayTitle = item.title.ifBlank { item.categoryName }

                    Surface(
                        color = colors.cardSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("multi_voice_item_$index")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(catColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayTitle,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.categoryName,
                                        fontSize = 12.sp,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = CurrencyFormatter.format(item.amount, currencySymbol),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarToday,
                                            contentDescription = null,
                                            tint = colors.textTertiary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = formattedDate,
                                            fontSize = 12.sp,
                                            color = colors.textSecondary
                                        )
                                    }
                                    val peopleSummary = buildString {
                                        if (item.payerMemberName.isNotBlank()) {
                                            append(item.payerMemberName)
                                            if (item.memberNamesDisplay.isNotBlank()) {
                                                append(" → ")
                                                append(item.memberNamesDisplay)
                                            }
                                        } else if (item.memberNamesDisplay.isNotBlank()) {
                                            append(item.memberNamesDisplay)
                                        }
                                    }
                                    if (peopleSummary.isNotBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = null,
                                                tint = colors.textTertiary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = peopleSummary,
                                                fontSize = 12.sp,
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    IconButton(
                                        onClick = { onEditItem(index) },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("multi_voice_edit_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = Localization.edit(lang),
                                            tint = colors.brand,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveItem(index) },
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("multi_voice_remove_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = Localization.delete(lang),
                                            tint = colors.expense,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Footer total & action buttons
            Surface(
                color = colors.subtleSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.tr(lang, "Total", "Σύνολο"),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    Text(
                        text = CurrencyFormatter.format(totalAmount, currencySymbol),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.brand,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(0.4f)
                        .height(50.dp)
                        .testTag("multi_voice_cancel_button")
                ) {
                    Text(Localization.cancel(lang), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onSaveAll,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brand,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(0.6f)
                        .height(50.dp)
                        .testTag("multi_voice_save_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Localization.trFormat(
                            lang,
                            "Save all (%1\$d)",
                            "Αποθήκευση όλων (%1\$d)",
                            pendingExpenses.size
                        ),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
