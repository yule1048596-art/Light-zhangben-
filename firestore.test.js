const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ledger_123";
const BOB_UID = "bob_ledger_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validTransactionPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    type: "EXPENSE",
    amountCents: 3850,
    categoryId: "food",
    note: "午餐拉面",
    accountName: "微信支付",
    occurredAtMillis: Date.now() - 5000,
    yearMonth: "2026-12",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validBudgetPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    yearMonth: "2026-12",
    limitCents: 500000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validCategoryBudgetPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    yearMonth: "2026-12",
    categoryId: "food",
    limitCents: 150000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validCustomCategoryPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "咖啡奶茶",
    type: "EXPENSE",
    iconKey: "coffee",
    colorHex: "#D45B43",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validAccountPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "招商储蓄卡",
    accountType: "BANK",
    initialBalanceCents: 2500000,
    colorHex: "#145A4A",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validRecurringRulePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "房租",
    type: "EXPENSE",
    amountCents: 320000,
    categoryId: "housing",
    accountName: "银行卡",
    note: "每月固定房租",
    frequency: "MONTHLY",
    dayOfPeriod: 15,
    active: true,
    lastPostedPeriod: "",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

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

test("Unauthenticated user: denied across all user subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const userDoc = unauthDb.collection("users").doc(ALICE_UID);

  await assertFails(userDoc.collection("transactions").get());
  await assertFails(userDoc.collection("budgets").get());
  await assertFails(userDoc.collection("category_budgets").get());
  await assertFails(userDoc.collection("custom_categories").get());
  await assertFails(userDoc.collection("accounts").get());
  await assertFails(userDoc.collection("recurring_rules").get());
  await assertFails(
    userDoc.collection("accounts").doc("acc_1").set(validAccountPayload(ALICE_UID))
  );
});

test("Transactions: create EXPENSE/TRANSFER, partial update, reject invalid/immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const txCol = aliceDb.collection("users").doc(ALICE_UID).collection("transactions");

  await assertSucceeds(txCol.get());
  await assertSucceeds(txCol.doc("tx_1").set(validTransactionPayload(ALICE_UID)));

  // Transfer transaction with optional toAccountName
  await assertSucceeds(
    txCol.doc("tx_transfer").set(
      validTransactionPayload(ALICE_UID, {
        type: "TRANSFER",
        categoryId: "transfer",
        accountName: "微信支付",
        toAccountName: "银行卡",
        note: "零钱提现",
      })
    )
  );

  // Partial update
  await assertSucceeds(
    txCol.doc("tx_1").update({
      type: "INCOME",
      amountCents: 12000,
      categoryId: "salary",
      note: "兼职报酬",
      accountName: "银行卡",
      occurredAtMillis: Date.now() - 1000,
      yearMonth: "2026-12",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field `id` & invalid type
  await assertFails(
    txCol.doc("tx_ghost").set(validTransactionPayload(ALICE_UID, { id: "tx_ghost" }))
  );
  await assertFails(
    txCol.doc("tx_bad").set(validTransactionPayload(ALICE_UID, { type: "UNKNOWN" }))
  );
  await assertFails(
    txCol.doc("tx_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertSucceeds(txCol.doc("tx_1").delete());
});

test("Category Budgets: create, partial update limitCents, delete, reject immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("category_budgets");

  await assertSucceeds(col.get());
  await assertSucceeds(col.doc("2026-12_food").set(validCategoryBudgetPayload(ALICE_UID)));

  await assertSucceeds(
    col.doc("2026-12_food").update({
      limitCents: 200000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject changing immutable categoryId
  await assertFails(
    col.doc("2026-12_food").update({
      categoryId: "shopping",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Reject non-positive limit
  await assertFails(
    col.doc("2026-12_bad").set(validCategoryBudgetPayload(ALICE_UID, { limitCents: 0 }))
  );
  await assertSucceeds(col.doc("2026-12_food").delete());
});

test("Custom Categories: create, partial update name/icon/color, reject invalid hex or type change", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("custom_categories");

  await assertSucceeds(col.get());
  await assertSucceeds(col.doc("cat_coffee").set(validCustomCategoryPayload(ALICE_UID)));

  await assertSucceeds(
    col.doc("cat_coffee").update({
      name: "下午茶",
      iconKey: "cake",
      colorHex: "#C88A2E",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating immutable type
  await assertFails(
    col.doc("cat_coffee").update({
      type: "INCOME",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Reject invalid color hex
  await assertFails(
    col.doc("cat_bad_color").set(validCustomCategoryPayload(ALICE_UID, { colorHex: "red" }))
  );
  await assertSucceeds(col.doc("cat_coffee").delete());
});

test("Accounts: create, update initialBalanceCents (including negative for credit), delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("accounts");

  await assertSucceeds(col.get());
  await assertSucceeds(col.doc("acc_cmb").set(validAccountPayload(ALICE_UID)));
  await assertSucceeds(
    col.doc("acc_credit").set(
      validAccountPayload(ALICE_UID, {
        name: "信用卡",
        accountType: "CREDIT",
        initialBalanceCents: -120000,
      })
    )
  );

  await assertSucceeds(
    col.doc("acc_cmb").update({
      name: "招行主卡",
      accountType: "BANK",
      initialBalanceCents: 3000000,
      colorHex: "#2D768F",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid accountType
  await assertFails(
    col.doc("acc_bad").set(validAccountPayload(ALICE_UID, { accountType: "CRYPTO" }))
  );
  await assertSucceeds(col.doc("acc_cmb").delete());
});

test("Recurring Rules: create MONTHLY/WEEKLY, toggle active & mark posted, reject out-of-range dayOfPeriod", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("recurring_rules");

  await assertSucceeds(col.get());
  await assertSucceeds(col.doc("rule_rent").set(validRecurringRulePayload(ALICE_UID)));
  await assertSucceeds(
    col.doc("rule_gym").set(
      validRecurringRulePayload(ALICE_UID, {
        title: "每周买菜",
        frequency: "WEEKLY",
        dayOfPeriod: 6,
      })
    )
  );

  // Partial update: mark lastPostedPeriod and toggle active
  await assertSucceeds(
    col.doc("rule_rent").update({
      lastPostedPeriod: "2026-12",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    col.doc("rule_rent").update({
      active: false,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Reject invalid WEEKLY dayOfPeriod > 7
  await assertFails(
    col.doc("rule_bad_week").set(
      validRecurringRulePayload(ALICE_UID, {
        frequency: "WEEKLY",
        dayOfPeriod: 8,
      })
    )
  );
  // Reject invalid MONTHLY dayOfPeriod > 31
  await assertFails(
    col.doc("rule_bad_month").set(
      validRecurringRulePayload(ALICE_UID, {
        frequency: "MONTHLY",
        dayOfPeriod: 32,
      })
    )
  );
  await assertSucceeds(col.doc("rule_rent").delete());
});

test("Cross-user isolation across all new collections", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const bobDoc = context.firestore().collection("users").doc(BOB_UID);
    await bobDoc.collection("category_budgets").doc("2026-12_food").set(validCategoryBudgetPayload(BOB_UID));
    await bobDoc.collection("custom_categories").doc("cat_1").set(validCustomCategoryPayload(BOB_UID));
    await bobDoc.collection("accounts").doc("acc_1").set(validAccountPayload(BOB_UID));
    await bobDoc.collection("recurring_rules").doc("rule_1").set(validRecurringRulePayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDoc = aliceDb.collection("users").doc(BOB_UID);

  await assertFails(bobDoc.collection("category_budgets").get());
  await assertFails(bobDoc.collection("custom_categories").get());
  await assertFails(bobDoc.collection("accounts").get());
  await assertFails(bobDoc.collection("recurring_rules").get());
  await assertFails(bobDoc.collection("accounts").doc("acc_1").delete());
  await assertFails(
    bobDoc.collection("recurring_rules").doc("rule_1").update({
      active: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
