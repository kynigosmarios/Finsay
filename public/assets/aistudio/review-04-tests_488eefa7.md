<!-- review-commit: c4949fcf9492f9e397e2b3a982a63e94cb8ded16 -->
# Finsay test review

**Commit:** `c4949fcf9492f9e397e2b3a982a63e94cb8ded16`. **Date:** 2026-12-01.
**Scope:** the whole repository, minus `.ai-review/` and `review-*.md`. The only code module is `:app`. The build has a debug and a release type and no flavors.
**Inspected:** all 13 Kotlin test files under `app/src/test` and `app/src/androidTest`. I also read `firestore.test.js`, `firestore.rules`, `app/build.gradle.kts` and `gradle/libs.versions.toml`. I used the three input reports only as navigation aids.
**Limits:** This is a static review. I ran no Gradle, Node, emulator or coverage command. The numbers below come from counting test annotations in source. They are not run results. CI outside this repository is Unknown.

## 1. Test inventory

| Module / target | Type | Meaningful cases | Runner | CI |
|---|---|---|---|---|
| `:app`, pure JVM | Unit | 51 of 52 (`addition_isCorrect` is trivial) | JUnit 4 | None |
| `:app`, Robolectric | Unit | 25 of 28 (3 are smoke tests without assertions) | Robolectric 4.16.1 | None |
| `:app` `HouseholdRbacRulesTest` | Integration (needs Firestore and Auth emulators) | 1 long scenario | Robolectric | None |
| `:app`, `androidTest` | Instrumented | 0 (only checks the package name) | AndroidJUnit4 | None |
| Root `firestore.test.js` | Rules contract | 14 tests, 3 stale (TST-002) | `node:test` | None |

- **Verified:** No Compose UI, accessibility, migration, end-to-end or coroutine test exists. `kotlinx-coroutines-test` and `compose.ui.test` are declared (`app/build.gradle.kts:140,144`), but no test uses them.
- **Verified:** No mock library exists. Tests call real code on in-memory data. Mocks therefore hide nothing.
- **Verified:** No CI file, `gradlew` or `package.json` exists.

## 2. Coverage evidence

| Module | Metric | Result | Source | Freshness | Exclusions |
|---|---|---|---|---|---|
| `:app` | Line | Not measured | None | None | None |
| `:app` | Branch | Not measured | None | None | None |
| Rules | Rule coverage | Not measured | None | None | None |

- **Verified:** No JaCoCo or Kover plugin, setting or report exists. No `build/` output exists.
- **Required change:** Turn on unit-test coverage for the debug build type (`enableUnitTestCoverage = true`) and add the `jacoco` plugin, or add Kover. Robolectric tests need the JaCoCo option that includes classes without a source location. This is Inferred.

## 3. Findings

### TST-001 High (confidence Medium): the only automatic gate cannot give a reliable result
- **Condition:** Someone runs `:app:testDebugUnitTest` without both emulators.
- **Evidence:**
  - `HouseholdRbacRulesTest.kt:20` is in the unit-test source set.
  - `FirestoreEmulatorTestBase.kt:91-93` needs ports 8085 and 9099.
  - `app/build.gradle.kts:158` sets `failFast = true`.
  - No CI file exists, and `gradlew` is absent.
- **Impact:** One failure can stop the remaining tests. No test gate guards a release (DEP-001). The test result is Inferred, not run.
- **Unknown:** `ColdReopenCrashProtectionTest.kt:230,302` calls `FirebaseApp.initializeApp(app)`. This may need `google-services.json`, which is absent.
- **Smallest fix:** Move the emulator test to its own task or source set. Add a CI job. Add the wrapper.
- **Validation:** Run the unit task on a clean checkout with no emulator. Expect a pass.

### TST-002 High (confidence High): the rules suite is stale and misses three open security findings
- **Condition:** Someone runs `firestore.test.js` against `firestore.rules`.
- **Evidence (Verified by reading; not run):**
  - `firestore.test.js:101-102` expects a `users` query to succeed. `firestore.rules:269` sets `allow list: if false`. Line 643 repeats this.
  - `firestore.test.js:404` writes a goal without `currentAmount`. `firestore.rules:240` requires it.
  - No `package.json` declares `@firebase/rules-unit-testing`.
  - No test covers SEC-001 (`user_directory`), SEC-002 (invite reuse) or SEC-003 (`createdByUid`).
- **Impact:** The only server access control has a broken suite. Defects in it go unseen.
- **Smallest fix:** Fix the three tests. Add `package.json`. Add the tests from section 4, items 1-3.
- **Validation:** Run `firebase emulators:exec` and expect 14 passes.

### TST-003 Medium (confidence High): the Kotlin rules test is one scenario and accepts the SEC-001 trust model
- **Evidence:**
  - `HouseholdRbacRulesTest.kt:22-45` writes `user_directory` as the user, with a client-set `emailVerifiedConfirmed`.
  - Line 216 compares a constant with itself and cannot fail.
  - One test holds about 170 lines. The first failure hides the later checks.
- **Impact:** The test treats the unsafe directory write as valid.
- **Smallest fix:** Seed with rules disabled. Split the test by role. Delete line 216.
- **Validation:** Run the class. Each denial case fails when you change the rule.

### TST-004 Medium (confidence High): no test guards the local data-loss path
- **Evidence:** `AppDatabase.kt:24-25,81` has version 15, `exportSchema = false` and a destructive fallback. No test refers to `AppDatabase`. No `room-testing` dependency or `schemas/` folder exists.
- **Impact:** DEP-004 can reach users without warning.
- **Smallest fix:** Export schemas. Add `MigrationTestHelper` tests.
- **Validation:** Open the migrated database. Expect all rows.

### TST-005 Medium (confidence High): core flows have no test
- **Evidence:** No test file refers to `AppLockManager`, the auth delegate, `ExpenseRepository`, invite join, account deletion or the receipt fetch (`ReceiptAmountAndQrParser.kt:562-599`). `BillingManager` has only a smoke call (`ColdReopenCrashProtectionTest.kt:215-221`).
- **Missing failure cases:** expired token, `PERMISSION_DENIED`, offline write, timeout, retry, duplicate request, cancellation, process recreation.
- **Impact:** The save flow in the project map has no assertion past the pure helpers.
- **Smallest fix:** Add the tests in section 4.
- **Validation:** Each test fails when you remove its guard.

### TST-006 Medium (confidence High): some tests cannot fail meaningfully
- **Evidence:**
  - `ExampleUnitTest.kt:14-16` asserts `2 + 2`.
  - `ExampleInstrumentedTest.kt:17-21` is the generated sample.
  - `ColdReopenCrashProtectionTest.kt:216,314` assert only non-null.
  - `ColdReopenCrashProtectionTest.kt:218-224` and `StartupSafetyAndRemindersTest.kt:224-253` assert nothing.
  - `ColdReopenCrashProtectionTest.kt:247-256` checks field declaration order and mirrors the implementation.
- **Impact:** These tests add count without protection.
- **Smallest fix:** Delete the samples. Add an observable assertion to each smoke test.
- **Validation:** Break the code on purpose. Each test must fail.

### TST-007 Low (confidence Medium): time and shared state
- **Evidence:** Tests call `Calendar.getInstance()` with the default time zone (`NewFeaturesUnitTest.kt:109-128`). `BankNotificationHolder` is a global object that tests clear by hand (`ExampleUnitTest.kt:965,971`). No `@After` exists.
- **Impact:** A time-zone change or an early failure can cause flaky results.
- **Smallest fix:** Set a fixed zone. Reset shared state in `@After`.
- **Validation:** Run the suite under two time zones.

### TST-008 Low (confidence Medium): fixtures hold card fragments
- **Evidence:** `ExampleUnitTest.kt:838,842,905` contain partial card numbers and `8483`.
- **Impact:** Possible personal data in the repository. Whether it is real is Unknown.
- **Smallest fix:** Replace it with fake values.
- **Validation:** Search the test sources for the digits.

## 4. Ten highest-value missing tests

| # | Risk | Input or failure | Expected result | Level |
|---|---|---|---|---|
| 1 | SEC-001 | User A writes `user_directory/<B email>` | `PERMISSION_DENIED` | Rules emulator |
| 2 | SEC-002 | Removed member reuses the invite; REGISTAR leaves, then rejoins as EDITOR | Both denied | Rules emulator |
| 3 | SEC-003 | REGISTAR sets another `createdByUid` or writes `monthly_totals` | Denied | Rules emulator |
| 4 | DEP-004 | Open a version 12 and a version 11 database | Rows kept, or a clear failure | Instrumented migration |
| 5 | SEC-006 | URL `https://evil.example\@www.aade.gr/` | No request to the other host | Unit with a local web server |
| 6 | PIN bypass | Wrong PIN, correct PIN | False, then true; no plain PIN in preferences | Robolectric unit |
| 7 | Sync loss | Firestore write fails with `UNAVAILABLE` or `PERMISSION_DENIED` after Room insert | Row kept; user sees pending state; retry makes no duplicate | Unit with `runTest` and a fake |
| 8 | Partial deletion | One step of account deletion fails (`FirestoreHouseholdDelegate.kt:854-975`) | User sees failure; Auth account stays | Unit with a fake |
| 9 | Duplicate join | Same invite sent twice, or expired | One member only; expired is rejected | Rules emulator plus unit |
| 10 | Pro status | Purchase, then expiry or cancel | Pro on, then off | Unit with a fake billing client |

## 5. Local execution plan

**Prerequisites:** JDK 17 or later (Inferred). Android SDK platform 36. Gradle 9.3.1 installed by hand. `app/google-services.json` from the owner. Node and the Firebase CLI for rules tests. All commands are Not run.

| Goal | Command | Report path | Proven by config? |
|---|---|---|---|
| Unit tests | `gradle :app:testDebugUnitTest` | `app/build/reports/tests/testDebugUnitTest/` | Task name: AGP default, unverified |
| Without emulator | Same task, with `--tests` for each of the 11 classes in `com.example` | Same | Unverified |
| Emulators | `firebase emulators:start --only firestore,auth` | None | Ports in `firebase.json` |
| Rules tests | `firebase emulators:exec --only firestore "node --test firestore.test.js"` | Console | Needs `npm install @firebase/rules-unit-testing` |
| Instrumented | `gradle :app:connectedDebugAndroidTest` | `app/build/reports/androidTests/connected/` | Needs a device; unverified |
| Coverage | `gradle :app:createDebugUnitTestCoverageReport` | Unknown | Needs the section 2 change |

**Verification gaps:** the real CI, the JDK version, the effect of `failFast`, and whether Robolectric SDK 36 loads. The i18n test also writes `app/build/i18n_extracted_keys.txt`.
