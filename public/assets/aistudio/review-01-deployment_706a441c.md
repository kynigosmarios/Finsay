<!-- review-commit: c4949fcf9492f9e397e2b3a982a63e94cb8ded16 -->
# Finsay deployment review

**Commit:** `c4949fcf9492f9e397e2b3a982a63e94cb8ded16`
**Scope:** whole repository. I excluded `.ai-review/`, `review-*.md` and `mobile-review-*` from source searches. I read `review-00-project-map.md` as a guide only.
**Inspected:** `app/build.gradle.kts`, `settings.gradle.kts`, `build.gradle.kts`, `gradle/*`, `gradle.properties`, `AndroidManifest.xml`, `proguard-rules.pro`, `firebase.json`, `.firebaserc`, `.gitignore`, `README.md`, `CHANGELOG.md`, `public/join.html`, `AppUpdateChecker.kt`, `AppDatabase.kt`, `FirestoreSyncRepository.kt`, `QrCodeHelper.kt`.
**Limits:** I used source reading only. I ran no build, signing, network or cloud command. Repository files cannot prove the state of Play Console or Firebase. Both are outside this repository.

**Summary:** No Critical or High finding is supported. The release process is undocumented and not automated in the repository. The Medium findings are listed in section 4.

## 1. Delivery explanation

1. **Verified:** One Android module `:app` holds all the app code (`settings.gradle.kts:23`). It uses package ID `com.kynigos.oikonomos`, versionCode 12 and versionName 1.1.0 (`app/build.gradle.kts:17-21`).
2. **Verified:** The build has two types, `debug` and `release`. There are no product flavors. No `src/release` or `src/debug` manifest exists.
3. **Verified:** The `release` type enables R8 and resource shrinking (`:44-45`). It signs with `signingConfigs.release` (`:53`).
4. **Verified:** The release key comes from `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` (`:28-31`). `*.jks` and `*.keystore` are Git-ignored (`.gitignore:19-20`).
5. **Verified:** The README tells the owner to run `gradle bundleRelease` and to upload the AAB to Google Play (`README.md:71-81`). It says "Production (or Closed Testing)".
6. **Unknown:** The Play track in use, the staged rollout percentage and the use of Play App Signing.
7. **Verified:** The app has Play Billing (`BillingManager`) and Play In-App Update (`AppUpdateChecker.kt:33`). `join.html:150` links to the Play listing. These point to Play as the main channel.
8. **Verified:** `AppUpdateChecker` only shows a banner when Play reports a higher versionCode. The banner opens the Play Store page (`:78-115`). The app does not install updates itself.
9. **Unknown:** Whether anyone sideloads APKs. The repository has no APK distribution step. Update checks fail silently outside Play (`:53-56`).
10. **Verified:** Firebase Auth, Firestore and Hosting run in project `oikonomos-af58b` (`.firebaserc:3`). The app has no custom API server and no Remote Config.

## 2. Deployment inventory

| Component | Artifact | Destination | Trigger | Environment | Evidence |
|---|---|---|---|---|---|
| Android app | AAB (APK is Unknown) | Google Play (track Unknown) | Manual (Inferred) | One `release` type, no flavors | `app/build.gradle.kts:41-58`, `README.md:71-81` |
| Firestore rules | `firestore.rules` | Firebase, database `(default)` | Unknown, no script or CI | One project | `firebase.json:12-17`, `firebase_applet_config.xml:3` |
| Hosting pages | `public/` | `oikonomos-af58b.web.app` | Unknown, no script or CI | One project | `firebase.json:2-11`, `AndroidManifest.xml:60` |
| Auth, Firestore data | Managed service | Firebase | Not applicable | Settings Unknown | `.firebaserc:3` |
| Crashlytics, Performance | SDKs | Firebase | Runtime | Not separated by build type | `app/build.gradle.kts:115-116` |
| Cloud Functions, receipt validation | None in the repository | Unknown | Unknown | Unknown | No source found |

**Runtime content that changes without an app release (Verified):**
- Pages in `public/` can change at any time. The app links to `https://oikonomos-af58b.web.app/join` (`QrCodeHelper.kt:35`).
- Firestore rules and data can change at any time.
- No `WebView`, runtime HTML download, remote configuration or feature-flag SDK exists in `app/src`.

**Configuration sources:**
- The Firebase client config should come from `app/google-services.json`. That file is absent.
- `firestore_database_id` is `(default)`.
- `.env.example` holds only a comment. No `BuildConfig` secret is read in `app/src`.

## 3. Reproduction plan

**Prerequisites (Not run):**
- A JDK. The version is Unknown. JDK 17 or later is Inferred for AGP 9.1.1.
- Android SDK platform 36.
- Gradle 9.3.1 (`gradle-wrapper.properties:3`).
- `app/google-services.json` from the Firebase console, outside this repository.
- The four signing environment variables and the keystore file.

**Commands found:**
- `gradle bundleRelease` (`README.md:73`). Expected output: `app/build/outputs/bundle/release/app-release.aab` (`README.md:76`).
- `./gradlew :app:bundleRelease` fails, because `gradlew` and `gradle-wrapper.jar` are absent.
- No `assembleRelease` command is documented. The APK path is Unknown.
- No Firebase deploy script is documented. Standard `firebase deploy --only hosting` and `--only firestore:rules` match `firebase.json`. This is Inferred.

**Steps outside this repository:**
1. Create or restore the upload key.
2. Add the Firebase config file.
3. Register release SHA-1 and SHA-256 fingerprints in Firebase.
4. Raise `versionCode` above the last uploaded code.
5. Upload the AAB to the chosen Play track.
6. Deploy Hosting and rules if they changed.

## 4. Findings

### DEP-001 Medium (confidence High): no reproducible or gated release path
- **Condition:** `gradlew` and `gradle-wrapper.jar` are absent. No `.github/` CI exists. No `distributionSha256Sum` (`gradle-wrapper.properties`). No `gradle/verification-metadata.xml` or lockfile exists.
- **Impact:** A release depends on the owner's machine and Gradle version. No test, lint or approval step blocks a release. Artifact provenance cannot be checked.
- **Smallest fix:** Commit the wrapper and add `distributionSha256Sum`. Add a CI job that runs unit tests and `bundleRelease`. Add dependency verification.
- **Validation:** Build from a clean clone. Confirm the AAB and the CI log match.

### DEP-002 Medium (confidence Medium): release build can omit the Firebase config
- **Condition:** `missingGoogleServicesStrategy = WARN` (`app/build.gradle.kts:88-90`). `app/google-services.json` is absent and is not Git-ignored (`app/.gitignore:1`).
- **Impact (Inferred):** The build can finish without Firebase settings. The app then fails at the first Firebase call. A file with the wrong project ID is not caught either.
- **Smallest fix:** Use the `ERROR` strategy for the release task. Inject the file from CI secrets. Ignore it in Git.
- **Validation:** Build without the file and confirm failure. Inspect the AAB for the expected project ID.

### DEP-003 Medium (confidence Medium): release signing falls back to default values
- **Condition:** The key path and passwords default to `my-upload-key.jks` and `"android"` (`app/build.gradle.kts:28-31`). The debug passwords are hard-coded (`:33-38`).
- **Impact:** A forgotten environment variable can sign a release with an unintended key. Weak default passwords can protect a real key. Use of Play App Signing is Unknown. If it is not enabled, this key is the permanent app key.
- **Smallest fix:** Fail the release build when any signing variable is missing. Remove the default passwords.
- **Validation:** Run the release task without variables and confirm it fails.

### DEP-004 Medium (confidence Medium): update path can wipe the local database
- **Condition:** The code has migrations 12→15 only. It calls `fallbackToDestructiveMigration()` (`AppDatabase.kt:80-81`). `exportSchema = false` (`:25`).
- **Impact:** An update from a database below version 12, or a downgrade, deletes all local tables. Play cannot install a lower versionCode over an installed one. The only recovery is a forward fix with a higher versionCode. Whether Firestore holds a full copy is Unknown.
- **Smallest fix:** Add the missing migrations. Export schemas. Remove the fallback once tested.
- **Validation:** Run Room migration tests from each shipped version.

### DEP-005 Low (confidence Medium): App Links verification file is missing
- **Condition:** The manifest uses `autoVerify="true"` for `oikonomos-af58b.web.app/join` (`AndroidManifest.xml:54-61`). The repository has no `.well-known/assetlinks.json`. The Hosting ignore rule `**/.*` (`firebase.json:7`) would skip such a folder if it were added to `public/` (Inferred).
- **Impact:** The https invite link may open the browser instead of the app. `join.html` has a `finsay://` fallback (`join.html:333-336`). Live state is Unknown.
- **Smallest fix:** Serve `assetlinks.json` with the Play signing fingerprint. Change the ignore rule if needed.
- **Validation:** Request the live file. Check the verification state with `adb shell pm get-app-links`.

### DEP-006 Medium (confidence Medium): one Firebase project, with no staging or deploy control
- **Condition:** `.firebaserc` names one project. `firebase.json` has emulator settings only. No script or CI deploys rules or Hosting.
- **Impact:** A rules or Hosting change goes live for all installed versions at once. Old app versions cannot be updated at the same time. The repository shows no staging step, no review and no rollback.
- **Smallest fix:** Add a staging project alias. Run the rules tests before each deploy. Keep the previous rules version for rollback.
- **Validation:** Deploy to staging first. Run `firestore.test.js` with the emulator.

## 5. Verification gaps

- **Play Console:** active track, staged rollout percentage, App Signing status, released versionCodes, pre-launch reports. Provide screenshots or an export.
- **Signing:** the upload key fingerprint and who holds the key. Do not share the key itself.
- **Firebase:** Hosting release history, the live `assetlinks.json`, current deployed rules, App Check state, Auth providers, any Cloud Functions, backup and restore settings.
- **Crash monitoring:** whether the Crashlytics mapping file uploads for release builds. Provide a Play or Crashlytics deobfuscation record.
- **CI:** the real release command, JDK version and approval steps, if any exist outside this repository.
- **Database history:** the oldest database version still installed, and whether a Firestore copy is complete.

## General improvements

- Update the README. It names MarketWise and a different Firebase project (`README.md:50,69,80`).
- Add changelog entries for 1.0.7, 1.0.8 and 1.1.0. The newest entry is 1.0.9. It says "Build 11", but the commit message says versionCode 10.
- Remove the duplicate HTML copies in `website/` and the repository root. Only `public/` is deployed.
- Narrow the broad R8 keep rules (`proguard-rules.pro:37-51`) when size matters.
