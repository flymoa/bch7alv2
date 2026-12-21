const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validReceiptPayload(uid, overrides = {}) {
  const nowPast = new Date(Date.now() - 2000);
  return {
    userId: uid,
    storeName: "Carrefour Market",
    storeNameNormalized: "carrefour market",
    receiptDateMs: Date.now() - 86400000,
    currencyCode: "TND",
    currencyDecimals: 3,
    subtotalAmount: 14.5,
    hasStampTax: true,
    stampTaxAmount: 0.1,
    totalAmount: 14.6,
    entrySource: "scan",
    detectedLanguage: "mixed",
    localImagePath: "/data/user/0/com.aistudio.bch7al.krmzpq/files/receipts/rcpt_1.jpg",
    itemCount: 2,
    locallyMatchedCount: 1,
    aiResolvedCount: 1,
    items: [
      {
        rawName: "حليب دليس",
        frenchName: "Lait Délice 1L",
        unit: "L",
        quantity: 2,
        unitPrice: 1.35,
        lineTotal: 2.7,
        category: "Produits laitiers",
        matchSource: "ai_resolved",
        linkedProductId: "prod_1",
      },
    ],
    createdAt: nowPast,
    updatedAt: nowPast,
    ...overrides,
  };
}

function validProductPayload(uid, overrides = {}) {
  const nowPast = new Date(Date.now() - 2000);
  return {
    userId: uid,
    frenchName: "Lait Délice 1L",
    normalizedName: "lait delice 1l",
    aliases: ["حليب دليس", "lait delice"],
    displayAliases: ["حليب دليس", "Lait Délice"],
    category: "Produits laitiers",
    defaultUnit: "L",
    lastPrice: 1.35,
    lastCurrency: "TND",
    lastStoreName: "Carrefour Market",
    matchCount: 1,
    createdAt: nowPast,
    updatedAt: nowPast,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write receipts or products", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/receipts`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/products`).get());
  await assertFails(
    db.doc(`users/${ALICE_UID}/receipts/rcpt_1`).set(validReceiptPayload(ALICE_UID))
  );
  await assertFails(
    db.doc(`users/${ALICE_UID}/products/prod_1`).set(validProductPayload(ALICE_UID))
  );
});

test("Owner can list empty subcollections, create, partially update, and delete receipts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Empty subcollection list must succeed
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/receipts`).get());

  // Create valid scanned receipt
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/receipts/rcpt_1`).set(validReceiptPayload(ALICE_UID))
  );

  // Create valid manual receipt WITHOUT optional localImagePath
  const manual = validReceiptPayload(ALICE_UID, {
    entrySource: "manual",
    detectedLanguage: "manual",
    hasStampTax: false,
    stampTaxAmount: 0,
    totalAmount: 14.5,
  });
  delete manual.localImagePath;
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/receipts/rcpt_manual`).set(manual)
  );

  // Partial update preserves createdAt and userId
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/receipts/rcpt_1`).update({
      storeName: "Monoprix Express",
      storeNameNormalized: "monoprix express",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field injection ("Shadow Update")
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/receipts/rcpt_1`).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId `id` inside payload
  await assertFails(
    aliceDb
      .doc(`users/${ALICE_UID}/receipts/rcpt_bad_id`)
      .set(validReceiptPayload(ALICE_UID, { id: "rcpt_bad_id" }))
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .doc(`users/${ALICE_UID}/receipts/rcpt_future`)
      .set(validReceiptPayload(ALICE_UID, { createdAt: new Date(Date.now() + 120000) }))
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/receipts/rcpt_1`).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Owner delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/receipts/rcpt_1`).delete());
});

test("Owner can manage products and aliases with validation guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/products`).get());
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_1`).set(validProductPayload(ALICE_UID))
  );

  // Partial update adding an alias
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_1`).update({
      aliases: ["حليب دليس", "lait delice", "delice 1l"],
      displayAliases: ["حليب دليس", "Lait Délice", "Délice 1L"],
      matchCount: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject empty frenchName
  await assertFails(
    aliceDb
      .doc(`users/${ALICE_UID}/products/prod_bad`)
      .set(validProductPayload(ALICE_UID, { frenchName: "" }))
  );

  // Reject invalid document ID poisoning
  await assertFails(
    aliceDb
      .doc(`users/${ALICE_UID}/products/bad$id!`)
      .set(validProductPayload(ALICE_UID))
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/products/prod_1`).delete());
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE_UID}/receipts/rcpt_alice`).set(validReceiptPayload(ALICE_UID));
    await ctx.firestore().doc(`users/${ALICE_UID}/products/prod_alice`).set(validProductPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.doc(`users/${ALICE_UID}/receipts/rcpt_alice`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/receipts`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/receipts/rcpt_alice`).update({ storeName: "Hijacked" })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/receipts/rcpt_alice`).delete());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/products/prod_alice`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/products`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/products/prod_new`).set(validProductPayload(ALICE_UID))
  );
});
