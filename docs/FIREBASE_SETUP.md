# Rajveer Cafe — Firebase Setup & Owner Bootstrap Guide

> **Never commit `serviceAccount*.json`, release `.jks`/`.keystore` files, or API passwords to Git.**

## 1. Provisioned Project Details

- **Firebase Project ID:** `gen-lang-client-0945658811`
- **Project Number:** `906689188123`
- **Storage Bucket:** `gen-lang-client-0945658811.firebasestorage.app`
- **Named Firestore Database ID:** `ai-studio-android-rajveerc-b384152a-bb11-4271-8bb9-8632da05537b`
- **Cloud Functions Region:** `asia-south1`

## 2. Register All 3 Android Apps & Fingerprints in Firebase Console

The preview host (`com.aistudio.rajveercafe.rvcxzk`) is already registered in `app/google-services.json` with verified debug keystore fingerprints:
- **Debug SHA-1:** `23:C1:5E:48:86:02:A6:E2:AD:95:83:74:C9:1A:47:AA:5F:A2:E0:EB` (hash in `google-services.json`: `23c15e488602a6e2ad958374c91a47aa5fa2e0eb`)
- **Debug SHA-256:** `0A:38:10:52:4A:4F:46:86:CB:82:25:A9:C0:C6:9F:77:C4:22:F9:D4:74:2C:DE:D7:2E:C0:89:B8:AF:25:D7:95`
- **Web OAuth Client ID (`client_type: 3`):** `906689188123-sv1ed99hgtuhehi5ecf94rnl3jepp4ri.apps.googleusercontent.com`

To build and run standalone Customer and Admin APKs connected to Firebase:

1. Open **Firebase Console → Project `gen-lang-client-0945658811` → Project Settings → General → Add app → Android**.
2. Register **`com.rajveercafe.customer`** (Rajveer Cafe Customer), add your debug + release **SHA-1** and **SHA-256** fingerprints, download `google-services.json`, and place it at `customer-app/google-services.json` (or store base64 in GitHub Secret `GOOGLE_SERVICES_CUSTOMER_JSON`).
3. Register **`com.rajveercafe.admin`** (Rajveer Cafe Admin), add your debug + release **SHA-1** and **SHA-256** fingerprints, download `google-services.json`, and place it at `admin-app/google-services.json` (or store base64 in GitHub Secret `GOOGLE_SERVICES_ADMIN_JSON`).

## 3. Enable Required Firebase Authentication Providers & Authorized Domains

Go to **Firebase Console → Project `gen-lang-client-0945658811` → Authentication → Sign-in method** and enable:

1. **Phone (SMS OTP) — REQUIRED for Customer App:** Click **Phone → Toggle Enable → Save**.
   - The **Customer App** uses a single registration form (Full Name, `+91` Mobile Number, Email profile field) and authenticates both new and existing customers exclusively via real Firebase Phone OTP (no email verification link, no Google Sign-In in the Customer App).
   - Under **Phone numbers for testing**, optionally add test pairs (e.g., `+919876543210` → `123456`) for safe QA without spending SMS quota.
   - Verify SHA-1 & SHA-256 fingerprints are added on every Android app (required for Play Integrity / silent SMS verification without reCAPTCHA fallback).
2. **Email/Password — Admin App Only:** Click **Email/Password → Toggle Enable → Save**. Used strictly by authorized Rajveer Cafe Owner/Staff accounts in the Admin App.
3. **Google — Admin App Only:** Already provisioned for `com.aistudio.rajveercafe.rvcxzk`. Ensure **Support email** is set and **Enabled** is toggled ON. Used optionally by Owner/Staff in the Admin App.

Go to **Authentication → Settings → Authorized domains** and confirm the following are listed:
- `gen-lang-client-0945658811.firebaseapp.com`
- `gen-lang-client-0945658811.web.app`
- `localhost`
- (Add any custom domain if you later host email action links or web views.)

## 4. Enable Storage, Functions, FCM & App Check

- **Cloud Storage:** Enable bucket `gen-lang-client-0945658811.firebasestorage.app` and deploy `storage.rules`.
- **Cloud Functions:** Upgrade project to Blaze plan if not already enabled, then deploy functions to `asia-south1`.
- **Cloud Messaging (FCM):** Enabled automatically; verify Android app SHA fingerprints and test push notifications on physical devices running Android 13+ (with `POST_NOTIFICATIONS` granted).
- **App Check:** Register all 3 apps using **Play Integrity** (release) and Debug tokens (local testing). Enforce App Check on Firestore, Storage, and Functions once rollout is verified.

## 5. Deploy Security Rules, Indexes & Cloud Functions

```bash
# Install Firebase CLI once if needed
npm install -g firebase-tools
firebase login

# Deploy Firestore rules & composite indexes (uses named database in firebase.json)
firebase deploy --only firestore:rules,firestore:indexes --project gen-lang-client-0945658811

# Deploy Storage rules
firebase deploy --only storage --project gen-lang-client-0945658811

# Build and deploy Cloud Functions
cd functions
npm install
npm run build
cd ..
firebase deploy --only functions --project gen-lang-client-0945658811
```

## 6. Secure First-Owner Bootstrap (Offline CLI Only)

There is **no public signup or HTTP endpoint** that can grant `OWNER` permissions.

1. Have the cafe owner sign into Firebase Auth once (e.g., via Email/Password in the Admin App or created in Firebase Console -> Authentication -> Users).
2. Generate a temporary service-account key (or use `gcloud auth application-default login`) on a trusted machine. **Never copy this file into the repo or APKs.**
3. Run:

```bash
cd functions
npm install
npm run build
export GOOGLE_APPLICATION_CREDENTIALS="/secure/path/serviceAccountKey.json"
node lib/scripts/bootstrapOwner.js --email owner@yourdomain.com
```

4. Delete the temporary service-account key after bootstrapping.
5. Sign out and sign back into the Admin App. The owner can now create/manage Staff & Manager accounts and granular permissions inside the **Staff** screen (with last-active-owner protection and automatic refresh-token revocation on demotion/deactivation).

## 7. Security Model Summary

- **Phone OTP Verification (Customer App):** `createOrder` calls `getAuth().getUser(uid)` server-side and rejects any order unless the account is enabled and has an E.164 `phone` provider linked. Customer `email` is stored as a profile field only; email verification is not required. `phoneVerified`, `phoneNumber`, `emailVerified`, and `accountDisabled` remain strictly server-owned in `firestore.rules`.
- **Counter Payments Only:** Orders start `PENDING`. Only live-verified Owner/Manager or Staff with `confirmPayments` can confirm Cash/UPI via idempotent `recordCounterPayment`, writing an append-only ledger in `payments/`.
- **Expiring Table QRs:** Tokens are SHA-256 hashed with a version counter and expiry TTL. `rotateTableToken` immediately invalidates previous prints.
