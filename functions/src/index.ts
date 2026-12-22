import * as crypto from "crypto";
import { initializeApp } from "firebase-admin/app";
import { getAuth, UserRecord } from "firebase-admin/auth";
import {
  DocumentReference,
  FieldValue,
  getFirestore,
  Timestamp,
  Transaction,
} from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { onDocumentUpdated } from "firebase-functions/v2/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import {
  calculateBill,
  CouponData,
  DEFAULT_TAX_SETTINGS,
  evaluateCouponDiscount,
  OrderType,
  TaxSettingsData,
} from "./pricing";

initializeApp();

const REGION = "asia-south1";
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-rajveerc-b384152a-bb11-4271-8bb9-8632da05537b";

const db = getFirestore(DATABASE_ID);
const E164_REGEX = /^\+[1-9]\d{7,14}$/;
const GSTIN_REGEX = /^[0-9A-Z]{15}$/;

type StaffRole = "OWNER" | "MANAGER" | "STAFF";
type OrderStatus =
  | "PLACED"
  | "ACCEPTED"
  | "PREPARING"
  | "READY"
  | "COMPLETED"
  | "CANCELLED";
type PaymentStatus = "PENDING" | "PAID" | "VOIDED" | "REFUND_DUE";
type PaymentMethod = "CASH" | "UPI";

interface StaffActor {
  uid: string;
  displayName: string;
  email: string;
  role: StaffRole;
  isAdmin: boolean;
  permissions: Record<string, boolean>;
}

const DEFAULT_ROLE_PERMISSIONS: Record<StaffRole, Record<string, boolean>> = {
  OWNER: {
    manageOrders: true,
    confirmPayments: true,
    manageMenu: true,
    manageTables: true,
    manageCoupons: true,
    manageBanners: true,
    viewReports: true,
    manageTaxSettings: true,
    manageCustomers: true,
    manageStaff: true,
    voidPaidOrder: true,
    viewAuditLogs: true,
  },
  MANAGER: {
    manageOrders: true,
    confirmPayments: true,
    manageMenu: true,
    manageTables: true,
    manageCoupons: true,
    manageBanners: true,
    viewReports: true,
    manageTaxSettings: false,
    manageCustomers: true,
    manageStaff: false,
    voidPaidOrder: true,
    viewAuditLogs: true,
  },
  STAFF: {
    manageOrders: true,
    confirmPayments: false,
    manageMenu: false,
    manageTables: false,
    manageCoupons: false,
    manageBanners: false,
    viewReports: false,
    manageTaxSettings: false,
    manageCustomers: false,
    manageStaff: false,
    voidPaidOrder: false,
    viewAuditLogs: false,
  },
};

const ALLOWED_TRANSITIONS: Record<OrderStatus, OrderStatus[]> = {
  PLACED: ["ACCEPTED", "CANCELLED"],
  ACCEPTED: ["PREPARING", "CANCELLED"],
  PREPARING: ["READY", "CANCELLED"],
  READY: ["COMPLETED", "CANCELLED"],
  COMPLETED: [],
  CANCELLED: [],
};

function sha256Hex(value: string): string {
  return crypto.createHash("sha256").update(value, "utf8").digest("hex");
}

function safeHashEqual(expectedHex: string, actualHex: string): boolean {
  const a = Buffer.from(expectedHex, "utf8");
  const b = Buffer.from(actualHex, "utf8");
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

function requireAuthUid(auth: { uid: string } | undefined): string {
  if (!auth?.uid) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  return auth.uid;
}

/**
 * Live RBAC check against Firestore admins/{uid} or staff/{uid}.
 * Never trusts stale client claims alone.
 */
async function requireStaffPermission(
  uid: string,
  requiredPermission?: string,
  ownerOnly = false,
): Promise<StaffActor> {
  const adminSnap = await db.collection("admins").doc(uid).get();
  if (adminSnap.exists && adminSnap.data()?.active === true) {
    const data = adminSnap.data() ?? {};
    const role: StaffRole = data.role === "OWNER" ? "OWNER" : "MANAGER";
    if (ownerOnly && role !== "OWNER") {
      throw new HttpsError("permission-denied", "Owner authorization required.");
    }
    const permissions: Record<string, boolean> = {
      ...DEFAULT_ROLE_PERMISSIONS[role],
      ...((data.permissions as Record<string, boolean> | undefined) ?? {}),
    };
    if (requiredPermission && role !== "OWNER" && !permissions[requiredPermission]) {
      throw new HttpsError(
        "permission-denied",
        `Missing required permission: ${requiredPermission}.`,
      );
    }
    return {
      uid,
      displayName: String(data.displayName || data.email || "Admin"),
      email: String(data.email || ""),
      role,
      isAdmin: true,
      permissions,
    };
  }

  if (ownerOnly) {
    throw new HttpsError("permission-denied", "Owner authorization required.");
  }

  const staffSnap = await db.collection("staff").doc(uid).get();
  if (staffSnap.exists && staffSnap.data()?.active === true) {
    const data = staffSnap.data() ?? {};
    const permissions: Record<string, boolean> = {
      ...DEFAULT_ROLE_PERMISSIONS.STAFF,
      ...((data.permissions as Record<string, boolean> | undefined) ?? {}),
    };
    if (requiredPermission && !permissions[requiredPermission]) {
      throw new HttpsError(
        "permission-denied",
        `Missing required permission: ${requiredPermission}.`,
      );
    }
    return {
      uid,
      displayName: String(data.displayName || data.email || "Staff"),
      email: String(data.email || ""),
      role: "STAFF",
      isAdmin: false,
      permissions,
    };
  }

  throw new HttpsError(
    "permission-denied",
    "Active Rajveer Cafe staff authorization required.",
  );
}

/**
 * Verifies that the customer has an active account and a Firebase Phone OTP-verified
 * E.164 mobile number directly via Firebase Admin Auth.
 * Email is stored as a profile field only; email verification is NOT required.
 */
async function assertPhoneVerifiedCustomer(uid: string): Promise<UserRecord> {
  const user = await getAuth().getUser(uid);
  if (user.disabled) {
    throw new HttpsError("permission-denied", "This account has been disabled.");
  }
  const hasPhoneProvider = user.providerData.some((p) => p.providerId === "phone");
  if (!user.phoneNumber || !E164_REGEX.test(user.phoneNumber) || !hasPhoneProvider) {
    throw new HttpsError(
      "failed-precondition",
      "Mobile number OTP verification is mandatory before placing an order.",
    );
  }
  return user;
}

function parseTaxSettings(raw: FirebaseFirestore.DocumentData | undefined): TaxSettingsData {
  if (!raw) return DEFAULT_TAX_SETTINGS;
  return {
    gstEnabled: raw.gstEnabled !== false,
    cgstBps: Number.isFinite(Number(raw.cgstBps)) ? Number(raw.cgstBps) : 250,
    sgstBps: Number.isFinite(Number(raw.sgstBps)) ? Number(raw.sgstBps) : 250,
    taxInclusive: raw.taxInclusive === true,
    takeawayPackagingPaise: Number.isFinite(Number(raw.takeawayPackagingPaise))
      ? Number(raw.takeawayPackagingPaise)
      : 1500,
    qrDefaultTtlHours: Number.isFinite(Number(raw.qrDefaultTtlHours))
      ? Number(raw.qrDefaultTtlHours)
      : 24,
  };
}

interface ParsedQrInput {
  identifier: string;
  version?: number;
  rawToken: string;
}

function parseTableQrInput(input: string): ParsedQrInput {
  const trimmed = input.trim();
  if (!trimmed) {
    throw new HttpsError("invalid-argument", "Table QR token is required for dine-in.");
  }
  if (trimmed.startsWith("{")) {
    try {
      const parsed = JSON.parse(trimmed) as {
        tableId?: string;
        tableNumber?: string;
        tokenVersion?: number;
        token?: string;
      };
      const identifier = String(parsed.tableId || parsed.tableNumber || "").trim();
      const rawToken = String(parsed.token || "").trim();
      if (!identifier || !rawToken) {
        throw new Error("missing fields");
      }
      return {
        identifier,
        version: typeof parsed.tokenVersion === "number" ? parsed.tokenVersion : undefined,
        rawToken,
      };
    } catch {
      throw new HttpsError("invalid-argument", "Invalid table QR payload.");
    }
  }
  const parts = trimmed.split(":");
  if (parts.length === 4 && (parts[0] === "RAJVEER" || parts[0] === "RC")) {
    const versionNum = Number(parts[2]);
    return {
      identifier: parts[1].trim(),
      version: Number.isInteger(versionNum) ? versionNum : undefined,
      rawToken: parts[3].trim(),
    };
  }
  if (parts.length === 3 && (parts[0] === "RAJVEER" || parts[0] === "RC")) {
    return { identifier: parts[1].trim(), rawToken: parts[2].trim() };
  }
  if (parts.length === 2) {
    return { identifier: parts[0].trim(), rawToken: parts[1].trim() };
  }
  throw new HttpsError(
    "invalid-argument",
    "Scan a valid Rajveer Cafe table QR or enter code as TABLE:TOKEN.",
  );
}

async function resolveTableDocRef(identifier: string): Promise<DocumentReference> {
  const directRef = db.collection("tables").doc(identifier);
  const directSnap = await directRef.get();
  if (directSnap.exists) return directRef;

  const byNumber = await db
    .collection("tables")
    .where("tableNumber", "==", identifier.toUpperCase())
    .limit(1)
    .get();
  if (!byNumber.empty) return byNumber.docs[0].ref;

  throw new HttpsError("not-found", "Table not found. Please scan the current table QR.");
}

function assertTableTokenValid(
  tableData: FirebaseFirestore.DocumentData,
  parsed: ParsedQrInput,
  nowMillis: number,
): { tableNumber: string; label: string; tokenVersion: number; expiresAtMillis: number } {
  if (tableData.active !== true) {
    throw new HttpsError("failed-precondition", "This dining table is currently inactive.");
  }
  const storedHash = String(tableData.tokenHash || "");
  if (!storedHash || !parsed.rawToken) {
    throw new HttpsError("permission-denied", "Invalid table verification token.");
  }
  const tokenVersion = Number(tableData.tokenVersion || 1);
  if (parsed.version !== undefined && parsed.version !== tokenVersion) {
    throw new HttpsError(
      "failed-precondition",
      "This table QR has been rotated. Please scan the new QR at your table.",
    );
  }
  const expiresAtTs = tableData.tokenExpiresAt as Timestamp | undefined;
  const expiresAtMillis = expiresAtTs ? expiresAtTs.toMillis() : Number(tableData.tokenExpiresAtMillis || 0);
  if (expiresAtMillis <= nowMillis) {
    throw new HttpsError(
      "failed-precondition",
      "This table QR has expired. Ask staff to refresh the table QR.",
    );
  }
  const incomingHash = sha256Hex(parsed.rawToken);
  if (!safeHashEqual(storedHash, incomingHash)) {
    throw new HttpsError(
      "permission-denied",
      "Table QR verification failed. Please scan the official Rajveer Cafe QR.",
    );
  }
  return {
    tableNumber: String(tableData.tableNumber || ""),
    label: String(tableData.label || ""),
    tokenVersion,
    expiresAtMillis,
  };
}

function writeAudit(
  tx: Transaction,
  actor: StaffActor,
  action: string,
  targetPath: string,
  summary: string,
): void {
  const ref = db.collection("audit_logs").doc();
  tx.set(ref, {
    actorUid: actor.uid,
    actorName: actor.displayName,
    actorRole: actor.role,
    action,
    targetPath,
    summary,
    createdAt: FieldValue.serverTimestamp(),
  });
}

function generateOrderCode(): string {
  const digits = crypto.randomInt(1000, 9999);
  const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ";
  const c1 = chars[crypto.randomInt(0, chars.length)];
  const c2 = chars[crypto.randomInt(0, chars.length)];
  return `RC-${c1}${c2}${digits}`;
}

function generatePickupToken(): string {
  return `T-${crypto.randomInt(100, 999)}`;
}

async function pushFcmToUser(
  recipientUid: string,
  title: string,
  body: string,
  orderId = "",
): Promise<void> {
  if (!recipientUid) return;
  try {
    const userDoc = await db.collection("users").doc(recipientUid).get();
    const tokens = (userDoc.data()?.fcmTokens as string[] | undefined)?.filter(
      (t) => typeof t === "string" && t.length > 0,
    );
    if (!tokens || tokens.length === 0) return;
    await getMessaging().sendEachForMulticast({
      tokens: tokens.slice(0, 10),
      notification: { title, body },
      data: { orderId, title, body },
    });
  } catch (err) {
    console.warn("FCM delivery warning for", recipientUid, err);
  }
}

// =========================================================================
// 1. Validate Table QR Token (read-only verification before checkout)
// =========================================================================
export const validateTableToken = onCall({ region: REGION }, async (request) => {
  requireAuthUid(request.auth);
  const qrInput = String(request.data?.qrInput || "");
  const parsed = parseTableQrInput(qrInput);
  const tableRef = await resolveTableDocRef(parsed.identifier);
  const snap = await tableRef.get();
  if (!snap.exists) {
    throw new HttpsError("not-found", "Dining table not found.");
  }
  const validated = assertTableTokenValid(snap.data() ?? {}, parsed, Date.now());
  return {
    tableId: snap.id,
    tableNumber: validated.tableNumber,
    label: validated.label,
    tokenVersion: validated.tokenVersion,
    expiresAtMillis: validated.expiresAtMillis,
  };
});

// =========================================================================
// 2. Create Order (Phone OTP-verified Auth + Server Pricing + Idempotent Tx)
// =========================================================================
export const createOrder = onCall({ region: REGION }, async (request) => {
  const uid = requireAuthUid(request.auth);
  const userRecord = await assertPhoneVerifiedCustomer(uid);

  const rawItems = Array.isArray(request.data?.items) ? request.data.items : [];
  if (rawItems.length === 0 || rawItems.length > 40) {
    throw new HttpsError("invalid-argument", "Order must contain between 1 and 40 items.");
  }
  const orderType: OrderType =
    request.data?.orderType === "DINE_IN" ? "DINE_IN" : "TAKEAWAY";
  const tableQrInput = String(request.data?.tableQrInput || "").trim();
  const couponCode = String(request.data?.couponCode || "").trim().toUpperCase();
  const idempotencyKey = String(request.data?.idempotencyKey || "").trim();

  if (idempotencyKey.length < 8 || idempotencyKey.length > 128) {
    throw new HttpsError("invalid-argument", "A valid idempotencyKey is required.");
  }

  let parsedQr: ParsedQrInput | null = null;
  let tableRef: DocumentReference | null = null;
  if (orderType === "DINE_IN") {
    parsedQr = parseTableQrInput(tableQrInput);
    tableRef = await resolveTableDocRef(parsedQr.identifier);
  }

  const idemDocRef = db
    .collection("idempotency_keys")
    .doc(sha256Hex(`order:${uid}:${idempotencyKey}`));
  const taxRef = db.collection("settings").doc("tax");
  const couponRef = couponCode ? db.collection("coupons").doc(couponCode) : null;
  const userRef = db.collection("users").doc(uid);

  const result = await db.runTransaction(async (tx) => {
    const nowMillis = Date.now();
    const idemSnap = await tx.get(idemDocRef);
    if (idemSnap.exists) {
      const existing = idemSnap.data() ?? {};
      return {
        orderId: String(existing.orderId || ""),
        orderCode: String(existing.orderCode || ""),
        pickupToken: String(existing.pickupToken || ""),
        grandTotalPaise: Number(existing.grandTotalPaise || 0),
        idempotentReplay: true,
      };
    }

    const [taxSnap, tableSnap, couponSnap] = await Promise.all([
      tx.get(taxRef),
      tableRef ? tx.get(tableRef) : Promise.resolve(null),
      couponRef ? tx.get(couponRef) : Promise.resolve(null),
    ]);

    let verifiedTableId = "";
    let verifiedTableNumber = "";
    if (orderType === "DINE_IN") {
      if (!tableSnap || !tableSnap.exists || !parsedQr) {
        throw new HttpsError("not-found", "Dining table not found.");
      }
      const verified = assertTableTokenValid(tableSnap.data() ?? {}, parsedQr, nowMillis);
      verifiedTableId = tableSnap.id;
      verifiedTableNumber = verified.tableNumber;
    }

    // Read every product inside the transaction to prevent price/availability drift.
    const productIds: string[] = Array.from(
      new Set(rawItems.map((i: { productId?: string }) => String(i.productId || "").trim())),
    );
    if (productIds.some((id) => !id)) {
      throw new HttpsError("invalid-argument", "Each cart item must include a valid productId.");
    }
    const productSnaps = await Promise.all(
      productIds.map((pid) => tx.get(db.collection("products").doc(pid))),
    );
    const productMap = new Map<string, FirebaseFirestore.DocumentData>();
    productSnaps.forEach((snap) => {
      if (snap.exists) {
        productMap.set(snap.id, snap.data() ?? {});
      }
    });

    const orderLineItems: Array<Record<string, unknown>> = [];
    let subtotalPaise = 0;

    for (const rawItem of rawItems as Array<{
      productId?: string;
      variantId?: string;
      addOnIds?: string[];
      quantity?: number;
      notes?: string;
    }>) {
      const productId = String(rawItem.productId || "").trim();
      const qty = Number(rawItem.quantity);
      if (!Number.isInteger(qty) || qty < 1 || qty > 50) {
        throw new HttpsError("invalid-argument", "Item quantity must be between 1 and 50.");
      }
      const prod = productMap.get(productId);
      if (!prod) {
        throw new HttpsError("not-found", `Menu item not found: ${productId}`);
      }
      if (prod.available !== true) {
        throw new HttpsError(
          "failed-precondition",
          `${String(prod.name || "Item")} is currently unavailable.`,
        );
      }

      const basePrice = Math.max(0, Math.round(Number(prod.basePricePaise || 0)));
      const variants = (Array.isArray(prod.variants) ? prod.variants : []) as Array<{
        id?: string;
        name?: string;
        priceDeltaPaise?: number;
      }>;
      let variantName = "";
      let variantDelta = 0;
      const requestedVariantId = String(rawItem.variantId || "").trim();
      if (requestedVariantId) {
        const matchedVariant = variants.find((v) => v.id === requestedVariantId);
        if (!matchedVariant) {
          throw new HttpsError("invalid-argument", `Selected variant is unavailable for ${prod.name}.`);
        }
        variantName = String(matchedVariant.name || "");
        variantDelta = Math.round(Number(matchedVariant.priceDeltaPaise || 0));
      }

      const addOns = (Array.isArray(prod.addOns) ? prod.addOns : []) as Array<{
        id?: string;
        name?: string;
        pricePaise?: number;
        available?: boolean;
      }>;
      const requestedAddOnIds = Array.isArray(rawItem.addOnIds)
        ? rawItem.addOnIds.map((a) => String(a))
        : [];
      const addOnNames: string[] = [];
      let addOnTotal = 0;
      for (const addOnId of requestedAddOnIds) {
        const matchedAddOn = addOns.find((a) => a.id === addOnId);
        if (!matchedAddOn || matchedAddOn.available === false) {
          throw new HttpsError("failed-precondition", `Selected add-on is unavailable for ${prod.name}.`);
        }
        addOnNames.push(String(matchedAddOn.name || ""));
        addOnTotal += Math.max(0, Math.round(Number(matchedAddOn.pricePaise || 0)));
      }

      const unitPricePaise = Math.max(0, basePrice + variantDelta + addOnTotal);
      const lineTotalPaise = unitPricePaise * qty;
      subtotalPaise += lineTotalPaise;

      orderLineItems.push({
        productId,
        productName: String(prod.name || ""),
        variantName,
        addOnNames,
        quantity: qty,
        unitPricePaise,
        lineTotalPaise,
        notes: String(rawItem.notes || "").trim().slice(0, 200),
      });
    }

    let discountPaise = 0;
    let appliedCouponCode = "";
    if (couponCode) {
      if (!couponSnap || !couponSnap.exists) {
        throw new HttpsError("not-found", `Coupon ${couponCode} not found.`);
      }
      const c = couponSnap.data() ?? {};
      const couponData: CouponData = {
        code: String(c.code || couponCode),
        type: c.type === "PERCENT_BPS" ? "PERCENT_BPS" : "FLAT_PAISE",
        value: Number(c.value || 0),
        minOrderPaise: Number(c.minOrderPaise || 0),
        maxDiscountPaise: Number(c.maxDiscountPaise || 0),
        validFromMillis: Number(c.validFromMillis || 0),
        validUntilMillis: Number(c.validUntilMillis || 0),
        maxUses: Number(c.maxUses || 0),
        usedCount: Number(c.usedCount || 0),
        active: c.active === true,
      };
      const evalResult = evaluateCouponDiscount(couponData, subtotalPaise, nowMillis);
      if (!evalResult.valid) {
        throw new HttpsError("failed-precondition", evalResult.reason || "Coupon cannot be applied.");
      }
      discountPaise = evalResult.discountPaise;
      appliedCouponCode = couponData.code;
      tx.update(couponRef!, {
        usedCount: FieldValue.increment(1),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    const taxSettings = parseTaxSettings(taxSnap.data());
    const breakdown = calculateBill(subtotalPaise, discountPaise, orderType, taxSettings);

    const orderRef = db.collection("orders").doc();
    const orderCode = generateOrderCode();
    const pickupToken = orderType === "TAKEAWAY" ? generatePickupToken() : "";
    const customerName = String(userRecord.displayName || userRecord.email || "Guest").slice(0, 60);

    tx.set(orderRef, {
      orderCode,
      customerUid: uid,
      customerName,
      customerPhone: userRecord.phoneNumber || "",
      orderType,
      tableId: verifiedTableId,
      tableNumber: verifiedTableNumber,
      pickupToken,
      items: orderLineItems,
      couponCode: appliedCouponCode,
      subtotalPaise: breakdown.subtotalPaise,
      discountPaise: breakdown.discountPaise,
      taxablePaise: breakdown.taxablePaise,
      cgstPaise: breakdown.cgstPaise,
      sgstPaise: breakdown.sgstPaise,
      packagingFeePaise: breakdown.packagingFeePaise,
      grandTotalPaise: breakdown.grandTotalPaise,
      taxInclusive: breakdown.taxInclusive,
      status: "PLACED" as OrderStatus,
      version: 1,
      paymentStatus: "PENDING" as PaymentStatus,
      paymentMethod: "",
      paymentId: "",
      paidBy: "",
      cancelReason: "",
      idempotencyKey,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.set(idemDocRef, {
      scope: "CREATE_ORDER",
      ownerUid: uid,
      orderId: orderRef.id,
      orderCode,
      pickupToken,
      grandTotalPaise: breakdown.grandTotalPaise,
      createdAt: FieldValue.serverTimestamp(),
    });

    const userProfileUpdate: Record<string, unknown> = {
      userId: uid,
      phoneNumber: userRecord.phoneNumber || "",
      phoneVerified: true,
      accountDisabled: false,
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (userRecord.email) {
      userProfileUpdate.email = userRecord.email;
    }
    tx.set(userRef, userProfileUpdate, { merge: true });

    const notifRef = db.collection("notifications").doc();
    tx.set(notifRef, {
      recipientUid: uid,
      title: `Order ${orderCode} placed`,
      body:
        orderType === "DINE_IN"
          ? `Sent to kitchen for Table ${verifiedTableNumber}. Pay Cash/UPI at the counter.`
          : `Pickup token ${pickupToken}. Pay Cash/UPI at the counter.`,
      orderId: orderRef.id,
      type: "ORDER_STATUS",
      read: false,
      createdAt: FieldValue.serverTimestamp(),
    });

    return {
      orderId: orderRef.id,
      orderCode,
      pickupToken,
      grandTotalPaise: breakdown.grandTotalPaise,
      idempotentReplay: false,
    };
  });

  return result;
});

// =========================================================================
// 3. Rotate / Upsert Dining Table QR Token (expiring, SHA-256 hashed)
// =========================================================================
export const rotateTableToken = onCall({ region: REGION }, async (request) => {
  const uid = requireAuthUid(request.auth);
  const actor = await requireStaffPermission(uid, "manageTables");

  const tableId = String(request.data?.tableId || "").trim();
  const tableNumber = String(request.data?.tableNumber || "").trim().toUpperCase();
  const label = String(request.data?.label || "").trim().slice(0, 60);
  const capacity = Math.min(24, Math.max(1, Number(request.data?.capacity || 4)));
  const active = request.data?.active !== false;
  const ttlHours = Math.min(720, Math.max(1, Number(request.data?.ttlHours || 24)));

  if (!tableNumber || tableNumber.length > 16) {
    throw new HttpsError("invalid-argument", "Valid table number is required.");
  }

  const rawToken = crypto.randomBytes(12).toString("hex").toUpperCase();
  const tokenHash = sha256Hex(rawToken);
  const expiresAtMillis = Date.now() + ttlHours * 3600 * 1000;
  const targetRef = tableId
    ? db.collection("tables").doc(tableId)
    : db.collection("tables").doc(tableNumber.replace(/[^A-Z0-9_-]/g, "_"));

  const rotated = await db.runTransaction(async (tx) => {
    const snap = await tx.get(targetRef);
    const nextVersion = snap.exists ? Number(snap.data()?.tokenVersion || 1) + 1 : 1;

    tx.set(
      targetRef,
      {
        tableNumber,
        label: label || `Table ${tableNumber}`,
        capacity,
        active,
        tokenHash,
        tokenVersion: nextVersion,
        tokenExpiresAt: Timestamp.fromMillis(expiresAtMillis),
        rotatedBy: actor.displayName,
        updatedAt: FieldValue.serverTimestamp(),
        ...(snap.exists ? {} : { createdAt: FieldValue.serverTimestamp() }),
      },
      { merge: true },
    );

    writeAudit(
      tx,
      actor,
      "ROTATE_TABLE_TOKEN",
      `tables/${targetRef.id}`,
      `Rotated QR for Table ${tableNumber} (v${nextVersion}, TTL ${ttlHours}h)`,
    );

    return { tokenVersion: nextVersion };
  });

  return {
    tableId: targetRef.id,
    tableNumber,
    rawToken,
    qrPayload: `RAJVEER:${targetRef.id}:${rotated.tokenVersion}:${rawToken}`,
    tokenVersion: rotated.tokenVersion,
    expiresAtMillis,
  };
});

// =========================================================================
// 4. Transition Order Status (Optimistic Concurrency + Guardrails)
// =========================================================================
export const transitionOrderStatus = onCall({ region: REGION }, async (request) => {
  const uid = requireAuthUid(request.auth);
  const actor = await requireStaffPermission(uid, "manageOrders");

  const orderId = String(request.data?.orderId || "").trim();
  const expectedStatus = String(request.data?.expectedStatus || "").trim() as OrderStatus;
  const targetStatus = String(request.data?.targetStatus || "").trim() as OrderStatus;
  const expectedVersion = Number(request.data?.expectedVersion);
  const cancelReason = String(request.data?.cancelReason || "").trim().slice(0, 240);

  if (!orderId || !ALLOWED_TRANSITIONS[expectedStatus] || !ALLOWED_TRANSITIONS[targetStatus]) {
    throw new HttpsError("invalid-argument", "Invalid order status transition request.");
  }
  if (!Number.isInteger(expectedVersion) || expectedVersion < 1) {
    throw new HttpsError("invalid-argument", "expectedVersion must be a positive integer.");
  }

  const orderRef = db.collection("orders").doc(orderId);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(orderRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Order not found.");
    }
    const order = snap.data() ?? {};
    const currentStatus = String(order.status || "PLACED") as OrderStatus;
    const currentVersion = Number(order.version || 1);
    const paymentStatus = String(order.paymentStatus || "PENDING") as PaymentStatus;

    if (currentStatus !== expectedStatus || currentVersion !== expectedVersion) {
      throw new HttpsError(
        "aborted",
        "Order was updated by another staff member. Refresh and retry.",
      );
    }
    if (!ALLOWED_TRANSITIONS[currentStatus].includes(targetStatus)) {
      throw new HttpsError(
        "failed-precondition",
        `Transition ${currentStatus} -> ${targetStatus} is not allowed.`,
      );
    }
    if (targetStatus === "COMPLETED" && paymentStatus !== "PAID") {
      throw new HttpsError(
        "failed-precondition",
        "Confirm counter Cash/UPI payment before marking this order COMPLETED.",
      );
    }

    let nextPaymentStatus = paymentStatus;
    if (targetStatus === "CANCELLED" && paymentStatus === "PAID") {
      if (!actor.isAdmin && !actor.permissions.voidPaidOrder) {
        throw new HttpsError(
          "permission-denied",
          "Cancelling a PAID order requires voidPaidOrder permission.",
        );
      }
      nextPaymentStatus = "REFUND_DUE";
    }

    tx.update(orderRef, {
      status: targetStatus,
      paymentStatus: nextPaymentStatus,
      cancelReason: targetStatus === "CANCELLED" ? cancelReason : String(order.cancelReason || ""),
      version: currentVersion + 1,
      updatedAt: FieldValue.serverTimestamp(),
    });

    const notifRef = db.collection("notifications").doc();
    const orderCode = String(order.orderCode || orderId);
    tx.set(notifRef, {
      recipientUid: String(order.customerUid || ""),
      title: `Order ${orderCode}: ${targetStatus}`,
      body:
        targetStatus === "CANCELLED" && cancelReason
          ? `Cancelled: ${cancelReason}`
          : targetStatus === "READY"
            ? "Your Rajveer Cafe order is ready! Please collect at the counter."
            : `Order status updated to ${targetStatus}.`,
      orderId,
      type: "ORDER_STATUS",
      read: false,
      createdAt: FieldValue.serverTimestamp(),
    });

    writeAudit(
      tx,
      actor,
      "TRANSITION_ORDER",
      `orders/${orderId}`,
      `${orderCode}: ${currentStatus} -> ${targetStatus} (v${currentVersion + 1})${
        targetStatus === "CANCELLED" && cancelReason ? ` — ${cancelReason}` : ""
      }`,
    );
  });

  return { ok: true };
});

// =========================================================================
// 5. Record Counter Payment (Idempotent, Append-only Ledger, Authorized Staff)
// =========================================================================
export const recordCounterPayment = onCall({ region: REGION }, async (request) => {
  const uid = requireAuthUid(request.auth);
  const actor = await requireStaffPermission(uid, "confirmPayments");

  const orderId = String(request.data?.orderId || "").trim();
  const method = String(request.data?.method || "").trim().toUpperCase() as PaymentMethod;
  const amountPaise = Math.round(Number(request.data?.amountPaise));
  const idempotencyKey = String(request.data?.idempotencyKey || "").trim();

  if (!orderId || (method !== "CASH" && method !== "UPI")) {
    throw new HttpsError("invalid-argument", "Counter payment must specify CASH or UPI.");
  }
  if (!Number.isFinite(amountPaise) || amountPaise <= 0) {
    throw new HttpsError("invalid-argument", "Valid payment amount is required.");
  }
  if (idempotencyKey.length < 8 || idempotencyKey.length > 128) {
    throw new HttpsError("invalid-argument", "A valid idempotencyKey is required.");
  }

  const idemRef = db
    .collection("idempotency_keys")
    .doc(sha256Hex(`pay:${orderId}:${idempotencyKey}`));
  const orderRef = db.collection("orders").doc(orderId);

  return db.runTransaction(async (tx) => {
    const idemSnap = await tx.get(idemRef);
    if (idemSnap.exists) {
      const existing = idemSnap.data() ?? {};
      return {
        paymentId: String(existing.paymentId || ""),
        orderId,
        method: String(existing.method || method),
        amountPaise: Number(existing.amountPaise || amountPaise),
        idempotentReplay: true,
      };
    }

    const orderSnap = await tx.get(orderRef);
    if (!orderSnap.exists) {
      throw new HttpsError("not-found", "Order not found.");
    }
    const order = orderSnap.data() ?? {};
    const status = String(order.status || "PLACED") as OrderStatus;
    const paymentStatus = String(order.paymentStatus || "PENDING") as PaymentStatus;
    const grandTotalPaise = Math.round(Number(order.grandTotalPaise || 0));

    if (status === "CANCELLED") {
      throw new HttpsError("failed-precondition", "Cannot capture payment for a CANCELLED order.");
    }
    if (paymentStatus === "PAID") {
      throw new HttpsError("already-exists", "Payment has already been confirmed for this order.");
    }
    if (amountPaise !== grandTotalPaise) {
      throw new HttpsError(
        "invalid-argument",
        `Payment amount mismatch. Expected exact total ${grandTotalPaise} paise.`,
      );
    }

    const paymentRef = db.collection("payments").doc();
    const orderCode = String(order.orderCode || orderId);
    tx.set(paymentRef, {
      orderId,
      orderCode,
      entryType: "CAPTURE",
      method,
      amountPaise,
      status: "PAID",
      recordedByUid: actor.uid,
      recordedByName: actor.displayName,
      actorRole: actor.role,
      idempotencyKey,
      reason: "Counter payment verified",
      createdAt: FieldValue.serverTimestamp(),
    });

    tx.update(orderRef, {
      paymentStatus: "PAID",
      paymentMethod: method,
      paymentId: paymentRef.id,
      paidBy: actor.displayName,
      paidAt: FieldValue.serverTimestamp(),
      version: Number(order.version || 1) + 1,
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.set(idemRef, {
      scope: "RECORD_PAYMENT",
      orderId,
      paymentId: paymentRef.id,
      method,
      amountPaise,
      createdAt: FieldValue.serverTimestamp(),
    });

    writeAudit(
      tx,
      actor,
      "CONFIRM_PAYMENT",
      `orders/${orderId}`,
      `Captured ${method} ₹${(amountPaise / 100).toFixed(2)} for ${orderCode} (payment ${paymentRef.id})`,
    );

    return {
      paymentId: paymentRef.id,
      orderId,
      method,
      amountPaise,
      idempotentReplay: false,
    };
  });
});

// =========================================================================
// 6. Reverse / Void Paid Order (Append-only Ledger Entry)
// =========================================================================
export const reversePayment = onCall({ region: REGION }, async (request) => {
  const uid = requireAuthUid(request.auth);
  const actor = await requireStaffPermission(uid, "voidPaidOrder");

  const orderId = String(request.data?.orderId || "").trim();
  const reason = String(request.data?.reason || "").trim().slice(0, 240);
  const entryType =
    request.data?.entryType === "ADJUSTMENT" ? "ADJUSTMENT" : "REVERSAL";

  if (!orderId || reason.length < 4) {
    throw new HttpsError("invalid-argument", "Order ID and clear reversal reason are required.");
  }

  const orderRef = db.collection("orders").doc(orderId);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(orderRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Order not found.");
    }
    const order = snap.data() ?? {};
    const paymentStatus = String(order.paymentStatus || "PENDING") as PaymentStatus;
    if (paymentStatus !== "PAID" && paymentStatus !== "REFUND_DUE") {
      throw new HttpsError("failed-precondition", "Only PAID or REFUND_DUE orders can be reversed.");
    }
    const amountPaise = Math.round(Number(order.grandTotalPaise || 0));
    const method: PaymentMethod = order.paymentMethod === "UPI" ? "UPI" : "CASH";
    const orderCode = String(order.orderCode || orderId);

    const revRef = db.collection("payments").doc();
    tx.set(revRef, {
      orderId,
      orderCode,
      entryType,
      method,
      amountPaise: -amountPaise,
      status: "VOIDED",
      recordedByUid: actor.uid,
      recordedByName: actor.displayName,
      actorRole: actor.role,
      idempotencyKey: `rev_${orderId}_${Date.now()}`,
      reason,
      createdAt: FieldValue.serverTimestamp(),
    });

    tx.update(orderRef, {
      paymentStatus: "VOIDED",
      version: Number(order.version || 1) + 1,
      updatedAt: FieldValue.serverTimestamp(),
    });

    writeAudit(
      tx,
      actor,
      "REVERSE_PAYMENT",
      `orders/${orderId}`,
      `${entryType} ₹${(amountPaise / 100).toFixed(2)} for ${orderCode} — ${reason}`,
    );
  });

  return { ok: true };
});

// =========================================================================
// 7. Update Configurable GST / Tax Settings
// =========================================================================
export const updateTaxSettings = onCall({ region: REGION }, async (request) => {
  const uid = requireAuthUid(request.auth);
  const actor = await requireStaffPermission(uid, "manageTaxSettings");

  const gstEnabled = request.data?.gstEnabled !== false;
  const cgstBps = Math.min(2800, Math.max(0, Math.round(Number(request.data?.cgstBps ?? 250))));
  const sgstBps = Math.min(2800, Math.max(0, Math.round(Number(request.data?.sgstBps ?? 250))));
  const taxInclusive = request.data?.taxInclusive === true;
  const gstin = String(request.data?.gstin || "").trim().toUpperCase();
  const takeawayPackagingPaise = Math.min(
    50000,
    Math.max(0, Math.round(Number(request.data?.takeawayPackagingPaise ?? 1500))),
  );
  const qrDefaultTtlHours = Math.min(
    720,
    Math.max(1, Math.round(Number(request.data?.qrDefaultTtlHours ?? 24))),
  );

  if (gstin && !GSTIN_REGEX.test(gstin)) {
    throw new HttpsError("invalid-argument", "GSTIN must be 15 alphanumeric characters.");
  }

  const taxRef = db.collection("settings").doc("tax");
  await db.runTransaction(async (tx) => {
    tx.set(
      taxRef,
      {
        gstEnabled,
        cgstBps,
        sgstBps,
        taxInclusive,
        gstin,
        takeawayPackagingPaise,
        qrDefaultTtlHours,
        cafeName: String(request.data?.cafeName || "Rajveer Cafe").trim().slice(0, 80),
        supportPhone: String(request.data?.supportPhone || "").trim().slice(0, 24),
        supportEmail: String(request.data?.supportEmail || "").trim().slice(0, 80),
        openingHours: String(request.data?.openingHours || "08:00 AM – 10:30 PM").trim().slice(0, 60),
        updatedBy: actor.displayName,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true },
    );

    writeAudit(
      tx,
      actor,
      "UPDATE_TAX_SETTINGS",
      "settings/tax",
      `GST=${gstEnabled ? `${cgstBps / 100}%+${sgstBps / 100}%` : "OFF"}, inclusive=${taxInclusive}, pkg=${takeawayPackagingPaise}p, qrTTL=${qrDefaultTtlHours}h`,
    );
  });

  return { ok: true };
});

// =========================================================================
// 8. Manage Staff / Admin Accounts (Owner-only, Last-owner Protection, Token Revocation)
// =========================================================================
export const manageStaffAccount = onCall({ region: REGION }, async (request) => {
  const uid = requireAuthUid(request.auth);
  const actor = await requireStaffPermission(uid, "manageStaff", true);

  const email = String(request.data?.email || "").trim().toLowerCase();
  const displayName = String(request.data?.displayName || "").trim().slice(0, 60);
  const role = String(request.data?.role || "STAFF").toUpperCase() as StaffRole;
  const active = request.data?.active !== false;
  const inputPerms = (request.data?.permissions as Record<string, boolean> | undefined) ?? {};

  if (!email || !["OWNER", "MANAGER", "STAFF"].includes(role)) {
    throw new HttpsError("invalid-argument", "Valid email and role (OWNER/MANAGER/STAFF) required.");
  }

  let targetUser: UserRecord;
  try {
    targetUser = await getAuth().getUserByEmail(email);
  } catch {
    throw new HttpsError(
      "not-found",
      "No Firebase Auth account exists for that email yet. Ask the staff member to sign in once first.",
    );
  }

  const sanitizedPerms: Record<string, boolean> = {};
  Object.keys(DEFAULT_ROLE_PERMISSIONS.OWNER).forEach((key) => {
    sanitizedPerms[key] =
      role === "OWNER"
        ? true
        : typeof inputPerms[key] === "boolean"
          ? inputPerms[key]
          : DEFAULT_ROLE_PERMISSIONS[role][key];
  });

  let shouldRevokeTokens = false;

  await db.runTransaction(async (tx) => {
    const targetAdminRef = db.collection("admins").doc(targetUser.uid);
    const targetStaffRef = db.collection("staff").doc(targetUser.uid);
    const [existingAdminSnap, activeOwnersSnap] = await Promise.all([
      tx.get(targetAdminRef),
      tx.get(db.collection("admins").where("role", "==", "OWNER").where("active", "==", true)),
    ]);

    const wasActiveOwner =
      existingAdminSnap.exists &&
      existingAdminSnap.data()?.role === "OWNER" &&
      existingAdminSnap.data()?.active === true;
    const demotingOrDeactivatingOwner = wasActiveOwner && (role !== "OWNER" || !active);

    if (demotingOrDeactivatingOwner && activeOwnersSnap.size <= 1) {
      throw new HttpsError(
        "failed-precondition",
        "Cannot deactivate or demote the last active OWNER account.",
      );
    }

    if (!active || (wasActiveOwner && role !== "OWNER")) {
      shouldRevokeTokens = true;
    }

    const commonDoc = {
      displayName: displayName || targetUser.displayName || email,
      email,
      role,
      active,
      permissions: sanitizedPerms,
      updatedBy: actor.uid,
      updatedAt: FieldValue.serverTimestamp(),
    };

    if (role === "OWNER" || role === "MANAGER") {
      tx.set(targetAdminRef, commonDoc, { merge: true });
      tx.delete(targetStaffRef);
    } else {
      tx.set(targetStaffRef, commonDoc, { merge: true });
      if (existingAdminSnap.exists) {
        tx.delete(targetAdminRef);
        shouldRevokeTokens = true;
      }
    }

    writeAudit(
      tx,
      actor,
      "MANAGE_STAFF",
      role === "STAFF" ? `staff/${targetUser.uid}` : `admins/${targetUser.uid}`,
      `${email} -> role=${role}, active=${active}`,
    );
  });

  await getAuth().setCustomUserClaims(targetUser.uid, { role, active });
  if (shouldRevokeTokens) {
    await getAuth().revokeRefreshTokens(targetUser.uid);
  }

  return { ok: true, targetUid: targetUser.uid };
});

// =========================================================================
// 9. Send Broadcast Notification
// =========================================================================
export const sendBroadcastNotification = onCall({ region: REGION }, async (request) => {
  const uid = requireAuthUid(request.auth);
  const actor = await requireStaffPermission(uid, "manageCustomers");

  const title = String(request.data?.title || "").trim().slice(0, 80);
  const body = String(request.data?.body || "").trim().slice(0, 240);
  if (!title || !body) {
    throw new HttpsError("invalid-argument", "Notification title and body are required.");
  }

  const notifRef = db.collection("notifications").doc();
  await db.runTransaction(async (tx) => {
    tx.set(notifRef, {
      recipientUid: "ALL",
      title,
      body,
      orderId: "",
      type: "BROADCAST",
      read: false,
      createdAt: FieldValue.serverTimestamp(),
    });
    writeAudit(tx, actor, "SEND_BROADCAST", `notifications/${notifRef.id}`, title);
  });

  return { ok: true, notificationId: notifRef.id };
});

// =========================================================================
// 10. Push FCM on Order Status Change
// =========================================================================
export const onOrderStatusUpdated = onDocumentUpdated(
  {
    document: "orders/{orderId}",
    database: DATABASE_ID,
    region: REGION,
  },
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!before || !after) return;
    if (before.status === after.status) return;

    const status = String(after.status || "");
    if (!["ACCEPTED", "PREPARING", "READY", "CANCELLED"].includes(status)) return;

    const orderCode = String(after.orderCode || event.params.orderId);
    const title = `Order ${orderCode}: ${status}`;
    const body =
      status === "ACCEPTED"
        ? "Rajveer Cafe accepted your order and queued it for the barista."
        : status === "PREPARING"
          ? "Your artisanal order is now being crafted."
          : status === "READY"
            ? after.orderType === "TAKEAWAY"
              ? `Ready for pickup! Token ${String(after.pickupToken || "")}.`
              : `Your order for Table ${String(after.tableNumber || "")} is ready.`
            : `Order cancelled${after.cancelReason ? `: ${String(after.cancelReason)}` : "."}`;

    await pushFcmToUser(String(after.customerUid || ""), title, body, event.params.orderId);
  },
);
