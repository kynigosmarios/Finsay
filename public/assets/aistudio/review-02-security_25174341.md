<!-- review-commit: c4949fcf9492f9e397e2b3a982a63e94cb8ded16 -->
# Finsay security review

**Commit:** `c4949fcf9492f9e397e2b3a982a63e94cb8ded16`
**Scope:** The whole repository. I excluded `.ai-review/`, `review-*.md` and `mobile-review-*`. I used `review-00-project-map.md` and `review-01-deployment.md` only to find my way, and I checked their claims against the source.
**Method:** I only read the code, with Read, Glob and Grep. I ran no build, test, Git, emulator or network command.
**Inspected:** `firestore.rules`, `firebase.json`, `AndroidManifest.xml`, `app/build.gradle.kts`, `proguard-rules.pro` and `res/xml/*`. I also read `MainActivity.kt`, the auth, household and structure delegates, the Firestore repository delegates, `AppLockManager.kt`, `QrCodeHelper.kt`, `ReceiptAmountAndQrParser.kt`, `BankNotificationListenerService.kt`, `TelemetryHelper.kt`, `public/join.html` and `firestore.test.js`.
**Limits:**
- Live Firebase settings, the deployed rules, App Check, API key restrictions, Play Console and any backend are not in this repository.
- I could not look at Git history, because I had no shell.
- I did not check dependency advisories.
- This static review does not show that the app is fully secure. It does not show formal MASVS compliance.

**Result:** 1 High, 2 Medium and 3 Low findings.

## 1. Scope and threat model
- **Assets:** shared household financial records, profile personal data, bank notification text, household roles and membership, and Pro status.
- **Identities:** Firebase Auth users (email and password, or Google). Household roles are `CREATOR`, `EDITOR` and `REGISTAR`. Console administrators are outside this repository.
- **Main boundary (B1):** the device talks to Firestore directly. `firestore.rules` is the only server control in this repository.
- **Direct API access (Verified):** the Firebase configuration ships in the APK and the app has no App Check provider. Any authenticated user can call Firestore without the app.
- **Entry points:**
  - Deep links `finsay://join` and `https://oikonomos-af58b.web.app/join`.
  - Extras sent to the exported `MainActivity`.
  - Bank notifications.
  - Receipt QR URLs.
  - Play Billing callbacks.
- **Attackers:** an outside authenticated user, a malicious or removed household member, a malicious receipt QR, and a local person with access to the device.
- **Other boundaries:** Play Billing (B2), allowlisted receipt hosts (B3) and deep links (B4).

## 2. Secret and data inventory
All values are redacted.

| Item | Location | Protection | Privilege | Release exposure | Evidence |
|---|---|---|---|---|---|
| Firebase client config (API key, app ID, web client ID) | `app/google-services.json` (absent) | Rules; App Check not shipped | Public client identifier | In the APK by design | `build.gradle.kts:8,88-90`; `AuthScreen.kt:490-504` |
| Project ID | `.firebaserc:3`, `QrCodeHelper.kt:35` | None needed | Public | Yes | — |
| Release signing key and passwords | Environment variables; fallback path and password `android` | `.gitignore:18-20` blocks key files | Signs releases | Not in the working tree | `build.gradle.kts:28-31` |
| Debug keystore passwords | Hard-coded | Standard debug key | Debug signing only | No | `build.gradle.kts:33-38` |
| `.env` values | Ignored file; the example has no values | The secrets plugin puts them into the build | Unknown | Any value ships in the APK | `build.gradle.kts:82-86` |
| Firebase session tokens | Firebase SDK storage | SDK-managed | User session | Device only | Not inspected |
| App lock PIN hash | `finsay_app_lock_prefs` | PBKDF2-SHA256, 100k rounds, salt, constant-time compare | Local unlock | Device only | `AppLockManager.kt:12-19,98-120,155-165` |
| Cached profile (email, name, city, household IDs) | Default SharedPreferences | App sandbox, plain text | Personal data | Device only | `OikoNomosAuthDelegate.kt:1145-1170` |
| Financial records | Room `finsay_database`; unlimited Firestore disk cache | Sandbox, not encrypted | Personal financial data | Device only | `FirestoreSyncRepository.kt:59-66` |
| Exports | `cache/exports/` | FileProvider, not exported | Reports | Shared only by user action | `file_paths.xml`; `AndroidManifest.xml:141-149` |

**Search result:** a pattern search for private keys, Google API keys and client secrets found no match in the working tree. History is Unknown.

## 3. Authentication and database access
- **Login:** `signInWithEmail` and `signInWithGoogleToken` call the Firebase Auth SDK (`OikoNomosAuthDelegate.kt:204,435`). Firebase Auth checks the credentials. The SDK stores and refreshes the tokens. I did not inspect the SDK internals.
- **Email verification:** only the app checks this (`MainActivity.kt:290`; `OikoNomosAuthDelegate.kt:72-74`). No rule checks `request.auth.token.email_verified` (Verified).
- **Logout:** `signOutUser` clears Credential Manager, Auth, preferences and Room (`:651-730`). It does not clear the Firestore disk cache.
- **Account deletion:**
  - The app asks the user to sign in again before it deletes data (`:873-879`, `:940-946`).
  - The app then deletes the data in Firestore one step at a time (`FirestoreHouseholdDelegate.kt:854-975`).
  - If a step fails, the app only writes a log message.
- **API access:** each Firestore read and write goes through `firestore.rules`.
  - `/users/{uid}` and its `private` subcollection are owner-only (`:267-285`).
  - Household access depends on `ownerId` or `memberUids` (`:29-51`, `:312-325`).
- **Privileged operations:**
  - Only the owner can change roles or add members (`:98-106`).
  - Users join through an invite rule (`:162-205`).
  - Clients cannot change `isPremium` (`:57,69,95,105`).
- **Local database:** Room uses DAO queries. `execSQL` appears only with fixed migration strings (`AppDatabase.kt:36-50`). The app contains no server database credentials.

## 4. Findings

### SEC-001 High (confidence High): any user can claim another person's email in `user_directory` (MASVS-AUTH)
- **Condition:**
  - The `user_directory/{emailKey}` create rule checks only `incoming().uid == request.auth.uid` (`firestore.rules:291-293`). It does not link `emailKey` to the email in the user's token, and it does not require a verified email.
  - The app trusts the `uid` in the entry and the `emailVerifiedConfirmed` flag, which the user sets (`FirestoreUserProfileDelegate.kt:749-799`).
  - Sharing then adds that `uid` to `memberUids` with the role that the owner selects (`OikoNomosHouseholdDelegate.kt:641-648`; `FirestoreHouseholdDelegate.kt:604-646`).
- **Attack path:**
  1. The attacker signs up and does not verify their email.
  2. The attacker writes `user_directory/<victim email>` with their own uid, the victim's name and `emailVerifiedConfirmed: true`.
  3. The victim signs up later. The victim's own directory write fails, and the app only logs it (`FirestoreUserProfileDelegate.kt:84-91`).
  4. The owner searches for the victim's email and shares the household.
  5. The attacker becomes a member.
- **Preconditions:** the attacker knows the target email before a directory entry for it exists. The owner uses email sharing.
- **Impact:**
  - The attacker can read all records of the household and can write with the role that the owner gave.
  - Nobody can find the real user by email.
- **Smallest fix:** require `emailKey == request.auth.token.email.lower()` and `request.auth.token.email_verified == true` on create and on update. Stop trusting `emailVerifiedConfirmed` from the client.
- **Validation:** add emulator tests:
  - A user with email A cannot create `user_directory/B`.
  - A user with an unverified email cannot create any entry.

### SEC-002 Medium (confidence High): invite codes can be used again, and every member can read them (MASVS-AUTH)
- **Condition:**
  - Invites stay active for up to 7 days after each use. No code sets `isActive` to false (`FirestoreHouseholdDelegate.kt:349-391`).
  - Removing a member does not cancel any invite (`:683-727`).
  - A join writes `lastJoinedInviteCode` into the household document (`:449`). All members can read that document (`firestore.rules:314-317`).
- **Attack path:**
  - **A:** the owner removes a member. The member uses the same code again and rejoins (`:162-205`).
  - **B:** a `REGISTAR` reads an `EDITOR` code from `lastJoinedInviteCode`. The `REGISTAR` leaves the household through `isSelfLeavingHousehold` (`:131-152`) and rejoins as `EDITOR`. They can also give the code to outsiders.
- **Preconditions:** an invite that has not expired, and direct calls to the Firestore API.
- **Impact:**
  - Removal does not take effect for up to 7 days.
  - A `REGISTAR` can become an `EDITOR`.
  - Outsiders can join without the owner's approval.
- **Smallest fix:**
  - Do not store the code in the household document.
  - Cancel the household's invites when the owner removes a member.
  - Limit invite `update` (`:435`) to setting `isActive` to false.
- **Validation:** add emulator tests:
  - A removed member cannot rejoin.
  - A `REGISTAR` cannot leave and rejoin with an `EDITOR` code.

### SEC-003 Medium (confidence High): members can change who created a transaction, and any member can write the shared totals (MASVS-AUTH)
- **Condition:**
  - `canModifyOrDeleteTransaction` lets any member change or delete a transaction whose `createdByUid` is empty or missing (`firestore.rules:217-221`).
  - On create, `createdByUid == ''` is allowed (`:345,357`).
  - On update, the rule does not keep `createdByUid` fixed (`:346-348`).
  - Any member can write `monthly_totals` (`:406-411`).
- **Attack path:** a `REGISTAR` uses the API to create transactions with an empty creator, assign their own entries to another member, change old entries, or overwrite the totals.
- **Preconditions:** the attacker is a household member.
- **Impact:** the shared accounts and Settle-Up results become wrong, and entries show the wrong member as creator.
- **Smallest fix:**
  - Require `incoming().createdByUid == request.auth.uid` on create for members who are not managers.
  - Require that the value does not change on update.
  - Fill in the empty creators in old records, then remove the empty-string branch.
  - Let only `CREATOR` and `EDITOR` write `monthly_totals`.
- **Validation:** add emulator tests as a `REGISTAR` for each of these cases.

### SEC-004 Low (confidence Medium): only the device decides Pro status (MASVS-RESILIENCE)
- **Condition:**
  - Pro status is `profilePro || playProForCurrentUser` (`OikoNomosStructureDelegate.kt:1473-1499`).
  - The app accepts Play purchases without a server check.
  - No rule checks Pro status for any feature.
  - The app ships no App Check provider (`build.gradle.kts:121-122`).
- **Attack path:** the user changes their own APK to turn on the Pro features.
- **Impact:** lost revenue. No data of other users is exposed.
- **Smallest fix:** check purchase tokens on a backend with the Play Developer API, and set `isPremium` from that backend.
- **Validation:** get evidence of the backend and of the Play Console setup.

### SEC-005 Low (confidence High): any user can find whether an email has an account and can read member emails (MASVS-PRIVACY)
- **Condition:** any authenticated user can `get` `user_directory/{email}` and `user_public/{uid}`. Both documents contain the email, the name and a photo URL (`firestore.rules:254-263,288-309`).
- **Attack path:** an attacker tries email addresses one at a time, or reads the email of a uid they know.
- **Impact:** the attacker learns which emails have accounts, and learns users' emails.
- **Smallest fix:** remove `email` from `user_public`. Return only the uid and a display name from the directory.
- **Validation:** add an emulator test that checks which fields a non-member can read.

### SEC-006 Low (confidence Medium): the receipt fetcher checks one URL parse and requests another (MASVS-NETWORK)
- **Condition:** the code checks the host with `android.net.Uri` (`ReceiptAmountAndQrParser.kt:567-579`) but sends the request with OkHttp (`:582-591`). For a URL such as `https://evil.example\@www.aade.gr/`, the two parsers can return different hosts. This is Inferred from how the libraries parse URLs. I did not run it.
- **Attack path:** a crafted receipt QR makes the app send a GET request to the attacker's host.
- **Impact:** the attacker learns the device IP address. The request carries no credentials.
- **Smallest fix:** parse the URL once with `toHttpUrlOrNull()`. Check that host, and send that same `HttpUrl`.
- **Validation:** add unit tests with URLs that contain a backslash and `@`.

## 5. Critical checks
| Check | Status | Evidence |
|---|---|---|
| No secrets in the working tree | Verified control | Pattern search; `.gitignore:17-20` |
| No secrets in Git history | Unknown | No shell available |
| Backup turned off | Verified control | `AndroidManifest.xml:26` |
| Device-to-device transfer blocked | Unknown | `data_extraction_rules.xml` is not referenced in the manifest |
| Release log removal | Verified control | `proguard-rules.pro:54-59` (removes `v`, `d`, `i`, `w`; keeps `e`) |
| Crash report data cleaned | Verified control | `TelemetryHelper.kt:23-46` |
| PIN storage | Verified control | `AppLockManager.kt:155-165` |
| Server check of email verification | Verified defect | No `email_verified` in `firestore.rules` |
| Owner-only access to private profile | Verified control | `firestore.rules:267-285` |
| Clients cannot change `isPremium` | Verified control | `firestore.rules:57,69,95,105` |
| Directory email linked to identity | Verified defect | SEC-001 |
| Invite code strength | Verified control | `SecureRandom`, 32^8 codes (`QrCodeHelper.kt:42-48`) |
| Invite cancellation | Verified defect | SEC-002 |
| Deep link joins need user action | Verified control | Code is only stored as pending (`OikoNomosHouseholdDelegate.kt:292-295`) |
| Cleartext traffic and trust managers | Verified control | No `networkSecurityConfig`, no custom TrustManager; targetSdk 36 |
| Exported components | Verified control | Services require permissions; reminder receivers are not exported (`AndroidManifest.xml:69-138`) |
| PendingIntent flags | Verified control | All use `FLAG_IMMUTABLE` |
| WebView | Not applicable | No use found |
| Join page input | Verified control | Code is filtered and set with `textContent` (`public/join.html:268-269`) |
| App Check | Verified defect (client) | No provider in release (`build.gradle.kts:121-122`) |
| Gradle wrapper checksum | Verified defect | No `distributionSha256Sum` (`gradle-wrapper.properties`) |
| Dependency advisories | Not verified | No resolved dependency list |

## 6. Required follow-up
- **Live configuration:**
  - Compare the deployed rules with `firestore.rules`.
  - Get the App Check enforcement state.
  - Get the Auth providers and the email enumeration protection setting.
  - Get the API key restrictions.
- **Backend:** find out which process sets `isPremium`, and whether it checks Play purchases or uses real-time developer notifications.
- **Rule tests:** add tests for SEC-001, SEC-002 and SEC-003.
- **Stale test:** `firestore.test.js:101` expects a `users` query to succeed, but `firestore.rules:269` denies `list`. This test probably fails (Inferred).
- **Release artifact:**
  - Check the merged manifest and confirm that the APK has no `.env` values.
  - Confirm that the signing used no default passwords.
  - Keep the R8 mapping file for each release.
- **History:** run a secret scanner on all Git history in an isolated environment.
- **Dependencies:** create a resolved dependency list, then check it against an advisory database.

## General improvements
- Set `FLAG_SECURE` on financial screens so that recent-apps screenshots hide them.
- Call `terminate()` and then `clearPersistence()` on Firestore at sign-out.
- Reference `dataExtractionRules` in the manifest to block device-to-device transfer on Android 12 and later.
- Do account deletion on a server, for example with a function that runs when the Auth account is deleted. The current client steps only log their failures.
- Remove the default signing passwords (DEP-007).
