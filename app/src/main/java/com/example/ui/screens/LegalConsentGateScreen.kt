package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.LegalDocumentsDialog
import com.example.ui.components.OikoNomosLogo
import com.example.ui.components.resolveFinsayBrandTint
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald700
import com.example.ui.theme.ModernFontFamily
import com.example.ui.theme.finsayColors
import com.example.ui.viewmodel.OikoNomosViewModel
import com.example.util.Localization

@Composable
fun LegalConsentGateScreen(
    viewModel: OikoNomosViewModel,
    modifier: Modifier = Modifier
) {
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val lang = Localization.Language.fromCode(appLanguage)

    var isChecked by remember { mutableStateOf(false) }
    var showCheckboxError by remember { mutableStateOf(false) }
    var legalDialogTab by remember { mutableStateOf<String?>(null) }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val brandAccent = if (isDark) Emerald500 else Emerald700

    BackHandler(enabled = legalDialogTab != null) {
        legalDialogTab = null
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                // Logo & App Name — exact same size, color, and position as AuthScreen
                OikoNomosLogo(size = 60.dp)

                Spacer(modifier = Modifier.height(14.dp))

                val brandWordmarkColor = resolveFinsayBrandTint(
                    brandColor = MaterialTheme.finsayColors.brand,
                    isDarkSurface = MaterialTheme.finsayColors.isDark
                )
                Text(
                    text = "Finsay",
                    fontFamily = ModernFontFamily,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                    color = brandWordmarkColor
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Main Card — matching AuthScreen's exact card shape, border, and elevation
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 480.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = Localization.tr(lang, "Before we begin", "Πριν ξεκινήσουμε"),
                            fontFamily = ModernFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = Localization.tr(
                                lang,
                                "Your privacy and security always come first.",
                                "Η ασφάλεια και το απόρρητό σας είναι πάντα προτεραιότητα."
                            ),
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Four calm, scannable privacy & clean-experience assurances
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PrivacyPromiseRow(
                                icon = Icons.Outlined.Lock,
                                accentColor = brandAccent,
                                title = Localization.tr(lang, "Encrypted & GDPR compliant", "Κρυπτογραφημένα δεδομένα"),
                                subtitle = Localization.tr(
                                    lang,
                                    "Safe storage built to GDPR standards.",
                                    "Ασφαλής αποθήκευση με πρότυπα GDPR."
                                )
                            )
                            PrivacyPromiseRow(
                                icon = Icons.Outlined.VerifiedUser,
                                accentColor = brandAccent,
                                title = Localization.tr(lang, "Strictly private", "Αυστηρά ιδιωτικά"),
                                subtitle = Localization.tr(
                                    lang,
                                    "We never sell or share your data.",
                                    "Ποτέ δεν πουλάμε τα δεδομένα σας."
                                )
                            )
                            PrivacyPromiseRow(
                                icon = Icons.Outlined.Tune,
                                accentColor = brandAccent,
                                title = Localization.tr(lang, "Always in your control", "Πάντα στον έλεγχό σας"),
                                subtitle = Localization.tr(
                                    lang,
                                    "Export or delete your data anytime.",
                                    "Εξαγωγή ή διαγραφή όποτε θέλετε."
                                )
                            )
                            PrivacyPromiseRow(
                                icon = Icons.Outlined.Block,
                                accentColor = brandAccent,
                                title = Localization.tr(lang, "No ads", "Χωρίς διαφημίσεις"),
                                subtitle = Localization.tr(
                                    lang,
                                    "Clean experience, zero distractions.",
                                    "Καθαρή εμπειρία, μηδέν διακοπές."
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Consent checkbox with inline clickable links
                        val isErrorBorder = showCheckboxError && !isChecked
                        val consentContainerBg by animateColorAsState(
                            targetValue = when {
                                isErrorBorder -> MaterialTheme.colorScheme.error.copy(alpha = 0.07f)
                                isChecked -> brandAccent.copy(alpha = if (isDark) 0.14f else 0.07f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.3f else 0.35f)
                            },
                            label = "consent_bg"
                        )
                        val consentBorderColor by animateColorAsState(
                            targetValue = when {
                                isErrorBorder -> MaterialTheme.colorScheme.error
                                isChecked -> brandAccent
                                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            },
                            label = "consent_border"
                        )

                        val linkStyle = TextLinkStyles(
                            style = SpanStyle(
                                color = brandAccent,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                        val consentAnnotated = buildAnnotatedString {
                            append(Localization.tr(lang, "I agree to the ", "Αποδέχομαι τους "))
                            withLink(
                                LinkAnnotation.Clickable(
                                    tag = "TERMS",
                                    styles = linkStyle,
                                    linkInteractionListener = { legalDialogTab = "TERMS" }
                                )
                            ) {
                                append(Localization.tr(lang, "Terms & Conditions", "Όρους & Προϋποθέσεις"))
                            }
                            append(Localization.tr(lang, " and ", " και την "))
                            withLink(
                                LinkAnnotation.Clickable(
                                    tag = "PRIVACY",
                                    styles = linkStyle,
                                    linkInteractionListener = { legalDialogTab = "PRIVACY" }
                                )
                            ) {
                                append(Localization.tr(lang, "Privacy Policy", "Πολιτική Απορρήτου"))
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = consentContainerBg,
                            border = BorderStroke(
                                width = if (isErrorBorder) 1.5.dp else 1.dp,
                                color = consentBorderColor
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = {
                                        isChecked = it
                                        if (it) showCheckboxError = false
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = Emerald700,
                                        checkmarkColor = Color.White,
                                        uncheckedColor = if (isErrorBorder) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    ),
                                    modifier = Modifier.testTag("legal_gate_checkbox")
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = consentAnnotated,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = isErrorBorder,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Text(
                                text = Localization.tr(
                                    lang,
                                    "Please check the box above to continue.",
                                    "Παρακαλούμε επιλέξτε το παραπάνω πεδίο για να συνεχίσετε."
                                ),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, start = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Primary CTA Button — matching AuthScreen's Sign In button
                        Button(
                            onClick = {
                                if (!isChecked) {
                                    showCheckboxError = true
                                } else {
                                    showCheckboxError = false
                                    viewModel.acceptCurrentLegalTerms()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald700,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("legal_gate_accept_button")
                        ) {
                            Text(
                                text = Localization.tr(lang, "Enter Finsay", "Είσοδος στο Finsay"),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Secondary action below card — matching AuthScreen's OutlinedButton style
                OutlinedButton(
                    onClick = {
                        if (currentUser != null) {
                            viewModel.signOutUser()
                        } else {
                            viewModel.returnFromGuestToAuthScreen()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, Emerald700.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Emerald700.copy(alpha = 0.06f),
                        contentColor = Emerald700
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 480.dp)
                        .height(50.dp)
                        .testTag("legal_gate_back_to_auth_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = Emerald700,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Localization.tr(lang, "Back to Sign In", "Επιστροφή στην αρχική οθόνη"),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Emerald700,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Centered Language Selector — matching AuthScreen's exact bottom pill
                com.example.ui.components.LanguageSelectorPill(
                    currentLanguageCode = appLanguage,
                    onSelectLanguage = { viewModel.setAppLanguage(it) },
                    modifier = Modifier
                        .widthIn(min = 210.dp, max = 300.dp)
                        .testTag("legal_gate_language_selector")
                )

                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // Full-screen in-window overlay for Legal Documents (avoids Android Dialog scroll/height clipping)
        if (legalDialogTab != null) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background
            ) { overlayPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(overlayPadding)
                ) {
                    LegalDocumentsDialog(
                        initialTab = legalDialogTab ?: "TERMS",
                        appLanguage = appLanguage,
                        onDismiss = { legalDialogTab = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacyPromiseRow(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accentColor.copy(alpha = 0.11f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
