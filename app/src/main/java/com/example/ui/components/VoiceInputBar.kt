package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.finsayColors
import com.example.util.Localization

@Composable
fun VoiceMicButton(
    isListening: Boolean,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier,
    appLanguage: String = "EL"
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val colors = MaterialTheme.finsayColors
    val interactionSource = remember { MutableInteractionSource() }
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_transition")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.28f else 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val restingGlowScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "resting_glow"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .finsayPressScale(interactionSource, pressedScale = 0.92f)
            .testTag("voice_mic_container")
    ) {
        // Subtle ambient halo ring
        Box(
            modifier = Modifier
                .size(62.dp)
                .graphicsLayer {
                    val s = if (isListening) pulseScale else restingGlowScale
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(
                    if (isListening) colors.expense.copy(alpha = 0.28f)
                    else colors.brand.copy(alpha = if (colors.isDark) 0.22f else 0.16f)
                )
        )

        // Crisp circular fintech voice FAB
        Box(
            modifier = Modifier
                .size(52.dp)
                .shadow(
                    elevation = if (colors.isDark) 8.dp else 6.dp,
                    shape = CircleShape,
                    ambientColor = colors.brand.copy(alpha = 0.35f),
                    spotColor = colors.brand.copy(alpha = 0.35f)
                )
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = if (isListening) {
                            listOf(colors.expense, Color(0xFFB91C1C))
                        } else {
                            listOf(colors.brand, colors.heroMid)
                        }
                    )
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = Color.White),
                    onClick = onMicClick
                )
                .testTag("voice_mic_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                contentDescription = if (isListening) {
                    Localization.tr(lang, "Stop listening", "Διακοπή ακρόασης")
                } else {
                    Localization.voiceInput(lang)
                },
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun VoiceListeningOverlay(
    isListening: Boolean,
    onCloseListening: () -> Unit,
    modifier: Modifier = Modifier,
    appLanguage: String = "EL"
) {
    val lang = Localization.Language.fromCode(appLanguage)
    val colors = MaterialTheme.finsayColors

    AnimatedVisibility(
        visible = isListening,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = colors.heroStart,
                border = BorderStroke(1.dp, colors.heroPillBorder),
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.heroPillSurface,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = colors.heroMutedOnSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Localization.tr(lang, "Listening... Speak now!", "Σας ακούω... Μιλήστε τώρα!"),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.heroOnSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = Localization.tr(
                                lang,
                                "Say an expense, income, or settlement",
                                "Πείτε έξοδο, έσοδο ή εξόφληση"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.heroMutedOnSurface,
                            fontSize = 11.5.sp
                        )
                    }
                    IconButton(onClick = onCloseListening) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = Localization.cancel(lang),
                            tint = colors.heroOnSurface
                        )
                    }
                }
            }
        }
    }
}
