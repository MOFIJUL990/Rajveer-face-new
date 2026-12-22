# Rajveer Cafe — GitHub Actions, Release Signing & Testing Guide

## 1. GitHub Repository Setup & Secrets

Push this repository to GitHub (the workflow lives at `.github/workflows/build.yml`).

### Optional Firebase Config Secrets (recommended for standalone APKs)
Encode each app's downloaded `google-services.json` and save as GitHub Actions secrets (**Settings -> Secrets and variables -> Actions**):

```bash
base64 -w0 customer-app/google-services.json   # -> GOOGLE_SERVICES_CUSTOMER_JSON
base64 -w0 admin-app/google-services.json      # -> GOOGLE_SERVICES_ADMIN_JSON
```

> Debug APK builds still succeed without these secrets (using `MissingGoogleServicesStrategy.WARN`), but Firebase runtime features require real config files.

### Release Signing Secrets (for `workflow_dispatch` / `v*` tag releases)
Generate an upload keystore offline (never commit `.jks` files):

```bash
keytool -genkeypair -v -keystore rajveer-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias rajveer-upload
base64 -w0 rajveer-release.jks   # -> KEYSTORE_BASE64
```

Configure these 4 GitHub Secrets:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

The workflow decodes the keystore strictly into `$RUNNER_TEMP/release.jks`, builds `:customer-app:assembleRelease` and `:admin-app:assembleRelease`, and scrubs temporary keystores and `google-services.json` files inside an `if: always()` step.

## 2. CI Artifact Names

- Debug Customer APK: **`Rajveer-Cafe-Customer-APK`** (`customer-app/build/outputs/apk/debug/*.apk`)
- Debug Admin APK: **`Rajveer-Cafe-Admin-APK`** (`admin-app/build/outputs/apk/debug/*.apk`)
- Release APKs (when secrets configured): `Rajveer-Cafe-Customer-Release-APK`, `Rajveer-Cafe-Admin-Release-APK`

## 3. Local Build Commands

```bash
# Shared unit tests
./gradlew :core:common:testDebugUnitTest

# Build independent APKs
./gradlew :customer-app:assembleDebug
./gradlew :admin-app:assembleDebug

# Build previewable host APK
./gradlew :app:assembleDebug
```

## 4. Firestore Security Rules Emulator Tests

```bash
firebase emulators:start --only firestore --project gen-lang-client-0945658811
# In another shell:
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

## 5. Manual End-to-End QA Checklist

- [ ] Customer registers via Email/Password, verifies email link, links mobile number via SMS OTP.
- [ ] Customer signing in with Google alone is **blocked** from placing an order until both email & phone are verified.
- [ ] Customer edits cart offline -> saved as draft; order submission requires active internet connection.
- [ ] Dine-in checkout validates table QR via CameraX scanner and manual `TABLE:TOKEN` fallback; rotated/expired QRs are rejected.
- [ ] Admin rotates a table QR -> previous QR immediately rejected.
- [ ] Admin updates product price/availability -> reflects live in Customer App.
- [ ] Admin confirms Cash/UPI counter payment -> duplicate tap replays idempotently; `READY -> COMPLETED` blocked until `PAID`.
- [ ] Cancelling a `PAID` order requires `voidPaidOrder` permission and sets `REFUND_DUE`; reversal appends a negative `payments` ledger entry.
- [ ] Owner demoting/deactivating last active `OWNER` is blocked.
- [ ] Tax settings change (inclusive/exclusive GST, CGST/SGST bps, takeaway packaging fee) updates new order calculations immediately.
