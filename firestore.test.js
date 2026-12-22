const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const PROJECT_ID = process.env.GCP_PROJECT || "gen-lang-client-0945658811";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);
const rules = fs.readFileSync("firestore.rules", "utf8");

let testEnv;

before(async () => {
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

test("unauthenticated users cannot read or write profiles, orders, or payments", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc("cust1").get());
  await assertFails(unauth.collection("orders").doc("ord1").get());
  await assertFails(unauth.collection("payments").doc("pay1").get());
  await assertFails(unauth.collection("products").doc("prod1").set({ name: "Hack" }));
});

test("customer can create own allowed profile fields and update them, but cannot spoof verification flags or timestamps", async () => {
  const cust = testEnv.authenticatedContext("cust1").firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    cust.collection("users").doc("cust1").set({
      userId: "cust1",
      displayName: "Aarav Sharma",
      email: "aarav@example.com",
      preferredOrderType: "TAKEAWAY",
      createdAt: now,
      updatedAt: now,
    }),
  );

  // Permitted partial update preserving createdAt (updating name and profile email)
  await assertSucceeds(
    cust.collection("users").doc("cust1").update({
      displayName: "Aarav S.",
      email: "aarav.sharma@example.com",
      updatedAt: new Date(Date.now() - 500),
    }),
  );

  // Future timestamp tampering rejected
  await assertFails(
    cust.collection("users").doc("cust1").update({
      displayName: "Future Tamper",
      updatedAt: new Date(Date.now() + 60_000),
    }),
  );

  // Spoof attempt: inject phoneVerified / phoneNumber / emailVerified
  await assertFails(
    cust.collection("users").doc("cust1").update({
      phoneVerified: true,
      phoneNumber: "+919876543210",
      emailVerified: true,
      updatedAt: new Date(Date.now() - 200),
    }),
  );

  // Cross-user read denied
  const other = testEnv.authenticatedContext("cust2").firestore();
  await assertFails(other.collection("users").doc("cust1").get());
});

test("clients cannot write directly to orders, payments, admins, staff, settings, tables, idempotency_keys, or audit_logs", async () => {
  const cust = testEnv.authenticatedContext("cust1").firestore();
  await assertFails(
    cust.collection("orders").doc("ord1").set({ customerUid: "cust1", grandTotalPaise: 100 }),
  );
  await assertFails(
    cust.collection("payments").doc("pay1").set({ orderId: "ord1", status: "PAID" }),
  );
  await assertFails(
    cust.collection("admins").doc("cust1").set({ role: "OWNER", active: true }),
  );
  await assertFails(
    cust.collection("staff").doc("cust1").set({ role: "STAFF", active: true }),
  );
  await assertFails(
    cust.collection("settings").doc("tax").set({ gstEnabled: false }),
  );
  await assertFails(cust.collection("tables").doc("t1").get());
  await assertFails(cust.collection("idempotency_keys").doc("k1").get());
  await assertFails(cust.collection("audit_logs").doc("log1").set({ action: "FAKE" }));
});

test("customer can read own orders and notifications only via aligned queries", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("orders")
      .doc("ord_c1")
      .set({ customerUid: "cust1", orderCode: "RC-1", grandTotalPaise: 15000 });
    await db
      .collection("orders")
      .doc("ord_c2")
      .set({ customerUid: "cust2", orderCode: "RC-2", grandTotalPaise: 25000 });
    await db
      .collection("notifications")
      .doc("n1")
      .set({ recipientUid: "cust1", title: "Ready", body: "Order ready" });
    await db
      .collection("notifications")
      .doc("n2")
      .set({ recipientUid: "cust2", title: "Other", body: "Secret" });
  });

  const c1 = testEnv.authenticatedContext("cust1").firestore();
  await assertSucceeds(c1.collection("orders").doc("ord_c1").get());
  await assertFails(c1.collection("orders").doc("ord_c2").get());
  await assertSucceeds(c1.collection("orders").where("customerUid", "==", "cust1").get());
  await assertFails(c1.collection("orders").get());

  await assertSucceeds(
    c1.collection("notifications").where("recipientUid", "==", "cust1").get(),
  );
  await assertFails(c1.collection("notifications").doc("n2").get());
});

test("authorized staff with manageMenu can edit products while customers cannot", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("staff").doc("staff1").set({
      role: "STAFF",
      active: true,
      permissions: { manageMenu: true },
    });
  });

  const staff = testEnv.authenticatedContext("staff1").firestore();
  const cust = testEnv.authenticatedContext("cust1").firestore();

  const validProduct = {
    categoryId: "cat_coffee",
    name: "Kesar Cold Brew",
    description: "Slow-steeped saffron cold brew",
    basePricePaise: 22000,
    veg: true,
    featured: true,
    available: true,
  };

  await assertSucceeds(staff.collection("products").doc("prod1").set(validProduct));
  await assertFails(cust.collection("products").doc("prod1").update({ basePricePaise: 100 }));
  await assertSucceeds(cust.collection("products").doc("prod1").get());
});

test("owner can read audit logs and tables while customers cannot", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc("owner1").set({ role: "OWNER", active: true });
    await db
      .collection("audit_logs")
      .doc("log1")
      .set({ action: "TAX_UPDATED", summary: "Updated CGST" });
    await db
      .collection("tables")
      .doc("t1")
      .set({ tableNumber: "T1", active: true, tokenHash: "abc" });
  });

  const owner = testEnv.authenticatedContext("owner1").firestore();
  const cust = testEnv.authenticatedContext("cust1").firestore();
  await assertSucceeds(owner.collection("audit_logs").doc("log1").get());
  await assertFails(cust.collection("audit_logs").doc("log1").get());
  await assertSucceeds(owner.collection("tables").doc("t1").get());
  await assertFails(cust.collection("tables").doc("t1").get());
});
