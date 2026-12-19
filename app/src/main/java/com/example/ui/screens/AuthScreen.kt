package com.example.ui.screens

import android.app.Activity
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.ui.components.LegalConstants
import com.example.ui.components.LegalDocumentsDialog
import com.example.ui.components.OikoNomosLogo
import com.example.ui.components.resolveFinsayBrandTint
import com.example.ui.theme.DEFAULT_APP_BRAND_COLOR_ARGB
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald700
import com.example.ui.theme.ModernFontFamily
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.finsayColors
import com.example.ui.viewmodel.OikoNomosViewModel
import com.example.util.Localization
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    viewModel: OikoNomosViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val appLanguage by viewModel.appLanguage.collectAsState()
    val lang = Localization.Language.fromCode(appLanguage)
    val isAuthLoading by viewModel.isAuthLoading.collectAsState()
    val isGuestModeActive by viewModel.isGuestModeActive.collectAsState()

    var isSignUp by remember { mutableStateOf(false) }
    var isForgotPassword by remember { mutableStateOf(false) }

    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var resetSuccessMessage by remember { mutableStateOf<String?>(null) }
    var isGoogleSigningIn by remember { mutableStateOf(false) }
    var pendingSignUpTransferAction by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }

    fun launchGoogleAuth(transferLocalData: Boolean) {
        val serverClientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            errorMessage = Localization.tr(
                lang,
                "Google Sign-In configuration missing",
                "Λείπει η ρύθμιση σύνδεσης Google"
            )
            return
        }

        isGoogleSigningIn = true
        errorMessage = null
        val credentialManager = CredentialManager.create(context)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = serverClientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()

        coroutineScope.launch {
            try {
                val activity = context as? Activity
                    ?: throw IllegalStateException("Activity context unavailable")
                val result = credentialManager.getCredential(activity, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    viewModel.signInWithGoogleToken(
                        idToken = googleIdToken,
                        isSignUpMode = isSignUp,
                        transferLocalData = transferLocalData,
                        onSuccess = { isGoogleSigningIn = false },
                        onError = { err ->
                            isGoogleSigningIn = false
                            errorMessage = err
                        }
                    )
                } else {
                    errorMessage = Localization.tr(lang, "Invalid Google credential", "Μη έγκυρο διαπιστευτήριο Google")
                    isGoogleSigningIn = false
                }
            } catch (e: GetCredentialCancellationException) {
                Log.d("Auth", "Google sign-in was cancelled")
                isGoogleSigningIn = false
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed", e)
                val fallbackErr = Localization.tr(lang, "Please try again", "Προσπαθήστε ξανά")
                errorMessage = Localization.trFormat(
                    lang,
                    "Google Sign-In error: %1\$s",
                    "Σφάλμα Google Sign-In: %1\$s",
                    e.localizedMessage ?: fallbackErr
                )
                isGoogleSigningIn = false
            }
        }
    }

    pendingSignUpTransferAction?.let { proceedSignUp ->
        AlertDialog(
            onDismissRequest = { pendingSignUpTransferAction = null },
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.testTag("auth_migrate_local_data_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Default.Backup,
                    contentDescription = null,
                    tint = Emerald700,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = Localization.tr(lang, "Transfer local data?", "Μεταφορά τοπικών δεδομένων;"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = Localization.tr(
                        lang,
                        "You have local data stored on this device. Would you like to transfer all your local data (expenses, incomes, categories, members, recurring bills, and goals) to your new cloud account?",
                        "Υπάρχουν τοπικά δεδομένα αποθηκευμένα σε αυτή τη συσκευή. Θέλετε να μεταφερθούν όλα τα τοπικά δεδομένα σας (έξοδα, έσοδα, κατηγορίες, μέλη, πάγια και στόχοι) στον νέο λογαριασμό σας στο Cloud;"
                    ),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingSignUpTransferAction = null
                        proceedSignUp(true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald700, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("auth_migrate_yes_button")
                ) {
                    Text(
                        text = Localization.tr(lang, "Yes, transfer", "Ναι, μεταφορά"),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        pendingSignUpTransferAction = null
                        proceedSignUp(false)
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("auth_migrate_no_button")
                ) {
                    Text(
                        text = Localization.tr(lang, "No, start fresh", "Όχι, νέος λογαριασμός"),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }

    // Intercept back button when on Forgot Password screen
    BackHandler(enabled = isForgotPassword) {
        isForgotPassword = false
        errorMessage = null
        resetSuccessMessage = null
    }

    // Intercept back button to return to local-first mode only when user opened Auth from Guest Mode
    BackHandler(enabled = !isForgotPassword && isGuestModeActive) {
        viewModel.dismissAuthScreen()
    }

    MyApplicationTheme(
        darkTheme = MaterialTheme.finsayColors.isDark,
        brandColorArgb = DEFAULT_APP_BRAND_COLOR_ARGB
    ) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isGuestModeActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    IconButton(
                        onClick = { viewModel.dismissAuthScreen() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("auth_back_to_guest_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = Localization.tr(lang, "Back", "Επιστροφή"),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Logo & App Name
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

            // Auth Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isForgotPassword) {
                        // ============================================
                        // Password Reset Mode (Direct Firebase Auth Email Link)
                        // ============================================
                        Surface(
                            shape = CircleShape,
                            color = Emerald100,
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = Emerald700,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = Localization.tr(lang, "Reset Password", "Επαναφορά Κωδικού"),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = Localization.tr(
                                lang,
                                "Enter your registered email address to receive a secure password reset link.",
                                "Εισάγετε το email του λογαριασμού σας για να λάβετε σύνδεσμο επαναφοράς κωδικού."
                            ),
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = 17.sp
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        if (resetSuccessMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF10B981).copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF059669),
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = resetSuccessMessage ?: "",
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF047857),
                                        lineHeight = 17.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Button(
                                onClick = {
                                    isForgotPassword = false
                                    errorMessage = null
                                    resetSuccessMessage = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Emerald700, contentColor = Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(
                                    text = Localization.tr(lang, "Back to Sign In", "Επιστροφή στη Σύνδεση"),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        } else {
                            OutlinedTextField(
                                value = email,
                                onValueChange = {
                                    email = it.filterNot { ch -> ch.isWhitespace() }
                                    errorMessage = null
                                },
                                label = { Text("Email") },
                                placeholder = { Text("example@gmail.com") },
                                leadingIcon = {
                                    Icon(Icons.Default.Email, contentDescription = null, tint = Emerald700)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reset_email_field")
                            )

                            if (errorMessage != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Error,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = errorMessage ?: "",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    errorMessage = null
                                    viewModel.sendPasswordResetEmail(
                                        email = email,
                                        onSuccess = {
                                            resetSuccessMessage = Localization.trFormat(
                                                lang,
                                                "A password reset link has been sent to %1\$s.",
                                                "Στάλθηκε σύνδεσμος επαναφοράς στο %1\$s.",
                                                email
                                            )
                                        },
                                        onError = { errorMessage = it }
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Emerald700,
                                    contentColor = Color.White
                                ),
                                enabled = !isAuthLoading && !isGoogleSigningIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("reset_submit_button")
                            ) {
                                if (isAuthLoading) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        text = Localization.tr(lang, "Send Reset Email", "Αποστολή Email Επαναφοράς"),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        if (resetSuccessMessage == null) {
                            Spacer(modifier = Modifier.height(12.dp))

                            TextButton(
                                onClick = {
                                    isForgotPassword = false
                                    errorMessage = null
                                    resetSuccessMessage = null
                                },
                                modifier = Modifier.testTag("back_to_login_button")
                            ) {
                                Text(
                                    text = "← ${Localization.tr(lang, "Back to Sign In", "Επιστροφή στη Σύνδεση")}",
                                    color = Emerald700,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        // ============================================
                        // Normal Sign In / Sign Up Mode
                        // ============================================

                        // Segmented Tab: Sign In / Sign Up
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (!isSignUp) Emerald700 else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clickable(enabled = !isAuthLoading && !isGoogleSigningIn) {
                                        isSignUp = false
                                        errorMessage = null
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = Localization.tr(lang, "Sign In", "Σύνδεση"),
                                        fontSize = 14.sp,
                                        fontWeight = if (!isSignUp) FontWeight.Bold else FontWeight.Medium,
                                        color = if (!isSignUp) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSignUp) Emerald700 else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clickable(enabled = !isAuthLoading && !isGoogleSigningIn) {
                                        isSignUp = true
                                        errorMessage = null
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = Localization.tr(lang, "Sign Up", "Εγγραφή"),
                                        fontSize = 14.sp,
                                        fontWeight = if (isSignUp) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSignUp) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Google Sign-In / Sign-Up Button
                        OutlinedButton(
                            onClick = {
                                errorMessage = null
                                if (isSignUp) {
                                    viewModel.checkHasLocalGuestData { hasLocalData ->
                                        if (hasLocalData) {
                                            pendingSignUpTransferAction = { shouldTransfer ->
                                                launchGoogleAuth(transferLocalData = shouldTransfer)
                                            }
                                        } else {
                                            launchGoogleAuth(transferLocalData = false)
                                        }
                                    }
                                } else {
                                    launchGoogleAuth(transferLocalData = false)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("google_auth_button"),
                            enabled = !isGoogleSigningIn && !isAuthLoading
                        ) {
                            if (isGoogleSigningIn) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_google_logo),
                                        contentDescription = "Google",
                                        tint = Emerald700,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = if (isSignUp) {
                                            Localization.tr(lang, "Sign up with Google", "Εγγραφή με Google")
                                        } else {
                                            Localization.tr(lang, "Sign in with Google", "Σύνδεση με Google")
                                        },
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Divider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "  ${Localization.tr(lang, "or with Email", "ή με Email")}  ",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Form Fields
                        if (isSignUp) {
                            // 1. Email (email type)
                            OutlinedTextField(
                                value = email,
                                onValueChange = {
                                    email = it.filterNot { ch -> ch.isWhitespace() }
                                    errorMessage = null
                                },
                                label = { Text("Email *") },
                                placeholder = { Text("example@gmail.com") },
                                leadingIcon = {
                                    Icon(Icons.Default.Email, contentDescription = null, tint = Emerald700)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_email_field")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // 2. Κωδικός Πρόσβασης (κρυφός)
                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    errorMessage = null
                                },
                                label = { Text("${Localization.tr(lang, "Password", "Κωδικός Πρόσβασης")} *") },
                                placeholder = { Text(Localization.tr(lang, "At least 6 characters", "Τουλάχιστον 6 χαρακτήρες")) },
                                leadingIcon = {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = Emerald700)
                                },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            contentDescription = Localization.tr(lang, "Show password", "Εμφάνιση κωδικού")
                                        )
                                    }
                                },
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_password_field")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // 3. Όνομα (κείμενο)
                            OutlinedTextField(
                                value = firstName,
                                onValueChange = {
                                    firstName = it
                                    errorMessage = null
                                },
                                label = { Text("${Localization.tr(lang, "First Name", "Όνομα")} *") },
                                placeholder = { Text(Localization.tr(lang, "e.g. John", "π.χ. Μάριος")) },
                                leadingIcon = {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = Emerald700)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_first_name_field")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // 4. Επίθετο (κείμενο)
                            OutlinedTextField(
                                value = lastName,
                                onValueChange = {
                                    lastName = it
                                    errorMessage = null
                                },
                                label = { Text("${Localization.tr(lang, "Last Name", "Επίθετο")} *") },
                                placeholder = { Text(Localization.tr(lang, "e.g. Doe", "π.χ. Παπαδόπουλος")) },
                                leadingIcon = {
                                    Icon(Icons.Default.Badge, contentDescription = null, tint = Emerald700)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_last_name_field")
                            )
                        } else {
                            // Sign In Mode: Email & Password
                            OutlinedTextField(
                                value = email,
                                onValueChange = {
                                    email = it.filterNot { ch -> ch.isWhitespace() }
                                    errorMessage = null
                                },
                                label = { Text("Email *") },
                                placeholder = { Text("example@gmail.com") },
                                leadingIcon = {
                                    Icon(Icons.Default.Email, contentDescription = null, tint = Emerald700)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_email_field")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    errorMessage = null
                                },
                                label = { Text("${Localization.tr(lang, "Password", "Κωδικός Πρόσβασης")} *") },
                                placeholder = { Text(Localization.tr(lang, "At least 6 characters", "Τουλάχιστον 6 χαρακτήρες")) },
                                leadingIcon = {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = Emerald700)
                                },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            contentDescription = Localization.tr(lang, "Show password", "Εμφάνιση κωδικού")
                                        )
                                    }
                                },
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_password_field")
                            )
                        }

                        // Error message
                        if (errorMessage != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Error,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = errorMessage ?: "",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Primary Submit Button
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                errorMessage = null
                                if (isSignUp) {
                                    val cleanEmail = email.trim().lowercase()
                                    if (firstName.isBlank() || lastName.isBlank()) {
                                        errorMessage = Localization.tr(
                                            lang,
                                            "Please enter First Name and Last Name",
                                            "Παρακαλώ συμπληρώστε Όνομα και Επίθετο"
                                        )
                                        return@Button
                                    }
                                    if (cleanEmail.isBlank() || password.isBlank()) {
                                        errorMessage = Localization.tr(
                                            lang,
                                            "Please enter email and password",
                                            "Παρακαλώ συμπληρώστε email και κωδικό πρόσβασης"
                                        )
                                        return@Button
                                    }
                                    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
                                        errorMessage = Localization.tr(
                                            lang,
                                            "Invalid email address format",
                                            "Μη έγκυρη μορφή email"
                                        )
                                        return@Button
                                    }
                                    if (password.length < 6) {
                                        errorMessage = Localization.tr(
                                            lang,
                                            "Password must be at least 6 characters",
                                            "Ο κωδικός πρέπει να έχει τουλάχιστον 6 χαρακτήρες"
                                        )
                                        return@Button
                                    }
                                    val performEmailSignUp: (Boolean) -> Unit = { shouldTransfer ->
                                        viewModel.signUpWithEmail(
                                            firstName = firstName,
                                            lastName = lastName,
                                            birthDate = "",
                                            phoneNumber = "",
                                            occupation = "",
                                            city = "",
                                            email = email,
                                            pass = password,
                                            transferLocalData = shouldTransfer,
                                            onSuccess = {},
                                            onError = { errorMessage = it }
                                        )
                                    }
                                    viewModel.checkHasLocalGuestData { hasLocalData ->
                                        if (hasLocalData) {
                                            pendingSignUpTransferAction = performEmailSignUp
                                        } else {
                                            performEmailSignUp(false)
                                        }
                                    }
                                } else {
                                    viewModel.signInWithEmail(
                                        email = email,
                                        pass = password,
                                        onSuccess = {},
                                        onError = { errorMessage = it }
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald700,
                                contentColor = Color.White
                            ),
                            enabled = !isAuthLoading && !isGoogleSigningIn,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("auth_submit_button")
                        ) {
                            if (isAuthLoading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = if (isSignUp) {
                                        Localization.tr(lang, "Create Account", "Δημιουργία Λογαριασμού")
                                    } else {
                                        Localization.tr(lang, "Sign In", "Σύνδεση")
                                    },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        // Requirement 4: Subtle "Forgot Password" link directly below main Sign In button
                        if (!isSignUp) {
                            Spacer(modifier = Modifier.height(12.dp))
                            TextButton(
                                onClick = {
                                    isForgotPassword = true
                                    errorMessage = null
                                    resetSuccessMessage = null
                                },
                                modifier = Modifier.testTag("forgot_password_button")
                            ) {
                                Text(
                                    text = Localization.tr(lang, "Forgot password?", "Ξεχάσατε τον κωδικό πρόσβασης;"),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Emerald700
                                )
                            }
                        }
                    }
                }
            }

            if (!isForgotPassword) {
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedButton(
                    onClick = { viewModel.enterLocalGuestMode() },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, Emerald700.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Emerald700.copy(alpha = 0.06f),
                        contentColor = Emerald700
                    ),
                    enabled = !isAuthLoading && !isGoogleSigningIn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("auth_continue_guest_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Smartphone,
                        contentDescription = null,
                        tint = Emerald700,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = Localization.tr(lang, "Continue without account", "Συνέχεια χωρίς λογαριασμό"),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Emerald700,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = Localization.tr(
                        lang,
                        "Local storage on this device · Sign in anytime",
                        "Τοπική αποθήκευση στη συσκευή · Σύνδεση όποτε θέλετε"
                    ),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Language Selector supporting all 10 languages cleanly
            com.example.ui.components.LanguageSelectorPill(
                currentLanguageCode = appLanguage,
                onSelectLanguage = { viewModel.setAppLanguage(it) },
                modifier = Modifier
                    .widthIn(min = 210.dp, max = 300.dp)
                    .testTag("auth_language_selector")
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
    }
}
