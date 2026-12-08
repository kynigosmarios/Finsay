package com.example.util

import com.example.data.entity.ExpenseCategory
import java.util.Locale
import java.util.UUID

data class PendingBankTransaction(
    val id: String = UUID.randomUUID().toString(),
    val bankName: String,
    val merchantName: String,
    val amount: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val rawText: String = "",
    val householdId: String = "",
    val isIncome: Boolean = false
)

object BankNotificationParser {

    /**
     * Explicit blacklist of non-bank apps (messengers, social media, email, shopping, delivery,
     * browsers, SMS, travel, rideshare) so marketing/promo/chat notifications with currency symbols
     * are NEVER treated as bank alerts.
     */
    private val BLOCKED_EXACT_PACKAGES = setOf(
        "com.viber.voip",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "com.facebook.orca",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.instagram.android",
        "com.snapchat.android",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.twitter.android",
        "com.linkedin.android",
        "com.discord",
        "org.thoughtcrime.securesms",
        "com.skype.raider",
        "com.slack",
        "com.microsoft.teams",
        "com.google.android.gm",
        "com.microsoft.office.outlook",
        "com.yahoo.mobile.client.android.mail",
        "com.samsung.android.email.provider",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",
        "com.einnovation.temu",
        "com.zzkko", // Shein
        "com.alibaba.aliexpresshd",
        "com.amazon.mShop.android.shopping",
        "com.ebay.mobile",
        "gr.skroutz.app",
        "com.efood.android",
        "com.wolt.android",
        "com.glovo",
        "com.booking",
        "com.airbnb.android",
        "com.ubercab",
        "ee.mtakso.client",
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.opera.browser",
        "com.microsoft.emmx",
        "com.brave.browser",
        "com.google.android.youtube",
        "com.spotify.music",
        "com.netflix.mediaclient",
        "com.android.vending"
    )

    private val BLOCKED_PACKAGE_TOKENS = listOf(
        "viber", "whatsapp", "telegram", "messenger", "facebook", "instagram", "tiktok",
        "snapchat", "discord", "twitter", "linkedin", "reddit", "pinterest", "skype", "slack",
        "gmail", "outlook", "email", "mail", "messaging", ".mms", "sms",
        "temu", "shein", "aliexpress", "amazon", "ebay", "skroutz", "efood", "wolt", "glovo",
        "booking", "airbnb", "uber", "bolt", "vinted", "zalando", "lidl",
        "chrome", "firefox", "opera", "browser", "youtube", "netflix", "spotify", "news",
        "weather", "game", "shopping", "delivery", "marketplace", "coupons", "deals"
    )

    /**
     * Global banking & payment wallet apps across Europe, UK, Switzerland, Americas, and APAC.
     * Never includes general chat apps like Viber/WhatsApp/Telegram.
     */
    private val ALLOWED_BANK_PACKAGES = mapOf(
        // Global Wallets & Neobanks
        "com.google.android.apps.walletnfcrel" to "Google Pay",
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.samsung.android.spay" to "Samsung Wallet",
        "com.revolut.revolut" to "Revolut",
        "com.revolut.business" to "Revolut",
        "com.transferwise.android" to "Wise",
        "de.number26.android" to "N26",
        "co.uk.getmondo" to "Monzo",
        "com.starlingbank.android" to "Starling Bank",
        "com.bunq.android" to "bunq",
        "com.imaginecurve.curve.prd" to "Curve",
        "com.paypal.android.p2pmobile" to "PayPal",
        "com.myklarnamobile" to "Klarna",
        "com.moneybookers.skrillpayments" to "Skrill",
        "com.payoneer.android" to "Payoneer",
        "com.monese.monese.live" to "Monese",
        "com.vivid.money" to "Vivid Money",
        "com.trade.republic.app" to "Trade Republic",

        // UK & Ireland
        "com.barclays.android.barclaysmobilebanking" to "Barclays",
        "uk.co.hsbc.hsbcukmobilebanking" to "HSBC",
        "com.grppl.android.shell.CMBlloydsTSB73" to "Lloyds Bank",
        "com.grppl.android.shell.halifax" to "Halifax",
        "com.rbs.mobile.android.natwest" to "NatWest",
        "uk.co.santander.santanderUK" to "Santander",
        "com.aib.mobilebanking" to "AIB",
        "com.bankofireland.mobilebanking" to "Bank of Ireland",

        // USA & Canada
        "com.chase.sig.android" to "Chase",
        "com.infonow.bofa" to "Bank of America",
        "com.wf.wellsfargomobile" to "Wells Fargo",
        "com.citi.citimobile" to "Citi",
        "com.konylabs.capitalone" to "Capital One",
        "com.americanexpress.android.acctsvcs.us" to "American Express",
        "com.venmo" to "Venmo",
        "com.squareup.cash" to "Cash App",
        "com.onedebit.chime" to "Chime",
        "com.usbank.mobilebanking" to "U.S. Bank",
        "com.rbc.mobile.android" to "RBC",
        "com.td" to "TD Bank",
        "com.scotiabank.banking" to "Scotiabank",
        "com.bmo.mobile" to "BMO",

        // Germany, Austria & Switzerland
        "com.ing.diba.mbbr2" to "ING",
        "com.db.pwcc.dbmobile" to "Deutsche Bank",
        "de.commerzbanking.mobil" to "Commerzbank",
        "com.starfinanz.smob.android.sfinanzstatus" to "Sparkasse",
        "com.dkbcodefactory.banking" to "DKB",
        "de.fiducia.smartphone.android.banking.vr" to "VR Banking",
        "de.postbank.finanzassistent" to "Postbank",
        "at.erstebank.george" to "George / Erste",
        "at.raiffeisen.meinelba" to "Raiffeisen",
        "com.ubs.swidK2Y.android" to "UBS",
        "ch.postfinance.android" to "PostFinance",
        "ch.zkb.slv.mobile.client.android" to "ZKB",
        "ch.twint.payment" to "TWINT",
        "ch.raiffeisen.mobilebanking" to "Raiffeisen",
        "ch.neon.android" to "Neon",

        // France & Belgium
        "net.bnpparibas.mescomptes" to "BNP Paribas",
        "mobi.societegenerale.mobile.lappli" to "Société Générale",
        "fr.creditagricole.androidapp" to "Crédit Agricole",
        "com.boursorama.android.clients" to "BoursoBank",
        "com.cm_prod.bad" to "Crédit Mutuel",
        "com.cic_prod.bad" to "CIC",
        "fr.labanquepostale.account" to "La Banque Postale",
        "fr.lcl.android.customerarea" to "LCL",
        "com.lydia" to "Lydia",
        "com.kbc.mobile.android.phone.kbc" to "KBC",
        "be.belfius.directmobile.android" to "Belfius",
        "be.ing.mobile" to "ING Belgium",

        // Spain
        "com.bbva.bbvacontigo" to "BBVA",
        "es.lacaixa.mobile.android.newwapicon" to "CaixaBank",
        "es.bancosantander.apps" to "Santander",
        "net.inverline.bancosabadell.officelocator.android" to "Banco Sabadell",
        "com.bankinter.launcher" to "Bankinter",
        "es.openbank.mobile" to "Openbank",
        "com.imaginbank.app" to "imagin",
        "www.ingdirect.nativeframe" to "ING Spain",

        // Italy
        "com.unicredit.mobile" to "UniCredit",
        "com.intesasanpaolo.mobile" to "Intesa Sanpaolo",
        "posteitaliane.posteapp.apppostepay" to "Postepay",
        "posteitaliane.posteapp.appbpol" to "BancoPosta",
        "com.fineco.it" to "Fineco",
        "it.hype.app" to "HYPE",
        "com.satispay.customer" to "Satispay",
        "it.bnl.apps.banking" to "BNL",
        "it.ingdirect.app" to "ING Italy",

        // Portugal
        "pt.millenniumbcp.app" to "Millennium bcp",
        "pt.cgd.caixadirecta" to "Caixa Geral de Depósitos",
        "pt.novobanco.nbapp" to "Novobanco",
        "pt.activobank.mobile" to "ActivoBank",
        "pt.sibs.android.mbway" to "MB WAY",
        "pt.santander.app" to "Santander PT",
        "pt.bancobpi.bpiapp" to "Banco BPI",

        // Netherlands
        "com.ing.mobile" to "ING",
        "com.abnamro.nl.mobile.payments" to "ABN AMRO",
        "nl.rabomobiel" to "Rabobank",
        "nl.snsbank.mobile" to "SNS Bank",
        "nl.asnbank.mobile" to "ASN Bank",
        "nl.knab.mobile" to "Knab",
        "nl.triodos.mobilebanking" to "Triodos Bank",

        // Poland
        "pl.pkobp.iko" to "PKO Bank Polski",
        "pl.mbank" to "mBank",
        "eu.eleader.mobilebanking.pekao" to "Bank Pekao",
        "pl.ing.mojeing" to "ING Bank Śląski",
        "pl.bzwbk.bzwbk24" to "Santander Bank Polska",
        "wit.android.bcpBankingApp.millenniumPL" to "Bank Millennium",
        "pl.aliorbank.aib" to "Alior Bank",
        "pl.bnpparibas.gomobile" to "BNP Paribas PL",
        "pl.velobank.mobile" to "VeloBank",

        // Romania
        "ro.btrl.mobile" to "Banca Transilvania",
        "ro.btrl.neobt" to "Banca Transilvania",
        "ro.bcr.georgego" to "BCR George",
        "ro.brd.you" to "BRD",
        "com.ing.ro.mobile" to "ING Home'Bank",
        "ro.cecbank.mobile" to "CEC Bank",
        "ro.raiffeisen.smartmobile" to "Raiffeisen Bank",
        "ro.unicredit.mobile" to "UniCredit Bank",
        "ro.saltbank.app" to "Salt Bank",

        // Greece & Cyprus
        "com.EurobankEFG" to "Eurobank",
        "gr.eurobank.mobile.app" to "Eurobank",
        "gr.eurobank.mobile" to "Eurobank",
        "gr.eurobank.cards" to "Eurobank",
        "gr.eurobank.smartwallet" to "Eurobank",
        "com.mobileloft.alpha.droid" to "Alpha Bank",
        "gr.alphabank.mobilebanking" to "Alpha Bank",
        "gr.alpha.bonusextra" to "Alpha Bank",
        "gr.alpha.mobilebanking" to "Alpha Bank",
        "gr.alpha.mobile" to "Alpha Bank",
        "gr.alphabank.wallet" to "Alpha Bank",
        "mbanking.NBG" to "NBG",
        "gr.nbg.mobilebanking" to "NBG",
        "gr.nbg.mobile" to "NBG",
        "gr.nbg.cards" to "NBG",
        "gr.nbg.pay" to "NBG",
        "gr.winbank.mobile" to "Piraeus Bank",
        "gr.winbank.mobile.redesign" to "Piraeus Bank",
        "gr.piraeusbank.winbank" to "Piraeus Bank",
        "gr.piraeusbank.mobile" to "Piraeus Bank",
        "gr.piraeusbank.pay" to "Piraeus Bank",
        "gr.cosmote.payzy" to "Payzy",
        "com.payzy.app" to "Payzy",
        "com.vivawallet.app" to "Viva Wallet",
        "gr.vivawallet.app" to "Viva Wallet",
        "com.vivawallet.merchant" to "Viva Wallet",
        "gr.optimabank.mobile" to "Optima Bank",
        "gr.optimabank.mobilebanking" to "Optima Bank",
        "gr.atticabank.mobile" to "Attica Bank",
        "gr.atticabank.mobilebanking" to "Attica Bank",
        "eu.snappi.app" to "Snappi",
        "gr.snappi.mobile" to "Snappi",
        "cy.com.bankofcyprus.mobile" to "Bank of Cyprus",
        "com.hellenicbank.mobile" to "Hellenic Bank",

        // Nordics
        "com.nordea.mobilebank" to "Nordea",
        "se.swedbank.mobil" to "Swedbank",

        // Brazil & Latin America
        "com.nu.production" to "Nubank",
        "com.itau" to "Itaú",
        "com.bradesco" to "Bradesco",
        "br.com.bb.android" to "Banco do Brasil",
        "br.com.gabba.Caixa" to "Caixa",
        "br.com.intermedium" to "Inter",
        "com.santander.app" to "Santander Brasil",
        "com.mercadopago.wallet" to "Mercado Pago",
        "com.picpay" to "PicPay",
        "com.c6bank.app" to "C6 Bank",
        "com.bancomer.mbanking" to "BBVA México",
        "com.banorte.movil" to "Banorte",
        "com.citibanamex.banamexmobile" to "Citibanamex",
        "ar.com.bancogalicia.mobile" to "Banco Galicia",
        "com.todo1.mobile" to "Bancolombia",

        // APAC & Oceania
        "com.dbs.sg.dbsmbanking" to "DBS",
        "com.commbank.netbank" to "CommBank",
        "com.anz.android.gomoney" to "ANZ",
        "org.westpac.bank" to "Westpac",
        "au.com.nab.mobile" to "NAB",
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.csam.icici.bank.imobile" to "ICICI Bank",
        "com.sbi.lotusintouch" to "SBI"
    )

    // Known popular brands and merchant keywords mapping to their canonical name & category domain
    data class KnownBrand(
        val canonicalName: String,
        val domain: String,
        val aliases: List<String>
    )

    private val KNOWN_BRANDS = listOf(
        // Supermarket / Groceries
        KnownBrand("Lidl", "SUPERMARKET", listOf("lidl", "λιντλ")),
        KnownBrand("Aldi", "SUPERMARKET", listOf("aldi")),
        KnownBrand("Carrefour", "SUPERMARKET", listOf("carrefour")),
        KnownBrand("Mercadona", "SUPERMARKET", listOf("mercadona")),
        KnownBrand("Auchan", "SUPERMARKET", listOf("auchan")),
        KnownBrand("E.Leclerc", "SUPERMARKET", listOf("leclerc", "e.leclerc")),
        KnownBrand("Intermarché", "SUPERMARKET", listOf("intermarche", "intermarché")),
        KnownBrand("Edeka", "SUPERMARKET", listOf("edeka")),
        KnownBrand("REWE", "SUPERMARKET", listOf("rewe")),
        KnownBrand("Kaufland", "SUPERMARKET", listOf("kaufland")),
        KnownBrand("Penny", "SUPERMARKET", listOf("penny market", "penny")),
        KnownBrand("Esselunga", "SUPERMARKET", listOf("esselunga")),
        KnownBrand("Coop", "SUPERMARKET", listOf("coop")),
        KnownBrand("Conad", "SUPERMARKET", listOf("conad")),
        KnownBrand("Continente", "SUPERMARKET", listOf("continente")),
        KnownBrand("Pingo Doce", "SUPERMARKET", listOf("pingo doce")),
        KnownBrand("Albert Heijn", "SUPERMARKET", listOf("albert heijn", "ah to go")),
        KnownBrand("Jumbo", "SUPERMARKET", listOf("jumbo")),
        KnownBrand("Biedronka", "SUPERMARKET", listOf("biedronka")),
        KnownBrand("Żabka", "SUPERMARKET", listOf("zabka", "żabka")),
        KnownBrand("Mega Image", "SUPERMARKET", listOf("mega image")),
        KnownBrand("Profi", "SUPERMARKET", listOf("profi")),
        KnownBrand("Tesco", "SUPERMARKET", listOf("tesco")),
        KnownBrand("Sainsbury's", "SUPERMARKET", listOf("sainsbury")),
        KnownBrand("Walmart", "SUPERMARKET", listOf("walmart")),
        KnownBrand("Costco", "SUPERMARKET", listOf("costco")),
        KnownBrand("OXXO", "SUPERMARKET", listOf("oxxo")),
        KnownBrand("Σκλαβενίτης", "SUPERMARKET", listOf("σκλαβενιτης", "σκλαβενίτης", "sklavenitis")),
        KnownBrand("ΑΒ Βασιλόπουλος", "SUPERMARKET", listOf("βασιλοπουλος", "βασιλόπουλος", "ab vassilopoulos", "ab basilopoulos", "ab market")),
        KnownBrand("Μασούτης", "SUPERMARKET", listOf("μασουτης", "μασούτης", "masoutis")),
        KnownBrand("My Market", "SUPERMARKET", listOf("my market", "mymarket")),
        KnownBrand("Γαλαξίας", "SUPERMARKET", listOf("γαλαξιας", "γαλαξίας", "galaxias")),
        KnownBrand("Market In", "SUPERMARKET", listOf("market in", "marketin")),
        KnownBrand("Κρητικός", "SUPERMARKET", listOf("κρητικος", "κρητικός", "kritikos")),
        KnownBrand("Bazaar", "SUPERMARKET", listOf("bazaar")),

        // Home / Furniture / Electronics
        KnownBrand("IKEA", "HOME", listOf("ikea", "ικεα")),
        KnownBrand("Leroy Merlin", "HOME", listOf("leroy merlin", "leroymerlin", "λεροι μερλιν")),
        KnownBrand("Praktiker", "HOME", listOf("praktiker", "πρακτικερ")),
        KnownBrand("Jysk", "HOME", listOf("jysk", "γιουσκ")),
        KnownBrand("Zara Home", "HOME", listOf("zara home")),
        KnownBrand("MediaMarkt", "HOME", listOf("media markt", "mediamarkt")),
        KnownBrand("Fnac", "HOME", listOf("fnac")),
        KnownBrand("Dedeman", "HOME", listOf("dedeman")),
        KnownBrand("Castorama", "HOME", listOf("castorama")),
        KnownBrand("OBI", "HOME", listOf("obi")),
        KnownBrand("Vicko", "HOME", listOf("vicko", "βικο")),
        KnownBrand("Κωτσόβολος", "HOME", listOf("κωτσοβολος", "κωτσόβολος", "kotsovolos")),
        KnownBrand("Πλαίσιο", "HOME", listOf("πλαισιο", "πλαίσιο", "plaisio")),
        KnownBrand("Public", "HOME", listOf("public", "παμπλικ")),

        // Food / Dining / Delivery
        KnownBrand("Wolt", "FOOD", listOf("wolt", "βολτ")),
        KnownBrand("Glovo", "FOOD", listOf("glovo")),
        KnownBrand("Just Eat", "FOOD", listOf("just eat", "justeat", "lieferando", "thuisbezorgd", "pyszne")),
        KnownBrand("iFood", "FOOD", listOf("ifood")),
        KnownBrand("Rappi", "FOOD", listOf("rappi")),
        KnownBrand("DoorDash", "FOOD", listOf("doordash")),
        KnownBrand("e-food", "FOOD", listOf("e-food", "efood", "ιφουντ")),
        KnownBrand("Box", "FOOD", listOf("box delivery")),
        KnownBrand("Uber Eats", "FOOD", listOf("uber eats", "ubereats")),
        KnownBrand("Deliveroo", "FOOD", listOf("deliveroo")),
        KnownBrand("McDonald's", "FOOD", listOf("mcdonalds", "mcdonald's", "μακντοναλντς")),
        KnownBrand("Burger King", "FOOD", listOf("burger king")),
        KnownBrand("Subway", "FOOD", listOf("subway")),
        KnownBrand("Goody's", "FOOD", listOf("goodys", "goody's", "γκουντις")),
        KnownBrand("Everest", "FOOD", listOf("everest", "εβερεστ")),
        KnownBrand("Γρηγόρης", "FOOD", listOf("γρηγορης", "γρηγόρης", "gregorys")),
        KnownBrand("Pizza Fan", "FOOD", listOf("pizza fan", "pizzafan")),
        KnownBrand("Domino's", "FOOD", listOf("dominos", "domino's")),
        KnownBrand("KFC", "FOOD", listOf("kfc")),

        // Coffee
        KnownBrand("Starbucks", "COFFEE", listOf("starbucks", "σταρμπακς")),
        KnownBrand("Costa Coffee", "COFFEE", listOf("costa coffee")),
        KnownBrand("Pret A Manger", "COFFEE", listOf("pret a manger")),
        KnownBrand("Coffee Island", "COFFEE", listOf("coffee island")),
        KnownBrand("Mikel", "COFFEE", listOf("mikel", "μαικελ")),

        // Fuel & Transport
        KnownBrand("Shell", "FUEL", listOf("shell", "σελ")),
        KnownBrand("BP", "FUEL", listOf("bp")),
        KnownBrand("TotalEnergies", "FUEL", listOf("totalenergies", "total energies")),
        KnownBrand("Repsol", "FUEL", listOf("repsol")),
        KnownBrand("Eni", "FUEL", listOf("eni station", "enilive")),
        KnownBrand("Orlen", "FUEL", listOf("orlen")),
        KnownBrand("OMV", "FUEL", listOf("omv")),
        KnownBrand("Petrom", "FUEL", listOf("petrom")),
        KnownBrand("Rompetrol", "FUEL", listOf("rompetrol")),
        KnownBrand("Galp", "FUEL", listOf("galp")),
        KnownBrand("Petrobras", "FUEL", listOf("petrobras")),
        KnownBrand("EKO", "FUEL", listOf("eko", "εκο")),
        KnownBrand("Avin", "FUEL", listOf("avin", "αβιν")),
        KnownBrand("Revoil", "FUEL", listOf("revoil")),
        KnownBrand("Elin", "FUEL", listOf("elin", "ελιν")),
        KnownBrand("Αττική Οδός", "FUEL", listOf("αττικη οδος", "αττική οδός", "attiki odos")),
        KnownBrand("Uber", "FUEL", listOf("uber")),
        KnownBrand("Bolt", "FUEL", listOf("bolt")),

        // Clothing & Shopping
        KnownBrand("Zara", "CLOTHING", listOf("zara", "ζαρα")),
        KnownBrand("H&M", "CLOTHING", listOf("h&m", "hm", "η&μ")),
        KnownBrand("Pull&Bear", "CLOTHING", listOf("pull&bear", "pull and bear")),
        KnownBrand("Bershka", "CLOTHING", listOf("bershka")),
        KnownBrand("Stradivarius", "CLOTHING", listOf("stradivarius")),
        KnownBrand("Massimo Dutti", "CLOTHING", listOf("massimo dutti")),
        KnownBrand("Primark", "CLOTHING", listOf("primark")),
        KnownBrand("Decathlon", "CLOTHING", listOf("decathlon")),
        KnownBrand("Nike", "CLOTHING", listOf("nike", "ναικι")),
        KnownBrand("Adidas", "CLOTHING", listOf("adidas", "αντιντας")),
        KnownBrand("Intersport", "CLOTHING", listOf("intersport")),
        KnownBrand("Cosmos Sport", "CLOTHING", listOf("cosmos sport", "cosmossport")),
        KnownBrand("Sephora", "CLOTHING", listOf("sephora")),
        KnownBrand("Hondos Center", "CLOTHING", listOf("hondos center", "hondos")),
        KnownBrand("El Corte Inglés", "CLOTHING", listOf("el corte ingles", "el corte inglés")),
        KnownBrand("Amazon", "CLOTHING", listOf("amazon", "amzn")),
        KnownBrand("Allegro", "CLOTHING", listOf("allegro")),
        KnownBrand("eMAG", "CLOTHING", listOf("emag")),
        KnownBrand("Bol.com", "CLOTHING", listOf("bol.com")),
        KnownBrand("Mercado Livre", "CLOTHING", listOf("mercado livre", "mercadolivre", "mercado libre")),

        // Entertainment & Streaming
        KnownBrand("Netflix", "ENTERTAINMENT", listOf("netflix", "νετφλιξ")),
        KnownBrand("Spotify", "ENTERTAINMENT", listOf("spotify")),
        KnownBrand("Disney+", "ENTERTAINMENT", listOf("disney+", "disney plus", "disney")),
        KnownBrand("Steam", "ENTERTAINMENT", listOf("steam")),
        KnownBrand("PlayStation", "ENTERTAINMENT", listOf("playstation", "psn")),

        // Utilities & Subscriptions
        KnownBrand("Cosmote", "BILLS", listOf("cosmote", "κοσμοτε")),
        KnownBrand("Vodafone", "BILLS", listOf("vodafone", "βονταφον")),
        KnownBrand("Orange", "BILLS", listOf("orange")),
        KnownBrand("Telekom", "BILLS", listOf("telekom", "t-mobile")),
        KnownBrand("Movistar", "BILLS", listOf("movistar")),
        KnownBrand("Digi", "BILLS", listOf("digi")),
        KnownBrand("MEO", "BILLS", listOf("meo")),
        KnownBrand("NOS", "BILLS", listOf("nos comunicacoes")),
        KnownBrand("KPN", "BILLS", listOf("kpn")),
        KnownBrand("Nova", "BILLS", listOf("nova", "νοβα")),
        KnownBrand("ΔΕΗ", "BILLS", listOf("δεη", "ppc", "dei")),
        KnownBrand("Protergia", "BILLS", listOf("protergia", "προτεργια")),
        KnownBrand("Elpedison", "BILLS", listOf("elpedison", "ελπεντισον")),
        KnownBrand("Ήρων", "BILLS", listOf("heron", "ηρων", "ήρων")),
        KnownBrand("ΕΥΔΑΠ", "BILLS", listOf("ευδαπ", "eydap")),
        KnownBrand("ΕΥΑΘ", "BILLS", listOf("ευαθ", "eyath")),
        KnownBrand("Apple", "BILLS", listOf("apple.com", "apple", "itunes")),
        KnownBrand("Google", "BILLS", listOf("google play", "google")),

        // Pets
        KnownBrand("Pet City", "PETS", listOf("pet city", "petcity")),
        KnownBrand("Fressnapf", "PETS", listOf("fressnapf", "maxi zoo"))
    )

    private fun isBlockedNonBankPackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        if (pkg.isBlank()) return true
        if (pkg in BLOCKED_EXACT_PACKAGES) return true
        return BLOCKED_PACKAGE_TOKENS.any { token ->
            pkg.contains(".$token") || pkg.startsWith("$token.") || pkg.endsWith(".$token") || pkg.contains(token)
        }
    }

    fun getBankName(packageName: String): String? {
        if (packageName.isBlank()) return null
        if (isBlockedNonBankPackage(packageName)) return null
        ALLOWED_BANK_PACKAGES[packageName]?.let { return it }

        val pkg = packageName.lowercase(Locale.ROOT)
        return when {
            pkg.contains("walletnfcrel") || pkg.contains("paisa.user") -> "Google Pay"
            pkg.contains("samsung.android.spay") -> "Samsung Wallet"
            pkg.contains("revolut") -> "Revolut"
            pkg.contains("transferwise") || pkg.contains(".wise.") -> "Wise"
            pkg.contains("number26") || pkg.contains(".n26.") -> "N26"
            pkg.contains("getmondo") || pkg.contains("monzo") -> "Monzo"
            pkg.contains("starlingbank") -> "Starling Bank"
            pkg.contains("bunq") -> "bunq"
            pkg.contains("imaginecurve") -> "Curve"
            pkg.contains("paypal") -> "PayPal"
            pkg.contains("klarna") -> "Klarna"
            pkg.contains("skrill") -> "Skrill"
            pkg.contains("payoneer") -> "Payoneer"
            pkg.contains("eurobank") -> "Eurobank"
            pkg.contains("winbank") || pkg.contains("piraeus") -> "Piraeus Bank"
            pkg.contains("alphabank") || pkg.startsWith("gr.alpha.") || pkg.contains("mobileloft.alpha") -> "Alpha Bank"
            pkg.contains(".nbg") || pkg.startsWith("mbanking.nbg") || pkg.contains("nbg.") -> "NBG"
            pkg.contains("payzy") -> "Payzy"
            pkg.contains("vivawallet") || pkg.contains("viva.wallet") -> "Viva Wallet"
            pkg.contains("optimabank") -> "Optima Bank"
            pkg.contains("atticabank") -> "Attica Bank"
            pkg.contains("snappi") -> "Snappi"
            pkg.contains("barclays") -> "Barclays"
            pkg.contains("hsbc") -> "HSBC"
            pkg.contains("lloyds") -> "Lloyds Bank"
            pkg.contains("natwest") -> "NatWest"
            pkg.contains("santander") -> "Santander"
            pkg.contains("chase.sig") -> "Chase"
            pkg.contains("wellsfargo") -> "Wells Fargo"
            pkg.contains("citimobile") || pkg.contains("citibanamex") -> "Citi"
            pkg.contains("capitalone") -> "Capital One"
            pkg.contains("americanexpress") -> "American Express"
            pkg.contains("venmo") -> "Venmo"
            pkg.contains("squareup.cash") -> "Cash App"
            pkg.contains("onedebit.chime") -> "Chime"
            pkg.contains("sparkasse") || pkg.contains("sfinanzstatus") -> "Sparkasse"
            pkg.contains("commerzbank") -> "Commerzbank"
            pkg.contains("bnpparibas") -> "BNP Paribas"
            pkg.contains("societegenerale") -> "Société Générale"
            pkg.contains("creditagricole") -> "Crédit Agricole"
            pkg.contains("boursorama") -> "BoursoBank"
            pkg.contains("bbva") || pkg.contains("bancomer") -> "BBVA"
            pkg.contains("lacaixa") || pkg.contains("caixabank") -> "CaixaBank"
            pkg.contains("sabadell") -> "Banco Sabadell"
            pkg.contains("unicredit") -> "UniCredit"
            pkg.contains("intesasanpaolo") -> "Intesa Sanpaolo"
            pkg.contains("postepay") -> "Postepay"
            pkg.contains("satispay") -> "Satispay"
            pkg.contains("abnamro") -> "ABN AMRO"
            pkg.contains("rabomobiel") || pkg.contains("rabobank") -> "Rabobank"
            pkg.contains("millennium") -> "Millennium"
            pkg.contains("caixadirecta") -> "CGD"
            pkg.contains("mbway") -> "MB WAY"
            pkg.contains("pkobp") -> "PKO Bank Polski"
            pkg.contains("pl.mbank") -> "mBank"
            pkg.contains("pekao") -> "Bank Pekao"
            pkg.contains("mojeing") || pkg.contains("com.ing.") || pkg.contains("be.ing.") -> "ING"
            pkg.contains("ro.btrl") -> "Banca Transilvania"
            pkg.contains("ro.bcr") -> "BCR"
            pkg.contains("ro.brd") -> "BRD"
            pkg.contains("cecbank") -> "CEC Bank"
            pkg.contains("raiffeisen") -> "Raiffeisen"
            pkg.contains("erstebank") -> "Erste Bank"
            pkg.contains("postfinance") -> "PostFinance"
            pkg.contains("twint") -> "TWINT"
            pkg.contains("belfius") -> "Belfius"
            pkg.contains("kbc.mobile") -> "KBC"
            pkg.contains("nordea") -> "Nordea"
            pkg.contains("swedbank") -> "Swedbank"
            pkg.contains("bankofcyprus") -> "Bank of Cyprus"
            pkg.contains("hellenicbank") -> "Hellenic Bank"
            pkg.contains("com.nu.production") || pkg.contains("nubank") -> "Nubank"
            pkg.contains("com.itau") -> "Itaú"
            pkg.contains("bradesco") -> "Bradesco"
            pkg.contains("mercadopago") -> "Mercado Pago"
            pkg.contains("picpay") -> "PicPay"
            // Worldwide banking app heuristic (non-blacklisted packages with explicit localized banking tokens)
            Regex("(?:^|\\.)(?:[a-z0-9_-]*(?:bank|banca|banco|banque|kasse)[a-z0-9_-]*|ebanking|mbanking|mobilebanking|mobilebank|netbank|neobank|creditunion)(?:$|\\.)").containsMatchIn(pkg) -> {
                deriveFriendlyBankNameFromPackage(pkg)
            }
            else -> null
        }
    }

    private fun deriveFriendlyBankNameFromPackage(pkg: String): String {
        val ignoredSegments = setOf(
            "com", "gr", "eu", "uk", "co", "de", "fr", "es", "it", "pt", "nl", "pl", "ro", "be",
            "at", "ch", "us", "au", "ca", "br", "mx", "ar", "cy", "org", "net", "io",
            "android", "mobile", "app", "apps", "mbanking", "ebanking", "mobilebanking", "banking", "client", "prod", "prd", "live", "digital"
        )
        val segment = pkg.split(".")
            .firstOrNull { it.length >= 3 && it !in ignoredSegments }
            ?: "Bank"
        return segment.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }

    fun isBankPackage(packageName: String): Boolean {
        if (isBlockedNonBankPackage(packageName)) return false
        return getBankName(packageName) != null || packageName == "com.google.android.gms"
    }

    fun parse(
        packageName: String,
        title: String,
        text: String,
        timestamp: Long = System.currentTimeMillis()
    ): PendingBankTransaction? {
        if (isBlockedNonBankPackage(packageName)) return null
        val combined = "$title $text".trim()
        if (combined.isBlank()) return null

        val lower = combined.lowercase(Locale.ROOT)

        // 1. Strict source verification: Google Play Services ("com.google.android.gms") only for Wallet tap-to-pay receipts
        val bankName = if (packageName == "com.google.android.gms") {
            val isWalletTx = (
                lower.contains("with card") || lower.contains("with your") ||
                lower.contains("google pay") || lower.contains("google wallet") ||
                lower.contains("με την κάρτα") || lower.contains("με την καρτα") || lower.contains("πορτοφόλι google") ||
                lower.contains("con tarjeta") || lower.contains("avec la carte") || lower.contains("mit karte") ||
                lower.contains("con carta") || lower.contains("com cartão") || lower.contains("com cartao") ||
                lower.contains("met kaart") || lower.contains("kartą") || lower.contains("cu cardul") ||
                lower.contains("mastercard") || lower.contains("visa") ||
                lower.contains("amex") || lower.contains("maestro")
            ) && hasCurrencyIndicator(combined)
            if (!isWalletTx) return null
            "Google Pay"
        } else {
            getBankName(packageName) ?: return null
        }

        // 2. Hard rejection of URLs / promo links / marketing / spam / ads
        if (containsPromoOrSpamSignals(lower)) return null

        // 3. Hard rejection of OTP / 2FA / login / authorization approval requests (not completed transactions)
        if (containsOtpOrAuthRequestSignals(lower)) return null

        // 4. Hard rejection of declined / failed / cancelled / insufficient funds alerts
        if (containsDeclinedOrFailedSignals(lower)) return null

        // 5. Hard rejection of statement-ready / promotional balance alerts
        if (containsStatementOrInfoOnlySignals(lower)) return null

        // 6. Classify transaction direction (Income vs Expense) & require positive transaction evidence
        val isIncome = isIncomingCreditNotification(combined, lower)
        val isExpense = isOutgoingExpenseNotification(lower, bankName)
        if (!isIncome && !isExpense) return null

        // 7. Extract transaction amount (strictly ignoring any number after balance/saldo/solde/υπόλοιπο)
        val amount = extractAmount(combined) ?: return null
        if (amount <= 0.05) return null

        // 8. Extract merchant / sender / description
        val merchant = extractMerchant(
            body = text,
            title = title,
            combined = combined,
            bankName = bankName,
            isIncome = isIncome
        )

        val fallbackLabel = if (isIncome) "Credit · $bankName" else "Transaction · $bankName"

        return PendingBankTransaction(
            bankName = bankName,
            merchantName = merchant.ifBlank { fallbackLabel },
            amount = amount,
            timestamp = timestamp,
            rawText = combined,
            isIncome = isIncome
        )
    }

    private fun hasCurrencyIndicator(text: String): Boolean {
        return Regex(
            "(?:€|R\\$|\\$|£|¥|₺|₹|\\b(?:EUR|USD|GBP|CHF|PLN|SEK|NOK|DKK|CAD|AUD|NZD|RON|BGN|TRY|BRL|MXN|ARS|COP|CLP|INR|zł|zl|lei|ron|euro|euros|reais|ευρώ|ευρω)\\b)",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(text)
    }

    private fun containsPromoOrSpamSignals(lower: String): Boolean {
        // Any URL or web link inside a notification is virtually always a promo, ad, newsletter, or marketing push
        if (lower.contains("http://") || lower.contains("https://") || lower.contains("www.") ||
            lower.contains("bit.ly/") || lower.contains("tinyurl") ||
            Regex("\\b[a-z0-9-]+\\.(?:com|gr|eu|net|org|co\\.uk|es|fr|de|it|pt|nl|pl|ro|br|io|app)/").containsMatchIn(lower)
        ) {
            return true
        }
        val promoPhrases = listOf(
            // English
            "unsubscribe", "special offer", "limited offer", "limited time", "promo code",
            "discount", "% off", "coupon", "voucher", "free shipping", "flash sale",
            "buy now", "shop now", "order now", "win up to", "earn up to", "get up to",
            "invite a friend", "refer a friend", "ready for effortless", "apply now",
            "pre-approved", "loan offer", "credit limit", "upgrade your plan", "try pro",
            "discover our", "new feature", "black friday", "cyber monday",
            // Greek
            "απίστευτο", "απιστευτο", "αγοράστε", "αγοραστε", "μόνο με", "μονο με",
            "προσφορά", "προσφορα", "προσφορές", "προσφορες", "έκπτωση", "εκπτωση",
            "κατάργηση εγγραφής", "καταργηση εγγραφης", "κερδίστε", "κερδιστε",
            "διαγωνισμός", "διαγωνισμος", "κουπόνι", "κουπονι", "πρόσθετες χρεώσεις",
            "ολοκλήρωση της αγοράς", "ανακαλύψτε", "ανακαλυψτε", "προεγκρίθηκε", "προεγκριθηκε",
            "δάνειο", "δανειο", "αίτηση τώρα", "αιτηση τωρα", "προσκάλεσε", "προσκαλεσε",
            // Spanish & Portuguese
            "oferta especial", "descuento", "desconto", "cupón", "cupom", "promoción", "promoção",
            "invita a un amigo", "convide um amigo", "préstamo", "empréstimo", "pré-aprovado", "preaprobado",
            "descubre", "descubra", "aprovecha", "aproveite", "sin comisiones",
            // French
            "offre spéciale", "réduction", "code promo", "parrainage", "parrainez", "découvrez",
            "crédit pré-approuvé", "profitez de", "gagnez jusqu",
            // German
            "sonderangebot", "rabatt", "gutschein", "freunde werben", "jetzt entdecken", "kreditangebot",
            "jetzt beantragen", "sichere dir",
            // Italian
            "offerta speciale", "sconto", "codice promo", "invita un amico", "scopri", "prestito",
            // Dutch
            "speciale aanbieding", "korting", "kortingscode", "nodig een vriend", "ontdek nu",
            // Polish
            "oferta specjalna", "rabat", "zniżka", "poleć znajomemu", "kredyt", "pożyczka", "sprawdź ofertę",
            // Romanian
            "ofertă specială", "oferta speciala", "reducere", "invită un prieten", "descoperă", "credit preaprobat"
        )
        return promoPhrases.any { lower.contains(it) }
    }

    private fun containsOtpOrAuthRequestSignals(lower: String): Boolean {
        val otpPhrases = listOf(
            // English
            "otp", "one-time", "one time password", "verification code", "security code",
            "confirm your", "approve this", "approve payment", "authorize", "authorise",
            "3d secure", "3ds", "tap to approve", "confirm transaction", "login attempt",
            "sign-in", "sign in attempt", "passcode", "pin code", "do not share",
            // Greek
            "κωδικός επιβεβαίωσης", "κωδικος επιβεβαιωσης", "κωδικός ασφαλείας", "κωδικος ασφαλειας",
            "κωδικός μίας χρήσης", "κωδικος μιας χρησης", "μίας χρήσης", "μιας χρησης",
            "εγκρίνετε τη συναλλαγή", "εγκρινετε τη συναλλαγη", "επιβεβαιώστε τη συναλλαγή",
            "επιβεβαιωστε τη συναλλαγη", "εξουσιοδότηση", "εξουσιοδοτηση", "έγκριση συναλλαγής",
            "εγκριση συναλλαγης", "μην κοινοποιείτε", "μην μοιράζεστε",
            // Spanish & Portuguese
            "código de verificación", "codigo de verificacion", "código de seguridad", "código de segurança",
            "código de verificação", "autoriza la operación", "autorizar pagamento", "confirme a transação",
            "confirma la compra", "no compartas", "não compartilhe",
            // French
            "code de vérification", "code de sécurité", "valider le paiement", "confirmer le paiement",
            "authentification", "ne partagez pas",
            // German
            "bestätigungscode", "sicherheitscode", "zahlung freigeben", "auftrag freigeben",
            "tan ", "pushtan", "nicht weitergeben",
            // Italian
            "codice di verifica", "codice di sicurezza", "autorizza il pagamento", "conferma l'operazione",
            "non condividere",
            // Dutch
            "verificatiecode", "beveiligingscode", "betaling goedkeuren", "bevestig betaling", "deel deze code niet",
            // Polish
            "kod weryfikacyjny", "kod autoryzacyjny", "potwierdź transakcję", "zatwierdź płatność",
            "kod blik", "nie udostępniaj",
            // Romanian
            "cod de verificare", "cod de securitate", "autorizează plata", "confirmă tranzacția", "nu distribui"
        )
        return otpPhrases.any { lower.contains(it) }
    }

    private fun containsDeclinedOrFailedSignals(lower: String): Boolean {
        val declinedPhrases = listOf(
            // English
            "declined", "failed", "rejected", "insufficient funds", "insufficient balance",
            "cancelled", "canceled", "unsuccessful", "could not be completed", "not enough",
            // Greek
            "απορρίφθηκε", "απορριφθηκε", "ανεπαρκές", "ανεπαρκες", "απέτυχε", "απετυχε",
            "ακυρώθηκε", "ακυρωθηκε", "δεν ολοκληρώθηκε", "δεν ολοκληρωθηκε", "αδυναμία χρέωσης",
            // Spanish & Portuguese
            "rechazado", "rechazada", "denegado", "denegada", "fondos insuficientes", "saldo insuficiente",
            "cancelado", "cancelada", "recusado", "recusada", "falhou", "não autorizada",
            // French
            "refusé", "refusée", "échoué", "solde insuffisant", "annulé", "annulée",
            // German
            "abgelehnt", "fehlgeschlagen", "nicht gedeckt", "storniert", "ungenügend",
            // Italian
            "rifiutato", "rifiutata", "negato", "saldo insufficiente", "annullato", "non riuscita",
            // Dutch
            "geweigerd", "mislukt", "onvoldoende saldo", "geannuleerd",
            // Polish
            "odrzucona", "odrzucono", "nieudana", "brak środków", "niewystarczające środki", "anulowana",
            // Romanian
            "respinsă", "respinsa", "eșuată", "esuata", "fonduri insuficiente", "anulată", "anulata"
        )
        return declinedPhrases.any { lower.contains(it) }
    }

    private fun containsStatementOrInfoOnlySignals(lower: String): Boolean {
        val infoPhrases = listOf(
            // English
            "monthly statement", "statement is ready", "your statement", "account statement",
            "payment due", "due on", "minimum payment",
            // Greek
            "εκδόθηκε ο λογαριασμός", "εκδοθηκε ο λογαριασμος", "νέο αντίγραφο", "νεο αντιγραφο",
            "υπενθύμιση πληρωμής", "υπενθυμιση πληρωμης", "ελάχιστη καταβολή", "ελαχιστη καταβολη",
            // Spanish & Portuguese
            "extracto mensual", "estado de cuenta", "extrato disponível", "fatura fechada",
            "fatura disponível", "pago mínimo", "vencimiento", "vencimento",
            // French
            "relevé de compte", "relevé mensuel", "échéance de paiement",
            // German
            "kontoauszug", "monatsabrechnung", "fällig am",
            // Italian
            "estratto conto", "scadenza pagamento",
            // Dutch
            "rekeningafschrift", "maandoverzicht", "vervaldatum",
            // Polish
            "wyciąg z konta", "wyciąg miesięczny", "termin płatności", "minimalna spłata",
            // Romanian
            "extras de cont", "scadență", "plata minimă"
        )
        return infoPhrases.any { lower.contains(it) }
    }

    private fun isIncomingCreditNotification(combined: String, lower: String): Boolean {
        // Explicit outgoing-only markers override ambiguous matches (e.g. "You sent to...")
        val strictOutgoingPhrases = listOf(
            // English
            "you paid", "you spent", "you sent", "card charged", "debited", "purchase", "bought",
            "withdrew", "withdrawal", "with card",
            // Greek
            "αγορά", "αγορα", "χρέωση", "χρεωση", "χρεώθηκε", "χρεωθηκε",
            "πληρώσατε", "πληρωσατε", "ξοδέψατε", "ξοδεψατε", "στείλατε", "στειλατε", "ανάληψη", "αναληψη",
            "με την κάρτα", "με την καρτα",
            // Spanish & Portuguese
            "compra", "pagaste", "has pagado", "enviaste", "você pagou", "você enviou",
            "pix enviado", "débito", "cargo en tarjeta", "saque", "retirada",
            // French
            "achat", "vous avez payé", "vous avez envoyé", "débit", "retrait", "prélèvement",
            // German
            "bezahlt", "abbuchung", "kartenzahlung", "lastschrift", "abhebung", "ausgabe",
            // Italian
            "acquisto", "hai pagato", "hai inviato", "addebito", "prelievo",
            // Dutch
            "betaald", "afschrijving", "pinbetaling", "opname", "overgemaakt naar",
            // Polish
            "zakup", "zapłacono", "płatność kartą", "obciążenie", "wypłata", "przelew wychodzący",
            // Romanian
            "plată", "plata", "cumpărare", "cumparare", "retragere", "debitare", "ai trimis"
        )
        val hasStrictOutgoing = strictOutgoingPhrases.any { lower.contains(it) }

        val incomingKeywords = listOf(
            // English
            "you received", "received ", "credited", "credit of", "direct deposit",
            "deposit of", "deposited", "incoming payment", "incoming transfer",
            "salary", "payroll", "sent you", "paid you", "refund", "refunded",
            "money received", "added to your", "top-up", "topped up", "cashback credited",
            // Greek
            "λάβατε", "λαβατε", "κατατέθηκαν", "κατατεθηκαν", "κατάθεση", "καταθεση",
            "πίστωση", "πιστωση", "πιστώθηκε", "πιστωθηκε", "πληρωθήκατε", "πληρωθηκατε",
            "εισερχόμενη", "εισερχομενη", "εισερχόμενο", "εισερχομενο",
            "έμβασμα από", "εμβασμα απο", "μεταφορά από", "μεταφορα απο",
            "σας έστειλε", "σας εστειλε", "επιστροφή χρημάτων", "επιστροφη χρηματων",
            "επιστροφή ποσού", "επιστροφη ποσου", "μισθοδοσία", "μισθοδοσια",
            "μισθός", "μισθος", "επίδομα", "επιδομα", "μέρισμα", "μερισμα",
            // Spanish
            "has recibido", "recibiste", "ingreso", "abono", "transferencia recibida",
            "nómina", "nomina", "devolución", "reembolso", "te ha enviado",
            // Portuguese
            "você recebeu", "recebeu", "pix recebido", "transferência recebida", "depósito recebido",
            "salário", "salario", "estorno", "reembolso", "crédito em conta",
            // French
            "vous avez reçu", "virement reçu", "crédité", "remboursement", "salaire", "dépôt", "versement reçu",
            // German
            "gutschrift", "geldeingang", "überweisung erhalten", "eingegangen", "erstattung",
            "rückerstattung", "gehalt", "lohn",
            // Italian
            "accredito", "bonifico ricevuto", "hai ricevuto", "rimborso", "stipendio", "versamento",
            // Dutch
            "ontvangen", "bijschrijving", "bijgeschreven", "terugbetaling", "salaris", "storting",
            // Polish
            "wpływ", "otrzymano", "przelew przychodzący", "uznanie", "zwrot środków", "zwrot pieniędzy",
            "wynagrodzenie", "pensja", "wpłata",
            // Romanian
            "ai primit", "încasare", "incasare", "creditare", "transfer primit", "rambursare", "salariu", "depunere"
        )
        val hasIncomingKeyword = incomingKeywords.any { lower.contains(it) }
        val hasExplicitPlusAmount = Regex("(?<!\\d)\\+\\s*(?:€|R\\$|\\$|£|zł)?\\s*\\d").containsMatchIn(combined)

        if (hasIncomingKeyword && !hasStrictOutgoing) return true
        // Refunds sometimes mention "purchase" or "card" alongside "refund", so count explicit refunds as income
        val isExplicitRefund = listOf(
            "refund", "επιστροφή χρημάτων", "επιστροφη χρηματων", "επιστροφή ποσού", "επιστροφη ποσου",
            "πιστώθηκε", "πιστωθηκε", "reembolso", "devolución", "estorno", "remboursement",
            "erstattung", "rückerstattung", "rimborso", "terugbetaling", "zwrot środków", "zwrot pieniędzy",
            "rambursare"
        ).any { lower.contains(it) }
        if (isExplicitRefund) return true

        return hasExplicitPlusAmount && !hasStrictOutgoing && hasCurrencyIndicator(combined)
    }

    private fun isOutgoingExpenseNotification(lower: String, bankName: String): Boolean {
        // Google Pay / Samsung Wallet card tap receipts
        if (bankName == "Google Pay" || bankName == "Samsung Wallet") {
            val walletCardHint = listOf(
                "with card", "with your", "mastercard", "visa", "amex", "maestro", "paid", "spent",
                "με την κάρτα", "με την καρτα", "πληρωμή", "πληρωμη", "αγορά", "αγορα",
                "con tarjeta", "avec la carte", "mit karte", "con carta", "com cartão", "com cartao",
                "met kaart", "kartą", "cu cardul", "bezahlt", "paiement", "pagamento", "pago", "plată", "płatność"
            ).any { lower.contains(it) }
            if (walletCardHint && hasCurrencyIndicator(lower)) return true
        }

        // Require an actual completed transaction/payment/debit keyword across all supported languages
        val expenseKeywords = listOf(
            // English
            "purchase", "spent", "you spent", "you paid", "paid ", "payment of", "payment to",
            "transaction", "card charged", "charged", "debited", "debit of", "you sent",
            "sent to", "transfer to", "withdrew", "withdrawal", "pos ", "at pos", "approved",
            // Greek
            "αγορά", "αγορα", "συναλλαγή", "συναλλαγη", "χρέωση", "χρεωση", "χρεώθηκε", "χρεωθηκε",
            "πληρωμή", "πληρωμη", "πληρώσατε", "πληρωσατε", "ξοδέψατε", "ξοδεψατε", "εγκρίθηκε", "εγκριθηκε",
            "με την κάρτα", "με την καρτα", "κάρτα σας", "καρτα σας",
            "έξοδο", "εξοδο", "μεταφορά προς", "μεταφορα προς", "στείλατε", "στειλατε",
            "ανάληψη", "αναληψη", "σε pos", "e-commerce", "ecommerce", "επιχείρηση", "επιχειρηση",
            // Spanish
            "pago", "compra", "cargo", "pagaste", "has pagado", "gastaste", "enviaste",
            "transferencia a", "retirada", "tarjeta",
            // Portuguese
            "pagamento", "compra", "débito", "você pagou", "você enviou", "pix enviado",
            "transferência para", "saque", "cartão", "cartao", "gasto",
            // French
            "paiement", "achat", "débit", "prélèvement", "vous avez payé", "virement vers", "retrait", "carte",
            // German
            "bezahlt", "zahlung", "abbuchung", "kartenzahlung", "lastschrift", "einkauf", "überweisung an", "abhebung",
            // Italian
            "pagamento", "acquisto", "addebito", "spesa", "hai pagato", "bonifico a", "prelievo",
            // Dutch
            "betaling", "betaald", "afschrijving", "pinbetaling", "aankoop", "overboeking naar", "opname",
            // Polish
            "płatność", "platnosc", "zakup", "transakcja", "zapłacono", "obciążenie", "przelew do", "wypłata", "kartą",
            // Romanian
            "plată", "plata", "tranzacție", "tranzactie", "cumpărare", "cumparare", "debitare", "retragere", "cu cardul", "transfer către"
        )
        return expenseKeywords.any { lower.contains(it) }
    }

    /**
     * Eliminate any numbers after balance keywords across all supported languages so available balance
     * is never mistaken for the transaction amount.
     */
    private fun removeBalanceClauses(text: String): String {
        val currencyOpt = "(?:[€$£¥₺₹]|R\\$|EUR|USD|GBP|CHF|PLN|RON|BRL|MXN|CAD|AUD|zł|lei|ευρώ|ευρω)?"
        val balanceWords = "(?:υπόλοιπο|υπολοιπο|υπολοίπου|υπολοιπου|balance|bal\\.|saldo|solde|kontostand|guthaben|sold\\b|salda|disponible|disponível)"
        val balancePrefixes = "(?:νέο\\s+|διαθέσιμο\\s+|λογιστικό\\s+|new\\s+|available\\s+|remaining\\s+|current\\s+|nuevo\\s+|novo\\s+|nouveau\\s+|neuer\\s+|nuovo\\s+|nieuw\\s+|nowe\\s+|nou\\s+)?"
        var clean = text.replace(
            Regex("(?i)$balancePrefixes$balanceWords[^.,;!\\n]*?$currencyOpt\\s*(?:[0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]+)(?:[.,][0-9]{1,2})?\\s*$currencyOpt"),
            " "
        )
        clean = clean.replace(
            Regex("(?i)$balanceWords[^0-9]*(?:[0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]+)(?:[.,][0-9]{1,2})?\\s*$currencyOpt"),
            " "
        )
        return clean
    }

    private fun parseAmountNumber(raw: String): Double? {
        val s = raw.trim()
        val normalized = when {
            s.matches(Regex("\\d{1,3}(\\.\\d{3})+,\\d{1,2}")) -> s.replace(".", "").replace(",", ".")
            s.matches(Regex("\\d{1,3}(,\\d{3})+\\.\\d{1,2}")) -> s.replace(",", "")
            else -> s.replace(',', '.')
        }
        return normalized.toDoubleOrNull()
    }

    private fun extractAmount(text: String): Double? {
        val cleaned = removeBalanceClauses(text)
        val numGroup = "((?:[0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]+)(?:[.,][0-9]{1,2})?)"
        val currencySymbolOrCode = "(?:R\\$|€|\\$|£|¥|₺|₹|EUR|USD|GBP|CHF|PLN|SEK|NOK|DKK|CAD|AUD|NZD|RON|BGN|TRY|BRL|MXN|ARS|COP|CLP|INR|zł|zl|lei|ευρώ|ευρω)"

        val amountPatterns = listOf(
            Regex("(?i)[+-]?\\s*$currencySymbolOrCode\\s*$numGroup"),
            Regex("(?i)[+-]?\\s*$numGroup\\s*$currencySymbolOrCode"),
            Regex("(?i)(?:ποσό|ποσο|amount|sum|total|importe|valor|montant|betrag|importo|bedrag|kwota|sumă|suma)[:\\s]+[+-]?\\s*$numGroup"),
            Regex("((?:[0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]+)[.,][0-9]{2})")
        )

        for (pattern in amountPatterns) {
            val match = pattern.find(cleaned)
            if (match != null) {
                val parsed = parseAmountNumber(match.groupValues[1])
                if (parsed != null && parsed > 0.05 && parsed < 500000.0) {
                    return parsed
                }
            }
        }
        return null
    }

    private fun extractMerchant(
        body: String,
        title: String = "",
        combined: String = "$title $body".trim(),
        bankName: String = "",
        isIncome: Boolean = false
    ): String {
        // 0. Google Pay / Samsung Wallet notifications put the merchant directly in the notification title
        if (bankName == "Google Pay" || bankName == "Samsung Wallet") {
            val cleanTitle = title.trim()
                .replace(Regex("^(?:PAYPAL\\s*\\*|PP\\*|GOOGLE\\s*\\*|AMZN\\s*\\*|AMAZON\\s*\\*)\\s*", RegexOption.IGNORE_CASE), "")
                .trim()
            val titleLower = cleanTitle.lowercase(Locale.ROOT)
            val isGenericWalletTitle = titleLower in setOf(
                "google pay", "google wallet", "samsung wallet", "samsung pay",
                "πορτοφόλι google", "πορτοφολι google",
                "πληρωμή", "πληρωμη", "συναλλαγή", "συναλλαγη", "αγορά", "αγορα",
                "payment", "purchase", "notification", "pago", "compra", "pagamento",
                "paiement", "achat", "zahlung", "betaling", "płatność", "plată", "plata"
            )
            val looksLikeAmount = Regex("^[+-]?\\s*(?:R\\$|[€$£¥₺₹])?\\s*[0-9.,]+\\s*(?:€|\\$|£|zł|lei|eur|usd|gbp|pln|ron|brl|ευρώ)?$", RegexOption.IGNORE_CASE).matches(cleanTitle)
            if (cleanTitle.length in 2..60 && !isGenericWalletTitle && !looksLikeAmount) {
                return cleanTitle
            }
        }

        // 1. Incoming credit / sender extraction patterns (Unicode-aware across all 10 languages)
        val merchantChars = "[\\p{L}\\p{Nd}\\s&.*#_/-]"
        val terminator = "(?=\\s+(?:με|την|στις|on|with|el|con|le|avec|am|mit|il|em|com|op|met|w\\s+dniu|la|cu|\\d{1,2}/\\d{1,2}|\\d{1,2}:\\d{2})|[,;!\\n]|(?<!\\b\\p{Lu})\\.(?!\\s*\\p{Lu}\\.)|\\z)"
        if (isIncome) {
            val incomePatterns = listOf(
                Regex("(?:από|απο|from|by|de|von|da|van|od|de la)\\s+(?:την\\s+|τον\\s+|το\\s+)?(?:εταιρεία|εταιρία|επιχείρηση|επιχειρηση)?\\s*[:\\s]*($merchantChars+?)$terminator", RegexOption.IGNORE_CASE),
                Regex("^([\\p{L}\\p{Nd}\\s&.-]{2,40})\\s+(?:sent you|paid you|σας έστειλε|σας εστειλε|te ha enviado|te enviou|vous a envoyé|hat dir gesendet|ti ha inviato|heeft je gestuurd|wysłał Ci|ți-a trimis)", RegexOption.IGNORE_CASE)
            )
            val textsToSearch = listOf(body, combined).filter { it.isNotBlank() }.distinct()
            for (sourceText in textsToSearch) {
                for (pattern in incomePatterns) {
                    val match = pattern.find(sourceText)
                    if (match != null) {
                        val candidate = match.groupValues[1].trim()
                        if (candidate.length in 2..45 &&
                            !candidate.contains("υπόλοιπο", ignoreCase = true) &&
                            !candidate.contains("balance", ignoreCase = true) &&
                            !candidate.contains("saldo", ignoreCase = true) &&
                            !candidate.contains("solde", ignoreCase = true) &&
                            !candidate.contains("λογαριασμ", ignoreCase = true) &&
                            !candidate.contains("account", ignoreCase = true)
                        ) {
                            return candidate
                        }
                    }
                }
            }
            if (listOf("μισθ", "salary", "payroll", "nómina", "nomina", "salário", "salario", "salaire", "gehalt", "stipendio", "salaris", "wynagrodzenie", "pensja", "salariu").any { combined.contains(it, ignoreCase = true) }) {
                return "Salary"
            }
            if (listOf("επιστροφ", "refund", "reembolso", "devolución", "estorno", "remboursement", "erstattung", "rimborso", "terugbetaling", "zwrot", "rambursare").any { combined.contains(it, ignoreCase = true) }) {
                return "Refund ($bankName)"
            }
            return ""
        }

        // 2. Expense merchant pattern extraction across all 10 languages
        val merchantPatterns = listOf(
            Regex("(?:στο κατάστημα|στο|στην|στη|σε(?!\\s+POS\\b)|προς|at|in|to|en|em|chez|bei|presso|bij|w|la)\\s+(?:την\\s+|τον\\s+|το\\s+)?(?:εταιρεία|εταιρία|επιχείρηση|επιχειρηση|επιχ/ση|έμπορο|εμπορο|κατάστημα|καταστημα|merchant|comercio|comerciante|commerçant|händler|esercente)?\\s*[:\\s]*($merchantChars+?)$terminator", RegexOption.IGNORE_CASE),
            Regex("(?:επιχείρηση|επιχειρηση|έμπορος|εμπορος|merchant|comercio|comerciante|commerçant|händler|esercente|winkel|sklep|comerciant|προς)[:\\s]+($merchantChars+?)$terminator", RegexOption.IGNORE_CASE),
            Regex("(?:αγορά|αγορα|πληρωμή|πληρωμη|purchase|spent|payment|compra|pago|pagamento|achat|paiement|zahlung|acquisto|betaling|płatność|plată)\\s+(?:ποσού|ποσου|of|de|di|van|în valoare de)?\\s*[0-9.,€$£¥₺₹a-zA-Z\\s]+\\s*(?:σε|στο|στην|στη|at|to|en|em|chez|bei|presso|bij|w|la)?\\s*(?:εταιρεία|εταιρία|επιχείρηση|επιχειρηση)?\\s*($merchantChars+?)$terminator", RegexOption.IGNORE_CASE)
        )

        val textsToSearch = listOf(body, combined).filter { it.isNotBlank() }.distinct()
        for (sourceText in textsToSearch) {
            for (pattern in merchantPatterns) {
                val match = pattern.find(sourceText)
                if (match != null) {
                    var candidate = match.groupValues[1].trim()
                    candidate = candidate.replace(Regex("^(?:εταιρεία|εταιρία|επιχείρηση|επιχειρηση|έμπορο|εμπορο|κατάστημα|καταστημα|merchant|comercio|comerciante|store|shop)\\s+", RegexOption.IGNORE_CASE), "").trim()
                    candidate = candidate.replace(Regex("^(?:PAYPAL\\s*\\*|PP\\*|GOOGLE\\s*\\*|AMZN\\s*\\*|AMAZON\\s*\\*)\\s*", RegexOption.IGNORE_CASE), "").trim()
                    candidate = candidate.replace(Regex("\\s+(?:COM\\s+[A-Z]{2}|COM|GR|LTD|SA|LLC|INC|GMBH|SRL|BV|SP\\.?\\s*Z\\s*O\\.?O\\.?|IKE|ΕΠΕ|ΑΕ)$", RegexOption.IGNORE_CASE), "").trim()

                    if (candidate.length in 2..45 &&
                        !candidate.contains("κάρτα", ignoreCase = true) &&
                        !candidate.contains("καρτα", ignoreCase = true) &&
                        !candidate.contains("card", ignoreCase = true) &&
                        !candidate.contains("tarjeta", ignoreCase = true) &&
                        !candidate.contains("carte", ignoreCase = true) &&
                        !candidate.contains("karte", ignoreCase = true) &&
                        !candidate.contains("cartão", ignoreCase = true) &&
                        !candidate.contains("kartą", ignoreCase = true) &&
                        !candidate.contains("υπόλοιπο", ignoreCase = true) &&
                        !candidate.contains("balance", ignoreCase = true) &&
                        !candidate.contains("saldo", ignoreCase = true) &&
                        !candidate.contains("solde", ignoreCase = true) &&
                        !candidate.contains("κάνατε", ignoreCase = true) &&
                        !candidate.equals("POS", ignoreCase = true) &&
                        !candidate.equals("ετ", ignoreCase = true) &&
                        !candidate.equals("ετ.", ignoreCase = true)
                    ) {
                        return candidate
                    }
                }
            }
        }

        // 3. Fallback: Check known popular brands directly across full notification text
        val lower = combined.lowercase(Locale.ROOT)
        for (brand in KNOWN_BRANDS) {
            for (alias in brand.aliases) {
                val pattern = "(?:^|[^\\p{L}\\p{Nd}])" + Regex.escape(alias) + "(?:$|[^\\p{L}\\p{Nd}])"
                if (Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(lower)) {
                    return brand.canonicalName
                }
            }
        }

        return ""
    }

    /**
     * Categorize recognized expense merchant / brand into matching ExpenseCategory across all 10 languages.
     */
    fun categorizeMerchant(
        merchant: String,
        rawText: String,
        categories: List<ExpenseCategory>
    ): ExpenseCategory? {
        val search = "$merchant $rawText".lowercase(Locale.ROOT)

        val matchedBrand = KNOWN_BRANDS.firstOrNull { brand ->
            search.contains(brand.canonicalName.lowercase(Locale.ROOT)) ||
            brand.aliases.any { alias ->
                val p = "(?:^|[^\\p{L}\\p{Nd}])" + Regex.escape(alias) + "(?:$|[^\\p{L}\\p{Nd}])"
                Regex(p, RegexOption.IGNORE_CASE).containsMatchIn(search)
            }
        }

        fun findByTokens(tokens: List<String>): ExpenseCategory? {
            return categories.find { cat ->
                tokens.any { token -> cat.name.contains(token, ignoreCase = true) }
            }
        }

        if (matchedBrand != null) {
            val found = when (matchedBrand.domain) {
                "SUPERMARKET" -> findByTokens(listOf(
                    "Super", "Grocer", "Σούπερ", "Τρόφιμα", "Supermercado", "Supermarché", "Courses",
                    "Supermarkt", "Lebensmittel", "Spesa", "Boodschappen", "Zakupy", "Spożywcze", "Cumpărături", "Alimente"
                ))
                "HOME" -> findByTokens(listOf(
                    "Home", "House", "Furniture", "Σπίτι", "Έπιπλα", "Σπιτιού", "Hogar", "Casa",
                    "Maison", "Wohnen", "Zuhause", "Huis", "Dom", "Locuință"
                ))
                "FOOD" -> findByTokens(listOf(
                    "Food", "Dining", "Restaurant", "Φαγητό", "Εστίαση", "Comida", "Restaurante",
                    "Repas", "Essen", "Cibo", "Ristorante", "Alimentação", "Eten", "Jedzenie", "Mâncare"
                ))
                "COFFEE" -> findByTokens(listOf("Coffee", "Καφέ", "Café", "Cafe", "Kaffee", "Caffè", "Koffie", "Kawa", "Cafea"))
                    ?: findByTokens(listOf("Food", "Φαγητό", "Comida", "Repas", "Essen", "Cibo", "Eten", "Jedzenie", "Mâncare"))
                "FUEL" -> findByTokens(listOf(
                    "Fuel", "Transport", "Gas", "Car", "Καύσιμα", "Μετακινήσεις", "Βενζίνη", "Αυτοκίνητο",
                    "Transporte", "Combustible", "Carburant", "Kraftstoff", "Auto", "Trasporti",
                    "Combustível", "Vervoer", "Brandstof", "Paliwo", "Transport"
                ))
                "CLOTHING" -> findByTokens(listOf(
                    "Clothing", "Shopping", "Fashion", "Ρούχα", "Ένδυση", "Ropa", "Compras", "Vêtements",
                    "Kleidung", "Abbigliamento", "Roupa", "Kleding", "Ubrania", "Odzież", "Haine", "Îmbrăcăminte"
                ))
                "ENTERTAINMENT" -> findByTokens(listOf(
                    "Entertainment", "Leisure", "Διασκέδαση", "Ψυχαγωγία", "Ocio", "Entretenimiento",
                    "Loisirs", "Freizeit", "Svago", "Lazer", "Vrije tijd", "Rozrywka", "Divertisment"
                )) ?: findByTokens(listOf("Bills", "Subscript", "Συνδρομές", "Λογαριασμ", "Facturas", "Abonnements", "Rechnungen", "Bollette", "Contas", "Rekeningen", "Rachunki", "Facturi"))
                "BILLS" -> findByTokens(listOf(
                    "Bills", "Utilities", "Subscript", "Phone", "Συνδρομές", "Τηλέφων", "Ρεύμα", "Λογαριασμ",
                    "Facturas", "Recibos", "Factures", "Rechnungen", "Bollette", "Contas", "Rekeningen", "Rachunki", "Facturi", "Utilități"
                )) ?: findByTokens(listOf("Entertainment", "Διασκέδαση", "Ψυχαγωγία"))
                "PETS" -> findByTokens(listOf(
                    "Pets", "Pet", "Γατι", "Κατοικίδια", "Mascotas", "Animaux", "Haustiere",
                    "Animali", "Animais", "Huisdieren", "Zwierzęta", "Animale"
                ))
                else -> null
            }
            if (found != null) return found
        }

        for (cat in categories) {
            val kwList = cat.voiceKeywords.split(",").map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }
            val catName = cat.name.trim().lowercase(Locale.ROOT)
            val allKeywords = kwList + catName

            for (kw in allKeywords) {
                if (kw.length >= 3) {
                    val pattern = "(?:^|[^\\p{L}\\p{Nd}])" + Regex.escape(kw) + "(?:$|[^\\p{L}\\p{Nd}])"
                    if (Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(search)) {
                        return cat
                    }
                }
            }
        }

        return null
    }

    /**
     * Categorize an incoming credit/deposit bank notification into a matching Income Category across all 10 languages.
     */
    fun categorizeIncomeMerchant(
        merchant: String,
        rawText: String,
        incomeCategories: List<ExpenseCategory>
    ): ExpenseCategory? {
        if (incomeCategories.isEmpty()) return null
        val search = "$merchant $rawText".lowercase(Locale.ROOT)

        // 1. Check custom keywords & category names first
        for (cat in incomeCategories) {
            val kwList = cat.voiceKeywords.split(",").map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }
            val catName = cat.name.trim().lowercase(Locale.ROOT)
            for (kw in (kwList + catName)) {
                if (kw.length >= 3) {
                    val pattern = "(?:^|[^\\p{L}\\p{Nd}])" + Regex.escape(kw) + "(?:$|[^\\p{L}\\p{Nd}])"
                    if (Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(search)) {
                        return cat
                    }
                }
            }
        }

        fun findIncome(tokens: List<String>): ExpenseCategory? {
            return incomeCategories.find { cat ->
                tokens.any { token -> cat.name.contains(token, ignoreCase = true) }
            }
        }

        // 2. Multilingual domain heuristics for common income types
        return when {
            listOf("salary", "payroll", "μισθ", "nómina", "nomina", "salário", "salario", "salaire", "gehalt", "lohn", "stipendio", "salaris", "wynagrodzenie", "pensja", "salariu").any { search.contains(it) } ->
                findIncome(listOf("Salary", "Μισθ", "Salario", "Salário", "Salaire", "Gehalt", "Stipendio", "Salaris", "Wynagrodzenie", "Salariu"))
            listOf("rent", "ενοίκ", "ενοικ", "alquiler", "aluguel", "loyer", "miete", "affitto", "huur", "wynajem", "chirie").any { search.contains(it) } ->
                findIncome(listOf("Rent", "Ενοίκ", "Alquiler", "Aluguel", "Loyer", "Miete", "Affitto", "Huur", "Wynajem", "Chirie"))
            listOf("benefit", "grant", "subsidy", "επιδότ", "επιδοτ", "επίδομ", "επιδομ", "οπεκα", "δηυπα", "ayuda", "subvención", "allocation", "zuschuss", "sussidio", "benefício", "toeslag", "zasiłek", "alocație").any { search.contains(it) } ->
                findIncome(listOf("Benefit", "Επιδότ", "Ayuda", "Allocation", "Zuschuss", "Sussidio", "Benefício", "Toeslag", "Zasiłek", "Alocație"))
            listOf("bonus", "gift", "cashback", "μπόνους", "δώρο", "δωρο", "regalo", "prime", "prämie", "premio", "bônus", "cadeau", "premia", "cadou").any { search.contains(it) } ->
                findIncome(listOf("Bonus", "Gift", "Δώρο", "Regalo", "Prime", "Prämie", "Premio", "Bônus", "Premia", "Cadou"))
            listOf("dividend", "interest", "μέρισμ", "μερισμ", "τόκοι", "dividendo", "intereses", "dividende", "zinsen", "interessi", "juros", "rente", "dywidenda", "dobândă").any { search.contains(it) } ->
                findIncome(listOf("Invest", "Επενδ", "Inversión", "Investissement", "Kapital", "Investimenti", "Investimentos", "Beleggingen", "Inwestycje", "Investiții"))
            else -> findIncome(listOf("Other", "Άλλο", "Otros", "Autre", "Sonstiges", "Altro", "Outros", "Overig", "Inne", "Altele"))
                ?: incomeCategories.lastOrNull()
        }
    }
}
