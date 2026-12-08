package com.example.ui.components

import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.model.UserProfile
import com.example.ui.theme.Amber700
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald700
import com.example.util.ImageUtils
import com.example.util.Localization
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun UserProfileDialog(
    currentUser: FirebaseUser?,
    userProfile: UserProfile?,
    isPro: Boolean = false,
    expenseCount: Int,
    totalSpent: Double,
    currencySymbol: String,
    appLanguage: String = "EL",
    onSaveDisplayName: (String) -> Unit,
    onSaveFullProfile: (firstName: String, lastName: String, birthDate: String, phone: String, occupation: String, city: String) -> Unit = { _, _, _, _, _, _ -> },
    onUpdateProfilePhoto: (String) -> Unit = {},
    onShowPremiumPaywall: () -> Unit,
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit = {},
    onDeleteAccountWithPassword: ((password: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit)? = null,
    onDeleteAccountWithGoogleToken: ((idToken: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isGuest = currentUser == null
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val lang = Localization.Language.fromCode(appLanguage)
    var isEditingProfile by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteReauthDialog by remember { mutableStateOf(false) }
    var deletePasswordInput by remember { mutableStateOf("") }
    var deletePasswordVisible by remember { mutableStateOf(false) }
    var deleteReauthLoading by remember { mutableStateOf(false) }
    var deleteReauthError by remember { mutableStateOf<String?>(null) }
    val hasPasswordProvider = remember(currentUser) {
        currentUser?.providerData?.any { it.providerId == EmailAuthProvider.PROVIDER_ID } == true
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val base64 = ImageUtils.uriToCompressedBase64(context, uri)
            if (base64 != null) {
                onUpdateProfilePhoto(base64)
            }
        }
    }

    // Editable fields initialized from current user profile
    var editedFirstName by remember {
        mutableStateOf(
            userProfile?.firstName?.ifBlank { null }
                ?: userProfile?.displayName?.split(" ")?.firstOrNull() ?: ""
        )
    }
    var editedLastName by remember {
        mutableStateOf(
            userProfile?.lastName?.ifBlank { null }
                ?: userProfile?.displayName?.split(" ")?.drop(1)?.joinToString(" ") ?: ""
        )
    }
    var editedBirthDate by remember {
        mutableStateOf(userProfile?.birthDate ?: "")
    }
    var editedPhone by remember {
        mutableStateOf(userProfile?.phoneNumber ?: "")
    }
    var editedOccupation by remember {
        mutableStateOf(userProfile?.occupation ?: "")
    }
    var editedCity by remember {
        mutableStateOf(userProfile?.city ?: "")
    }

    // Day / Month / Year sub-states for effortless, glitch-free date editing without sticky numbers
    val initialBirthParts = (userProfile?.birthDate ?: "").split("/").map { it.trim() }
    var birthDayText by remember {
        mutableStateOf(if (initialBirthParts.isNotEmpty() && initialBirthParts[0].isNotBlank()) initialBirthParts[0] else "")
    }
    var birthMonthText by remember {
        mutableStateOf(if (initialBirthParts.size > 1 && initialBirthParts[1].isNotBlank()) initialBirthParts[1] else "")
    }
    var birthYearText by remember {
        mutableStateOf(if (initialBirthParts.size > 2 && initialBirthParts[2].isNotBlank()) initialBirthParts[2] else "")
    }

    var showDatePickerDialog by remember { mutableStateOf(false) }

    // Sync whenever incoming userProfile updates from database or cache (when not actively editing)
    LaunchedEffect(userProfile) {
        if (!isEditingProfile && userProfile != null) {
            val derivedFirst = userProfile.firstName.ifBlank {
                userProfile.displayName.split(" ").firstOrNull() ?: ""
            }
            val derivedLast = userProfile.lastName.ifBlank {
                val parts = userProfile.displayName.split(" ")
                if (parts.size > 1) parts.drop(1).joinToString(" ") else ""
            }
            if (userProfile.firstName.isNotBlank() || editedFirstName.isBlank()) {
                editedFirstName = derivedFirst
            }
            if (userProfile.lastName.isNotBlank() || editedLastName.isBlank()) {
                editedLastName = derivedLast
            }
            if (userProfile.birthDate.isNotBlank() || editedBirthDate.isBlank()) {
                editedBirthDate = userProfile.birthDate
                val parts = userProfile.birthDate.split("/").map { it.trim() }
                birthDayText = parts.getOrNull(0)?.filter { it.isDigit() }?.take(2).orEmpty()
                birthMonthText = parts.getOrNull(1)?.filter { it.isDigit() }?.take(2).orEmpty()
                birthYearText = parts.getOrNull(2)?.filter { it.isDigit() }?.take(4).orEmpty()
            }
            if (userProfile.phoneNumber.isNotBlank() || editedPhone.isBlank()) {
                editedPhone = userProfile.phoneNumber
            }
            if (userProfile.occupation.isNotBlank() || editedOccupation.isBlank()) {
                editedOccupation = userProfile.occupation
            }
            if (userProfile.city.isNotBlank() || editedCity.isBlank()) {
                editedCity = userProfile.city
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("user_profile_dialog")
    ) {
        // Page Header Card (matching Categories/Members screens)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("user_profile_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = Localization.tr(lang, "Back", "Επιστροφή"),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Emerald700.copy(alpha = 0.12f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isEditingProfile) Icons.Default.Edit else Icons.Default.Person,
                            contentDescription = null,
                            tint = Emerald700,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEditingProfile) {
                            Localization.tr(lang, "Edit Profile", "Επεξεργασία Προφίλ")
                        } else {
                            Localization.myProfile(lang)
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val headerEmail = currentUser?.email ?: (userProfile?.email ?: "")
                    if (headerEmail.isNotBlank()) {
                        Text(
                            text = headerEmail,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Scrollable Body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
                    // 1. User Identity & Avatar Card
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .then(
                                            if (!isGuest) {
                                                Modifier.clickable {
                                                    photoPickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    UserAvatar(
                                        photoUrl = userProfile?.photoUrl?.ifBlank { null } ?: currentUser?.photoUrl?.toString(),
                                        displayName = editedFirstName.ifBlank { userProfile?.displayName },
                                        modifier = Modifier.fillMaxSize(),
                                        fontSize = 24.sp
                                    )
                                    if (!isGuest) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Emerald700,
                                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                                            modifier = Modifier
                                                .size(24.dp)
                                                .align(Alignment.BottomEnd)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.PhotoCamera,
                                                    contentDescription = Localization.tr(lang, "Change photo", "Αλλαγή φωτογραφίας"),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    val displayedName = if (editedFirstName.isNotBlank() || editedLastName.isNotBlank()) {
                                        "$editedFirstName $editedLastName".trim()
                                    } else {
                                        userProfile?.displayName?.ifBlank { null } ?: Localization.finsayUser(lang)
                                    }

                                    Text(
                                        text = displayedName,
                                        fontSize = 17.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isPro) {
                                            Localization.tr(lang, "Finsay Pro Member ★", "Finsay Pro Member ★")
                                        } else {
                                            Localization.tr(lang, "Finsay Free Account", "Finsay Free Account")
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isPro) MaterialTheme.colorScheme.onSurfaceVariant else Emerald700
                                    )
                                }
                            }

                            if (!isGuest) {
                                Spacer(modifier = Modifier.height(12.dp))

                                // Avatar Action Buttons
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Emerald700.copy(alpha = 0.12f),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PhotoCamera,
                                                contentDescription = null,
                                                tint = Emerald700,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = Localization.tr(lang, "Change Avatar", "Αλλαγή Avatar"),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Emerald700
                                            )
                                        }
                                    }

                                    if (currentUser?.photoUrl != null && userProfile?.photoUrl != currentUser.photoUrl.toString()) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                            modifier = Modifier.clickable {
                                                onUpdateProfilePhoto(currentUser.photoUrl.toString())
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Sync,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Google",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }

                                    if (userProfile?.photoUrl?.isNotBlank() == true) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                                            modifier = Modifier.clickable {
                                                onUpdateProfilePhoto("")
                                            }
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = Localization.tr(lang, "Remove avatar", "Αφαίρεση avatar"),
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Personal Information Section (View Mode vs Spacious Edit Mode)
                    if (!isGuest) {
                    AnimatedContent(
                        targetState = isEditingProfile,
                        transitionSpec = {
                            fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                        },
                        label = "profileEditModeTransition"
                    ) { editing ->
                        if (editing) {
                        // ==========================================
                        // EDIT MODE: Beautiful, spacious full-width form
                        // ==========================================
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, Emerald700.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = Localization.tr(lang, "Personal Information", "Προσωπικά Στοιχεία"),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Emerald700.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = Localization.tr(lang, "EDITING", "ΕΠΕΞΕΡΓΑΣΙΑ"),
                                            color = Emerald700,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                // 1. First Name
                                OutlinedTextField(
                                    value = editedFirstName,
                                    onValueChange = { editedFirstName = it },
                                    label = { Text(Localization.tr(lang, "First Name", "Όνομα")) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = Emerald700, modifier = Modifier.size(20.dp))
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Emerald700,
                                        focusedLabelColor = Emerald700,
                                        cursorColor = Emerald700
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // 2. Last Name
                                OutlinedTextField(
                                    value = editedLastName,
                                    onValueChange = { editedLastName = it },
                                    label = { Text(Localization.tr(lang, "Last Name", "Επίθετο")) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Badge, contentDescription = null, tint = Emerald700, modifier = Modifier.size(20.dp))
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Emerald700,
                                        focusedLabelColor = Emerald700,
                                        cursorColor = Emerald700
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // 3. Date of Birth (3 independent, glitch-free number fields with zero sticky numbers!)
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.CalendarMonth,
                                                contentDescription = null,
                                                tint = Emerald700,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = Localization.tr(lang, "Date of Birth (DD / MM / YYYY)", "Ημερομηνία Γέννησης (ΗΗ / ΜΜ / ΕΕΕΕ)"),
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }

                                        IconButton(
                                            onClick = { showDatePickerDialog = true },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "Open Picker Dialog",
                                                tint = Emerald700,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // Day
                                        OutlinedTextField(
                                            value = birthDayText,
                                            onValueChange = { input ->
                                                birthDayText = input.filter { it.isDigit() }.take(2)
                                                val dStr = if (birthDayText.isNotBlank()) birthDayText.padStart(2, '0') else ""
                                                val mStr = if (birthMonthText.isNotBlank()) birthMonthText.padStart(2, '0') else ""
                                                editedBirthDate = if (dStr.isNotBlank() || mStr.isNotBlank() || birthYearText.isNotBlank()) {
                                                    "$dStr/$mStr/$birthYearText"
                                                } else ""
                                            },
                                            label = { Text(Localization.tr(lang, "Day", "Ημέρα"), fontSize = 11.5.sp) },
                                            placeholder = { Text(Localization.tr(lang, "DD", "ΗΗ"), fontSize = 12.sp) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = Emerald700,
                                                focusedLabelColor = Emerald700,
                                                cursorColor = Emerald700
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )

                                        // Month
                                        OutlinedTextField(
                                            value = birthMonthText,
                                            onValueChange = { input ->
                                                birthMonthText = input.filter { it.isDigit() }.take(2)
                                                val dStr = if (birthDayText.isNotBlank()) birthDayText.padStart(2, '0') else ""
                                                val mStr = if (birthMonthText.isNotBlank()) birthMonthText.padStart(2, '0') else ""
                                                editedBirthDate = if (dStr.isNotBlank() || mStr.isNotBlank() || birthYearText.isNotBlank()) {
                                                    "$dStr/$mStr/$birthYearText"
                                                } else ""
                                            },
                                            label = { Text(Localization.tr(lang, "Month", "Μήνας"), fontSize = 11.5.sp) },
                                            placeholder = { Text(Localization.tr(lang, "MM", "ΜΜ"), fontSize = 12.sp) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = Emerald700,
                                                focusedLabelColor = Emerald700,
                                                cursorColor = Emerald700
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )

                                        // Year
                                        OutlinedTextField(
                                            value = birthYearText,
                                            onValueChange = { input ->
                                                birthYearText = input.filter { it.isDigit() }.take(4)
                                                val dStr = if (birthDayText.isNotBlank()) birthDayText.padStart(2, '0') else ""
                                                val mStr = if (birthMonthText.isNotBlank()) birthMonthText.padStart(2, '0') else ""
                                                editedBirthDate = if (dStr.isNotBlank() || mStr.isNotBlank() || birthYearText.isNotBlank()) {
                                                    "$dStr/$mStr/$birthYearText"
                                                } else ""
                                            },
                                            label = { Text(Localization.tr(lang, "Year", "Έτος"), fontSize = 11.5.sp) },
                                            placeholder = { Text(Localization.tr(lang, "YYYY", "ΕΕΕΕ"), fontSize = 12.sp) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = Emerald700,
                                                focusedLabelColor = Emerald700,
                                                cursorColor = Emerald700
                                            ),
                                            modifier = Modifier.weight(1.3f)
                                        )
                                    }
                                }

                                // 4. Mobile Phone
                                OutlinedTextField(
                                    value = editedPhone,
                                    onValueChange = { editedPhone = it },
                                    label = { Text(Localization.tr(lang, "Mobile Phone", "Κινητό Τηλέφωνο")) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Phone, contentDescription = null, tint = Emerald700, modifier = Modifier.size(20.dp))
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Emerald700,
                                        focusedLabelColor = Emerald700,
                                        cursorColor = Emerald700
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // 5. Occupation
                                OutlinedTextField(
                                    value = editedOccupation,
                                    onValueChange = { editedOccupation = it },
                                    label = { Text(Localization.tr(lang, "Occupation", "Επάγγελμα")) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Work, contentDescription = null, tint = Emerald700, modifier = Modifier.size(20.dp))
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Emerald700,
                                        focusedLabelColor = Emerald700,
                                        cursorColor = Emerald700
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // 6. City
                                OutlinedTextField(
                                    value = editedCity,
                                    onValueChange = { editedCity = it },
                                    label = { Text(Localization.tr(lang, "City", "Πόλη")) },
                                    leadingIcon = {
                                        Icon(Icons.Default.LocationCity, contentDescription = null, tint = Emerald700, modifier = Modifier.size(20.dp))
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Emerald700,
                                        focusedLabelColor = Emerald700,
                                        cursorColor = Emerald700
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                // Action Buttons: Cancel & Save Changes
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            // Revert inputs to current profile
                                            userProfile?.let {
                                                editedFirstName = it.firstName
                                                editedLastName = it.lastName
                                                editedBirthDate = it.birthDate
                                                editedPhone = it.phoneNumber
                                                editedOccupation = it.occupation
                                                editedCity = it.city
                                                val parts = it.birthDate.split("/").map { p -> p.trim() }
                                                birthDayText = parts.getOrNull(0)?.filter { c -> c.isDigit() }?.take(2).orEmpty()
                                                birthMonthText = parts.getOrNull(1)?.filter { c -> c.isDigit() }?.take(2).orEmpty()
                                                birthYearText = parts.getOrNull(2)?.filter { c -> c.isDigit() }?.take(4).orEmpty()
                                            }
                                            isEditingProfile = false
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Text(
                                            text = Localization.cancel(lang),
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.5.sp
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            val dStr = if (birthDayText.isNotBlank()) birthDayText.padStart(2, '0') else ""
                                            val mStr = if (birthMonthText.isNotBlank()) birthMonthText.padStart(2, '0') else ""
                                            val finalDate = if (dStr.isNotBlank() || mStr.isNotBlank() || birthYearText.isNotBlank()) {
                                                "$dStr/$mStr/$birthYearText"
                                            } else {
                                                editedBirthDate
                                            }

                                            val fullName = "$editedFirstName $editedLastName".trim()
                                            editedBirthDate = finalDate
                                            onSaveFullProfile(
                                                editedFirstName,
                                                editedLastName,
                                                finalDate,
                                                editedPhone,
                                                editedOccupation,
                                                editedCity
                                            )
                                            isEditingProfile = false
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Emerald700),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = Localization.save(lang),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // ==========================================
                        // VIEW MODE: Clean, elegant list layout
                        // ==========================================
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = Localization.tr(lang, "Personal Information", "Προσωπικά Στοιχεία"),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Emerald700.copy(alpha = 0.12f),
                                        modifier = Modifier.clickable { isEditingProfile = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = null,
                                                tint = Emerald700,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = Localization.edit(lang),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Emerald700
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // Information Rows - beautifully structured without squishing
                                val notSetLabel = Localization.tr(lang, "Not set", "Δεν έχει οριστεί")
                                val resolvedFullName = if (editedFirstName.isNotBlank() || editedLastName.isNotBlank()) {
                                    "$editedFirstName $editedLastName".trim()
                                } else {
                                    userProfile?.displayName?.ifBlank { null }.orEmpty()
                                }
                                val resolvedBirthDate = userProfile?.birthDate?.ifBlank { null } ?: editedBirthDate
                                val resolvedPhone = userProfile?.phoneNumber?.ifBlank { null } ?: editedPhone
                                val resolvedOccupation = userProfile?.occupation?.ifBlank { null } ?: editedOccupation
                                val resolvedCity = userProfile?.city?.ifBlank { null } ?: editedCity
                                val resolvedEmail = currentUser?.email ?: userProfile?.email.orEmpty()

                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ProfileInfoRow(
                                        icon = Icons.Default.Person,
                                        label = Localization.tr(lang, "Full Name", "Ονοματεπώνυμο"),
                                        value = resolvedFullName.ifBlank { notSetLabel },
                                        isUnset = resolvedFullName.isBlank()
                                    )

                                    ProfileInfoRow(
                                        icon = Icons.Default.CalendarMonth,
                                        label = Localization.tr(lang, "Date of Birth", "Ημερομηνία Γέννησης"),
                                        value = resolvedBirthDate.ifBlank { notSetLabel },
                                        isUnset = resolvedBirthDate.isBlank()
                                    )

                                    ProfileInfoRow(
                                        icon = Icons.Default.Phone,
                                        label = Localization.tr(lang, "Mobile Phone", "Κινητό Τηλέφωνο"),
                                        value = resolvedPhone.ifBlank { notSetLabel },
                                        isUnset = resolvedPhone.isBlank()
                                    )

                                    ProfileInfoRow(
                                        icon = Icons.Default.Work,
                                        label = Localization.tr(lang, "Occupation", "Επάγγελμα"),
                                        value = resolvedOccupation.ifBlank { notSetLabel },
                                        isUnset = resolvedOccupation.isBlank()
                                    )

                                    ProfileInfoRow(
                                        icon = Icons.Default.LocationCity,
                                        label = Localization.tr(lang, "City", "Πόλη"),
                                        value = resolvedCity.ifBlank { notSetLabel },
                                        isUnset = resolvedCity.isBlank()
                                    )

                                    ProfileInfoRow(
                                        icon = Icons.Default.Email,
                                        label = Localization.tr(lang, "Account Email", "Email Λογαριασμού"),
                                        value = resolvedEmail.ifBlank { notSetLabel },
                                        isUnset = resolvedEmail.isBlank()
                                    )
                                }
                            }
                        }
                        }
                    }
                    }

                    // 3. Plan / Subscription Card (highlighted only for non-Pro users)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isPro) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else Amber700.copy(alpha = 0.12f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isPro) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f) else Amber700.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = (if (isPro) MaterialTheme.colorScheme.outline else Amber700).copy(alpha = 0.15f),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Star,
                                                contentDescription = null,
                                                tint = if (isPro) MaterialTheme.colorScheme.onSurfaceVariant else Amber700,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = if (isPro) "Finsay Pro" else Localization.freePlan(lang),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (isPro)
                                                Localization.tr(lang, "Unlimited households & members", "Απεριόριστα εξοδολόγια & μέλη")
                                            else
                                                Localization.activeHouseholdCount(lang, 1),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (isPro) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = Localization.tr(lang, "ACTIVE", "ΕΝΕΡΓΟ"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            if (!isPro) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        onShowPremiumPaywall()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Amber700),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("profile_upgrade_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = Localization.upgradeToPro(lang),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // 4. Stats Snapshot
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = Localization.transactionsLabel(lang),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "$expenseCount",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = Localization.totalExpensesLabel(lang),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = String.format(java.util.Locale.US, "%.2f %s", totalSpent, currencySymbol),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Emerald700
                                )
                            }
                        }
                    }

                    // 5. Primary Account Action (Sign In for Guest Mode, Sign Out for Signed-In Account)
                    if (isGuest) {
                        Button(
                            onClick = {
                                onDismiss()
                                onSignIn()
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald700,
                                contentColor = Color.White
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_dialog_signin_button")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Sync,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Localization.tr(lang, "Sign In / Sign Up", "Σύνδεση / Εγγραφή"),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = Color.White
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = {
                                onDismiss()
                                onSignOut()
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald700,
                                contentColor = Color.White
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_dialog_signout_button")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Localization.signOutAccount(lang),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = Color.White
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // 7. Delete Account & Cloud Data (Subtle low-emphasis destructive action)
                        TextButton(
                            onClick = { showDeleteConfirmDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error.copy(alpha = 0.72f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_delete_account_btn")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.72f),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = Localization.deleteAccountButton(lang),
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                }
    }

    // Step 1: Delete Account Confirmation Dialog
    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = {
                Text(
                    text = Localization.deleteAccountConfirmTitle(lang),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = Localization.deleteAccountConfirmMsg(lang),
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        deletePasswordInput = ""
                        deletePasswordVisible = false
                        deleteReauthError = null
                        deleteReauthLoading = false
                        if ((hasPasswordProvider && onDeleteAccountWithPassword != null) ||
                            (!hasPasswordProvider && onDeleteAccountWithGoogleToken != null)
                        ) {
                            showDeleteReauthDialog = true
                        } else {
                            onDismiss()
                            onDeleteAccount()
                        }
                    },
                    modifier = Modifier.testTag("delete_account_step1_confirm_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(
                        text = Localization.tr(lang, "Continue", "Συνέχεια"),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(text = Localization.cancel(lang))
                }
            }
        )
    }

    // Step 2: Security Re-Authentication Dialog before permanent deletion
    if (showDeleteReauthDialog) {
        Dialog(
            onDismissRequest = {
                if (!deleteReauthLoading) {
                    showDeleteReauthDialog = false
                    deletePasswordInput = ""
                    deleteReauthError = null
                }
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp)
                    .widthIn(max = 440.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = if (hasPasswordProvider) {
                                Localization.tr(lang, "Confirm Your Password", "Επιβεβαίωση Κωδικού")
                            } else {
                                Localization.tr(lang, "Verify Your Account", "Επαλήθευση Λογαριασμού")
                            },
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = if (hasPasswordProvider) {
                            Localization.tr(
                                lang,
                                "For your security, please enter your account password to permanently delete your account and all associated data.",
                                "Για λόγους ασφαλείας, πληκτρολογήστε τον κωδικό πρόσβασής σας για να ολοκληρωθεί η οριστική διαγραφή του λογαριασμού και των δεδομένων σας."
                            )
                        } else {
                            Localization.tr(
                                lang,
                                "For your security, please confirm your Google account identity before your account and all data are permanently deleted.",
                                "Για λόγους ασφαλείας, επιβεβαιώστε την ταυτότητα του λογαριασμού σας Google πριν διαγραφούν οριστικά ο λογαριασμός και τα δεδομένα σας."
                            )
                        },
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (hasPasswordProvider) {
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedTextField(
                            value = deletePasswordInput,
                            onValueChange = {
                                deletePasswordInput = it
                                deleteReauthError = null
                            },
                            enabled = !deleteReauthLoading,
                            label = { Text(Localization.tr(lang, "Account Password", "Κωδικός Πρόσβασης")) },
                            singleLine = true,
                            visualTransformation = if (deletePasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Password
                            ),
                            trailingIcon = {
                                IconButton(
                                    onClick = { deletePasswordVisible = !deletePasswordVisible },
                                    enabled = !deleteReauthLoading
                                ) {
                                    Icon(
                                        imageVector = if (deletePasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = Localization.tr(lang, "Toggle password visibility", "Εμφάνιση ή απόκρυψη κωδικού")
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.error,
                                focusedLabelColor = MaterialTheme.colorScheme.error,
                                cursorColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("delete_account_password_input")
                        )
                    }

                    if (!deleteReauthError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = deleteReauthError.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                showDeleteReauthDialog = false
                                deletePasswordInput = ""
                                deleteReauthError = null
                            },
                            enabled = !deleteReauthLoading
                        ) {
                            Text(text = Localization.cancel(lang))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (hasPasswordProvider && onDeleteAccountWithPassword != null) {
                                    if (deletePasswordInput.isBlank()) {
                                        deleteReauthError = Localization.tr(
                                            lang,
                                            "Please enter your password.",
                                            "Παρακαλούμε πληκτρολογήστε τον κωδικό σας."
                                        )
                                        return@Button
                                    }
                                    deleteReauthLoading = true
                                    deleteReauthError = null
                                    onDeleteAccountWithPassword(
                                        deletePasswordInput,
                                        {
                                            deleteReauthLoading = false
                                            showDeleteReauthDialog = false
                                            deletePasswordInput = ""
                                            onDismiss()
                                        },
                                        { errMsg ->
                                            deleteReauthLoading = false
                                            deleteReauthError = errMsg
                                        }
                                    )
                                } else if (onDeleteAccountWithGoogleToken != null) {
                                    val serverClientId = try {
                                        context.getString(R.string.default_web_client_id)
                                    } catch (_: Exception) {
                                        deleteReauthError = Localization.tr(
                                            lang,
                                            "Google verification configuration missing.",
                                            "Λείπει η ρύθμιση επαλήθευσης Google."
                                        )
                                        return@Button
                                    }
                                    deleteReauthLoading = true
                                    deleteReauthError = null
                                    val credentialManager = CredentialManager.create(context)
                                    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = serverClientId).build()
                                    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
                                    coroutineScope.launch {
                                        try {
                                            val activity = context as? Activity
                                                ?: throw IllegalStateException("Activity context unavailable")
                                            val result = credentialManager.getCredential(activity, request)
                                            val cred = result.credential
                                            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                                                onDeleteAccountWithGoogleToken(
                                                    idToken,
                                                    {
                                                        deleteReauthLoading = false
                                                        showDeleteReauthDialog = false
                                                        onDismiss()
                                                    },
                                                    { errMsg ->
                                                        deleteReauthLoading = false
                                                        deleteReauthError = errMsg
                                                    }
                                                )
                                            } else {
                                                deleteReauthLoading = false
                                                deleteReauthError = Localization.tr(lang, "Invalid Google credential.", "Μη έγκυρο διαπιστευτήριο Google.")
                                            }
                                        } catch (_: GetCredentialCancellationException) {
                                            deleteReauthLoading = false
                                        } catch (e: Exception) {
                                            deleteReauthLoading = false
                                            val reason = e.localizedMessage ?: Localization.tr(lang, "please try again", "δοκιμάστε ξανά")
                                            deleteReauthError = Localization.trFormat(
                                                lang,
                                                "Google verification failed: %1\$s",
                                                "Η επαλήθευση Google απέτυχε: %1\$s",
                                                reason
                                            )
                                        }
                                    }
                                }
                            },
                            enabled = !deleteReauthLoading,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.testTag("delete_account_password_confirm_btn")
                        ) {
                            if (deleteReauthLoading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = if (hasPasswordProvider) {
                                        Localization.tr(lang, "Delete Forever", "Οριστική Διαγραφή")
                                    } else {
                                        Localization.tr(lang, "Verify & Delete", "Επαλήθευση & Διαγραφή")
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Date Picker Dialog for Profile Edit (with full backspace/delete support and zero stickiness)
    if (showDatePickerDialog) {
        val calendar = Calendar.getInstance()
        val currentYear = calendar.get(Calendar.YEAR)

        var dialogDayText by remember(showDatePickerDialog) {
            mutableStateOf(birthDayText)
        }
        var dialogMonthText by remember(showDatePickerDialog) {
            mutableStateOf(birthMonthText)
        }
        var dialogYearText by remember(showDatePickerDialog) {
            mutableStateOf(birthYearText)
        }

        Dialog(
            onDismissRequest = { showDatePickerDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp)
                    .widthIn(max = 440.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Emerald100,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = Emerald700, modifier = Modifier.size(22.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = Localization.tr(lang, "Select Date of Birth", "Επιλογή Ημερομηνίας Γέννησης"),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = dialogDayText,
                            onValueChange = { input ->
                                dialogDayText = input.filter { it.isDigit() }.take(2)
                            },
                            label = { Text(Localization.tr(lang, "Day", "Ημέρα")) },
                            placeholder = { Text(Localization.tr(lang, "DD", "ΗΗ")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = dialogMonthText,
                            onValueChange = { input ->
                                dialogMonthText = input.filter { it.isDigit() }.take(2)
                            },
                            label = { Text(Localization.tr(lang, "Month", "Μήνας")) },
                            placeholder = { Text(Localization.tr(lang, "MM", "ΜΜ")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = dialogYearText,
                            onValueChange = { input ->
                                dialogYearText = input.filter { it.isDigit() }.take(4)
                            },
                            label = { Text(Localization.tr(lang, "Year", "Έτος")) },
                            placeholder = { Text(Localization.tr(lang, "YYYY", "ΕΕΕΕ")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.3f)
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showDatePickerDialog = false }) {
                            Text(text = Localization.cancel(lang), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val d = dialogDayText.toIntOrNull()?.coerceIn(1, 31) ?: 1
                                val m = dialogMonthText.toIntOrNull()?.coerceIn(1, 12) ?: 1
                                val y = dialogYearText.toIntOrNull()?.coerceIn(1920, currentYear) ?: 1995
                                val dayStr = d.toString().padStart(2, '0')
                                val monthStr = m.toString().padStart(2, '0')
                                birthDayText = dayStr
                                birthMonthText = monthStr
                                birthYearText = y.toString()
                                editedBirthDate = "$dayStr/$monthStr/$y"
                                showDatePickerDialog = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald700)
                        ) {
                            Text(text = Localization.tr(lang, "Confirm", "Επιβεβαίωση"), color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Beautiful full-width detail row for View Mode.
 * Prominently presents Category on top and Value below without text wrapping, squishing, or cutting off.
 */
@Composable
private fun ProfileInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    isUnset: Boolean = false
) {

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Emerald700.copy(alpha = 0.1f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Emerald700,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label.uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Emerald700,
                    letterSpacing = 0.5.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isUnset) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
