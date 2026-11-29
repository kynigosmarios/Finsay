package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.finsayColors
import com.example.util.Localization

/**
 * Requirement 6: Voice Recording Sheet.
 * Auto-starts recording immediately upon open.
 * Clean, distraction-free UI: no manual text input, no preset chips.
 * Shows listening status, pulse animation, and a prominent Stop button.
 * Once speech stops, parses input and displays the expense and category.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceInputDialog(
    isListening: Boolean,
    appLanguage: String = "EL",
    monthlyUsage: Int = 0,
    isPro: Boolean = false,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onSubmitVoiceText: (String) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val colors = MaterialTheme.finsayColors

    // Automatically start listening immediately when opened
    LaunchedEffect(Unit) {
        onStartListening()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "voice_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.35f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val innerPulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.18f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "innerPulseScale"
    )

    val handleDismiss = {
        if (isListening) onStopListening()
        onDismiss()
    }

    FinsayBottomSheet(
        onDismissRequest = handleDismiss,
        title = Localization.voiceLoggingTitle(lang),
        closeContentDescription = Localization.close(lang),
        headerTrailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isPro) {
                    FinsayBadgePill(
                        text = "Pro",
                        tone = FinsayBadgeTone.WARNING
                    )
                }
                IconButton(
                    onClick = handleDismiss,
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
                                contentDescription = Localization.close(lang),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .testTag("voice_input_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val monthlyFreeLimit = 15
            val remainingVoiceEntries = (monthlyFreeLimit - monthlyUsage).coerceAtLeast(0)
            if (!isPro && remainingVoiceEntries in 1..5) {
                val isCritical = remainingVoiceEntries <= 2
                val reminderColor = if (isCritical) colors.expense else colors.warning
                val reminderBg = if (isCritical) colors.expenseSoft else colors.warningSoft
                val reminderText = if (remainingVoiceEntries == 1) {
                    Localization.trFormat(
                        lang,
                        "1 of %1\$d free voice entries left this month",
                        "Απομένει 1 από %1\$d δωρεάν φωνητικές καταχωρήσεις",
                        monthlyFreeLimit
                    )
                } else {
                    Localization.trFormat(
                        lang,
                        "%1\$d of %2\$d free voice entries left this month",
                        "Απομένουν %1\$d από %2\$d δωρεάν φωνητικές καταχωρήσεις",
                        remainingVoiceEntries,
                        monthlyFreeLimit
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = reminderBg,
                    border = BorderStroke(1.dp, reminderColor.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_limit_reminder_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = reminderColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = reminderText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = reminderColor,
                            lineHeight = 16.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Pulsing Mic Animation
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(136.dp)
            ) {
                if (isListening) {
                    Box(
                        modifier = Modifier
                            .size(130.dp)
                            .scale(pulseScale)
                            .background(colors.brand.copy(alpha = 0.16f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .scale(innerPulseScale)
                            .background(colors.brand.copy(alpha = 0.28f), CircleShape)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (isListening) colors.brand else colors.elevatedSurface,
                    border = BorderStroke(
                        width = if (isListening) 3.dp else 1.5.dp,
                        color = if (isListening) colors.cardSurface else colors.brand
                    ),
                    modifier = Modifier
                        .size(82.dp)
                        .clickable {
                            if (isListening) {
                                onStopListening()
                            } else {
                                onStartListening()
                            }
                        }
                        .testTag("dialog_mic_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                            contentDescription = if (isListening) Localization.listeningStatus(lang) else Localization.voiceInput(lang),
                            tint = if (isListening) Color.White else colors.brand,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = if (isListening) {
                    Localization.tr(lang, "Listening... Speak now!", "Σας ακούω... Μιλήστε τώρα!")
                } else {
                    Localization.tr(lang, "Processing...", "Επεξεργασία...")
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (isListening) colors.brand else colors.textPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onStopListening,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isListening) colors.expense else colors.brand,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("voice_stop_button")
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = "Stop",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isListening) Localization.tr(lang, "Stop & Finish", "Στοπ & Ολοκλήρωση") else Localization.tryAgainAction(lang),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            TextButton(
                onClick = handleDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = Localization.cancel(lang),
                    color = colors.textSecondary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp
                )
            }
        }
    }
}
