const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("expenses").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_1").set({
      userId: ALICE_UID,
      amountMinor: 1500,
      currency: "USD",
      category: "Food & Dining",
      date: "2026-12-22",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, update, list, and delete expenses; rejects invalid/extra fields", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_1").set({
      userId: ALICE_UID,
      amountMinor: 2500,
      currency: "USD",
      category: "Food & Dining",
      date: "2026-12-22",
      note: "Lunch",
      tags: ["work"],
      excludedFromSpending: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("expenses").get());

  // Partial update preserving createdAt
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_1").update({
      note: "Team lunch",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_2").set({
      userId: ALICE_UID,
      amountMinor: 1000,
      currency: "USD",
      category: "Other",
      date: "2026-12-22",
      ghostField: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_3").set({
      userId: ALICE_UID,
      amountMinor: 1000,
      currency: "USD",
      category: "Other",
      date: "2026-12-22",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_1").delete());
});

test("Cross-user access is denied across collections", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).collection("expenses").doc("bob_exp").set({
      userId: BOB_UID,
      amountMinor: 900,
      currency: "USD",
      category: "Transport",
      date: "2026-12-22",
      createdAt: ts,
      updatedAt: ts,
    });
    await ctx.firestore().collection("users").doc(BOB_UID).collection("profile").doc("settings").set({
      userId: BOB_UID,
      currency: "USD",
      profile: "personal",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(alice.collection("users").doc(BOB_UID).collection("expenses").doc("bob_exp").get());
  await assertFails(alice.collection("users").doc(BOB_UID).collection("expenses").get());
  await assertFails(alice.collection("users").doc(BOB_UID).collection("profile").doc("settings").get());
  await assertFails(
    alice.collection("users").doc(BOB_UID).collection("goals").doc("g1").set({
      userId: ALICE_UID,
      name: "Hijack",
      targetMinor: 1000,
      savedMinor: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Profile settings, goals, invoices, and terminal cancelled lock work as designed", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("profile").doc("settings").set({
      userId: ALICE_UID,
      currency: "USD",
      profile: "freelancer",
      monthlyBudgetMinor: 150000,
      categoryBudgets: { "Food & Dining": 30000 },
      taxReserveRate: 25.0,
      taxPaidMinor: 0,
      includeExpectedTaxIncome: false,
      emergencyFundMonthlyTargetMinor: 50000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("goals").doc("goal_1").set({
      userId: ALICE_UID,
      name: "Laptop",
      targetMinor: 200000,
      savedMinor: 50000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_1").set({
      userId: ALICE_UID,
      clientId: "cli_1",
      issuedDate: "2026-12-01",
      dueDate: "2026-12-15",
      currency: "USD",
      baseExchangeRate: 1.0,
      status: "cancelled",
      lineItems: [{ description: "Design", amountMinor: 50000 }],
      discountMinor: 0,
      taxRate: 10.0,
      payments: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cancelled invoice is locked against updates
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_1").update({
      status: "sent",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
