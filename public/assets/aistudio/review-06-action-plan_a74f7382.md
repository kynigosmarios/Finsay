<!-- review-commit: c4949fcf9492f9e397e2b3a982a63e94cb8ded16 -->
# Finsay action plan (final review)

**Commit:** `c4949fcf9492f9e397e2b3a982a63e94cb8ded16`
**Scope:** the whole repository. `.ai-review/`, `review-*.md` and `mobile-review-*` are excluded from source searches. Reports 00–05 were inputs. `review-07-test-execution.md` does not exist, so this plan has no test results.
**Method:** I only read and searched the source. I ran no build, test, emulator, Git or network command.
**Rechecked in source:** `firestore.rules`, `firestore.test.js`, `app/build.gradle.kts`, `proguard-rules.pro`, `firebase.json`, `AppDatabase.kt`, `FirestoreEmulatorTestBase.kt`, the user-profile, household, structure and transactions repository delegates, the auth, household and transaction ViewModel delegates, `RecurringExpenseAutoProcessor.kt` and `ReceiptAmountAndQrParser.kt`.
**Limits:** The live Firebase project, the deployed rules, App Check, Play Console and any CI are not in this repository.

## 1. Assessment

- **Deployment (Verified):** This is one Android app (`:app`) that talks directly to managed Firebase. The repository has no custom backend and no Cloud Functions. The app uses the `(default)` database (`res/values/firebase_applet_config.xml:3`), which is the same database that `firebase.json:14` names for the rules. Releases are built by hand. There is no wrapper and no CI.
- **Key risks (Verified):** Two High access-control defects are in `firestore.rules`: directory email squatting (SEC-001) and invites that can be used again after a member is removed (SEC-002). Both let an unwanted person read and write a household's financial records.
- **Architecture (Verified):** Firestore rules are the only server control, and this design is enough for the P0 fixes. Account deletion runs on the device and can stop partway without telling the user.
- **Tests (Verified):** The rules suite does not match the current rules, and no test covers SEC-001, SEC-002 or SEC-003. No coverage tool, migration test or CI exists.
- **Uncertainty:** We do not know whether the deployed rules match the repository. We also do not know the shipped Room versions or whether legacy transactions have an empty `createdByUid`.

## 2. Corrected or rejected findings

| Original ID | Decision | Reason and evidence |
|---|---|---|
| SEC-002 | **Raised to High** | A removed member can rejoin from the normal app screen with the same link. The client checks only `isActive` and expiry (`FirestoreHouseholdDelegate.kt:414-452`; `OikoNomosHouseholdDelegate.kt:313`). No code sets an invite's `isActive` to false. The app has no screen to revoke an invite (searched `app/src/main`). |
| SEC-002 fix | **Corrected** | The fix "do not store the code in the household document" would stop all joins. The join rule finds the invite through `lastJoinedInviteCode` (`firestore.rules:163-164`). Use single-use invites instead (see §3). |
| SEC-001 fix | **Dependency added** | If the rules require `email_verified`, users who verify later can lose their directory entry. The client marks the uid as synced even after a failed write (`FirestoreUserProfileDelegate.kt:84-93`). It then skips the write when `user_public` exists (`:96-107`). |
| ARC-001 | Duplicate of SEC-001 | Same rule: `firestore.rules:291-293`. |
| ARC-003 | Duplicate cause of SEC-002 and SEC-003 | The fixes are tracked under those IDs. |
| TST-001 | **Lowered to Medium** and merged with DEP-001 | The finding calls this test "the only automatic gate", but no CI exists, so there is no gate at all. This is a test-harness defect, not a product defect (`app/build.gradle.kts:157-159`; `FirestoreEmulatorTestBase.kt:90-93`). |
| TST-002 | **Lowered to Medium**, scheduled with P0 | The facts are correct (`firestore.test.js:101-102,404,643`; `firestore.rules:240,269`). The risk itself is already counted under SEC-001, SEC-002 and SEC-003. |
| F-01, DEP-004, TST-004 | Merged | All three come from `AppDatabase.kt:24-25,80-81`. The impact is probably lower because the UI reads Firestore snapshots (ARC D-2, Inferred). |
| QUA-005 | Count confirmed | `app/src/main` has 216 `Log.w` calls, and R8 removes them (`proguard-rules.pro:54-59`). |

## 3. Confirmed priorities

### P0: fix before the next release or the next rules deploy

**SEC-001 (with ARC-001 and part of TST-003): High, confidence High**
- **Evidence:**
  - `firestore.rules:291-293` checks only that `uid` matches the caller.
  - The lookup trusts `uid` and the client-set `emailVerifiedConfirmed` (`FirestoreUserProfileDelegate.kt:749-799`).
  - `shareHouseholdWithUser` adds that uid with no acceptance step (`FirestoreHouseholdDelegate.kt:604-646`).
- **Impact:** An attacker can claim another person's email before that person signs up. When the owner shares with that email, the attacker becomes a member of the household.
- **Smallest fix:**
  - Require `emailKey == request.auth.token.email.lower()` and `email_verified == true` on create and update.
  - Write the directory entry again after the user verifies and the token refreshes.
- **Dependencies:** TST-002 harness. Audit the existing entries (§6).
- **Acceptance check:** Emulator tests show these results:
  - User A cannot create `user_directory/<B>`.
  - An unverified user cannot create any entry.
  - A user who verifies later gets a directory entry.

**SEC-002 (with part of ARC-003): High, confidence High**
- **Evidence:**
  - Invites stay active for 7 days (`FirestoreHouseholdDelegate.kt:360`).
  - Nothing deactivates an invite.
  - `removeSharedUser` keeps the invites (`:683-727`).
  - Any member can read `lastJoinedInviteCode` (`:449`; `firestore.rules:314-317`).
  - A `REGISTAR` can leave (`firestore.rules:131-152`) and then rejoin with an `EDITOR` code.
- **Impact:**
  - Removing a member does not take effect.
  - A `REGISTAR` can become an `EDITOR`.
  - People who receive a forwarded link can join without the owner's approval.
- **Smallest fix:**
  - Use the invite once. The join batch also sets `isActive` to false, and the rule checks this with `getAfter`.
  - Limit invite `update` (`firestore.rules:435`) to deactivation.
  - Deactivate the household's invites when the owner removes a member.
- **Dependencies:** TST-002 harness and owner question 1. Old clients send no deactivation, so put the rules change and the client change in the same release.
- **Acceptance check:** Emulator tests deny each case: a reused code, a removed member who rejoins, and a REGISTAR who rejoins as EDITOR.

**TST-002: Medium, P0 enabler**
- **Fix:**
  - Correct the three stale tests.
  - Add `package.json`.
  - Add the SEC-001, SEC-002 and SEC-003 tests.
- **Acceptance check:** `firebase emulators:exec` runs the suite with all tests passing.

### P1: next development iteration

| ID | Sev. | Smallest fix | Acceptance check |
|---|---|---|---|
| SEC-003 (ARC-003) | Medium | Make `createdByUid` equal the caller on create and stay the same on update. Remove the empty-string branch after a data backfill. Let only managers write `monthly_totals`. Old clients ignore that error (`FirestoreTransactionsDelegate.kt:412-415`). | REGISTAR emulator tests are denied. |
| ARC-002 | Medium | Stop the cascade on the first failed step. Call `user.delete()` only after every step succeeds (`OikoNomosAuthDelegate.kt:807-808`; `FirestoreHouseholdDelegate.kt:794-797,946-981`). | When one step is made to fail, the Auth user still exists and the user sees an error. |
| QUA-001 | Medium | Show an error and keep an "unsynced" row when the sync throws (`OikoNomosTransactionDelegate.kt:491,523-525`). | A fake that throws `PERMISSION_DENIED` causes a visible error. |
| F-01/DEP-004/TST-004 | Medium | Export the schemas. Add migrations or remove `fallbackToDestructiveMigration()`. | `MigrationTestHelper` keeps the rows from each shipped version. |
| QUA-004 | Medium | Match only on `rec_<id>_<period>` (`RecurringExpenseAutoProcessor.kt:60-69`). | A similar manual expense no longer stops the generated expense. |
| QUA-003 | Medium | Use a UUID as the cloud ID for recurring items (`OikoNomosRecurringGoalsDelegate.kt:641,998`). | Two devices create two documents. |
| QUA-002 + QUA-005 | Medium | Add `retryWhen` with backoff. Call `recordNonFatal` in the sync `catch` blocks. | A fake flow that throws once recovers, and Crashlytics gets one report. |
| DEP-001 + TST-001 | Medium | Add the wrapper with a checksum and CI. Move the emulator test to its own task. | A clean checkout passes the unit tests with no emulator running. |
| DEP-002 + DEP-007 | Medium/Low | Stop a release build when `google-services.json` or a signing variable is missing. | `bundleRelease` stops with a clear error. |

### P2

- **DEP-005:** Deploy rules that accept the current release before you ship a client that depends on them.
- **ARC-004:** Transfer ownership when the owner deletes a shared household (`FirestoreHouseholdDelegate.kt:829-835`).
- **ARC-005:** Stop writing `monthly_totals`, because no UI reads them.
- **SEC-004:** Check Play purchases on a server, only if revenue loss justifies the work.

## 4. Decision on service extraction

Do not extract a service. No custom backend exists (`firebase.json:1-31`), and the P0 and SEC-003 fixes are changes to `firestore.rules` only. Two responsibilities can move to Cloud Functions in the same project later: account deletion (ARC-002) and purchase checks (SEC-004). The deletion change is only needed if the client-side fix is not enough. Look at this decision again when there is evidence of a second client, server-side bank-data processing, or measured cost hotspots.

## 5. Owner questions

1. Should one invite admit one person or several? The SEC-002 design depends on the answer.
2. Do household transactions with an empty or missing `createdByUid` exist? The SEC-003 backfill depends on the answer.
3. Did any shipped release use a Room version below 12, or the files `fintel_database` or `oikonomos_database`?
4. Who deploys `firestore.rules`, and does the deployed version match this commit?

## 6. Unverified work

- **Tests:** Run the rules suite and `:app:testDebugUnitTest` with the emulators on ports 8085 and 9099. No run results exist.
- **Exploit audit:** Use admin access to list each `user_directory` entry whose ID differs from the Auth email of its `uid`. Do this before and after the SEC-001 deploy.
- **Live configuration:** Collect the deployed rules, the App Check enforcement state, the API key restrictions and the email-enumeration protection setting.
- **Play Console:** Confirm the release track, the Play App Signing state and whether a GitHub Release APK exists.
- **Migration:** Run `MigrationTestHelper` from each shipped schema version.
- **SEC-006:** Run a unit test with `https://evil.example\@www.aade.gr/` to confirm or reject the parser difference.
- **Hosting:** Request `/.well-known/assetlinks.json` from the live site (DEP-006).
- **Missing repositories:** We do not know whether any Cloud Functions or purchase-check service exists outside this repository.
