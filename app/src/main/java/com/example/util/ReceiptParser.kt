package com.example.util

import com.example.data.entity.ExpenseCategory
import com.google.mlkit.vision.text.Text
import java.util.Locale

data class ParsedReceiptData(
    val title: String,
    val amount: Double,
    val timestamp: Long,
    val suggestedCategoryName: String,
    val merchantAfm: String = "",
    val rawExtractedText: String = "",
    val isFromQr: Boolean = false,
    val debugDiagnosticCode: String = ""
)

object ReceiptParser {

    private data class KnownMerchant(
        val displayName: String,
        val defaultCategory: String
    )

    private val GREEK_KNOWN_MERCHANTS = mapOf(
        // Supermarkets & Groceries
        "ΣΚΛΑΒΕΝΙΤΗΣ" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "ΣΚΛΑΒΕΝΙΤΗ" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "SKLAVENITIS" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "SKLAVENITI" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "EKAABENITHC" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "EKLABENITHC" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "EKAABENITHE" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "EKLABENITHE" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "SKAABENITHC" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "SKLABENITHC" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "ZKLABENITHC" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "ZKAABENITHC" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "ΕΛΛΗΝΙΚΕΣ ΥΠΕΡΑΓΟΡΕΣ" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "ELLINIKES YPERAGORES" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "EAAHNIKEC YTEPATOPEL" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "EAAHNIKEC" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "YTEPATOPEL" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "ΑΒ ΒΑΣΙΛΟΠΟΥΛΟΣ" to KnownMerchant("ΑΒ Βασιλόπουλος", "Σούπερ Μάρκετ"),
        "AB VASSILOPOULOS" to KnownMerchant("ΑΒ Βασιλόπουλος", "Σούπερ Μάρκετ"),
        "AB VASILOPOULOS" to KnownMerchant("ΑΒ Βασιλόπουλος", "Σούπερ Μάρκετ"),
        "ΒΑΣΙΛΟΠΟΥΛΟΣ" to KnownMerchant("ΑΒ Βασιλόπουλος", "Σούπερ Μάρκετ"),
        "ΒΑΣΙΛΟΠΟΥΛΟΥ" to KnownMerchant("ΑΒ Βασιλόπουλος", "Σούπερ Μάρκετ"),
        "BASIAOTOYAOC" to KnownMerchant("ΑΒ Βασιλόπουλος", "Σούπερ Μάρκετ"),
        "LIDL" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "ΛΙΝΤΛ" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "LGDL" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "L1DL" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "LCDL" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "L!DL" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "LODL" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "AINTA" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "ΛΙΔΛ" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "LIDL PLUS" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "LIDL HELLAS" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "ΛΙΝΤΛ ΕΛΛΑΣ" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "MY MARKET" to KnownMerchant("My Market", "Σούπερ Μάρκετ"),
        "MYMARKET" to KnownMerchant("My Market", "Σούπερ Μάρκετ"),
        "ΜΑΣΟΥΤΗΣ" to KnownMerchant("Μασούτης", "Σούπερ Μάρκετ"),
        "ΜΑΣΟΥΤΗ" to KnownMerchant("Μασούτης", "Σούπερ Μάρκετ"),
        "MASOUTIS" to KnownMerchant("Μασούτης", "Σούπερ Μάρκετ"),
        "MACOYTHC" to KnownMerchant("Μασούτης", "Σούπερ Μάρκετ"),
        "MASOYTHS" to KnownMerchant("Μασούτης", "Σούπερ Μάρκετ"),
        "MASOYTHC" to KnownMerchant("Μασούτης", "Σούπερ Μάρκετ"),
        "ΓΑΛΑΞΙΑΣ" to KnownMerchant("Γαλαξίας", "Σούπερ Μάρκετ"),
        "ΓΑΛΑΞΙΑ" to KnownMerchant("Γαλαξίας", "Σούπερ Μάρκετ"),
        "GALAXIAS" to KnownMerchant("Γαλαξίας", "Σούπερ Μάρκετ"),
        "TAAAEIAC" to KnownMerchant("Γαλαξίας", "Σούπερ Μάρκετ"),
        "MARKET IN" to KnownMerchant("Market In", "Σούπερ Μάρκετ"),
        "BAZAAR" to KnownMerchant("Bazaar", "Σούπερ Μάρκετ"),
        "ΚΡΗΤΙΚΟΣ" to KnownMerchant("Κρητικός", "Σούπερ Μάρκετ"),
        "ΚΡΗΤΙΚΟΥ" to KnownMerchant("Κρητικός", "Σούπερ Μάρκετ"),
        "KRITIKOS" to KnownMerchant("Κρητικός", "Σούπερ Μάρκετ"),
        "KPHTIKOC" to KnownMerchant("Κρητικός", "Σούπερ Μάρκετ"),
        "DISCOUNT MARKT" to KnownMerchant("Discount Markt", "Σούπερ Μάρκετ"),
        "OK ANYTIME" to KnownMerchant("OK Anytime Market", "Σούπερ Μάρκετ"),

        // Bakeries, Cafes & Food Delivery
        "ΒΕΝΕΤΗΣ" to KnownMerchant("Φούρνος Βενέτη", "Φαγητό & Delivery"),
        "ΒΕΝΕΤΗ" to KnownMerchant("Φούρνος Βενέτη", "Φαγητό & Delivery"),
        "VENETI" to KnownMerchant("Φούρνος Βενέτη", "Φαγητό & Delivery"),
        "ΑΠΟΛΛΩΝΙΟΝ" to KnownMerchant("Απολλώνιον Bakery", "Φαγητό & Delivery"),
        "APOLLONION" to KnownMerchant("Απολλώνιον Bakery", "Φαγητό & Delivery"),
        "ΓΡΗΓΟΡΗΣ" to KnownMerchant("Γρηγόρης", "Καφές & Έξω"),
        "ΓΡΗΓΟΡΗ" to KnownMerchant("Γρηγόρης", "Καφές & Έξω"),
        "GRIGORIS" to KnownMerchant("Γρηγόρης", "Καφές & Έξω"),
        "GREGORYS" to KnownMerchant("Γρηγόρης", "Καφές & Έξω"),
        "COFFEE ISLAND" to KnownMerchant("Coffee Island", "Καφές & Έξω"),
        "COFFEE LAB" to KnownMerchant("Coffee Lab", "Καφές & Έξω"),
        "MIKEL" to KnownMerchant("Mikel Coffee", "Καφές & Έξω"),
        "EVEREST" to KnownMerchant("Everest", "Καφές & Έξω"),
        "GOODY'S" to KnownMerchant("Goody's Burger House", "Φαγητό & Delivery"),
        "GOODYS" to KnownMerchant("Goody's Burger House", "Φαγητό & Delivery"),
        "MCDONALD" to KnownMerchant("McDonald's", "Φαγητό & Delivery"),
        "KFC" to KnownMerchant("KFC", "Φαγητό & Delivery"),
        "PIZZA FAN" to KnownMerchant("Pizza Fan", "Φαγητό & Delivery"),
        "ROMA PIZZA" to KnownMerchant("Roma Pizza", "Φαγητό & Delivery"),
        "DOMINO" to KnownMerchant("Domino's Pizza", "Φαγητό & Delivery"),
        "EFOOD" to KnownMerchant("efood", "Φαγητό & Delivery"),
        "WOLT" to KnownMerchant("Wolt", "Φαγητό & Delivery"),
        "BOX DELIVERY" to KnownMerchant("BOX", "Φαγητό & Delivery"),

        // Fuel & Gas Stations
        "SHELL" to KnownMerchant("Πρατήριο Shell", "Μετακινήσεις"),
        "BP" to KnownMerchant("Πρατήριο BP", "Μετακινήσεις"),
        "EKO" to KnownMerchant("Πρατήριο EKO", "Μετακινήσεις"),
        "AVIN" to KnownMerchant("Πρατήριο Avin", "Μετακινήσεις"),
        "REVOIL" to KnownMerchant("Πρατήριο Revoil", "Μετακινήσεις"),
        "ΕΛΙΝ" to KnownMerchant("Πρατήριο Ελίν", "Μετακινήσεις"),
        "ELIN" to KnownMerchant("Πρατήριο Ελίν", "Μετακινήσεις"),
        "CORAL GAS" to KnownMerchant("Coral Gas", "Μετακινήσεις"),

        // Tech, Electronics, Home & DIY
        "ΚΩΤΣΟΒΟΛΟΣ" to KnownMerchant("Κωτσόβολος", "Σπίτι & Ηλεκτρικά"),
        "KOTSOVOLOS" to KnownMerchant("Κωτσόβολος", "Σπίτι & Ηλεκτρικά"),
        "PUBLIC" to KnownMerchant("Public", "Αγορές & Τεχνολογία"),
        "ΠΛΑΙΣΙΟ" to KnownMerchant("Πλαίσιο", "Αγορές & Τεχνολογία"),
        "PLAISIO" to KnownMerchant("Πλαίσιο", "Αγορές & Τεχνολογία"),
        "ΓΕΡΜΑΝΟΣ" to KnownMerchant("Γερμανός", "Αγορές & Τεχνολογία"),
        "GERMANOS" to KnownMerchant("Γερμανός", "Αγορές & Τεχνολογία"),
        "IKEA" to KnownMerchant("IKEA", "Σπίτι & Εξοπλισμός"),
        "ΙKEA" to KnownMerchant("IKEA", "Σπίτι & Εξοπλισμός"),
        "LEROY MERLIN" to KnownMerchant("Leroy Merlin", "Σπίτι & Εξοπλισμός"),
        "LEROYMERLIN" to KnownMerchant("Leroy Merlin", "Σπίτι & Εξοπλισμός"),
        "DEDEMAN" to KnownMerchant("Dedeman", "Σπίτι & Εξοπλισμός"),
        "ΔΕΔΕΜΑΝ" to KnownMerchant("Dedeman", "Σπίτι & Εξοπλισμός"),
        "PRAKTIKER" to KnownMerchant("Praktiker", "Σπίτι & Εξοπλισμός"),
        "JUMBO" to KnownMerchant("Jumbo", "Παιδιά & Σπίτι"),

        // Clothing & Personal Care
        "ZARA" to KnownMerchant("Zara", "Ένδυση & Υπόδηση"),
        "H&M" to KnownMerchant("H&M", "Ένδυση & Υπόδηση"),
        "BERSHKA" to KnownMerchant("Bershka", "Ένδυση & Υπόδηση"),
        "STRADIVARIUS" to KnownMerchant("Stradivarius", "Ένδυση & Υπόδηση"),
        "PULL&BEAR" to KnownMerchant("Pull & Bear", "Ένδυση & Υπόδηση"),
        "PULL & BEAR" to KnownMerchant("Pull & Bear", "Ένδυση & Υπόδηση"),
        "MASSIMO DUTTI" to KnownMerchant("Massimo Dutti", "Ένδυση & Υπόδηση"),
        "OYSHO" to KnownMerchant("Oysho", "Ένδυση & Υπόδηση"),
        "HONDOS CENTER" to KnownMerchant("Hondos Center", "Υγεία & Ομορφιά"),
        "SEPHORA" to KnownMerchant("Sephora", "Υγεία & Ομορφιά"),

        // Telecom, Energy & Utilities
        "COSMOTE" to KnownMerchant("Cosmote", "Λογαριασμοί & Τηλεφωνία"),
        "VODAFONE" to KnownMerchant("Vodafone", "Λογαριασμοί & Τηλεφωνία"),
        "NOVA" to KnownMerchant("Nova", "Λογαριασμοί & Τηλεφωνία"),
        "ΔΕΗ" to KnownMerchant("ΔΕΗ", "Λογαριασμοί & Ρεύμα"),
        "DEI" to KnownMerchant("ΔΕΗ", "Λογαριασμοί & Ρεύμα"),
        "PROTERGIA" to KnownMerchant("Protergia", "Λογαριασμοί & Ρεύμα"),
        "ΠΡΩΤΕΡΓΙΑ" to KnownMerchant("Protergia", "Λογαριασμοί & Ρεύμα"),
        "ELPEDISON" to KnownMerchant("Elpedison", "Λογαριασμοί & Ρεύμα"),
        "ΗΡΩΝ" to KnownMerchant("Ήρων", "Λογαριασμοί & Ρεύμα"),
        "HERON" to KnownMerchant("Ήρων", "Λογαριασμοί & Ρεύμα"),
        "ΕΥΔΑΠ" to KnownMerchant("ΕΥΔΑΠ", "Λογαριασμοί & Νερό"),
        "EYDAP" to KnownMerchant("ΕΥΔΑΠ", "Λογαριασμοί & Νερό"),
        "ΕΥΑΘ" to KnownMerchant("ΕΥΑΘ", "Λογαριασμοί & Νερό"),
        "EYATH" to KnownMerchant("ΕΥΑΘ", "Λογαριασμοί & Νερό"),

        // Couriers & Services
        "ΕΛΤΑ" to KnownMerchant("ΕΛΤΑ", "Υπηρεσίες"),
        "ACS" to KnownMerchant("ACS Courier", "Υπηρεσίες"),
        "ΓΕΝΙΚΗ ΤΑΧΥΔΡΟΜΙΚΗ" to KnownMerchant("Γενική Ταχυδρομική", "Υπηρεσίες"),
        "SPEEDEX" to KnownMerchant("Speedex", "Υπηρεσίες"),
        "BOX NOW" to KnownMerchant("Box Now", "Υπηρεσίες"),

        // International Supermarkets, Retail, Cafes & Fuel (DE, FR, UK, ES, IT, NL, PL, RO, US)
        "REWE" to KnownMerchant("REWE", "Σούπερ Μάρκετ"),
        "ALDI" to KnownMerchant("ALDI", "Σούπερ Μάρκετ"),
        "EDEKA" to KnownMerchant("EDEKA", "Σούπερ Μάρκετ"),
        "KAUFLAND" to KnownMerchant("Kaufland", "Σούπερ Μάρκετ"),
        "PENNY MARKT" to KnownMerchant("Penny", "Σούπερ Μάρκετ"),
        "DM-DROGERIE" to KnownMerchant("dm-drogerie markt", "Προσωπική Φροντίδα"),
        "ROSSMANN" to KnownMerchant("Rossmann", "Προσωπική Φροντίδα"),
        "CARREFOUR" to KnownMerchant("Carrefour", "Σούπερ Μάρκετ"),
        "AUCHAN" to KnownMerchant("Auchan", "Σούπερ Μάρκετ"),
        "MONOPRIX" to KnownMerchant("Monoprix", "Σούπερ Μάρκετ"),
        "E.LECLERC" to KnownMerchant("E.Leclerc", "Σούπερ Μάρκετ"),
        "INTERMARCHE" to KnownMerchant("Intermarché", "Σούπερ Μάρκετ"),
        "TESCO" to KnownMerchant("Tesco", "Σούπερ Μάρκετ"),
        "SAINSBURY" to KnownMerchant("Sainsbury's", "Σούπερ Μάρκετ"),
        "WAITROSE" to KnownMerchant("Waitrose", "Σούπερ Μάρκετ"),
        "ASDA" to KnownMerchant("ASDA", "Σούπερ Μάρκετ"),
        "MARKS & SPENCER" to KnownMerchant("Marks & Spencer", "Σούπερ Μάρκετ"),
        "BOOTS" to KnownMerchant("Boots", "Υγεία & Φαρμακείο"),
        "PRET A MANGER" to KnownMerchant("Pret A Manger", "Καφές & Έξω"),
        "MERCADONA" to KnownMerchant("Mercadona", "Σούπερ Μάρκετ"),
        "EL CORTE INGLES" to KnownMerchant("El Corte Inglés", "Αγορές & Τεχνολογία"),
        "ESSELUNGA" to KnownMerchant("Esselunga", "Σούπερ Μάρκετ"),
        "CONAD" to KnownMerchant("Conad", "Σούπερ Μάρκετ"),
        "ALBERT HEIJN" to KnownMerchant("Albert Heijn", "Σούπερ Μάρκετ"),
        "BIEDRONKA" to KnownMerchant("Biedronka", "Σούπερ Μάρκετ"),
        "ZABKA" to KnownMerchant("Żabka", "Σούπερ Μάρκετ"),
        "ŻABKA" to KnownMerchant("Żabka", "Σούπερ Μάρκετ"),
        "MEGA IMAGE" to KnownMerchant("Mega Image", "Σούπερ Μάρκετ"),
        "WALMART" to KnownMerchant("Walmart", "Σούπερ Μάρκετ"),
        "TARGET" to KnownMerchant("Target", "Σούπερ Μάρκετ"),
        "COSTCO" to KnownMerchant("Costco", "Σούπερ Μάρκετ"),
        "TRADER JOE" to KnownMerchant("Trader Joe's", "Σούπερ Μάρκετ"),
        "WHOLE FOODS" to KnownMerchant("Whole Foods Market", "Σούπερ Μάρκετ"),
        "WALGREENS" to KnownMerchant("Walgreens", "Υγεία & Φαρμακείο"),
        "STARBUCKS" to KnownMerchant("Starbucks", "Καφές & Έξω"),
        "COSTA COFFEE" to KnownMerchant("Costa Coffee", "Καφές & Έξω"),
        "TOTALENERGIES" to KnownMerchant("TotalEnergies", "Μετακινήσεις"),
        "ARAL" to KnownMerchant("Aral", "Μετακινήσεις"),
        "ORLEN" to KnownMerchant("ORLEN", "Μετακινήσεις"),
        "PETROM" to KnownMerchant("Petrom", "Μετακινήσεις")
    )

    private val GREEK_AFM_MERCHANTS = mapOf(
        "800764388" to KnownMerchant("Σκλαβενίτης", "Σούπερ Μάρκετ"),
        "094317955" to KnownMerchant("Praktiker", "Σπίτι & Εξοπλισμός"),
        "093683423" to KnownMerchant("Λιντλ", "Σούπερ Μάρκετ"),
        "094049871" to KnownMerchant("ΑΒ Βασιλόπουλος", "Σούπερ Μάρκετ"),
        "094056294" to KnownMerchant("Μασούτης", "Σούπερ Μάρκετ"),
        "094149182" to KnownMerchant("Κωτσόβολος", "Σπίτι & Ηλεκτρικά"),
        "094405330" to KnownMerchant("Public", "Αγορές & Τεχνολογία"),
        "094086392" to KnownMerchant("Πλαίσιο", "Αγορές & Τεχνολογία"),
        "094474775" to KnownMerchant("Jumbo", "Παιδιά & Σπίτι"),
        "094191316" to KnownMerchant("Leroy Merlin", "Σπίτι & Εξοπλισμός"),
        "099762147" to KnownMerchant("IKEA", "Σπίτι & Εξοπλισμός")
    )

    private val GREEK_STORE_TYPE_CATEGORIES = mapOf(
        "ΦΑΡΜΑΚΕΙΟ" to "Υγεία & Φαρμακείο",
        "PHARMACY" to "Υγεία & Φαρμακείο",
        "FARMAKEIO" to "Υγεία & Φαρμακείο",
        "ΑΡΤΟΠΟΙΕΙΟ" to "Φαγητό & Delivery",
        "ΑΡΤΟΠΟΙΙΑ" to "Φαγητό & Delivery",
        "ΦΟΥΡΝΟΣ" to "Φαγητό & Delivery",
        "BAKERY" to "Φαγητό & Delivery",
        "FOURNOS" to "Φαγητό & Delivery",
        "FOYRNOS" to "Φαγητό & Delivery",
        "ΖΑΧΑΡΟΠΛΑΣΤΕΙΟ" to "Φαγητό & Delivery",
        "PASTRY" to "Φαγητό & Delivery",
        "ΚΑΦΕΚΟΠΤΕΙΟ" to "Καφές & Έξω",
        "ΚΑΦΕΤΕΡΙΑ" to "Καφές & Έξω",
        "ΚΑΦΕ" to "Καφές & Έξω",
        "CAFE" to "Καφές & Έξω",
        "COFFEE" to "Καφές & Έξω",
        "ΕΣΤΙΑΤΟΡΙΟ" to "Φαγητό & Delivery",
        "RESTAURANT" to "Φαγητό & Delivery",
        "ΤΑΒΕΡΝΑ" to "Φαγητό & Delivery",
        "TAVERNA" to "Φαγητό & Delivery",
        "ΨΗΤΟΠΩΛΕΙΟ" to "Φαγητό & Delivery",
        "ΟΒΕΛΙΣΤΗΡΙΟ" to "Φαγητό & Delivery",
        "ΨΗΣΤΑΡΙΑ" to "Φαγητό & Delivery",
        "PIZZERIA" to "Φαγητό & Delivery",
        "BURGER" to "Φαγητό & Delivery",
        "ΚΡΕΟΠΩΛΕΙΟ" to "Σούπερ Μάρκετ",
        "ΙΧΘΥΟΠΩΛΕΙΟ" to "Σούπερ Μάρκετ",
        "ΟΠΩΡΟΠΩΛΕΙΟ" to "Σούπερ Μάρκετ",
        "ΜΑΝΑΒΙΚΟ" to "Σούπερ Μάρκετ",
        "SUPER MARKET" to "Σούπερ Μάρκετ",
        "SUPERMARKET" to "Σούπερ Μάρκετ",
        "SUPER MARKETS" to "Σούπερ Μάρκετ",
        "ΣΟΥΠΕΡ ΜΑΡΚΕΤ" to "Σούπερ Μάρκετ",
        "ΥΠΕΡΑΓΟΡΑ" to "Σούπερ Μάρκετ",
        "ΥΠΕΡΑΓΟΡΕΣ" to "Σούπερ Μάρκετ",
        "YPERAGORA" to "Σούπερ Μάρκετ",
        "YTEPATOPA" to "Σούπερ Μάρκετ",
        "MINI MARKET" to "Σούπερ Μάρκετ",
        "ΜΙΝΙ ΜΑΡΚΕΤ" to "Σούπερ Μάρκετ",
        "ΠΑΝΤΟΠΩΛΕΙΟ" to "Σούπερ Μάρκετ",
        "PANTOPOLEIO" to "Σούπερ Μάρκετ",
        "ΒΙΒΛΙΟΠΩΛΕΙΟ" to "Αγορές & Τεχνολογία",
        "ΚΟΜΜΩΤΗΡΙΟ" to "Προσωπική Φροντίδα",
        "BARBERSHOP" to "Προσωπική Φροντίδα",
        "BARBER" to "Προσωπική Φροντίδα",
        "ΠΡΑΤΗΡΙΟ" to "Μετακινήσεις",
        "ΒΕΝΖΙΝΑΔΙΚΟ" to "Μετακινήσεις",
        // International store types
        "APOTHEKE" to "Υγεία & Φαρμακείο",
        "PHARMACIE" to "Υγεία & Φαρμακείο",
        "FARMACIA" to "Υγεία & Φαρμακείο",
        "APOTHEEK" to "Υγεία & Φαρμακείο",
        "APTEKA" to "Υγεία & Φαρμακείο",
        "BÄCKEREI" to "Φαγητό & Delivery",
        "BACKEREI" to "Φαγητό & Delivery",
        "BOULANGERIE" to "Φαγητό & Delivery",
        "PATISSERIE" to "Φαγητό & Delivery",
        "PANADERIA" to "Φαγητό & Delivery",
        "PANETTERIA" to "Φαγητό & Delivery",
        "BAKKERIJ" to "Φαγητό & Delivery",
        "PIEKARNIA" to "Φαγητό & Delivery",
        "SUPERMARKT" to "Σούπερ Μάρκετ",
        "SUPERMARCHE" to "Σούπερ Μάρκετ",
        "SUPERMARCHÉ" to "Σούπερ Μάρκετ",
        "SUPERMERCADO" to "Σούπερ Μάρκετ",
        "SUPERMERCATO" to "Σούπερ Μάρκετ",
        "TANKSTELLE" to "Μετακινήσεις",
        "GASOLINERA" to "Μετακινήσεις",
        "PETROL" to "Μετακινήσεις",
        "DROGERIE" to "Προσωπική Φροντίδα",
        "DROGISTERIJ" to "Προσωπική Φροντίδα"
    )

    private val RECEIPT_DISQUALIFIED_KEYWORDS = listOf(
        "ΑΠΟΔΕΙΞΗ", "ΛΙΑΝΙΚΗΣ", "ΛΙΑΝΙΚΩΝ", "ΠΩΛΗΣΗΣ", "ΠΩΛΗΣΕΩΝ", "ΣΥΝΑΛΛΑΓΗΣ", "ΣΥΝΑΛΛΑΓΩΝ",
        "ΠΑΡΟΧΗΣ", "ΥΠΗΡΕΣΙΩΝ", "ΕΙΣΠΡΑΞΗΣ", "ΤΙΜΟΛΟΓΙΟ", "ΠΙΣΤΩΤΙΚΟ", "ΔΕΛΤΙΟ", "ΑΠΥ", "ΑΛΠ",
        "ΝΟΜΙΜΗ", "RECEIPT", "INVOICE", "TAX INVOICE", "SALES RECEIPT", "CASH RECEIPT", "BILL",
        "CUSTOMER COPY", "MERCHANT COPY", "DUPLICATE",
        "KASSENBON", "RECHNUNG", "QUITTUNG", "BELEG",
        "TICKET DE CAISSE", "FACTURE", "FACTURA SIMPLIFICADA", "FACTURA",
        "DOCUMENTO COMMERCIALE", "SCONTRINO", "RICEVUTA",
        "KASSABON", "PARAGON FISKALNY", "PARAGON", "BON FISCAL", "BON NEFISCAL", "CHITANTA",
        "ΤΑΜΕΙΑΚΗ", "ΜΗΧΑΝΗ", "ΦΟΡΟΛΟΓΙΚΟΣ", "ΜΗΧΑΝΙΣΜΟΣ", "ΦΗΜ", "ΑΔΗΜΕ", "ΑΡ. ΕΓΚΡΙΣΗΣ",
        "ΕΓΚΡΙΣΗ", "ΑΡ. ΣΕΙΡΑΣ", "SERIAL", "S/N", "REGISTER", "ΤΑΜΕΙΟ", "ΤΑΜΙΑΣ", "ΧΕΙΡΙΣΤΗΣ",
        "POS", "TERMINAL", "ΠΑΡΑΣΤΑΤΙΚΟ", "ΑΡ. ΠΑΡΑΣΤΑΤΙΚΟΥ",
        "ΚΑΛΩΣ ΗΡΘΑΤΕ", "ΚΑΛΩΣΗΡΘΑΤΕ", "ΕΥΧΑΡΙΣΤΟΥΜΕ", "WELCOME", "THANK YOU", "ΓΙΑ ΤΗΝ ΠΡΟΤΙΜΗΣΗ",
        "VIELEN DANK", "MERCI", "GRACIAS", "GRAZIE", "DZIĘKUJEMY", "DZIEKUJEMY", "MULTUMIM",
        "ΑΦΜ", "Α.Φ.Μ", "ΔΟΥ", "Δ.Ο.Υ", "ΓΕΜΗ", "Γ.Ε.Μ.Η", "TIN", "VAT", "IBAN", "TAX ID",
        "NIF", "CIF", "NIP", "CUI", "UID", "UST-ID", "ST-NR", "STEUERNR", "SIRET", "SIREN",
        "P.IVA", "PARTITA IVA", "KVK", "BTW-NR", "REGON",
        "ΤΗΛ", "TEL", "PHONE", "FAX", "EMAIL", "WWW.", "HTTP", ".GR", ".COM", ".DE", ".FR", ".UK", ".ES", ".IT", ".NL", ".PL", ".RO", "INFO@",
        "ΟΔΟΣ", "ΟΔ.", "ΛΕΩΦ", "Λ.", "ΠΛΑΤΕΙΑ", "ΠΛ.", "Τ.Κ.", "TK",
        "STRASSE", "STR.", "ALLEE", "RUE ", "AVENUE", "BOULEVARD", "BLVD", "CALLE ", "AVDA",
        "VIA ", "CORSO ", "PIAZZA", "STREET", "ROAD", "RD.", "AVE.", "STRAAT", "UL.", "ULICA", "STRADA",
        // Transliterated & Latin cashier / register / till tokens:
        "TAMEIO", "TAMEIA", "TAMIO", "TAMIAS", "TAM.", "ΤΑΜ.",
        "KAT:", "KAT.", "KAT ", "KATASTHMA", "KATASTHMATOS",
        "XEIRISTIS", "CHEIRISTIS", "XEIR.", "CLERK", "CASHIER",
        "TERMATIKO", "TERMATIKOY",
        "APODEIXI", "APODIXI", "LIANIKIS", "PWLHSHS", "POLISIS",
        "PARASΤATIKO", "PARASТATIKOY", "ATM30", "ATM", "TRX", "TXN",
        "ALLAGES", "ΑΛΛΑΓΕΣ", "ENTOS", "ΕΝΤΟΣ", "HMERWN", "ΗΜΕΡΩΝ",
        "YP/MA", "ΥΠ/ΜΑ", "EDRA", "ΕΔΡΑ",
        // Latin-garbled Greek ML Kit OCR fiscal receipt headers
        "OOPOAOTIKH", "0OPOAOTIKH", "0OPONORI", "OOPONORI", "FOPOAOTIKH", "FOROLOGIKH", "FOROLOGIKI", "ΦΟΡΟΛΟΓΙΚΗ",
        "ANOAEIEH", "APODEIEH", "ANODEIEH", "ANOAEIXH", "ANODEIXH", "APODEIXH",
        "AIANIKHE", "AIANIKHS", "LIANIKHS", "LIANIKHE",
        "ENAPSH", "ENAPEH", "ENARXH", "ENAPSN", "ENARSH", "ΕΝΑΡΞΗ", "ΛΗΞΗ", "LHXH",
        "HMEPOMHNIA", "HMEROMHNIA", "HMEPA", "HMERA", "ΗΜΕΡΟΜΗΝΙΑ", "ΗΜΕΡΑ",
        "A.P.Y", "Α.Π.Υ", "A.L.P", "Α.Λ.Π", "T.P.Y", "Τ.Π.Υ", "Α.Λ.Σ", "A.L.S",
        "A.O.M", "A.O.Y", "A.F.M", "D.O.Y",
        "KAOAPH", "KATHAPH", "TEAIKH", "TELIKH", "MEPIKO", "EYNOAO", "SYNOAO", "ZYNONO", "METPHTA",
        // Customer / recipient labels (all 10 languages + Greek-Latin homoglyphs — NEVER merchant names)
        "ΕΠΩΝΥΜΙΑ", "ΕΠΩΝΥΜ", "EPONYM", "ENONYM", "EPONVM", "EPONIM", "ETONYM",
        "ΠΕΛΑΤΗΣ", "ΠΕΛΑΤΗ", "ΠΕΛΑΤ", "PELAT", "NEAAT",
        "ΑΓΟΡΑΣΤΗΣ", "ΑΓΟΡΑΣΤ", "AGORAST",
        "ΛΗΠΤΗΣ", "ΛΗΠΤΗ", "LHPTH", "AHPTH",
        "ΟΝΟΜΑΤΕΠΩΝΥΜΟ", "ONOMATEPONYM", "ONOMATENONYM", "ΑΣΘΕΝΗΣ", "ASTHEN",
        "ΣΤΟΙΧΕΙΑ ΠΕΛΑΤΗ", "ΣΤΟΙΧΕΙΑ ΛΗΠΤΗ", "ΣΤΟΙΧΕΙΑ ΑΣΘΕΝ",
        "CUSTOMER", "CLIENT", "BUYER", "BILL TO", "BILLED TO", "SHIP TO", "RECIPIENT", "PATIENT",
        "KUNDE", "KUNDIN", "EMPFÄNGER", "EMPFANGER", "RECHNUNG AN",
        "CLIENTE", "COMPRADOR", "DESTINATARIO", "FACTURER A", "FACTURAR A",
        "KLANT", "KLIENT", "NABYWCA", "ODBIORCA", "CUMPARATOR", "BENEFICIAR"
    )

    private val CUSTOMER_SECTION_HEADER_REGEX = Regex(
        """(?i)(?:ΣΤΟΙΧΕΙΑ\s+(?:ΠΕΛΑΤ|ΛΗΠΤ|ΑΣΘΕΝ)|STOIXEIA\s+(?:PELAT|LHPT|ASTHEN)|(?:^|\b)(?:ΕΠΩΝΥΜΙΑ|EPONYM[IA]?|ENONYM[IA]?|EPONVM[IA]?|EPONIM[IA]?|ΠΕΛΑΤΗΣ?|PELAT(?:IS|HS)?|ΑΓΟΡΑΣΤΗΣ?|ΛΗΠΤΗΣ?|CUSTOMER|CLIENT|BUYER|BILL\s+TO|BILLED\s+TO|RECIPIENT|PATIENT|KUNDE|CLIENTE|KLANT|KLIENT|NABYWCA|CUMPARATOR)\b)"""
    )

    private val ISSUER_HEADER_BOUNDARY_REGEX = Regex(
        """(?i)(?:ΑΦΜ|Α\.Φ\.Μ|A\.?F\.?M|A\.?O\.?M|A\.?Q\.?M|ΔΟΥ|Δ\.Ο\.Υ|D\.?O\.?Y|A\.?O\.?Y|TIN|VAT\s*(?:NO|ID)|UST-ID|SIRET|P\.IVA|NIP|CUI|CIF|NIF|ΤΗΛ|TEL|PHONE|ΗΜΕΡ|HMEP|HMER|DATE|DATUM|ΣΤΟΙΧΕΙΑ\s+ΠΕΛΑΤ|CUSTOMER|BILL\s+TO|CLIENT|KUNDE|CLIENTE)"""
    )

    // Rule C: Greek fiscal start/end receipt headers & common Latin-OCR garbled forms
    private val GREEK_FISCAL_HEADER_REGEX = Regex(
        """(?i)(?:ΦΟΡΟΛΟΓΙΚ[ΗΉ]\s*ΑΠΟΔΕΙΞΗ|(?:^|[\s\-*])(?:ΕΝΑΡΞΗ|ΛΗΞΗ|ENAP[ESX][HN]?|ENARX[HN]?|ENARSH|LHXH|AHXH)(?:$|[\s\-*])|\b(?:0OPO\w*|OOPO\w*|FOPO\w*|FOROLOGIK\w*)\b|\b(?:AEEH|ANOAEI\w*|ANODEIX\w*|APODEIE\w*|APODEIX\w*)\b)"""
    )

    // Greek-receipt context signals when scanned by Latin-only ML Kit
    private val GREEK_LATIN_OCR_CONTEXT_REGEX = Regex(
        """(?i)(?:\.gr\b|\b(?:A\.?O\.?M|A\.?F\.?M|A\.?Q\.?M|AFM|A\.?O\.?Y|D\.?O\.?Y|DOY|O\.?P\.?A|F\.?P\.?A|FPA)\b|\b(?:EYNOAO|SYNOAO|ZYNONO|TEAIKH|KAOAPH|METPHTA|HMEPOMHNIA|OOPOAOT\w*|0OPO\w*|ENAPSH|ENAPEH|ENARXH|ANOAEIEH|ANODEIXH|AEEH)\b|(?:^|[^\d])(?:\+30|0030)?\s*(?:210|2310|2410|2610|2810|69\d)\d{6,7}(?:$|[^\d]))"""
    )

    // Rule A: Diacritics never used in any of Finsay's 9 Latin languages (EN, ES, FR, DE, IT, PT, NL, PL, RO)
    private const val FOREIGN_LATIN_DIACRITICS =
        "žŽšŠčČřŘěĚďĎťŤňŇůŮāĀēĒīĪōŌūŪøØåÅðÐþÞőŐűŰģĢķĶļĻņŅėĖįĮųŲđĐħĦ"

    // Rule B: Known legitimate commercial alphanumeric tokens (24h, 3M, 7-Eleven, etc.)
    private val SAFE_ALPHANUMERIC_BRAND_REGEX = Regex(
        """(?i)^(?:24h|24/7|3m|7-?eleven|no\.?\d+|\d+(?:st|nd|rd|th)|[a-z]{1,2}\d{1,2}|\d{1,2}[a-z])$"""
    )

    private val GARBLED_LATIN_GREEK_TOKENS = listOf(
        "ENONYM", "EPONVM", "OOPOAOT", "0OPOAOT", "0OPONOR", "OOPONOR", "FOPOAOT", "ANOAEI", "ANODEIX",
        "AIANIK", "MNOVT", "MNOYT", "MPOYT", "ENAPEH", "ENAPSH", "ENARXH", "ENAPSN",
        "KUVNY", "KYVNY", "EWPYI", "EWRYI", "NAIAIAT", "NAIAT", "IATPIK", "OAPMAK", "QAPMAK",
        "EKAABEN", "YTEPATOP", "TAAAEI", "EYNOAO", "SYNOAO", "ZYNONO", "MEPIKO", "KAOAPH",
        "TEAIKH", "METPHTA", "APODEIE", "PWLHSH", "PWAHSH", "KOYNTOYPIQ"
    )

    private fun foldGreekUpper(text: String): String {
        return text.uppercase(Locale.ROOT)
            .replace('Ά', 'Α').replace('Έ', 'Ε').replace('Ή', 'Η')
            .replace('Ί', 'Ι').replace('Ϊ', 'Ι').replace('Ό', 'Ο')
            .replace('Ύ', 'Υ').replace('Ϋ', 'Υ').replace('Ώ', 'Ω')
    }

    internal fun isLatinOcrGreekReceipt(fullText: String): Boolean {
        val greekCharCount = fullText.count { it in '\u0370'..'\u03FF' || it in '\u1F00'..'\u1FFF' }
        if (greekCharCount >= 5) return false
        return GREEK_LATIN_OCR_CONTEXT_REGEX.containsMatchIn(fullText)
    }

    /**
     * Returns true ONLY when the on-device Greek Tesseract header fallback should run:
     * 1. Neither AADE QR nor ML Kit produced a clean merchant name (`parsed.title.isBlank()`), AND
     * 2. The receipt shows Greek receipt signals (`.gr`, AFM/A.O.M, DOY/A.O.Y, FPA/O.P.A, EYNOAO/TEAIKH,
     *    Greek phone, or garbled Latin-Greek OCR in the top lines) — completely independent of UI language.
     *
     * Guarantees 0ms overhead on non-Greek receipts, AADE QR receipts, and clean Latin brands
     * (FREGIO, PIZZA CHRIS, REWE, CARREFOUR, etc.).
     */
    internal fun shouldRunGreekHeaderOcrFallback(
        parsed: ParsedReceiptData,
        rawOcrText: String,
        qrText: String? = null
    ): Boolean {
        if (parsed.title.isNotBlank()) return false
        if (isLatinOcrGreekReceipt(rawOcrText)) return true
        if (!qrText.isNullOrBlank() && qrText.contains(".gr", ignoreCase = true)) return true
        val topLines = rawOcrText.lines().map { it.trim() }.filter { it.isNotBlank() }.take(6)
        return topLines.any { isLikelyGarbledLatinGreek(it) }
    }

    /**
     * Enriches an already-parsed receipt with clean Greek header text from Tesseract (`ell.traineddata`),
     * preserving the existing amount/date/QR flags while extracting a clean Greek issuer name (excluding
     * `Απόδειξη`, URLs, AFM/DOY, and customer `ΕΠΩΝΥΜΙΑ` blocks) and refining category detection.
     */
    internal fun enrichWithGreekHeaderText(
        base: ParsedReceiptData,
        greekHeaderText: String,
        availableCategories: List<ExpenseCategory> = emptyList(),
        learnedCategorySuggester: ((merchantTitle: String, merchantAfm: String) -> String?)? = null
    ): ParsedReceiptData {
        val trimmedHeader = greekHeaderText.trim()
        if (trimmedHeader.isEmpty()) return base

        val headerLines = trimmedHeader.lines().map { it.trim() }.filter { it.isNotBlank() }
        val combinedText = "$trimmedHeader\n${base.rawExtractedText}"
        val (headerTitle, headerCategory) = extractStoreName(
            lines = headerLines,
            fullText = combinedText,
            availableCategories = availableCategories,
            visionText = null
        )

        val finalTitle = if (base.title.isBlank() && headerTitle.isNotBlank()) {
            headerTitle
        } else {
            base.title
        }
        val finalAfm = base.merchantAfm.ifBlank {
            ReceiptAmountAndQrParser.extractAfm(trimmedHeader)
        }

        val learnedCat = learnedCategorySuggester?.invoke(finalTitle, finalAfm)?.takeIf { it.isNotBlank() }
        val contentCat = detectCategoryFromContent(finalTitle, combinedText, availableCategories)
        val resolvedCategory = when {
            learnedCat != null -> resolveCategory(learnedCat, availableCategories)
            contentCat.isNotBlank() -> resolveCategory(contentCat, availableCategories)
            headerCategory.isNotBlank() -> resolveCategory(headerCategory, availableCategories)
            else -> base.suggestedCategoryName
        }

        return base.copy(
            title = finalTitle,
            merchantAfm = finalAfm,
            suggestedCategoryName = resolvedCategory
        )
    }

    private fun hasForeignOrMixedDiacritics(word: String): Boolean {
        if (word.any { it in FOREIGN_LATIN_DIACRITICS }) return true
        val hasGermanOnly = word.any { it in "äöÄÖß" }
        val hasPolish = word.any { it in "ąćęłńśźżĄĆĘŁŃŚŹŻ" }
        val hasRomanian = word.any { it in "ășțşţĂȘȚŞŢ" }
        val hasTilde = word.any { it in "ãõñÃÕÑ" }
        val hasCedillaC = word.any { it in "çÇ" }
        val hasGraveOrCircumflex = word.any { it in "àèìòùâêîôûÀÈÌÒÙÂÊÎÔÛ" }
        if (hasGermanOnly && (hasPolish || hasRomanian || hasTilde || hasCedillaC || hasGraveOrCircumflex)) return true
        if (hasPolish && (hasRomanian || hasTilde || hasCedillaC || hasGraveOrCircumflex)) return true
        if (hasRomanian && (hasTilde || hasCedillaC)) return true
        return false
    }

    private fun hasDigitEmbeddedInWord(word: String): Boolean {
        val token = word.trim('"', '\'', '«', '»', '“', '”', '„', '*', '-', '_', '.', ',', ':', ';', '(', ')')
        if (token.length < 3) return false
        if (!token.any { it.isDigit() } || !token.any { it.isLetter() }) return false
        if (SAFE_ALPHANUMERIC_BRAND_REGEX.matches(token)) return false
        // OCR Φ->0 before 2+ letters (e.g. "0oponori", "0OPOAOTIKH")
        if (Regex("""^0[A-Za-z]{2,}""").containsMatchIn(token)) return true
        // OCR Ι->1 / Ε->3 / Σ->5 / Β->8 stuck to lowercase letters (e.g. "1atpeio", "3napeh")
        if (Regex("""^[13568][a-z]{2,}""").containsMatchIn(token)) return true
        // Digit embedded inside a letter word (e.g. "An0deixh", "Oop0aotikh", "Kuvn9ou")
        if (Regex("""[A-Za-z][0-9][a-z]{2,}""").containsMatchIn(token)) return true
        if (Regex("""[a-z]{2,}[0-9][A-Za-z]""").containsMatchIn(token)) return true
        return false
    }

    private fun hasSuspiciousGreekContextDiacritics(line: String): Boolean {
        val words = line.split(Regex("\\s+")).filter { it.isNotBlank() }
        for (word in words) {
            val cleanUpper = word.trim('"', '\'', '«', '»', '“', '”', '„', '*', '-', '.', ',').uppercase(Locale.ROOT)
            if (cleanUpper == "CAFÉ" || cleanUpper == "CAFFÈ") continue
            val hasNonAsciiLatinDiacritic = word.any { ch ->
                ch.code >= 128 &&
                    ch.isLetter() &&
                    ch !in '\u0370'..'\u03FF' &&
                    ch !in '\u1F00'..'\u1FFF'
            }
            if (hasNonAsciiLatinDiacritic) return true
        }
        return false
    }

    /**
     * Detects unmistakably garbled Latin-only ML Kit OCR output produced from Greek script
     * (e.g. "Enonyma Kuvnyou Ewpyia", "Anölalžn", "0oponori Kh Aeeh - Enapeh", "Nikoпoulos",
     * "Oopoaotikh", "Mnovtatsa") while keeping clean Latin/European business names
     * ("FREGIO", "PIZZA CHRIS", "MÜLLER", "CAFÉ", "ŻABKA", "REWE", "CARREFOUR", etc.) intact.
     */
    internal fun isLikelyGarbledLatinGreek(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false

        // Rule C: Greek fiscal start/end headers and their common Latin-OCR garbled variants
        if (GREEK_FISCAL_HEADER_REGEX.containsMatchIn(foldGreekUpper(trimmed))) {
            return true
        }

        val words = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
        for (word in words) {
            // 1. Mixed Cyrillic/Greek + Latin inside the same word (e.g. "Nikoпoulos", "Εwpyia")
            var hasLatin = false
            var hasGreek = false
            var hasCyrillic = false
            for (ch in word) {
                when {
                    ch in 'A'..'Z' || ch in 'a'..'z' -> hasLatin = true
                    ch in '\u0370'..'\u03FF' || ch in '\u1F00'..'\u1FFF' -> hasGreek = true
                    ch in '\u0400'..'\u04FF' -> hasCyrillic = true
                }
            }
            if ((hasLatin && hasCyrillic) || (hasLatin && hasGreek) || (hasGreek && hasCyrillic)) {
                return true
            }
            // Rule A: Foreign diacritics outside our 9 Latin languages or mixed diacritic families (e.g. "Anölalžn")
            if (hasForeignOrMixedDiacritics(word)) {
                return true
            }
            // Rule B: Digit embedded in a letter word from OCR Φ->0 / Ι->1 / Ε->3 (e.g. "0oponori")
            if (hasDigitEmbeddedInWord(word)) {
                return true
            }
        }

        val upper = trimmed.uppercase(Locale.ROOT)
        // 2. Explicit Latin-garbled Greek OCR stems
        if (GARBLED_LATIN_GREEK_TOKENS.any { upper.contains(it) }) {
            return true
        }

        // 3. Structural Greek-to-Latin OCR consonant/letter-pattern artifacts in Latin-only words
        val latinOnlyWords = words
            .map { it.replace(Regex("[^A-Za-z]"), "").uppercase(Locale.ROOT) }
            .filter { it.length >= 4 }
        if (latinOnlyWords.isEmpty()) return false

        val garbledWordCount = latinOnlyWords.count { w ->
            // Impossible consonant clusters from ML Kit misreading Greek ν/υ/ω/π/β/θ/φ/ξ:
            // e.g. Kuvnyou (VNY), Ewpyia (EWP/WPY), Mnovtatsa (MNOV), Koyntoypiqth (Q not followed by U)
            Regex("""(?:VNY|NVM|NVY|MNOV|MNOY|EWP|WPY|WPI|PWA|PWL|YWP|KWR|GWR|TWY|VPY|NVG)""").containsMatchIn(w) ||
                // Q not followed by U inside a word (ML Kit maps Greek Φ/Θ/Ω to Q, e.g. Koyntoypiqth, Qarmakeio)
                Regex("""Q(?!U)[A-Z]""").containsMatchIn(w) ||
                // 5+ consecutive vowels/y (ML Kit maps Greek Δ/Λ/Θ/Φ/Ξ/Σ to A/O/E, e.g. Anoaeieh, Taaaeiac)
                Regex("""[AEIOUY]{5,}""").containsMatchIn(w) ||
                // Greek-OCR uppercase endings combined with internal Greek lookalike pairs
                (Regex("""(?:IKH|HKH|KHS|THS|EIEH|OAO)$""").containsMatchIn(w) &&
                    Regex("""(?:OO|AO|OA|AEI|EIE|YNP|PWL|KAO|TEA|MEP)""").containsMatchIn(w))
        }

        return garbledWordCount > 0
    }

    /**
     * Primary parsing method supporting ML Kit Text (with spatial bounding boxes)
     * and raw string fallback, plus optional AADE QR data.
     */
    internal fun parseReceipt(
        visionText: Text?,
        rawText: String,
        aadeQr: String? = null,
        availableCategories: List<ExpenseCategory> = emptyList(),
        learnedCategorySuggester: ((merchantTitle: String, merchantAfm: String) -> String?)? = null,
        preResolvedQrData: InternalQrData? = null
    ): ParsedReceiptData {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }

        // 1. Extract Store Name from the beginning of the receipt (with optional ML Kit font-height boost)
        val (ocrStoreName, ocrSuggestedCategory) = extractStoreName(lines, rawText, availableCategories, visionText)
        var storeName = ocrStoreName
        var suggestedCategory = ocrSuggestedCategory

        // 2. Extract Total Amount (existing OCR behavior unchanged)
        var amount = ReceiptAmountAndQrParser.extractTotalAmount(lines, visionText)

        // 3. Extract AFM & Date + merge verified AADE QR metadata when present
        var merchantAfm = ReceiptAmountAndQrParser.extractAfm(rawText)
        var timestamp = ReceiptAmountAndQrParser.extractDate(rawText) ?: System.currentTimeMillis()

        val qrData = preResolvedQrData ?: aadeQr?.takeIf { it.isNotBlank() }?.let {
            ReceiptAmountAndQrParser.parseAadeQrInternal(it)
        }

        if (qrData != null) {
            if (qrData.amount > 0.0) {
                amount = qrData.amount
            }
            if (qrData.merchantAfm.isNotBlank()) {
                merchantAfm = qrData.merchantAfm
            }
            if (qrData.timestamp > 0L) {
                timestamp = qrData.timestamp
            }
            if (qrData.merchantName.isNotBlank()) {
                val normQrMerchant = qrData.merchantName.uppercase(Locale.ROOT)
                val knownFromQr = GREEK_KNOWN_MERCHANTS.entries.firstOrNull { (k, _) ->
                    normQrMerchant.contains(k)
                }?.value
                if (knownFromQr != null) {
                    storeName = knownFromQr.displayName
                    suggestedCategory = detectCategoryFromContent(
                        knownFromQr.displayName,
                        "$rawText ${qrData.merchantName}",
                        availableCategories
                    ).ifBlank { knownFromQr.defaultCategory }
                } else {
                    // Clean Greek/Latin issuer name from AADE / e-invoice QR ALWAYS wins over Latin-garbled OCR
                    storeName = qrData.merchantName.trim('"', '\'', '«', '»', '“', '”', '„', '*', ' ').trim()
                    val catFromQrName = matchCategoryByName(storeName, availableCategories).ifBlank {
                        detectCategoryFromContent(storeName, "$rawText ${qrData.merchantName}", availableCategories)
                    }
                    if (catFromQrName.isNotBlank()) {
                        suggestedCategory = catFromQrName
                    }
                }
            } else if (storeName.isBlank() && qrData.merchantAfm.isNotBlank()) {
                val knownByQrAfm = GREEK_AFM_MERCHANTS[qrData.merchantAfm]
                if (knownByQrAfm != null) {
                    storeName = knownByQrAfm.displayName
                    suggestedCategory = detectCategoryFromContent(
                        knownByQrAfm.displayName,
                        rawText,
                        availableCategories
                    ).ifBlank { knownByQrAfm.defaultCategory }
                }
            }
        }

        // 4. Prefer learned category when available, otherwise resolve via heuristic rules
        val learnedCat = learnedCategorySuggester?.invoke(storeName, merchantAfm)?.takeIf { it.isNotBlank() }
        val resolvedCategory = if (learnedCat != null) {
            resolveCategory(learnedCat, availableCategories)
        } else {
            resolveCategory(suggestedCategory, availableCategories)
        }

        return ParsedReceiptData(
            title = storeName,
            amount = amount,
            timestamp = timestamp,
            suggestedCategoryName = resolvedCategory,
            merchantAfm = merchantAfm,
            rawExtractedText = rawText,
            isFromQr = qrData != null && qrData.amount > 0.0
        )
    }

    fun parseOcrText(
        text: String,
        availableCategories: List<ExpenseCategory> = emptyList()
    ): ParsedReceiptData {
        return parseReceipt(
            visionText = null,
            rawText = text,
            aadeQr = null,
            availableCategories = availableCategories
        )
    }

    fun parseAadeQr(
        qrText: String,
        availableCategories: List<ExpenseCategory> = emptyList()
    ): ParsedReceiptData {
        val qrData = ReceiptAmountAndQrParser.parseAadeQrInternal(qrText)
        val ocrParsed = parseOcrText(qrText, availableCategories)
        val finalAmount = if (qrData.amount > 0.0) qrData.amount else ocrParsed.amount
        val finalAfm = if (qrData.merchantAfm.isNotBlank()) qrData.merchantAfm else ocrParsed.merchantAfm
        val finalTitle = when {
            qrData.merchantName.isNotBlank() -> qrData.merchantName
            ocrParsed.title.isNotBlank() && ocrParsed.title != "Αγορά απόδειξης" -> ocrParsed.title
            else -> "Απόδειξη"
        }

        return ParsedReceiptData(
            title = finalTitle,
            amount = finalAmount,
            timestamp = if (qrData.timestamp > 0) qrData.timestamp else System.currentTimeMillis(),
            suggestedCategoryName = ocrParsed.suggestedCategoryName.ifBlank { defaultCategory(availableCategories) },
            merchantAfm = finalAfm,
            rawExtractedText = qrText,
            isFromQr = true
        )
    }

    private val LEGAL_COMPANY_SUFFIXES = listOf(
        "ΚΑΙ ΣΙΑ ΟΕ", "ΚΑΙ ΣΙΑ Ο.Ε.", "ΚΑΙ ΣΙΑ ΕΕ", "ΚΑΙ ΣΙΑ Ε.Ε.", "& ΣΙΑ ΟΕ", "& ΣΙΑ Ο.Ε.",
        "& ΣΙΑ ΕΕ", "& ΣΙΑ Ε.Ε.", "ΚΑΙ ΣΙΑ", "& ΣΙΑ", "KAI SIA OE", "KAI SIA EE", "KAI SIA",
        "ΜΟΝΟΠΡΟΣΩΠΗ Α.Ε.", "ΜΟΝΟΠΡΟΣΩΠΗ ΑΕ", "ΜΟΝΟΠΡΟΣΩΠΗ ΙΚΕ", "ΜΟΝΟΠΡΟΣΩΠΗ Ι.Κ.Ε.",
        "MONOPROSWPH AE", "MONOPROSWPH IKE", "ΜΟΝ. ΙΚΕ", "Μ.Α.Ε.",
        "Α.Β.Ε.Ε.", "ΑΒΕΕ", "A.B.E.E.", "ABEE",
        "Α.Ε.Ε.", "ΑΕΕ", "A.E.E.", "AEE",
        "Α.Ε.", "ΑΕ", "A.E.", "AE",
        "Ο.Ε.", "ΟΕ", "O.E.", "OE",
        "Ε.Ε.", "ΕΕ", "E.E.", "EE",
        "Ε.Π.Ε.", "ΕΠΕ", "E.P.E.", "EPE",
        "Ι.Κ.Ε.", "ΙΚΕ", "I.K.E.", "IKE",
        "ΥΙΟΙ", "ΑΦΟΙ", "AFOI", "YIOI",
        "GMBH & CO. KG", "GMBH", "SARL", "S.A.R.L.", "S.A.S.", "SAS",
        "S.R.L.", "SRL", "S.P.A.", "SPA", "S.L.", "B.V.", "N.V.",
        "SP. Z O.O.", "PLC", "CORP", "LTD", "SA", "S.A.", "LLC", "INC"
    )

    /**
     * Extracts store/merchant name from the top/beginning of the receipt lines.
     * Uses a generalized scoring algorithm to distinguish genuine commercial business titles
     * from graphic logo OCR artifacts, document headers, machine info, and addresses.
     */
    private fun extractStoreName(
        lines: List<String>,
        fullText: String,
        availableCategories: List<ExpenseCategory>,
        visionText: Text? = null
    ): Pair<String, String> {
        val topLines = lines.take(12)
        val upperTopText = foldGreekUpper(topLines.joinToString("\n"))
        val upperFullText = foldGreekUpper(fullText)

        // Optional ML Kit header line heights for larger-font merchant prominence boost
        val lineHeightByText: Map<String, Int> = if (visionText != null) {
            val map = HashMap<String, Int>()
            for (block in visionText.textBlocks) {
                for (mlLine in block.lines) {
                    val h = mlLine.boundingBox?.height() ?: continue
                    val key = mlLine.text.trim()
                    if (key.isNotBlank() && h > (map[key] ?: 0)) {
                        map[key] = h
                    }
                }
            }
            map
        } else emptyMap()
        val medianLineHeight = if (lineHeightByText.isNotEmpty()) {
            val sorted = lineHeightByText.values.sorted()
            sorted[sorted.size / 2]
        } else 0

        val afm = ReceiptAmountAndQrParser.extractAfm(fullText)
        if (afm.isNotBlank()) {
            val merchantByAfm = GREEK_AFM_MERCHANTS[afm]
            if (merchantByAfm != null) {
                return Pair(merchantByAfm.displayName, detectCategoryFromContent(merchantByAfm.displayName, upperFullText, availableCategories))
            }
        }

        // 1. Direct Known Chain Match (check top lines first, then full receipt)
        for ((knownKey, merchant) in GREEK_KNOWN_MERCHANTS) {
            if (containsMerchantKey(upperTopText, knownKey)) {
                return Pair(merchant.displayName, detectCategoryFromContent(merchant.displayName, upperFullText, availableCategories))
            }
        }
        for ((knownKey, merchant) in GREEK_KNOWN_MERCHANTS) {
            if (containsMerchantKey(upperFullText, knownKey)) {
                return Pair(merchant.displayName, detectCategoryFromContent(merchant.displayName, upperFullText, availableCategories))
            }
        }

        // 2. Score candidate lines from top of the receipt
        data class CandidateScore(
            val line: String,
            val cleaned: String,
            val score: Int,
            val lineIndex: Int
        )

        val candidates = mutableListOf<CandidateScore>()
        val isLatinOcrGreek = isLatinOcrGreekReceipt(fullText)
        val firstIssuerBoundaryIdx = topLines.indexOfFirst { ISSUER_HEADER_BOUNDARY_REGEX.containsMatchIn(foldGreekUpper(it)) }
            .let { if (it >= 0) it else topLines.size }
        val scanLimit = if (isLatinOcrGreek && firstIssuerBoundaryIdx > 0) {
            firstIssuerBoundaryIdx
        } else {
            topLines.size
        }
        var inCustomerSection = false

        for (i in 0 until scanLimit) {
            val raw = topLines[i]
            val foldedRaw = foldGreekUpper(raw)
            if (CUSTOMER_SECTION_HEADER_REGEX.containsMatchIn(foldedRaw)) {
                inCustomerSection = true
                continue
            }
            if (inCustomerSection) {
                // Lines immediately inside a Customer / Recipient block must never be treated as the issuer
                continue
            }
            // Skip fiscal start/end header lines & garbled OCR lines without stopping — keep checking lines below!
            if (GREEK_FISCAL_HEADER_REGEX.containsMatchIn(foldedRaw)) continue
            if (isLikelyGarbledLatinGreek(raw)) continue

            val cleaned = cleanStoreNameLine(raw)
            if (!isAcceptableStoreCandidate(cleaned)) continue
            if (isLikelyGarbledLatinGreek(cleaned)) continue
            if (isLatinOcrGreek && hasSuspiciousGreekContextDiacritics(cleaned)) continue

            var score = 25 - (i * 2) // Strong preference for earlier lines

            // Prioritize lines in the Issuer header block (above AFM / DOY / Tel / Date / Customer block)
            if (i < firstIssuerBoundaryIdx) {
                score += 20
            }

            // Greek-Receipt Context Guard: prefer clean pure-ASCII issuer brands (e.g. PIZZA CHRIS, FREGIO, LIDL)
            if (isLatinOcrGreek && cleaned.all { it.code < 128 }) {
                score += 15
            }

            // Larger font height boost from ML Kit bounding boxes (common for store header logos/names)
            if (medianLineHeight > 0) {
                val h = lineHeightByText[raw] ?: 0
                if (h >= (medianLineHeight * 1.25).toInt()) {
                    score += 25
                }
            }

            val upper = foldGreekUpper(cleaned)

            // Positive Indicator 1: Contains legal corporate suffix (ΟΕ, ΑΕ, ΙΚΕ, GMBH, SARL, etc.)
            val hasLegalSuffix = LEGAL_COMPANY_SUFFIXES.any { suffix ->
                Regex("""(?:^|\s)${Regex.escape(suffix)}(?:$|\s)""").containsMatchIn(upper)
            }
            if (hasLegalSuffix) score += 60

            // Positive Indicator 2: Contains store/trade descriptor (ΥΠΕΡΑΓΟΡΑ, ΦΟΥΡΝΟΣ, BOULANGERIE, APOTHEKE, etc.)
            val hasStoreType = GREEK_STORE_TYPE_CATEGORIES.keys.any { upper.contains(it) }
            if (hasStoreType) score += 60

            // Positive Indicator 3: Multi-word business title (2 to 5 words)
            val wordCount = cleaned.split(Regex("\\s+")).count { it.isNotBlank() }
            if (wordCount in 2..5) score += 30

            // Negative Indicator: Isolated short word (<= 4 chars)
            if (wordCount == 1 && cleaned.length <= 4) {
                score -= 50
            }

            candidates.add(CandidateScore(raw, cleaned, score, i))
        }

        if (candidates.isNotEmpty()) {
            val winner = candidates.maxByOrNull { it.score }!!
            val cleanedTitle = cleanStoreDisplayName(winner.cleaned)
            val formatted = toGreekTitleCase(cleanedTitle)
            val category = detectCategoryFromContent(formatted, upperFullText, availableCategories)
            return Pair(formatted, category)
        }

        // Fallback: If no candidate scored, take first clean non-garbled candidate above customer/issuer boundary
        var fallbackInCustomer = false
        val fallbackLimit = minOf(8, scanLimit)
        for (l in topLines.take(fallbackLimit)) {
            val foldedLine = foldGreekUpper(l)
            if (CUSTOMER_SECTION_HEADER_REGEX.containsMatchIn(foldedLine)) {
                fallbackInCustomer = true
                continue
            }
            if (fallbackInCustomer) continue
            if (GREEK_FISCAL_HEADER_REGEX.containsMatchIn(foldedLine)) continue
            if (isLikelyGarbledLatinGreek(l)) continue
            val cl = cleanStoreNameLine(l)
            if (isAcceptableStoreCandidate(cl) &&
                !isLikelyGarbledLatinGreek(cl) &&
                (!isLatinOcrGreek || !hasSuspiciousGreekContextDiacritics(cl)) &&
                cl.length in 3..40
            ) {
                val formatted = toGreekTitleCase(cl)
                return Pair(formatted, detectCategoryFromContent(formatted, upperFullText, availableCategories))
            }
        }
        // Prefer clean empty title over garbled Latin-Greek text, while STILL inferring category from full text
        return Pair("", detectCategoryFromContent("", upperFullText, availableCategories))
    }

    private fun containsMerchantKey(upperText: String, key: String): Boolean {
        return if (key.length <= 4) {
            Regex("""(?:^|[^\p{L}\p{Nd}])${Regex.escape(key)}(?:$|[^\p{L}\p{Nd}])""").containsMatchIn(upperText)
        } else {
            upperText.contains(key)
        }
    }

    /**
     * Cleans legal suffixes and trading noise from the display store title.
     * e.g. "ΛΙΝΤΛ ΕΛΛΑΣ ΚΑΙ ΣΙΑ ΟΕ, ΥΠΕΡΑΓΟΡΑ" -> "ΛΙΝΤΛ ΕΛΛΑΣ"
     * e.g. "ΨΗΤΟΠΩΛΕΙΟ Ο ΜΠΑΜΠΗΣ Ο.Ε." -> "ΨΗΤΟΠΩΛΕΙΟ Ο ΜΠΑΜΠΗΣ"
     */
    private fun cleanStoreDisplayName(raw: String): String {
        var result = raw

        // Remove trailing commas and descriptors like ", ΥΠΕΡΑΓΟΡΑ", ", ΠΑΝΤΟΠΩΛΕΙΟ"
        val commaIdx = result.indexOf(',')
        if (commaIdx > 3) {
            val beforeComma = result.substring(0, commaIdx).trim()
            val afterComma = result.substring(commaIdx + 1).trim().uppercase(Locale.ROOT)
            val isDescriptorAfter = GREEK_STORE_TYPE_CATEGORIES.keys.any { afterComma.contains(it) } ||
                    LEGAL_COMPANY_SUFFIXES.any { afterComma.contains(it) }
            if (isDescriptorAfter && beforeComma.length >= 3) {
                result = beforeComma
            }
        }

        // Remove common legal suffixes from end of name
        for (suffix in LEGAL_COMPANY_SUFFIXES) {
            val regex = Regex("""(?i)\s+${Regex.escape(suffix)}\s*$""")
            if (regex.containsMatchIn(result)) {
                val stripped = regex.replace(result, "").trim()
                if (stripped.length >= 3) {
                    result = stripped
                }
            }
        }

        return result
    }

    private fun cleanStoreNameLine(line: String): String {
        return line
            .trim()
            .trim('"', '\'', '«', '»', '“', '”', '„', '*', '-', '_', '.', ':', ';')
            .replace(Regex("[^\\p{L}\\p{Nd}\\s&.'-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"', '\'', '«', '»', '“', '”', '„', '*', '-', '_', '.', ':', ';')
            .trim()
    }

    private fun isAcceptableStoreCandidate(line: String): Boolean {
        if (line.length < 3) return false
        val upper = foldGreekUpper(line)

        // Must have at least 2 letters
        val letterCount = line.count { it.isLetter() }
        if (letterCount < 2) return false

        // Digits shouldn't dominate (e.g. not a register code like Tameio 02 Kat 3624)
        val digitCount = line.count { it.isDigit() }
        if (digitCount >= 3 && digitCount.toDouble() / line.length > 0.25) return false
        if (digitCount > letterCount) return false

        // Disqualify cashier / till / machine patterns
        if (upper.contains("ΤΑΜΕΙΟ") || upper.contains("TAMEIO") ||
            upper.contains("ΧΕΙΡΙΣΤ") || upper.contains("XEIRIST") || upper.contains("CHEIRIST") ||
            upper.contains("ΤΕΡΜΑΤΙΚ") || upper.contains("TERMATIK") ||
            upper.contains("ΠΑΡΑΣΤΑΤΙΚ") || upper.contains("PARASTATIK") ||
            upper.contains("ΑΠΟΔΕΙΞΗ") || upper.contains("APODEIXH") ||
            upper.contains("ΕΙΔΟΣ") || upper.contains("EIDOS")
        ) {
            return false
        }

        val compactUpper = upper.replace(Regex("[.\\s-]"), "")
        if (compactUpper in setOf("APY", "ALP", "TPY", "TDA", "ALS", "ΑΠΥ", "ΑΛΠ", "ΤΠΥ", "ΤΔΑ", "ΑΛΣ")) {
            return false
        }

        val cleanWords = upper.replace(Regex("[^a-zA-Zα-ωΑ-Ω0-9]"), " ").split(Regex("\\s+")).filter { it.isNotBlank() }
        val cashierTokens = setOf("KAT", "ΚΑΤ", "TAM", "ΤΑΜ", "ATM", "POS", "CLERK", "STORE")
        if (cleanWords.any { cashierTokens.contains(it) } && cleanWords.any { it.all { ch -> ch.isDigit() } }) {
            return false
        }

        // Disqualify known receipt non-merchant headers
        for (kw in RECEIPT_DISQUALIFIED_KEYWORDS) {
            if (upper.contains(kw)) {
                return false
            }
        }

        // Disqualify postal codes, address patterns, or priced line items (e.g. "PAGWTO KYPAKKI 15.00")
        if (upper.contains(Regex("""\b\d{5}\b""")) ||
            upper.contains(Regex("""\b\d{3}\s\d{2}\b""")) ||
            upper.contains(Regex("""\b\d+[.,]\d{2}\b""")) ||
            upper.contains('€') || upper.contains('$') || upper.contains('£')
        ) {
            return false
        }

        return true
    }

    private val ACCENTED_GREEK_WORDS = mapOf(
        "ΨΗΤΟΠΩΛΕΙΟ" to "Ψητοπωλείο",
        "ΨΗΤΟΠΩΛΕΙΑ" to "Ψητοπωλεία",
        "ΦΑΡΜΑΚΕΙΟ" to "Φαρμακείο",
        "ΑΡΤΟΠΟΙΕΙΟ" to "Αρτοποιείο",
        "ΑΡΤΟΠΟΙΙΑ" to "Αρτοποιία",
        "ΦΟΥΡΝΟΣ" to "Φούρνος",
        "ΖΑΧΑΡΟΠΛΑΣΤΕΙΟ" to "Ζαχαροπλαστείο",
        "ΚΑΦΕΚΟΠΤΕΙΟ" to "Καφεκοπτείο",
        "ΚΑΦΕΤΕΡΙΑ" to "Καφετέρια",
        "ΕΣΤΙΑΤΟΡΙΟ" to "Εστιατόριο",
        "ΤΑΒΕΡΝΑ" to "Ταβέρνα",
        "ΟΒΕΛΙΣΤΗΡΙΟ" to "Οβελιστήριο",
        "ΨΗΣΤΑΡΙΑ" to "Ψησταριά",
        "ΚΡΕΟΠΩΛΕΙΟ" to "Κρεοπωλείο",
        "ΙΧΘΥΟΠΩΛΕΙΟ" to "Ιχθυοπωλείο",
        "ΟΠΩΡΟΠΩΛΕΙΟ" to "Οπωροπωλείο",
        "ΜΑΝΑΒΙΚΟ" to "Μανάβικο",
        "ΒΙΒΛΙΟΠΩΛΕΙΟ" to "Βιβλιοπωλείο",
        "ΚΟΜΜΩΤΗΡΙΟ" to "Κομμωτήριο",
        "ΠΡΑΤΗΡΙΟ" to "Πρατήριο",
        "ΒΕΝΖΙΝΑΔΙΚΟ" to "Βενζινάδικο",
        "ΣΟΥΠΕΡ" to "Σούπερ",
        "ΜΑΡΚΕΤ" to "Μάρκετ",
        "ΜΙΝΙ" to "Μίνι",
        "ΠΑΝΤΟΠΩΛΕΙΟ" to "Παντοπωλείο",
        "ΠΑΝΤΟΠΩΛΕΙΑ" to "Παντοπωλεία",
        "ΥΠΕΡΑΓΟΡΑ" to "Υπεραγορά",
        "ΕΜΠΟΡΙΟ" to "Εμπόριο",
        "ΚΑΤΑΣΤΗΜΑ" to "Κατάστημα",
        "ΓΩΝΙΑ" to "Γωνία"
    )

    /**
     * Converts Greek / Latin words to Title Case while preserving uppercase corporate forms
     * and accented dictionary store types.
     */
    private fun toGreekTitleCase(text: String): String {
        val uppercaseForms = setOf(
            "ΑΕ", "ΟΕ", "ΕΕ", "ΕΠΕ", "ΙΚΕ", "ΑΕΕ", "ΑΒΕΕ", "LTD", "SA", "PC", "INC", "LLC", "AB", "ΑΒ"
        )
        return text.split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" ") { word ->
            val stripped = word.replace(Regex("[^a-zA-Zα-ωΑ-Ω0-9]"), "").uppercase(Locale.ROOT)
            if (stripped in uppercaseForms) {
                word.uppercase(Locale.ROOT)
            } else if (ACCENTED_GREEK_WORDS.containsKey(stripped)) {
                ACCENTED_GREEK_WORDS[stripped]!!
            } else {
                word.lowercase(Locale.ROOT).replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                }
            }
        }
    }

    private fun resolveCategory(
        suggested: String,
        availableCategories: List<ExpenseCategory>
    ): String {
        if (availableCategories.isEmpty()) {
            return suggested.ifBlank { "Σούπερ Μάρκετ" }
        }
        if (suggested.isNotBlank()) {
            val matched = availableCategories.find {
                it.name.contains(suggested, ignoreCase = true) ||
                suggested.contains(it.name, ignoreCase = true)
            }
            if (matched != null) {
                return matched.name
            }
            return suggested
        }
        return defaultCategory(availableCategories)
    }

    private fun matchCategoryByName(
        storeName: String,
        categories: List<ExpenseCategory>
    ): String {
        val norm = storeName.lowercase(Locale.ROOT)
        for (cat in categories) {
            val catNorm = cat.name.lowercase(Locale.ROOT)
            if (norm.contains(catNorm) || catNorm.contains(norm)) {
                return cat.name
            }
        }
        return ""
    }

    private fun detectCategoryFromContent(
        storeName: String,
        fullText: String,
        categories: List<ExpenseCategory>
    ): String {
        val combined = "$storeName $fullText".uppercase(Locale.ROOT)
        // Strip Greek diacritics too so accented Greek text always matches uniformly
        val folded = combined
            .replace('Ά', 'Α').replace('Έ', 'Ε').replace('Ή', 'Η')
            .replace('Ί', 'Ι').replace('Ϊ', 'Ι').replace('Ό', 'Ο')
            .replace('Ύ', 'Υ').replace('Ϋ', 'Υ').replace('Ώ', 'Ω')

        fun hasAny(vararg needles: String): Boolean = needles.any { folded.contains(it) }

        // 1. Doctor / Pharmacy / Health (Greek + International + Latin-garbled Greek homoglyphs)
        if (hasAny(
                // Pharmacy
                "ΦΑΡΜΑΚ", "PHARM", "APOTHEK", "FARMAC", "APTEK", "WALGREENS", "BOOTS",
                "FARMAK", "OAPMAK", "QAPMAK", "FAPMAK",
                // Doctors & Medical specialties (Greek + Latin + ML Kit Latin-Greek homoglyphs)
                "ΓΙΑΤΡ", "ΙΑΤΡ", "ΠΑΙΔΙΑΤΡ", "ΟΔΟΝΤΙΑΤΡ", "ΠΑΘΟΛΟΓ", "ΚΑΡΔΙΟΛΟΓ", "ΔΕΡΜΑΤΟΛΟΓ",
                "ΟΦΘΑΛΜΙΑΤΡ", "ΓΥΝΑΙΚΟΛΟΓ", "ΟΡΘΟΠΕΔ", "ΨΥΧΟΛΟΓ", "ΦΥΣΙΚΟΘΕΡ", "ΚΛΙΝΙΚ",
                "ΝΟΣΟΚΟΜ", "ΔΙΑΓΝΩΣΤ", "ΜΙΚΡΟΒΙΟΛ", "ΕΠΙΣΚΕΨ", "ΕΞΕΤΑΣ",
                "PAIDIATR", "PAIAIATR", "PAIAIATP", "PAIDIATP", "NAIAIATP", "NAIATP",
                "IATRIK", "IATPIK", "IATROS", "IATPOS", "IATPEIO", "IATREIO",
                "ODONTIATR", "OAONTIATP", "OAONTIATR", "EPISKEPS", "ENISKEP",
                "DIAGNOST", "AIATNWST", "MIKROBIOL", "MIKPOBIOL", "FYSIKOTHER", "OYSIKOOEP",
                "PATHOLOG", "NAOOLOG", "KARDIOLOG", "ORTHOPED",
                "DOCTOR", "CLINIC", "HOSPITAL", "DENTIST", "PEDIATR", "MEDICAL", "MEDIC",
                "ARZT", "ZAHNARZT", "KLINIK", "MEDECIN", "MÉDECIN", "CLINIQUE", "MEDICO",
                "MÉDICO", "CLINICA", "LEKARZ", "SPITAL", "HEALTH"
            ) || Regex("""(?:^|[^A-ZΑ-Ω])DR\.?\s+[A-ZΑ-Ω]{2,}""").containsMatchIn(folded)
        ) {
            return findCategory(
                listOf(
                    "Γιατρ", "Υγεία", "Υγεια", "Φαρμακείο", "Φαρμακ",
                    "Health", "Doctor", "Medical", "Pharmacy",
                    "Gesund", "Arzt", "Santé", "Sante", "Salud", "Salute",
                    "Saúde", "Saude", "Gezond", "Zdrow", "Sănăt", "Sanat"
                ),
                "Υγεία & Φαρμακείο",
                categories
            )
        }

        // 2. Supermarket / Grocery
        if (hasAny(
                "ΣΟΥΠΕΡ", "SOUPER", "SOYPER", "SUPER", "MARKET", "ΜΑΡΚΕΤ", "MAPKET",
                "ΠΑΝΤΟΠΩΛ", "PANTOPOL", "ΜΑΝΑΒ", "MANABIK", "ΚΡΕΟΠ", "KREOPOL", "ΙΧΘΥ",
                "ΥΠΕΡΑΓΟΡ", "YPERAGOR", "YTEPATOP", "ΤΡΟΦΙΜ", "LIDL", "ΛΙΝΤΛ", "AINTA",
                "ΣΚΛΑΒΕΝΙΤ", "SKLAVENIT", "EKAABENIT", "ΜΑΣΟΥΤ", "MASOUT", "ΒΑΣΙΛΟΠ", "VASSILOP",
                "REWE", "ALDI", "EDEKA", "KAUFLAND", "CARREFOUR", "AUCHAN", "MONOPRIX",
                "TESCO", "SAINSBURY", "MERCADONA", "ESSELUNGA", "CONAD", "ALBERT HEIJN",
                "BIEDRONKA", "ZABKA", "ŻABKA", "MEGA IMAGE", "WALMART", "TARGET", "COSTCO",
                "WHOLE FOODS", "GROCER"
            )
        ) {
            return findCategory(
                listOf(
                    "Σούπερ", "Σουπερ", "Super", "Τρόφιμα", "Market", "Grocer",
                    "Supermarkt", "Supermarch", "Supermercado", "Supermercato", "Aliment"
                ),
                "Σούπερ Μάρκετ",
                categories
            )
        }

        // 3. Explicit Bakery / Pastry / Pizza / Dining / Delivery (checked before generic coffee so bakeries/pizzerias stay Food)
        val hasExplicitFoodOrBakery = hasAny(
            "ΦΟΥΡΝ", "FOURN", "FOYRN", "OOYPN", "ΑΡΤΟΠ", "ARTOP",
            "BAKERY", "BÄCKEREI", "BACKEREI", "BOULANGERIE", "PATISSERIE",
            "PANADERIA", "PANETTERIA", "BAKKERIJ", "PIEKARNIA",
            "ΖΑΧΑΡ", "ZAXAR", "ZAXAP", "FREGIO", "PAGWTO", "ΠΑΓΩΤ", "GLUKO", "ΓΛΥΚ",
            "ΜΠΟΥΓΑΤΣ", "BOUGATS", "MPOUGATS", "MPOYTATS", "MNOYTATS", "MNOUGATS", "MNOVTATS",
            "ΤΥΡΟΠΙΤ", "TYROPIT", "SPANAKOPIT",
            "ΕΣΤΙΑΤ", "ESTIATOR", "ΤΑΒΕΡΝ", "TAVERN", "ΨΗΤΟΠ", "PSITOP", "ΟΒΕΛ",
            "PIZZ", "ΠΙΤΣ", "BURGER", "ΜΠΕΡΓΚΕΡ", "ΣΟΥΒΛΑΚ", "SOUVLAK", "GYROS", "ΓΥΡΟΣ",
            "RESTAURANT", "TRATTORIA", "BISTRO", "DELIVERY", "EFOOD", "WOLT",
            "GOODY", "MCDONALD", "KFC", "VENETI", "ΒΕΝΕΤ", "DOMINO"
        )
        if (hasExplicitFoodOrBakery) {
            return findCategory(
                listOf(
                    "Φαγητό", "Φαγητο", "Delivery", "Εστιατόριο", "Food", "Dining", "Restaurant",
                    "Essen", "Nourriture", "Comida", "Cibo", "Eten", "Jedzenie", "Mâncare", "Mancare"
                ),
                "Φαγητό & Delivery",
                categories
            )
        }

        // 4. Cafe & Drinks
        if (hasAny(
                "ΚΑΦΕ", "CAFE", "COFFEE", "KAFE", "KAQE", "ESPRESSO", "FREDDO", "CAPPUCCINO",
                "ΜΠΑΡ", "BAR", "EVEREST", "ΓΡΗΓΟΡ", "GREGORY", "MIKEL",
                "STARBUCKS", "COSTA", "PRET A MANGER"
            )
        ) {
            return findCategory(
                listOf(
                    "Καφέδες", "Καφές", "Καφε", "Coffee", "Cafe", "Έξω", "Ποτά",
                    "Kaffee", "Café", "Caffè", "Koffie", "Kawa", "Cafea"
                ),
                "Καφές & Έξω",
                categories
            )
        }

        // 5. Fuel & Transit
        if (hasAny(
                "ΠΡΑΤΗΡ", "ΒΕΝΖΙΝ", "SHELL", "BP", "EKO", "AVIN", "REVOIL", "ELIN", "ΕΛΙΝ",
                "ΚΑΥΣΙΜ", "GAS", "TANKSTELLE", "PETROL", "ARAL", "ORLEN", "PETROM", "TOTALENERGIES"
            )
        ) {
            return findCategory(
                listOf(
                    "Μετακινήσεις", "Καύσιμα", "Βενζίνη", "Transport", "Transit", "Fuel",
                    "Verkehr", "Benzin", "Carburant", "Transporte", "Trasport", "Vervoer"
                ),
                "Μετακινήσεις",
                categories
            )
        }

        // 6. Technology & Retail
        if (hasAny(
                "PUBLIC", "ΠΛΑΙΣΙΟ", "PLAISIO", "ΚΩΤΣΟΒ", "KOTSOV", "ΓΕΡΜΑΝ", "GERMAN",
                "TECH", "IKEA", "JUMBO", "ΒΙΒΛΙΟ"
            )
        ) {
            return findCategory(
                listOf("Αγορές", "Τεχνολογία", "Ηλεκτρικά", "Shopping", "Tech"),
                "Αγορές & Τεχνολογία",
                categories
            )
        }

        // 7. Clothing & Fashion
        if (hasAny(
                "ZARA", "H&M", "BERSHKA", "STRADIVARIUS", "PULL", "OYSHO", "MASSIMO",
                "ΕΝΔΥΣ", "ΥΠΟΔΗΣ"
            )
        ) {
            return findCategory(
                listOf("Ένδυση", "Υπόδηση", "Ρούχα", "Fashion", "Clothing"),
                "Ένδυση & Υπόδηση",
                categories
            )
        }

        // 8. Personal Care / Barber
        if (hasAny("ΚΟΜΜΩΤ", "BARBER", "BEAUTY", "HAIR", "HONDOS", "SEPHORA")) {
            return findCategory(
                listOf("Προσωπική", "Φροντίδα", "Ομορφιά", "Beauty", "Care"),
                "Προσωπική Φροντίδα",
                categories
            )
        }

        // 9. Utilities & Bills
        if (hasAny("ΔΕΗ", "DEI", "ΕΥΔΑΠ", "EYDAP", "ΕΥΑΘ", "COSMOTE", "VODAFONE", "NOVA", "PROTERGIA")) {
            return findCategory(
                listOf("Λογαριασμοί", "Ρεύμα", "Νερό", "Τηλεφωνία", "Bills", "Utilities"),
                "Λογαριασμοί",
                categories
            )
        }

        return defaultCategory(categories)
    }

    private fun findCategory(keywords: List<String>, defaultName: String, categories: List<ExpenseCategory>): String {
        if (categories.isNotEmpty()) {
            for (kw in keywords) {
                val matched = categories.find { it.name.contains(kw, ignoreCase = true) }
                if (matched != null) return matched.name
            }
            for (kw in keywords) {
                val matchedByVoice = categories.find { it.voiceKeywords.contains(kw, ignoreCase = true) }
                if (matchedByVoice != null) return matchedByVoice.name
            }
        }
        return defaultName
    }

    private fun defaultCategory(categories: List<ExpenseCategory>): String {
        return categories.firstOrNull {
            it.name.contains("Σούπερ", ignoreCase = true) ||
            it.name.contains("Super", ignoreCase = true)
        }?.name ?: categories.firstOrNull()?.name ?: "Σούπερ Μάρκετ"
    }
}
