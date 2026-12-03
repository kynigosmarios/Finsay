## Findings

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


## Current defects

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

## Architecture Decision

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
