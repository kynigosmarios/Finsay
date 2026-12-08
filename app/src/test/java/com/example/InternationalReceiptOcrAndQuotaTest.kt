package com.example

import com.example.data.entity.ExpenseCategory
import com.example.util.FreePlanLimitsHelper
import com.example.util.ReceiptAmountAndQrParser
import com.example.util.ReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class InternationalReceiptOcrAndQuotaTest {

    private val categories = listOf(
        ExpenseCategory(id = 1L, name = "Supermarket"),
        ExpenseCategory(id = 2L, name = "Food & Coffee"),
        ExpenseCategory(id = 3L, name = "Health & Pharmacy"),
        ExpenseCategory(id = 4L, name = "Transport & Fuel"),
        ExpenseCategory(id = 5L, name = "Other")
    )

    private fun extractYmd(millis: Long): Triple<Int, Int, Int> {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun parsesGreekReceiptIgnoringVatCashAndChange() {
        val text = """
            ΑΠΟΔΕΙΞΗ ΛΙΑΝΙΚΗΣ ΠΩΛΗΣΗΣ
            ΣΚΛΑΒΕΝΙΤΗΣ Α.Ε.Ε.
            ΑΦΜ: 094014201 ΔΟΥ: ΦΑΕ ΑΘΗΝΩΝ
            ΤΗΛ: 2105551234
            ΗΜΕΡ/ΝΙΑ: 29/11/2026 14:22
            ΓΑΛΑ ΦΡΕΣΚΟ             1,65
            ΨΩΜΙ ΟΛΙΚΗΣ             2,40
            ΕΞΤΡΑ ΠΑΡΘΕΝΟ ΕΛΑΙΟΛΑΔΟ 24,50
            ΚΑΘΑΡΗ ΑΞΙΑ             24,83
            ΦΠΑ 13%                  3,72
            ΣΥΝΟΛΟ                  28,55
            ΜΕΤΡΗΤΑ                 50,00
            ΡΕΣΤΑ                   21,45
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(28.55, parsed.amount, 0.01)
        assertEquals("Σκλαβενίτης", parsed.title)
        assertEquals(Triple(2026, 11, 29), extractYmd(parsed.timestamp))
        assertEquals("Supermarket", parsed.suggestedCategoryName)
    }

    @Test
    fun parsesUsReceiptWithSubtotalSalesTaxAndVisa() {
        val text = """
            TRADER JOE'S #142
            123 MAIN STREET, NEW YORK NY
            TEL: 212-555-0199
            11/29/2026 05:14 PM
            ORGANIC BANANAS       $2.49
            ALMOND MILK           $3.99
            SOURDOUGH BREAD       $4.99
            SUBTOTAL             $11.47
            SALES TAX 8.875%      $1.02
            TOTAL                $12.49
            VISA ****4321        $12.49
            AUTH CODE 094211
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(12.49, parsed.amount, 0.01)
        assertTrue("Expected Trader Joe's, got '${parsed.title}'", parsed.title.contains("TRADER JOE", ignoreCase = true))
        assertEquals(Triple(2026, 11, 29), extractYmd(parsed.timestamp))
    }

    @Test
    fun parsesUkReceiptWithPoundsVatAndContactless() {
        val text = """
            TESCO EXPRESS
            LONDON W1D 3QU
            VAT NO: GB 220 4302 31
            DATE: 29/11/2026
            MEAL DEAL              £3.90
            COFFEE                 £2.85
            VAT 20%                £1.13
            TOTAL DUE              £6.75
            CONTACTLESS CARD       £6.75
            CHANGE                 £0.00
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(6.75, parsed.amount, 0.01)
        assertTrue("Expected Tesco, got '${parsed.title}'", parsed.title.contains("TESCO", ignoreCase = true))
        assertEquals(Triple(2026, 11, 29), extractYmd(parsed.timestamp))
    }

    @Test
    fun parsesGermanReceiptIgnoringMwstBarAndRueckgeld() {
        val text = """
            REWE Markt GmbH
            Berliner Str. 45, 10115 Berlin
            UST-ID: DE812706034
            Datum: 29.11.2026 16:40
            Bio Vollmilch          1,49 B
            Vollkornbrot           2,79 B
            Kaffee Bohnen         11,99 A
            SUMME EUR             16,27
            MwSt 7%                0,28
            MwSt 19%               1,91
            BAR                   20,00
            Rückgeld               3,73
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(16.27, parsed.amount, 0.01)
        assertTrue("Expected REWE, got '${parsed.title}'", parsed.title.contains("REWE", ignoreCase = true))
        assertEquals(Triple(2026, 11, 29), extractYmd(parsed.timestamp))
    }

    @Test
    fun parsesFrenchReceiptWithTotalTtcAndTva() {
        val text = """
            CARREFOUR MARKET
            12 RUE DE LA PAIX 75002 PARIS
            SIRET: 65201405100028
            29/11/2026 11:05
            BAGUETTE               1,20
            FROMAGE COMTE          6,45
            EAU MINERALE           3,15
            TOTAL HT               9,95
            TVA 5.5%               0,85
            TOTAL TTC             10,80 EUR
            CB SANS CONTACT       10,80
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(10.80, parsed.amount, 0.01)
        assertTrue("Expected Carrefour, got '${parsed.title}'", parsed.title.contains("CARREFOUR", ignoreCase = true))
        assertEquals(Triple(2026, 11, 29), extractYmd(parsed.timestamp))
    }

    @Test
    fun parsesSpanishReceiptWithImporteTotalIvaAndCambio() {
        val text = """
            MERCADONA S.A.
            CIF: A-46103834
            C/ GRAN VIA 22 MADRID
            29/11/2026 19:30
            ACEITE OLIVA           8,90
            PAN INTEGRAL           1,45
            BASE IMPONIBLE         9,41
            IVA 10%                0,94
            IMPORTE TOTAL         10,35 €
            EFECTIVO              20,00
            CAMBIO                 9,65
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(10.35, parsed.amount, 0.01)
        assertTrue("Expected Mercadona, got '${parsed.title}'", parsed.title.contains("MERCADONA", ignoreCase = true))
        assertEquals(Triple(2026, 11, 29), extractYmd(parsed.timestamp))
    }

    @Test
    fun parsesItalianReceiptWithTotaleComplessivoIvaAndResto() {
        val text = """
            DOCUMENTO COMMERCIALE
            ESSELUNGA S.P.A.
            P.IVA: 04916380159
            29-11-2026 13:15
            PASTA BARILLA          1,39
            PARMIGIANO             7,50
            IMPONIBILE             8,15
            IVA 10%                0,74
            TOTALE COMPLESSIVO     8,89
            CONTANTI              10,00
            RESTO                  1,11
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(8.89, parsed.amount, 0.01)
        assertTrue("Expected Esselunga, got '${parsed.title}'", parsed.title.contains("ESSELUNGA", ignoreCase = true))
        assertEquals(Triple(2026, 11, 29), extractYmd(parsed.timestamp))
    }

    @Test
    fun parsesPolishReceiptWithSumaPlnAndIsoDate() {
        val text = """
            PARAGON FISKALNY
            BIEDRONKA
            NIP: 7791011327
            2026-11-29 18:10
            CHLEB                 4,99
            MASLO                 8,49
            SER ZOLTY            14,50
            PTU A 23%             5,23
            SUMA PLN             27,98
            KARTA PLATNICZA      27,98
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(27.98, parsed.amount, 0.01)
        assertTrue("Expected Biedronka, got '${parsed.title}'", parsed.title.contains("BIEDRONKA", ignoreCase = true))
        assertEquals(Triple(2026, 11, 29), extractYmd(parsed.timestamp))
    }

    @Test
    fun parsesRomanianReceiptWithTotalDePlataAndLei() {
        val text = """
            BON FISCAL
            MEGA IMAGE SRL
            CUI: RO6719278
            29.11.2026 10:25
            LAPTE                 9,50
            PAINE                 5,20
            TVA 9%                1,21
            TOTAL DE PLATĂ       14,70 LEI
            NUMERAR              20,00
            REST                  5,30
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(14.70, parsed.amount, 0.01)
        assertTrue("Expected Mega Image, got '${parsed.title}'", parsed.title.contains("MEGA IMAGE", ignoreCase = true))
        assertEquals(Triple(2026, 11, 29), extractYmd(parsed.timestamp))
    }

    @Test
    fun parsesThousandsFormattedEuropeanAndUsPricesCorrectly() {
        assertEquals(1234.56, ReceiptAmountAndQrParser.parseGreekPrice("1.234,56")!!, 0.01)
        assertEquals(1234.56, ReceiptAmountAndQrParser.parseGreekPrice("1,234.56")!!, 0.01)
        assertEquals(1234.56, ReceiptAmountAndQrParser.parseGreekPrice("1 234,56")!!, 0.01)
        assertEquals(49.90, ReceiptAmountAndQrParser.parseGreekPrice("49.90")!!, 0.01)
    }

    @Test
    fun batchReceiptQuotaEnforcesFreeTenPerMonthLimitAndUnlimitedPro() {
        // Free user with 2 scans remaining (8/10 used) requests 5 receipts -> allows 2, skips 3, no immediate paywall
        val partial = FreePlanLimitsHelper.computeBatchReceiptQuota(
            isPro = false,
            usedThisMonth = 8,
            requestedCount = 5
        )
        assertEquals(2, partial.allowedCount)
        assertEquals(3, partial.skippedCount)
        assertFalse(partial.requiresProPaywall)

        // Free user with 0 remaining (10/10 used) requests 3 receipts -> 0 allowed, requires paywall
        val exhausted = FreePlanLimitsHelper.computeBatchReceiptQuota(
            isPro = false,
            usedThisMonth = 10,
            requestedCount = 3
        )
        assertEquals(0, exhausted.allowedCount)
        assertEquals(3, exhausted.skippedCount)
        assertTrue(exhausted.requiresProPaywall)

        // Pro user with 50 used requests 8 receipts -> all 8 allowed, 0 skipped, no paywall
        val pro = FreePlanLimitsHelper.computeBatchReceiptQuota(
            isPro = true,
            usedThisMonth = 50,
            requestedCount = 8
        )
        assertEquals(8, pro.allowedCount)
        assertEquals(0, pro.skippedCount)
        assertFalse(pro.requiresProPaywall)

        // Pro user requesting > MAX_BATCH_RECEIPTS (10) -> capped cleanly to 10
        val proCapped = FreePlanLimitsHelper.computeBatchReceiptQuota(
            isPro = true,
            usedThisMonth = 0,
            requestedCount = 14
        )
        assertEquals(FreePlanLimitsHelper.MAX_BATCH_RECEIPTS, proCapped.allowedCount)
        assertEquals(4, proCapped.skippedCount)
        assertFalse(proCapped.requiresProPaywall)
    }

    @Test
    fun parsesLatinGarbledGreekMedicalApyReceipt() {
        val text = """
            A.P.Y.
            DR. NIKOS PAPADOPOULOS
            AFM: 045123456
            HMEPOMHNIA: 5/11/2025
            IATPIKH EPISKEPSH
            KAOAPH AEIA 50,00
            O.P.A. 0,00
            TEAIKH AEIA 50,00
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(50.0, parsed.amount, 0.01)
        assertEquals(Triple(2025, 11, 5), extractYmd(parsed.timestamp))
        assertTrue("Expected non-blank merchant title, got '${parsed.title}'", parsed.title.isNotBlank())
    }

    @Test
    fun parsesLatinGarbledGreekFregioPastryReceipt() {
        val text = """
            *OOPOAOTIKH ANOAEIEH-ENAPSH*
            FREGIO
            ZAXAPOPLASTEIO
            AFM: 099887766
            09/03/2025 18:45
            PAGWTO KYPAKKI       15.00
            GLUKO TAPSIOY        16.33
            MEPIKO EYNOAO 31.33
            EYNOAO 31.33
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(31.33, parsed.amount, 0.01)
        assertEquals(Triple(2025, 3, 9), extractYmd(parsed.timestamp))
        assertTrue("Expected Fregio merchant, got '${parsed.title}'", parsed.title.contains("Fregio", ignoreCase = true))
    }

    @Test
    fun parsesLatinGarbledGreekBougatsaReceiptWithHyphenDate() {
        val text = """
            ANOAEIEH AIANIKHE
            BOUGATSA TOU GIANNH
            HMEPA:01-12-2026 08:15
            BOUGATSA KREMA         2,50
            EYNOAO € 2,50
            METPHTA 2,50
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(2.50, parsed.amount, 0.01)
        assertEquals(Triple(2026, 12, 1), extractYmd(parsed.timestamp))
        assertFalse("Should not pick fiscal header as title: '${parsed.title}'", parsed.title.contains("ANOAEIEH", ignoreCase = true))
    }

    @Test
    fun parsesLatinGarbledGreekPizzaChrisReceiptStrippingQuotes() {
        val text = """
            *OOPOAOTIKH ANOAEIEH-ENAPSH*
            "PIZZA CHRIS"
            TEL: 2310123456
            30/11/2026 21:10
            PIZZA MARGARITA        6,00
            EYNOAO € 6,00
            METPHTA € 6,00
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(6.00, parsed.amount, 0.01)
        assertEquals(Triple(2026, 11, 30), extractYmd(parsed.timestamp))
        assertEquals("Pizza Chris", parsed.title)
    }

    @Test
    fun fallsBackSafelyToMonetaryTotalWhenAllTotalLabelsAreGarbled() {
        val text = """
            CAFE CENTRAL
            14/05/2026
            ESPRESSO               2,20
            TOAST                  3,50
            O.P.A. 24%             1,10
            XVVQ1Q                 € 5,70
            METPHTA                5,70
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(visionText = null, rawText = text, availableCategories = categories)
        assertEquals(5.70, parsed.amount, 0.01)
        assertEquals(Triple(2026, 5, 14), extractYmd(parsed.timestamp))
    }

    @Test
    fun doctorApyReceiptExcludesCustomerLineReturnsCleanEmptyTitleAndMatchesDoctorCategory() {
        val greekUserCategories = listOf(
            ExpenseCategory(id = 1L, name = "Σούπερ μάρκετ"),
            ExpenseCategory(id = 2L, name = "Φαγητό από έξω"),
            ExpenseCategory(id = 3L, name = "Καφέδες"),
            ExpenseCategory(id = 4L, name = "Γιατρός & Φαρμακείο"),
            ExpenseCategory(id = 5L, name = "Άλλο")
        )
        val text = """
            A.P.Y.
            NAIAIATPOS
            IATPIKWN YPHRESIWN
            AFM: 045123456
            HMEPOMHNIA: 5/11/2025
            Enonyma Kuvnyou Ewpyia
            KAOAPH AEIA 50,00
            O.P.A. 0,00
            TEAIKH AEIA 50,00
        """.trimIndent()

        val parsed = ReceiptParser.parseReceipt(
            visionText = null,
            rawText = text,
            availableCategories = greekUserCategories
        )
        assertEquals(50.0, parsed.amount, 0.01)
        assertEquals(Triple(2025, 11, 5), extractYmd(parsed.timestamp))
        assertFalse("Must never select customer line as title, got '${parsed.title}'", parsed.title.contains("Enonyma", ignoreCase = true))
        assertFalse("Must never select customer surname, got '${parsed.title}'", parsed.title.contains("Kuvnyou", ignoreCase = true))
        assertFalse("Must never select garbled Greek first name, got '${parsed.title}'", parsed.title.contains("Ewpyia", ignoreCase = true))
        assertEquals("", parsed.title)
        assertEquals("Γιατρός & Φαρμακείο", parsed.suggestedCategoryName)
    }

    @Test
    fun aadeQrCleanGreekIssuerOverridesGarbledOcrText() {
        val greekUserCategories = listOf(
            ExpenseCategory(id = 1L, name = "Σούπερ μάρκετ"),
            ExpenseCategory(id = 4L, name = "Γιατρός & Φαρμακείο")
        )
        val garbledOcr = """
            A.P.Y.
            Enonyma Kuvnyou Ewpyia
            HMEPOMHNIA: 5/11/2025
            TEAIKH AEIA 50,00
        """.trimIndent()
        val aadeQr = "https://mydatainfo.aade.gr/receipt?issuerName=%CE%99%CE%91%CE%A4%CE%A1%CE%95%CE%99%CE%9F+%CE%A0%CE%91%CE%A0%CE%91%CE%94%CE%9F%CE%A0%CE%9F%CE%A5%CE%9B%CE%9F%CE%A5&amount=50.00&date=20251105"

        val parsed = ReceiptParser.parseReceipt(
            visionText = null,
            rawText = garbledOcr,
            aadeQr = aadeQr,
            availableCategories = greekUserCategories
        )
        assertEquals("ΙΑΤΡΕΙΟ ΠΑΠΑΔΟΠΟΥΛΟΥ", parsed.title)
        assertEquals(50.0, parsed.amount, 0.01)
        assertEquals(Triple(2025, 11, 5), extractYmd(parsed.timestamp))
        assertEquals("Γιατρός & Φαρμακείο", parsed.suggestedCategoryName)
    }

    @Test
    fun garbledLatinGreekGuardRejectsGarbageAndKeepsCleanBrands() {
        assertTrue(ReceiptParser.isLikelyGarbledLatinGreek("Enonyma Kuvnyou Ewpyia"))
        assertTrue(ReceiptParser.isLikelyGarbledLatinGreek("Niko\u043Foulos"))
        assertTrue(ReceiptParser.isLikelyGarbledLatinGreek("Oopoaotikh Anoaeieh"))
        assertTrue(ReceiptParser.isLikelyGarbledLatinGreek("Mnovtatsa"))

        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("FREGIO"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("PIZZA CHRIS"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("LIDL"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("REWE Markt GmbH"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("CARREFOUR MARKET"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("STARBUCKS"))
    }

    @Test
    fun cleanBrandsParseIdenticallyRegardlessOfUserUiLanguageOrLocale() {
        val originalLocale = java.util.Locale.getDefault()
        val testLocales = listOf(
            java.util.Locale.forLanguageTag("el-GR"),
            java.util.Locale.US,
            java.util.Locale.GERMANY,
            java.util.Locale.FRANCE
        )
        val localizedCategorySets = listOf(
            listOf(
                ExpenseCategory(id = 1L, name = "Σούπερ μάρκετ"),
                ExpenseCategory(id = 2L, name = "Φαγητό από έξω"),
                ExpenseCategory(id = 3L, name = "Γιατρός & Φαρμακείο")
            ),
            listOf(
                ExpenseCategory(id = 1L, name = "Supermarkt"),
                ExpenseCategory(id = 2L, name = "Essen & Lieferung"),
                ExpenseCategory(id = 3L, name = "Gesundheit")
            ),
            listOf(
                ExpenseCategory(id = 1L, name = "Supermarché"),
                ExpenseCategory(id = 2L, name = "Nourriture"),
                ExpenseCategory(id = 3L, name = "Santé")
            )
        )

        val fregioReceipt = "*OOPOAOTIKH ANOAEIEH-ENAPSH*\nFREGIO\n09/03/2025\nEYNOAO 31.33"
        val pizzaChrisReceipt = "*OOPOAOTIKH ANOAEIEH-ENAPSH*\n\"PIZZA CHRIS\"\n30/11/2026\nEYNOAO € 6,00"
        val reweReceipt = "REWE Markt GmbH\nDatum: 29.11.2026\nSUMME EUR 16,27"
        val carrefourReceipt = "CARREFOUR MARKET\n29/11/2026\nTOTAL TTC 10,80 EUR"

        try {
            for (loc in testLocales) {
                java.util.Locale.setDefault(loc)
                for (cats in localizedCategorySets) {
                    val pFregio = ReceiptParser.parseReceipt(null, fregioReceipt, availableCategories = cats)
                    assertEquals("Fregio", pFregio.title)
                    assertEquals(31.33, pFregio.amount, 0.01)
                    assertEquals(cats[1].name, pFregio.suggestedCategoryName)

                    val pPizza = ReceiptParser.parseReceipt(null, pizzaChrisReceipt, availableCategories = cats)
                    assertEquals("Pizza Chris", pPizza.title)
                    assertEquals(6.00, pPizza.amount, 0.01)
                    assertEquals(cats[1].name, pPizza.suggestedCategoryName)

                    val pRewe = ReceiptParser.parseReceipt(null, reweReceipt, availableCategories = cats)
                    assertTrue(pRewe.title.contains("Rewe", ignoreCase = true))
                    assertEquals(16.27, pRewe.amount, 0.01)
                    assertEquals(cats[0].name, pRewe.suggestedCategoryName)

                    val pCarrefour = ReceiptParser.parseReceipt(null, carrefourReceipt, availableCategories = cats)
                    assertTrue(pCarrefour.title.contains("Carrefour", ignoreCase = true))
                    assertEquals(10.80, pCarrefour.amount, 0.01)
                    assertEquals(cats[0].name, pCarrefour.suggestedCategoryName)
                }
            }
        } finally {
            java.util.Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun doctorApyWithGarbledForeignDiacriticHeaderAnolalznReturnsEmptyMerchantAndDoctorCategory() {
        val greekUserCategories = listOf(
            ExpenseCategory(id = 1L, name = "Σούπερ μάρκετ"),
            ExpenseCategory(id = 2L, name = "Φαγητό από έξω"),
            ExpenseCategory(id = 3L, name = "Γιατρός & Φαρμακείο"),
            ExpenseCategory(id = 4L, name = "Άλλο")
        )
        val text = """
            Anölalžn
            NAIAIATPOS
            IATPIKWN YPHRESIWN
            A.O.M.: 045123456
            HMEPOMHNIA: 5/11/2025
            Enonyma Kuvnyou Ewpyia
            epsilonsmart.epsilonnet.gr
            KAOAPH AEIA 50,00
            O.P.A. 0,00
            TEAIKH AEIA 50,00
        """.trimIndent()

        assertTrue(ReceiptParser.isLikelyGarbledLatinGreek("Anölalžn"))
        assertTrue(ReceiptParser.isLatinOcrGreekReceipt(text))

        val parsed = ReceiptParser.parseReceipt(
            visionText = null,
            rawText = text,
            availableCategories = greekUserCategories
        )
        assertEquals("", parsed.title)
        assertEquals(50.0, parsed.amount, 0.01)
        assertEquals(Triple(2025, 11, 5), extractYmd(parsed.timestamp))
        assertEquals("Γιατρός & Φαρμακείο", parsed.suggestedCategoryName)
    }

    @Test
    fun pizzaChrisSkipsGarbledFiscalHeaderWithEmbeddedZeroAndPicksCleanQuotedMerchantBelow() {
        val text = """
            0oponori Kh Aeeh - Enapeh
            "PIZZA CHRIS"
            A.O.M.: 099112233
            TEL: 2310123456
            30/11/2026 21:10
            PIZZA MARGARITA        6,00
            EYNOAO € 6,00
            METPHTA € 6,00
        """.trimIndent()

        assertTrue(ReceiptParser.isLikelyGarbledLatinGreek("0oponori Kh Aeeh - Enapeh"))
        assertTrue(ReceiptParser.isLatinOcrGreekReceipt(text))

        val parsed = ReceiptParser.parseReceipt(
            visionText = null,
            rawText = text,
            availableCategories = categories
        )
        assertTrue("Expected PIZZA CHRIS without quotes, got '${parsed.title}'", parsed.title.equals("PIZZA CHRIS", ignoreCase = true))
        assertFalse("Quotes must be stripped from title", parsed.title.contains('"'))
        assertEquals(6.0, parsed.amount, 0.01)
        assertEquals(Triple(2026, 11, 30), extractYmd(parsed.timestamp))
    }

    @Test
    fun europeanBrandsSafeAlphanumericsAndAadeQrGreekIssuerPassIntact() {
        // Universal garbled guard must preserve legitimate European brands & commercial alphanumerics
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("FREGIO"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("MÜLLER"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("CAFÉ"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("ŻABKA"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("24h Market"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("3M Store"))
        assertFalse(ReceiptParser.isLikelyGarbledLatinGreek("7-Eleven"))

        // German MÜLLER receipt
        val mullerReceipt = """
            MÜLLER
            Berliner Str. 10, Berlin
            Datum: 12.11.2026
            SUMME EUR 14,50
        """.trimIndent()
        val parsedMuller = ReceiptParser.parseReceipt(null, mullerReceipt, availableCategories = categories)
        assertEquals("Müller", parsedMuller.title)
        assertEquals(14.50, parsedMuller.amount, 0.01)

        // French CAFÉ receipt
        val cafeReceipt = """
            CAFÉ DE FLORE
            172 BD SAINT-GERMAIN PARIS
            12/11/2026
            TOTAL TTC 8,50 EUR
        """.trimIndent()
        val parsedCafe = ReceiptParser.parseReceipt(null, cafeReceipt, availableCategories = categories)
        assertEquals("Café De Flore", parsedCafe.title)
        assertEquals(8.50, parsedCafe.amount, 0.01)

        // Polish ŻABKA receipt
        val zabkaReceipt = """
            PARAGON FISKALNY
            ŻABKA
            NIP: 7791011327
            2026-11-12
            SUMA PLN 12,40
        """.trimIndent()
        val parsedZabka = ReceiptParser.parseReceipt(null, zabkaReceipt, availableCategories = categories)
        assertEquals("Żabka", parsedZabka.title)
        assertEquals(12.40, parsedZabka.amount, 0.01)

        // Greek FREGIO receipt with garbled header above
        val fregioReceipt = """
            0oponori Kh Aeeh - Enapeh
            «FREGIO»
            A.O.M.: 099887766
            09/03/2025
            EYNOAO 31,33
        """.trimIndent()
        val parsedFregio = ReceiptParser.parseReceipt(null, fregioReceipt, availableCategories = categories)
        assertEquals("Fregio", parsedFregio.title)
        assertEquals(31.33, parsedFregio.amount, 0.01)

        // AADE QR clean Greek issuer "ΜΟΥΤΣΙΑΝΑΣ" overrides garbled OCR header
        val aadeQrMoutsianas = "https://mydatainfo.aade.gr/receipt?issuerName=%CE%9C%CE%9F%CE%A5%CE%A4%CE%A3%CE%99%CE%91%CE%9D%CE%91%CE%A3&amount=2.50&date=20261201"
        val parsedQr = ReceiptParser.parseReceipt(
            visionText = null,
            rawText = "Anölalžn\n0oponori Kh Aeeh - Enapeh\nEYNOAO 2,50",
            aadeQr = aadeQrMoutsianas,
            availableCategories = categories
        )
        assertEquals("ΜΟΥΤΣΙΑΝΑΣ", parsedQr.title)
        assertEquals(2.50, parsedQr.amount, 0.01)
    }

    @Test
    fun greekHeaderTesseractEnrichmentExtractsDoctorIssuerExcludesCustomerAndMatchesHealthCategory() {
        val greekUserCategories = listOf(
            ExpenseCategory(id = 1L, name = "Σούπερ μάρκετ"),
            ExpenseCategory(id = 2L, name = "Φαγητό από έξω"),
            ExpenseCategory(id = 3L, name = "Γιατρός & Φαρμακείο"),
            ExpenseCategory(id = 4L, name = "Άλλο")
        )
        val mlKitLatinText = """
            Anölalžn
            https://epsilonsmart.epsilonnet.gr/verify/abc123
            HMEPOMHNIA: 5/11/2025
            Enonyma Kuvnyou Ewpyia
            KAOAPH AEIA 50,00
            O.P.A. 0,00
            TEAIKH AEIA 50,00
        """.trimIndent()

        val baseParsed = ReceiptParser.parseReceipt(
            visionText = null,
            rawText = mlKitLatinText,
            aadeQr = "https://epsilonsmart.epsilonnet.gr/verify/abc123",
            availableCategories = greekUserCategories
        )
        assertEquals("", baseParsed.title)
        assertEquals(50.0, baseParsed.amount, 0.01)
        assertTrue(
            "Greek receipt with empty merchant must trigger Tesseract header fallback",
            ReceiptParser.shouldRunGreekHeaderOcrFallback(
                parsed = baseParsed,
                rawOcrText = mlKitLatinText,
                qrText = "https://epsilonsmart.epsilonnet.gr/verify/abc123"
            )
        )

        val tesseractGreekHeader = """
            Απόδειξη
            https://epsilonsmart.epsilonnet.gr/verify/abc123
            Νικόπουλος Στέφανος Παιδίατρος
            Α.Φ.Μ.: 100848794 Δ.Ο.Υ.: Δ' ΘΕΣΣΑΛΟΝΙΚΗΣ
            ΕΠΩΝΥΜΙΑ: Κυνηγού Γεωργία
        """.trimIndent()

        val enriched = ReceiptParser.enrichWithGreekHeaderText(
            base = baseParsed,
            greekHeaderText = tesseractGreekHeader,
            availableCategories = greekUserCategories
        )
        assertEquals("Νικόπουλος Στέφανος Παιδίατρος", enriched.title)
        assertEquals("100848794", enriched.merchantAfm)
        assertEquals(50.0, enriched.amount, 0.01)
        assertEquals(Triple(2025, 11, 5), extractYmd(enriched.timestamp))
        assertEquals("Γιατρός & Φαρμακείο", enriched.suggestedCategoryName)
    }

    @Test
    fun greekHeaderFallbackTriggerSkipsCleanLatinBrandsAadeQrAndForeignReceipts() {
        // Clean Latin brand on Greek receipt -> title already found -> NEVER run Tesseract (0ms)
        val pizzaText = "0oponori Kh Aeeh - Enapeh\n\"PIZZA CHRIS\"\n30/11/2026\nEYNOAO € 6,00"
        val pizzaParsed = ReceiptParser.parseReceipt(null, pizzaText, availableCategories = categories)
        assertFalse(ReceiptParser.shouldRunGreekHeaderOcrFallback(pizzaParsed, pizzaText))

        // AADE QR Greek issuer -> title already found -> NEVER run Tesseract (0ms)
        val aadeQr = "https://mydatainfo.aade.gr/receipt?issuerName=%CE%9C%CE%9F%CE%A5%CE%A4%CE%A3%CE%99%CE%91%CE%9D%CE%91%CE%A3&amount=2.50&date=20261201"
        val qrParsed = ReceiptParser.parseReceipt(null, "Anölalžn\nEYNOAO 2,50", aadeQr = aadeQr, availableCategories = categories)
        assertFalse(ReceiptParser.shouldRunGreekHeaderOcrFallback(qrParsed, "Anölalžn\nEYNOAO 2,50", aadeQr))

        // Non-Greek receipt with blank title -> NEVER run Greek Tesseract (0ms)
        val foreignBlankText = "RECEIPT\nDATE: 12/11/2026\nTOTAL $12.50"
        val foreignBlankParsed = ReceiptParser.parseReceipt(null, foreignBlankText, availableCategories = categories)
        assertEquals("", foreignBlankParsed.title)
        assertFalse(ReceiptParser.shouldRunGreekHeaderOcrFallback(foreignBlankParsed, foreignBlankText))
    }
}
