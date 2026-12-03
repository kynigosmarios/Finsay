<!-- review-commit: c4949fcf9492f9e397e2b3a982a63e94cb8ded16 -->
# Finsay quality review

**Commit:** `c4949fcf9492f9e397e2b3a982a63e94cb8ded16`
**Scope:** the whole repository, excluding `.ai-review/`, `review-*.md` and `mobile-review-*`. The only code module is `:app`.
**Inspected:** `AppDatabase.kt`, `ExpenseDao.kt`, `ExpenseRepository.kt`, `StartupSafety.kt`, `RecurringExpenseAutoProcessor.kt`, `RecurringScheduleHelper.kt`, `SettleUpCalculator.kt`, `TelemetryHelper.kt`, the reminder and boot code, the save-expense and sync paths, `ManualExpenseDialog.kt`, `libs.versions.toml`, `proguard-rules.pro` and `AndroidManifest.xml`.
**Checks:** I read source and searched it. I ran no build, test, emulator, profiler or network command. I used reports 00 to 04 only as navigation aids.
**Limits:** Live Firebase, Play Console, CI and device behavior are outside this repository. I did not check Firestore SDK behavior. I mark SDK-dependent claims as Inferred.

**Result:** No Critical or High finding is supported. There are five Medium and three Low findings.

## 1. Findings

### QUA-001 Medium (confidence Medium): a rejected cloud write drops the expense without any message
- **Verified:** `saveExpense` inserts the row in Room, then calls `syncExpense` (`OikoNomosTransactionDelegate.kt:472-491`; `FirestoreTransactionsDelegate.kt:139-150`).
- **Verified:** On failure, the `catch` only calls `Log.w` (`OikoNomosTransactionDelegate.kt:523-525`). The snackbar comes after the sync call, so the user sees no error.
- **Verified:** The pending-ID map is in memory only. It expires after 300 s (`StartupSafety.kt:179-194`). The next snapshot then replaces Room and the list without that row (`OikoNomosSyncDelegate.kt:855-871`).
- **Condition:** Firestore rejects the write. An example is a member whose access was removed.
- **Impact (Inferred for the SDK rollback):** The dialog closes and the expense disappears within minutes. This affects Settle-Up totals.
- **Smallest fix:** Show an error when the sync call throws. Keep the row visible as "not synced" until the write is confirmed.
- **Validation:** Use a fake repository that throws `PERMISSION_DENIED`. Expect an error message and a visible unsynced row.
- **Related:** ARC-006 covers offline confirmation. This finding covers failure.

### QUA-002 Medium (confidence Medium): one listener error ends sync with no retry and no status change
- **Verified:** `observeExpenses` ends with `.catch { Log.w(...) }` (`FirestoreTransactionsDelegate.kt:96-98`). The collectors use the same pattern (`OikoNomosSyncDelegate.kt:349,378,389`).
- **Verified:** A search found no `retry`, `retryWhen` or backoff in `app/src/main`.
- **Verified:** The sync status uses only network state, manual sync and the in-flight counter (`OikoNomosViewModel.kt:201-212`).
- **Condition:** A snapshot listener fails once. An example is `PERMISSION_DENIED` during a join race.
- **Impact (Inferred: a failed `catch` completes the flow):** The household list stops updating until restart. The UI still shows "synced".
- **Smallest fix:** Add `retryWhen` with exponential backoff. Set an error status when retries stop.
- **Validation:** Use a fake flow that throws once, then emits. Expect the data to update.

### QUA-003 Medium (confidence Medium): two household members can overwrite each other's recurring items
- **Verified:** The recurring ID is a local `autoGenerate` key (`RecurringExpense.kt:8-9`). The app writes it as the shared Firestore document ID (`OikoNomosRecurringGoalsDelegate.kt:866,998`; `FirestoreStructureDelegate.kt:698-702`).
- **Verified:** The generated expense ID is `rec_<id>_<period>` (`RecurringExpenseAutoProcessor.kt:138`). The alarm request code is `id % 10000` (`BillReminderManager.kt:113`).
- **Condition:** Two managers create a recurring item before they receive each other's data. This also happens when one is offline.
- **Impact:** One `set` replaces the other item. Generated expenses and alarms can then mix up two bills.
- **Smallest fix:** Use a random UUID as the cloud ID. Keep the local ID for Room only.
- **Validation:** Create item 1 on two emulated devices. Expect two documents.
- **Unknown:** Members and categories may share this pattern. I did not check them.

### QUA-004 Medium (confidence Medium): a loose match can skip a due recurring expense
- **Verified:** `isAlreadyGeneratedForPeriod` accepts any expense with a similar title and, either an amount within 2.0 or the same category (`RecurringExpenseAutoProcessor.kt:60-69`). The code then marks the period as done (`:120-131`).
- **Condition:** The recurring item is "Netflix 15.99". The user adds a manual "Netflix kids 9.00" in the same category.
- **Impact:** The bill is not generated. The month total and Settle-Up miss it, and no message appears.
- **Smallest fix:** Match only on the deterministic `rec_<id>_<period>` cloud ID. Remove the title and amount match.
- **Validation:** Add a unit test with a similar manual expense. Expect the recurring expense to be generated.

### QUA-005 Medium (confidence High): release builds keep no diagnostics for sync failures
- **Verified:** R8 removes `Log.w` (`proguard-rules.pro:53-59`). The code has 216 `Log.w` calls and 9 `recordNonFatal` calls.
- **Verified:** The sync, billing and deletion `catch` blocks in QUA-001 and QUA-002 only call `Log.w`.
- **Impact:** Support cannot see why a user lost data. Crashlytics receives nothing for these failures.
- **Smallest fix:** Call `TelemetryHelper.recordNonFatal` in each sync `catch`. Keep the email redaction (`TelemetryHelper.kt:33-40`).
- **Validation:** Force one failure in a release-like build. Check the non-fatal report in Crashlytics.

### QUA-006 Low (confidence High): recurring-list replacement is not atomic
- **Verified:** `replaceAllRecurringExpenses` calls delete and then insert as two steps (`ExpenseRepository.kt:74-79`). The transaction method exists but nothing calls it (`ExpenseDao.kt:160-166`).
- **Condition:** The process ends between the two calls.
- **Impact:** The local list can be empty. `BootReceiver` then schedules no bill alarms (`BootReceiver.kt:26-29`) until the next snapshot.
- **Smallest fix:** Call `replaceAllRecurringExpensesTransaction`.
- **Validation:** Make the insert throw in a test. Expect the old rows to remain.

### QUA-007 Low (confidence Medium): the legacy database copy runs on the main thread and is not atomic
- **Verified:** `getDatabase` runs in the ViewModel constructor (`OikoNomosViewModel.kt:113`). It copies the database file, and `catch (ignored: Exception) {}` hides failures (`AppDatabase.kt:56-73`).
- **Condition:** The first launch after an upgrade from `fintel_database` or `oikonomos_database`. The process ends mid-copy.
- **Impact (Inferred):** A partial `finsay_database` file exists, so the code does not copy again. Room may reset it (DEP-004). Large files can also delay the first frame.
- **Smallest fix:** Copy to a temporary name, then rename. Run it off the main thread. Log the error.
- **Validation:** Time the first launch with a 50 MB legacy file. Use a profiler.

### QUA-008 Low (confidence Medium): the Save button text can clip at large font scale
- **Verified:** The Save button has `height(48.dp)`, `maxLines = 1` and `softWrap = false` (`ManualExpenseDialog.kt:816-829`).
- **Impact (Inferred):** At 200% font size or in a long translation, the label clips. The user may not see the action.
- **Smallest fix:** Use `heightIn(min = 48.dp)` and allow two lines.
- **Validation:** Open the dialog at 200% font size in Greek and German. Check the label.

## 2. Important verified strengths
- Crash reports redact email addresses, and `TelemetryHelper` sends no titles or amounts. Keep this when you add data for QUA-005.
- Recurring expenses on one device use a deterministic cloud ID per period (`RecurringExpenseAutoProcessor.kt:138`). A repeated run on that device does not add a duplicate.
- `BootReceiver` uses `goAsync` and always calls `finish()`. Alarms return after reboot and app update.

## 3. Missing runtime measurements and local checks
All checks are Not run. `gradlew` is absent, so install Gradle 9.3.1 first.
- **Startup and ANR:** Measure cold start with `adb shell am start -W` and a Perfetto trace. Suspect the main-thread work in the ViewModel constructor (`OikoNomosViewModel.kt:112-125`) and QUA-007.
- **Snapshot cost:** Each snapshot sorts the list and rewrites the whole `expenses` table (`OikoNomosSyncDelegate.kt:862-871`). Seed 20,000 expenses in the emulator. Record CPU and frame time in Android Studio Profiler.
- **Memory:** Record the heap with 12 months of household data (`FirestoreTransactionsDelegate.kt:36`).
- **Sync failure:** Use the Firestore emulator. Revoke membership during a session, then check QUA-001 and QUA-002.
- **Reminders:** On Android 12 or later, the manifest has no exact-alarm permission. `canScheduleExactAlarms()` is then probably false (Inferred), so alarms are inexact. Check with `adb shell dumpsys alarm`.
- **Accessibility:** Run TalkBack on the main flows. The code has 289 `contentDescription = null` entries. I do not claim a defect. I did not check which ones are decorative.
- **Migration:** See TST-004 for the Room migration test.

## 4. Handover gaps
- **Build:** No `gradlew`, wrapper jar, CI or JDK version. `README.md` names an old project, and `CHANGELOG.md` stops at 1.0.9.
- **Secrets:** The keys in `.env`, `app/google-services.json` and the signing process are not documented (DEP-002, DEP-007).
- **Operations:** No record of who deploys rules and Hosting, or how to roll back. No support runbook exists. The report for the Crashlytics mapping upload is Unknown.
- **Ownership:** Only one Git user exists. The Firebase and Play Console owners are Unknown. This is a single-person risk.
- **Data:** The shipped Room versions and the Firestore backup plan are Unknown.
- **Dependencies:** Compose BOM 2024.09.00 is old for `compileSdk` 36 (Inferred). No advisory check exists. A glob found no license or notice file. A person must review third-party license obligations and privacy duties outside this repository. I do not declare compliance.
- **Duplicates:** The legal and join pages exist in `public/`, `website/` and the repository root. Copies can drift.
