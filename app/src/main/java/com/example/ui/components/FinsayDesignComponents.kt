package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import com.example.ui.theme.FinsayTextStyles
import com.example.ui.theme.TABULAR_NUMBERS_FEATURE
import com.example.ui.theme.finsayColors
import java.util.Locale

/**
 * Clean Revolut / Apple Wallet style surface card with subtle 1dp hairline border and zero heavy shadow.
 */
@Composable
fun FinsayCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = MaterialTheme.finsayColors.cardSurface,
    borderColor: Color = MaterialTheme.finsayColors.hairlineBorder,
    borderWidth: Dp = 1.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val clickModifier = if (onClick != null) {
        Modifier
            .finsayPressScale(interactionSource, pressedScale = 0.985f)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier),
        shape = shape,
        color = containerColor,
        border = if (borderWidth > 0.dp) BorderStroke(borderWidth, borderColor) else null,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Grouped inset card container for multi-row transaction lists or settings sections.
 */
@Composable
fun FinsayGroupedCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = MaterialTheme.finsayColors.cardSurface,
    borderColor: Color = MaterialTheme.finsayColors.hairlineBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

/**
 * Subtle hairline divider with optional leading indent (e.g. 68.dp to align under transaction title).
 */
@Composable
fun FinsayInsetDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp,
    endIndent: Dp = 0.dp,
    color: Color = MaterialTheme.finsayColors.divider
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent, end = endIndent),
        thickness = 0.8.dp,
        color = color
    )
}

/**
 * Tabular-numeral monetary amount with optional Revolut-style muted decimals & currency suffix.
 */
@Composable
fun FinsayAmountText(
    amount: Double,
    currencySymbol: String,
    modifier: Modifier = Modifier,
    prefix: String = "",
    style: TextStyle = FinsayTextStyles.rowAmount,
    decimalStyle: TextStyle? = null,
    color: Color = MaterialTheme.finsayColors.textPrimary,
    decimalAlpha: Float = 0.68f,
    maxLines: Int = 1
) {
    val formatted = remember(amount) {
        String.format(Locale.US, "%.2f", kotlin.math.abs(amount))
    }
    val parts = remember(formatted) { formatted.split(".") }
    val integerPart = parts.getOrElse(0) { "0" }
    val fractionPart = parts.getOrElse(1) { "00" }
    val sign = if (amount < -0.004) "-" else prefix

    val annotated = remember(sign, integerPart, fractionPart, currencySymbol, style, decimalStyle, color, decimalAlpha) {
        val baseSpan = SpanStyle(
            fontFamily = style.fontFamily,
            fontWeight = style.fontWeight,
            fontSize = style.fontSize,
            letterSpacing = style.letterSpacing,
            color = color,
            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
        )
        val decRef = decimalStyle ?: style
        val decSpan = SpanStyle(
            fontFamily = decRef.fontFamily,
            fontWeight = decRef.fontWeight,
            fontSize = decRef.fontSize,
            letterSpacing = decRef.letterSpacing,
            color = color.copy(alpha = decimalAlpha),
            fontFeatureSettings = TABULAR_NUMBERS_FEATURE
        )
        buildAnnotatedString {
            withStyle(baseSpan) {
                append(sign)
                append(integerPart)
            }
            withStyle(decSpan) {
                append(".")
                append(fractionPart)
                append(" ")
                append(currencySymbol)
            }
        }
    }

    Text(
        text = annotated,
        style = style.copy(fontFeatureSettings = TABULAR_NUMBERS_FEATURE),
        color = color,
        maxLines = maxLines,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Sleek pill-shaped segmented control that adapts gracefully to all 10 languages.
 */
@Composable
fun FinsaySegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.finsayColors.elevatedSurface,
    activeContainerColor: Color = MaterialTheme.finsayColors.cardSurface,
    activeContentColor: Color = MaterialTheme.finsayColors.textPrimary,
    inactiveContentColor: Color = MaterialTheme.finsayColors.textSecondary,
    borderColor: Color = MaterialTheme.finsayColors.hairlineBorder,
    itemTestTags: List<String> = emptyList(),
    compact: Boolean = false
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                val bg by animateColorAsState(
                    targetValue = if (isSelected) activeContainerColor else Color.Transparent,
                    animationSpec = tween(180),
                    label = "segmented_bg_$index"
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) activeContentColor else inactiveContentColor,
                    animationSpec = tween(180),
                    label = "segmented_fg_$index"
                )
                val tagMod = itemTestTags.getOrNull(index)?.let { Modifier.testTag(it) } ?: Modifier

                Surface(
                    shape = CircleShape,
                    color = bg,
                    border = if (isSelected) BorderStroke(0.6.dp, borderColor.copy(alpha = 0.7f)) else null,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = if (compact) 35.dp else 38.dp)
                        .clip(CircleShape)
                        .clickable { onSelect(index) }
                        .then(tagMod)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(
                            horizontal = if (compact) 9.dp else 10.dp,
                            vertical = if (compact) 6.5.dp else 8.dp
                        )
                    ) {
                        Text(
                            text = label,
                            style = FinsayTextStyles.pillLabel,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = fg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

/**
 * Revolut-style circular quick action button with spring press feedback and 1-line localized caption.
 */
@Composable
fun FinsayQuickActionCircle(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    containerColor: Color = if (isPrimary) MaterialTheme.finsayColors.brand else MaterialTheme.finsayColors.cardSurface,
    contentColor: Color = if (isPrimary) Color.White else MaterialTheme.finsayColors.textPrimary,
    borderColor: Color = if (isPrimary) Color.Transparent else MaterialTheme.finsayColors.hairlineBorder,
    buttonTestTag: String? = null
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .finsayPressScale(interactionSource, pressedScale = 0.93f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 36.dp)
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .then(if (buttonTestTag != null) Modifier.testTag(buttonTestTag) else Modifier)
            .padding(vertical = 4.dp, horizontal = 2.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            border = if (borderColor != Color.Transparent) BorderStroke(1.dp, borderColor) else null,
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.finsayColors.textPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

enum class FinsayBadgeTone { BRAND, INCOME, EXPENSE, WARNING, INFO, NEUTRAL }

/**
 * Calibrated soft pill badge that stays legible and refined in both Light & Dark Mode.
 */
@Composable
fun FinsayBadgePill(
    text: String,
    tone: FinsayBadgeTone = FinsayBadgeTone.NEUTRAL,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val colors = MaterialTheme.finsayColors
    val (bg, fg) = when (tone) {
        FinsayBadgeTone.BRAND -> colors.brandSoft to colors.brand
        FinsayBadgeTone.INCOME -> colors.incomeSoft to colors.income
        FinsayBadgeTone.EXPENSE -> colors.expenseSoft to colors.expense
        FinsayBadgeTone.WARNING -> colors.warningSoft to colors.warning
        FinsayBadgeTone.INFO -> colors.infoSoft to colors.info
        FinsayBadgeTone.NEUTRAL -> colors.elevatedSurface to colors.textSecondary
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Gesture-threshold policy preventing accidental swipe-down dismissal of entry forms
 * when the user nudges or lightly flicks downward near the top of the sheet.
 */
object BottomSheetDismissPolicy {
    const val DEFAULT_MIN_DISMISS_DRAG_DP = 220f
    const val DRAG_SETTLE_WINDOW_MS = 450L

    fun shouldAllowHide(
        isDragActive: Boolean,
        movedBeyondTouchSlop: Boolean,
        downwardDragPx: Float,
        minDismissDragPx: Float,
        elapsedSincePointerUpMs: Long
    ): Boolean {
        val isFromSheetDrag = movedBeyondTouchSlop &&
            (isDragActive || elapsedSincePointerUpMs in 0L..DRAG_SETTLE_WINDOW_MS)
        if (!isFromSheetDrag) {
            return true
        }
        return downwardDragPx >= minDismissDragPx
    }
}

/**
 * Standardized Material 3 ModalBottomSheet container for Finsay entry & filter flows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinsayBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    closeContentDescription: String = "Close",
    preventAccidentalSwipeDismiss: Boolean = false,
    sheetState: SheetState? = null,
    headerTrailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.finsayColors
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    val minDismissDragPx = remember(density) {
        with(density) { BottomSheetDismissPolicy.DEFAULT_MIN_DISMISS_DRAG_DP.dp.toPx() }
    }
    val touchSlopPx = viewConfiguration.touchSlop
    val dragTracker = remember {
        object {
            var coords: LayoutCoordinates? = null
            var isDragActive: Boolean = false
            var movedBeyondTouchSlop: Boolean = false
            var startWindowY: Float = 0f
            var downwardDragPx: Float = 0f
            var lastPointerUpTimeMs: Long = 0L
        }
    }

    val effectiveSheetState = sheetState ?: rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { targetValue ->
            if (!preventAccidentalSwipeDismiss || targetValue != SheetValue.Hidden) {
                true
            } else {
                BottomSheetDismissPolicy.shouldAllowHide(
                    isDragActive = dragTracker.isDragActive,
                    movedBeyondTouchSlop = dragTracker.movedBeyondTouchSlop,
                    downwardDragPx = dragTracker.downwardDragPx,
                    minDismissDragPx = minDismissDragPx,
                    elapsedSincePointerUpMs = System.currentTimeMillis() - dragTracker.lastPointerUpTimeMs
                )
            }
        }
    )

    val effectiveModifier = if (preventAccidentalSwipeDismiss) {
        modifier
            .onGloballyPositioned { dragTracker.coords = it }
            .pointerInput(touchSlopPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    val downCoords = dragTracker.coords
                    val startY = if (downCoords != null && downCoords.isAttached) {
                        downCoords.localToWindow(down.position).y
                    } else {
                        down.position.y
                    }
                    dragTracker.isDragActive = true
                    dragTracker.movedBeyondTouchSlop = false
                    dragTracker.startWindowY = startY
                    dragTracker.downwardDragPx = 0f

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val activeChange = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                        if (activeChange != null) {
                            val currentCoords = dragTracker.coords
                            val currentY = if (currentCoords != null && currentCoords.isAttached) {
                                currentCoords.localToWindow(activeChange.position).y
                            } else {
                                activeChange.position.y
                            }
                            val deltaY = currentY - dragTracker.startWindowY
                            dragTracker.downwardDragPx = deltaY
                            if (abs(deltaY) >= touchSlopPx) {
                                dragTracker.movedBeyondTouchSlop = true
                            }
                        }
                        if (event.changes.none { it.pressed }) {
                            break
                        }
                    }

                    dragTracker.isDragActive = false
                    dragTracker.lastPointerUpTimeMs = System.currentTimeMillis()
                }
            }
    } else {
        modifier
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = effectiveSheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.cardSurface,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = colors.hairlineBorder,
                width = 40.dp,
                height = 4.dp
            )
        },
        modifier = effectiveModifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (!title.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (headerTrailing != null) {
                        headerTrailing()
                    } else {
                        IconButton(
                            onClick = onDismissRequest,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.elevatedSurface,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = closeContentDescription,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                FinsayInsetDivider()
            }
            content()
        }
    }
}

/**
 * Clean minimal empty state block with soft circular emblem and optional pill CTA.
 */
@Composable
fun FinsayEmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.finsayColors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = colors.brandSoft,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.brand,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onActionClick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.brand,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                if (actionIcon != null) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 14.sp
                )
            }
        }
    }
}

/**
 * Calmer vertical scroll for form sheets: reduces drag sensitivity and fling velocity.
 * When [blockParentPullToDismiss] is true, consumes downward overscroll and fling at the top
 * boundary so scrolling inside an entry form never accidentally closes the parent bottom sheet.
 */
@Composable
fun Modifier.gentleVerticalScroll(
    state: ScrollState,
    dragScale: Float = 0.92f,
    flingVelocityScale: Float = 0.78f,
    blockParentPullToDismiss: Boolean = false
): Modifier {
    val baseFling = ScrollableDefaults.flingBehavior()
    val gentleFling = remember(baseFling, flingVelocityScale) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                return with(baseFling) { performFling(initialVelocity * flingVelocityScale) }
            }
        }
    }
    val dampingConnection = remember(state, dragScale, blockParentPullToDismiss) {
        val absorbFraction = (1f - dragScale).coerceIn(0f, 0.6f)
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                val canScrollInDirection =
                    (available.y < 0f && state.canScrollForward) ||
                        (available.y > 0f && state.canScrollBackward)
                return if (canScrollInDirection) {
                    Offset(0f, available.y * absorbFraction)
                } else {
                    Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                return if (blockParentPullToDismiss && available.y > 0f) {
                    Offset(0f, available.y)
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                return if (blockParentPullToDismiss && available.y > 0f) {
                    Velocity(0f, available.y)
                } else {
                    Velocity.Zero
                }
            }
        }
    }
    return this
        .nestedScroll(dampingConnection)
        .verticalScroll(state = state, flingBehavior = gentleFling)
}
