<!-- review-commit: c4949fcf9492f9e397e2b3a982a63e94cb8ded16 -->
# Finsay architecture review

**Commit:** `c4949fcf9492f9e397e2b3a982a63e94cb8ded16`

**Scope:** I reviewed the whole repository. I excluded `.ai-review/`, `review-*.md` and `mobile-review-*`. I used the three input reports to find code, and I checked each claim that this report uses against the source.

**Inspected:** `OikoNomosViewModel.kt` and its six delegates, `data/repository/*`, `ExpenseDao.kt`, `StartupSafety.kt`, `RecurringExpenseAutoProcessor.kt`, `SettleUpCalculator.kt` (callers), `BillingManager.kt`, `BootReceiver.kt`, `MainActivity.kt`, `firestore.rules`, `libs.versions.toml` and the test file list.

**Checks:** I only read source and searched it. I ran no build, test, emulator, Git or network command.

**Limits:**
- The live Firebase project is not in this repository. That includes deployed rules, any Cloud Functions, the billing plan and App Check.
- Play Console settings are not in this repository.
- Traffic, user counts and uptime targets are Unknown.
- Team size is Unknown. Only one Git user is configured.

## 1. Decision

**Recommendation: keep the current design, and move two privileged responsibilities to managed Firebase functions. Do not extract a service.**

1. **No backend split (Verified).** There is no custom backend to split. The server side is managed Firebase (Auth, Firestore, Hosting) and `firestore.rules`. No Cloud Functions code exists in this repository.
2. **Move two responsibilities to the server:**
   - Account-deletion cleanup must move (ARC-002).
   - Checking Play purchases should move only when the lost-revenue risk justifies it (SEC-004).
   - Use Cloud Functions in the existing project, not a separate custom service.
3. **Keep these in the rules:** access control and the rules that protect the shared household ledger (the shared list of household records). Fix them in `firestore.rules` (ARC-001, ARC-003). They do not need a custom backend.
4. **Reorganize the app code (optional).** The ViewModel layer has about 9,000 lines. Split it into feature state holders. Do not add a domain layer or more Gradle modules for this.

**Secrets and privileged calls (Verified):**
- The app ships no server credential.
- Play Billing and the allowlisted receipt-host GET requests are client calls by design. The receipt requests carry no credentials.
- The privileged decisions are roles, invites, household ownership, Pro status and account deletion.

## 2. Responsibility table

| Responsibility | Current location | Recommended location | Evidence | Benefit | Cost |
|---|---|---|---|---|---|
| UI, animation, OCR, voice, bank-notification parsing, app lock, reminders | Device | Device | `ui/*`, `util/*`, `AndroidManifest.xml:69-129` | Works offline. Private data stays on the device. | None |
| Settle-Up calculation | Device (Compose) | Device | `AnalyticsSettleUpSection.kt:85`, `ExpenseReportExporter.kt:159` | Deterministic result from shared records | The server must protect the records it reads (ARC-003). |
| Recurring-expense generation | Device, managers only | Device | `OikoNomosRecurringGoalsDelegate.kt:1310`; deterministic ID `RecurringExpenseAutoProcessor.kt:138` | Repeated runs write the same document. | Runs only when a manager opens the app. |
| Roles, invites, membership, transaction ownership | `firestore.rules` | `firestore.rules`, made stricter | `firestore.rules:98-205,217-221,288-299,341-363` | The server enforces the policy. | Rule tests |
| Account and household deletion cascade | Device | Callable Cloud Function | `FirestoreHouseholdDelegate.kt:854-982`; `OikoNomosAuthDelegate.kt:805-808` | Complete, retryable deletion | Functions codebase and the Blaze plan |
| Pro status | Device: `profilePro \|\| playProForCurrentUser` | Function that checks Play tokens and writes `isPremium` | `OikoNomosStructureDelegate.kt:1473-1499`; `firestore.rules:57,69` | Users cannot fake Pro. | Play Developer API, RTDN (Real-time developer notifications) and a service account |
| `monthly_totals` | Every client writes it | Remove it | `OikoNomosSyncDelegate.kt:805-835` | Fewer writes, no wrong totals | One release, then a rule change |

## 3. Findings

### Current defects

**ARC-001 — High (confidence High). The server does not check that a directory email belongs to the caller.**
- **Condition:**
  - `user_directory/{emailKey}` create checks only `incoming().uid == request.auth.uid` (`firestore.rules:291-293`).
  - The app trusts the uid it finds there and the client-set `emailVerifiedConfirmed` (`FirestoreUserProfileDelegate.kt:750`).
  - This is the same cause as SEC-001.
- **Impact:** An attacker can claim someone else's email before that person signs up. An owner who then shares by email adds the attacker to the household.
- **Smallest fix:**
  - On create and update, require `emailKey == request.auth.token.email.lower()`.
  - Also require `request.auth.token.email_verified == true`.
- **Validation:** Add emulator tests. User A must not be able to create `user_directory/B`.

**ARC-002 — Medium (confidence High). Account deletion is a client-side cascade that can stop part way.**
- **Condition:**
  - `deleteUserEntireData` writes a log and continues after each failed step (`FirestoreHouseholdDelegate.kt:794-797,946-949,978-981`).
  - `performPostReauthAccountDeletion` then calls `user.delete()` without any check (`OikoNomosAuthDelegate.kt:807-808`).
- **Impact:**
  - If a step fails, data remains that no account can delete. This includes `users/{uid}` subcollections and a `user_directory` entry.
  - The left-over directory entry keeps the email linked to a deleted uid.
- **Smallest fix:** Throw on any failed step. Call `user.delete()` only after all steps succeed.
- **Better fix:** Move the cascade into a callable function (see the migration plan).
- **Validation:** Make one step fail in the emulator. Confirm that the Auth account still exists.

**ARC-003 — Medium (confidence High). The rules do not enforce the ledger rules that the client follows.**
- **Condition:**
  - The client blocks self-leave (`FirestoreHouseholdDelegate.kt:848-852`), but the rules allow it (`firestore.rules:131-152`).
  - `createdByUid` may be empty, and it can change on update (`:217-221,345-348`).
  - The rules do not validate the payer and split fields (`:207-215`). `SettleUpCalculator` reads these fields (`FirebaseModels.kt:88-94`).
  - Together these give SEC-002 and SEC-003.
- **Impact:** Any member can call the API directly and change Settle-Up results for all members. Such a member can also rejoin with a higher role.
- **Smallest fix:**
  - Make the rules match the client policy.
  - Require `createdByUid == request.auth.uid` and keep it fixed on update.
  - Limit the payer CSV fields to a maximum size and type.
  - Current clients already set `createdByUid` (`OikoNomosTransactionDelegate.kt:364`), so old releases stay compatible.
- **Validation:** Add emulator tests as a `REGISTAR` user for each of these cases.

**ARC-004 — Low (confidence Medium). Deleting a shared household leaves the owner in control.**
- **Condition:** `deleteHousehold` removes the owner from `memberUids` but keeps `ownerId` (`FirestoreHouseholdDelegate.kt:828-836`). The rules give access through `ownerId` (`firestore.rules:29-32`).
- **Impact (Inferred):**
  - The remaining members cannot manage roles or invites.
  - The person who deleted the household can still read and write it.
- **Smallest fix:** Transfer ownership instead. `isValidHouseholdOwnerTransfer` already allows this.
- **Validation:** Use an emulator test. Delete a shared household and check that a member becomes `CREATOR`.

**ARC-005 — Low (confidence High). Every client writes `monthly_totals`, and nothing shows them.**
- **Condition:**
  - Each save calls `upsertMonthlyTotal` with a last-writer-wins `set` (the last write replaces the document). The value comes from that device's in-memory list (`FirestoreTransactionsDelegate.kt:405-416`).
  - No UI file reads `monthlyTotalsSummary`. It appears only at `OikoNomosViewModel.kt:278-279`.
- **Impact:**
  - Each save makes one more write.
  - When members save at the same time, or a device shows old data, the stored totals can be wrong.
- **Smallest fix:** Stop the writes. Remove the rule after old releases age out.
- **Validation:** Search the code for `monthly_totals` after the change. Expect no write call.

**ARC-006 — Low (confidence Medium). Offline saves do not confirm, and they can lose the activity entry.**
- **Condition:**
  - `syncExpense` waits on `.set().await()` (`FirestoreTransactionsDelegate.kt:146-149`).
  - The snackbar and `logHouseholdActivity` run only after that call returns (`OikoNomosTransactionDelegate.kt:366-391`).
- **Impact (Inferred from SDK behavior):**
  - Offline, the server does not confirm the write, so no snackbar appears.
  - If the ViewModel is cleared, the activity entry is not written. The expense write stays in the Firestore queue.
- **Smallest fix:** Write the expense and the activity entry in one `batch()`. Do not wait for the server before you show local confirmation.
- **Validation:** Use airplane mode and save an expense. Close the app, then reconnect. Check that the activity entry exists.

### Optional design improvements

- **D-1: ViewModel boundaries.**
  - One activity-scoped `AndroidViewModel` serves all screens (`MainActivity.kt:47`).
  - It holds 151 `internal` fields and creates its own dependencies (`OikoNomosViewModel.kt:112-117`).
  - Each delegate receives the whole ViewModel and changes its state directly (`:120-125`).
  - No DI library exists (Verified in `libs.versions.toml`).
  - Recommended change:
    - Extract `TransactionsState` and `HouseholdState` holders with constructor dependencies.
    - Use a manual container in `Application`.
    - Start where tests already exist (`SettleUpAccountingTest`, `StartupSafetyAndRemindersTest`).
- **D-2: One local source of truth.**
  - The UI reads Firestore snapshots and their disk cache.
  - Room is a mirror. It is fully replaced on each snapshot (`OikoNomosSyncDelegate.kt:868-871`; `ExpenseDao.kt:55-61`), and nothing observes its flows.
  - Choose one store. If the store is Firestore, the impact of DEP-004 is lower (Inferred).

## 4. Smallest useful migration plan

1. **Rules (ARC-001, ARC-003, SEC-002):**
   - Add the emulator tests first.
   - Deploy rules that accept the writes of the current release.
   - Deploy the rules before you release any app change.
2. **Callable function `deleteAccount`:**
   - **Contract:** no input. It returns `{status, remainingSteps}`.
   - **Authentication:** a Firebase ID token.
   - **Authorization:** use only the uid in the token. Reject the call if `auth_time` is old.
   - **Data ownership:** the function changes only data for that uid. It transfers ownership of shared households to another member.
   - **Steps:**
     - Use idempotent steps (steps that give the same result when they run again) with the Admin SDK.
     - Delete the Auth user last.
   - **Retry:** a repeated call continues from the remaining data.
   - **Observability:** write a structured log for each step. Add an error alert.
   - **Release order:** deploy the function first. Then release an app that calls it. Old releases keep the client cascade, so the function must accept data that is already deleted.
3. **Stop writing `monthly_totals` (ARC-005):** do this in the next release.
4. **Optional purchase check:**
   - Add a callable `verifyPurchase(token)` and an RTDN handler that write `users/{uid}.isPremium`.
   - Keep the local check as a fallback for old releases.

**Added operations:**
- A Functions codebase and its deployment.
- Service-account keys stored only in Google Cloud.
- The Blaze plan. The current plan is Unknown.
- Function cold starts. They add latency to deletion only, which is acceptable.

## 5. Decision triggers

Consider a separate service only when one of these conditions has evidence:

- A second client, such as a web app, needs the same ledger logic that `firestore.rules` cannot express.
- Bank or receipt data must be processed on a server and needs its own compliance boundary.
- Function, Firestore read or Firestore write costs or latency, measured in production, show one hotspot. An example is server-side aggregation for large households.
- A separate team owns billing or deletion and needs its own release schedule.

**Evidence that could change this recommendation:**
- Existing functions in project `oikonomos-af58b`.
- The deployed rules.
- The App Check state.
- The Firebase billing plan.
- Play RTDN setup.
- User and household counts.
