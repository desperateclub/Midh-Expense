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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: cannot read or write transactions or friend ledgers", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("friend_ledgers").get());
});

test("Authenticated user: can create and read their own UserProfile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Midhun",
      monthlySalary: 15000,
      savingsGoal: 3000,
      salaryDay: 1,
      autoSyncEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
});

test("Authenticated user: cannot read another user's friend ledger or transactions", async () => {
  const now = new Date();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).collection("friend_ledgers").doc("entry_1").set({
      userId: BOB_UID,
      friendName: "Rahul",
      friendPhone: "9876543210",
      title: "Lunch split",
      amount: 250,
      entryType: "OWED_TO_ME",
      upiApp: "GPay",
      occurredAtMillis: Date.now(),
      isCrossedOut: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("friend_ledgers").doc("entry_1").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("friend_ledgers").get()
  );
});

test("Authenticated user: can create valid FriendLedgerEntry (+ owed and - subtracted) and rejects invalid enum/amount/ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("friend_ledgers").doc("entry_add").set({
      userId: ALICE_UID,
      friendName: "Arun",
      friendPhone: "9988776655",
      title: "Dinner at Paragon",
      amount: 450,
      entryType: "OWED_TO_ME",
      upiApp: "GPay",
      occurredAtMillis: Date.now(),
      isCrossedOut: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("friend_ledgers").doc("entry_sub").set({
      userId: ALICE_UID,
      friendName: "Arun",
      friendPhone: "9988776655",
      title: "Paid back via PhonePe",
      amount: 200,
      entryType: "PAID_OR_SPENT_FOR_ME",
      upiApp: "PhonePe",
      occurredAtMillis: Date.now(),
      isCrossedOut: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Rejects ghost field injection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("friend_ledgers").doc("entry_bad").set({
      userId: ALICE_UID,
      friendName: "Arun",
      friendPhone: "9988776655",
      title: "Ghost test",
      amount: 200,
      entryType: "OWED_TO_ME",
      upiApp: "GPay",
      occurredAtMillis: Date.now(),
      isCrossedOut: false,
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Rejects negative amount
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("friend_ledgers").doc("entry_neg").set({
      userId: ALICE_UID,
      friendName: "Arun",
      friendPhone: "9988776655",
      title: "Negative test",
      amount: -100,
      entryType: "OWED_TO_ME",
      upiApp: "GPay",
      occurredAtMillis: Date.now(),
      isCrossedOut: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Authenticated user: can create and query UpiTransaction, ExpenseGroup, GroupExpenseItem, and RecurringBill", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").set({
      userId: ALICE_UID,
      title: "Swiggy Order",
      amount: 180,
      type: "EXPENSE",
      category: "Food & Dining",
      upiApp: "GPay",
      referenceId: "UPI4029182",
      isAutoSynced: true,
      occurredAtMillis: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("groups").doc("grp_1").set({
      userId: ALICE_UID,
      groupName: "Flatmates Kochi",
      members: ["Me (Midhun)", "Rahul", "Vishnu"],
      totalSpend: 1200,
      myNetShareOwed: 800,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("group_expenses").doc("gexp_1").set({
      userId: ALICE_UID,
      groupId: "grp_1",
      groupName: "Flatmates Kochi",
      title: "Groceries & Milk",
      amount: 1200,
      paidBy: "Me (Midhun)",
      splitCount: 3,
      upiApp: "PhonePe",
      isSettled: false,
      occurredAtMillis: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bills").doc("bill_1").set({
      userId: ALICE_UID,
      title: "JioFiber Wi-Fi",
      amount: 599,
      frequency: "MONTHLY",
      dueDay: 5,
      category: "Bills & Utilities",
      upiApp: "GPay",
      isPaidThisCycle: false,
      lastPaidAtMillis: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
});
