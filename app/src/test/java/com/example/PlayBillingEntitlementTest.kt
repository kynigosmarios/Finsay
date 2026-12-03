package com.example

import com.example.billing.BillingManager
import com.example.ui.viewmodel.OikoNomosStructureDelegate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayBillingEntitlementTest {

    @Test
    fun legacyLifetimePurchaseWithoutObfuscatedAccountId_isAutomaticallyRecognizedForSignedInUser() {
        val legacyLifetime = BillingManager.PlayPurchaseEntitlement(
            purchaseToken = "tok_legacy_lifetime_001",
            obfuscatedAccountId = null,
            productIds = listOf(BillingManager.INAPP_LIFETIME)
        )
        assertTrue(
            OikoNomosStructureDelegate.hasActivePlayProEntitlement(
                currentUid = "uid_signed_in_user",
                activePurchases = listOf(legacyLifetime)
            )
        )
    }

    @Test
    fun lifetimePurchaseWithBlankOrPreviousAccountId_isAutomaticallyRecognizedForSignedInUser() {
        val blankAccountPurchase = BillingManager.PlayPurchaseEntitlement(
            purchaseToken = "tok_legacy_lifetime_002",
            obfuscatedAccountId = "   ",
            productIds = listOf(BillingManager.INAPP_LIFETIME)
        )
        val previousUidPurchase = BillingManager.PlayPurchaseEntitlement(
            purchaseToken = "tok_lifetime_prev_uid",
            obfuscatedAccountId = "old_deleted_uid_123",
            productIds = listOf(BillingManager.INAPP_LIFETIME)
        )
        assertTrue(
            OikoNomosStructureDelegate.hasActivePlayProEntitlement(
                currentUid = "new_active_uid_456",
                activePurchases = listOf(blankAccountPurchase)
            )
        )
        assertTrue(
            OikoNomosStructureDelegate.hasActivePlayProEntitlement(
                currentUid = "new_active_uid_456",
                activePurchases = listOf(previousUidPurchase)
            )
        )
    }

    @Test
    fun monthlyAndYearlySubscriptions_areRecognized_whileUnknownOrSignedOutAreRejected() {
        val monthly = BillingManager.PlayPurchaseEntitlement(
            purchaseToken = "tok_monthly",
            obfuscatedAccountId = null,
            productIds = listOf(BillingManager.SUB_MONTHLY)
        )
        val yearly = BillingManager.PlayPurchaseEntitlement(
            purchaseToken = "tok_yearly",
            obfuscatedAccountId = "uid_1",
            productIds = listOf(BillingManager.SUB_YEARLY)
        )
        val unknown = BillingManager.PlayPurchaseEntitlement(
            purchaseToken = "tok_unknown",
            obfuscatedAccountId = "uid_1",
            productIds = listOf("unrecognized_sku")
        )

        assertTrue(OikoNomosStructureDelegate.hasActivePlayProEntitlement("uid_1", listOf(monthly)))
        assertTrue(OikoNomosStructureDelegate.hasActivePlayProEntitlement("uid_1", listOf(yearly)))
        assertFalse(OikoNomosStructureDelegate.hasActivePlayProEntitlement("uid_1", listOf(unknown)))
        assertFalse(OikoNomosStructureDelegate.hasActivePlayProEntitlement(null, listOf(monthly)))
        assertFalse(OikoNomosStructureDelegate.hasActivePlayProEntitlement("", listOf(yearly)))
        assertFalse(OikoNomosStructureDelegate.hasActivePlayProEntitlement("uid_1", emptyList()))
    }
}
