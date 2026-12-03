package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.BakeryDining
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Icecream
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Liquor
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PedalBike
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SmokingRooms
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Toys
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.Yard
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.util.GreekVoiceParser

object CategoryIconHelper {
    fun getIcon(key: String): ImageVector {
        return when (key.lowercase()) {
            // Core / Existing keys (preserved for full backward compatibility)
            "cart" -> Icons.Default.ShoppingCart
            "kiosk" -> Icons.Default.Storefront
            "food" -> Icons.Default.Restaurant
            "coffee" -> Icons.Default.LocalCafe
            "sports" -> Icons.Default.FitnessCenter
            "gas_station", "car" -> Icons.Default.LocalGasStation
            "medical" -> Icons.Default.LocalHospital
            "house" -> Icons.Default.Home
            "electric" -> Icons.Default.Bolt
            "gas" -> Icons.Default.Whatshot
            "apartment" -> Icons.Default.Apartment
            "loan" -> Icons.Default.AccountBalance
            "car_payment" -> Icons.Default.DirectionsCar
            "pets" -> Icons.Default.Pets
            "debt" -> Icons.Default.Receipt
            "entertainment" -> Icons.Default.Celebration
            "gift" -> Icons.Default.CardGiftcard
            "bill" -> Icons.AutoMirrored.Filled.ReceiptLong
            "school" -> Icons.Default.School
            "travel", "flight" -> Icons.Default.Flight
            "tech", "phone" -> Icons.Default.Smartphone
            "work" -> Icons.Default.Work
            "beauty", "care" -> Icons.Default.Face
            "savings", "goal" -> Icons.Default.Savings
            "star" -> Icons.Default.Star

            // Expanded icon range
            "fastfood" -> Icons.Default.Fastfood
            "bakery" -> Icons.Default.BakeryDining
            "bar" -> Icons.Default.LocalBar
            "bottle" -> Icons.Default.Liquor
            "smoking" -> Icons.Default.SmokingRooms
            "icecream" -> Icons.Default.Icecream
            "water" -> Icons.Default.WaterDrop
            "wifi" -> Icons.Default.Wifi
            "tv" -> Icons.Default.Tv
            "furniture" -> Icons.Default.Chair
            "cleaning" -> Icons.Default.CleaningServices
            "repair" -> Icons.Default.Build
            "garden" -> Icons.Default.Yard
            "transit" -> Icons.Default.DirectionsBus
            "taxi" -> Icons.Default.LocalTaxi
            "parking" -> Icons.Default.LocalParking
            "bike" -> Icons.Default.PedalBike
            "hotel" -> Icons.Default.Hotel
            "beach" -> Icons.Default.BeachAccess
            "luggage" -> Icons.Default.Luggage
            "pharmacy" -> Icons.Default.Medication
            "clinic" -> Icons.Default.MedicalServices
            "baby" -> Icons.Default.ChildCare
            "toys" -> Icons.Default.Toys
            "books" -> Icons.Default.MenuBook
            "shopping_bag" -> Icons.Default.ShoppingBag
            "clothes" -> Icons.Default.Checkroom
            "spa" -> Icons.Default.Spa
            "soccer" -> Icons.Default.SportsSoccer
            "movies" -> Icons.Default.Movie
            "music" -> Icons.Default.MusicNote
            "gaming" -> Icons.Default.SportsEsports
            "camera" -> Icons.Default.PhotoCamera
            "laptop" -> Icons.Default.Laptop
            "credit_card" -> Icons.Default.CreditCard
            "payments" -> Icons.Default.Payments
            "invest" -> Icons.AutoMirrored.Filled.TrendingUp
            "insurance" -> Icons.Default.VerifiedUser
            "charity" -> Icons.Default.VolunteerActivism
            else -> Icons.Default.Category
        }
    }

    fun getIconForCategoryName(categoryName: String, iconKey: String? = null): ImageVector {
        if (!iconKey.isNullOrBlank() && iconKey != "other") {
            return getIcon(iconKey)
        }
        val norm = GreekVoiceParser.normalizeGreek(categoryName.trim().lowercase())
        return when {
            norm.contains("σουπερ") || norm.contains("supermarket") || norm.contains("μαρκετ") -> getIcon("cart")
            norm.contains("φαγητο") || norm.contains("food") || norm.contains("ταβερν") || norm.contains("σουβλακ") || norm.contains("πιτσ") -> getIcon("food")
            norm.contains("καφ") || norm.contains("coffee") -> getIcon("coffee")
            norm.contains("βενζιν") || norm.contains("καυσιμ") || norm.contains("διοδι") -> getIcon("gas_station")
            norm.contains("λογαριασμ") || norm.contains("σπιτι") || norm.contains("ενοικι") || norm.contains("δεη") || norm.contains("ρευμα") || norm.contains("νερο") -> getIcon("house")
            norm.contains("υγεια") || norm.contains("φαρμακ") || norm.contains("γιατρ") -> getIcon("medical")
            norm.contains("διασκεδασ") || norm.contains("ψυχαγωγ") || norm.contains("ποτο") || norm.contains("σινεμα") -> getIcon("entertainment")
            norm.contains("σχολει") || norm.contains("φροντιστηρ") || norm.contains("μαθημα") -> getIcon("school")
            norm.contains("ταξιδ") || norm.contains("διακοπ") || norm.contains("ξενοδοχει") -> getIcon("flight")
            norm.contains("αποταμιευ") || norm.contains("στοχ") || norm.contains("savings") || norm.contains("goal") -> getIcon("savings")
            else -> getIcon(iconKey ?: "other")
        }
    }

    fun getColorForCategoryName(categoryName: String): Color {
        val norm = GreekVoiceParser.normalizeGreek(categoryName.trim().lowercase())
        return when {
            norm.contains("σουπερ") || norm.contains("supermarket") || norm.contains("μαρκετ") -> Color(0xFF059669)
            norm.contains("φαγητο") || norm.contains("food") || norm.contains("καφ") -> Color(0xFFEF4444)
            norm.contains("λογαριασμ") || norm.contains("σπιτι") || norm.contains("ενοικι") -> Color(0xFF0D9488)
            norm.contains("βενζιν") || norm.contains("καυσιμ") || norm.contains("μετακινησ") -> Color(0xFFEA580C)
            norm.contains("υγεια") || norm.contains("φαρμακ") -> Color(0xFFEC4899)
            norm.contains("διασκεδασ") || norm.contains("ψυχαγωγ") -> Color(0xFF8B5CF6)
            norm.contains("αποταμιευ") || norm.contains("στοχ") || norm.contains("savings") || norm.contains("goal") -> Color(0xFF059669)
            else -> Color(0xFF059669)
        }
    }

    val availableIcons = listOf(
        // Food & Daily Shopping
        "cart" to "Σούπερ Μάρκετ",
        "kiosk" to "Ψιλικά / Περίπτερο",
        "food" to "Φαγητό έξω / Delivery",
        "fastfood" to "Γρήγορο Φαγητό",
        "bakery" to "Φούρνος / Αρτοποιείο",
        "coffee" to "Καφέδες / Πρωινό",
        "bar" to "Ποτά / Μπαρ",
        "bottle" to "Μπουκάλι / Ποτά",
        "smoking" to "Κάπνισμα",
        "icecream" to "Γλυκά / Παγωτό",
        "shopping_bag" to "Ψώνια / Αγορές",
        "clothes" to "Ρούχα / Παπούτσια",

        // Home & Utilities
        "house" to "Ενοίκιο / Σπίτι",
        "apartment" to "Κοινόχρηστα",
        "electric" to "Ρεύμα / ΔΕΗ",
        "water" to "Νερό / Ύδρευση",
        "gas" to "Αέριο / Θέρμανση",
        "wifi" to "Internet / Τηλεφωνία",
        "tv" to "Συνδρομές / TV",
        "furniture" to "Έπιπλα / Διακόσμηση",
        "cleaning" to "Καθαριότητα",
        "repair" to "Επισκευές / Εργαλεία",
        "garden" to "Κήπος / Φυτά",

        // Transport & Travel
        "gas_station" to "Βενζίνη / Καύσιμα",
        "car_payment" to "Αυτοκίνητο",
        "transit" to "ΜΜΜ / Λεωφορείο",
        "taxi" to "Ταξί",
        "parking" to "Πάρκινγκ / Διόδια",
        "bike" to "Ποδήλατο",
        "travel" to "Ταξίδια / Πτήσεις",
        "hotel" to "Ξενοδοχείο / Διαμονή",
        "beach" to "Διακοπές / Παραλία",
        "luggage" to "Αποσκευές / Εκδρομές",

        // Health, Family & Education
        "medical" to "Γιατρός / Υγεία",
        "pharmacy" to "Φαρμακείο",
        "clinic" to "Ιατρικές Υπηρεσίες",
        "baby" to "Παιδιά / Βρεφικά",
        "toys" to "Παιχνίδια",
        "pets" to "Κατοικίδια",
        "school" to "Σχολείο / Εκπαίδευση",
        "books" to "Βιβλία / Μάθηση",

        // Lifestyle, Leisure & Personal
        "beauty" to "Περιποίηση / Κομμωτήριο",
        "spa" to "Ευεξία / Spa",
        "sports" to "Γυμναστήριο / Άσκηση",
        "soccer" to "Αθλητισμός",
        "entertainment" to "Διασκέδαση / Πάρτι",
        "movies" to "Σινεμά / Ταινίες",
        "music" to "Μουσική / Συναυλίες",
        "gaming" to "Gaming",
        "camera" to "Φωτογραφία / Χόμπι",
        "gift" to "Δώρα",

        // Work, Tech & Finance
        "tech" to "Τεχνολογία / Κινητό",
        "laptop" to "Υπολογιστές",
        "work" to "Επαγγελματικά / Γραφείο",
        "loan" to "Δάνεια / Τράπεζα",
        "credit_card" to "Κάρτες",
        "payments" to "Μισθός / Πληρωμές",
        "savings" to "Αποταμίευση & Στόχοι",
        "invest" to "Επενδύσεις",
        "bill" to "Λογαριασμοί",
        "debt" to "Χρωστούμενα",
        "insurance" to "Ασφάλεια",
        "charity" to "Φιλανθρωπία / Δωρεές",
        "star" to "Ειδικά / Προσωπικά",
        "other" to "Άλλα / Διάφορα"
    )

    // Expanded wide-spectrum category colors (36 distinct, non-repetitive hues)
    val availableCategoryColors = listOf(
        0xFFDC2626L to "Βαθύ Κόκκινο (Crimson)",
        0xFFFF5722L to "Κοραλλί Κόκκινο (Vermilion)",
        0xFFFB7185L to "Σομόν / Κοραλλί (Coral Rose)",
        0xFF881337L to "Μπορντό (Burgundy)",
        0xFFC2410CL to "Τερακότα (Terracotta)",
        0xFFF97316L to "Ζωντανό Πορτοκαλί (Orange)",
        0xFFF59E0BL to "Κεχριμπαρένιο (Amber)",
        0xFFEAB308L to "Ηλιόλουστο Κίτρινο (Gold)",
        0xFFA16207L to "Μουσταρδί / Ώχρα (Ochre)",
        0xFF84CC16L to "Ηλεκτρικό Λάιμ (Lime)",
        0xFF4D7C0FL to "Λαδί (Olive)",
        0xFF16A34AL to "Πράσινο Φύλλου (Leaf Green)",
        0xFF166534L to "Πράσινο Δάσους (Forest)",
        0xFF059669L to "Σμαραγδί (Emerald)",
        0xFF14B8A6L to "Μέντα / Τιρκουάζ (Turquoise)",
        0xFF0F766EL to "Βαθύ Πετρόλ (Petrol Teal)",
        0xFF06B6D4L to "Φωτεινό Κυανό (Cyan)",
        0xFF0284C7L to "Μπλε Ουρανού (Sky Blue)",
        0xFF38BDF8L to "Γαλάζιο (Ice Azure)",
        0xFF2563EBL to "Βασιλικό Μπλε (Royal Blue)",
        0xFF1E3A8AL to "Ναυτικό Μπλε (Navy)",
        0xFF60A5FAL to "Απαλό Μπλε (Periwinkle)",
        0xFF4F46E5L to "Ηλεκτρικό Indigo",
        0xFF818CF8L to "Λεβάντα (Lavender)",
        0xFF7C3AEDL to "Βιολετί (Violet)",
        0xFFA855F7L to "Ορχιδέα / Λιλά (Orchid)",
        0xFF581C87L to "Βαθύ Δαμασκηνί (Aubergine)",
        0xFFD946EFL to "Φούξια (Fuchsia)",
        0xFFDB2777L to "Ματζέντα (Magenta)",
        0xFFF472B6L to "Ροζ Φλαμίνγκο (Pink)",
        0xFF9D174DL to "Σκούρο Μούρο (Plum Rose)",
        0xFF78350FL to "Σοκολατί Καφέ (Espresso)",
        0xFFB45309L to "Καραμέλα / Χαλκός (Caramel)",
        0xFF78716CL to "Θερμό Γκρι (Taupe)",
        0xFF64748BL to "Ψυχρό Γκρι (Steel Slate)",
        0xFF1E293BL to "Ανθρακί (Charcoal)"
    )

    // Curated font colors for ledger items in this category
    val availableFontColors = listOf(
        0L to "Προεπιλογή Συστήματος (Adaptive)",
        0xFF0F172AL to "Μαύρο / Σκούρο Ανθρακί",
        0xFF1E3A8AL to "Βαθύ Μπλε (Navy)",
        0xFF065F46L to "Βαθύ Σμαραγδί (Emerald)",
        0xFF991B1BL to "Βαθύ Κόκκινο (Crimson)",
        0xFF581C87L to "Βαθύ Μωβ (Deep Purple)",
        0xFF9A3412L to "Βαθύ Πορτοκαλί / Κανελί",
        0xFF134E4AL to "Σκούρο Τιρκουάζ (Deep Teal)",
        0xFF831843L to "Βαθύ Ροζ / Μπορντό",
        0xFF334155L to "Σκούρο Σχιστόλιθο (Slate)",
        0xFF047857L to "Πράσινο Δάσους",
        0xFF1D4ED8L to "Ηλεκτρικό Μπλε"
    )
}
