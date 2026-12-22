# Rajveer Cafe — Android Cafe Management System

Production-ready multi-module Android repository delivering **two independently buildable APKs** plus a **previewable host app** backed by a shared Firebase project (`gen-lang-client-0945658811`).

## Applications & Modules

| Module | Package / Application ID | Purpose |
| :--- | :--- | :--- |
| `:customer-app` | `com.rajveercafe.customer` | Standalone Customer APK — onboarding, dual email+SMS OTP verification, Google Sign-In option, menu, variants/add-ons, cart, coupons, CameraX QR dine-in verification + manual fallback, takeaway pickup token, live tracking, reorder, notifications, profile/settings. |
| `:admin-app` | `com.rajveercafe.admin` | Standalone Admin/Staff APK — role-based login (no public registration), live order dashboard, validated status transitions, counter Cash/UPI payment confirmation & reversal ledger, menu/category CRUD + Photo Picker Storage uploads, table QR rotation, coupons, banners, customers, broadcasts, sales/GST reports, configurable tax settings, staff permission controls, audit logs. |
| `:app` | `com.aistudio.rajveercafe.rvcxzk` | Previewable host app with a live **Customer / Admin** switcher so both experiences can be inspected inside one APK. |
| `:core:common` | `com.rajveercafe.core.common` | Shared immutable models, `PricingCalculator` (integer-paise GST/CGST/SGST/inclusive/exclusive/coupon/packaging), and `DomainRules` state-transition validator. |
| `:core:database` | `com.rajveercafe.core.database` | Offline draft cart storage, persisted `idempotencyKey`s for safe retries, and `ConnectivityMonitor`. |
| `:core:ui` | `com.rajveercafe.core.ui` | Material 3 Cream (`#FAF4EC`), Espresso (`#3E2723`), and Saffron Gold (`#D4952A`) theme, Playfair Display / Plus Jakarta Sans / JetBrains Mono typography, reusable components, QR renderer, and sales charts. |
| `:core:firebase` | `com.rajveercafe.core.firebase` | Named-database Firestore provider, Auth manager (email/password + phone OTP linking + Google Sign-In), real-time repositories, Cloud Functions client, and FCM messaging service. |

## Backend & CI/CD

- `functions/` — TypeScript Firebase Cloud Functions (`asia-south1`) enforcing server-side dual verification (`email_verified` + linked E.164 `phone` provider), expiring SHA-256 table QR tokens, integer-paise pricing & GST, idempotent order/payment transactions, optimistic status concurrency, last-owner protection, token revocation, and FCM notifications.
- `functions/scripts/bootstrapOwner.ts` — Offline-only Admin SDK CLI script for promoting the first `OWNER` (zero public HTTP endpoints).
- `firestore.rules`, `storage.rules`, `firestore.indexes.json`, `firebase.json` — Zero-trust backend security rules and indexes.
- `firestore.test.js` — Firebase Emulator rules test suite.
- `.github/workflows/build.yml` — Independent debug & secret-guarded release APK builds (`Rajveer-Cafe-Customer-APK` and `Rajveer-Cafe-Admin-APK`).

## Documentation

- [Firebase Setup & Owner Bootstrap Guide](docs/FIREBASE_SETUP.md)
- [GitHub Actions, Signing & Testing Guide](docs/GITHUB_AND_TESTING.md)
- [Complete File Manifest](docs/FILE_MANIFEST.md)
