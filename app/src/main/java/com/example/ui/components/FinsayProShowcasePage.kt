package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.billing.BillingManager
import com.example.ui.theme.Amber700
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald700
import com.example.util.Localization

private data class ProBenefitItem(
    val icon: ImageVector,
    val accent: Color,
    val title: String,
    val description: String,
    val freeLimitBadge: String? = null
)

@Composable
fun FinsayProShowcasePage(
    isPro: Boolean,
    appLanguage: String = "EN",
    proPlanPrices: BillingManager.ProPlanPrices = BillingManager.ProPlanPrices(),
    onLaunchBilling: ((String) -> Boolean)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = Localization.Language.fromCode(appLanguage)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var selectedPlan by remember { mutableStateOf(BillingManager.SUB_YEARLY) }

    BackHandler(onBack = onDismiss)

    val benefits = remember(lang) {
        listOf(
            ProBenefitItem(
                icon = Icons.Default.Category,
                accent = Color(0xFF059669),
                title = Localization.tr(lang, "Unlimited Categories", "Απεριόριστες Κατηγορίες"),
                description = Localization.tr(
                    lang,
                    "Create as many expense and income categories as your lifestyle needs.",
                    "Δημιουργήστε όσες κατηγορίες εξόδων και εσόδων χρειάζεστε χωρίς περιορισμούς."
                ),
                freeLimitBadge = Localization.tr(lang, "Free: 8 exp • 5 inc", "Δωρεάν: 8 έξοδα • 5 έσοδα")
            ),
            ProBenefitItem(
                icon = Icons.Default.CameraAlt,
                accent = Color(0xFF0284C7),
                title = Localization.tr(lang, "Unlimited Receipt OCR & QR Scans", "Απεριόριστη Σάρωση Απόδειξης (OCR & QR)"),
                description = Localization.tr(
                    lang,
                    "Snap paper receipts or scan QR codes to autofill merchant, amount & date.",
                    "Φωτογραφίστε αποδείξεις ή σαρώστε QR ΑΑΔΕ για άμεση συμπλήρωση στοιχείων."
                ),
                freeLimitBadge = Localization.tr(lang, "Free: 10/mo", "Δωρεάν: 10/μήνα")
            ),
            ProBenefitItem(
                icon = Icons.Default.AccountBalance,
                accent = Color(0xFF0D9488),
                title = Localization.tr(lang, "Automatic Bank & Wallet Catcher", "Αυτόματος Εντοπισμός Τραπεζών"),
                description = Localization.tr(
                    lang,
                    "Detect payments and deposits from banks, Revolut, Google Pay & PayPal automatically.",
                    "Αναγνωρίζει πληρωμές και καταθέσεις από τράπεζες, Revolut, Google Pay & PayPal."
                )
            ),
            ProBenefitItem(
                icon = Icons.Default.Groups,
                accent = Color(0xFFD97706),
                title = Localization.tr(lang, "Multiple Household Books & Members", "Πολλαπλά Εξοδολόγια & Μέλη"),
                description = Localization.tr(
                    lang,
                    "Manage separate books for home, travel, or business with unlimited members.",
                    "Οργανώστε ξεχωριστά εξοδολόγια για σπίτι, ταξίδια ή επιχείρηση με απεριόριστα μέλη."
                ),
                freeLimitBadge = Localization.tr(lang, "Free: 1 book • 4 members", "Δωρεάν: 1 βιβλίο • 4 μέλη")
            ),
            ProBenefitItem(
                icon = Icons.Default.Savings,
                accent = Color(0xFF10B981),
                title = Localization.tr(lang, "Unlimited Goals & Bill Reminders", "Απεριόριστοι Στόχοι & Πάγιες Εντολές"),
                description = Localization.tr(
                    lang,
                    "Track every savings goal and automate recurring bills without caps.",
                    "Παρακολουθήστε όλους τους στόχους αποταμίευσης και τις υπενθυμίσεις λογαριασμών."
                ),
                freeLimitBadge = Localization.tr(lang, "Free: 2 goals • 3 bills", "Δωρεάν: 2 στόχοι • 3 πάγιες")
            ),
            ProBenefitItem(
                icon = Icons.Default.Percent,
                accent = Color(0xFF7C3AED),
                title = Localization.tr(lang, "Proportional Expense Split", "Αναλογικός Επιμερισμός Εξόδων"),
                description = Localization.tr(
                    lang,
                    "Split common household expenses by custom percentages (e.g. 60%-40% or 50%-50%-0%-0%) across all months or specific months.",
                    "Επιμερίστε τα κοινά έξοδα του εξοδολογίου με προσαρμοσμένα ποσοστά (π.χ. 60%-40% ή 50%-50%-0%-0%) για όλους τους μήνες ή συγκεκριμένους μήνες."
                )
            ),
            ProBenefitItem(
                icon = Icons.Default.Home,
                accent = Color(0xFFEA580C),
                title = Localization.tr(lang, "1 Pro for the whole household", "1 Pro για όλο το Σπίτι"),
                description = Localization.tr(
                    lang,
                    "Share your Finsay Pro with all members of one household",
                    "Μοιράσου το Finsay Pro με όλα τα μέλη ενός εξοδολογίου"
                )
            ),
            ProBenefitItem(
                icon = Icons.Default.Description,
                accent = Color(0xFF2563EB),
                title = Localization.tr(lang, "PDF, Excel & CSV Reports", "Εξαγωγή Αναφορών PDF, Excel & CSV"),
                description = Localization.tr(
                    lang,
                    "Export polished financial summaries and member settle-up reports in one tap.",
                    "Κατεβάστε και μοιραστείτε καθαρές οικονομικές αναφορές και εκκαθαρίσεις με 1 πάτημα."
                )
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("finsay_pro_showcase_page"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("finsay_pro_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = Localization.tr(lang, "Back", "Πίσω"),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Finsay Pro",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.weight(1f))
                if (isPro) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Amber700.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Amber700.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = Amber700,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = Localization.tr(lang, "ACTIVE", "ΕΝΕΡΓΟ"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Amber700
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Hero Banner Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF064E3B),
                                    Color(0xFF047857),
                                    Color(0xFF0F766E)
                                )
                            )
                        )
                        .padding(horizontal = 22.dp, vertical = 24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFFBBF24).copy(alpha = 0.22f),
                            border = BorderStroke(1.5.dp, Color(0xFFFBBF24).copy(alpha = 0.7f)),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = "Finsay Pro",
                                    tint = Color(0xFFFDE68A),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFFFDE68A),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isPro) {
                                        Localization.tr(lang, "YOU ARE A PRO MEMBER", "ΕΙΣΤΕ ΜΕΛΟΣ FINSAY PRO")
                                    } else {
                                        Localization.tr(lang, "COMPLETE FINANCIAL FREEDOM", "ΠΛΗΡΗΣ ΟΙΚΟΝΟΜΙΚΟΣ ΕΛΕΓΧΟΣ")
                                    },
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                    color = Color(0xFFFDE68A)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = if (isPro) {
                                Localization.tr(
                                    lang,
                                    "All Finsay Pro features are unlocked",
                                    "Όλες οι δυνατότητες του Finsay Pro είναι ενεργές"
                                )
                            } else {
                                Localization.tr(
                                    lang,
                                    "Unlock the full power of Finsay",
                                    "Ξεκλειδώστε όλη τη δύναμη του Finsay"
                                )
                            },
                            fontSize = 22.sp,
                            lineHeight = 27.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = if (isPro) {
                                Localization.tr(
                                    lang,
                                    "Thank you for supporting Finsay! Enjoy unlimited automation, categories, books, and exports.",
                                    "Ευχαριστούμε που στηρίζετε το Finsay! Απολαύστε απεριόριστους αυτοματισμούς, κατηγορίες, βιβλία και αναφορές."
                                )
                            } else {
                                Localization.tr(
                                    lang,
                                    "Automate every expense, remove all free limits, and manage your finances effortlessly.",
                                    "Αυτοματοποιήστε κάθε συναλλαγή, καταργήστε όλα τα όρια και διαχειριστείτε τα οικονομικά σας χωρίς κόπο."
                                )
                            },
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = Color.White.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Pricing Section (or Manage Subscription if already Pro)
            if (!isPro) {
                Text(
                    text = Localization.tr(lang, "Choose Your Plan", "Επιλέξτε το Πλάνο σας"),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))

                val yearlyPriceDisplay = proPlanPrices.yearlyPrice?.let {
                    "$it / ${Localization.tr(lang, "year", "έτος")}"
                } ?: Localization.tr(lang, "29€ / year", "29€ / έτος")
                val monthlyPriceDisplay = proPlanPrices.monthlyPrice?.let {
                    "$it / ${Localization.tr(lang, "month", "μήνα")}"
                } ?: Localization.tr(lang, "2.99€ / month", "2,99€ / μήνα")
                val lifetimePriceDisplay = proPlanPrices.lifetimePrice ?: "49€"

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProPlanOptionCard(
                        title = Localization.tr(lang, "Yearly Plan", "Ετήσιο Πλάνο"),
                        price = yearlyPriceDisplay,
                        subtitle = if (proPlanPrices.yearlyPrice != null) {
                            Localization.tr(lang, "Best value • Save vs monthly", "Καλύτερη επιλογή • Οικονομία έναντι μηνιαίου")
                        } else {
                            Localization.tr(lang, "Just 2.41€/month • Best value", "Μόλις 2,41€/μήνα • Καλύτερη επιλογή")
                        },
                        badge = Localization.tr(lang, "POPULAR • -19%", "ΔΗΜΟΦΙΛΕΣ • -19%"),
                        badgeColor = Emerald700,
                        isSelected = selectedPlan == BillingManager.SUB_YEARLY,
                        isDark = isDark,
                        testTag = "finsay_pro_plan_yearly",
                        onClick = { selectedPlan = BillingManager.SUB_YEARLY }
                    )

                    ProPlanOptionCard(
                        title = Localization.tr(lang, "Monthly Plan", "Μηνιαίο Πλάνο"),
                        price = monthlyPriceDisplay,
                        subtitle = Localization.tr(lang, "Flexible billing • Cancel anytime", "Ευέλικτη χρέωση • Ακύρωση όποτε θέλετε"),
                        badge = null,
                        badgeColor = Emerald700,
                        isSelected = selectedPlan == BillingManager.SUB_MONTHLY,
                        isDark = isDark,
                        testTag = "finsay_pro_plan_monthly",
                        onClick = { selectedPlan = BillingManager.SUB_MONTHLY }
                    )

                    ProPlanOptionCard(
                        title = Localization.tr(lang, "Lifetime Access", "Εφάπαξ (Lifetime)"),
                        price = lifetimePriceDisplay,
                        subtitle = Localization.tr(lang, "Pay once, own Finsay Pro forever", "Πληρώνετε μία φορά, το έχετε για πάντα"),
                        badge = Localization.tr(lang, "ONE-TIME", "ΓΙΑ ΠΑΝΤΑ"),
                        badgeColor = Amber700,
                        isSelected = selectedPlan == BillingManager.INAPP_LIFETIME,
                        isDark = isDark,
                        testTag = "finsay_pro_plan_lifetime",
                        onClick = { selectedPlan = BillingManager.INAPP_LIFETIME }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val launched = onLaunchBilling?.invoke(selectedPlan) == true
                        if (!launched) {
                            try {
                                val pkg = context.packageName
                                val url = "https://play.google.com/store/account/subscriptions?package=$pkg"
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            } catch (_: Exception) {}
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Emerald700,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("finsay_pro_subscribe_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = Color(0xFFFDE68A),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (selectedPlan) {
                            BillingManager.SUB_MONTHLY -> "${Localization.tr(lang, "Upgrade to Pro", "Αναβάθμιση σε Pro")} • $monthlyPriceDisplay"
                            BillingManager.INAPP_LIFETIME -> "${Localization.tr(lang, "Unlock Lifetime Pro", "Απόκτηση Lifetime Pro")} • $lifetimePriceDisplay"
                            else -> "${Localization.tr(lang, "Upgrade to Pro", "Αναβάθμιση σε Pro")} • $yearlyPriceDisplay"
                        },
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = Localization.tr(
                        lang,
                        "Secure checkout via Google Play • Cancel subscriptions anytime",
                        "Ασφαλής πληρωμή μέσω Google Play • Ακύρωση συνδρομής ανά πάσα στιγμή"
                    ),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = Localization.tr(
                        lang,
                        "Subscriptions auto-renew via Google Play unless cancelled in Google Play Settings before the end of the current period. Lifetime is a one-time payment.",
                        "Οι συνδρομές ανανεώνονται αυτόματα μέσω Google Play εκτός αν ακυρωθούν στις Ρυθμίσεις Google Play πριν τη λήξη της τρέχουσας περιόδου. Το Lifetime είναι εφάπαξ πληρωμή."
                    ),
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedButton(
                    onClick = {
                        try {
                            val pkg = context.packageName
                            val url = "https://play.google.com/store/account/subscriptions?package=$pkg"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {}
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Emerald700.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("finsay_pro_manage_sub_btn")
                ) {
                    Text(
                        text = Localization.tr(lang, "Manage Subscription in Google Play", "Διαχείριση Συνδρομής στο Google Play"),
                        fontWeight = FontWeight.Bold,
                        color = Emerald700
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Features Showcase Section
            Text(
                text = Localization.tr(lang, "Everything Included in Finsay Pro", "Όλα όσα περιλαμβάνει το Finsay Pro"),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                benefits.forEach { item ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = item.accent.copy(alpha = if (isDark) 0.22f else 0.12f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = item.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (item.freeLimitBadge != null) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = item.freeLimitBadge,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = item.description,
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Emerald500,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ProPlanOptionCard(
    title: String,
    price: String,
    subtitle: String,
    badge: String?,
    badgeColor: Color,
    isSelected: Boolean,
    isDark: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) Emerald700 else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val bgColor = if (isSelected) {
        if (isDark) Emerald700.copy(alpha = 0.20f) else Emerald700.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) Emerald700 else Color.Transparent)
                    .then(
                        if (!isSelected) Modifier.background(Color.Transparent) else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) Emerald700 else Color.Transparent,
                    border = BorderStroke(2.dp, if (isSelected) Emerald700 else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (isSelected) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (badge != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeColor
                        ) {
                            Text(
                                text = badge,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = price,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isSelected) Emerald700 else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
