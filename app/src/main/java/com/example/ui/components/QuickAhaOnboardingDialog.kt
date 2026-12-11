package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.Emerald700
import com.example.util.CurrencyFormatter
import com.example.util.Localization

/**
 * 30-Second New-User Onboarding with immediate "Aha! Moment".
 * Shown ONLY to brand-new users with zero expenses & zero incomes.
 * Every step has a persistent Skip button; zero forced sign-in or blockers.
 */
@Composable
fun QuickAhaOnboardingDialog(
    initialCurrencyCode: String = "EUR",
    appLanguage: String = "EL",
    onSelectCurrency: (String) -> Unit,
    onSaveInitialMonthlyIncome: (Double) -> Unit,
    onTryVoiceNow: () -> Unit,
    onFinish: () -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    var step by remember { mutableIntStateOf(0) } // 0, 1, 2
    var selectedCurrency by remember { mutableStateOf(initialCurrencyCode.ifBlank { "EUR" }) }
    var monthlyIncomeText by remember { mutableStateOf("") }
    var incomeSaved by remember { mutableStateOf(false) }
    var householdMode by remember { mutableStateOf("SOLO") } // SOLO or SHARED

    val selectedSymbol = remember(selectedCurrency) { CurrencyFormatter.symbolForCode(selectedCurrency) }

    fun persistStep1IfNeeded() {
        onSelectCurrency(selectedCurrency)
        if (!incomeSaved) {
            val amount = monthlyIncomeText.replace(",", ".").trim().toDoubleOrNull() ?: 0.0
            if (amount > 0.0) {
                onSaveInitialMonthlyIncome(amount)
                incomeSaved = true
            }
        }
    }

    Dialog(
        onDismissRequest = {
            persistStep1IfNeeded()
            onFinish()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("quick_aha_onboarding_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top progress + persistent Skip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Localization.trFormat(
                            lang,
                            "Step %1\$d of 3",
                            "Βήμα %1\$d από 3",
                            step + 1
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Emerald700
                    )
                    TextButton(
                        onClick = {
                            persistStep1IfNeeded()
                            onFinish()
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("onboarding_skip_button")
                    ) {
                        Text(
                            text = Localization.tr(lang, "Skip", "Παράλειψη"),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { (step + 1) / 3f },
                    color = Emerald700,
                    trackColor = Emerald700.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                )

                when (step) {
                    0 -> {
                        // Step 1: Currency + optional Monthly Income / Budget
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Emerald700.copy(alpha = 0.14f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = Emerald700,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = Localization.tr(lang, "Quick Setup", "Γρήγορη Ρύθμιση"),
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = Localization.tr(
                                        lang,
                                        "Pick currency & optional monthly income to activate Safe-to-Spend",
                                        "Επιλέξτε νόμισμα & προαιρετικό μηνιαίο εισόδημα για το Safe-to-Spend"
                                    ),
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CurrencyFormatter.supportedCurrencies.take(8).forEach { opt ->
                                val isSel = opt.code.equals(selectedCurrency, ignoreCase = true)
                                FilterChip(
                                    selected = isSel,
                                    onClick = { selectedCurrency = opt.code },
                                    label = {
                                        Text(
                                            text = "${opt.symbol} ${opt.code}",
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Emerald700.copy(alpha = 0.16f),
                                        selectedLabelColor = Emerald700
                                    ),
                                    modifier = Modifier.testTag("onboarding_currency_${opt.code}")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = monthlyIncomeText,
                            onValueChange = { input ->
                                val cleaned = input.filter { it.isDigit() || it == '.' || it == ',' }
                                if (cleaned.count { it == '.' || it == ',' } <= 1) monthlyIncomeText = cleaned
                            },
                            label = {
                                Text(
                                    text = Localization.tr(
                                        lang,
                                        "Monthly income (optional)",
                                        "Μηνιαίο εισόδημα (προαιρετικό)"
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            placeholder = { Text("1500") },
                            suffix = { Text(selectedSymbol, fontWeight = FontWeight.Bold) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_income_input")
                        )

                        Button(
                            onClick = {
                                persistStep1IfNeeded()
                                step = 1
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("onboarding_step1_next")
                        ) {
                            Text(
                                text = Localization.tr(lang, "Continue", "Συνέχεια"),
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    1 -> {
                        // Step 2: Solo or Partner / Family
                        Text(
                            text = Localization.tr(lang, "How will you use Finsay?", "Πώς θα χρησιμοποιήσετε το Finsay;"),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = Localization.tr(
                                lang,
                                "You can always invite family, roommates, or travel buddies later.",
                                "Μπορείτε πάντα να προσκαλέσετε μέλη, σύντροφο ή παρέα αργότερα."
                            ),
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ModeChoiceCard(
                                title = Localization.tr(lang, "Just Me", "Μόνος/η μου"),
                                icon = Icons.Default.Person,
                                selected = householdMode == "SOLO",
                                onClick = { householdMode = "SOLO" },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("onboarding_mode_solo")
                            )
                            ModeChoiceCard(
                                title = Localization.tr(lang, "Partner / Family", "Σύντροφος / Οικογένεια"),
                                icon = Icons.Default.Group,
                                selected = householdMode == "SHARED",
                                onClick = { householdMode = "SHARED" },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("onboarding_mode_shared")
                            )
                        }

                        Button(
                            onClick = { step = 2 },
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("onboarding_step2_next")
                        ) {
                            Text(
                                text = Localization.tr(lang, "Continue", "Συνέχεια"),
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    else -> {
                        // Step 3: Voice Aha! Moment
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Emerald700.copy(alpha = 0.14f),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = Emerald700,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                            Text(
                                text = Localization.tr(
                                    lang,
                                    "Try saying your first expense!",
                                    "Δοκιμάστε να πείτε το πρώτο σας έξοδο!"
                                ),
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = Localization.tr(
                                    lang,
                                    "Just tap and say e.g. \"Coffee 3.50\" or \"Supermarket 42\" — Finsay categorizes it instantly on-device.",
                                    "Πατήστε και πείτε π.χ. «Καφές 3,50» ή «Σούπερ μάρκετ 42» — το Finsay το κατηγοριοποιεί άμεσα."
                                ),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Button(
                                onClick = {
                                    persistStep1IfNeeded()
                                    onTryVoiceNow()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("onboarding_try_voice_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Localization.tr(lang, "Try Voice Entry Now", "Δοκιμή Φωνητικής Καταχώρησης"),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    persistStep1IfNeeded()
                                    onFinish()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("onboarding_go_home_button")
                            ) {
                                Text(
                                    text = Localization.tr(lang, "Go to Home", "Μετάβαση στην Αρχική"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeChoiceCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Emerald700.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) Emerald700 else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 92.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) Emerald700 else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Emerald700,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
