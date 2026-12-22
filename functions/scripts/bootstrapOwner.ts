/**
 * Offline First-Owner Bootstrap Script (Admin SDK CLI only).
 *
 * Security invariants:
 * - Zero HTTP endpoints or callable routes exist for owner promotion.
 * - Never ships inside customer-app or admin-app APKs.
 * - Requires owner-held Application Default Credentials (GOOGLE_APPLICATION_CREDENTIALS).
 *
 * Usage:
 *   cd functions
 *   npm run build
 *   export GOOGLE_APPLICATION_CREDENTIALS="/path/to/serviceAccountKey.json"
 *   node lib/scripts/bootstrapOwner.js --email owner@rajveercafe.example
 *   # or:
 *   node lib/scripts/bootstrapOwner.js --uid <FIREBASE_AUTH_UID>
 */

import { initializeApp } from "firebase-admin/app";
import { getAuth, UserRecord } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-rajveerc-b384152a-bb11-4271-8bb9-8632da05537b";

function getArg(flag: string): string | undefined {
  const idx = process.argv.indexOf(flag);
  if (idx === -1 || idx + 1 >= process.argv.length) return undefined;
  return process.argv[idx + 1]?.trim();
}

async function main(): Promise<void> {
  const email = getArg("--email");
  const uid = getArg("--uid");
  if (!email && !uid) {
    console.error("Usage: node lib/scripts/bootstrapOwner.js --email <email> | --uid <uid>");
    process.exit(1);
  }

  initializeApp();
  const auth = getAuth();
  const db = getFirestore(DATABASE_ID);

  let user: UserRecord;
  if (uid) {
    user = await auth.getUser(uid);
  } else {
    user = await auth.getUserByEmail(email!);
  }

  const ownerPermissions = {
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
  };

  await db.runTransaction(async (tx) => {
    const adminRef = db.collection("admins").doc(user.uid);
    const staffRef = db.collection("staff").doc(user.uid);
    const auditRef = db.collection("audit_logs").doc();

    tx.set(
      adminRef,
      {
        uid: user.uid,
        email: user.email ?? "",
        displayName: user.displayName ?? user.email ?? "Cafe Owner",
        role: "OWNER",
        active: true,
        permissions: ownerPermissions,
        bootstrappedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true },
    );
    tx.delete(staffRef);
    tx.set(auditRef, {
      actorUid: "OFFLINE_CLI_BOOTSTRAP",
      actorName: "Owner Bootstrap CLI",
      actorRole: "OWNER",
      action: "BOOTSTRAP_OWNER",
      targetPath: `admins/${user.uid}`,
      summary: `Promoted ${user.email ?? user.uid} to OWNER via offline Admin SDK script.`,
      createdAt: FieldValue.serverTimestamp(),
    });
  });

  await auth.setCustomUserClaims(user.uid, { role: "OWNER", active: true });
  await auth.revokeRefreshTokens(user.uid);

  console.log(`SUCCESS: ${user.email ?? user.uid} (${user.uid}) is now an active Rajveer Cafe OWNER.`);
  console.log("Ask the owner to sign out and sign back in to refresh their ID token.");
}

main().catch((err) => {
  console.error("Bootstrap failed:", err);
  process.exit(1);
});
