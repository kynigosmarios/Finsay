package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Household
import com.example.data.model.UserProfile
import com.example.util.Localization
import com.google.firebase.auth.FirebaseUser

@Composable
fun BurgerMenuDrawer(
    isOpen: Boolean,
    currentUser: FirebaseUser?,
    userProfile: UserProfile?,
    isPro: Boolean = false,
    isSharedHouseholdPro: Boolean = false,
    currentHousehold: Household?,
    currentTab: Int,
    appLanguage: String = "EL",
    onLanguageChange: (String) -> Unit = {},
    onSelectTab: (Int) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenExodologio: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProInfo: (() -> Unit)? = null,
    onOpenGuide: (() -> Unit)? = null,
    onOpenReminders: (() -> Unit)? = null,
    onOpenGoals: (() -> Unit)? = null,
    onOpenLegal: (String) -> Unit = {},
    onSignIn: () -> Unit = onOpenSettings,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = Localization.Language.fromCode(appLanguage)

    BackHandler(enabled = isOpen) {
        onDismiss()
    }

    AnimatedVisibility(
        visible = isOpen,
        enter = fadeIn(animationSpec = tween(durationMillis = 220)),
        exit = fadeOut(animationSpec = tween(durationMillis = 180)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("burger_menu_drawer_scrim")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .animateEnterExit(
                        enter = slideInHorizontally(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialOffsetX = { fullWidth -> fullWidth }
                        ),
                        exit = slideOutHorizontally(
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> fullWidth }
                        )
                    )
                    .fillMaxHeight()
                    .widthIn(min = 300.dp, max = 356.dp)
                    .fillMaxWidth(0.84f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                color = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                tonalElevation = 0.dp,
                shadowElevation = 10.dp
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val drawerHeight = maxHeight
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = drawerHeight)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Minimal header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Localization.menuTitle(lang),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("burger_menu_close_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = Localization.close(lang),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Clean Profile Row
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        onDismiss()
                                        if (currentUser != null || userProfile != null) {
                                            onOpenProfile()
                                        } else {
                                            onSignIn()
                                        }
                                    }
                            ) {
                                if (currentUser != null || userProfile != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        UserAvatar(
                                            photoUrl = userProfile?.photoUrl?.ifBlank { null }
                                                ?: currentUser?.photoUrl?.toString(),
                                            displayName = userProfile?.displayName?.ifBlank { null }
                                                ?: currentUser?.displayName,
                                            modifier = Modifier.size(42.dp),
                                            fontSize = 16.sp
                                        )

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = userProfile?.displayName?.ifBlank { null }
                                                        ?: currentUser?.displayName?.ifBlank { null }
                                                        ?: Localization.finsayUser(lang),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (isPro) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                                        modifier = Modifier.testTag(
                                                            if (isSharedHouseholdPro) "drawer_shared_pro_badge" else "drawer_pro_badge"
                                                        )
                                                    ) {
                                                        Text(
                                                            text = if (isSharedHouseholdPro) {
                                                                Localization.tr(lang, "PRO · Shared Household", "PRO · Κοινό Εξοδολόγιο")
                                                            } else {
                                                                "PRO"
                                                            },
                                                            color = MaterialTheme.colorScheme.primary,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = userProfile?.email?.ifBlank { null }
                                                    ?: currentUser?.email
                                                    ?: Localization.tr(lang, "Connected", "Συνδεδεμένος"),
                                                fontSize = 12.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = Localization.myProfile(lang),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = Localization.tr(lang, "Sign In / Sign Up", "Σύνδεση / Εγγραφή"),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.5.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            // Group 1: Household & Planning (single clean surface, hairline dividers)
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    DrawerRowItem(
                                        title = Localization.tr(lang, "Households", "Εξοδολόγια"),
                                        icon = Icons.Outlined.Home,
                                        testTag = "burger_item_exodologio",
                                        onClick = {
                                            onDismiss()
                                            onOpenExodologio()
                                        }
                                    )

                                    if (onOpenReminders != null) {
                                        DrawerInsetDivider()
                                        DrawerRowItem(
                                            title = Localization.tr(lang, "Reminders", "Υπενθυμίσεις"),
                                            icon = Icons.Outlined.Notifications,
                                            testTag = "burger_item_reminders",
                                            onClick = {
                                                onDismiss()
                                                onOpenReminders()
                                            }
                                        )
                                    }

                                    if (onOpenGoals != null) {
                                        DrawerInsetDivider()
                                        DrawerRowItem(
                                            title = Localization.tr(lang, "Goals", "Στόχοι"),
                                            icon = Icons.Outlined.Savings,
                                            testTag = "burger_item_goals",
                                            onClick = {
                                                onDismiss()
                                                onOpenGoals()
                                            }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Group 2: App & Help
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    DrawerRowItem(
                                        title = Localization.tr(lang, "Settings", "Ρυθμίσεις"),
                                        icon = Icons.Outlined.Settings,
                                        testTag = "burger_item_settings",
                                        onClick = {
                                            onDismiss()
                                            onOpenSettings()
                                        }
                                    )

                                    if (onOpenGuide != null) {
                                        DrawerInsetDivider()
                                        DrawerRowItem(
                                            title = Localization.tr(lang, "Guide", "Οδηγίες"),
                                            icon = Icons.Outlined.Info,
                                            testTag = "burger_item_guide",
                                            onClick = {
                                                onDismiss()
                                                onOpenGuide()
                                            }
                                        )
                                    }
                                }
                            }

                            if (onOpenProInfo != null) {
                                Spacer(modifier = Modifier.height(14.dp))

                                val proHighlightColor = Color(0xFFD97706)
                                // Highlighted in warm gold ONLY for non-Pro users; neutral non-highlighted card for active Pro members
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isPro) {
                                        MaterialTheme.colorScheme.surface
                                    } else {
                                        Color(0xFFF59E0B).copy(alpha = 0.14f)
                                    },
                                    border = if (isPro) {
                                        null
                                    } else {
                                        BorderStroke(1.dp, proHighlightColor.copy(alpha = 0.45f))
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            onDismiss()
                                            onOpenProInfo()
                                        }
                                        .testTag("burger_item_finsay_pro")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isPro) Icons.Outlined.StarOutline else Icons.Default.Star,
                                            contentDescription = null,
                                            tint = if (isPro) MaterialTheme.colorScheme.onSurfaceVariant else proHighlightColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Finsay Pro",
                                                fontSize = 15.sp,
                                                fontWeight = if (isPro) FontWeight.SemiBold else FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (isPro) {
                                                    Localization.tr(lang, "Active subscription", "Ενεργή συνδρομή")
                                                } else {
                                                    Localization.tr(lang, "Unlock all features", "Ξεκλειδώστε όλες τις δυνατότητες")
                                                },
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        if (isPro) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = Localization.tr(lang, "ACTIVE", "PRO"),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = proHighlightColor
                                            ) {
                                                Text(
                                                    text = "PRO",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Quiet Footer: Sign Out + Legal Links
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (currentUser != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            onDismiss()
                                            onSignOut()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 14.dp)
                                        .testTag("burger_menu_signout_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = Localization.signOut(lang),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = Localization.signOutAccount(lang),
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Localization.tr(lang, "Terms of Service", "Όροι Χρήσης"),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            onDismiss()
                                            onOpenLegal("TERMS")
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .testTag("terms_of_service_link")
                                )
                                Text(
                                    text = "·",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                                Text(
                                    text = Localization.tr(lang, "Privacy Policy", "Πολιτική Απορρήτου"),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            onDismiss()
                                            onOpenLegal("PRIVACY")
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .testTag("privacy_policy_link")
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
private fun DrawerInsetDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 52.dp, end = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun DrawerRowItem(
    title: String,
    icon: ImageVector,
    testTag: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(18.dp)
        )
    }
}
