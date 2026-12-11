const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_shop_owner";
const BOB_UID = "bob_other_owner";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const pastTime = () => new Date(Date.now() - 5000);
const futureTime = () => new Date(Date.now() + 60000);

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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastTime();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/products`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/sales`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/expenses`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/stock_trips`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/settings/shop`).set({
      userId: ALICE_UID,
      displayName: "Everyday Book Agency",
      logoUrl: "https://example.com/logo.png",
      wordmarkUrl: "https://example.com/wordmark.png",
      logoShape: "circle",
      logoZoom: 1.1,
      logoPanX: 0.0,
      logoPanY: 0.0,
      seeded: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("ShopSettings: owner can create and update crop/displayName, cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/shop`).set({
      userId: ALICE_UID,
      displayName: "Everyday Book Agency",
      logoUrl: "https://example.com/logo.png",
      wordmarkUrl: "https://example.com/wordmark.png",
      logoShape: "circle",
      logoZoom: 1.1,
      logoPanX: 0.0,
      logoPanY: 0.0,
      seeded: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/shop`).update({
      displayName: "Everyday Book Agency — Main",
      logoShape: "square",
      logoZoom: 1.35,
      logoPanX: 6.0,
      logoPanY: -4.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Out-of-bounds zoom fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/shop`).update({
      logoZoom: 5.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/shop`).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/update fails
  await assertFails(bobDb.doc(`users/${ALICE_UID}/settings/shop`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/settings/shop`).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Products: owner CRUD, checkout update, restock update, and strict bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  const prodRef = aliceDb.doc(`users/${ALICE_UID}/products/prod_1`);
  await assertSucceeds(
    prodRef.set({
      userId: ALICE_UID,
      sku: "EBA-NB-01",
      name: "Classmate A4 Notebook (200p)",
      category: "notebooks",
      costPrice: 42,
      sellPrice: 65,
      stock: 28,
      soldMonthCount: 142,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // List owned products succeeds
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/products`).get());

  // Checkout sale partial update succeeds
  await assertSucceeds(
    prodRef.update({
      stock: 27,
      soldMonthCount: 143,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Quick +10 restock update succeeds
  await assertSucceeds(
    prodRef.update({
      stock: 37,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampering createdAt fails
  await assertFails(
    prodRef.update({
      stock: 35,
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_future`).set({
      userId: ALICE_UID,
      sku: "EBA-NEW-2",
      name: "Future Item",
      category: "pens",
      costPrice: 10,
      sellPrice: 20,
      stock: 5,
      soldMonthCount: 0,
      createdAt: futureTime(),
      updatedAt: futureTime(),
    })
  );

  // Extra @DocumentId "id" key fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_bad_id`).set({
      id: "prod_bad_id",
      userId: ALICE_UID,
      sku: "EBA-NEW-3",
      name: "Bad ID Field",
      category: "pens",
      costPrice: 10,
      sellPrice: 20,
      stock: 5,
      soldMonthCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user access fails
  await assertFails(bobDb.collection(`users/${ALICE_UID}/products`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/products/prod_1`).get());
});

test("Sales & Expenses: owner create/list succeed, cross-user and invalid categories fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/sales/sale_1`).set({
      userId: ALICE_UID,
      productId: "prod_1",
      productName: "Classmate A4 Notebook (200p)",
      quantity: 2,
      unitCost: 42,
      unitSell: 65,
      totalRevenue: 130,
      totalProfit: 46,
      saleDate: "2026-12-09",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner can fix mistaken sale quantity/revenue/profit, but cannot tamper productId or userId
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/sales/sale_1`).update({
      quantity: 3,
      totalRevenue: 195,
      totalProfit: 69,
      performedBy: "Arshad",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/sales/sale_1`).update({
      productId: "hijacked_prod",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/expenses/exp_1`).set({
      userId: ALICE_UID,
      title: "Packing tape & carry bags",
      category: "Daily",
      amount: 220,
      timeLabel: "11:20 AM",
      expenseDate: "2026-12-09",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Empty expense category rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/expenses/exp_bad`).set({
      userId: ALICE_UID,
      title: "Invalid",
      category: "",
      amount: 100,
      timeLabel: "11:30 AM",
      expenseDate: "2026-12-09",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/sales`).get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/expenses`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/expenses`).get());
});

test("StockTrips & Items: batch creation, active metadata update, terminal completed lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastTime();

  const tripRef = aliceDb.doc(`users/${ALICE_UID}/stock_trips/trip_current`);
  const itemRef = aliceDb.doc(`users/${ALICE_UID}/stock_trips/trip_current/items/item_1`);

  // Atomic batch creating trip + first item succeeds via existsAfter
  const batch = aliceDb.batch();
  batch.set(tripRef, {
    userId: ALICE_UID,
    tripDate: "2026-12-09",
    supplierNote: "Chawri Bazar Wholesale",
    extraExpense: 230,
    status: "active",
    summaryNote: "",
    summaryTotal: 0,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(itemRef, {
    userId: ALICE_UID,
    productName: "Classmate A4 Notebook (200p)",
    quantity: 30,
    unitRate: 42,
    newSkuFlag: false,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Updating extraExpense/supplier on active trip succeeds
  await assertSucceeds(
    tripRef.update({
      tripDate: "2026-12-09",
      supplierNote: "Chawri Bazar Wholesale",
      extraExpense: 280,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Completing trip succeeds
  await assertSucceeds(
    tripRef.update({
      status: "completed",
      summaryNote: "1 SKU restocked • ₹280 travel",
      summaryTotal: 1540,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner can edit past trip date/supplier/totals, but cannot flip status back to active
  await assertSucceeds(
    tripRef.update({
      tripDate: "2026-12-02",
      supplierNote: "Chawri Bazar Corrected",
      extraExpense: 250,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    tripRef.update({
      status: "active",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Orphaned item under non-existent trip fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/stock_trips/missing_trip/items/orphan_1`).set({
      userId: ALICE_UID,
      productName: "Orphan",
      quantity: 5,
      unitRate: 20,
      newSkuFlag: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("ActivityLogs, performedBy, and custom logoBase64 follow strict schema and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  // ShopSettings update with custom logoBase64 succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/shop`).set({
      userId: ALICE_UID,
      displayName: "Everyday Book Agency",
      logoUrl: "https://example.com/logo.png",
      wordmarkUrl: "https://example.com/wordmark.png",
      logoShape: "circle",
      logoZoom: 1.1,
      logoPanX: 0.0,
      logoPanY: 0.0,
      logoBase64: "",
      seeded: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/shop`).update({
      logoBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==",
      logoZoom: 1.25,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Sale & Expense with performedBy salesman attribution succeed
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/sales/sale_staff_1`).set({
      userId: ALICE_UID,
      productId: "prod_1",
      productName: "Classmate A4 Notebook (200p)",
      quantity: 3,
      unitCost: 42,
      unitSell: 65,
      totalRevenue: 195,
      totalProfit: 69,
      saleDate: "2026-12-09",
      performedBy: "Arshad",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/expenses/exp_staff_1`).set({
      userId: ALICE_UID,
      title: "Counter tea",
      category: "Daily",
      amount: 60,
      timeLabel: "10:15 AM",
      expenseDate: "2026-12-09",
      performedBy: "Hamed",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // ActivityLog create & list succeed
  const logRef = aliceDb.doc(`users/${ALICE_UID}/activity_logs/log_1`);
  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      actorName: "Arshad",
      actionType: "sale",
      title: "Sold 3× Classmate A4 Notebook (200p)",
      details: "Revenue ₹195 • Margin +₹69",
      amountDisplay: "+₹195",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/activity_logs`).get());

  // ActivityLog cannot be tampered with via update, and cross-user delete fails
  await assertFails(
    logRef.update({
      actorName: "Hamed",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/activity_logs/log_1`).delete());
  // Owner can delete own activity logs during a full shop ledger reset
  await assertSucceeds(logRef.delete());

  // Invalid actionType fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/activity_logs/log_bad`).set({
      userId: ALICE_UID,
      actorName: "Amjed",
      actionType: "delete_all",
      title: "Invalid action",
      details: "",
      amountDisplay: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read fails
  await assertFails(bobDb.collection(`users/${ALICE_UID}/activity_logs`).get());
});

test("CustomerRequests & StockTripItems: owner edit/delete succeed, invalid category/cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  const reqRef = aliceDb.doc(`users/${ALICE_UID}/customer_requests/req_1`);
  await assertSucceeds(
    reqRef.set({
      userId: ALICE_UID,
      itemName: "A3 Sketch & Drawing Sheets",
      category: "art",
      askCount: 4,
      note: "School art exam requirement",
      status: "needed",
      performedBy: "Arshad",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    reqRef.update({
      askCount: 5,
      status: "ordered",
      performedBy: "Hamed",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid status rejected
  await assertFails(
    reqRef.update({
      status: "cancelled",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/delete fails
  await assertFails(bobDb.collection(`users/${ALICE_UID}/customer_requests`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/customer_requests/req_1`).delete());

  // Owner delete succeeds
  await assertSucceeds(reqRef.delete());

  // Trip item edit succeeds for owner
  const tripRef = aliceDb.doc(`users/${ALICE_UID}/stock_trips/trip_edit_test`);
  const itemRef = aliceDb.doc(`users/${ALICE_UID}/stock_trips/trip_edit_test/items/item_edit_1`);
  const batch = aliceDb.batch();
  batch.set(tripRef, {
    userId: ALICE_UID,
    tripDate: "2026-12-09",
    supplierNote: "Chawri Bazar",
    extraExpense: 150,
    status: "active",
    summaryNote: "",
    summaryTotal: 0,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(itemRef, {
    userId: ALICE_UID,
    productName: "Pilot G2 Gel Pen (Blue)",
    quantity: 20,
    unitRate: 68,
    newSkuFlag: false,
    performedBy: "Hamed",
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    itemRef.update({
      productName: "Pilot G2 Gel Pen (Blue)",
      quantity: 25,
      unitRate: 65,
      performedBy: "Amjed",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(itemRef.delete());
});

test("Cash/UPI/Split sales, Cash/UPI expenses, and DailyCashClosings enforce strict schema & ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  // Split sale succeeds
  const splitSaleRef = aliceDb.doc(`users/${ALICE_UID}/sales/sale_split_1`);
  await assertSucceeds(
    splitSaleRef.set({
      userId: ALICE_UID,
      productId: "prod_1",
      productName: "Classmate A4 Notebook (200p)",
      quantity: 2,
      unitCost: 42,
      unitSell: 65,
      totalRevenue: 130,
      totalProfit: 46,
      saleDate: "2026-12-09",
      performedBy: "Hamed",
      paymentMode: "split",
      cashAmount: 50,
      upiAmount: 80,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Edit sale payment mode to UPI succeeds
  await assertSucceeds(
    splitSaleRef.update({
      paymentMode: "upi",
      cashAmount: 0,
      upiAmount: 130,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid paymentMode rejected
  await assertFails(
    splitSaleRef.update({
      paymentMode: "card",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Expense with UPI paymentMode succeeds; invalid mode fails
  const expRef = aliceDb.doc(`users/${ALICE_UID}/expenses/exp_upi_1`);
  await assertSucceeds(
    expRef.set({
      userId: ALICE_UID,
      title: "Electricity bill",
      category: "Utilities",
      amount: 500,
      timeLabel: "03:00 PM",
      expenseDate: "2026-12-09",
      performedBy: "Arshad",
      paymentMode: "upi",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    expRef.update({
      paymentMode: "card",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // DailyCashClosing create, update, list, delete succeed for owner
  const closingRef = aliceDb.doc(`users/${ALICE_UID}/cash_closings/2026-12-09`);
  await assertSucceeds(
    closingRef.set({
      userId: ALICE_UID,
      closingDate: "2026-12-09",
      openingCash: 500,
      cashTakenHome: 1200,
      remainingCounterCash: 650,
      note: "Kept change in drawer",
      closedBy: "Hamed",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    closingRef.update({
      openingCash: 500,
      cashTakenHome: 1300,
      remainingCounterCash: 550,
      note: "Updated closing",
      closedBy: "Hamed",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/cash_closings`).get());

  // Cross-user closing access fails
  await assertFails(bobDb.doc(`users/${ALICE_UID}/cash_closings/2026-12-09`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/cash_closings/2026-12-09`).delete());

  // Non-date document ID rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/cash_closings/not_a_date`).set({
      userId: ALICE_UID,
      closingDate: "2026-12-09",
      openingCash: 0,
      cashTakenHome: 0,
      remainingCounterCash: 0,
      note: "",
      closedBy: "Hamed",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Activity log with cash_closing action succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/activity_logs/log_closing_1`).set({
      userId: ALICE_UID,
      actorName: "Hamed",
      actionType: "cash_closing",
      title: "Closed shop cash (09 Dec)",
      details: "Home ₹1,300 • Left in counter ₹550",
      amountDisplay: "₹550 left",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(closingRef.delete());
});

test("ShopCategories: owner can add, rename, delete defaults & custom categories, and assign custom category to products", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  // Create default and custom categories
  const defaultCatRef = aliceDb.doc(`users/${ALICE_UID}/categories/cat_notebooks`);
  const customCatRef = aliceDb.doc(`users/${ALICE_UID}/categories/cat_guides_1`);
  await assertSucceeds(
    defaultCatRef.set({
      userId: ALICE_UID,
      key: "notebooks",
      label: "Notebooks",
      sortOrder: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    customCatRef.set({
      userId: ALICE_UID,
      key: "exam_guides",
      label: "Exam Guides",
      sortOrder: 4,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Rename category label succeeds; changing key fails
  await assertSucceeds(
    customCatRef.update({
      label: "School & Exam Guides",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    customCatRef.update({
      key: "hijacked_key",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reserved key 'all' or blank label fails
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/categories/cat_all`).set({
      userId: ALICE_UID,
      key: "all",
      label: "All",
      sortOrder: 5,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    customCatRef.update({
      label: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Product with custom category key succeeds; empty category fails
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_guide_1`).set({
      userId: ALICE_UID,
      sku: "EBA-GD-01",
      name: "NCERT Class 10 Maths Guide",
      category: "exam_guides",
      costPrice: 120,
      sellPrice: 180,
      stock: 15,
      soldMonthCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/products/prod_empty_cat`).set({
      userId: ALICE_UID,
      sku: "EBA-GD-02",
      name: "Bad Category Item",
      category: "",
      costPrice: 10,
      sellPrice: 20,
      stock: 5,
      soldMonthCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user access fails
  await assertFails(bobDb.collection(`users/${ALICE_UID}/categories`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/categories/cat_notebooks`).delete());

  // Owner can delete even default categories
  await assertSucceeds(defaultCatRef.delete());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/categories`).get());
});

test("Box/Pack pricing (₹450 / 40 pencils = ₹11.25) and Past-Date entries across Sales, Expenses, and Market Trips", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  // 1. Box/Pack product creation & edit
  const packProdRef = aliceDb.doc(`users/${ALICE_UID}/products/prod_apsara_box`);
  await assertSucceeds(
    packProdRef.set({
      userId: ALICE_UID,
      sku: "EBA-PEN-40",
      name: "Apsara Pencil",
      category: "pens",
      costPrice: 11,
      sellPrice: 15,
      stock: 40,
      soldMonthCount: 0,
      isPack: true,
      unitsPerPack: 40,
      packCostPrice: 450,
      unitCostExact: 11.25,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Invalid unitsPerPack=0 fails
  await assertFails(
    packProdRef.update({
      unitsPerPack: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 2. Past-date single-piece sale with exact unitCostExact
  const pastSaleRef = aliceDb.doc(`users/${ALICE_UID}/sales/sale_dec2`);
  await assertSucceeds(
    pastSaleRef.set({
      userId: ALICE_UID,
      productId: "prod_apsara_box",
      productName: "Apsara Pencil",
      quantity: 1,
      unitCost: 11,
      unitSell: 15,
      totalRevenue: 15,
      totalProfit: 4,
      saleDate: "2026-12-02",
      performedBy: "Amjed",
      paymentMode: "cash",
      cashAmount: 15,
      upiAmount: 0,
      unitCostExact: 11.25,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    pastSaleRef.update({
      saleDate: "2026-12-03",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 3. Past-date Rent expense + date edit + delete
  const pastRentRef = aliceDb.doc(`users/${ALICE_UID}/expenses/exp_rent_dec2`);
  await assertSucceeds(
    pastRentRef.set({
      userId: ALICE_UID,
      title: "December Shop Rent",
      category: "Rent",
      amount: 12000,
      timeLabel: "02 Dec",
      expenseDate: "2026-12-02",
      performedBy: "Hamed",
      paymentMode: "upi",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    pastRentRef.update({
      expenseDate: "2026-12-01",
      timeLabel: "01 Dec",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(pastRentRef.delete());

  // 4. Past-date completed market trip create + delete (cross-user denied)
  const pastTripRef = aliceDb.doc(`users/${ALICE_UID}/stock_trips/trip_dec2`);
  await assertSucceeds(
    pastTripRef.set({
      userId: ALICE_UID,
      tripDate: "2026-12-02",
      supplierNote: "Chawri Bazar Past Trip",
      extraExpense: 200,
      status: "completed",
      summaryNote: "Apsara boxes + notebooks • ₹200 auto",
      summaryTotal: 4200,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/stock_trips/trip_dec2`).delete());
  await assertSucceeds(pastTripRef.delete());
});

test("Split Cash+UPI expenses (₹1000 = ₹500 cash + ₹500 UPI) and custom Expense Categories CRUD", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  // 1. Custom expense categories: create default + custom, rename, delete default, deny cross-user
  const defaultExpCatRef = aliceDb.doc(`users/${ALICE_UID}/expense_categories/exp_cat_daily`);
  const customExpCatRef = aliceDb.doc(`users/${ALICE_UID}/expense_categories/exp_cat_market_trip`);
  await assertSucceeds(
    defaultExpCatRef.set({
      userId: ALICE_UID,
      key: "Daily",
      label: "Daily",
      sortOrder: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    customExpCatRef.set({
      userId: ALICE_UID,
      key: "market_trip",
      label: "Market Trip",
      sortOrder: 4,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    customExpCatRef.update({
      label: "Wholesale Market Trip",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/expense_categories`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/expense_categories/exp_cat_daily`).delete());
  await assertSucceeds(defaultExpCatRef.delete());

  // 2. Split expense with custom category: ₹1000 = ₹500 Cash + ₹500 UPI
  const splitExpRef = aliceDb.doc(`users/${ALICE_UID}/expenses/exp_split_market`);
  await assertSucceeds(
    splitExpRef.set({
      userId: ALICE_UID,
      title: "Market Trip Auto & Goods",
      category: "market_trip",
      amount: 1000,
      timeLabel: "02:30 PM",
      expenseDate: "2026-12-10",
      performedBy: "Amjed",
      paymentMode: "split",
      cashAmount: 500,
      upiAmount: 500,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    splitExpRef.update({
      amount: 1200,
      paymentMode: "split",
      cashAmount: 700,
      upiAmount: 500,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  // Negative split amount rejected
  await assertFails(
    splitExpRef.update({
      cashAmount: -50,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertSucceeds(splitExpRef.delete());
});

test("Day Total Sale (lump-sum Cash + Bank/UPI for any date) and editing past-date sales", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 1000);

  // 1. Create a lump-sum Day Total Sale for a past date (2 Dec) with Cash + UPI
  const dayTotalRef = aliceDb.doc(`users/${ALICE_UID}/sales/sale_day_total_dec2`);
  await assertSucceeds(
    dayTotalRef.set({
      userId: ALICE_UID,
      productId: "day_total_sale",
      productName: "Day Total Sale",
      quantity: 1,
      unitCost: 6200,
      unitCostExact: 6200.0,
      unitSell: 7700,
      totalRevenue: 7700,
      totalProfit: 1500,
      saleDate: "2026-12-02",
      performedBy: "Hamed",
      paymentMode: "split",
      cashAmount: 4500,
      upiAmount: 3200,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.doc(`users/${ALICE_UID}/sales/sale_day_total_dec2`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/sales/sale_day_total_dec2`).update({
      cashAmount: 5000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 2. Edit past-date Day Total Sale: change date, label, Cash/UPI split, and Est. Profit (unitCost)
  await assertSucceeds(
    dayTotalRef.update({
      productName: "Busy Market Day Total",
      quantity: 1,
      unitCost: 6000,
      unitCostExact: 6000.0,
      unitSell: 8500,
      totalRevenue: 8500,
      totalProfit: 2500,
      saleDate: "2026-12-03",
      performedBy: "Arshad",
      paymentMode: "split",
      cashAmount: 5000,
      upiAmount: 3500,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // 3. Invalid negative cashAmount or bad saleDate rejected
  await assertFails(
    dayTotalRef.update({
      cashAmount: -100,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    dayTotalRef.update({
      saleDate: "02-12-2026",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(dayTotalRef.delete());
});

test("ShopSettings app update banner: owner can publish HTTPS link and clear it; non-HTTPS or cross-user fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();
  const shopRef = aliceDb.doc(`users/${ALICE_UID}/settings/shop`);

  await assertSucceeds(
    shopRef.set({
      userId: ALICE_UID,
      displayName: "Everyday Book Agency",
      logoUrl: "https://example.com/logo.png",
      wordmarkUrl: "https://example.com/wordmark.png",
      logoShape: "circle",
      logoZoom: 1.0,
      logoPanX: 0.0,
      logoPanY: 0.0,
      seeded: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner publishes valid HTTPS update link
  await assertSucceeds(
    shopRef.update({
      latestVersionCode: 2,
      latestVersionName: "1.1",
      updateDownloadUrl: "https://drive.google.com/file/d/example_apk/view",
      updateNotes: "Faster offline sync and cleaner closing sheet",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner clears banner (empty URL)
  await assertSucceeds(
    shopRef.update({
      latestVersionCode: 0,
      latestVersionName: "",
      updateDownloadUrl: "",
      updateNotes: "",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Insecure HTTP or javascript: URLs rejected
  await assertFails(
    shopRef.update({
      latestVersionCode: 2,
      latestVersionName: "1.1",
      updateDownloadUrl: "http://insecure.example.com/app.apk",
      updateNotes: "",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    shopRef.update({
      latestVersionCode: 2,
      latestVersionName: "1.1",
      updateDownloadUrl: "javascript:alert(1)",
      updateNotes: "",
      updatedAt: new Date(Date.now() - 250),
    })
  );

  // Negative version code rejected
  await assertFails(
    shopRef.update({
      latestVersionCode: -1,
      latestVersionName: "1.1",
      updateDownloadUrl: "https://drive.google.com/file/d/example/view",
      updateNotes: "",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Cross-user publish rejected
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/settings/shop`).update({
      latestVersionCode: 99,
      latestVersionName: "9.9",
      updateDownloadUrl: "https://evil.example.com/app.apk",
      updateNotes: "Hijack",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});





