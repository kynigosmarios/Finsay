package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.Expense
import com.example.data.entity.Income
import com.example.data.entity.isSettlement
import com.example.ui.components.CategoryIconHelper
import com.example.ui.theme.FinsayNumberStyles
import com.example.util.Localization
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

private class FloatRef(var value: Float = 0f)

@Composable
internal fun ExpensesEmptyStateCard(
    isIncomeMode: Boolean,
    lang: Localization.Language,
    onAddManualIncome: () -> Unit,
    onAddManualExpense: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 44.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isIncomeMode) Icons.AutoMirrored.Filled.TrendingUp else Icons.Default.Receipt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (isIncomeMode) {
                    Localization.tr(lang, "No incomes found", "Δεν βρέθηκαν έσοδα")
                } else {
                    Localization.noExpensesFound(lang)
                },
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        if (isIncomeMode) onAddManualIncome() else onAddManualExpense()
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = if (isIncomeMode) {
                            Localization.tr(lang, "Add Income", "Καταχώρηση Εσόδου")
                        } else {
                            Localization.tr(lang, "Add Expense", "Καταχώρηση Εξόδου")
                        },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

internal enum class ExpenseSwipeAction { NONE, DELETE, DUPLICATE }

internal object ExpenseSwipePolicy {
    // Must drag at least 48% across the card width; vertical scroll protection and velocity guard stay active.
    const val TRIGGER_WIDTH_FRACTION = 0.48f
    const val HORIZONTAL_LOCK_RATIO = 2.5f
    const val VERTICAL_CANCEL_DP = 12f
    const val HORIZONTAL_START_SLOP_DP = 28f

    fun evaluateAction(
        offsetPx: Float,
        cardWidthPx: Float,
        canDuplicate: Boolean,
        wasCancelled: Boolean
    ): ExpenseSwipeAction {
        if (wasCancelled || cardWidthPx <= 0f) return ExpenseSwipeAction.NONE
        val requiredPx = cardWidthPx * TRIGGER_WIDTH_FRACTION
        return when {
            offsetPx <= -requiredPx -> ExpenseSwipeAction.DELETE
            canDuplicate && offsetPx >= requiredPx -> ExpenseSwipeAction.DUPLICATE
            else -> ExpenseSwipeAction.NONE
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ExpenseCardItem(
    item: ActivityItem.ExpenseItem,
    onOpenDetails: (ActivityItem.ExpenseItem) -> Unit,
    onEditExpense: ((Expense) -> Unit)? = null,
    onDeleteClickExpense: ((Expense) -> Unit)? = null,
    onSwipeDeleteExpense: ((Expense) -> Unit)? = null,
    onDuplicateExpense: ((Expense) -> Unit)? = null,
    lang: Localization.Language = Localization.Language.GREEK,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: ((Expense) -> Unit)? = null,
    onLongPressSelect: ((Expense) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val expense = item.expense
    val currentExpense by rememberUpdatedState(expense)
    val currentOnSwipeDelete by rememberUpdatedState(onSwipeDeleteExpense)
    val currentOnDuplicate by rememberUpdatedState(onDuplicateExpense)
    val canDuplicate by rememberUpdatedState(onDuplicateExpense != null)
    val currentSelectionMode by rememberUpdatedState(isSelectionMode)

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val horizontalStartSlopPx = with(density) { ExpenseSwipePolicy.HORIZONTAL_START_SLOP_DP.dp.toPx() }
    val verticalCancelSlopPx = with(density) { ExpenseSwipePolicy.VERTICAL_CANCEL_DP.dp.toPx() }

    val cardWidthPxRef = remember { FloatRef(0f) }
    var rawOffsetPx by remember(expense.id) { mutableFloatStateOf(0f) }
    var isHorizontalDragging by remember(expense.id) { mutableStateOf(false) }

    val animatedOffsetPx by animateFloatAsState(
        targetValue = rawOffsetPx,
        animationSpec = if (isHorizontalDragging) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expense_swipe_offset"
    )

    val currentCardWidthPx = cardWidthPxRef.value
    val triggerThresholdPx = (currentCardWidthPx * ExpenseSwipePolicy.TRIGGER_WIDTH_FRACTION).coerceAtLeast(1f)
    val swipeProgress = (abs(animatedOffsetPx) / triggerThresholdPx).coerceIn(0f, 1f)
    val isRepeat = animatedOffsetPx > 1f
    val isDelete = animatedOffsetPx < -1f
    val thresholdReached = currentCardWidthPx > 0f && abs(animatedOffsetPx) >= triggerThresholdPx

    val payerForBeneficiaryText = remember(item.payerText, item.beneficiaryText, lang) {
        when {
            item.payerText.isNotBlank() && item.beneficiaryText.isNotBlank() ->
                Localization.trFormat(lang, "%1\$s for %2\$s", "%1\$s για %2\$s", item.payerText, item.beneficiaryText)
            item.payerText.isNotBlank() -> item.payerText
            item.beneficiaryText.isNotBlank() -> item.beneficiaryText
            else -> ""
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { size -> cardWidthPxRef.value = size.width.toFloat() }
            .pointerInput(expense.id, horizontalStartSlopPx, verticalCancelSlopPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (currentSelectionMode) return@awaitEachGesture
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockedHorizontal = false
                    var hapticFired = false
                    var cancelled = false
                    var finalOffset = 0f

                    try {
                        while (true) {
                            val pass = if (lockedHorizontal) PointerEventPass.Initial else PointerEventPass.Main
                            val event = awaitPointerEvent(pass = pass)
                            if (event.changes.count { it.pressed } > 1) {
                                cancelled = true
                                break
                            }

                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break

                            if (!change.pressed) {
                                if (change.isConsumed) {
                                    cancelled = true
                                } else if (lockedHorizontal) {
                                    change.consume()
                                }
                                break
                            }

                            val dx = change.position.x - change.previousPosition.x
                            val dy = change.position.y - change.previousPosition.y

                            if (!lockedHorizontal) {
                                if (change.isConsumed) {
                                    cancelled = true
                                    break
                                }
                                totalDx += dx
                                totalDy += dy

                                if (abs(totalDy) > verticalCancelSlopPx) {
                                    cancelled = true
                                    break
                                }

                                if (abs(totalDx) >= horizontalStartSlopPx) {
                                    val isStrictlyHorizontal =
                                        abs(totalDx) >= abs(totalDy) * ExpenseSwipePolicy.HORIZONTAL_LOCK_RATIO
                                    val directionAllowed = totalDx < 0f || canDuplicate
                                    if (isStrictlyHorizontal && directionAllowed) {
                                        lockedHorizontal = true
                                        isHorizontalDragging = true
                                        change.consume()
                                        val widthPx = cardWidthPxRef.value
                                        val minOffset = -widthPx
                                        val maxOffset = if (canDuplicate) widthPx else 0f
                                        rawOffsetPx = dx.coerceIn(minOffset, maxOffset)
                                    } else {
                                        cancelled = true
                                        break
                                    }
                                }
                            } else {
                                if (dx != 0f || dy != 0f) {
                                    change.consume()
                                }
                                val widthPx = cardWidthPxRef.value
                                val minOffset = -widthPx
                                val maxOffset = if (canDuplicate) widthPx else 0f
                                val nextOffset = (rawOffsetPx + dx).coerceIn(minOffset, maxOffset)
                                rawOffsetPx = nextOffset

                                val reachedNow = widthPx > 0f &&
                                    abs(nextOffset) >= widthPx * ExpenseSwipePolicy.TRIGGER_WIDTH_FRACTION
                                if (reachedNow && !hapticFired) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    hapticFired = true
                                } else if (!reachedNow) {
                                    hapticFired = false
                                }
                            }
                        }
                        finalOffset = rawOffsetPx
                    } finally {
                        isHorizontalDragging = false
                        rawOffsetPx = 0f
                    }

                    if (lockedHorizontal && !cancelled) {
                        when (ExpenseSwipePolicy.evaluateAction(finalOffset, cardWidthPxRef.value, canDuplicate, wasCancelled = false)) {
                            ExpenseSwipeAction.DELETE -> currentOnSwipeDelete?.invoke(currentExpense)
                            ExpenseSwipeAction.DUPLICATE -> currentOnDuplicate?.invoke(currentExpense)
                            ExpenseSwipeAction.NONE -> Unit
                        }
                    }
                }
            }
    ) {
        // Reveal background strictly while actively swiped horizontally
        if (isRepeat || isDelete) {
            val baseAlpha = if (thresholdReached) 0.22f else (0.08f + 0.12f * swipeProgress)
            val accentColor = if (isRepeat) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(accentColor.copy(alpha = baseAlpha))
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isRepeat) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isRepeat) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = Localization.tr(lang, "Repeat today", "Επανάληψη σήμερα"),
                            tint = accentColor.copy(alpha = if (thresholdReached) 1f else 0.75f),
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = Localization.tr(lang, "Repeat today", "Επανάληψη σήμερα"),
                            color = accentColor.copy(alpha = if (thresholdReached) 1f else 0.75f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            text = Localization.delete(lang),
                            color = accentColor.copy(alpha = if (thresholdReached) 1f else 0.75f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = Localization.delete(lang),
                            tint = accentColor.copy(alpha = if (thresholdReached) 1f else 0.75f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // Clean Apple Wallet / Monzo list row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(animatedOffsetPx.roundToInt(), 0) }
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surface
                )
                .combinedClickable(
                    onClick = {
                        if (isSelectionMode) {
                            onToggleSelect?.invoke(expense)
                        } else {
                            onOpenDetails(item)
                        }
                    },
                    onLongClick = {
                        if (onLongPressSelect != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressSelect(expense)
                        }
                    }
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("expense_card_${expense.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(22.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(item.categoryColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = CategoryIconHelper.getIcon(item.categoryIconKey),
                    contentDescription = null,
                    tint = item.categoryColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.titleText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (expense.isSettlement) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.testTag("settlement_badge_${expense.id}")
                        ) {
                            Text(
                                text = Localization.tr(lang, "Settlement", "Εξόφληση"),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.categoryDisplay,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (payerForBeneficiaryText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = payerForBeneficiaryText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.formattedAmount,
                    style = FinsayNumberStyles.rowAmount.copy(fontSize = 17.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (!isSelectionMode && (onEditExpense != null || onDeleteClickExpense != null)) {
                    Spacer(modifier = Modifier.width(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (onEditExpense != null) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                                    .clickable { onEditExpense(expense) }
                                    .testTag("expense_edit_btn_${expense.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = Localization.edit(lang),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        if (onDeleteClickExpense != null) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f))
                                    .clickable { onDeleteClickExpense(expense) }
                                    .testTag("expense_delete_btn_${expense.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = Localization.delete(lang),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun IncomeCardItem(
    item: ActivityItem.IncomeItem,
    onOpenDetails: (ActivityItem.IncomeItem) -> Unit,
    onEditIncome: ((Income) -> Unit)? = null,
    onDeleteClickIncome: ((Income) -> Unit)? = null,
    onSwipeDeleteIncome: ((Income) -> Unit)? = null,
    lang: Localization.Language = Localization.Language.GREEK,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: ((Income) -> Unit)? = null,
    onLongPressSelect: ((Income) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val income = item.income
    val currentIncome by rememberUpdatedState(income)
    val currentOnSwipeDelete by rememberUpdatedState(onSwipeDeleteIncome)
    val currentSelectionMode by rememberUpdatedState(isSelectionMode)

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val horizontalStartSlopPx = with(density) { ExpenseSwipePolicy.HORIZONTAL_START_SLOP_DP.dp.toPx() }
    val verticalCancelSlopPx = with(density) { ExpenseSwipePolicy.VERTICAL_CANCEL_DP.dp.toPx() }

    val cardWidthPxRef = remember { FloatRef(0f) }
    var rawOffsetPx by remember(income.id) { mutableFloatStateOf(0f) }
    var isHorizontalDragging by remember(income.id) { mutableStateOf(false) }

    val animatedOffsetPx by animateFloatAsState(
        targetValue = rawOffsetPx,
        animationSpec = if (isHorizontalDragging) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "income_swipe_offset"
    )

    val currentCardWidthPx = cardWidthPxRef.value
    val triggerThresholdPx = (currentCardWidthPx * ExpenseSwipePolicy.TRIGGER_WIDTH_FRACTION).coerceAtLeast(1f)
    val swipeProgress = (abs(animatedOffsetPx) / triggerThresholdPx).coerceIn(0f, 1f)
    val isDelete = animatedOffsetPx < -1f
    val thresholdReached = currentCardWidthPx > 0f && abs(animatedOffsetPx) >= triggerThresholdPx

    val subtitleText = remember(item.categoryDisplay, item.memberName, item.formattedDate) {
        buildString {
            append(item.categoryDisplay)
            if (item.memberName.isNotBlank()) {
                append(" · ")
                append(item.memberName)
            } else if (item.formattedDate.isNotBlank()) {
                append(" · ")
                append(item.formattedDate)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { size -> cardWidthPxRef.value = size.width.toFloat() }
            .pointerInput(income.id, horizontalStartSlopPx, verticalCancelSlopPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (currentSelectionMode || currentOnSwipeDelete == null) return@awaitEachGesture
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockedHorizontal = false
                    var hapticFired = false
                    var cancelled = false
                    var finalOffset = 0f

                    try {
                        while (true) {
                            val pass = if (lockedHorizontal) PointerEventPass.Initial else PointerEventPass.Main
                            val event = awaitPointerEvent(pass = pass)
                            if (event.changes.count { it.pressed } > 1) {
                                cancelled = true
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                if (change.isConsumed) cancelled = true
                                else if (lockedHorizontal) change.consume()
                                break
                            }
                            val dx = change.position.x - change.previousPosition.x
                            val dy = change.position.y - change.previousPosition.y
                            if (!lockedHorizontal) {
                                if (change.isConsumed) {
                                    cancelled = true
                                    break
                                }
                                totalDx += dx
                                totalDy += dy
                                if (abs(totalDy) > verticalCancelSlopPx) {
                                    cancelled = true
                                    break
                                }
                                if (abs(totalDx) >= horizontalStartSlopPx) {
                                    val isStrictlyHorizontal =
                                        abs(totalDx) >= abs(totalDy) * ExpenseSwipePolicy.HORIZONTAL_LOCK_RATIO
                                    if (isStrictlyHorizontal && totalDx < 0f) {
                                        lockedHorizontal = true
                                        isHorizontalDragging = true
                                        change.consume()
                                        rawOffsetPx = dx.coerceIn(-cardWidthPxRef.value, 0f)
                                    } else {
                                        cancelled = true
                                        break
                                    }
                                }
                            } else {
                                if (dx != 0f || dy != 0f) change.consume()
                                val widthPx = cardWidthPxRef.value
                                val nextOffset = (rawOffsetPx + dx).coerceIn(-widthPx, 0f)
                                rawOffsetPx = nextOffset
                                val reachedNow = widthPx > 0f &&
                                    abs(nextOffset) >= widthPx * ExpenseSwipePolicy.TRIGGER_WIDTH_FRACTION
                                if (reachedNow && !hapticFired) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    hapticFired = true
                                } else if (!reachedNow) {
                                    hapticFired = false
                                }
                            }
                        }
                        finalOffset = rawOffsetPx
                    } finally {
                        isHorizontalDragging = false
                        rawOffsetPx = 0f
                    }

                    if (lockedHorizontal && !cancelled) {
                        if (ExpenseSwipePolicy.evaluateAction(finalOffset, cardWidthPxRef.value, canDuplicate = false, wasCancelled = false) == ExpenseSwipeAction.DELETE) {
                            currentOnSwipeDelete?.invoke(currentIncome)
                        }
                    }
                }
            }
    ) {
        if (isDelete) {
            val baseAlpha = if (thresholdReached) 0.22f else (0.08f + 0.12f * swipeProgress)
            val errColor = MaterialTheme.colorScheme.error
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(errColor.copy(alpha = baseAlpha))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = Localization.delete(lang),
                        color = errColor.copy(alpha = if (thresholdReached) 1f else 0.75f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = Localization.delete(lang),
                        tint = errColor.copy(alpha = if (thresholdReached) 1f else 0.75f),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(animatedOffsetPx.roundToInt(), 0) }
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surface
                )
                .combinedClickable(
                    onClick = {
                        if (isSelectionMode) {
                            onToggleSelect?.invoke(income)
                        } else {
                            onOpenDetails(item)
                        }
                    },
                    onLongClick = {
                        if (onLongPressSelect != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressSelect(income)
                        }
                    }
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("income_card_${income.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(22.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.titleText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.formattedAmount,
                    style = FinsayNumberStyles.rowAmount.copy(fontSize = 17.sp),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
                if (!isSelectionMode && (onEditIncome != null || onDeleteClickIncome != null)) {
                    Spacer(modifier = Modifier.width(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (onEditIncome != null) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                                    .clickable { onEditIncome(income) }
                                    .testTag("income_edit_btn_${income.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = Localization.edit(lang),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        if (onDeleteClickIncome != null) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f))
                                    .clickable { onDeleteClickIncome(income) }
                                    .testTag("income_delete_btn_${income.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = Localization.delete(lang),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpenseDetailBottomSheet(
    item: ActivityItem.ExpenseItem,
    lang: Localization.Language,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val locale = Localization.getDateLocale(lang)
    val formattedFullDate = remember(item.expense.timestamp, locale) {
        val ts = if (item.expense.timestamp > 0L) item.expense.timestamp else System.currentTimeMillis()
        SimpleDateFormat("d MMM yyyy, HH:mm", locale).format(Date(ts))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(item.categoryColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = CategoryIconHelper.getIcon(item.categoryIconKey),
                    contentDescription = null,
                    tint = item.categoryColor,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = item.titleText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (item.expense.isSettlement) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = Localization.tr(lang, "Settlement", "Εξόφληση"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = item.formattedAmount,
                style = FinsayNumberStyles.sheetAmount,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DetailKeyValueRow(
                        label = Localization.tr(lang, "Category", "Κατηγορία"),
                        value = item.categoryDisplay
                    )
                    DetailHairlineDivider()
                    DetailKeyValueRow(
                        label = Localization.tr(lang, "Date", "Ημερομηνία"),
                        value = formattedFullDate
                    )
                    if (item.payerText.isNotBlank()) {
                        DetailHairlineDivider()
                        DetailKeyValueRow(
                            label = Localization.tr(lang, "Payer", "Πληρωτής"),
                            value = item.payerText
                        )
                    }
                    if (item.beneficiaryText.isNotBlank()) {
                        DetailHairlineDivider()
                        DetailKeyValueRow(
                            label = Localization.tr(lang, "Who is this expense for?", "Για ποιον είναι το έξοδο;"),
                            value = item.beneficiaryText
                        )
                    }
                    if (item.expense.note.isNotBlank()) {
                        DetailHairlineDivider()
                        DetailKeyValueRow(
                            label = Localization.tr(lang, "Note", "Σημείωση"),
                            value = item.expense.note
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    onDismiss()
                    onEdit()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("detail_edit_expense_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Localization.edit(lang),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            onDismiss()
                            onDuplicate()
                        }
                        .testTag("detail_repeat_expense_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Localization.tr(lang, "Repeat today", "Επανάληψη σήμερα"),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            onDismiss()
                            onDelete()
                        }
                        .testTag("detail_delete_expense_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Localization.delete(lang),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IncomeDetailBottomSheet(
    item: ActivityItem.IncomeItem,
    lang: Localization.Language,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val locale = Localization.getDateLocale(lang)
    val formattedFullDate = remember(item.income.timestamp, locale) {
        val ts = if (item.income.timestamp > 0L) item.income.timestamp else System.currentTimeMillis()
        SimpleDateFormat("d MMM yyyy, HH:mm", locale).format(Date(ts))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = item.titleText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = item.formattedAmount,
                style = FinsayNumberStyles.sheetAmount,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DetailKeyValueRow(
                        label = Localization.tr(lang, "Category", "Κατηγορία"),
                        value = item.categoryDisplay
                    )
                    DetailHairlineDivider()
                    DetailKeyValueRow(
                        label = Localization.tr(lang, "Date", "Ημερομηνία"),
                        value = formattedFullDate
                    )
                    if (item.memberName.isNotBlank()) {
                        DetailHairlineDivider()
                        DetailKeyValueRow(
                            label = Localization.tr(lang, "Member", "Μέλος"),
                            value = item.memberName
                        )
                    }
                    if (item.income.note.isNotBlank()) {
                        DetailHairlineDivider()
                        DetailKeyValueRow(
                            label = Localization.tr(lang, "Note", "Σημείωση"),
                            value = item.income.note
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onDismiss()
                        onEdit()
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("detail_edit_income_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Localization.edit(lang),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            onDismiss()
                            onDelete()
                        }
                        .testTag("detail_delete_income_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Localization.delete(lang),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailKeyValueRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun DetailHairlineDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}
