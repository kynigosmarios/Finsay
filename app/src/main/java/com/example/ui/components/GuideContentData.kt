package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.util.Localization

internal data class QuickStartStep(
    val number: Int,
    val title: String,
    val whereLabel: String,
    val description: String,
    val icon: ImageVector,
    val accentColor: Color,
    val actionType: String? = null // "ADD_MEMBER", "SEED_CATEGORIES", "ADD_CATEGORY"
)

internal data class TabGuideSection(
    val id: String,
    val title: String,
    val subtitle: String,
    val locationBadge: String,
    val icon: ImageVector,
    val accentColor: Color,
    val capabilities: List<String>
)

internal data class SmartFeatureItem(
    val id: String,
    val title: String,
    val summary: String,
    val highlights: List<String>,
    val tipText: String?,
    val icon: ImageVector,
    val accentColor: Color
)

internal object GuideContentData {

    fun buildQuickStartSteps(lang: Localization.Language): List<QuickStartStep> {
        fun t(en: String, el: String) = Localization.tr(lang, en, el)
        return listOf(
            QuickStartStep(
                number = 1,
                title = t("Local Mode or Cloud Account", "Τοπική Χρήση ή Λογαριασμός Cloud"),
                whereLabel = t("Sign-In Screen / Settings", "Οθόνη Σύνδεσης / Ρυθμίσεις"),
                description = t(
                    "Start immediately offline on your device without registering, or sign in with Google or Email to sync across devices and invite others to share your expense books. You can start locally and transfer all local data to a new cloud account anytime from Settings.",
                    "Ξεκινήστε αμέσως τοπικά στη συσκευή σας χωρίς εγγραφή (Guest Mode), ή συνδεθείτε με Google / Email για συγχρονισμό μεταξύ συσκευών και πρόσκληση άλλων χρηστών στα εξοδολόγιά σας. Μπορείτε να ξεκινήσετε τοπικά και να μεταφέρετε τα δεδομένα σας σε νέο λογαριασμό Cloud όποτε θελήσετε από τις Ρυθμίσεις."
                ),
                icon = Icons.Default.CloudSync,
                accentColor = Color(0xFF059669)
            ),
            QuickStartStep(
                number = 2,
                title = t("Add Members", "Προσθήκη Μελών"),
                whereLabel = t("Members Tab", "Καρτέλα «Μέλη»"),
                description = t(
                    "Add family members or roommates with their role (Parent, Child, Roommate), color, and voice keywords. In shared cloud books, link each member to their user account so they are automatically pre-selected as the default payer.",
                    "Καταχωρήστε τα άτομα της οικογένειας ή της παρέας (Γονέας, Παιδί, Συγκάτοικος κ.ά.) με χρώμα και λέξεις φωνής. Στα κοινά εξοδολόγια Cloud, συνδέστε κάθε μέλος με τον λογαριασμό του ώστε να προεπιλέγεται αυτόματα ως πληρωτής."
                ),
                icon = Icons.Default.Group,
                accentColor = Color(0xFF0284C7),
                actionType = "ADD_MEMBER"
            ),
            QuickStartStep(
                number = 3,
                title = t("Categories & Budgets", "Κατηγορίες & Όρια"),
                whereLabel = t("Categories Tab", "Καρτέλα «Κατηγορίες»"),
                description = t(
                    "Add the standard categories in 1 tap or create custom expense and income categories with icons, colors, voice keywords, and monthly budget limits for automatic overspending alerts.",
                    "Προσθέστε τις βασικές κατηγορίες με 1 πάτημα ή φτιάξτε δικές σας κατηγορίες εξόδων και εσόδων με εικονίδια, χρώματα, λέξεις-κλειδιά φωνής και μηνιαίο προϋπολογισμό (budget) για έγκαιρες ειδοποιήσεις."
                ),
                icon = Icons.Default.Category,
                accentColor = Color(0xFF059669),
                actionType = "SEED_CATEGORIES"
            ),
            QuickStartStep(
                number = 4,
                title = t("Manage & Share Books", "Εξοδολόγια & Κοινοποίηση"),
                whereLabel = t("Top Bar → Manage Books", "Επάνω Μπάρα / Διαχείριση"),
                description = t(
                    "Rename your active expense book, create separate books (e.g. Home, Personal, Vacation) with any currency, or—with a cloud account—invite verified users by email with roles (Creator, Editor, Registrar).",
                    "Μετονομάστε το εξοδολόγιό σας, δημιουργήστε ξεχωριστά βιβλία (π.χ. Σπίτι, Προσωπικό, Ταξίδι) με το νόμισμα που θέλετε ή—με λογαριασμό Cloud—προσκαλέστε άλλους χρήστες με ρόλους (Δημιουργός, Συντάκτης, Καταχωρητής)."
                ),
                icon = Icons.Default.Book,
                accentColor = Color(0xFF0D9488)
            ),
            QuickStartStep(
                number = 5,
                title = t("First Entry & Daily Limit", "Πρώτη Καταχώρηση & Ημερήσιο Όριο"),
                whereLabel = t("Home Tab", "Καρτέλα «Αρχική»"),
                description = t(
                    "Use the 4 quick buttons on Home to add an Expense or Income, speak naturally with Voice entry, or scan a paper receipt or supported QR code. Check your automatic Suggested Daily Limit inside the green summary card and tap \"?\" for the live breakdown.",
                    "Χρησιμοποιήστε τα 4 γρήγορα κουμπιά στην Αρχική για Έξοδο, Έσοδο, Φωνητική καταχώρηση ή Σάρωση απόδειξης/QR. Δείτε το αυτόματο «Προτεινόμενο ημερήσιο όριο» μέσα στο πράσινο πλαίσιο και πατήστε «?» για την αναλυτική του εξήγηση."
                ),
                icon = Icons.Default.Mic,
                accentColor = Color(0xFF7C3AED)
            ),
            QuickStartStep(
                number = 6,
                title = t("Reminders, Goals, Banks & Backup", "Υπενθυμίσεις, Στόχοι, Τράπεζες & Backup"),
                whereLabel = t("Side Menu & Settings", "Πλευρικό Μενού & Ρυθμίσεις"),
                description = t(
                    "Schedule bill reminders (one-time, weekly, biweekly, monthly, quarterly, or yearly), create savings goals linked directly to your expenses, optionally enable automatic Bank & Wallet notification capture, and export or restore full local backups anytime.",
                    "Ορίστε υπενθυμίσεις λογαριασμών (μία φορά, εβδομαδιαία, 15ήμερη, μηνιαία, τριμηνιαία ή ετήσια), φτιάξτε στόχους αποταμίευσης συνδεδεμένους με τα έξοδα, ενεργοποιήστε (προαιρετικά) τις τραπεζικές ειδοποιήσεις και κάντε εξαγωγή ή επαναφορά αντιγράφου ασφαλείας όποτε θέλετε."
                ),
                icon = Icons.Default.NotificationsActive,
                accentColor = Color(0xFFD97706)
            )
        )
    }

    fun buildTabGuideSections(lang: Localization.Language): List<TabGuideSection> {
        fun t(en: String, el: String) = Localization.tr(lang, en, el)
        return listOf(
            TabGuideSection(
                id = "home",
                title = t("Home", "Αρχική"),
                subtitle = t("Daily limit, fast entry, filters & bulk actions", "Ημερήσιο όριο, γρήγορη καταχώρηση, φίλτρα & μαζικές ενέργειες"),
                locationBadge = t("Bottom Tab 1", "1η Καρτέλα"),
                icon = Icons.Default.Receipt,
                accentColor = Color(0xFF059669),
                capabilities = listOf(
                    t(
                        "View your summary card (Total Expenses, Income, Net Balance & Budget progress bar) and switch between Month, Year, or All Months.",
                        "Δείτε τη σύνοψη στο πράσινο πλαίσιο (Συνολικά Έξοδα, Έσοδα, Καθαρό Υπόλοιπο & μπάρα προϋπολογισμού) και αλλάξτε εύκολα μεταξύ Μήνα, Έτους ή Όλων των μηνών."
                    ),
                    t(
                        "Check your automatic Suggested Daily Limit right inside the green summary card, and tap the \"?\" button next to it to see how your payday cycle, expected income, upcoming & regular bills, savings goals, and today's spending shape your daily amount.",
                        "Δείτε το αυτόματο «Προτεινόμενο ημερήσιο όριο» μέσα στο πράσινο πλαίσιο και πατήστε το κουμπί «?» δεξιά του για να δείτε αναλυτικά τον κύκλο μισθοδοσίας, τα αναμενόμενα έσοδα, τα επερχόμενα πάγια/τακτικούς λογαριασμούς, τους στόχους και τα σημερινά έξοδα."
                    ),
                    t(
                        "Add expenses manually with category, date, single or multi-payer split, beneficiary members, optional receipt photo attachment, bill reminder option, and notes.",
                        "Καταχωρήστε έξοδα χειροκίνητα με κατηγορία, ημερομηνία, πληρωτή (ή πολλαπλούς πληρωτές), επιμερισμό σε μέλη, επισύναψη φωτογραφίας απόδειξης, προαιρετική υπενθύμιση και σημείωση."
                    ),
                    t(
                        "Record household incomes per member and switch cleanly between the Expenses and Income lists.",
                        "Καταχωρήστε έσοδα ανά μέλος και εναλλάξτε άμεσα τη λίστα μεταξύ Εξόδων και Εσόδων."
                    ),
                    t(
                        "Log expenses by voice in your selected language using the Home Voice button, or scan receipts via Camera/Gallery OCR & supported QR codes.",
                        "Καταγράψτε έξοδα με τη φωνή σας στη γλώσσα της εφαρμογής από το κουμπί Φωνής στην Αρχική ή σκανάρετε αποδείξεις με Κάμερα/Συλλογή (OCR) & κωδικούς QR."
                    ),
                    t(
                        "Confirm or dismiss detected bank and digital wallet payment notifications and due bill reminders right from the top banners.",
                        "Επιβεβαιώστε ή απορρίψτε αυτόματα εντοπισμένες ειδοποιήσεις τραπεζών/πορτοφολιών και πάγιων λογαριασμών από το επάνω μέρος."
                    ),
                    t(
                        "Search transactions by text, filter by member or category, or open Advanced Filters (min/max amount, custom date range, payer, and category).",
                        "Αναζητήστε κινήσεις με κείμενο, φιλτράρετε ανά μέλος ή κατηγορία ή ανοίξτε τα Σύνθετα Φίλτρα (εύρος ποσού, εύρος ημερομηνιών, πληρωτής και κατηγορία)."
                    ),
                    t(
                        "Tap any entry to edit, swipe left on an expense to delete (with 5-second Undo), swipe right to repeat today, or long-press entries for Bulk Selection (change category, export, or delete multiple items at once).",
                        "Πατήστε σε μια εγγραφή για επεξεργασία, σύρετε αριστερά για διαγραφή (με 5 δευτ. Αναίρεση), σύρετε δεξιά για «Επανάληψη σήμερα» ή πατήστε παρατεταμένα για Μαζική Επιλογή (αλλαγή κατηγορίας, εξαγωγή ή διαγραφή πολλών κινήσεων μαζί)."
                    ),
                    t(
                        "Long-press the Finsay app icon on your home screen for instant App Shortcuts: Voice Entry, Scan Receipt, or New Expense.",
                        "Πατήστε παρατεταμένα το εικονίδιο του Finsay στην αρχική οθόνη για άμεσες συντομεύσεις: Φωνητική Καταχώρηση, Σάρωση Απόδειξης ή Νέο Έξοδο."
                    )
                )
            ),
            TabGuideSection(
                id = "analytics",
                title = t("Statistics", "Στατιστικά"),
                subtitle = t("Interactive charts, forecasts, budgets & settle-up", "Διαδραστικά γραφήματα, προβλέψεις, budget & εκκαθάριση"),
                locationBadge = t("Bottom Tab 2", "2η Καρτέλα"),
                icon = Icons.Default.PieChart,
                accentColor = Color(0xFF0D9488),
                capabilities = listOf(
                    t(
                        "Switch analysis scope between Month, Year, or All recorded data.",
                        "Επιλέξτε ανάλυση ανά Μήνα, Έτος ή για Όλα τα καταγεγραμμένα δεδομένα."
                    ),
                    t(
                        "Track Budget Alerts when categories approach or exceed their monthly limits.",
                        "Λάβετε ειδοποιήσεις προϋπολογισμού (Budget Alerts) όταν μια κατηγορία πλησιάζει ή ξεπερνά το όριο."
                    ),
                    t(
                        "Inspect KPI totals (Income, Expenses, Net Balance, Savings Rate, Daily Average & Peak Spending Day).",
                        "Δείτε συγκεντρωτικούς δείκτες (Έσοδα, Έξοδα, Καθαρό Υπόλοιπο, Δείκτη Αποταμίευσης, Μέσο Όρο/Ημέρα & Ημέρα αιχμής)."
                    ),
                    t(
                        "Explore the Income & Expenses Over Time bar chart and Expenses by Category pie chart—switchable by Day, Week, Month, Year, or All, synchronized with the top period and with built-in Month/Year navigation.",
                        "Δείτε το ραβδόγραμμα Εσόδων & Εξόδων στον χρόνο και το διάγραμμα πίτας Εξόδων ανά κατηγορία—με επιλογή Ημέρας, Εβδομάδας, Μήνα, Έτους ή Όλων, συγχρονισμένα με την επάνω περίοδο και δικό τους επιλογέα μήνα/έτους."
                    ),
                    t(
                        "Review Month Comparison & End-of-Month Forecast comparing your pace and remaining scheduled bills against the previous month.",
                        "Παρακολουθήστε τη Σύγκριση και Πρόβλεψη Μήνα με εκτίμηση τέλους μήνα βάσει ρυθμού εξόδων και επερχόμενων παγίων."
                    ),
                    t(
                        "Explore breakdowns by Income, Family vs. Children, Members/Payers, Categories, and Savings Goals—tap any item to drill down straight into matching Home transactions.",
                        "Εξερευνήστε αναλύσεις για Έσοδα, Γονείς/Παιδιά, Μέλη/Πληρωτές, Κατηγορίες και Στόχους Αποταμίευσης—πατήστε σε κάθε στοιχείο για άμεσο φιλτράρισμα στην Αρχική."
                    ),
                    t(
                        "Use automatic Settle-Up to see exactly who owes whom and record a settlement transfer in 1 tap (settlements are automatically excluded from real spending totals).",
                        "Χρησιμοποιήστε την Εκκαθάριση Οφειλών (Settle-Up) για να δείτε ποιος χρωστάει σε ποιον και να καταχωρήσετε εξόφληση με 1 πάτημα (οι συμψηφισμοί εξαιρούνται αυτόματα από τα πραγματικά έξοδα)."
                    ),
                    t(
                        "Export and share structured reports to Excel (CSV) and PDF.",
                        "Εξάγετε και μοιραστείτε αναλυτικές αναφορές σε Excel (CSV) και PDF."
                    )
                )
            ),
            TabGuideSection(
                id = "members",
                title = t("Members", "Μέλη"),
                subtitle = t("People, roles & automatic default payer", "Άτομα εξοδολογίου, ρόλοι & προεπιλεγμένος πληρωτής"),
                locationBadge = t("Bottom Tab 3", "3η Καρτέλα"),
                icon = Icons.Default.Group,
                accentColor = Color(0xFF0284C7),
                capabilities = listOf(
                    t(
                        "Add, edit, color-code, and reorder members (Parent, Child, Roommate, etc.).",
                        "Προσθέστε, επεξεργαστείτε, χρωματίστε και αλλάξτε τη σειρά των μελών (Γονέας, Παιδί, Συγκάτοικος κ.ά.)."
                    ),
                    t(
                        "Set custom voice keywords per member for accurate multilingual voice recognition.",
                        "Ορίστε λέξεις-κλειδιά φωνής για κάθε μέλος ώστε να αναγνωρίζεται άμεσα στη φωνητική καταγραφή."
                    ),
                    t(
                        "In shared cloud books, link each member to a connected user account so their expenses automatically pre-select them as Payer.",
                        "Στα κοινά εξοδολόγια Cloud, συνδέστε κάθε μέλος με λογαριασμό χρήστη ώστε όταν αυτός καταχωρεί έξοδα να προεπιλέγεται αυτόματα ως Πληρωτής."
                    ),
                    t(
                        "Move removed members to the Recycle Bin and restore or permanently delete them anytime.",
                        "Ανακτήστε ή διαγράψτε οριστικά παλαιότερα μέλη από τον Κάδο Ανακύκλωσης."
                    )
                )
            ),
            TabGuideSection(
                id = "categories",
                title = t("Categories", "Κατηγορίες"),
                subtitle = t("Custom icons, colors, income categories & budgets", "Εικονίδια, χρώματα, κατηγορίες εσόδων & budget"),
                locationBadge = t("Bottom Tab 4", "4η Καρτέλα"),
                icon = Icons.Default.Category,
                accentColor = Color(0xFF7C3AED),
                capabilities = listOf(
                    t(
                        "Manage both Expense Categories and Income Categories using the switcher at the top.",
                        "Διαχειριστείτε τόσο Κατηγορίες Εξόδων όσο και Κατηγορίες Εσόδων από τον επιλογέα στο επάνω μέρος."
                    ),
                    t(
                        "Free edition allows up to 8 active Expense Categories and 5 Income Categories—upgrade to Finsay Pro for unlimited categories.",
                        "Στη δωρεάν έκδοση επιτρέπονται έως 8 ενεργές Κατηγορίες Εξόδων και 5 Εσόδων—με το Finsay Pro έχετε απεριόριστες κατηγορίες."
                    ),
                    t(
                        "Customize icons, badge colors, ledger font colors, display order, and voice keywords for both expenses and incomes.",
                        "Προσαρμόστε εικονίδιο, χρώμα κάρτας, χρώμα γραμματοσειράς, σειρά εμφάνισης και λέξεις-κλειδιά φωνής."
                    ),
                    t(
                        "Set monthly budget caps on expense categories for live progress bars and overspending alerts (income categories do not require a budget).",
                        "Ορίστε μηνιαίο όριο (budget) στις κατηγορίες εξόδων για μπάρες προόδου και ειδοποιήσεις υπέρβασης (στις κατηγορίες εσόδων δεν απαιτείται budget)."
                    ),
                    t(
                        "Restore deleted categories anytime from the Category Recycle Bin.",
                        "Επαναφέρετε διαγραμμένες κατηγορίες ανά πάσα στιγμή από τον Κάδο Ανακύκλωσης."
                    )
                )
            ),
            TabGuideSection(
                id = "households",
                title = t("Expense Books & Sharing", "Εξοδολόγια & Κοινοποίηση"),
                subtitle = t("Multiple books, cloud sync, user invites & history", "Πολλαπλά βιβλία, cloud συγχρονισμός & προσκλήσεις χρηστών"),
                locationBadge = t("Top Bar & Menu", "Επάνω Μπάρα & Μενού"),
                icon = Icons.Default.Book,
                accentColor = Color(0xFF047857),
                capabilities = listOf(
                    t(
                        "Quickly switch your active expense book from the top bar or check real-time Cloud Sync status with manual refresh (when signed in).",
                        "Αλλάξτε ενεργό εξοδολόγιο από την επάνω μπάρα και ελέγξτε/ανανεώστε τον συγχρονισμό Cloud με ένα πάτημα (όταν είστε συνδεδεμένοι)."
                    ),
                    t(
                        "Open the Activity History bell to see who added, updated, or deleted items in shared books.",
                        "Ανοίξτε το Ιστορικό Δραστηριότητας (καμπανάκι) για να βλέπετε ποιος πρόσθεσε ή άλλαξε κάθε εγγραφή στα κοινά βιβλία."
                    ),
                    t(
                        "Create, rename, pick a custom currency (€, $, £, CHF, etc.), clear data, or delete books in Manage Expense Books.",
                        "Δημιουργήστε νέα εξοδολόγια, μετονομάστε τα, επιλέξτε νόμισμα (€, $, £, CHF κ.λπ.), καθαρίστε δεδομένα ή διαγράψτε βιβλία από τη «Διαχείριση εξοδολογίων»."
                    ),
                    t(
                        "Cloud Account Sharing: Sign in or create a free account to invite verified users (family, partners, roommates) by email, assign roles (Creator, Editor, Registrar), and link each user's default payer.",
                        "Κοινοποίηση με Λογαριασμό Cloud: Δημιουργώντας δωρεάν λογαριασμό μπορείτε να προσκαλέσετε άλλους χρήστες (οικογένεια, σύντροφο, συγκατοίκους) μέσω email, να ορίσετε ρόλους (Δημιουργός, Συντάκτης, Καταχωρητής) και να συγχρονίζεστε σε πραγματικό χρόνο."
                    )
                )
            ),
            TabGuideSection(
                id = "reminders",
                title = t("Bill Reminders", "Υπενθυμίσεις"),
                subtitle = t("Scheduled alerts for rent, utilities & subscriptions", "Προγραμματισμένοι λογαριασμοί & συνδρομές"),
                locationBadge = t("Side Menu", "Πλευρικό Μενού"),
                icon = Icons.Default.NotificationsActive,
                accentColor = Color(0xFFD97706),
                capabilities = listOf(
                    t(
                        "Create bill reminders with Once, Weekly, Biweekly, Monthly, Quarterly, or Yearly frequency.",
                        "Προγραμματίστε πάγιους λογαριασμούς με συχνότητα Μία φορά, Εβδομαδιαία, Δεκαπενθήμερη, Μηνιαία, Τριμηνιαία ή Ετήσια."
                    ),
                    t(
                        "Pick the exact date or day, starting month (for quarterly/yearly), and time (hour & minute) for the alert.",
                        "Επιλέξτε την ακριβή ημερομηνία ή ημέρα, τον μήνα εκκίνησης (για τριμηνιαία/ετήσια) και την ώρα υπενθύμισης."
                    ),
                    t(
                        "Active scheduled bills are automatically factored into your Suggested Daily Limit and End-of-Month Forecast.",
                        "Οι ενεργοί προγραμματισμένοι λογαριασμοί συνυπολογίζονται αυτόματα στο Προτεινόμενο Ημερήσιο Όριο και στην Πρόβλεψη Μήνα."
                    ),
                    t(
                        "Receive a reminder banner at the scheduled day & time, log the pre-filled expense in 1 tap, or pause, edit, and delete reminders anytime.",
                        "Η κάρτα υπενθύμισης εμφανίζεται τη μέρα και ώρα που ορίσατε με καταχώρηση σε 1 πάτημα, ενώ μπορείτε να κάνετε παύση, επεξεργασία ή διαγραφή ανά πάσα στιγμή."
                    )
                )
            ),
            TabGuideSection(
                id = "goals",
                title = t("Savings Goals", "Στόχοι Αποταμίευσης"),
                subtitle = t("Targets linked directly to Expenses & Statistics", "Συνδεδεμένοι άμεσα με Έξοδα & Στατιστικά"),
                locationBadge = t("Side Menu", "Πλευρικό Μενού"),
                icon = Icons.Default.Savings,
                accentColor = Color(0xFF10B981),
                capabilities = listOf(
                    t(
                        "Create savings goals with target amount, calendar deadline, notes, or quick-start templates. Goals with a target date are also automatically reserved in your Suggested Daily Limit.",
                        "Δημιουργήστε στόχους με ποσό στόχου, προθεσμία από ημερολόγιο, σημείωση ή έτοιμα πρότυπα. Οι στόχοι με προθεσμία δεσμεύονται αυτόματα και στο Προτεινόμενο Ημερήσιο Όριο."
                    ),
                    t(
                        "Tap Deposit to transfer money into any goal, choosing the amount, payer member, and optional note.",
                        "Πατήστε «Κατάθεση» για να περάσετε χρήματα σε έναν στόχο επιλέγοντας ποσό, πληρωτή και προαιρετική σημείωση."
                    ),
                    t(
                        "Every deposit automatically creates a matching expense under \"Savings & Goals\" so it appears immediately on Home and in Statistics.",
                        "Κάθε κατάθεση καταχωρείται αυτόματα και ως έξοδο στην κατηγορία «Αποταμίευση & Στόχοι», ώστε να φαίνεται αμέσως στην Αρχική και στα Στατιστικά."
                    ),
                    t(
                        "Two-way sync: editing or deleting a goal-deposit expense on Home automatically updates the linked goal's balance.",
                        "Αμφίδρομος συγχρονισμός: αν αλλάξετε ποσό ή διαγράψετε την κατάθεση από τα Έξοδα, ενημερώνεται αυτόματα και ο αντίστοιχος στόχος."
                    )
                )
            ),
            TabGuideSection(
                id = "profile_settings",
                title = t("Local Mode, Profile & Settings", "Τοπική Χρήση, Προφίλ & Ρυθμίσεις"),
                subtitle = t("Guest mode, backups, account, theme & security", "Guest mode, αντίγραφα, λογαριασμός, θέμα & ασφάλεια"),
                locationBadge = t("Side Menu & Avatar", "Πλευρικό Μενού & Άβαταρ"),
                icon = Icons.Default.Settings,
                accentColor = Color(0xFF475569),
                capabilities = listOf(
                    t(
                        "Local (Guest) Mode & Account Switch: Use Finsay fully offline without signing up. Anytime from Settings → Sign In / Sign Up, log into an existing cloud account or register a new one—choosing whether to transfer your local data to the cloud or start fresh. Local and cloud accounts stay strictly isolated.",
                        "Τοπική Χρήση (Guest Mode) & Μετάβαση στο Cloud: Χρησιμοποιήστε το Finsay εντελώς τοπικά χωρίς εγγραφή. Από Ρυθμίσεις → Sign In / Sign Up μπορείτε να συνδεθείτε ή να φτιάξετε λογαριασμό Cloud και να επιλέξετε αν θέλετε να μεταφερθούν τα τοπικά σας δεδομένα ή να ξεκινήσετε από την αρχή. Τα τοπικά δεδομένα δεν αναμειγνύονται ποτέ με άλλους λογαριασμούς."
                    ),
                    t(
                        "Backup & Restore: Under Settings → Backup & Restore, export a complete local backup file (.json) of all your expenses, incomes, categories, members, recurring bills, and savings goals—perfect for moving to a new phone—or restore from a previous backup.",
                        "Εξαγωγή & Επαναφορά Δεδομένων: Από Ρυθμίσεις → Εξαγωγή & Επαναφορά Δεδομένων, αποθηκεύστε πλήρες αντίγραφο ασφαλείας (.json) με όλα τα έξοδα, έσοδα, κατηγορίες, μέλη, πάγια και στόχους (ιδανικό αν αλλάξετε συσκευή) ή επαναφέρετε από παλαιότερο αρχείο."
                    ),
                    t(
                        "Profile: Update personal details and avatar photo, review account stats, manage Pro access, sign out, or delete your account.",
                        "Προφίλ: Ενημερώστε τα προσωπικά στοιχεία και τη φωτογραφία σας, δείτε στατιστικά, διαχειριστείτε την έκδοση Pro, αποσυνδεθείτε ή διαγράψτε τον λογαριασμό."
                    ),
                    t(
                        "Settings & Security: Switch Light / Dark / System theme, choose from 10 supported languages, enable optional App Lock (Biometrics / 4-digit PIN), and toggle Quick Launch Chooser.",
                        "Ρυθμίσεις & Ασφάλεια: Επιλέξτε Θέμα (Ανοιχτό / Σκούρο / Συστήματος), 10 υποστηριζόμενες γλώσσες, προαιρετικό Κλείδωμα Εφαρμογής (Βιομετρικά / 4-ψήφιο PIN) και γρήγορο μενού εκκίνησης."
                    ),
                    t(
                        "Notifications, Widgets & Support: Configure Evening Daily Reminder, enable optional Bank & Wallet Auto-Catcher (with per-merchant category memory), pin a Home Screen Quick-Add Widget/Tile, contact Support, and review Terms & Privacy Policy.",
                        "Ειδοποιήσεις, Widgets & Υποστήριξη: Ρυθμίστε βραδινή υπενθύμιση, ενεργοποιήστε τον Αυτόματο Εντοπισμό Τραπεζών (με μνήμη κατηγορίας ανά έμπορο), προσθέστε Widget στην αρχική οθόνη, επικοινωνήστε με την Υποστήριξη και διαβάστε Όρους & Απόρρητο."
                    )
                )
            ),
            TabGuideSection(
                id = "finsay_pro",
                title = t("Finsay Pro", "Finsay Pro"),
                subtitle = t("Full power, automation & unlimited tools", "Όλες οι έξυπνες λειτουργίες χωρίς περιορισμούς"),
                locationBadge = t("Subscription / Lifetime", "Συνδρομή / Εφάπαξ"),
                icon = Icons.Default.Star,
                accentColor = Color(0xFFD97706),
                capabilities = listOf(
                    t(
                        "What is Finsay Pro? The upgraded edition of Finsay that removes Free limits and unlocks all smart automation and reporting tools—available for both Cloud accounts and Local (Guest) users via Google Play.",
                        "Τι είναι το Finsay Pro; Είναι η αναβαθμισμένη έκδοση του Finsay που καταργεί τα όρια της δωρεάν έκδοσης και ξεκλειδώνει όλους τους έξυπνους αυτοματισμούς—διαθέσιμο τόσο για χρήστες Cloud όσο και για τοπικούς (Guest) χρήστες μέσω Google Play."
                    ),
                    t(
                        "Plans & Pricing: Monthly 2.99€/month • Yearly 29€/year (Popular — save over 19%) • Lifetime 49€ (one-time payment, forever).",
                        "Κόστος & Πακέτα: Μηνιαία 2,99€/μήνα • Ετήσια 29€/έτος (Δημοφιλές — εξοικονόμηση άνω του 19%) • Lifetime 49€ (εφάπαξ πληρωμή για πάντα)."
                    ),
                    t(
                        "Unlimited Expense & Income Categories (Free edition includes up to 8 active expense categories and 5 income categories).",
                        "Απεριόριστες Κατηγορίες Εξόδων & Εσόδων (η δωρεάν έκδοση επιτρέπει έως 8 κατηγορίες εξόδων και 5 εσόδων)."
                    ),
                    t(
                        "Unlimited Receipt Scanner with Camera & Gallery OCR and supported fiscal QR recognition (Free edition includes 10 scans per month; Voice Input is unlimited on Free).",
                        "Απεριόριστη Σάρωση Αποδείξεων με Κάμερα, Συλλογή (OCR) & φορολογικά QR (η δωρεάν έκδοση περιλαμβάνει 10 σαρώσεις τον μήνα· η Φωνητική Καταχώρηση είναι απεριόριστη και στο δωρεάν πλάνο)."
                    ),
                    t(
                        "Automatic Bank & Wallet Notification Catcher for expenses and incomes worldwide.",
                        "Αυτόματος Αναγνώστης Τραπεζικών Ειδοποιήσεων (παγκόσμιες τράπεζες & ψηφιακά πορτοφόλια) για έξοδα και έσοδα."
                    ),
                    t(
                        "Multiple independent Expense Books with custom currencies & Unlimited Members (Free: 1 book & up to 4 members).",
                        "Πολλαπλά ανεξάρτητα Εξοδολόγια με επιλογή νομίσματος & Απεριόριστα Μέλη (δωρεάν: 1 βιβλίο & έως 4 μέλη)."
                    ),
                    t(
                        "Unlimited Savings Goals (Free: 2 active) and Unlimited Bill Reminders / Standing Orders (Free: 3 active).",
                        "Απεριόριστοι Στόχοι Αποταμίευσης (δωρεάν: 2 ενεργοί) & Απεριόριστες Υπενθυμίσεις / Πάγιες Εντολές (δωρεάν: 3 ενεργές)."
                    ),
                    t(
                        "Proportional Expense Split (e.g. 60%-40% or 50%-50%-0%-0%) for all months or specific months, plus 1 Pro for the whole household (share your Pro with all members of one household).",
                        "Αναλογικός Επιμερισμός Εξόδων (π.χ. 60%-40% ή 50%-50%-0%-0%) για όλους τους μήνες ή συγκεκριμένους μήνες, και 1 Pro για όλο το Σπίτι (μοιραστείτε το Pro με όλα τα μέλη ενός εξοδολογίου)."
                    ),
                    t(
                        "Export detailed financial reports to PDF and Excel (CSV).",
                        "Εξαγωγή αναλυτικών οικονομικών αναφορών σε PDF & Excel (CSV)."
                    )
                )
            )
        )
    }

    fun buildSmartFeatureItems(lang: Localization.Language): List<SmartFeatureItem> {
        fun t(en: String, el: String) = Localization.tr(lang, en, el)
        return listOf(
            SmartFeatureItem(
                id = "daily_limit",
                title = t("Suggested Daily Limit", "Προτεινόμενο Ημερήσιο Όριο"),
                summary = t(
                    "Displayed right inside the Home green card, it automatically calculates how much you can comfortably spend today based on your real income and expense history—no manual setup required.",
                    "Εμφανίζεται μέσα στο πράσινο πλαίσιο της Αρχικής και υπολογίζει αυτόματα πόσα μπορείτε να ξοδέψετε σήμερα με ασφάλεια, βάσει του πραγματικού ιστορικού εσόδων και εξόδων σας—χωρίς καμία ρύθμιση."
                ),
                highlights = listOf(
                    t(
                        "Auto-detects your typical payday cycle (e.g. paid on the 11th → cycle runs 11th to 10th), anticipates regular household salaries with a built-in safety cutoff, and falls back to previous period surplus or monthly budgets when needed.",
                        "Αναγνωρίζει αυτόματα τον κύκλο μισθοδοσίας σας (π.χ. πληρωμή στις 11 → κύκλος 11 έως 10), προβλέπει τακτικά έσοδα με δικλείδα ασφαλείας και αξιοποιεί τυχόν υπόλοιπο προηγούμενης περιόδου ή τον μηνιαίο προϋπολογισμό."
                    ),
                    t(
                        "Automatically sets aside upcoming official recurring bills, regular monthly bills detected from your history (like rent or utilities), and deadline-based savings goals.",
                        "Κρατάει αυτόματα στην άκρη επερχόμενα πάγια, τακτικούς λογαριασμούς που εντοπίζει από το ιστορικό σας (π.χ. ενοίκιο, ρεύμα) και στόχους αποταμίευσης με προθεσμία."
                    ),
                    t(
                        "Subtracts today's everyday spending 1-to-1 while ensuring paying a fixed bill or making a savings goal deposit today never wipes out your daily limit.",
                        "Αφαιρεί άμεσα 1-προς-1 τα σημερινά καθημερινά έξοδα, ενώ πάγια ή καταθέσεις σε στόχους που γίνονται σήμερα δεν μηδενίζουν το ημερήσιο όριό σας."
                    )
                ),
                tipText = t(
                    "Tap the small \"?\" button next to the amount on Home anytime to see the exact live breakdown.",
                    "Πατήστε το μικρό κουμπί «?» δίπλα στο ποσό στην Αρχική για να βλέπετε πάντα την αναλυτική εξήγηση."
                ),
                icon = Icons.AutoMirrored.Filled.TrendingUp,
                accentColor = Color(0xFF059669)
            ),
            SmartFeatureItem(
                id = "local_guest_backup",
                title = t("Local Mode, Cloud Upgrade & Backups", "Τοπική Χρήση, Cloud & Αντίγραφα"),
                summary = t(
                    "Use Finsay completely offline on your phone without an account, keep portable backup files, or upgrade to a cloud account anytime to sync across devices and share books with others.",
                    "Χρησιμοποιήστε το Finsay εντελώς τοπικά στο κινητό χωρίς εγγραφή, κρατήστε φορητά αντίγραφα ασφαλείας ή δημιουργήστε λογαριασμό Cloud όποτε θέλετε για συγχρονισμό και κοινά εξοδολόγια."
                ),
                highlights = listOf(
                    t(
                        "Guest / Local Mode: Tap \"Continue locally\" on the sign-in screen to use the app offline on your device. Local users can also unlock Finsay Pro via Google Play.",
                        "Τοπική Χρήση (Guest Mode): Ξεκινήστε κατευθείαν τοπικά από την οθόνη σύνδεσης χωρίς λογαριασμό. Οι τοπικοί χρήστες μπορούν επίσης να αποκτήσουν Finsay Pro μέσω Google Play."
                    ),
                    t(
                        "Export & Restore Backups: Save all data to a single .json backup file from Settings → Backup & Restore and import it on a new phone anytime.",
                        "Εξαγωγή & Επαναφορά Δεδομένων: Αποθηκεύστε όλα τα δεδομένα σε ένα αρχείο αντιγράφου (.json) από Ρυθμίσεις → Εξαγωγή & Επαναφορά και μεταφέρετέ τα εύκολα σε νέα συσκευή."
                    ),
                    t(
                        "Safe Cloud Transition: Creating a new cloud account lets you choose whether to transfer all local data to the cloud or start fresh—and signing into another account keeps local and cloud data strictly separate.",
                        "Ασφαλής Μετάβαση στο Cloud: Όταν κάνετε εγγραφή σε νέο λογαριασμό, επιλέγετε αν θα μεταφερθούν τα τοπικά σας δεδομένα στο Cloud ή αν θα ξεκινήσετε από την αρχή—ενώ τα δεδομένα διαφορετικών λογαριασμών δεν αναμειγνύονται ποτέ."
                    )
                ),
                tipText = t(
                    "Create a free cloud account anytime from Settings → Sign In / Sign Up to invite family or roommates.",
                    "Δημιουργήστε δωρεάν λογαριασμό όποτε θέλετε από Ρυθμίσεις → Sign In / Sign Up για να προσκαλέσετε μέλη."
                ),
                icon = Icons.Default.Backup,
                accentColor = Color(0xFF0D9488)
            ),
            SmartFeatureItem(
                id = "voice",
                title = t("Voice Entry", "Φωνητική Καταχώρηση"),
                summary = t(
                    "Speak naturally in your app language to log an expense in seconds—amount, category, payer, and split members are parsed automatically before you confirm.",
                    "Πείτε το έξοδο με φυσικό λόγο στη γλώσσα σας και η εφαρμογή αναγνωρίζει αυτόματα ποσό, κατηγορία, πληρωτή και μέλη σε λίγα δευτερόλεπτα."
                ),
                highlights = listOf(
                    t(
                        "Recognizes amounts with decimals, categories, payer prefixes, and beneficiary members across supported languages.",
                        "Αναγνωρίζει ποσά με δεκαδικά, λέξεις-κλειδιά κατηγοριών, ποιος πλήρωσε και για ποιον σε όλες τις υποστηριζόμενες γλώσσες."
                    ),
                    t(
                        "Always shows an editable confirmation card before saving.",
                        "Εμφανίζει πάντα κάρτα επιβεβαίωσης για έλεγχο ή τροποποίηση πριν την αποθήκευση."
                    )
                ),
                tipText = t(
                    "Try saying: \"24.50 euros supermarket paid by Alex\" or \"12 euros coffee for Anna\"",
                    "Παράδειγμα: «24,50 ευρώ σούπερ μάρκετ πλήρωσε ο Αλέξης» ή «12 ευρώ καφές για τη Μαρία»"
                ),
                icon = Icons.Default.Mic,
                accentColor = Color(0xFF7C3AED)
            ),
            SmartFeatureItem(
                id = "receipt",
                title = t("Receipt & QR Scanner", "Σάρωση Αποδείξεων & QR"),
                summary = t(
                    "Point your camera at a printed receipt or supported fiscal QR code—or pick a receipt photo from your gallery—to auto-fill total amount, merchant name, and date.",
                    "Σαρώστε έντυπες αποδείξεις με την κάμερα ή επιλέξτε φωτογραφία από τη συλλογή σας (ή υποστηριζόμενο QR) για άμεση συμπλήρωση καταστήματος, ποσού και ημερομηνίας."
                ),
                highlights = listOf(
                    t(
                        "Supports printed receipt text OCR and supported fiscal/e-invoicing QR codes.",
                        "Υποστηρίζει οπτική αναγνώριση κειμένου (OCR) και υποστηριζόμενους φορολογικούς κωδικούς QR."
                    ),
                    t(
                        "Smart merchant learning remembers your preferred category per store or tax ID.",
                        "Έξυπνη εκμάθηση: θυμάται την κατηγορία που επιλέγετε για κάθε κατάστημα ή φορολογικό αναγνωριστικό."
                    )
                ),
                tipText = null,
                icon = Icons.Default.CameraAlt,
                accentColor = Color(0xFF059669)
            ),
            SmartFeatureItem(
                id = "bank_auto",
                title = t("Bank Push Reader", "Τραπεζικές Ειδοποιήσεις"),
                summary = t(
                    "Optionally reads payment and deposit notifications from major banks and digital wallets worldwide (Google Wallet, Samsung Wallet, Revolut, Wise, N26, PayPal, local & international banks) to prepare expenses and incomes automatically.",
                    "Εντοπίζει ειδοποιήσεις πληρωμών και καταθέσεων από τράπεζες και ψηφιακά πορτοφόλια παγκοσμίως (Google Wallet, Samsung Wallet, Revolut, Wise, N26, PayPal, τοπικές και διεθνείς τράπεζες) και τις ετοιμάζει για καταχώρηση με 1 πάτημα."
                ),
                highlights = listOf(
                    t(
                        "Automatically distinguishes expenses from incoming credits/deposits while filtering out spam, promos, and OTP alerts.",
                        "Ξεχωρίζει αυτόματα τα Έξοδα από τα Έσοδα (πιστώσεις/καταθέσεις) και αγνοεί προσφορές, διαφημίσεις και κωδικούς OTP."
                    ),
                    t(
                        "Scoped strictly to the active expense book—nothing is saved silently until you confirm.",
                        "Τίποτα δεν αποθηκεύεται χωρίς την έγκρισή σας—επιλέγετε Καταχώρηση ή Αγνόηση."
                    )
                ),
                tipText = t(
                    "Enable or disable anytime under Menu → Settings (Finsay Pro feature).",
                    "Ενεργοποιείται ή απενεργοποιείται ανά πάσα στιγμή από Μενού → Ρυθμίσεις (δυνατότητα Finsay Pro)."
                ),
                icon = Icons.Default.NotificationsNone,
                accentColor = Color(0xFF0284C7)
            ),
            SmartFeatureItem(
                id = "goals_sync",
                title = t("Goals & Cashflow Sync", "Στόχοι & Συγχρονισμός"),
                summary = t(
                    "Money put aside for your goals is part of your real cashflow—never isolated from your budget or daily limit.",
                    "Τα χρήματα που αποταμιεύετε στους στόχους αποτυπώνονται άμεσα στις κινήσεις, στα στατιστικά και στο ημερήσιο όριό σας."
                ),
                highlights = listOf(
                    t(
                        "Depositing into a goal logs an expense under \"Savings & Goals\" automatically.",
                        "Κάθε κατάθεση σε στόχο δημιουργεί αυτόματα έξοδο στην κατηγορία «Αποταμίευση & Στόχοι»."
                    ),
                    t(
                        "Visible on Home, in Category Breakdown, and in the dedicated Savings Goals card in Statistics.",
                        "Εμφανίζεται στην Αρχική, στην ανάλυση κατηγοριών και στην κάρτα Στόχων στα Στατιστικά."
                    )
                ),
                tipText = t(
                    "Editing or deleting the deposit on Home keeps the goal progress in sync.",
                    "Αν επεξεργαστείτε ή διαγράψετε την κατάθεση από την Αρχική, ενημερώνεται αυτόματα και ο στόχος."
                ),
                icon = Icons.Default.Savings,
                accentColor = Color(0xFF10B981)
            ),
            SmartFeatureItem(
                id = "roles_settle",
                title = t("Shared Books & Settle-Up", "Κοινά Βιβλία & Εκκαθάριση"),
                summary = t(
                    "With a cloud account, invite family, partners, or roommates to collaborate in real time with role-based permissions, Activity History, and fair debt settlement.",
                    "Με λογαριασμό Cloud, προσκαλέστε οικογένεια, σύντροφο ή συγκατοίκους για συνεργασία σε πραγματικό χρόνο, Ιστορικό Δραστηριότητας, σαφή δικαιώματα και αυτόματο υπολογισμό οφειλών."
                ),
                highlights = listOf(
                    t(
                        "Creator: full control, sharing & deletion. Editor: full expense, member, category, goal & reminder management. Registrar: fast expense/income logging.",
                        "Δημιουργός: πλήρης διαχείριση, κοινοποίηση & διαγραφή. Συντάκτης: πλήρης διαχείριση εξόδων, μελών, κατηγοριών, στόχων & υπενθυμίσεων. Καταχωρητής: γρήγορη προσθήκη εξόδων/εσόδων."
                    ),
                    t(
                        "Settle-Up calculates who owes whom and records repayment transfers in 1 tap.",
                        "Η Εκκαθάριση Οφειλών δείχνει ποιος χρωστάει σε ποιον και καταχωρεί την εξόφληση με 1 πάτημα."
                    )
                ),
                tipText = null,
                icon = Icons.Default.SwapHoriz,
                accentColor = Color(0xFF0D9488)
            ),
            SmartFeatureItem(
                id = "export_cloud",
                title = t("Cloud Sync, Bulk Tools & Reports", "Cloud, Μαζικές Ενέργειες & Αναφορές"),
                summary = t(
                    "Your books stay synchronized across devices with fast bulk editing, undo protection, and clean financial exports.",
                    "Τα δεδομένα σας συγχρονίζονται με ασφάλεια μεταξύ συσκευών, με γρήγορη μαζική επεξεργασία, αναίρεση διαγραφών και αναλυτικές εξαγωγές."
                ),
                highlights = listOf(
                    t(
                        "Live Firestore synchronization with instant manual refresh from the top bar when signed in.",
                        "Ζωντανός συγχρονισμός μεταξύ συσκευών και χειροκίνητη ανανέωση από το επάνω σύμβολο cloud όταν είστε συνδεδεμένοι."
                    ),
                    t(
                        "Long-press entries on Home for Bulk Selection (change category, export, or delete multiple items) plus a 5-second Undo banner after any single deletion.",
                        "Παρατεταμένο πάτημα στην Αρχική για Μαζική Επιλογή (αλλαγή κατηγορίας, εξαγωγή ή διαγραφή πολλών κινήσεων) και μπάρα Αναίρεσης (5 δευτ.) μετά από διαγραφή."
                    ),
                    t(
                        "Export clean Excel (CSV) and PDF summaries directly from Statistics or Bulk Selection.",
                        "Εξαγωγή αναλυτικών αναφορών σε Excel (CSV) και PDF μέσα από τα Στατιστικά ή τη Μαζική Επιλογή."
                    )
                ),
                tipText = null,
                icon = Icons.Default.CloudSync,
                accentColor = Color(0xFFD97706)
            )
        )
    }
}
