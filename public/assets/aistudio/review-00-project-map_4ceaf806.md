<!-- review-commit: c4949fcf9492f9e397e2b3a982a63e94cb8ded16 -->
<!-- review-00-project-map.md -->
# Finsay project map (discovery)

**Commit:** `c4949fcf9492f9e397e2b3a982a63e94cb8ded16`. **Scope:** the whole repository, excluding `.ai-review/` and `mobile-review-*`. **Method:** source reading only. I ran no Gradle, wrapper, test or network command.

## 1. Purpose and targets
- **Verified:** Finsay is a single-module Android app (`:app`, `settings.gradle.kts:23`). It is an expense tracker for families and households, written in Kotlin with Jetpack Compose (`app/build.gradle.kts:3-10`).
- **Verified:** Package ID is `com.kynigos.oikonomos`, version 1.1.0 (code 12), minSdk 24, targetSdk 36 (`app/build.gradle.kts:17-21`).
- **Verified:** The app has no Kotlin Multiplatform, desktop or server-side Kotlin target. No Kotlin backend exists in this repository.
- **Verified:** The HTML files are static web pages for Firebase Hosting: `public/` (`firebase.json:2-3`), a copy in `website/`, and two root legal pages. No `WebView` use exists in `app/src`. `ExpenseReportExporter.kt:304` also builds HTML text for an Excel export.
- **Verified:** The backend is a managed Firebase project (Auth, Firestore, Hosting). Only `firestore.rules` and `firebase.json` are in this repository. No Cloud Functions code exists here.

## 2. Components
| Component | Responsibility | Runtime | Entry point | Evidence |
|---|---|---|---|---|
| UI | Compose screens, auth gate, app lock | Device | `MainActivity` | `MainActivity.kt:38,276-294` |
| ViewModel and delegates | State, business rules, Pro gating | Device | `OikoNomosViewModel` | `ui/viewmodel/*` |
| Local database | Room cache, 6 entities, version 15 | Device | `AppDatabase.getDatabase` | `data/AppDatabase.kt:15-26` |
| Sync | Firestore read/write, persistent cache | Device to cloud | `FirestoreSyncRepository.create` | `data/repository/FirestoreSyncRepository.kt:43` |
| Billing | Play subscriptions and lifetime purchase | Device and Google Play | `BillingManager` | `billing/BillingManager.kt:31-35` |
| Bank notification reader | Parses bank notifications into expenses | Device service | `BankNotificationListenerService` | `AndroidManifest.xml:121-129` |
| Reminders, tile, widget | Alarms, quick-settings tile, home widget | Device | Receivers and services | `AndroidManifest.xml:69-118` |
| Receipt tools | ML Kit OCR, QR scan, receipt lookup | Device and allowlisted HTTPS hosts | `ReceiptAmountAndQrParser` | `util/ReceiptAmountAndQrParser.kt:322,569-596` |
| Firestore rules | Access control and 3-tier roles | Google-managed | `firestore.rules` | `firestore.rules:267-436` |
| Hosting pages | Invite landing page, legal pages | Firebase Hosting | `public/join.html` | `firebase.json`, `AndroidManifest.xml:54-61` |

## 3. Main data flow and trust boundaries
**Verified trace: save an expense.**
1. `ManualExpenseDialog` calls `OikoNomosViewModel.saveExpense` (`:1199`).
2. That call goes to `OikoNomosTransactionDelegate.saveExpense` (`:404`).
3. The delegate calls `ExpenseRepository.insertExpense` (`:25`), which writes to Room `finsay_database`.
4. For a household, `syncExpense` then writes `households/{id}/expenses/{docId}`. Otherwise `syncUserExpense` writes `users/{uid}/expenses/{docId}` (`FirestoreTransactionsDelegate.kt:146,219`).
5. Firestore checks the write against `firestore.rules:341-351`.

```mermaid
flowchart LR
 UI[Compose UI] --> VM[ViewModel] --> Room[(Room SQLite)]
 VM -->|TLS B1| FS[(Firestore + Auth)]
 FS --- Rules{{firestore.rules}}
 VM -->|B2| Play[Play Billing]
 VM -->|B3| AADE[Allowlisted receipt hosts]
 Link[web.app/join link] -->|B4| UI
```

**Boundaries:**
- **B1:** the device sends data to Firebase Auth, Firestore, Crashlytics and Performance.
- **B2:** the device talks to Google Play (billing, update, review).
- **B3:** OkHttp sends a GET to HTTPS hosts on `ALLOWED_QR_HOSTS`. Redirects are checked by hand.
- **B4:** deep links `finsay://join` and `https://oikonomos-af58b.web.app/join` enter `MainActivity` (`:252-258`).
- **Unknown:** the speech service that Android selects for voice input may send audio off the device.

**Sensitive decisions:**
- Firestore rules decide roles (`CREATOR`, `EDITOR`, `REGISTAR`), invite joins and the `isPremium` lock.
- The client decides Pro status: `profilePro || playProForCurrentUser` (`OikoNomosStructureDelegate.kt:1495`). No server-side receipt check exists in this repository.
- The client decides app lock (`AppLockManager`) and the free-tier category limits (`OikoNomosViewModel.kt:1398`).

## 4. Build and environment
| Tool | Detected | Evidence | Unknown |
|---|---|---|---|
| Gradle | 9.3.1 | `gradle-wrapper.properties:3` | `gradlew` and `gradle-wrapper.jar` are absent |
| AGP | 9.1.1 | `libs.versions.toml:2` | Required JDK (Inferred: 17 or later) |
| Kotlin | 2.2.10 | `libs.versions.toml:3` | KSP 2.3.6 compatibility |
| Compose BOM | 2024.09.00 | `libs.versions.toml:7` | None |
| Java target | 11 | `app/build.gradle.kts:61-62` | No toolchain pinned |
| Android SDK | compile 36, min 24 | `app/build.gradle.kts:14,18` | SDK path, build-tools |
| Firebase BOM | 34.17.0 | `libs.versions.toml:25` | `app/google-services.json` is absent (`WARN` strategy, `:89`) |
| Secrets | `.env`, ignored | `.env.example`, `.gitignore:17` | Which keys the plugin needs |
| Node and Firebase CLI | None declared | `firestore.test.js:1-6` | No `package.json` |
| CI | None | No `.github/` | Release process |

## 5. Candidate commands (Not run)
- `./gradlew :app:testDebugUnitTest` (Not run; `gradlew` is absent from the repository).
- `./gradlew :app:assembleDebug` (Not run; needs `debug.keystore`, which is ignored by Git).
- `./gradlew :app:bundleRelease` (Not run; needs `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`).
- `firebase emulators:start --only firestore,auth` (Not run; ports 8085 and 9099).
- `node --test firestore.test.js` (Not run; dependencies undeclared).
- `./gradlew :app:connectedDebugAndroidTest` (Not run; needs a device).

## 6. Review map
- **Deployment:** `app/build.gradle.kts`, `app/proguard-rules.pro`, `firebase.json`, `.firebaserc`, `CHANGELOG.md`, `README.md` (stale).
- **Security:** `firestore.rules`, `AndroidManifest.xml`, `res/xml/data_extraction_rules.xml`, `res/xml/backup_rules.xml`, `OikoNomosAuthDelegate.kt`, `OikoNomosHouseholdDelegate.kt`, `QrCodeHelper.kt`, `ReceiptAmountAndQrParser.kt`, `AppLockManager.kt`, `BankNotificationListenerService.kt`.
- **Architecture:** `OikoNomosViewModel.kt` (a large class with six delegates), `data/repository/*`, `data/AppDatabase.kt`.
- **Tests:** `app/src/test/**` (Robolectric, Firestore emulator), `firestore.test.js`, `HouseholdRbacRulesTest.kt`.
- **Quality:** `ui/components/*`, `util/i18n/*`, duplicate HTML in `public/`, `website/` and the repository root.

## Findings
**No Critical or High finding is supported at this stage.**

### F-01 Medium (confidence Medium): destructive Room fallback contradicts the README
- **Evidence:** `AppDatabase.kt:24` sets version 15. `:80-81` adds migrations 12→15 only, then calls `fallbackToDestructiveMigration()`. `README.md:19` says `fallbackToDestructiveMigration(false)`. `exportSchema = false` (`:25`).
- **Condition:** a device upgrades from a database version below 12.
- **Impact:** Room deletes all local tables. Data stays only if Firestore holds a full copy. That is Unknown.
- **Smallest fix:** add the missing migrations, or remove the fallback and test each upgrade path.
- **Validation:** run Room migration tests from each shipped schema version. Enable schema export first.

## General improvements
- Add `gradlew`, the wrapper jar and a `package.json`. Add CI.
- Update the README (it names MarketWise and `MIGRATION_1_2`).
- Remove the default `"android"` signing passwords (`app/build.gradle.kts:29-31`).
- Check Pro status on a server, because the free-tier limits are client-only. This is Inferred.
- Review `data_extraction_rules.xml`: `<cloud-backup/>` has no exclusions. This is Unknown, because `allowBackup="false"`.

## 7. Missing material
- Firebase project settings: Auth providers, App Check, Hosting rollout, database ID and any Cloud Functions.
- Play Console settings and any receipt-validation service.
- `app/google-services.json` handling, `.env` keys and the signing process.
- Owner answers: shipped DB versions below 12, and the speech provider in use.
- JDK version used for releases.
