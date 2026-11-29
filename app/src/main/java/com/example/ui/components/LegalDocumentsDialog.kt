package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.Emerald700
import com.example.util.Localization

object LegalConstants {
    const val CURRENT_LEGAL_VERSION = "2026-11"
}

private data class LegalSectionData(
    val title: String,
    val body: String
)

@Composable
fun LegalDocumentsDialog(
    initialTab: String = "TERMS", // "TERMS" or "PRIVACY"
    appLanguage: String = "EL",
    onDismiss: () -> Unit
) {
    val lang = Localization.Language.fromCode(appLanguage)
    var selectedTab by remember { mutableIntStateOf(if (initialTab.equals("PRIVACY", ignoreCase = true)) 1 else 0) }
    val listState = rememberLazyListState()

    LaunchedEffect(initialTab) {
        selectedTab = if (initialTab.equals("PRIVACY", ignoreCase = true)) 1 else 0
    }

    LaunchedEffect(selectedTab, appLanguage) {
        listState.scrollToItem(0)
    }

    val sections = remember(selectedTab, lang) {
        if (selectedTab == 0) {
            termsOfServiceSections(lang)
        } else {
            privacyPolicySections(lang)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("legal_documents_dialog")
    ) {
        // Page Header Card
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
                        .testTag("legal_dialog_close_button")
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
                            imageVector = if (selectedTab == 0) Icons.Default.Description else Icons.Default.Security,
                            contentDescription = null,
                            tint = Emerald700,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (selectedTab == 0) {
                            Localization.tr(lang, "Terms & Conditions", "Όροι και προϋποθέσεις")
                        } else {
                            Localization.tr(lang, "Privacy Policy", "Πολιτική απορρήτου")
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Tabs: Terms & Conditions / Privacy Policy
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = Emerald700,
                    height = 3.dp
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .heightIn(min = 48.dp)
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.heightIn(min = 48.dp),
                text = {
                    Text(
                        text = Localization.tr(lang, "Terms & Conditions", "Όροι και προϋποθέσεις"),
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium,
                        color = if (selectedTab == 0) Emerald700 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.heightIn(min = 48.dp),
                text = {
                    Text(
                        text = Localization.tr(lang, "Privacy Policy", "Πολιτική απορρήτου"),
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium,
                        color = if (selectedTab == 1) Emerald700 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Scrollable Legal Text Content (LazyColumn ensures complete, smooth scrolling through all sections)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("legal_documents_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 56.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(
                items = sections,
                key = { "${selectedTab}_${lang.name}_${it.title}" }
            ) { section ->
                LegalSection(title = section.title, body = section.body)
            }
        }
    }
}

private fun privacyPolicySections(lang: Localization.Language): List<LegalSectionData> {
    fun t(en: String, el: String) = Localization.tr(lang, en, el)
    return listOf(
        LegalSectionData(
            title = t(
                "1. Scope & Data Controller (Updated: November 2026)",
                "1. Πεδίο Εφαρμογής & Υπεύθυνος Επεξεργασίας (Ενημέρωση: Νοέμβριος 2026)"
            ),
            body = t(
                "This Privacy & Data Deletion Policy explains how Finsay (finsayapp.com, package com.kynigos.oikonomos) collects, processes, stores, protects, and deletes your personal and financial tracking data. It is designed to comply with the EU General Data Protection Regulation (GDPR 2016/679) and EU Member State laws (including Spain LOPDGDD, France Loi Informatique et Libertés, Germany BDSG, Italy Codice Privacy, Portugal Law 58/2019, Netherlands UAVG, Poland UODO Act, Romania Law 190/2018, and Greece Law 4624/2019), the UK GDPR, the Swiss Federal Act on Data Protection (FADP), US federal and state privacy laws (CCPA/CPRA, VCDPA, CPA, CTDPA, UCPA, TDPSA and similar state laws), Brazil's LGPD (Law No. 13.709/2018), Canada's PIPEDA and Quebec Law 25, Latin American privacy laws (Mexico LFPDPPP, Argentina Law 25.326, Colombia Law 1581/2012, Chile Law 19.628), Australia's Privacy Act 1988 (APPs), New Zealand's Privacy Act 2020, and Google Play Developer Program Policies. Data Controller / Privacy Contact: support@finsayapp.com.",
                "Η παρούσα Πολιτική Απορρήτου & Διαγραφής Δεδομένων περιγράφει πώς η εφαρμογή Finsay (finsayapp.com, πακέτο com.kynigos.oikonomos) συλλέγει, επεξεργάζεται, αποθηκεύει, προστατεύει και διαγράφει τα προσωπικά και οικονομικά δεδομένα σας. Είναι σχεδιασμένη σε συμμόρφωση με τον Γενικό Κανονισμό Προστασίας Δεδομένων της ΕΕ (GDPR 2016/679) και τις εθνικές νομοθεσίες των κρατών-μελών της ΕΕ (συμπεριλαμβανομένων Ελλάδας Ν. 4624/2019, Ισπανίας, Γαλλίας, Γερμανίας, Ιταλίας, Πορτογαλίας, Ολλανδίας, Πολωνίας και Ρουμανίας), το UK GDPR, τον Ελβετικό Νόμο FADP, την εφαρμοστέα ομοσπονδιακή και πολιτειακή νομοθεσία των ΗΠΑ (CCPA/CPRA, VCDPA, CPA, CTDPA, TDPSA κ.ά.), τον νόμο LGPD της Βραζιλίας (Ν. 13.709/2018), τους νόμους PIPEDA & Quebec Law 25 του Καναδά, τις νομοθεσίες ιδιωτικότητας Λατινικής Αμερικής (Μεξικό, Αργεντινή, Κολομβία, Χιλή), Αυστραλίας, Νέας Ζηλανδίας και τις Πολιτικές Προγραμματιστών του Google Play. Επικοινωνία Υπεύθυνου Επεξεργασίας / DPO: support@finsayapp.com."
            )
        ),
        LegalSectionData(
            title = t(
                "2. Categories of Data Collected & Profile Isolation",
                "2. Κατηγορίες Δεδομένων & Απομόνωση Ιδιωτικού Προφίλ"
            ),
            body = t(
                "• Account & Authentication Data: Name, email address, unique user identifier (UID), and profile photo obtained via Google Sign-In (Android Credential Manager) or Email/Password through Firebase Authentication.\n• Private Profile Details (Strictly Owner-Only): Optional fields such as phone number, date of birth, occupation, and city are isolated in a private sub-document readable and writable exclusively by your authenticated account—never exposed to other users during ledger-sharing lookups.\n• Financial & Budget Records: Amounts, titles/descriptions, categories, dates, payment sources, selected ledger currency, incomes, monthly budgets, recurring bills, savings goals, and member split/settle-up entries voluntarily logged by you.\n• Shared Household Data: Member nicknames, roles (Creator, Editor, Registrar), shared ledger links, and an activity log of ledger edits visible to authorized members of that ledger.\n• Preferences & Local Settings: Selected app language (among our 10 supported languages), theme mode, reminder schedules, and local merchant-to-category memory.\n• No Automated Profiling: Finsay does not perform automated credit scoring or automated decision-making with legal or similarly significant effects.",
                "• Στοιχεία Λογαριασμού & Ταυτοποίησης: Όνομα, διεύθυνση email, μοναδικό αναγνωριστικό χρήστη (UID) και φωτογραφία προφίλ μέσω Google Sign-In (Android Credential Manager) ή Email/Κωδικού μέσω Firebase Authentication.\n• Ευαίσθητα Στοιχεία Προφίλ (Αποκλειστικά Ιδιωτικά): Προαιρετικά πεδία όπως τηλέφωνο, ημερομηνία γέννησης, επάγγελμα και πόλη αποθηκεύονται απομονωμένα σε ιδιωτικό υπο-έγγραφο προσβάσιμο αποκλειστικά από τον ίδιο τον χρήστη και δεν εκτίθενται ποτέ σε άλλους χρήστες κατά την αναζήτηση διαμοιρασμού.\n• Οικονομικές Εγγραφές & Προϋπολογισμός: Ποσά, τίτλοι/περιγραφές, κατηγορίες, ημερομηνίες, τρόποι πληρωμής, νόμισμα εξοδολογίου, έσοδα, μηνιαία όρια, πάγιοι λογαριασμοί, στόχοι αποταμίευσης και επιμερισμοί/εκκαθαρίσεις μελών που καταχωρείτε εθελοντικά.\n• Κοινά Εξοδολόγια: Ψευδώνυμα μελών, ρόλοι (Δημιουργός, Συντάκτης, Καταχωρητής) και ιστορικό δραστηριότητας ορατό μόνο στα εξουσιοδοτημένα μέλη του εκάστοτε εξοδολογίου.\n• Προτιμήσεις Συσκευής: Επιλεγμένη γλώσσα εφαρμογής (από τις 10 υποστηριζόμενες γλώσσες), θέμα εμφάνισης, υπενθυμίσεις και τοπική μνήμη κατηγορίας εμπόρων.\n• Καμία Αυτοματοποιημένη Κατάρτιση Προφίλ: Το Finsay δεν εκτελεί πιστοληπτική αξιολόγηση ή αυτοματοποιημένη λήψη αποφάσεων με έννομα αποτελέσματα."
            )
        ),
        LegalSectionData(
            title = t(
                "3. Bank & Wallet Push Notification Reader (Optional, 100% On-Device)",
                "3. Ανάγνωση Τραπεζικών Ειδοποιήσεων Push (Προαιρετική, 100% Τοπικά)"
            ),
            body = t(
                "• Strictly Opt-In: The Bank Notification Auto-Catcher (Android NotificationListenerService) is completely disabled by default. It activates ONLY after you review our in-app Prominent Disclosure and manually grant Notification Access in Android System Settings.\n• Strict Filtering & On-Device Parsing: Finsay filters solely for recognized banking apps and digital wallets worldwide (ignoring personal messages, chats, SMS, emails, and OTP/2FA codes). Merchant/sender name and transaction amount are parsed 100% locally in device memory.\n• Zero Transmission & Explicit Save: Raw notification text is NEVER uploaded to Finsay servers, logged externally, or shared with third parties. Detected alerts create a local draft only; an entry is saved and synced to the cloud ONLY if you actively tap Save/Confirm.\n• No Bank Credentials / No Open Banking: Finsay never collects banking logins, passwords, card numbers, PINs, or Open Banking / PSD2 / Open Finance tokens.\n• Revocation: You may disable this feature anytime in App Settings or Android System Settings.",
                "• Αυστηρά Προαιρετική (Opt-In): Η λειτουργία αυτόματης ανίχνευσης τραπεζικών ειδοποιήσεων (Android NotificationListenerService) είναι απενεργοποιημένη από προεπιλογή. Ενεργοποιείται ΜΟΝΟ αφού διαβάσετε την εμφανή γνωστοποίηση (Prominent Disclosure) εντός εφαρμογής και δώσετε ρητά άδεια Πρόσβασης Ειδοποιήσεων στις Ρυθμίσεις Android.\n• Αυστηρό Φιλτράρισμα & Τοπική Επεξεργασία: Το Finsay φιλτράρει αποκλειστικά αναγνωρισμένες τραπεζικές εφαρμογές και ψηφιακά πορτοφόλια παγκοσμίως (αγνοεί προσωπικά μηνύματα, συνομιλίες, SMS, email και κωδικούς OTP/2FA). Η εξαγωγή εμπόρου/αποστολέα και ποσού εκτελείται 100% τοπικά στη μνήμη της συσκευής.\n• Μηδενική Μετάδοση & Ρητή Αποθήκευση: Το ακατέργαστο κείμενο των ειδοποιήσεων ΔΕΝ αποστέλλεται ποτέ σε διακομιστές του Finsay ούτε σε τρίτους. Δημιουργείται μόνο τοπικό προσχέδιο· μια εγγραφή αποθηκεύεται και συγχρονίζεται στο cloud ΜΟΝΟ αν πατήσετε εσείς Αποθήκευση/Επιβεβαίωση.\n• Καμία Πρόσβαση σε e-Banking / Open Banking: Το Finsay δεν ζητά και δεν αποθηκεύει ποτέ κωδικούς e-Banking, PIN, αριθμούς καρτών ή διαπιστευτήρια Open Banking / PSD2 / Open Finance.\n• Ανάκληση: Μπορείτε να την απενεργοποιήσετε ανά πάσα στιγμή από τις Ρυθμίσεις Εφαρμογής ή τις Ρυθμίσεις Android."
            )
        ),
        LegalSectionData(
            title = t(
                "4. Camera, Receipt OCR, Fiscal QR Lookup & Voice Entry",
                "4. Κάμερα, Σάρωση Αποδείξεων (OCR), Φορολογικά QR & Φωνητική Καταχώρηση"
            ),
            body = t(
                "• Camera & Photo Picker: Camera access (CAMERA) or the zero-permission Android Photo Picker is used solely when you choose to scan a receipt or QR code. OCR text recognition and barcode decoding run locally on-device via Google ML Kit; receipt images are not uploaded to Finsay servers.\n• Regional Fiscal / e-Invoicing QR Verification: When you scan a supported regional fiscal or e-invoicing QR code (for example, official tax portals such as Greek AADE where applicable), the app may perform a direct, read-only HTTPS lookup strictly to allowlisted official tax/e-invoicing domains solely to retrieve merchant name, tax ID, date, and total amount.\n• Multilingual Voice Entry (RECORD_AUDIO): Used only when you tap the Voice button. Speech-to-text relies on Android's native SpeechRecognizer service in your chosen language (subject to your device/Google speech service terms), and the resulting text is parsed locally into a draft expense. Finsay does NOT record, save, or upload audio files.",
                "• Κάμερα & Επιλογέας Φωτογραφιών: Η άδεια κάμερας (CAMERA) ή ο επιλογέας Android Photo Picker (χωρίς πρόσβαση σε όλη τη συλλογή) χρησιμοποιούνται αποκλειστικά όταν σαρώνετε απόδειξη ή QR. Η αναγνώριση κειμένου (OCR) και QR εκτελείται τοπικά στη συσκευή μέσω Google ML Kit· οι φωτογραφίες αποδείξεων δεν ανεβαίνουν σε servers του Finsay.\n• Επαλήθευση Υποστηριζόμενων Φορολογικών QR: Όταν σαρώνετε υποστηριζόμενο περιφερειακό φορολογικό QR (όπως επίσημους φορολογικούς παρόχους π.χ. ΑΑΔΕ όπου εφαρμόζεται), η εφαρμογή ενδέχεται να πραγματοποιήσει απευθείας κλήση ανάγνωσης (HTTPS) αυστηρά σε εγκεκριμένα επίσημα domains αποκλειστικά για ανάκτηση επωνυμίας εμπόρου, φορολογικού αναγνωριστικού, ημερομηνίας και συνολικού ποσού.\n• Πολύγλωσση Φωνητική Καταχώρηση (RECORD_AUDIO): Ενεργοποιείται μόνο όταν πατάτε το κουμπί Φωνής. Χρησιμοποιεί την ενσωματωμένη υπηρεσία SpeechRecognizer του Android στη γλώσσα που επιλέξατε (υπό τους όρους της συσκευής/Google) και το κείμενο αναλύεται τοπικά σε προσχέδιο εξόδου. Το Finsay ΔΕΝ ηχογραφεί, ΔΕΝ αποθηκεύει και ΔΕΝ αποστέλλει αρχεία ήχου."
            )
        ),
        LegalSectionData(
            title = t(
                "5. Biometric App Lock, Local Merchant Memory & Device Features",
                "5. Βιομετρικό Κλείδωμα, Τοπική Μνήμη Εμπόρων & Λειτουργίες Συσκευής"
            ),
            body = t(
                "• Optional Biometric & PIN App Lock: Fingerprint/Face Unlock uses Android BiometricPrompt handled exclusively by your device's secure OS hardware. Finsay NEVER accesses, collects, stores, or transmits biometric identifiers or templates (compliant with GDPR Art. 9, LGPD Art. 11, Quebec Law 25, and US state biometric laws such as BIPA/CUBI). Any optional 4-digit PIN is stored strictly on-device as a salted PBKDF2-HMAC-SHA256 hash.\n• Smart Merchant Category Memory: Category corrections for merchants/tax IDs are stored locally on-device (SharedPreferences) solely to improve auto-suggestions.\n• Reminders, Widgets, Quick Tile & App Shortcuts: Local notifications (POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, WAKE_LOCK, VIBRATE) deliver user-configured reminders and bank-draft prompts. Widgets, Quick Settings tiles, and launcher App Shortcuts operate locally.",
                "• Κλείδωμα Εφαρμογής (Δακτυλικό Αποτύπωμα / PIN): Η βιομετρική ταυτοποίηση εκτελείται αποκλειστικά από το ασφαλές υλικό/λογισμικό του Android (BiometricPrompt). Το Finsay ΔΕΝ έχει πρόσβαση, ΔΕΝ συλλέγει και ΔΕΝ αποθηκεύει ποτέ βιομετρικά δεδομένα ή αποτυπώματα (συμμόρφωση με GDPR Άρθρο 9, LGPD Άρθρο 11, Quebec Law 25 & νόμους ΗΠΑ όπως BIPA/CUBI). Ο προαιρετικός 4-ψήφιος κωδικός PIN αποθηκεύεται μόνο τοπικά ως salted PBKDF2-HMAC-SHA256 hash.\n• Έξυπνη Μνήμη Κατηγορίας Εμπόρων: Οι αντιστοιχίσεις εμπόρου/φορολογικού αναγνωριστικού με κατηγορία αποθηκεύονται αποκλειστικά τοπικά (SharedPreferences) για ταχύτερη προεπιλογή.\n• Υπενθυμίσεις, Widget, Quick Tile & App Shortcuts: Οι τοπικές ειδοποιήσεις (POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, WAKE_LOCK, VIBRATE) εξυπηρετούν μόνο τις δικές σας υπενθυμίσεις και ειδοποιήσεις προσχεδίων."
            )
        ),
        LegalSectionData(
            title = t(
                "6. Legal Bases (GDPR / LGPD / Global), Zero Ads & No Data Selling",
                "6. Νομικές Βάσεις (GDPR / LGPD / Διεθνείς), Μηδενικές Διαφημίσεις & Μη Πώληση Δεδομένων"
            ),
            body = t(
                "• Performance of Contract (GDPR Art. 6(1)(b) / LGPD Art. 7(V)): Delivering budgeting, multi-currency tracking, analytics, cloud sync, shared ledgers, and data exports.\n• Consent (GDPR Art. 6(1)(a) / LGPD Art. 7(I) / PIPEDA & Quebec Law 25): Mandatory acceptance of these Terms & Privacy Policy (version and timestamp recorded in your private owner-only profile), plus optional bank notification parsing, camera/OCR, microphone voice input, and reminder notifications (withdrawable anytime).\n• Legitimate Interests (GDPR Art. 6(1)(f) / LGPD Art. 7(IX)): Ensuring security, preventing unauthorized access via Firebase Authentication and Zero-Trust Firestore Security Rules, and maintaining service reliability.\n• Zero Ads, No Data Brokers & No Third-Party AI Uploads: Finsay displays no ads, does NOT sell or rent personal data, does NOT share personal data for cross-context behavioral advertising, and does NOT transmit your financial data to third-party cloud LLM/AI services.",
                "• Εκτέλεση Σύμβασης (GDPR Άρθρο 6(1)(β) / LGPD Άρθρο 7(V)): Παροχή καταγραφής εξόδων, πολλαπλών νομισμάτων, αναλυτικών γραφημάτων, συγχρονισμού cloud, κοινών εξοδολογίων και εξαγωγών.\n• Συγκατάθεση (GDPR Άρθρο 6(1)(α) / LGPD Άρθρο 7(I) / PIPEDA & Quebec Law 25): Υποχρεωτική αποδοχή των Όρων Χρήσης και της Πολιτικής Απορρήτου (με καταγραφή έκδοσης και ημερομηνίας στο ιδιωτικό σας προφίλ), καθώς και προαιρετική ανάγνωση τραπεζικών ειδοποιήσεων, κάμερα/OCR, φωνητική καταχώρηση και υπενθυμίσεις (ανακαλείται οποτεδήποτε).\n• Έννομο Συμφέρον (GDPR Άρθρο 6(1)(στ) / LGPD Άρθρο 7(IX)): Ασφάλεια συστημάτων, αποτροπή μη εξουσιοδοτημένης πρόσβασης μέσω Firebase Authentication και κανόνων Zero-Trust, και αξιοπιστία υπηρεσίας.\n• Μηδενικές Διαφημίσεις & Καμία Πώληση/Κοινοποίηση: Το Finsay δεν περιέχει διαφημίσεις, ΔΕΝ πωλεί, ΔΕΝ ενοικιάζει και ΔΕΝ διαβιβάζει δεδομένα σε διαφημιστικά δίκτυα ή data brokers, ούτε αποστέλλει τα οικονομικά σας σε εξωτερικές cloud υπηρεσίες τεχνητής νοημοσύνης (LLM)."
            )
        ),
        LegalSectionData(
            title = t(
                "7. Cloud Infrastructure, Security & International Transfers",
                "7. Υποδομή Cloud, Ασφάλεια & Διεθνείς Διαβιβάσεις Δεδομένων"
            ),
            body = t(
                "• Storage & Security: Cloud data is hosted on Google Cloud / Firebase Firestore with TLS encryption in transit, AES-256 encryption at rest, Firebase Authentication, and Zero-Trust Security Rules restricting reads/writes to authorized ledger members.\n• International Data Transfers: Because Google Cloud / Firebase operates global infrastructure (including EU and US servers), cross-border transfers outside the EEA, UK, Switzerland, Brazil, Canada, or other jurisdictions are protected by EU Standard Contractual Clauses (SCCs), the UK International Data Transfer Addendum, the Swiss FADP Addendum, LGPD Art. 33 standard contractual safeguards, and Google LLC's certification under the EU-US, UK-US, and Swiss-US Data Privacy Frameworks.\n• Google Play Services: Finsay Pro purchases are processed exclusively by Google Play Billing (we never see or store payment card details). Native Google Play In-App Updates and In-App Review APIs may run discreetly under Google's Privacy Policy.\n• Crash & Performance Diagnostics: Finsay uses Firebase Crashlytics and Firebase Performance Monitoring solely to detect crashes and improve app responsiveness. Only anonymous technical diagnostics (device model, OS version, stack traces, and app startup/sync timings) are collected—never financial entries, amounts, emails, or personal identifiers.",
                "• Αποθήκευση & Ασφάλεια: Τα δεδομένα cloud φιλοξενούνται σε Google Cloud / Firebase Firestore με κρυπτογράφηση TLS κατά τη μεταφορά, AES-256 κατά την αποθήκευση, ταυτοποίηση Firebase Authentication και κανόνες Zero-Trust που περιορίζουν την πρόσβαση αποκλειστικά στα εξουσιοδοτημένα μέλη.\n• Διεθνείς Διαβιβάσεις: Εφόσον η υποδομή Google Cloud / Firebase λειτουργεί παγκοσμίως (ΕΕ & ΗΠΑ), τυχόν διασυνοριακές διαβιβάσεις εκτός ΕΟΧ, ΗΒ, Ελβετίας, Βραζιλίας, Καναδά ή άλλων χωρών καλύπτονται από τις Τυποποιημένες Συμβατικές Ρήτρες της ΕΕ (SCCs), το UK Addendum, το Ελβετικό FADP Addendum, τις εγγυήσεις του Άρθρου 33 του LGPD και την πιστοποίηση της Google LLC στα πλαίσια EU-US, UK-US και Swiss-US Data Privacy Framework.\n• Υπηρεσίες Google Play: Οι συνδρομές Finsay Pro διεκπεραιώνονται αποκλειστικά μέσω Google Play Billing (δεν βλέπουμε ούτε αποθηκεύουμε στοιχεία καρτών). Ενδέχεται να χρησιμοποιούνται διακριτικά τα επίσημα APIs Google Play In-App Review & In-App Updates.\n• Διαγνωστικά Σφαλμάτων & Απόδοσης: Το Finsay χρησιμοποιεί τα Firebase Crashlytics και Firebase Performance Monitoring αποκλειστικά για τον εντοπισμό σφαλμάτων (crashes) και τη βελτίωση της ταχύτητας της εφαρμογής. Συλλέγονται μόνο ανώνυμα τεχνικά διαγνωστικά (μοντέλο συσκευής, έκδοση Android, stack traces και χρόνοι φόρτωσης) — ποτέ οικονομικές εγγραφές, ποσά, email ή προσωπικά στοιχεία."
            )
        ),
        LegalSectionData(
            title = t(
                "8. Data Retention, Portability & Account Deletion Policy",
                "8. Πολιτική Διατήρησης, Εξαγωγής & Οριστικής Διαγραφής Λογαριασμού"
            ),
            body = t(
                "• Retention: We retain your account and ledger data only for as long as your account remains active or until you delete specific entries or your entire account.\n• Data Portability: You may export your expenses, incomes, balances, and member settle-up summaries to Excel (.xls), PDF (.pdf), or CSV (.csv) locally on-device anytime.\n• Immediate Self-Service Deletion (In-App & Web): You may permanently delete your account anytime directly in the app (Menu (☰) > My Profile > Delete Account) or via our web deletion portal at https://finsayapp.com/delete-account.html (even if you have uninstalled the app).\n• What Is Deleted vs. Retained: Account deletion immediately and permanently erases your Firebase Authentication credentials, private owner-only profile, owned ledgers, expenses, incomes, budgets, reminders, savings goals, and local device caches. Entries you previously contributed to another user's shared household ledger may remain part of that creator's ledger unless removed, and Google Play Billing purchase records remain with Google as required by tax/accounting law. Residual encrypted infrastructure backups are automatically purged within up to 30 days.\n• Active Subscriptions: Deleting your Finsay account does not automatically cancel a recurring Google Play subscription—please cancel any active subscription in Google Play Settings to prevent future renewals.",
                "• Διατήρηση: Τα δεδομένα διατηρούνται μόνο όσο ο λογαριασμός σας είναι ενεργός ή μέχρι να διαγράψετε εγγραφές ή τον λογαριασμό σας.\n• Φορητότητα Δεδομένων: Μπορείτε οποτεδήποτε να εξάγετε έξοδα, έσοδα, ισολογισμό και εκκαθάριση μελών τοπικά σε αρχείο Excel (.xls), PDF (.pdf) ή CSV (.csv).\n• Άμεση Αυτοεξυπηρετούμενη Διαγραφή (Εντός Εφαρμογής & Web): Μπορείτε να διαγράψετε οριστικά τον λογαριασμό σας ανά πάσα στιγμή από «Μενού (☰) > Το Προφίλ μου > Διαγραφή Λογαριασμού» ή μέσω της ιστοσελίδας https://finsayapp.com/delete-account.html (ακόμα και αν έχετε απεγκαταστήσει την εφαρμογή).\n• Τι Διαγράφεται vs. Τι Διατηρείται: Η διαγραφή λογαριασμού διαγράφει άμεσα και οριστικά τα στοιχεία σύνδεσης (Firebase Auth), το ιδιωτικό προφίλ, τα δικά σας εξοδολόγια, έξοδα, έσοδα, όρια, υπενθυμίσεις, στόχους αποταμίευσης και τοπικά δεδομένα συσκευής. Εγγραφές που είχατε προσθέσει σε κοινό εξοδολόγιο άλλου δημιουργού ενδέχεται να παραμείνουν στο εξοδολόγιό του, ενώ τα παραστατικά πληρωμών Google Play διατηρούνται από την Google βάσει φορολογικής νομοθεσίας. Τυχόν κρυπτογραφημένα αντίγραφα ασφαλείας υποδομής εκκαθαρίζονται αυτόματα εντός 30 ημερών.\n• Ενεργές Συνδρομές: Η διαγραφή λογαριασμού δεν ακυρώνει αυτόματα τυχόν ενεργή περιοδική συνδρομή στο Google Play — παρακαλούμε ακυρώστε την από τις Ρυθμίσεις του Google Play για αποφυγή μελλοντικών χρεώσεων."
            )
        ),
        LegalSectionData(
            title = t(
                "9. Your Privacy Rights Worldwide",
                "9. Τα Δικαιώματά σας Παγκοσμίως"
            ),
            body = t(
                "• EU/EEA, UK & Switzerland (GDPR / UK GDPR / Swiss FADP): You have the right to access, rectify, erase, restrict processing, data portability, object, withdraw consent at any time, and lodge a complaint with your national Data Protection Authority (such as AEPD, CNIL, BfDI, Garante, CNPD, AP, UODO, ANSPDCP, HDPA, UK ICO, or Swiss FDPIC).\n• United States (CCPA/CPRA & State Privacy Laws — CA, VA, CO, CT, UT, TX, OR, MT, DE, IA, NE, NH, NJ, TN, MN, MD, etc.): US residents have the right to know/access personal information, request deletion, correct inaccuracies, obtain a portable copy, appeal denied requests, and receive non-discriminatory treatment. Finsay DOES NOT \"sell\" personal information and DOES NOT \"share\" it for cross-context behavioral advertising.\n• Brazil (LGPD — Law No. 13.709/2018): Brazilian residents have the right to confirm processing, access, correct, anonymize/block/delete unnecessary data, portability, information on sharing, revoke consent, and petition the ANPD.\n• Canada (PIPEDA & Quebec Law 25), Latin America (Mexico ARCO rights / LFPDPPP, Argentina, Colombia, Chile), Australia (APPs) & New Zealand: You may access, correct, delete/cancel your data, withdraw consent, request portability where applicable, and contact your local privacy regulator (OPC/CAI, INAI, OAIC, etc.).\n• Exercising Rights: Use in-app tools or email support@finsayapp.com; we verify and respond within 15–30 days (always within the shorter statutory deadline of your jurisdiction).",
                "• ΕΕ/ΕΟΧ, ΗΒ & Ελβετία (GDPR / UK GDPR / FADP): Έχετε δικαίωμα πρόσβασης, διόρθωσης, διαγραφής, περιορισμού επεξεργασίας, φορητότητας, εναντίωσης, ανάκλησης συγκατάθεσης ανά πάσα στιγμή και υποβολής καταγγελίας στην εθνική Αρχή Προστασίας Δεδομένων της χώρας σας (π.χ. ΑΠΔΠΧ, AEPD, CNIL, BfDI, Garante, CNPD, AP, UODO, ANSPDCP, UK ICO, FDPIC).\n• Ηνωμένες Πολιτείες (CCPA/CPRA & Πολιτειακοί Νόμοι ΗΠΑ — CA, VA, CO, CT, UT, TX κ.ά.): Οι κάτοικοι ΗΠΑ έχουν δικαίωμα γνώσης/πρόσβασης, διαγραφής, διόρθωσης, φορητότητας, προσφυγής κατά απόρριψης αιτήματος και μη διάκρισης. Το Finsay ΔΕΝ «πωλεί» («sell») και ΔΕΝ «κοινοποιεί» («share») προσωπικές πληροφορίες για στοχευμένη διαφήμιση.\n• Βραζιλία (LGPD — Ν. 13.709/2018): Οι κάτοικοι Βραζιλίας έχουν δικαίωμα επιβεβαίωσης επεξεργασίας, πρόσβασης, διόρθωσης, ανωνυμοποίησης/διαγραφής, φορητότητας, ανάκλησης συγκατάθεσης και προσφυγής στην ANPD.\n• Καναδάς (PIPEDA & Quebec Law 25), Λατινική Αμερική (δικαιώματα ARCO Μεξικού, Αργεντινή, Κολομβία, Χιλή), Αυστραλία & Νέα Ζηλανδία: Δικαίωμα πρόσβασης, διόρθωσης, διαγραφής, ανάκλησης συγκατάθεσης και υποβολής καταγγελίας στην αρμόδια αρχή.\n• Άσκηση Δικαιωμάτων: Μέσω της εφαρμογής ή με email στο support@finsayapp.com (απάντηση εντός 15–30 ημερών ή της συντομότερης νόμιμης προθεσμίας της χώρας σας)."
            )
        ),
        LegalSectionData(
            title = t(
                "10. Children's Privacy & Policy Updates",
                "10. Προστασία Ανηλίκων & Τροποποιήσεις Πολιτικής"
            ),
            body = t(
                "• Children's Privacy: Finsay is not directed to children below the applicable digital consent age in their country (13 years in the US under COPPA, UK, and similar jurisdictions; 14–16 years across EU/EEA member states under GDPR Art. 8 and Quebec Law 25; or under 18 without verifiable parental/guardian consent where required under laws such as Brazil's LGPD Art. 14). We do not knowingly collect data from children; contact support@finsayapp.com for immediate deletion.\n• Policy Updates: We may update this Privacy & Deletion Policy to reflect new features or legal requirements. Material changes will be notified in-app or on finsayapp.com.",
                "• Ανήλικοι: Το Finsay δεν απευθύνεται σε παιδιά κάτω από το εκάστοτε νόμιμο όριο ψηφιακής συναίνεσης της χώρας τους (13 ετών σε ΗΠΑ/COPPA, ΗΒ κ.ά., 14–16 ετών στα κράτη-μέλη ΕΕ/ΕΟΧ βάσει GDPR Άρθρου 8 και Quebec Law 25, ή κάτω των 18 χωρίς γονική συναίνεση όπου απαιτείται π.χ. LGPD Βραζιλίας Άρθρο 14). Δεν συλλέγουμε εν γνώσει μας δεδομένα ανηλίκων· επικοινωνήστε στο support@finsayapp.com για άμεση διαγραφή.\n• Τροποποιήσεις: Ενδέχεται να ενημερώνουμε την παρούσα Πολιτική για νέες λειτουργίες ή νομικές απαιτήσεις με σχετική ειδοποίηση εντός εφαρμογής ή στο finsayapp.com."
            )
        )
    )
}

private fun termsOfServiceSections(lang: Localization.Language): List<LegalSectionData> {
    fun t(en: String, el: String) = Localization.tr(lang, en, el)
    return listOf(
        LegalSectionData(
            title = t(
                "1. Acceptance of Terms & Eligibility (Updated: November 2026)",
                "1. Αποδοχή Όρων & Προϋποθέσεις Ηλικίας (Ενημέρωση: Νοέμβριος 2026)"
            ),
            body = t(
                "By downloading, installing, registering for, or using Finsay (finsayapp.com), you agree to be bound by these Terms of Service and our Privacy & Deletion Policy. You must meet the minimum legal age for digital consent in your country (typically 13 to 16 years old, or 18 where full contractual capacity is required without parental/guardian consent) to use Finsay. If you do not agree, do not use the application.",
                "Με τη λήψη, εγκατάσταση, εγγραφή ή χρήση της εφαρμογής Finsay (finsayapp.com), αποδέχεστε ρητά τους παρόντες Όρους Χρήσης και την Πολιτική Απορρήτου & Διαγραφής. Για χρήση της εφαρμογής απαιτείται να πληροίτε το νόμιμο όριο ηλικίας ψηφιακής συναίνεσης της χώρας σας (συνήθως 13 έως 16 ετών, ή 18 όπου απαιτείται πλήρης δικαιοπρακτική ικανότητα χωρίς γονική συναίνεση). Εάν διαφωνείτε, παρακαλούμε μην χρησιμοποιήσετε την εφαρμογή."
            )
        ),
        LegalSectionData(
            title = t(
                "2. Service Description & Strict Financial / Tax Advice Disclaimer",
                "2. Περιγραφή Υπηρεσίας & Αποποίηση Οικονομικής / Φορολογικής Ευθύνης"
            ),
            body = t(
                "Finsay is an informational personal and household expense, income, budget, multi-currency, and split-tracking tool. Finsay DOES NOT provide financial, investment, banking, accounting, legal, or tax advice, nor does it execute payments, currency conversions, or money transfers. Displayed currencies are purely organizational labels; Finsay does not perform regulated foreign-exchange brokerage. You remain solely responsible for verifying all figures, tax obligations, and financial decisions.",
                "Το Finsay αποτελεί ενημερωτικό εργαλείο καταγραφής, οργάνωσης και παρακολούθησης προσωπικού και οικογενειακού προϋπολογισμού, πολλαπλών νομισμάτων και επιμερισμού εξόδων. Το Finsay ΔΕΝ παρέχει χρηματοοικονομικές, επενδυτικές, τραπεζικές, λογιστικές, νομικές ή φορολογικές συμβουλές, ούτε εκτελεί πληρωμές, μεταφορές χρημάτων ή συναλλαγματικές πράξεις. Η επιλογή νομίσματος έχει καθαρά οργανωτικό/ενημερωτικό χαρακτήρα. Ο χρήστης φέρει την αποκλειστική ευθύνη για τον έλεγχο των εγγραφών και των οικονομικών/φορολογικών του αποφάσεων."
            )
        ),
        LegalSectionData(
            title = t(
                "3. Bank Notification Reader Disclaimer (No Open Banking)",
                "3. Αποποίηση Ευθύνης για Ανάγνωση Τραπεζικών Ειδοποιήσεων (Όχι Open Banking)"
            ),
            body = t(
                "• Independent Local Utility: The optional Bank Notification Auto-Catcher reads Android transaction notifications solely on-device after your explicit system authorization. Finsay is NOT affiliated with, endorsed by, or connected to any bank, card issuer, or payment institution, and does NOT operate as an Open Banking / PSD2 / Open Finance Account Information Service Provider (AISP) or Payment Initiation Service Provider (PISP).\n• Best-Effort Accuracy: Because banks worldwide frequently change notification wording and Android battery/OEM policies may delay or restrict background delivery, Finsay cannot guarantee that every transaction will be detected or parsed with 100% accuracy. You must review and confirm every draft before saving and rely on official bank statements for authoritative records.",
                "• Ανεξάρτητη Τοπική Λειτουργία: Η προαιρετική αυτόματη ανίχνευση ειδοποιήσεων συναλλαγών διαβάζει ειδοποιήσεις Android αποκλειστικά τοπικά στη συσκευή μετά από ρητή άδειά σας. Το Finsay ΔΕΝ συνδέεται, ΔΕΝ συνεργάζεται και ΔΕΝ εγκρίνεται από καμία τράπεζα ή ίδρυμα πληρωμών και ΔΕΝ λειτουργεί ως πάροχος Open Banking / PSD2 / Open Finance (AISP ή PISP).\n• Ακρίβεια Βέλτιστης Προσπάθειας: Επειδή οι τράπεζες παγκοσμίως τροποποιούν συχνά τη μορφή των ειδοποιήσεων και οι ρυθμίσεις μπαταρίας του Android ενδέχεται να καθυστερήσουν την παράδοση, το Finsay δεν εγγυάται την ανίχνευση κάθε συναλλαγής ή 100% ακρίβεια ανάγνωσης. Οφείλετε να ελέγχετε κάθε προσχέδιο πριν την αποθήκευση και να βασίζεστε στα επίσημα τραπεζικά σας αντίγραφα."
            )
        ),
        LegalSectionData(
            title = t(
                "4. Receipt OCR, Fiscal QR Lookup & Voice Entry",
                "4. Σάρωση Αποδείξεων (OCR), Φορολογικά QR & Φωνητική Καταχώρηση"
            ),
            body = t(
                "Optical character recognition (OCR), regional fiscal/e-invoicing QR receipt lookups (including direct read-only queries to allowlisted official tax portals such as Greek AADE where applicable), and multilingual voice-to-text parsing are automated convenience features that may occasionally misread text, speech, dates, or totals. Finsay is not affiliated with any tax authority or e-invoicing provider. You are solely responsible for checking and correcting auto-filled values against original receipts before saving.",
                "Η οπτική αναγνώριση χαρακτήρων (OCR), η ανάγνωση υποστηριζόμενων φορολογικών QR (συμπεριλαμβανομένων κλήσεων ανάγνωσης σε εγκεκριμένους επίσημους φορολογικούς παρόχους όπως η ΑΑΔΕ όπου εφαρμόζεται) και η πολύγλωσση φωνητική καταχώρηση αποτελούν αυτοματοποιημένες διευκολύνσεις που ενδέχεται περιστασιακά να περιέχουν σφάλματα αναγνώρισης. Το Finsay δεν συνδέεται με καμία φορολογική αρχή ή πάροχο τιμολόγησης. Έχετε την αποκλειστική ευθύνη ελέγχου των προ-συμπληρωμένων στοιχείων βάσει της πρωτότυπης απόδειξης."
            )
        ),
        LegalSectionData(
            title = t(
                "5. Shared Households, Member Roles & Third-Party Consent",
                "5. Κοινά Εξοδολόγια, Ρόλοι Μελών & Συναίνεση Τρίτων"
            ),
            body = t(
                "When creating or participating in a shared ledger (Creator, Editor, Registrar), you acknowledge that financial entries, split balances, and ledger activity logs are visible to all authorized members of that ledger according to their roles. You represent and warrant that you have obtained appropriate consent before entering another individual's personal information or inviting them to a shared ledger, and you are responsible for managing member access in ledgers you control.",
                "Κατά τη δημιουργία ή συμμετοχή σε κοινό εξοδολόγιο (Δημιουργός, Συντάκτης, Καταχωρητής), αποδέχεστε ότι οι εγγραφές, τα υπόλοιπα εκκαθάρισης και το ιστορικό δραστηριότητας είναι ορατά στα εξουσιοδοτημένα μέλη βάσει του ρόλου τους. Δηλώνετε και εγγυάστε ότι διαθέτετε την απαραίτητη συναίνεση πριν καταχωρήσετε στοιχεία τρίτων προσώπων ή προσκαλέσετε μέλη και είστε υπεύθυνος για τη διαχείριση των δικαιωμάτων πρόσβασης στα εξοδολόγια που διαχειρίζεστε."
            )
        ),
        LegalSectionData(
            title = t(
                "6. Account Security, Optional App Lock & Data Exports",
                "6. Ασφάλεια Λογαριασμού, Κλείδωμα Εφαρμογής & Εξαγωγές Αρχείων"
            ),
            body = t(
                "• Credentials & Local App Lock: You are responsible for safeguarding your sign-in credentials and device. Optional Biometric/PIN App Lock is a local convenience safeguard; if you forget your PIN or lose device biometric access, recovery may require re-authentication or reinstalling the app.\n• Exported Files: When you export reports (Excel, PDF, CSV) and share them via third-party apps (email, messaging, cloud drives), those exported copies leave Finsay's control and their confidentiality becomes your sole responsibility.",
                "• Διαπιστευτήρια & Τοπικό Κλείδωμα: Είστε υπεύθυνος για την ασφάλεια των στοιχείων σύνδεσης και της συσκευής σας. Το προαιρετικό Κλείδωμα με Δακτυλικό Αποτύπωμα/PIN αποτελεί τοπικό μέτρο διευκόλυνσης· σε περίπτωση απώλειας PIN, η ανάκτηση ενδέχεται να απαιτήσει επαναταυτοποίηση ή επανεγκατάσταση.\n• Εξαγόμενα Αρχεία: Όταν εξάγετε αναφορές (Excel, PDF, CSV) και τις κοινοποιείτε εκτός Finsay (email, μηνύματα, cloud), η ασφάλεια και εμπιστευτικότητα των αρχείων αυτών αποτελεί αποκλειστική σας ευθύνη."
            )
        ),
        LegalSectionData(
            title = t(
                "7. Finsay Pro Subscriptions, Renewals & Refunds (Google Play)",
                "7. Συνδρομές Finsay Pro, Ανανεώσεις & Επιστροφές Χρημάτων (Google Play)"
            ),
            body = t(
                "• Billing & Auto-Renewal: Certain advanced features (such as Bank Notification Auto-Catcher, multiple ledgers, and unlimited categories) require a Finsay Pro subscription or lifetime purchase processed exclusively via Google Play Billing. Recurring subscriptions automatically renew unless cancelled in Google Play settings before the end of the current billing period.\n• Refunds & Mandatory Withdrawal Rights: Pricing, cancellations, and refunds are governed by Google Play's billing policies and mandatory consumer protection laws in your country—including EU/EEA & UK 14-day statutory withdrawal rights (subject to digital content immediate-performance rules), Brazil's 7-day right of repentance (CDC Art. 49), US auto-renewal statutes, Canadian/Quebec consumer laws, and Australian Consumer Law.",
                "• Χρεώσεις & Αυτόματη Ανανέωση: Προηγμένες λειτουργίες (όπως αυτόματη ανάγνωση τραπεζικών ειδοποιήσεων, πολλαπλά εξοδολόγια, απεριόριστες κατηγορίες) διατίθενται μέσω Finsay Pro αποκλειστικά μέσω Google Play Billing. Οι περιοδικές συνδρομές ανανεώνονται αυτόματα εκτός αν ακυρωθούν στις ρυθμίσεις Google Play πριν τη λήξη της τρέχουσας περιόδου.\n• Ακυρώσεις & Υποχρεωτικά Δικαιώματα Υπαναχώρησης: Οι τιμές, ακυρώσεις και επιστροφές διέπονται από τους όρους Google Play και την υποχρεωτική νομοθεσία προστασίας καταναλωτή της χώρας σας — συμπεριλαμβανομένου του 14ήμερου δικαιώματος υπαναχώρησης σε ΕΕ/ΕΟΧ & ΗΒ (υπό τους κανόνες άμεσης παροχής ψηφιακού περιεχομένου), του 7ήμερου δικαιώματος υπαναχώρησης στη Βραζιλία (CDC Άρθρο 49), καθώς και της νομοθεσίας ΗΠΑ, Καναδά και Αυστραλίας."
            )
        ),
        LegalSectionData(
            title = t(
                "8. Acceptable Use & Intellectual Property",
                "8. Αποδεκτή Χρήση & Πνευματική Ιδιοκτησία"
            ),
            body = t(
                "You agree not to misuse Finsay, bypass authentication or security rules, attempt unauthorized access to other users' data, reverse-engineer or copy proprietary components except as permitted by mandatory law, or use the app for fraudulent or unlawful purposes. All Finsay trademarks, branding, design, and software remain the intellectual property of Finsay and its creators.",
                "Απαγορεύεται η κατάχρηση της εφαρμογής, η παράκαμψη ταυτοποίησης ή κανόνων ασφαλείας, η μη εξουσιοδοτημένη πρόσβαση σε δεδομένα άλλων χρηστών, η αντίστροφη μηχανική (πέραν όσων επιτρέπει ρητά ο νόμος) και κάθε παράνομη ή παραπλανητική χρήση. Όλα τα σήματα, ο σχεδιασμός και το λογισμικό αποτελούν πνευματική ιδιοκτησία του Finsay και των δημιουργών του."
            )
        ),
        LegalSectionData(
            title = t(
                "9. Disclaimer of Warranties & Limitation of Liability",
                "9. Αποποίηση Εγγυήσεων & Περιορισμός Ευθύνης"
            ),
            body = t(
                "To the fullest extent permitted by applicable law, Finsay is provided \"AS IS\" and \"AS AVAILABLE\" without warranties of uninterrupted operation or error-free parsing. To the maximum extent permitted by law, Finsay and its developers shall not be liable for indirect, incidental, special, punitive, or consequential damages, missed bill reminders, unparsed notifications, or loss of profits/data; aggregate liability shall not exceed the total amount paid by you for Finsay Pro during the twelve (12) months preceding the claim.\n• Global Statutory Carve-Out: Nothing in these Terms excludes or limits liability that cannot legally be excluded under mandatory law (including gross negligence, willful misconduct, fraud, or mandatory statutory consumer guarantees in the EU/EEA, UK, Switzerland, US, Canada, Brazil (CDC), Latin America, Australia, or New Zealand).",
                "Στο μέγιστο βαθμό που επιτρέπει ο νόμος, το Finsay παρέχεται «ΩΣ ΕΧΕΙ» και «ΟΠΩΣ ΔΙΑΤΙΘΕΤΑΙ» χωρίς εγγύηση αδιάλειπτης λειτουργίας ή αλάνθαστης αυτοματοποιημένης ανάλυσης. Το Finsay και οι δημιουργοί του δεν ευθύνονται για έμμεσες, παρεπόμενες ή αποθετικές ζημίες, χαμένες υπενθυμίσεις, μη ανιχνευθείσες ειδοποιήσεις ή απώλεια δεδομένων/κερδών· τυχόν συνολική ευθύνη περιορίζεται στο ποσό που καταβάλατε για το Finsay Pro κατά τους τελευταίους δώδεκα (12) μήνες.\n• Παγκόσμια Επιφύλαξη Αναγκαστικού Δικαίου: Τίποτα στους παρόντες Όρους δεν περιορίζει ευθύνη που δεν επιτρέπεται να αποκλειστεί εκ του νόμου (όπως δόλος, βαριά αμέλεια, απάτη ή αναγκαστικά δικαιώματα καταναλωτών σε ΕΕ/ΕΟΧ, ΗΒ, Ελβετία, ΗΠΑ, Καναδά, Βραζιλία (CDC), Λατινική Αμερική, Αυστραλία ή Νέα Ζηλανδία)."
            )
        ),
        LegalSectionData(
            title = t(
                "10. Termination, Changes, Governing Law & Global Consumer Rights",
                "10. Τερματισμός, Εφαρμοστέο Δίκαιο & Διεθνής Προστασία Καταναλωτή"
            ),
            body = t(
                "• Termination: You may delete your account anytime via Menu (☰) > My Profile > Delete Account or https://finsayapp.com/delete-account.html. We may suspend accounts that materially violate these Terms or threaten platform security.\n• Governing Law & Global Consumer Carve-Out: These Terms are governed by the laws of the Hellenic Republic (Greece) and applicable European Union law, with disputes submitted to the courts of Athens, Greece. However, if you are a consumer residing in the EU/EEA, UK, Switzerland, United States, Canada, Brazil, Latin America, Australia, New Zealand, or any other jurisdiction with mandatory consumer protection laws, nothing in these Terms deprives you of the mandatory protections or statutory court/dispute-resolution rights of your country or state of residence.\n• Contact: support@finsayapp.com.",
                "• Τερματισμός: Μπορείτε να διαγράψετε τον λογαριασμό σας οποτεδήποτε από το «Μενού (☰) > Το Προφίλ μου > Διαγραφή Λογαριασμού» ή το https://finsayapp.com/delete-account.html. Διατηρούμε το δικαίωμα αναστολής λογαριασμών που παραβιάζουν ουσιωδώς τους Όρους ή απειλούν την ασφάλεια.\n• Εφαρμοστέο Δίκαιο & Παγκόσμια Επιφύλαξη Καταναλωτή: Οι παρόντες Όροι διέπονται από το Ελληνικό Δίκαιο και το δίκαιο της Ευρωπαϊκής Ένωσης, με αρμοδιότητα των δικαστηρίων των Αθηνών. Ωστόσο, εάν είστε καταναλωτής με κατοικία σε χώρα της ΕΕ/ΕΟΧ, ΗΒ, Ελβετία, ΗΠΑ, Καναδά, Βραζιλία, Λατινική Αμερική, Αυστραλία, Νέα Ζηλανδία ή άλλη χώρα με αναγκαστικούς κανόνες προστασίας καταναλωτή, τίποτα στους παρόντες Όρους δεν σας στερεί την προστασία ή τη νόμιμη δικαιοδοσία του τόπου κατοικίας σας.\n• Επικοινωνία: support@finsayapp.com."
            )
        )
    )
}

@Composable
private fun LegalSection(title: String, body: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = body,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
