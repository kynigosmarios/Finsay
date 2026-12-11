package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.CLASSIC_FINSAY_GREEN_ARGB
import com.example.ui.theme.DEFAULT_APP_BRAND_COLOR_ARGB
import com.example.ui.theme.deriveFinsayExtendedColors
import com.example.ui.theme.finsayColors
import com.example.util.Localization
import java.util.Locale

/**
 * Full free-form HSV color picker dialog allowing the user to customize the
 * app's primary brand color (Home hero gradient, menu selection, active tabs, accents).
 */
@Composable
fun AppColorPickerDialog(
    currentColorArgb: Long,
    appLanguage: String,
    onApplyColor: (Long) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val isDark = MaterialTheme.finsayColors.isDark

    val initialArgb = remember(currentColorArgb) {
        if (currentColorArgb == DEFAULT_APP_BRAND_COLOR_ARGB) CLASSIC_FINSAY_GREEN_ARGB else currentColorArgb
    }
    val initialHsv = remember(initialArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialArgb.toInt(), it) }
    }

    var hue by remember(initialArgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialArgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialArgb) { mutableFloatStateOf(initialHsv[2]) }
    var isResetToDefault by remember(currentColorArgb) {
        mutableStateOf(currentColorArgb == DEFAULT_APP_BRAND_COLOR_ARGB)
    }

    val pickedArgb: Long = remember(hue, saturation, value) {
        AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value)).toLong() and 0xFFFFFFFFL
    }
    val effectivePreviewArgb = if (isResetToDefault) DEFAULT_APP_BRAND_COLOR_ARGB else pickedArgb
    val previewPalette = remember(effectivePreviewArgb, isDark) {
        deriveFinsayExtendedColors(effectivePreviewArgb, isDark)
    }
    val pickedColor = remember(pickedArgb) { Color(pickedArgb) }
    val hexCode = remember(pickedArgb) {
        String.format(Locale.US, "#%06X", (pickedArgb and 0xFFFFFFL).toInt())
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 440.dp)
                .testTag("app_color_picker_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = previewPalette.brand.copy(alpha = 0.14f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = null,
                                tint = previewPalette.brand,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Text(
                        text = Localization.tr(lang, "App Color", "Χρώμα εφαρμογής"),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(pickedColor)
                                    .border(0.75.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                            )
                            Text(
                                text = hexCode,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Live Preview: Home Hero Card Gradient + Active Menu Pill
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Transparent,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_color_live_preview")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        previewPalette.heroGradientTop,
                                        previewPalette.heroGradientUpperMid,
                                        previewPalette.heroGradientLowerMid,
                                        previewPalette.heroGradientBottom
                                    )
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = Localization.tr(lang, "NET BALANCE", "ΚΑΘΑΡΟ ΥΠΟΛΟΙΠΟ"),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = previewPalette.heroMutedOnSurface,
                                    letterSpacing = 0.7.sp
                                )
                                Text(
                                    text = "+1,250.00 €",
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = previewPalette.heroTabActive
                                ) {
                                    Text(
                                        text = Localization.tr(lang, "Preview", "Προεπισκόπηση"),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = previewPalette.navIndicator,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Home,
                                            contentDescription = null,
                                            tint = previewPalette.navSelectedIcon,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2D Saturation × Value Gradient Panel (free-form)
                SaturationValuePanel(
                    hue = hue,
                    saturation = saturation,
                    value = value,
                    onChange = { newSat, newVal ->
                        saturation = newSat
                        value = newVal
                        isResetToDefault = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(195.dp)
                        .testTag("color_picker_sv_panel")
                )

                // 360° Hue Spectrum Slider
                HueSpectrumSlider(
                    hue = hue,
                    onHueChange = { newHue ->
                        hue = newHue
                        isResetToDefault = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .testTag("color_picker_hue_slider")
                )

                // Reset to Default Button
                TextButton(
                    onClick = {
                        val defaultHsv = FloatArray(3).also {
                            AndroidColor.colorToHSV(CLASSIC_FINSAY_GREEN_ARGB.toInt(), it)
                        }
                        hue = defaultHsv[0]
                        saturation = defaultHsv[1]
                        value = defaultHsv[2]
                        isResetToDefault = true
                    },
                    modifier = Modifier
                        .align(Alignment.Start)
                        .testTag("color_picker_reset_default"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Localization.tr(lang, "Reset to default", "Επαναφορά προεπιλογής"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Action Row: Cancel + Apply
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("color_picker_cancel")
                    ) {
                        Text(
                            text = Localization.cancel(lang),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            if (isResetToDefault) {
                                onResetDefault()
                            } else {
                                onApplyColor(pickedArgb)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = previewPalette.brand,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("color_picker_apply")
                    ) {
                        Text(
                            text = Localization.tr(lang, "Apply", "Εφαρμογή"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SaturationValuePanel(
    hue: Float,
    saturation: Float,
    value: Float,
    onChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val pureHueColor = remember(hue) {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    }
    val selectedColor = remember(hue, saturation, value) {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value)))
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(18.dp)
            )
            .pointerInput(hue) {
                detectTapGestures { offset ->
                    val newSat = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val newVal = (1f - (offset.y / size.height.coerceAtLeast(1))).coerceIn(0f, 1f)
                    onChange(newSat, newVal)
                }
            }
            .pointerInput(hue) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val pos = change.position
                    val newSat = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val newVal = (1f - (pos.y / size.height.coerceAtLeast(1))).coerceIn(0f, 1f)
                    onChange(newSat, newVal)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Horizontal white -> pure hue
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, pureHueColor)
                )
            )
            // Vertical transparent -> black
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black)
                )
            )

            // Draggable selector thumb
            val thumbX = (saturation * size.width).coerceIn(0f, size.width)
            val thumbY = ((1f - value) * size.height).coerceIn(0f, size.height)
            val center = Offset(thumbX, thumbY)

            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = 14.dp.toPx(),
                center = center
            )
            drawCircle(
                color = selectedColor,
                radius = 11.dp.toPx(),
                center = center
            )
            drawCircle(
                color = Color.White,
                radius = 12.dp.toPx(),
                center = center,
                style = Stroke(width = 2.6.dp.toPx())
            )
        }
    }
}

@Composable
private fun HueSpectrumSlider(
    hue: Float,
    onHueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val hueColors = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000)
        )
    }
    val thumbColor = remember(hue) {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val newHue = ((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                    onHueChange(newHue.coerceIn(0f, 359.9f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val newHue = ((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                    onHueChange(newHue.coerceIn(0f, 359.9f))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(CircleShape)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    shape = CircleShape
                )
        ) {
            drawRect(brush = Brush.horizontalGradient(colors = hueColors))
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val thumbRadius = 12.dp.toPx()
            val fraction = (hue / 360f).coerceIn(0f, 1f)
            val thumbX = (fraction * (size.width - thumbRadius * 2f) + thumbRadius)
                .coerceIn(thumbRadius, size.width - thumbRadius)
            val center = Offset(thumbX, size.height / 2f)

            drawCircle(
                color = Color.Black.copy(alpha = 0.28f),
                radius = thumbRadius + 1.5.dp.toPx(),
                center = center
            )
            drawCircle(
                color = thumbColor,
                radius = thumbRadius - 1.dp.toPx(),
                center = center
            )
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = center,
                style = Stroke(width = 2.6.dp.toPx())
            )
        }
    }
}
