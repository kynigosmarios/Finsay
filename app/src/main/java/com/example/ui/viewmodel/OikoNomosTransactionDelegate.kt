package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.example.data.entity.Expense
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.FamilyMember
import com.example.data.entity.Income
import com.example.data.entity.SPLIT_SETTLEMENT
import com.example.data.entity.isSettlement
import com.example.data.entity.resolveMembersFromDisplayLabel
import com.example.data.entity.toFirebaseExpense
import com.example.data.model.FirebaseIncome
import com.example.util.BankNotificationHolder
import com.example.util.BankNotificationParser
import com.example.util.BankNotificationSystemManager
import com.example.util.CurrencyFormatter
import com.example.util.DefaultPayerHelper
import com.example.util.GreekVoiceParser
import com.example.util.InAppReviewManager
import com.example.util.Localization
import com.example.util.MerchantCategoryLearner
import com.example.util.PendingBankTransaction
import com.example.util.ResolvedPayerFields
import com.example.util.TelemetryHelper
import com.example.util.VoiceIntentParser
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class OikoNomosTransactionDelegate(
    private val vm: OikoNomosViewModel
) {
    private val tag = "OikoNomosTx"
    private var pendingBankMerchantForLearning: String? = null

    private fun resolveExistingExpenseCreator(cloudId: String, fallbackUid: String, fallbackName: String): Pair<String, String> {
        val existingCloud = vm.lastHouseholdExpenses.find { it.id == cloudId }
            ?: vm.olderExpensesCache.find { it.id == cloudId }
            ?: vm.lastUserExpenses.find { it.id == cloudId }
        return if (existingCloud != null) {
            existingCloud.createdByUid to existingCloud.createdByName.ifBlank { fallbackName }
        } else {
            fallbackUid to fallbackName
        }
    }

    private fun resolveExistingIncomeCreator(cloudId: String, fallbackUid: String, fallbackName: String): Pair<String, String> {
        val existingCloud = vm.lastHouseholdIncomes.find { it.id == cloudId }
            ?: vm.olderIncomesCache.find { it.id == cloudId }
            ?: vm.lastUserIncomes.find { it.id == cloudId }
        return if (existingCloud != null) {
            existingCloud.createdByUid to existingCloud.createdByName.ifBlank { fallbackName }
        } else {
            fallbackUid to fallbackName
        }
    }

    private fun showSyncSaveErrorSnackbar(throwable: Throwable? = null) {
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        val detail = throwable?.localizedMessage?.takeIf { it.isNotBlank() }
            ?: Localization.tr(lang, "unknown error", "άγνωστο σφάλμα")
        vm.showSnackbar(
            Localization.trFormat(
                lang,
                "Connection error: %1\$s",
                "Σφάλμα σύνδεσης: %1\$s",
                detail
            )
        )
    }

    fun clearPendingBankMerchantForLearning() {
        pendingBankMerchantForLearning = null
    }

    private fun resolveSafePayerFields(
        amount: Double,
        payerMemberId: Long,
        payerMemberName: String,
        payerMemberIdsCsv: String,
        payerAmountsCsv: String
    ): ResolvedPayerFields {
        val resolvedDefaults = DefaultPayerHelper.buildEqualPayerFields(vm.resolveDefaultPayerMembers(), amount)
        val useDefaults = payerMemberId <= 0L && payerMemberIdsCsv.isBlank() && payerMemberName.isBlank()
        if (useDefaults) return resolvedDefaults

        val finalPayerName = payerMemberName.ifBlank { resolvedDefaults.displayName }
        if (payerMemberIdsCsv.isBlank() && finalPayerName.isNotBlank()) {
            val labelMembers = resolveMembersFromDisplayLabel(finalPayerName, vm._allMembers.value)
            if (labelMembers.size >= 2) {
                val multi = DefaultPayerHelper.buildEqualPayerFields(labelMembers, amount)
                return ResolvedPayerFields(
                    primaryId = multi.primaryId,
                    displayName = finalPayerName,
                    idsCsv = multi.idsCsv,
                    amountsCsv = payerAmountsCsv.ifBlank { multi.amountsCsv }
                )
            }
        }

        val finalPayerId = payerMemberId
        val finalPayerIdsCsv = payerMemberIdsCsv.ifBlank { if (finalPayerId > 0L) "$finalPayerId" else "" }
        return ResolvedPayerFields(
            primaryId = finalPayerId,
            displayName = finalPayerName,
            idsCsv = finalPayerIdsCsv,
            amountsCsv = payerAmountsCsv
        )
    }

    fun openVoiceInputDialog() {
        val currentUsage = vm.prefs.getInt(vm.getMonthlyVoiceUsageKey(), 0)
        vm._monthlyVoiceUsage.value = currentUsage
        vm._showVoiceInputDialog.value = true
    }

    fun suggestCategoryForMerchant(merchantOrText: String, merchantAfm: String = ""): ExpenseCategory? {
        val categories = vm._allCategories.value
        val householdId = vm._currentHousehold.value?.id ?: vm.getOrEnsureHouseholdId()
        val learned = MerchantCategoryLearner.suggest(
            context = vm.getApplication(),
            householdId = householdId,
            merchantOrTitle = merchantOrText,
            merchantAfm = merchantAfm,
            availableCategories = categories
        ) ?: return null
        return categories.find { it.id == learned.categoryId }
            ?: categories.find { it.name.equals(learned.categoryName, ignoreCase = true) }
    }

    fun learnCategoryForMerchant(
        merchantOrText: String,
        categoryId: Long,
        categoryName: String,
        merchantAfm: String = ""
    ) {
        if ((merchantOrText.isBlank() && merchantAfm.isBlank()) || categoryId <= 0L || categoryName.isBlank()) return
        val householdId = vm._currentHousehold.value?.id ?: vm.getOrEnsureHouseholdId()
        MerchantCategoryLearner.learn(
            context = vm.getApplication(),
            householdId = householdId,
            merchantOrTitle = merchantOrText,
            categoryId = categoryId,
            categoryName = categoryName,
            merchantAfm = merchantAfm
        )
    }

    fun resolveSuggestedCategoryForBankTx(tx: PendingBankTransaction): ExpenseCategory? {
        if (tx.isIncome) {
            return BankNotificationParser.categorizeIncomeMerchant(
                merchant = tx.merchantName,
                rawText = tx.rawText,
                incomeCategories = vm._incomeCategories.value
            )
        }
        val categories = vm._allCategories.value
        val merchantQuery = tx.merchantName.ifBlank { tx.rawText }
        // Learned user preference ALWAYS takes priority over generic keyword rules
        return suggestCategoryForMerchant(merchantQuery)
            ?: (if (tx.rawText.isNotBlank() && tx.rawText != merchantQuery) suggestCategoryForMerchant(tx.rawText) else null)
            ?: BankNotificationParser.categorizeMerchant(tx.merchantName, tx.rawText, categories)
    }

    fun confirmBankTransaction(tx: PendingBankTransaction) {
        BankNotificationHolder.removeTransaction(tx.id)
        BankNotificationSystemManager.cancelNotification(vm.getApplication(), tx.id)

        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        val matchedCategory = resolveSuggestedCategoryForBankTx(tx)
        val defaultPayers = vm.resolveDefaultPayerMembers()
        val autoDetectedNote = Localization.trFormat(
            lang,
            "Auto-detected (%1\$s)",
            "Αυτόματος εντοπισμός (%1\$s)",
            tx.bankName
        )
        val sharedFamilyLabel = Localization.tr(lang, "Family Shared", "Κοινό Οικογένειας")
        val otherFallbackLabel = Localization.tr(lang, "Other", "Άλλο")

        if (tx.isIncome) {
            val primaryMember = defaultPayers.firstOrNull() ?: vm._allMembers.value.firstOrNull()
            val fallbackCategory = matchedCategory?.name
                ?: vm._incomeCategories.value.lastOrNull()?.name
                ?: otherFallbackLabel
            val prefilledIncome = Income(
                id = 0L,
                title = tx.merchantName,
                amount = tx.amount,
                memberId = primaryMember?.id ?: 0L,
                memberName = primaryMember?.name ?: sharedFamilyLabel,
                category = fallbackCategory,
                timestamp = tx.timestamp,
                note = autoDetectedNote
            )
            vm.openManualIncomeDialog(prefilledIncome)
            return
        }

        val resolvedDefault = DefaultPayerHelper.buildEqualPayerFields(defaultPayers, tx.amount, fallbackLabel = "")
        pendingBankMerchantForLearning = tx.merchantName.trim().takeIf { it.isNotBlank() }

        val prefilled = Expense(
            id = 0L,
            title = tx.merchantName,
            amount = tx.amount,
            categoryId = matchedCategory?.id ?: 0L,
            categoryName = matchedCategory?.name ?: "",
            timestamp = tx.timestamp,
            splitType = "ALL_FAMILY",
            memberIdsCsv = "",
            memberNamesDisplay = sharedFamilyLabel,
            note = autoDetectedNote,
            payerMemberId = resolvedDefault.primaryId,
            payerMemberName = resolvedDefault.displayName,
            payerMemberIdsCsv = resolvedDefault.idsCsv,
            payerAmountsCsv = resolvedDefault.amountsCsv
        )
        vm.openManualExpenseDialog(prefilled)
    }

    fun dismissBankTransaction(tx: PendingBankTransaction) {
        BankNotificationHolder.removeTransaction(tx.id)
        BankNotificationSystemManager.cancelNotification(vm.getApplication(), tx.id)
    }

    fun processVoiceInput(spokenText: String) {
        val currentUsage = vm.prefs.getInt(vm.getMonthlyVoiceUsageKey(), 0)
        vm._monthlyVoiceUsage.value = currentUsage
        if (spokenText.isBlank()) {
            vm.showSnackbar(Localization.tr(vm._appLanguage.value, "No speech recognized.", "Δεν αναγνωρίστηκε ομιλία."))
            return
        }
        val categories = vm._allCategories.value
        val incomeCategories = vm._incomeCategories.value
        val members = vm._allMembers.value
        val defaultPayers = vm.resolveDefaultPayerMembers()
        val lang = Localization.Language.fromCode(vm._appLanguage.value)

        val intent = VoiceIntentParser.parse(
            prompt = spokenText,
            categories = categories,
            incomeCategories = incomeCategories,
            allMembers = members,
            preferredDefaultPayers = defaultPayers,
            lang = lang
        )

        when (intent) {
            is VoiceIntentParser.ParsedVoiceIntent.IncomeIntent -> {
                vm._pendingParsedExpense.value = null
                vm._pendingMultipleVoiceExpenses.value = emptyList()
                vm._pendingVoiceSettlement.value = null
                vm._editingMultiVoiceIndex.value = null
                vm._pendingVoiceIncome.value = intent.income
                return
            }
            is VoiceIntentParser.ParsedVoiceIntent.SettlementIntent -> {
                vm._pendingParsedExpense.value = null
                vm._pendingMultipleVoiceExpenses.value = emptyList()
                vm._pendingVoiceIncome.value = null
                vm._editingMultiVoiceIndex.value = null
                vm._pendingVoiceSettlement.value = intent.settlement
                return
            }
            is VoiceIntentParser.ParsedVoiceIntent.ExpenseIntent -> {
                vm._pendingVoiceIncome.value = null
                vm._pendingVoiceSettlement.value = null
                val parsedList = intent.expenses.map { parsed ->
                    val lookupText = parsed.title.ifBlank { parsed.originalPrompt.ifBlank { spokenText } }
                    val learnedCat = suggestCategoryForMerchant(lookupText)
                    if (learnedCat != null) {
                        val spokenNorm = GreekVoiceParser.normalizeGreek(parsed.originalPrompt.ifBlank { spokenText })
                        val parsedCatNorm = GreekVoiceParser.normalizeGreek(parsed.categoryName)
                        val explicitlySpokeParsedCategory = parsedCatNorm.length >= 3 && spokenNorm.contains(parsedCatNorm)
                        if (!explicitlySpokeParsedCategory) {
                            parsed.copy(categoryId = learnedCat.id, categoryName = learnedCat.name)
                        } else parsed
                    } else parsed
                }

                if (parsedList.size >= 2) {
                    vm._pendingParsedExpense.value = null
                    vm._editingMultiVoiceIndex.value = null
                    vm._pendingMultipleVoiceExpenses.value = parsedList
                } else {
                    vm._pendingMultipleVoiceExpenses.value = emptyList()
                    vm._editingMultiVoiceIndex.value = null
                    vm._pendingParsedExpense.value = parsedList.firstOrNull()
                }
            }
        }
    }

    fun dismissPendingVoiceIncome() {
        vm._pendingVoiceIncome.value = null
    }

    fun confirmVoiceIncome(
        title: String,
        amount: Double,
        category: String,
        memberId: Long,
        memberName: String,
        timestamp: Long,
        note: String = ""
    ) {
        vm._pendingVoiceIncome.value = null
        val newCount = vm.prefs.getInt(vm.getMonthlyVoiceUsageKey(), 0) + 1
        vm.prefs.edit().putInt(vm.getMonthlyVoiceUsageKey(), newCount).apply()
        vm._monthlyVoiceUsage.value = newCount
        saveIncome(
            id = 0L,
            title = title,
            amount = amount,
            memberId = memberId,
            memberName = memberName,
            category = category,
            timestamp = timestamp,
            note = note
        )
    }

    fun dismissPendingVoiceSettlement() {
        vm._pendingVoiceSettlement.value = null
    }

    fun confirmVoiceSettlement(
        fromMember: FamilyMember,
        toMember: FamilyMember,
        amount: Double,
        timestamp: Long = System.currentTimeMillis()
    ) {
        vm._pendingVoiceSettlement.value = null
        val newCount = vm.prefs.getInt(vm.getMonthlyVoiceUsageKey(), 0) + 1
        vm.prefs.edit().putInt(vm.getMonthlyVoiceUsageKey(), newCount).apply()
        vm._monthlyVoiceUsage.value = newCount
        recordSettlementTransfer(
            fromMember = fromMember,
            toMember = toMember,
            amount = amount,
            targetPeriodTimestamp = timestamp
        )
    }

    fun cancelPendingExpense() {
        vm._pendingParsedExpense.value = null
    }

    fun removePendingMultiVoiceExpense(index: Int) {
        val current = vm._pendingMultipleVoiceExpenses.value
        if (index !in current.indices) return
        val updated = current.toMutableList().apply { removeAt(index) }
        vm._pendingMultipleVoiceExpenses.value = updated
        if (updated.isEmpty()) {
            vm._editingMultiVoiceIndex.value = null
        }
    }

    fun editPendingMultiVoiceExpense(index: Int) {
        val current = vm._pendingMultipleVoiceExpenses.value
        val item = current.getOrNull(index) ?: return
        vm._editingMultiVoiceIndex.value = index
        val membersCount = item.memberIds.size.coerceAtLeast(1)
        val prefilled = Expense(
            id = 0L,
            title = item.title,
            amount = item.amount,
            categoryId = item.categoryId,
            categoryName = item.categoryName,
            timestamp = item.timestamp,
            splitType = item.splitType,
            memberIdsCsv = item.memberIds.joinToString(","),
            memberNamesDisplay = item.memberNamesDisplay,
            splitAmountPerPerson = item.amount / membersCount,
            originalVoicePrompt = item.originalPrompt,
            note = item.note,
            payerMemberId = item.payerMemberId,
            payerMemberName = item.payerMemberName,
            payerMemberIdsCsv = item.payerMemberIdsCsv,
            payerAmountsCsv = item.payerAmountsCsv
        )
        vm.openManualExpenseDialog(prefilled)
    }

    fun cancelPendingMultipleVoiceExpenses() {
        vm._pendingMultipleVoiceExpenses.value = emptyList()
        vm._editingMultiVoiceIndex.value = null
    }

    fun confirmMultipleVoiceExpenses() {
        val items = vm._pendingMultipleVoiceExpenses.value
        if (items.isEmpty()) return
        vm._pendingMultipleVoiceExpenses.value = emptyList()
        vm._editingMultiVoiceIndex.value = null

        val user = vm._currentUser.value
        val householdId = vm.getOrEnsureHouseholdId(user)
        val lang = Localization.Language.fromCode(vm._appLanguage.value)

        val newCount = vm.prefs.getInt(vm.getMonthlyVoiceUsageKey(), 0) + items.size
        vm.prefs.edit()
            .putInt(vm.getMonthlyVoiceUsageKey(), newCount)
            .putBoolean("has_entered_any_expense", true)
            .apply()
        vm._monthlyVoiceUsage.value = newCount
        vm._isInitialExpensesLoading.value = false

        val toInsert = items.map { item ->
            val cloudId = UUID.randomUUID().toString()
            val finalSplitMembersCount = if (item.memberIds.isNotEmpty()) item.memberIds.size else 1
            val resolvedPayers = resolveSafePayerFields(
                amount = item.amount,
                payerMemberId = item.payerMemberId,
                payerMemberName = item.payerMemberName,
                payerMemberIdsCsv = item.payerMemberIdsCsv,
                payerAmountsCsv = item.payerAmountsCsv
            )
            learnCategoryForMerchant(item.title, item.categoryId, item.categoryName)
            Expense(
                cloudId = cloudId,
                title = item.title,
                amount = item.amount,
                categoryId = item.categoryId,
                categoryName = item.categoryName,
                timestamp = item.timestamp,
                splitType = item.splitType,
                memberIdsCsv = item.memberIds.joinToString(","),
                memberNamesDisplay = item.memberNamesDisplay,
                splitAmountPerPerson = item.amount / finalSplitMembersCount,
                originalVoicePrompt = item.originalPrompt,
                note = item.note,
                payerMemberId = resolvedPayers.primaryId,
                payerMemberName = resolvedPayers.displayName,
                payerMemberIdsCsv = resolvedPayers.idsCsv,
                payerAmountsCsv = resolvedPayers.amountsCsv
            )
        }

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                val savedList = mutableListOf<Expense>()
                val creatorName = vm._userProfile.value?.displayName?.ifBlank { null }
                    ?: user?.displayName?.ifBlank { null }
                    ?: Localization.tr(vm._appLanguage.value, "Member", "Μέλος")
                val cloudActive = vm.isCloudSyncActive(householdId)
                val verifiedUser = user != null && vm.isUserVerified(user)

                for (exp in toInsert) {
                    val insertedId = vm.repository.insertExpense(exp)
                    val saved = exp.copy(id = insertedId)
                    vm.pendingLocalExpenseIds[saved.cloudId] = System.currentTimeMillis()
                    savedList.add(saved)

                    val fbExpense = saved.toFirebaseExpense(householdId, user?.uid ?: "", creatorName)
                    if (cloudActive) {
                        vm.firestoreSyncRepo.syncExpense(fbExpense)
                    } else if (verifiedUser && user != null) {
                        vm.firestoreSyncRepo.syncUserExpense(user.uid, fbExpense)
                    }
                }

                vm._allExpenses.value = (savedList + vm._allExpenses.value)
                    .distinctBy { it.id }
                    .sortedWith(compareByDescending<Expense> { it.timestamp }.thenByDescending { it.id })

                val totalSum = savedList.sumOf { it.amount }
                val currencySym = CurrencyFormatter.symbolForCode(vm._currentHousehold.value?.currencyCode ?: "EUR")
                vm.logHouseholdActivity(
                    actionType = "EXPENSE_ADDED",
                    targetType = "EXPENSE",
                    summaryEl = "Μαζική φωνητική καταχώρηση: ${savedList.size} έξοδα",
                    summaryEn = "Batch voice entry: ${savedList.size} expenses",
                    amount = totalSum,
                    householdIdOverride = householdId
                )
                vm.showSnackbar(
                    Localization.trFormat(
                        lang,
                        "Saved %1\$d expenses (%2\$s)",
                        "Καταχωρήθηκαν %1\$d έξοδα (%2\$s)",
                        savedList.size,
                        CurrencyFormatter.format(totalSum, currencySym)
                    )
                )
                if (InAppReviewManager.recordEntryLoggedAndCheckEligible(vm.getApplication())) {
                    vm._pendingInAppReviewPrompt.value = true
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "confirmMultipleVoiceExpenses sync warning: ${e.message}")
                TelemetryHelper.recordNonFatal("confirmMultipleVoiceExpenses", e)
                showSyncSaveErrorSnackbar(e)
            } finally {
                vm.trackSyncEnd()
            }
        }
    }

    fun startReceiptBatchReview(receipts: List<com.example.util.ParsedReceiptData>) {
        if (receipts.isEmpty()) return
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        val categories = vm._allCategories.value
        val defaultPayers = vm.resolveDefaultPayerMembers()
        val sharedLabel = Localization.allMembersWord(lang)

        val queueItems = receipts.map { parsed ->
            val learnedCat = suggestCategoryForMerchant(parsed.title, parsed.merchantAfm)
            val matchedCat = learnedCat
                ?: categories.find { it.name.equals(parsed.suggestedCategoryName, ignoreCase = true) }
                ?: categories.find { it.name.contains(parsed.suggestedCategoryName, ignoreCase = true) }
                ?: categories.firstOrNull()
            val resolvedPayers = DefaultPayerHelper.buildEqualPayerFields(
                defaultPayers,
                parsed.amount.coerceAtLeast(0.0),
                fallbackLabel = ""
            )
            val isUnreadable = parsed.amount <= 0.0
            val defaultNote = if (parsed.isFromQr) {
                Localization.tr(lang, "AADE QR Receipt", "Απόδειξη QR ΑΑΔΕ")
            } else {
                Localization.tr(lang, "Scanned Receipt", "Σάρωση Απόδειξης")
            }
            val prefilled = Expense(
                id = 0L,
                title = parsed.title.trim(),
                amount = parsed.amount.coerceAtLeast(0.0),
                categoryId = matchedCat?.id ?: 0L,
                categoryName = matchedCat?.name ?: "",
                timestamp = parsed.timestamp,
                splitType = "ALL_FAMILY",
                memberIdsCsv = "",
                memberNamesDisplay = sharedLabel,
                note = defaultNote,
                payerMemberId = resolvedPayers.primaryId,
                payerMemberName = resolvedPayers.displayName,
                payerMemberIdsCsv = resolvedPayers.idsCsv,
                payerAmountsCsv = resolvedPayers.amountsCsv
            )
            OikoNomosViewModel.PendingReceiptQueueItem(
                itemKey = UUID.randomUUID().toString(),
                prefilledExpense = prefilled,
                merchantAfm = parsed.merchantAfm,
                isUnreadableAmount = isUnreadable,
                debugDiagnosticCode = parsed.debugDiagnosticCode
            )
        }

        vm.dismissReceiptScanDialog()
        vm._pendingReceiptQueue.value = queueItems
        val total = queueItems.size
        val first = queueItems.first()
        vm._receiptBatchProgress.value = OikoNomosViewModel.ReceiptBatchProgress(
            itemKey = first.itemKey,
            currentNumber = 1,
            totalCount = total,
            isUnreadableAmount = first.isUnreadableAmount,
            debugDiagnosticCode = first.debugDiagnosticCode
        )
        vm.openManualExpenseDialog(first.prefilledExpense)
    }

    private fun advanceReceiptBatchQueue() {
        val currentQueue = vm._pendingReceiptQueue.value
        if (currentQueue.size <= 1) {
            vm._pendingReceiptQueue.value = emptyList()
            vm._receiptBatchProgress.value = null
            vm._editingExpense.value = null
            vm._showManualExpenseDialog.value = false
            return
        }
        val remaining = currentQueue.drop(1)
        val total = vm._receiptBatchProgress.value?.totalCount ?: (remaining.size + 1)
        val nextNumber = (total - remaining.size + 1).coerceIn(1, total)
        val nextItem = remaining.first()
        vm._pendingReceiptQueue.value = remaining
        vm._receiptBatchProgress.value = OikoNomosViewModel.ReceiptBatchProgress(
            itemKey = nextItem.itemKey,
            currentNumber = nextNumber,
            totalCount = total,
            isUnreadableAmount = nextItem.isUnreadableAmount,
            debugDiagnosticCode = nextItem.debugDiagnosticCode
        )
        vm._editingExpense.value = nextItem.prefilledExpense
        vm._showManualExpenseDialog.value = true
    }

    fun skipCurrentBatchReceipt() {
        advanceReceiptBatchQueue()
    }

    fun cancelRemainingBatchReceipts() {
        vm._pendingReceiptQueue.value = emptyList()
        vm._receiptBatchProgress.value = null
        vm._editingExpense.value = null
        vm._showManualExpenseDialog.value = false
    }

    fun confirmPendingExpense() {
        val pending = vm._pendingParsedExpense.value ?: return
        confirmVoiceExpense(
            title = pending.title,
            amount = pending.amount,
            categoryId = pending.categoryId,
            categoryName = pending.categoryName,
            timestamp = pending.timestamp,
            splitType = pending.splitType,
            memberIds = pending.memberIds,
            memberNamesDisplay = pending.memberNamesDisplay,
            originalPrompt = pending.originalPrompt,
            payerMemberId = pending.payerMemberId,
            payerMemberName = pending.payerMemberName,
            payerMemberIdsCsv = pending.payerMemberIdsCsv,
            payerAmountsCsv = pending.payerAmountsCsv
        )
    }

    fun editPendingExpense() {
        val pending = vm._pendingParsedExpense.value ?: return
        vm._pendingParsedExpense.value = null
        val membersCount = pending.memberIds.size.coerceAtLeast(1)
        val prefilled = Expense(
            id = 0L,
            title = pending.title,
            amount = pending.amount,
            categoryId = pending.categoryId,
            categoryName = pending.categoryName,
            timestamp = pending.timestamp,
            splitType = pending.splitType,
            memberIdsCsv = pending.memberIds.joinToString(","),
            memberNamesDisplay = pending.memberNamesDisplay,
            splitAmountPerPerson = pending.amount / membersCount,
            originalVoicePrompt = pending.originalPrompt,
            note = pending.note,
            payerMemberId = pending.payerMemberId,
            payerMemberName = pending.payerMemberName,
            payerMemberIdsCsv = pending.payerMemberIdsCsv,
            payerAmountsCsv = pending.payerAmountsCsv
        )
        vm.openManualExpenseDialog(prefilled)
    }

    fun confirmVoiceExpense(
        title: String,
        amount: Double,
        categoryId: Long,
        categoryName: String,
        timestamp: Long,
        splitType: String,
        memberIds: List<Long>,
        memberNamesDisplay: String,
        originalPrompt: String,
        payerMemberId: Long = 0L,
        payerMemberName: String = "",
        payerMemberIdsCsv: String = "",
        payerAmountsCsv: String = ""
    ) {
        vm._pendingParsedExpense.value = null
        val user = vm._currentUser.value
        val householdId = vm.getOrEnsureHouseholdId(user)
        val cloudId = UUID.randomUUID().toString()
        val finalSplitMembersCount = if (memberIds.isNotEmpty()) memberIds.size else 1
        val resolvedPayers = resolveSafePayerFields(
            amount = amount,
            payerMemberId = payerMemberId,
            payerMemberName = payerMemberName,
            payerMemberIdsCsv = payerMemberIdsCsv,
            payerAmountsCsv = payerAmountsCsv
        )
        val finalPayerId = resolvedPayers.primaryId
        val finalPayerName = resolvedPayers.displayName
        val finalPayerIdsCsv = resolvedPayers.idsCsv
        val finalPayerAmountsCsv = resolvedPayers.amountsCsv

        val newExpense = Expense(
            cloudId = cloudId,
            title = title,
            amount = amount,
            categoryId = categoryId,
            categoryName = categoryName,
            timestamp = timestamp,
            splitType = splitType,
            memberIdsCsv = memberIds.joinToString(","),
            memberNamesDisplay = memberNamesDisplay,
            splitAmountPerPerson = amount / finalSplitMembersCount,
            originalVoicePrompt = originalPrompt,
            payerMemberId = finalPayerId,
            payerMemberName = finalPayerName,
            payerMemberIdsCsv = finalPayerIdsCsv,
            payerAmountsCsv = finalPayerAmountsCsv
        )

        val newCount = vm.prefs.getInt(vm.getMonthlyVoiceUsageKey(), 0) + 1
        vm.prefs.edit()
            .putInt(vm.getMonthlyVoiceUsageKey(), newCount)
            .putBoolean("has_entered_any_expense", true)
            .apply()
        vm._monthlyVoiceUsage.value = newCount
        vm._isInitialExpensesLoading.value = false

        learnCategoryForMerchant(title, categoryId, categoryName)

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                val insertedId = vm.repository.insertExpense(newExpense)
                val saved = newExpense.copy(id = insertedId, cloudId = cloudId)
                vm.pendingLocalExpenseIds[cloudId] = System.currentTimeMillis()
                vm._allExpenses.value = (listOf(saved) + vm._allExpenses.value).distinctBy { it.id }.sortedWith(
                    compareByDescending<Expense> { it.timestamp }.thenByDescending { it.id }
                )

                val creatorName = vm._userProfile.value?.displayName?.ifBlank { null }
                    ?: user?.displayName?.ifBlank { null }
                    ?: Localization.tr(vm._appLanguage.value, "Member", "Μέλος")
                val fbExpense = saved.toFirebaseExpense(householdId, user?.uid ?: "", creatorName)
                if (vm.isCloudSyncActive(householdId)) {
                    vm.firestoreSyncRepo.syncExpense(fbExpense)
                } else if (user != null && vm.isUserVerified(user)) {
                    vm.firestoreSyncRepo.syncUserExpense(user.uid, fbExpense)
                }

                val label = title.ifBlank { categoryName }
                vm.logHouseholdActivity(
                    actionType = "EXPENSE_ADDED",
                    targetType = "EXPENSE",
                    summaryEl = "Νέο έξοδο: $label",
                    summaryEn = "New expense: $label",
                    amount = amount,
                    householdIdOverride = householdId
                )
                val curSym = CurrencyFormatter.currentSymbol
                vm.showSnackbar(
                    Localization.trFormat(
                        vm._appLanguage.value,
                        "Added: %1\$s (%2\$s%3\$s)",
                        "Καταχωρήθηκε: %1\$s (%2\$s%3\$s)",
                        label,
                        String.format(Locale.US, "%.2f", amount),
                        curSym
                    )
                )
                if (InAppReviewManager.recordEntryLoggedAndCheckEligible(vm.getApplication())) {
                    vm._pendingInAppReviewPrompt.value = true
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "confirmVoiceExpense sync warning: ${e.message}")
                TelemetryHelper.recordNonFatal("confirmVoiceExpense", e)
                showSyncSaveErrorSnackbar()
            } finally {
                vm.trackSyncEnd()
            }
        }
    }

    fun saveExpense(
        id: Long = 0,
        title: String,
        amount: Double,
        categoryId: Long,
        categoryName: String,
        timestamp: Long,
        splitType: String,
        memberIds: List<Long>,
        memberNamesDisplay: String,
        note: String,
        payerMemberId: Long = 0L,
        payerMemberName: String = "",
        payerMemberIdsCsv: String = "",
        payerAmountsCsv: String = ""
    ) {
        // If editing an item from MultiVoiceExpensesReviewDialog, update that pending item in place
        val multiEditIdx = vm._editingMultiVoiceIndex.value
        if (id == 0L && multiEditIdx != null) {
            val currentList = vm._pendingMultipleVoiceExpenses.value
            if (multiEditIdx in currentList.indices) {
                val resolvedPayers = resolveSafePayerFields(
                    amount = amount,
                    payerMemberId = payerMemberId,
                    payerMemberName = payerMemberName,
                    payerMemberIdsCsv = payerMemberIdsCsv,
                    payerAmountsCsv = payerAmountsCsv
                )
                val existingItem = currentList[multiEditIdx]
                val splitCount = if (memberIds.isNotEmpty()) memberIds.size else 1
                val updatedItem = existingItem.copy(
                    title = title,
                    amount = amount,
                    categoryId = categoryId,
                    categoryName = categoryName,
                    timestamp = timestamp,
                    splitType = splitType,
                    memberIds = memberIds,
                    memberNamesDisplay = memberNamesDisplay,
                    memberIdsCsv = memberIds.joinToString(","),
                    splitAmountPerPerson = amount / splitCount,
                    note = note,
                    payerMemberId = resolvedPayers.primaryId,
                    payerMemberName = resolvedPayers.displayName,
                    payerMemberIdsCsv = resolvedPayers.idsCsv,
                    payerAmountsCsv = resolvedPayers.amountsCsv
                )
                vm._pendingMultipleVoiceExpenses.value = currentList.toMutableList().apply {
                    this[multiEditIdx] = updatedItem
                }
            }
            vm._editingMultiVoiceIndex.value = null
            vm._editingExpense.value = null
            vm._showManualExpenseDialog.value = false
            return
        }

        val existing = if (id > 0L) vm._allExpenses.value.find { it.id == id } else null
        val user = vm._currentUser.value
        val householdId = vm.getOrEnsureHouseholdId(user)
        val cloudId = existing?.cloudId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val finalSplitCount = if (memberIds.isNotEmpty()) memberIds.size else 1
        val resolvedPayers = resolveSafePayerFields(
            amount = amount,
            payerMemberId = payerMemberId,
            payerMemberName = payerMemberName,
            payerMemberIdsCsv = payerMemberIdsCsv,
            payerAmountsCsv = payerAmountsCsv
        )
        val finalPayerId = resolvedPayers.primaryId
        val finalPayerName = resolvedPayers.displayName
        val finalPayerIdsCsv = resolvedPayers.idsCsv
        val finalPayerAmountsCsv = resolvedPayers.amountsCsv

        val effectiveSplitType = if (existing?.isSettlement == true) SPLIT_SETTLEMENT else splitType
        val targetExpense = Expense(
            id = id,
            cloudId = cloudId,
            title = title,
            amount = amount,
            categoryId = categoryId,
            categoryName = categoryName,
            timestamp = timestamp,
            splitType = effectiveSplitType,
            memberIdsCsv = memberIds.joinToString(","),
            memberNamesDisplay = memberNamesDisplay,
            splitAmountPerPerson = amount / finalSplitCount,
            originalVoicePrompt = existing?.originalVoicePrompt ?: "",
            note = note,
            payerMemberId = finalPayerId,
            payerMemberName = finalPayerName,
            payerMemberIdsCsv = finalPayerIdsCsv,
            payerAmountsCsv = finalPayerAmountsCsv
        )

        val currentBatchReceipt = vm._pendingReceiptQueue.value.firstOrNull()
        vm.prefs.edit().putBoolean("has_entered_any_expense", true).apply()
        vm._isInitialExpensesLoading.value = false
        learnCategoryForMerchant(
            merchantOrText = title,
            categoryId = categoryId,
            categoryName = categoryName,
            merchantAfm = currentBatchReceipt?.merchantAfm.orEmpty()
        )
        pendingBankMerchantForLearning?.let { rawMerchant ->
            if (!rawMerchant.equals(title.trim(), ignoreCase = true)) {
                learnCategoryForMerchant(rawMerchant, categoryId, categoryName)
            }
        }
        pendingBankMerchantForLearning = null
        if (currentBatchReceipt != null) {
            advanceReceiptBatchQueue()
        } else {
            vm.dismissManualExpenseDialog()
        }

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                val savedId = if (id == 0L) {
                    vm.repository.insertExpense(targetExpense)
                } else {
                    vm.repository.saveOrUpdateExpense(targetExpense)
                }
                val saved = targetExpense.copy(id = savedId, cloudId = cloudId)
                vm.pendingLocalExpenseIds[cloudId] = System.currentTimeMillis()
                vm._allExpenses.value = (listOf(saved) + vm._allExpenses.value.filter { it.id != saved.id && it.cloudId != cloudId })
                    .sortedWith(compareByDescending<Expense> { it.timestamp }.thenByDescending { it.id })

                if (existing != null && kotlin.math.abs(amount - existing.amount) >= 0.005) {
                    vm.adjustLinkedGoalForExpenseDelta(cloudId, amount - existing.amount)
                }

                val creatorName = vm._userProfile.value?.displayName?.ifBlank { null }
                    ?: user?.displayName?.ifBlank { null }
                    ?: Localization.tr(vm._appLanguage.value, "Member", "Μέλος")
                val (effectiveCreatorUid, effectiveCreatorName) = if (id > 0L) {
                    resolveExistingExpenseCreator(cloudId, user?.uid ?: "", creatorName)
                } else {
                    (user?.uid ?: "") to creatorName
                }
                val fbExpense = saved.toFirebaseExpense(householdId, effectiveCreatorUid, effectiveCreatorName)
                if (vm.isCloudSyncActive(householdId)) {
                    vm.firestoreSyncRepo.syncExpense(fbExpense)
                } else if (user != null && vm.isUserVerified(user)) {
                    vm.firestoreSyncRepo.syncUserExpense(user.uid, fbExpense)
                }

                val label = title.ifBlank { categoryName }
                vm.logHouseholdActivity(
                    actionType = if (id == 0L) "EXPENSE_ADDED" else "EXPENSE_UPDATED",
                    targetType = "EXPENSE",
                    summaryEl = if (id == 0L) "Νέο έξοδο: $label" else "Ενημέρωση εξόδου: $label",
                    summaryEn = if (id == 0L) "New expense: $label" else "Updated expense: $label",
                    amount = amount,
                    householdIdOverride = householdId
                )
                val lang = Localization.Language.fromCode(vm._appLanguage.value)
                vm.showSnackbar(
                    if (id == 0L) {
                        Localization.trFormat(lang, "Expense \"%1\$s\" added!", "Το έξοδο «%1\$s» καταχωρήθηκε!", label)
                    } else {
                        Localization.trFormat(lang, "Expense \"%1\$s\" updated!", "Το έξοδο «%1\$s» ενημερώθηκε!", label)
                    }
                )
                if (id == 0L && InAppReviewManager.recordEntryLoggedAndCheckEligible(vm.getApplication())) {
                    vm._pendingInAppReviewPrompt.value = true
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "saveExpense sync warning: ${e.message}")
                TelemetryHelper.recordNonFatal("saveExpense", e)
                showSyncSaveErrorSnackbar()
            } finally {
                vm.trackSyncEnd()
            }
        }
    }

    fun deleteExpense(expense: Expense) {
        val user = vm._currentUser.value
        val householdId = vm._currentHousehold.value?.id.orEmpty()
        val resolvedCloudId = expense.cloudId.ifBlank { "exp_${expense.id}" }

        vm._allExpenses.value = vm._allExpenses.value.filter { it.id != expense.id && it.cloudId != resolvedCloudId }
        vm.pendingLocalExpenseIds.remove(resolvedCloudId)
        vm.adjustLinkedGoalForExpenseDelta(resolvedCloudId, -expense.amount)

        startUndoCountdown(
            PendingUndoDeletion(
                title = expense.title.ifBlank { expense.categoryName },
                amount = expense.amount,
                isIncome = false,
                deletedExpense = expense.copy(cloudId = resolvedCloudId),
                remainingSeconds = 5
            )
        )

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                vm.repository.deleteExpenseById(expense.id)
                if (vm.isCloudSyncActive(householdId)) {
                    vm.firestoreSyncRepo.deleteExpense(householdId, resolvedCloudId)
                }
                if (user != null && vm.isUserVerified(user)) {
                    vm.firestoreSyncRepo.deleteUserExpense(user.uid, resolvedCloudId)
                }
                val label = expense.title.ifBlank { expense.categoryName }
                vm.logHouseholdActivity(
                    actionType = "EXPENSE_DELETED",
                    targetType = "EXPENSE",
                    summaryEl = "Διαγραφή εξόδου: $label",
                    summaryEn = "Deleted expense: $label",
                    amount = expense.amount,
                    householdIdOverride = householdId
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "deleteExpense error: ${e.message}")
                TelemetryHelper.recordNonFatal("deleteExpense", e)
                showSyncSaveErrorSnackbar()
            } finally {
                vm.trackSyncEnd()
            }
        }
    }

    fun saveIncome(
        id: Long = 0,
        title: String,
        amount: Double,
        memberId: Long,
        memberName: String,
        category: String,
        timestamp: Long,
        note: String,
        linkedExpenseCategoryId: String = "",
        linkedExpenseCategoryName: String = ""
    ) {
        val existing = if (id > 0L) vm._allIncomes.value.find { it.id == id } else null
        val user = vm._currentUser.value
        val householdId = vm.getOrEnsureHouseholdId(user)
        val cloudId = existing?.cloudId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val resolvedDefaultPayer = vm.resolveDefaultPayerMember()
        val finalMemberId = if (memberId > 0L) memberId else (resolvedDefaultPayer?.id ?: 0L)
        val finalMemberName = memberName.ifBlank { resolvedDefaultPayer?.name ?: Localization.tr(vm._appLanguage.value, "All", "Όλοι") }
        val cleanLinkedCategoryId = linkedExpenseCategoryId.trim().take(64)
        val cleanLinkedCategoryName = linkedExpenseCategoryName.trim().take(120)

        val targetIncome = Income(
            id = id,
            cloudId = cloudId,
            title = title,
            amount = amount,
            memberId = finalMemberId,
            memberName = finalMemberName,
            category = category,
            timestamp = timestamp,
            note = note,
            linkedExpenseCategoryId = cleanLinkedCategoryId,
            linkedExpenseCategoryName = cleanLinkedCategoryName
        )
        vm.dismissManualIncomeDialog()

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                val savedId = if (id == 0L) {
                    vm.repository.insertIncome(targetIncome)
                } else {
                    vm.repository.updateIncome(targetIncome)
                    id
                }
                val saved = targetIncome.copy(id = savedId, cloudId = cloudId)
                vm.pendingLocalIncomeIds[cloudId] = System.currentTimeMillis()
                vm._allIncomes.value = (listOf(saved) + vm._allIncomes.value.filter { it.id != saved.id && it.cloudId != cloudId })
                    .sortedWith(compareByDescending<Income> { it.timestamp }.thenByDescending { it.id })

                val creatorName = vm._userProfile.value?.displayName?.ifBlank { null }
                    ?: user?.displayName?.ifBlank { null }
                    ?: Localization.tr(vm._appLanguage.value, "Member", "Μέλος")
                val (effectiveCreatorUid, effectiveCreatorName) = if (id > 0L) {
                    resolveExistingIncomeCreator(cloudId, user?.uid ?: "", creatorName)
                } else {
                    (user?.uid ?: "") to creatorName
                }
                val fbIncome = FirebaseIncome(
                    id = cloudId,
                    householdId = householdId,
                    title = title,
                    amount = amount,
                    memberId = finalMemberId,
                    memberName = finalMemberName,
                    category = category,
                    timestamp = timestamp,
                    note = note,
                    linkedExpenseCategoryId = cleanLinkedCategoryId,
                    linkedExpenseCategoryName = cleanLinkedCategoryName,
                    createdByUid = effectiveCreatorUid,
                    createdByName = effectiveCreatorName
                )
                if (vm.isCloudSyncActive(householdId)) {
                    vm.firestoreSyncRepo.syncIncome(fbIncome)
                } else if (user != null && vm.isUserVerified(user)) {
                    vm.firestoreSyncRepo.syncUserIncome(user.uid, fbIncome)
                }

                val label = title.ifBlank { category }
                vm.logHouseholdActivity(
                    actionType = if (id == 0L) "INCOME_ADDED" else "INCOME_UPDATED",
                    targetType = "INCOME",
                    summaryEl = if (id == 0L) "Νέο έσοδο: $label" else "Ενημέρωση εσόδου: $label",
                    summaryEn = if (id == 0L) "New income: $label" else "Updated income: $label",
                    amount = amount,
                    householdIdOverride = householdId
                )
                val lang = Localization.Language.fromCode(vm._appLanguage.value)
                vm.showSnackbar(
                    if (id == 0L) {
                        Localization.trFormat(lang, "Income \"%1\$s\" added!", "Το έσοδο «%1\$s» καταχωρήθηκε!", label)
                    } else {
                        Localization.trFormat(lang, "Income \"%1\$s\" updated!", "Το έσοδο «%1\$s» ενημερώθηκε!", label)
                    }
                )
                if (id == 0L && InAppReviewManager.recordEntryLoggedAndCheckEligible(vm.getApplication())) {
                    vm._pendingInAppReviewPrompt.value = true
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "saveIncome error: ${e.message}")
                TelemetryHelper.recordNonFatal("saveIncome", e)
                showSyncSaveErrorSnackbar()
            } finally {
                vm.trackSyncEnd()
            }
        }
    }

    fun deleteIncome(income: Income) {
        val user = vm._currentUser.value
        val householdId = vm._currentHousehold.value?.id.orEmpty()
        val resolvedCloudId = income.cloudId.ifBlank { "inc_${income.id}" }

        vm._allIncomes.value = vm._allIncomes.value.filter { it.id != income.id && it.cloudId != resolvedCloudId }
        vm.pendingLocalIncomeIds.remove(resolvedCloudId)

        startUndoCountdown(
            PendingUndoDeletion(
                title = income.title.ifBlank { income.category },
                amount = income.amount,
                isIncome = true,
                deletedIncome = income.copy(cloudId = resolvedCloudId),
                remainingSeconds = 5
            )
        )

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                vm.repository.deleteIncomeById(income.id)
                if (vm.isCloudSyncActive(householdId)) {
                    vm.firestoreSyncRepo.deleteIncome(householdId, resolvedCloudId)
                }
                if (user != null && vm.isUserVerified(user)) {
                    vm.firestoreSyncRepo.deleteUserIncome(user.uid, resolvedCloudId)
                }
                val label = income.title.ifBlank { income.category }
                vm.logHouseholdActivity(
                    actionType = "INCOME_DELETED",
                    targetType = "INCOME",
                    summaryEl = "Διαγραφή εσόδου: $label",
                    summaryEn = "Deleted income: $label",
                    amount = income.amount,
                    householdIdOverride = householdId
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "deleteIncome error: ${e.message}")
                TelemetryHelper.recordNonFatal("deleteIncome", e)
                showSyncSaveErrorSnackbar()
            } finally {
                vm.trackSyncEnd()
            }
        }
    }

    // 1.2: 5-second Undo Banner Countdown & Restore
    private fun startUndoCountdown(pending: PendingUndoDeletion) {
        vm.undoCountdownJob?.cancel()
        vm._pendingUndoDeletion.value = pending
        vm.undoCountdownJob = vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            for (sec in 4 downTo 1) {
                delay(1000L)
                val cur = vm._pendingUndoDeletion.value ?: return@launch
                if (cur.createdAt != pending.createdAt) return@launch
                vm._pendingUndoDeletion.value = cur.copy(remainingSeconds = sec)
            }
            delay(1000L)
            val cur = vm._pendingUndoDeletion.value
            if (cur?.createdAt == pending.createdAt) {
                vm._pendingUndoDeletion.value = null
            }
        }
    }

    fun dismissUndoDeletion() {
        vm.undoCountdownJob?.cancel()
        vm._pendingUndoDeletion.value = null
    }

    fun undoPendingDeletion() {
        vm.undoCountdownJob?.cancel()
        val pending = vm._pendingUndoDeletion.value ?: return
        vm._pendingUndoDeletion.value = null

        val user = vm._currentUser.value
        val householdId = vm.getOrEnsureHouseholdId(user)
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        val creatorName = vm._userProfile.value?.displayName?.ifBlank { null }
            ?: user?.displayName?.ifBlank { null }
            ?: Localization.tr(lang, "Member", "Μέλος")

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                if (!pending.isIncome && pending.deletedExpense != null) {
                    val exp = pending.deletedExpense
                    val docId = exp.cloudId.ifBlank { UUID.randomUUID().toString() }
                    val newId = vm.repository.insertExpense(exp.copy(id = 0L, cloudId = docId))
                    val restored = exp.copy(id = newId, cloudId = docId)
                    vm.pendingLocalExpenseIds[docId] = System.currentTimeMillis()
                    vm._allExpenses.value = (listOf(restored) + vm._allExpenses.value.filter { it.id != restored.id && it.cloudId != docId })
                        .sortedWith(compareByDescending<Expense> { it.timestamp }.thenByDescending { it.id })
                    vm.adjustLinkedGoalForExpenseDelta(docId, restored.amount)

                    val fbExpense = restored.toFirebaseExpense(householdId, user?.uid ?: "", creatorName)
                    if (vm.isCloudSyncActive(householdId)) {
                        vm.firestoreSyncRepo.syncExpense(fbExpense)
                    } else if (user != null && vm.isUserVerified(user)) vm.firestoreSyncRepo.syncUserExpense(user.uid, fbExpense)

                    vm.logHouseholdActivity(
                        actionType = "EXPENSE_RESTORED",
                        targetType = "EXPENSE",
                        summaryEl = "Επαναφορά εξόδου: ${pending.title}",
                        summaryEn = "Restored expense: ${pending.title}",
                        amount = exp.amount,
                        householdIdOverride = householdId
                    )
                } else if (pending.isIncome && pending.deletedIncome != null) {
                    val inc = pending.deletedIncome
                    val docId = inc.cloudId.ifBlank { UUID.randomUUID().toString() }
                    val newId = vm.repository.insertIncome(inc.copy(id = 0L, cloudId = docId))
                    val restored = inc.copy(id = newId, cloudId = docId)
                    vm.pendingLocalIncomeIds[docId] = System.currentTimeMillis()
                    vm._allIncomes.value = (listOf(restored) + vm._allIncomes.value.filter { it.id != restored.id && it.cloudId != docId })
                        .sortedWith(compareByDescending<Income> { it.timestamp }.thenByDescending { it.id })

                    val fbIncome = FirebaseIncome(
                        id = docId,
                        householdId = householdId,
                        title = restored.title,
                        amount = restored.amount,
                        memberId = restored.memberId,
                        memberName = restored.memberName,
                        category = restored.category,
                        timestamp = restored.timestamp,
                        note = restored.note,
                        linkedExpenseCategoryId = restored.linkedExpenseCategoryId,
                        linkedExpenseCategoryName = restored.linkedExpenseCategoryName,
                        createdByUid = user?.uid ?: "",
                        createdByName = creatorName
                    )
                    if (vm.isCloudSyncActive(householdId)) {
                        vm.firestoreSyncRepo.syncIncome(fbIncome)
                    } else if (user != null && vm.isUserVerified(user)) vm.firestoreSyncRepo.syncUserIncome(user.uid, fbIncome)

                    vm.logHouseholdActivity(
                        actionType = "INCOME_RESTORED",
                        targetType = "INCOME",
                        summaryEl = "Επαναφορά εσόδου: ${pending.title}",
                        summaryEn = "Restored income: ${pending.title}",
                        amount = inc.amount,
                        householdIdOverride = householdId
                    )
                }
                vm.showSnackbar(
                    Localization.trFormat(lang, "Restored: %1\$s", "Επαναφέρθηκε: %1\$s", pending.title)
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "undoPendingDeletion error: ${e.message}")
                TelemetryHelper.recordNonFatal("undoPendingDeletion", e)
                showSyncSaveErrorSnackbar()
            } finally {
                vm.trackSyncEnd()
            }
        }
    }

    // 1.3: Instant Settle-Up Transfer Recording
    fun recordSettlementTransfer(
        fromMember: FamilyMember,
        toMember: FamilyMember,
        amount: Double,
        targetPeriodTimestamp: Long
    ) {
        if (amount <= 0.0) return
        val user = vm._currentUser.value
        val householdId = vm.getOrEnsureHouseholdId(user)
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        val categories = vm._allCategories.value
        val otherCat = categories.find {
            it.name.contains("Χρωστούμενα", ignoreCase = true) ||
                it.name.contains("Εξόφληση", ignoreCase = true) ||
                it.iconKey == "debt"
        } ?: categories.find {
            it.name.contains("Άλλο", ignoreCase = true) || it.iconKey == "other"
        } ?: categories.lastOrNull()

        val cloudId = UUID.randomUUID().toString()
        val settlementTitle = Localization.trFormat(
            lang,
            "Settlement: %1\$s → %2\$s",
            "Εξόφληση: %1\$s → %2\$s",
            fromMember.name,
            toMember.name
        )
        val settlementNote = Localization.tr(lang, "Debt settlement transfer", "Εξόφληση οφειλής")
        val payerCsv = "${fromMember.id}:${String.format(Locale.US, "%.2f", amount)}"

        val settlementExpense = Expense(
            cloudId = cloudId,
            title = settlementTitle,
            amount = amount,
            categoryId = otherCat?.id ?: 7L,
            categoryName = otherCat?.name ?: Localization.tr(lang, "Other", "Άλλο"),
            timestamp = targetPeriodTimestamp,
            splitType = SPLIT_SETTLEMENT,
            memberIdsCsv = "${toMember.id}",
            memberNamesDisplay = toMember.name,
            splitAmountPerPerson = amount,
            note = settlementNote,
            payerMemberId = fromMember.id,
            payerMemberName = fromMember.name,
            payerMemberIdsCsv = "${fromMember.id}",
            payerAmountsCsv = payerCsv
        )

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                val insertedId = vm.repository.insertExpense(settlementExpense)
                val saved = settlementExpense.copy(id = insertedId, cloudId = cloudId)
                vm.pendingLocalExpenseIds[cloudId] = System.currentTimeMillis()
                vm._allExpenses.value = (listOf(saved) + vm._allExpenses.value)
                    .sortedWith(compareByDescending<Expense> { it.timestamp }.thenByDescending { it.id })

                val creatorName = vm._userProfile.value?.displayName?.ifBlank { null }
                    ?: user?.displayName?.ifBlank { null }
                    ?: Localization.tr(lang, "Member", "Μέλος")
                val fbExpense = saved.toFirebaseExpense(householdId, user?.uid ?: "", creatorName)
                if (vm.isCloudSyncActive(householdId)) vm.firestoreSyncRepo.syncExpense(fbExpense)
                else if (user != null && vm.isUserVerified(user)) vm.firestoreSyncRepo.syncUserExpense(user.uid, fbExpense)

                vm.logHouseholdActivity(
                    actionType = "SETTLED",
                    targetType = "SETTLEMENT",
                    summaryEl = "Εξόφληση: ${fromMember.name} → ${toMember.name}",
                    summaryEn = "Settled: ${fromMember.name} → ${toMember.name}",
                    amount = amount,
                    householdIdOverride = householdId
                )
                val curSym = CurrencyFormatter.currentSymbol
                vm.showSnackbar(
                    Localization.trFormat(
                        lang,
                        "Settled %1\$s%2\$s (%3\$s → %4\$s)",
                        "Καταχωρήθηκε εξόφληση %1\$s%2\$s (%3\$s → %4\$s)",
                        String.format(Locale.US, "%.2f", amount),
                        curSym,
                        fromMember.name,
                        toMember.name
                    )
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "recordSettlementTransfer error: ${e.message}")
                TelemetryHelper.recordNonFatal("recordSettlementTransfer", e)
                showSyncSaveErrorSnackbar()
            } finally {
                vm.trackSyncEnd()
            }
        }
    }

    fun duplicateExpenseToday(expense: Expense) {
        val user = vm._currentUser.value
        val householdId = vm.getOrEnsureHouseholdId(user)
        val cloudId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val cloned = expense.copy(
            id = 0L,
            cloudId = cloudId,
            timestamp = now
        )

        vm.prefs.edit().putBoolean("has_entered_any_expense", true).apply()
        vm._isInitialExpensesLoading.value = false

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                val insertedId = vm.repository.insertExpense(cloned)
                val saved = cloned.copy(id = insertedId, cloudId = cloudId)
                vm.pendingLocalExpenseIds[cloudId] = System.currentTimeMillis()
                vm._allExpenses.value = (listOf(saved) + vm._allExpenses.value)
                    .distinctBy { it.id }
                    .sortedWith(compareByDescending<Expense> { it.timestamp }.thenByDescending { it.id })

                val creatorName = vm._userProfile.value?.displayName?.ifBlank { null }
                    ?: user?.displayName?.ifBlank { null }
                    ?: Localization.tr(vm._appLanguage.value, "Member", "Μέλος")
                val fbExpense = saved.toFirebaseExpense(householdId, user?.uid ?: "", creatorName)
                if (vm.isCloudSyncActive(householdId)) {
                    vm.firestoreSyncRepo.syncExpense(fbExpense)
                } else if (user != null && vm.isUserVerified(user)) {
                    vm.firestoreSyncRepo.syncUserExpense(user.uid, fbExpense)
                }

                val label = saved.title.ifBlank { saved.categoryName }
                vm.logHouseholdActivity(
                    actionType = "EXPENSE_ADDED",
                    targetType = "EXPENSE",
                    summaryEl = "Επανάληψη εξόδου: $label",
                    summaryEn = "Repeated expense: $label",
                    amount = saved.amount,
                    householdIdOverride = householdId
                )
                val curSym = CurrencyFormatter.currentSymbol
                vm.showSnackbar(
                    Localization.trFormat(
                        vm._appLanguage.value,
                        "Repeated today: %1\$s (%2\$s%3\$s)",
                        "Επαναλήφθηκε σήμερα: %1\$s (%2\$s%3\$s)",
                        label,
                        String.format(Locale.US, "%.2f", saved.amount),
                        curSym
                    )
                )
                if (InAppReviewManager.recordEntryLoggedAndCheckEligible(vm.getApplication())) {
                    vm._pendingInAppReviewPrompt.value = true
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "duplicateExpenseToday error: ${e.message}")
                TelemetryHelper.recordNonFatal("duplicateExpenseToday", e)
                showSyncSaveErrorSnackbar()
            } finally {
                vm.trackSyncEnd()
            }
        }
    }

    fun bulkUpdateExpenseCategory(expenseIds: Set<Long>, targetCategory: ExpenseCategory) {
        if (expenseIds.isEmpty()) return
        val targets = vm._allExpenses.value.filter { expenseIds.contains(it.id) }
        if (targets.isEmpty()) return
        val user = vm._currentUser.value
        val householdId = vm.getOrEnsureHouseholdId(user)
        val lang = Localization.Language.fromCode(vm._appLanguage.value)
        val creatorName = vm._userProfile.value?.displayName?.ifBlank { null }
            ?: user?.displayName?.ifBlank { null }
            ?: Localization.tr(lang, "Member", "Μέλος")

        val updatedMap = targets.associate { exp ->
            val cloudId = exp.cloudId.ifBlank { UUID.randomUUID().toString() }
            exp.id to exp.copy(
                cloudId = cloudId,
                categoryId = targetCategory.id,
                categoryName = targetCategory.name
            )
        }

        val nowMs = System.currentTimeMillis()
        updatedMap.values.forEach { vm.pendingLocalExpenseIds[it.cloudId] = nowMs }
        vm._allExpenses.value = vm._allExpenses.value.map { updatedMap[it.id] ?: it }

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                val updatedList = updatedMap.values.toList()
                updatedList.forEach { updated ->
                    vm.repository.saveOrUpdateExpense(updated)
                }
                val fbExpenses = updatedList.map { exp ->
                    val (effectiveCreatorUid, effectiveCreatorName) =
                        resolveExistingExpenseCreator(exp.cloudId, user?.uid ?: "", creatorName)
                    exp.toFirebaseExpense(householdId, effectiveCreatorUid, effectiveCreatorName)
                }
                if (vm.isCloudSyncActive(householdId)) {
                    vm.firestoreSyncRepo.syncExpensesBatch(householdId, fbExpenses)
                } else if (user != null && vm.isUserVerified(user)) {
                    vm.firestoreSyncRepo.syncUserExpensesBatch(user.uid, fbExpenses)
                }
                vm.logHouseholdActivity(
                    actionType = "EXPENSE_UPDATED",
                    targetType = "EXPENSE",
                    summaryEl = "Μαζική αλλαγή κατηγορίας (${updatedMap.size}) → ${targetCategory.name}",
                    summaryEn = "Bulk category update (${updatedMap.size}) → ${targetCategory.name}",
                    amount = updatedMap.values.sumOf { it.amount },
                    householdIdOverride = householdId
                )
                vm.showSnackbar(
                    Localization.trFormat(
                        lang,
                        "Updated category for %1\$d expenses",
                        "Η κατηγορία ενημερώθηκε για %1\$d έξοδα",
                        updatedMap.size
                    )
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "bulkUpdateExpenseCategory error: ${e.message}")
                TelemetryHelper.recordNonFatal("bulkUpdateExpenseCategory", e)
                showSyncSaveErrorSnackbar()
            } finally {
                vm.trackSyncEnd()
            }
        }
    }

    fun bulkDeleteTransactions(expenseIds: Set<Long>, incomeIds: Set<Long>) {
        if (expenseIds.isEmpty() && incomeIds.isEmpty()) return
        val expensesToDelete = if (expenseIds.isEmpty()) {
            emptyList()
        } else {
            vm._allExpenses.value.filter { expenseIds.contains(it.id) }
        }
        val incomesToDelete = if (incomeIds.isEmpty()) {
            emptyList()
        } else {
            vm._allIncomes.value.filter { incomeIds.contains(it.id) }
        }
        val totalDeleted = expensesToDelete.size + incomesToDelete.size
        if (totalDeleted == 0) return

        val user = vm._currentUser.value
        val householdId = vm._currentHousehold.value?.id.orEmpty()
        val lang = Localization.Language.fromCode(vm._appLanguage.value)

        val expCloudIds = expensesToDelete.map { it.cloudId.ifBlank { "exp_${it.id}" } }.toSet()
        val expIdSet = expensesToDelete.map { it.id }.toSet()
        val incCloudIds = incomesToDelete.map { it.cloudId.ifBlank { "inc_${it.id}" } }.toSet()
        val incIdSet = incomesToDelete.map { it.id }.toSet()

        if (expensesToDelete.isNotEmpty()) {
            vm._allExpenses.value = vm._allExpenses.value.filter { exp ->
                val resolvedCloudId = exp.cloudId.ifBlank { "exp_${exp.id}" }
                !expIdSet.contains(exp.id) && !expCloudIds.contains(resolvedCloudId)
            }
            expensesToDelete.forEach { exp ->
                val resolvedCloudId = exp.cloudId.ifBlank { "exp_${exp.id}" }
                vm.pendingLocalExpenseIds.remove(resolvedCloudId)
                vm.adjustLinkedGoalForExpenseDelta(resolvedCloudId, -exp.amount)
            }
        }
        if (incomesToDelete.isNotEmpty()) {
            vm._allIncomes.value = vm._allIncomes.value.filter { inc ->
                val resolvedCloudId = inc.cloudId.ifBlank { "inc_${inc.id}" }
                !incIdSet.contains(inc.id) && !incCloudIds.contains(resolvedCloudId)
            }
            incomesToDelete.forEach { inc ->
                val resolvedCloudId = inc.cloudId.ifBlank { "inc_${inc.id}" }
                vm.pendingLocalIncomeIds.remove(resolvedCloudId)
            }
        }

        vm.viewModelScope.launch(vm.coroutineExceptionHandler) {
            vm.trackSyncStart()
            try {
                expensesToDelete.forEach { exp ->
                    val resolvedCloudId = exp.cloudId.ifBlank { "exp_${exp.id}" }
                    vm.repository.deleteExpenseById(exp.id)
                    if (vm.isCloudSyncActive(householdId)) {
                        vm.firestoreSyncRepo.deleteExpense(householdId, resolvedCloudId)
                    }
                    if (user != null && vm.isUserVerified(user)) {
                        vm.firestoreSyncRepo.deleteUserExpense(user.uid, resolvedCloudId)
                    }
                }

                incomesToDelete.forEach { inc ->
                    val resolvedCloudId = inc.cloudId.ifBlank { "inc_${inc.id}" }
                    vm.repository.deleteIncomeById(inc.id)
                    if (vm.isCloudSyncActive(householdId)) {
                        vm.firestoreSyncRepo.deleteIncome(householdId, resolvedCloudId)
                    }
                    if (user != null && vm.isUserVerified(user)) {
                        vm.firestoreSyncRepo.deleteUserIncome(user.uid, resolvedCloudId)
                    }
                }

                val totalAmount = expensesToDelete.sumOf { it.amount } + incomesToDelete.sumOf { it.amount }
                vm.logHouseholdActivity(
                    actionType = if (expensesToDelete.isNotEmpty()) "EXPENSE_DELETED" else "INCOME_DELETED",
                    targetType = if (expensesToDelete.isNotEmpty()) "EXPENSE" else "INCOME",
                    summaryEl = "Μαζική διαγραφή ($totalDeleted)",
                    summaryEn = "Bulk delete ($totalDeleted)",
                    amount = totalAmount,
                    householdIdOverride = householdId
                )
                vm.showSnackbar(
                    Localization.trFormat(
                        lang,
                        "Deleted %1\$d items",
                        "Διαγράφηκαν %1\$d καταχωρήσεις",
                        totalDeleted
                    )
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(tag, "bulkDeleteTransactions error: ${e.message}")
                TelemetryHelper.recordNonFatal("bulkDeleteTransactions", e)
                showSyncSaveErrorSnackbar()
            } finally {
                vm.trackSyncEnd()
            }
        }
    }
}
