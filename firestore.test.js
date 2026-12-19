const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CREATOR_UID = "creator_uid";
const EDITOR_UID = "editor_uid";
const REGISTAR_UID = "registar_uid";
const OUTSIDER_UID = "outsider_uid";
const HOUSEHOLD_ID = "hh_shared_1";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

async function seedSharedHousehold() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(CREATOR_UID).set({
      uid: CREATOR_UID,
      email: "creator@example.com",
      displayName: "Creator User",
      emailVerifiedConfirmed: true,
    });
    await db.collection("users").doc(EDITOR_UID).set({
      uid: EDITOR_UID,
      email: "editor@example.com",
      displayName: "Editor User",
      emailVerifiedConfirmed: true,
    });
    await db.collection("users").doc(REGISTAR_UID).set({
      uid: REGISTAR_UID,
      email: "registar@example.com",
      displayName: "Registar User",
      emailVerifiedConfirmed: true,
    });
    await db.collection("households").doc(HOUSEHOLD_ID).set({
      id: HOUSEHOLD_ID,
      name: "Οικογένεια",
      ownerId: CREATOR_UID,
      inviteCode: "OIKO-1234",
      memberUids: [CREATOR_UID, EDITOR_UID, REGISTAR_UID],
      invitedEmails: ["editor@example.com", "registar@example.com"],
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "EDITOR",
        [REGISTAR_UID]: "REGISTAR",
      },
      memberEmails: {
        [EDITOR_UID]: "editor@example.com",
        [REGISTAR_UID]: "registar@example.com",
      },
      memberNames: {
        [EDITOR_UID]: "Editor User",
        [REGISTAR_UID]: "Registar User",
      },
    });
  });
}

test("Unauthenticated user cannot read users or households or subcollections", async () => {
  await seedSharedHousehold();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(CREATOR_UID).get());
  await assertFails(unauthDb.collection("households").doc(HOUSEHOLD_ID).get());
  await assertFails(unauthDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").get());
  await assertFails(unauthDb.collection("households").doc(HOUSEHOLD_ID).collection("members").get());
});

test("Authenticated user cannot query/enumerate /users, can exact-get /user_directory/{email}, and cannot overwrite another user's profile", async () => {
  await seedSharedHousehold();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("user_directory").doc("editor@example.com").set({
      uid: EDITOR_UID,
      email: "editor@example.com",
      displayName: "Editor User",
      emailVerifiedConfirmed: true,
    });
  });
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID).firestore();
  // Exact lookup via user_directory succeeds; listing user_directory fails
  await assertSucceeds(creatorDb.collection("user_directory").doc("editor@example.com").get());
  await assertFails(creatorDb.collection("user_directory").get());
  // Direct cross-user read and all queries on /users must be denied
  await assertFails(creatorDb.collection("users").doc(EDITOR_UID).get());
  await assertFails(
    creatorDb.collection("users").where("email", "==", "editor@example.com").limit(1).get()
  );
  await assertFails(creatorDb.collection("users").get());
  await assertFails(creatorDb.collection("users").limit(5).get());
  await assertFails(
    creatorDb.collection("users").doc(EDITOR_UID).set({ displayName: "Hacked" }, { merge: true })
  );
});

test("Creator can create, rename, share, update roles, and delete household", async () => {
  await seedSharedHousehold();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID).firestore();

  await assertSucceeds(
    creatorDb.collection("households").doc("hh_new").set({
      id: "hh_new",
      name: "Νέο",
      ownerId: CREATOR_UID,
      inviteCode: "OIKO-9999",
      memberUids: [CREATOR_UID],
      memberRoles: { [CREATOR_UID]: "CREATOR" },
    })
  );

  await assertSucceeds(
    creatorDb.collection("households").doc(HOUSEHOLD_ID).update({
      name: "Ανανεωμένο",
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "REGISTAR",
        [REGISTAR_UID]: "EDITOR",
      },
    })
  );

  await assertSucceeds(
    creatorDb.collection("households").doc("hh_new").delete()
  );
});

test("Editor can CRUD expenses, incomes, members, and categories, but cannot rename or delete household", async () => {
  await seedSharedHousehold();
  const editorDb = testEnv.authenticatedContext(EDITOR_UID).firestore();
  const hRef = editorDb.collection("households").doc(HOUSEHOLD_ID);

  await assertSucceeds(hRef.collection("expenses").doc("e1").set({ title: "Coffee", amount: 3.5 }));
  await assertSucceeds(hRef.collection("expenses").doc("e1").update({ title: "Espresso", amount: 4.0 }));
  await assertSucceeds(hRef.collection("expenses").doc("e1").delete());

  await assertSucceeds(hRef.collection("incomes").doc("i1").set({ title: "Bonus", amount: 200 }));
  await assertSucceeds(hRef.collection("incomes").doc("i1").update({ title: "Bonus 2", amount: 250 }));
  await assertSucceeds(hRef.collection("incomes").doc("i1").delete());

  await assertSucceeds(hRef.collection("members").doc("m1").set({ name: "Maria", role: "Γονέας" }));
  await assertSucceeds(hRef.collection("members").doc("m1").update({ name: "Maria K." }));
  await assertSucceeds(hRef.collection("members").doc("m1").delete());

  await assertSucceeds(hRef.collection("categories").doc("c1").set({ name: "Market", iconKey: "cart" }));
  await assertSucceeds(hRef.collection("categories").doc("c1").update({ name: "Supermarket" }));
  await assertSucceeds(hRef.collection("categories").doc("c1").delete());

  await assertFails(hRef.update({ name: "Renamed By Editor" }));
  await assertFails(hRef.delete());
});

test("Registar can CRUD expenses and incomes and read members/categories, but CANNOT write members/categories or household settings", async () => {
  await seedSharedHousehold();
  const registarDb = testEnv.authenticatedContext(REGISTAR_UID).firestore();
  const hRef = registarDb.collection("households").doc(HOUSEHOLD_ID);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminH = ctx.firestore().collection("households").doc(HOUSEHOLD_ID);
    await adminH.collection("members").doc("m_seed").set({ name: "Dad", role: "Γονέας" });
    await adminH.collection("categories").doc("c_seed").set({ name: "Food", iconKey: "food" });
  });

  // Read allowed
  await assertSucceeds(hRef.get());
  await assertSucceeds(hRef.collection("members").get());
  await assertSucceeds(hRef.collection("categories").get());

  // Expenses & Incomes CRUD allowed when createdByUid matches caller
  await assertSucceeds(
    hRef.collection("expenses").doc("e_reg").set({ title: "Bread", amount: 2.0, createdByUid: REGISTAR_UID })
  );
  await assertSucceeds(hRef.collection("expenses").doc("e_reg").update({ title: "Bakery", amount: 2.5 }));
  await assertSucceeds(hRef.collection("expenses").doc("e_reg").delete());

  await assertSucceeds(
    hRef.collection("incomes").doc("i_reg").set({ title: "Gift", amount: 50, createdByUid: REGISTAR_UID })
  );
  await assertSucceeds(hRef.collection("incomes").doc("i_reg").update({ title: "Gift 2", amount: 60 }));
  await assertSucceeds(hRef.collection("incomes").doc("i_reg").delete());

  // Members & Categories CRUD strictly denied
  await assertFails(hRef.collection("members").doc("m_new").set({ name: "Intruder", role: "Άλλο" }));
  await assertFails(hRef.collection("members").doc("m_seed").update({ name: "Dad Renamed" }));
  await assertFails(hRef.collection("members").doc("m_seed").delete());

  await assertFails(hRef.collection("categories").doc("c_new").set({ name: "Gaming", iconKey: "cart" }));
  await assertFails(hRef.collection("categories").doc("c_seed").update({ name: "Food Edited" }));
  await assertFails(hRef.collection("categories").doc("c_seed").delete());

  // Cannot escalate own role or rename/delete household
  await assertFails(
    hRef.update({
      name: "Hijacked",
    })
  );
  await assertFails(
    hRef.update({
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "EDITOR",
        [REGISTAR_UID]: "CREATOR",
      },
    })
  );
  await assertFails(hRef.delete());

  // Cannot remove self (leave household) — ONLY creator can remove users
  await assertFails(
    hRef.update({
      memberUids: [CREATOR_UID, EDITOR_UID],
    })
  );
  // Cannot downgrade/change own role to EDITOR
  await assertFails(
    hRef.update({
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "EDITOR",
        [REGISTAR_UID]: "EDITOR",
      },
    })
  );
});

test("Editor CANNOT change own role, change others' roles, remove self, or remove others; ONLY creator can", async () => {
  await seedSharedHousehold();
  const editorDb = testEnv.authenticatedContext(EDITOR_UID).firestore();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID).firestore();
  const editorH = editorDb.collection("households").doc(HOUSEHOLD_ID);
  const creatorH = creatorDb.collection("households").doc(HOUSEHOLD_ID);

  // Editor cannot change own role to REGISTAR or CREATOR
  await assertFails(
    editorH.update({
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "REGISTAR",
        [REGISTAR_UID]: "REGISTAR",
      },
    })
  );
  await assertFails(
    editorH.update({
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "CREATOR",
        [REGISTAR_UID]: "REGISTAR",
      },
    })
  );

  // Editor cannot remove self or another user from memberUids
  await assertFails(
    editorH.update({
      memberUids: [CREATOR_UID, REGISTAR_UID],
    })
  );
  await assertFails(
    editorH.update({
      memberUids: [CREATOR_UID, EDITOR_UID],
    })
  );

  // Creator CAN change roles and remove users
  await assertSucceeds(
    creatorH.update({
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "REGISTAR",
        [REGISTAR_UID]: "EDITOR",
      },
    })
  );
  await assertSucceeds(
    creatorH.update({
      memberUids: [CREATOR_UID, EDITOR_UID],
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "REGISTAR",
      },
    })
  );
});

test("CREATOR, EDITOR, and REGISTAR can each set multiple default payers for themselves, but non-owners cannot modify others or roles", async () => {
  await seedSharedHousehold();
  const creatorH = testEnv.authenticatedContext(CREATOR_UID).firestore().collection("households").doc(HOUSEHOLD_ID);
  const editorH = testEnv.authenticatedContext(EDITOR_UID).firestore().collection("households").doc(HOUSEHOLD_ID);
  const registarH = testEnv.authenticatedContext(REGISTAR_UID).firestore().collection("households").doc(HOUSEHOLD_ID);

  // Creator sets 2 default payers for self
  await assertSucceeds(
    creatorH.update({
      [`memberDefaultPayers.${CREATOR_UID}`]: "10,20",
      updatedAt: new Date(),
    })
  );

  // Editor sets 2+ default payers for self
  await assertSucceeds(
    editorH.update({
      [`memberDefaultPayers.${EDITOR_UID}`]: "10,20,30",
      updatedAt: new Date(),
    })
  );

  // Registar sets 2 default payers for self, and can clear to ""
  await assertSucceeds(
    registarH.update({
      [`memberDefaultPayers.${REGISTAR_UID}`]: "20,30",
      updatedAt: new Date(),
    })
  );
  await assertSucceeds(
    registarH.update({
      [`memberDefaultPayers.${REGISTAR_UID}`]: "",
      updatedAt: new Date(),
    })
  );

  // Non-owners CANNOT modify another user's default payers
  await assertFails(
    editorH.update({
      [`memberDefaultPayers.${CREATOR_UID}`]: "30",
      updatedAt: new Date(),
    })
  );
  await assertFails(
    registarH.update({
      [`memberDefaultPayers.${EDITOR_UID}`]: "10",
      updatedAt: new Date(),
    })
  );

  // Non-owners CANNOT piggyback role or memberUids changes onto a default payer update
  await assertFails(
    registarH.update({
      [`memberDefaultPayers.${REGISTAR_UID}`]: "10,20",
      memberUids: [CREATOR_UID, EDITOR_UID],
    })
  );
  await assertFails(
    editorH.update({
      [`memberDefaultPayers.${EDITOR_UID}`]: "10,20",
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "CREATOR",
        [REGISTAR_UID]: "REGISTAR",
      },
    })
  );

  // Creator CAN still assign default payers for shared users
  await assertSucceeds(
    creatorH.update({
      [`memberDefaultPayers.${REGISTAR_UID}`]: "10,30",
      updatedAt: new Date(),
    })
  );
});

test("Outsider cannot read or write any household data", async () => {
  await seedSharedHousehold();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const hRef = outsiderDb.collection("households").doc(HOUSEHOLD_ID);

  await assertFails(hRef.get());
  await assertFails(hRef.collection("expenses").get());
  await assertFails(hRef.collection("expenses").doc("e_x").set({ title: "Bad", amount: 1 }));
  await assertFails(hRef.collection("members").doc("m_x").set({ name: "Bad" }));
  await assertFails(hRef.collection("categories").doc("c_x").set({ name: "Bad" }));
  await assertFails(hRef.collection("activity").get());
  await assertFails(
    hRef.collection("activity").doc("a_x").set({
      actorUid: OUTSIDER_UID,
      actionType: "EXPENSE_ADDED",
      summaryEl: "Fake",
    })
  );
});

test("Savings goals and recurring expenses allow CREATOR/EDITOR writes and block REGISTAR writes", async () => {
  await seedSharedHousehold();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID).firestore();
  const editorDb = testEnv.authenticatedContext(EDITOR_UID).firestore();
  const registarDb = testEnv.authenticatedContext(REGISTAR_UID).firestore();

  const creatorH = creatorDb.collection("households").doc(HOUSEHOLD_ID);
  const editorH = editorDb.collection("households").doc(HOUSEHOLD_ID);
  const registarH = registarDb.collection("households").doc(HOUSEHOLD_ID);

  await assertSucceeds(
    creatorH.collection("savings_goals").doc("g1").set({ title: "Trip", targetAmount: 1000, currentAmount: 0 })
  );
  await assertSucceeds(editorH.collection("savings_goals").doc("g1").update({ currentAmount: 250 }));
  await assertSucceeds(registarH.collection("savings_goals").get());
  await assertFails(
    registarH.collection("savings_goals").doc("g2").set({ title: "Blocked", targetAmount: 100, currentAmount: 0 })
  );
  await assertFails(registarH.collection("savings_goals").doc("g1").update({ currentAmount: 500 }));
  await assertFails(registarH.collection("savings_goals").doc("g1").delete());

  await assertSucceeds(creatorH.collection("recurring_expenses").doc("r1").set({ title: "Rent", amount: 600 }));
  await assertSucceeds(editorH.collection("recurring_expenses").doc("r1").update({ amount: 650 }));
  await assertSucceeds(registarH.collection("recurring_expenses").get());
  await assertFails(registarH.collection("recurring_expenses").doc("r2").set({ title: "Blocked", amount: 50 }));
  await assertFails(registarH.collection("recurring_expenses").doc("r1").update({ amount: 700 }));
  await assertFails(registarH.collection("recurring_expenses").doc("r1").delete());
});

test("Household activity log allows member append with matching actorUid and blocks spoofing/modification", async () => {
  await seedSharedHousehold();
  const registarDb = testEnv.authenticatedContext(REGISTAR_UID).firestore();
  const editorDb = testEnv.authenticatedContext(EDITOR_UID).firestore();

  const regAct = registarDb.collection("households").doc(HOUSEHOLD_ID).collection("activity");
  const edAct = editorDb.collection("households").doc(HOUSEHOLD_ID).collection("activity");

  await assertSucceeds(
    regAct.doc("act_1").set({
      actorUid: REGISTAR_UID,
      actorName: "Registar User",
      actionType: "EXPENSE_ADDED",
      targetType: "EXPENSE",
      summaryEl: "Καταχώρησε έξοδο Καφές",
      summaryEn: "Added expense Coffee",
      amount: 3.5,
      createdAt: Date.now(),
    })
  );

  await assertSucceeds(edAct.get());

  // Spoofed actorUid rejected
  await assertFails(
    regAct.doc("act_spoof").set({
      actorUid: CREATOR_UID,
      actionType: "EXPENSE_ADDED",
      summaryEl: "Spoof",
    })
  );

  // Update or delete rejected (append-only)
  await assertFails(regAct.doc("act_1").update({ summaryEl: "Tampered" }));
  await assertFails(edAct.doc("act_1").delete());
});

test("phone_password_resets collection is completely locked for both unauthenticated and authenticated clients", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const authDb = testEnv.authenticatedContext(CREATOR_UID).firestore();

  await assertFails(unauthDb.collection("phone_password_resets").doc("6900000000").set({ code: "123456" }));
  await assertFails(unauthDb.collection("phone_password_resets").doc("6900000000").get());
  await assertFails(authDb.collection("phone_password_resets").doc("6900000000").set({ code: "123456" }));
  await assertFails(authDb.collection("phone_password_resets").doc("6900000000").get());
});

test("Clients cannot self-grant or tamper with isPremium on /users or /households, while normal updates succeed", async () => {
  await seedSharedHousehold();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID).firestore();
  const newUserUid = "new_user_uid";
  const newUserDb = testEnv.authenticatedContext(newUserUid).firestore();

  // Cannot create a user profile with isPremium: true
  await assertFails(
    newUserDb.collection("users").doc(newUserUid).set({
      uid: newUserUid,
      email: "new@example.com",
      displayName: "New User",
      isPremium: true,
    })
  );

  // Can create a user profile with isPremium: false
  await assertSucceeds(
    newUserDb.collection("users").doc(newUserUid).set({
      uid: newUserUid,
      email: "new@example.com",
      displayName: "New User",
      isPremium: false,
    })
  );

  // Cannot update own user profile to escalate isPremium to true
  await assertFails(
    newUserDb.collection("users").doc(newUserUid).update({ isPremium: true })
  );
  await assertFails(
    creatorDb.collection("users").doc(CREATOR_UID).set({ isPremium: true }, { merge: true })
  );

  // Normal user profile update still succeeds
  await assertSucceeds(
    creatorDb.collection("users").doc(CREATOR_UID).set({ displayName: "Creator Updated" }, { merge: true })
  );

  // Cannot create a household with isPremium: true
  await assertFails(
    creatorDb.collection("households").doc("hh_fake_pro").set({
      id: "hh_fake_pro",
      name: "Fake Pro",
      ownerId: CREATOR_UID,
      inviteCode: "OIKO-7777",
      memberUids: [CREATOR_UID],
      memberRoles: { [CREATOR_UID]: "CREATOR" },
      isPremium: true,
    })
  );

  // Cannot update existing household to set isPremium: true
  await assertFails(
    creatorDb.collection("households").doc(HOUSEHOLD_ID).update({ isPremium: true })
  );

  // Normal household rename still succeeds
  await assertSucceeds(
    creatorDb.collection("households").doc(HOUSEHOLD_ID).update({ name: "Renamed Safely" })
  );
});

test("Sensitive profile PII lives exclusively in owner-only /users/{uid}/private/profile and is blocked on /users/{uid}", async () => {
  await seedSharedHousehold();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID).firestore();
  const editorDb = testEnv.authenticatedContext(EDITOR_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const newUid = "privacy_new_uid";
  const newDb = testEnv.authenticatedContext(newUid).firestore();

  // 1. Creating a user profile with sensitive PII on root /users/{uid} must FAIL
  await assertFails(
    newDb.collection("users").doc(newUid).set({
      uid: newUid,
      email: "privacy@example.com",
      displayName: "Privacy User",
      phoneNumber: "+306900000000",
      birthDate: "01/01/1990",
      occupation: "Engineer",
      city: "Athens",
    })
  );

  // 2. Creating clean public profile on /users/{uid} + private PII in /users/{uid}/private/profile must SUCCEED
  await assertSucceeds(
    newDb.collection("users").doc(newUid).set({
      uid: newUid,
      email: "privacy@example.com",
      displayName: "Privacy User",
      firstName: "Privacy",
      lastName: "User",
      isPremium: false,
    })
  );
  await assertSucceeds(
    newDb.collection("users").doc(newUid).collection("private").doc("profile").set({
      phoneNumber: "+306900000000",
      birthDate: "01/01/1990",
      occupation: "Engineer",
      city: "Athens",
    })
  );

  // 3. Owner can read and update their own /users/{uid}/private/profile
  await assertSucceeds(
    newDb.collection("users").doc(newUid).collection("private").doc("profile").get()
  );
  await assertSucceeds(
    newDb.collection("users").doc(newUid).collection("private").doc("profile").update({
      city: "Thessaloniki",
    })
  );

  // 4. Other authenticated users (even household members) and unauthenticated users CANNOT read or write /users/{uid}/private/profile
  await assertFails(
    creatorDb.collection("users").doc(newUid).collection("private").doc("profile").get()
  );
  await assertFails(
    editorDb.collection("users").doc(newUid).collection("private").doc("profile").get()
  );
  await assertFails(
    outsiderDb.collection("users").doc(newUid).collection("private").doc("profile").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(newUid).collection("private").doc("profile").get()
  );
  await assertFails(
    outsiderDb.collection("users").doc(newUid).collection("private").doc("profile").set({ city: "Hacked" })
  );

  // 5. Updating /users/{uid} to add sensitive PII must FAIL
  await assertFails(
    newDb.collection("users").doc(newUid).update({ phoneNumber: "+306911111111" })
  );
  await assertFails(
    newDb.collection("users").doc(newUid).set({ city: "Athens" }, { merge: true })
  );

  // 6. Legacy migration: existing user with legacy PII on /users/{uid} can migrate to /private/profile and scrub root fields
  const legacyUid = "legacy_user_uid";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(legacyUid).set({
      uid: legacyUid,
      email: "legacy@example.com",
      displayName: "Legacy User",
      phoneNumber: "+306922222222",
      birthDate: "15/05/1988",
      occupation: "Teacher",
      city: "Patras",
    });
  });
  const legacyDb = testEnv.authenticatedContext(legacyUid).firestore();
  await assertSucceeds(
    legacyDb.collection("users").doc(legacyUid).collection("private").doc("profile").set({
      phoneNumber: "+306922222222",
      birthDate: "15/05/1988",
      occupation: "Teacher",
      city: "Patras",
    })
  );
  // Pre-migration unrelated preference update still succeeds
  await assertSucceeds(
    legacyDb.collection("users").doc(legacyUid).set({ themeMode: "DARK" }, { merge: true })
  );
  // Deleting legacy PII fields from root via rewrite without those keys succeeds
  await assertSucceeds(
    legacyDb.collection("users").doc(legacyUid).set({
      uid: legacyUid,
      email: "legacy@example.com",
      displayName: "Legacy User",
      themeMode: "DARK",
    })
  );

  // 7. Household sharing email lookup is blocked on /users/{uid} and served via /user_directory/{email}
  await assertFails(
    creatorDb.collection("users").where("email", "==", "privacy@example.com").limit(1).get()
  );
  const newVerifiedDb = testEnv.authenticatedContext(newUid, {
    email: "privacy@example.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    newVerifiedDb.collection("user_directory").doc("privacy@example.com").set({
      uid: newUid,
      email: "privacy@example.com",
      displayName: "Privacy User",
      emailVerifiedConfirmed: true,
    })
  );
  await assertSucceeds(
    creatorDb.collection("user_directory").doc("privacy@example.com").get()
  );

  // 8. Owner can delete /users/{uid}/private/profile on account deletion
  await assertSucceeds(
    newDb.collection("users").doc(newUid).collection("private").doc("profile").delete()
  );
});

test("Legal consent acceptance proof (acceptedLegalVersion & acceptedLegalAt) is strictly owner-only in /users/{uid}/private/profile", async () => {
  await seedSharedHousehold();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID).firestore();
  const editorDb = testEnv.authenticatedContext(EDITOR_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();

  // Owner can save legal acceptance version and timestamp in private/profile
  await assertSucceeds(
    creatorDb.collection("users").doc(CREATOR_UID).collection("private").doc("profile").set({
      acceptedLegalVersion: "2026-11",
      acceptedLegalAt: 1795534200000,
    }, { merge: true })
  );

  // Invalid types / negative timestamp must fail
  await assertFails(
    creatorDb.collection("users").doc(CREATOR_UID).collection("private").doc("profile").set({
      acceptedLegalVersion: "2026-11",
      acceptedLegalAt: -5,
    }, { merge: true })
  );

  // Writing legal consent fields onto public /users/{uid} must fail
  await assertFails(
    creatorDb.collection("users").doc(CREATOR_UID).set({
      acceptedLegalVersion: "2026-11",
      acceptedLegalAt: 1795534200000,
    }, { merge: true })
  );

  // Other users cannot read or write owner's private legal consent record
  await assertFails(
    editorDb.collection("users").doc(CREATOR_UID).collection("private").doc("profile").get()
  );
  await assertFails(
    outsiderDb.collection("users").doc(CREATOR_UID).collection("private").doc("profile").set({
      acceptedLegalVersion: "tampered",
    }, { merge: true })
  );
});

test("SEC-001 & SEC-005: user_directory is locked to verified token email and user_public forbids email PII", async () => {
  const verifiedUid = "verified_alice_uid";
  const unverifiedUid = "unverified_bob_uid";

  const verifiedDb = testEnv.authenticatedContext(verifiedUid, {
    email: "Alice@Example.com",
    email_verified: true,
  }).firestore();
  const unverifiedDb = testEnv.authenticatedContext(unverifiedUid, {
    email: "bob@example.com",
    email_verified: false,
  }).firestore();

  // Verified user CAN create and update their own lowercase email directory entry
  await assertSucceeds(
    verifiedDb.collection("user_directory").doc("alice@example.com").set({
      uid: verifiedUid,
      email: "Alice@Example.com",
      displayName: "Alice",
      emailVerifiedConfirmed: true,
    })
  );
  await assertSucceeds(
    verifiedDb.collection("user_directory").doc("alice@example.com").update({
      displayName: "Alice Updated",
    })
  );

  // Verified user CANNOT hijack another email key in user_directory
  await assertFails(
    verifiedDb.collection("user_directory").doc("victim@example.com").set({
      uid: verifiedUid,
      email: "victim@example.com",
      displayName: "Hijacker",
      emailVerifiedConfirmed: true,
    })
  );

  // Unverified user CANNOT create or update even their own user_directory entry
  await assertFails(
    unverifiedDb.collection("user_directory").doc("bob@example.com").set({
      uid: unverifiedUid,
      email: "bob@example.com",
      displayName: "Bob",
      emailVerifiedConfirmed: false,
    })
  );

  // SEC-005: user_public accepts displayName/avatar without email, and REJECTS email field
  await assertSucceeds(
    verifiedDb.collection("user_public").doc(verifiedUid).set({
      uid: verifiedUid,
      displayName: "Alice",
      firstName: "Alice",
      lastName: "A",
      photoUrl: "",
      emailVerifiedConfirmed: true,
      requiresEmailVerification: false,
    })
  );
  await assertFails(
    verifiedDb.collection("user_public").doc(verifiedUid).set({
      uid: verifiedUid,
      email: "alice@example.com",
      displayName: "Alice",
    })
  );
});

test("SEC-002: single-use invites require atomic consumption, block reuse/removed members/REGISTAR escalation, and preserve GDPR self-leave", async () => {
  await seedSharedHousehold();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const secondOutsiderUid = "outsider_2_uid";
  const secondOutsiderDb = testEnv.authenticatedContext(secondOutsiderUid).firestore();
  const registarDb = testEnv.authenticatedContext(REGISTAR_UID).firestore();

  const futureExpiry = Date.now() + 3_600_000;
  const inviteCode1 = "INVITE123456";
  const inviteCode2 = "INVITE654321";

  // Creator creates a valid invite
  await assertSucceeds(
    creatorDb.collection("household_invites").doc(inviteCode1).set({
      code: inviteCode1,
      householdId: HOUSEHOLD_ID,
      ownerId: CREATOR_UID,
      role: "EDITOR",
      isActive: true,
      expiresAt: futureExpiry,
    })
  );

  // Outsider CANNOT join without atomically deactivating the invite
  await assertFails(
    outsiderDb.collection("households").doc(HOUSEHOLD_ID).update({
      memberUids: [CREATOR_UID, EDITOR_UID, REGISTAR_UID, OUTSIDER_UID],
      [`memberRoles.${OUTSIDER_UID}`]: "EDITOR",
      [`memberEmails.${OUTSIDER_UID}`]: "outsider@example.com",
      [`memberNames.${OUTSIDER_UID}`]: "Outsider",
      lastJoinedInviteCode: inviteCode1,
      updatedAt: new Date(),
    })
  );

  // Outsider CANNOT burn/deactivate an invite without joining the household
  await assertFails(
    outsiderDb.collection("household_invites").doc(inviteCode1).update({
      isActive: false,
    })
  );

  // Outsider CAN join via atomic WriteBatch that sets household membership + invite isActive=false
  const joinBatch = outsiderDb.batch();
  joinBatch.update(outsiderDb.collection("households").doc(HOUSEHOLD_ID), {
    memberUids: [CREATOR_UID, EDITOR_UID, REGISTAR_UID, OUTSIDER_UID],
    [`memberRoles.${OUTSIDER_UID}`]: "EDITOR",
    [`memberEmails.${OUTSIDER_UID}`]: "outsider@example.com",
    [`memberNames.${OUTSIDER_UID}`]: "Outsider",
    lastJoinedInviteCode: inviteCode1,
    updatedAt: new Date(),
  });
  joinBatch.update(outsiderDb.collection("household_invites").doc(inviteCode1), {
    isActive: false,
  });
  await assertSucceeds(joinBatch.commit());

  // Second outsider CANNOT reuse the already-consumed invite code
  const reuseBatch = secondOutsiderDb.batch();
  reuseBatch.update(secondOutsiderDb.collection("households").doc(HOUSEHOLD_ID), {
    memberUids: [CREATOR_UID, EDITOR_UID, REGISTAR_UID, OUTSIDER_UID, secondOutsiderUid],
    [`memberRoles.${secondOutsiderUid}`]: "EDITOR",
    [`memberEmails.${secondOutsiderUid}`]: "second@example.com",
    [`memberNames.${secondOutsiderUid}`]: "Second",
    lastJoinedInviteCode: inviteCode1,
    updatedAt: new Date(),
  });
  reuseBatch.update(secondOutsiderDb.collection("household_invites").doc(inviteCode1), {
    isActive: false,
  });
  await assertFails(reuseBatch.commit());

  // Owner CANNOT reactivate a consumed invite or tamper with its role/expiresAt
  await assertFails(
    creatorDb.collection("household_invites").doc(inviteCode1).update({ isActive: true })
  );
  await assertFails(
    creatorDb.collection("household_invites").doc(inviteCode1).update({ role: "REGISTAR" })
  );

  // GDPR self-leave is preserved for non-owners, AND REGISTAR cannot escalate via consumed EDITOR invite
  await assertSucceeds(
    registarDb.collection("households").doc(HOUSEHOLD_ID).update({
      memberUids: [CREATOR_UID, EDITOR_UID, OUTSIDER_UID],
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "EDITOR",
        [OUTSIDER_UID]: "EDITOR",
      },
      memberEmails: {
        [EDITOR_UID]: "editor@example.com",
        [OUTSIDER_UID]: "outsider@example.com",
      },
      memberNames: {
        [EDITOR_UID]: "Editor User",
        [OUTSIDER_UID]: "Outsider",
      },
      memberDefaultPayers: {},
      updatedAt: new Date(),
    })
  );

  // Former REGISTAR who saw lastJoinedInviteCode (inviteCode1, EDITOR) CANNOT rejoin & escalate
  const escalateBatch = registarDb.batch();
  escalateBatch.update(registarDb.collection("households").doc(HOUSEHOLD_ID), {
    memberUids: [CREATOR_UID, EDITOR_UID, OUTSIDER_UID, REGISTAR_UID],
    [`memberRoles.${REGISTAR_UID}`]: "EDITOR",
    [`memberEmails.${REGISTAR_UID}`]: "registar@example.com",
    [`memberNames.${REGISTAR_UID}`]: "Registar User",
    lastJoinedInviteCode: inviteCode1,
    updatedAt: new Date(),
  });
  escalateBatch.update(registarDb.collection("household_invites").doc(inviteCode1), {
    isActive: false,
  });
  await assertFails(escalateBatch.commit());

  // Removed member CANNOT rejoin after owner revokes active invites (isActive=false)
  await assertSucceeds(
    creatorDb.collection("household_invites").doc(inviteCode2).set({
      code: inviteCode2,
      householdId: HOUSEHOLD_ID,
      ownerId: CREATOR_UID,
      role: "REGISTAR",
      isActive: true,
      expiresAt: futureExpiry,
    })
  );
  await assertSucceeds(
    creatorDb.collection("households").doc(HOUSEHOLD_ID).update({
      memberUids: [CREATOR_UID, EDITOR_UID],
      memberRoles: { [CREATOR_UID]: "CREATOR", [EDITOR_UID]: "EDITOR" },
      memberEmails: { [EDITOR_UID]: "editor@example.com" },
      memberNames: { [EDITOR_UID]: "Editor User" },
      updatedAt: new Date(),
    })
  );
  await assertSucceeds(
    creatorDb.collection("household_invites").doc(inviteCode2).update({ isActive: false })
  );
  const rejoinBatch = outsiderDb.batch();
  rejoinBatch.update(outsiderDb.collection("households").doc(HOUSEHOLD_ID), {
    memberUids: [CREATOR_UID, EDITOR_UID, OUTSIDER_UID],
    [`memberRoles.${OUTSIDER_UID}`]: "REGISTAR",
    [`memberEmails.${OUTSIDER_UID}`]: "outsider@example.com",
    [`memberNames.${OUTSIDER_UID}`]: "Outsider",
    lastJoinedInviteCode: inviteCode2,
    updatedAt: new Date(),
  });
  rejoinBatch.update(outsiderDb.collection("household_invites").doc(inviteCode2), {
    isActive: false,
  });
  await assertFails(rejoinBatch.commit());
});

test("SEC-003 & ARC-005: strict createdByUid enforcement, payer/split bounds, and manager-only monthly_totals", async () => {
  await seedSharedHousehold();
  const creatorH = testEnv.authenticatedContext(CREATOR_UID).firestore().collection("households").doc(HOUSEHOLD_ID);
  const editorH = testEnv.authenticatedContext(EDITOR_UID).firestore().collection("households").doc(HOUSEHOLD_ID);
  const registarH = testEnv.authenticatedContext(REGISTAR_UID).firestore().collection("households").doc(HOUSEHOLD_ID);

  // REGISTAR CANNOT create expense/income with missing, empty, or spoofed createdByUid
  await assertFails(
    registarH.collection("expenses").doc("e_missing").set({ title: "Missing", amount: 5 })
  );
  await assertFails(
    registarH.collection("expenses").doc("e_empty").set({ title: "Empty", amount: 5, createdByUid: "" })
  );
  await assertFails(
    registarH.collection("expenses").doc("e_spoof").set({ title: "Spoof", amount: 5, createdByUid: CREATOR_UID })
  );
  await assertFails(
    registarH.collection("incomes").doc("i_empty").set({ title: "Empty", amount: 10, createdByUid: "" })
  );
  await assertFails(
    registarH.collection("incomes").doc("i_spoof").set({ title: "Spoof", amount: 10, createdByUid: EDITOR_UID })
  );

  // REGISTAR creates valid expense, then CANNOT mutate createdByUid on update
  await assertSucceeds(
    registarH.collection("expenses").doc("e_own").set({
      title: "Lunch",
      amount: 12,
      createdByUid: REGISTAR_UID,
      splitType: "EQUAL",
      payerMemberName: "Registar",
      payerAmountsCsv: "1:12.00",
    })
  );
  await assertFails(
    registarH.collection("expenses").doc("e_own").update({ createdByUid: "" })
  );
  await assertFails(
    registarH.collection("expenses").doc("e_own").update({ createdByUid: CREATOR_UID })
  );

  // EDITOR can update REGISTAR's expense preserving createdByUid, CANNOT change createdByUid
  await assertSucceeds(
    editorH.collection("expenses").doc("e_own").update({ amount: 14, createdByUid: REGISTAR_UID })
  );
  await assertFails(
    editorH.collection("expenses").doc("e_own").update({ amount: 15, createdByUid: EDITOR_UID })
  );

  // Legacy transaction with empty/missing createdByUid: REGISTAR CANNOT edit/delete; EDITOR CAN
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("e_legacy_empty").set({
      title: "Legacy",
      amount: 20,
      createdByUid: "",
    });
  });
  await assertFails(
    registarH.collection("expenses").doc("e_legacy_empty").update({ title: "Tampered" })
  );
  await assertFails(
    registarH.collection("expenses").doc("e_legacy_empty").delete()
  );
  await assertSucceeds(
    editorH.collection("expenses").doc("e_legacy_empty").update({ title: "Edited by Editor" })
  );
  await assertSucceeds(
    editorH.collection("expenses").doc("e_legacy_empty").delete()
  );

  // Payer/split string type & length bounds enforced
  await assertFails(
    registarH.collection("expenses").doc("e_bad_payer").set({
      title: "Bad Split",
      amount: 10,
      createdByUid: REGISTAR_UID,
      splitType: "X".repeat(60),
    })
  );
  await assertFails(
    registarH.collection("expenses").doc("e_bad_csv").set({
      title: "Bad CSV",
      amount: 10,
      createdByUid: REGISTAR_UID,
      payerAmountsCsv: "1:10,".repeat(250),
    })
  );
  await assertFails(
    editorH.collection("expenses").doc("e_bad_type").set({
      title: "Bad Type",
      amount: 10,
      createdByUid: EDITOR_UID,
      payerMemberName: 12345,
    })
  );

  // ARC-005: monthly_totals write restricted to CREATOR/EDITOR; REGISTAR denied
  const validMonthly = { monthKey: "2026-12", expenseTotal: 100, incomeTotal: 500 };
  await assertFails(registarH.collection("monthly_totals").doc("2026-12").set(validMonthly));
  await assertSucceeds(editorH.collection("monthly_totals").doc("2026-12").set(validMonthly));
  await assertSucceeds(creatorH.collection("monthly_totals").doc("2026-12").update({ expenseTotal: 150 }));
  await assertFails(registarH.collection("monthly_totals").doc("2026-12").update({ expenseTotal: 999 }));
});

test("ARC-004: owner deleting a shared household transfers ownership to another member cleanly", async () => {
  await seedSharedHousehold();
  const creatorH = testEnv.authenticatedContext(CREATOR_UID).firestore().collection("households").doc(HOUSEHOLD_ID);

  await assertSucceeds(
    creatorH.update({
      ownerId: EDITOR_UID,
      memberUids: [EDITOR_UID, REGISTAR_UID],
      memberRoles: {
        [EDITOR_UID]: "CREATOR",
        [REGISTAR_UID]: "REGISTAR",
      },
      memberEmails: {
        [EDITOR_UID]: "editor@example.com",
        [REGISTAR_UID]: "registar@example.com",
      },
      memberNames: {
        [EDITOR_UID]: "Editor User",
        [REGISTAR_UID]: "Registar User",
      },
      sharedProActive: false,
      sharedProOwnerUid: "",
      updatedAt: new Date(),
    })
  );
});

test("v1.1.2 Expense Split Rules: CREATOR & EDITOR can update split rules; REGISTAR & OUTSIDER denied; EDITOR cannot piggyback fields", async () => {
  await seedSharedHousehold();
  const creatorH = testEnv.authenticatedContext(CREATOR_UID).firestore().collection("households").doc(HOUSEHOLD_ID);
  const editorH = testEnv.authenticatedContext(EDITOR_UID).firestore().collection("households").doc(HOUSEHOLD_ID);
  const registarH = testEnv.authenticatedContext(REGISTAR_UID).firestore().collection("households").doc(HOUSEHOLD_ID);
  const outsiderH = testEnv.authenticatedContext(OUTSIDER_UID).firestore().collection("households").doc(HOUSEHOLD_ID);

  // CREATOR can set default and per-month proportional split rules (including 0% members)
  await assertSucceeds(
    creatorH.update({
      expenseSplitDefault: { "1": 60, "2": 40 },
      expenseSplitByMonth: { "2026-05": { "1": 50, "2": 50, "3": 0, "4": 0 } },
      updatedAt: new Date(),
    })
  );

  // EDITOR can also update ONLY split rule fields
  await assertSucceeds(
    editorH.update({
      expenseSplitDefault: { "1": 55, "2": 45 },
      expenseSplitByMonth: { "2026-06": { "1": 70, "2": 30 } },
      updatedAt: new Date(),
    })
  );

  // EDITOR CANNOT piggyback household name, sharedProActive, or isPremium onto split rule update
  await assertFails(
    editorH.update({
      expenseSplitDefault: { "1": 50, "2": 50 },
      name: "Hijacked",
      updatedAt: new Date(),
    })
  );
  await assertFails(
    editorH.update({
      expenseSplitDefault: { "1": 50, "2": 50 },
      sharedProActive: true,
      sharedProOwnerUid: EDITOR_UID,
      updatedAt: new Date(),
    })
  );
  await assertFails(
    editorH.update({
      expenseSplitDefault: { "1": 50, "2": 50 },
      isPremium: true,
      updatedAt: new Date(),
    })
  );

  // REGISTAR and OUTSIDER CANNOT update split rules
  await assertFails(
    registarH.update({
      expenseSplitDefault: { "1": 50, "2": 50 },
      expenseSplitByMonth: {},
      updatedAt: new Date(),
    })
  );
  await assertFails(
    outsiderH.update({
      expenseSplitDefault: { "1": 50, "2": 50 },
      expenseSplitByMonth: {},
      updatedAt: new Date(),
    })
  );

  // Invalid non-map types rejected
  await assertFails(
    editorH.update({
      expenseSplitDefault: "60-40",
      updatedAt: new Date(),
    })
  );

  // Oversized expenseSplitDefault (> 30 members) rejected
  const oversizedDefault = {};
  for (let i = 1; i <= 31; i++) {
    oversizedDefault[String(i)] = 3;
  }
  await assertFails(
    creatorH.update({
      expenseSplitDefault: oversizedDefault,
      updatedAt: new Date(),
    })
  );

  // Oversized expenseSplitByMonth (> 60 months) rejected
  const oversizedMonthly = {};
  for (let i = 0; i < 61; i++) {
    const year = 2025 + Math.floor(i / 12);
    const month = String((i % 12) + 1).padStart(2, "0");
    oversizedMonthly[`${year}-${month}`] = { "1": 60, "2": 40 };
  }
  await assertFails(
    editorH.update({
      expenseSplitByMonth: oversizedMonthly,
      updatedAt: new Date(),
    })
  );
});

test("v1.1.2 One-Pro-Household: atomic creator switching enforces at most 1 Pro household and blocks non-owners & spoofing", async () => {
  const HOUSEHOLD_2_ID = "hh_shared_second";
  await seedSharedHousehold();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(CREATOR_UID).set({
      uid: CREATOR_UID,
      email: "creator@example.com",
      isPremium: true,
      sharedProHouseholdId: "",
    });
    await adminDb.collection("households").doc(HOUSEHOLD_2_ID).set({
      name: "Vacation Home",
      ownerId: CREATOR_UID,
      memberUids: [CREATOR_UID, EDITOR_UID],
      memberRoles: {
        [CREATOR_UID]: "CREATOR",
        [EDITOR_UID]: "EDITOR",
      },
      isPremium: false,
      sharedProActive: false,
      sharedProOwnerUid: "",
    });
  });

  const creatorDb = testEnv.authenticatedContext(CREATOR_UID).firestore();
  const editorDb = testEnv.authenticatedContext(EDITOR_UID).firestore();
  const registarDb = testEnv.authenticatedContext(REGISTAR_UID).firestore();

  const userRef = creatorDb.collection("users").doc(CREATOR_UID);
  const h1Ref = creatorDb.collection("households").doc(HOUSEHOLD_ID);
  const h2Ref = creatorDb.collection("households").doc(HOUSEHOLD_2_ID);

  // CREATOR CANNOT enable sharedProActive without matching users/{uid}.sharedProHouseholdId
  await assertFails(
    h1Ref.update({
      sharedProActive: true,
      sharedProOwnerUid: CREATOR_UID,
      updatedAt: new Date(),
    })
  );

  // CREATOR CANNOT create a new household with sharedProActive: true directly
  await assertFails(
    creatorDb.collection("households").doc("hh_bad_create").set({
      name: "Sneaky Pro",
      ownerId: CREATOR_UID,
      memberUids: [CREATOR_UID],
      isPremium: false,
      sharedProActive: true,
      sharedProOwnerUid: CREATOR_UID,
    })
  );

  // CREATOR CAN atomically enable shared Pro on H1 together with users/{uid}.sharedProHouseholdId
  const enableH1Batch = creatorDb.batch();
  enableH1Batch.update(userRef, { sharedProHouseholdId: HOUSEHOLD_ID });
  enableH1Batch.update(h1Ref, {
    sharedProActive: true,
    sharedProOwnerUid: CREATOR_UID,
    updatedAt: new Date(),
  });
  await assertSucceeds(enableH1Batch.commit());

  // CREATOR CANNOT enable shared Pro on H2 while leaving H1 active via mismatched batch
  const bothActiveBatch = creatorDb.batch();
  bothActiveBatch.update(userRef, { sharedProHouseholdId: HOUSEHOLD_2_ID });
  bothActiveBatch.update(h1Ref, {
    sharedProActive: true,
    sharedProOwnerUid: CREATOR_UID,
    updatedAt: new Date(),
  });
  bothActiveBatch.update(h2Ref, {
    sharedProActive: true,
    sharedProOwnerUid: CREATOR_UID,
    updatedAt: new Date(),
  });
  await assertFails(bothActiveBatch.commit());

  // CREATOR CAN atomically transfer shared Pro from H1 -> H2 in a single batch
  const switchBatch = creatorDb.batch();
  switchBatch.update(userRef, { sharedProHouseholdId: HOUSEHOLD_2_ID });
  switchBatch.update(h1Ref, {
    sharedProActive: false,
    sharedProOwnerUid: "",
    updatedAt: new Date(),
  });
  switchBatch.update(h2Ref, {
    sharedProActive: true,
    sharedProOwnerUid: CREATOR_UID,
    updatedAt: new Date(),
  });
  await assertSucceeds(switchBatch.commit());

  // CREATOR CAN still do normal renames on an active shared-Pro household without re-writing user doc
  await assertSucceeds(h2Ref.update({ name: "Vacation Home Renamed", updatedAt: new Date() }));

  // CREATOR CANNOT spoof sharedProOwnerUid
  await assertFails(
    h2Ref.update({
      sharedProActive: true,
      sharedProOwnerUid: EDITOR_UID,
      updatedAt: new Date(),
    })
  );

  // EDITOR & REGISTAR CANNOT toggle sharedProActive
  await assertFails(
    editorDb.collection("households").doc(HOUSEHOLD_ID).update({
      sharedProActive: true,
      sharedProOwnerUid: EDITOR_UID,
      updatedAt: new Date(),
    })
  );
  await assertFails(
    registarDb.collection("households").doc(HOUSEHOLD_ID).update({
      sharedProActive: true,
      sharedProOwnerUid: REGISTAR_UID,
      updatedAt: new Date(),
    })
  );

  // Owner transfer CANNOT leave sharedProActive enabled
  await assertFails(
    h2Ref.update({
      ownerId: EDITOR_UID,
      memberUids: [EDITOR_UID],
      sharedProActive: true,
      sharedProOwnerUid: CREATOR_UID,
      updatedAt: new Date(),
    })
  );
});

test("Income Category Returns (linkedExpenseCategoryId & linkedExpenseCategoryName) enforces optional string type and length limits", async () => {
  await seedSharedHousehold();
  const editorDb = testEnv.authenticatedContext(EDITOR_UID).firestore();
  const hRef = editorDb.collection("households").doc(HOUSEHOLD_ID);

  // Legacy income without linked fields continues to work
  await assertSucceeds(
    hRef.collection("incomes").doc("inc_legacy").set({
      title: "Salary",
      amount: 1200,
    })
  );

  // Valid linked expense category metadata succeeds
  await assertSucceeds(
    hRef.collection("incomes").doc("inc_linked").set({
      title: "Airbnb Rental",
      amount: 450,
      linkedExpenseCategoryId: "42",
      linkedExpenseCategoryName: "Σπίτι",
    })
  );

  // Unlinking by setting empty strings succeeds
  await assertSucceeds(
    hRef.collection("incomes").doc("inc_linked").update({
      linkedExpenseCategoryId: "",
      linkedExpenseCategoryName: "",
    })
  );

  // Rejects non-string linkedExpenseCategoryId
  await assertFails(
    hRef.collection("incomes").doc("inc_bad_id_type").set({
      title: "Bad Id Type",
      amount: 100,
      linkedExpenseCategoryId: 42,
    })
  );

  // Rejects oversized linkedExpenseCategoryId (> 64 chars)
  await assertFails(
    hRef.collection("incomes").doc("inc_long_id").set({
      title: "Long Id",
      amount: 100,
      linkedExpenseCategoryId: "x".repeat(65),
    })
  );

  // Rejects non-string linkedExpenseCategoryName
  await assertFails(
    hRef.collection("incomes").doc("inc_bad_name_type").set({
      title: "Bad Name Type",
      amount: 100,
      linkedExpenseCategoryName: 123,
    })
  );

  // Rejects oversized linkedExpenseCategoryName (> 120 chars)
  await assertFails(
    hRef.collection("incomes").doc("inc_long_name").set({
      title: "Long Name",
      amount: 100,
      linkedExpenseCategoryName: "a".repeat(121),
    })
  );
});

test("1.2.1 appBrandColorArgb on /users/{uid} validates optional uint32 range, blocks cross-user access, and preserves 1.2.0 backward compatibility", async () => {
  await seedSharedHousehold();
  const userAUid = "color_user_a";
  const userBUid = "color_user_b";
  const userADb = testEnv.authenticatedContext(userAUid).firestore();
  const userBDb = testEnv.authenticatedContext(userBUid).firestore();

  // 1. 1.2.0 backward compatibility: creating/updating /users/{uid} WITHOUT appBrandColorArgb succeeds
  await assertSucceeds(
    userADb.collection("users").doc(userAUid).set({
      uid: userAUid,
      email: "colora@example.com",
      displayName: "Color User A",
      themeMode: "SYSTEM",
      isPremium: false,
    })
  );
  await assertSucceeds(
    userADb.collection("users").doc(userAUid).set({ themeMode: "DARK" }, { merge: true })
  );

  // 2. Owner can save valid opaque ARGB color (0xFF2563EB = 4280640491) and reset to default green (0)
  await assertSucceeds(
    userADb.collection("users").doc(userAUid).set({ appBrandColorArgb: 4280640491 }, { merge: true })
  );
  await assertSucceeds(
    userADb.collection("users").doc(userAUid).update({ appBrandColorArgb: 0 })
  );

  // 3. New user can create profile directly with valid appBrandColorArgb
  await assertSucceeds(
    userBDb.collection("users").doc(userBUid).set({
      uid: userBUid,
      email: "colorb@example.com",
      displayName: "Color User B",
      appBrandColorArgb: 4292943176,
      isPremium: false,
    })
  );

  // 4. Rejects invalid type (string) and out-of-range values (negative / > 4294967295) on both create and update
  await assertFails(
    userADb.collection("users").doc(userAUid).update({ appBrandColorArgb: "#2563EB" })
  );
  await assertFails(
    userADb.collection("users").doc(userAUid).update({ appBrandColorArgb: -1 })
  );
  await assertFails(
    userADb.collection("users").doc(userAUid).update({ appBrandColorArgb: 4294967296 })
  );
  const badNewUid = "color_bad_create";
  const badNewDb = testEnv.authenticatedContext(badNewUid).firestore();
  await assertFails(
    badNewDb.collection("users").doc(badNewUid).set({
      uid: badNewUid,
      email: "bad@example.com",
      displayName: "Bad",
      appBrandColorArgb: "invalid",
      isPremium: false,
    })
  );

  // 5. Cross-user isolation: User B cannot read or modify User A's color preference
  await assertFails(userBDb.collection("users").doc(userAUid).get());
  await assertFails(
    userBDb.collection("users").doc(userAUid).set({ appBrandColorArgb: 4280640491 }, { merge: true })
  );
});








