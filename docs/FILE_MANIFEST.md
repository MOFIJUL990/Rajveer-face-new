# Rajveer Cafe — Complete File Manifest

## Root & CI/CD
- `.github/workflows/build.yml` — GitHub Actions CI/CD (unit tests, independent Customer & Admin debug APKs, guarded release signing).
- `.gitignore` — Excludes logs, service accounts, release keystores, `.env`, `functions/node_modules/`, `functions/lib/`.
- `build.gradle.kts`, `settings.gradle.kts`, `gradle/libs.versions.toml` — Multi-module Gradle configuration.
- `metadata.json` — Platform identity synced to `Rajveer Cafe`.
- `README.md` — Project overview and links.

## Firebase Backend & Security
- `firebase.json` — Single named Firestore database binding (`ai-studio-android-rajveerc-b384152a-bb11-4271-8bb9-8632da05537b`), Storage, Functions, emulator port `8085`.
- `firebase-blueprint.json` — Canonical Firestore schema blueprint.
- `firestore.rules` — Zero-trust Firestore Security Rules.
- `firestore.indexes.json` — Composite query indexes.
- `storage.rules` — Authorized image upload & public menu read rules.
- `firestore.test.js` — Node emulator rules test suite.
- `functions/package.json`, `functions/tsconfig.json` — Cloud Functions TypeScript project.
- `functions/src/pricing.ts` — Integer-paise GST/CGST/SGST/coupon/packaging engine matching Android `PricingCalculator.kt`.
- `functions/src/index.ts` — Callable & trigger Cloud Functions (`validateTableToken`, `createOrder`, `rotateTableToken`, `transitionOrderStatus`, `recordCounterPayment`, `reversePayment`, `updateTaxSettings`, `manageStaffAccount`, `sendBroadcastNotification`, `onOrderStatusUpdated`).
- `functions/scripts/bootstrapOwner.ts` — Offline-only Admin SDK CLI for first-owner bootstrap.

## Shared Core Modules
- `core/common/` — `build.gradle.kts`, `consumer-rules.pro`, `CafeModels.kt`, `PricingCalculator.kt`, `DomainRules.kt`, `DomainLogicTest.kt`.
- `core/database/` — `build.gradle.kts`, `DraftStore.kt`, `ConnectivityMonitor.kt`.
- `core/ui/` — `build.gradle.kts`, `theme/Color.kt`, `theme/Theme.kt`, `components/CafeComponents.kt`, `components/CafeChartsAndQr.kt`, local fonts (`playfair_display.ttf`, `plus_jakarta_sans.ttf`, `jetbrains_mono.ttf`), editorial drawables (`img_hero_cafe.jpg`, `img_onboarding_pour.jpg`, `img_featured_brew.jpg`).
- `core/firebase/` — `build.gradle.kts`, `consumer-rules.pro`, `FirestoreErrorHandler.kt`, `FirebaseClientProvider.kt`, `AuthManager.kt`, `CafeRepository.kt`, `CafeFunctionsClient.kt`, `CafeMessagingService.kt`.

## Customer App (`:customer-app` — `com.rajveercafe.customer`)
- `customer-app/build.gradle.kts`, `proguard-rules.pro`, `AndroidManifest.xml`, `strings.xml`, `themes.xml`, adaptive icons & `ic_rajveer_logo.jpg`.
- `feature/CustomerViewModel.kt`
- `feature/CameraQrScanner.kt`
- `feature/CustomerAuthAndProfileScreens.kt`
- `feature/CustomerMenuAndCartScreens.kt`
- `feature/CustomerAppShell.kt`
- `MainActivity.kt`

## Admin App (`:admin-app` — `com.rajveercafe.admin`)
- `admin-app/build.gradle.kts`, `proguard-rules.pro`, `AndroidManifest.xml`, `strings.xml`, `themes.xml`, adaptive icons & `ic_rajveer_logo.jpg`.
- `feature/AdminViewModel.kt`
- `feature/AdminAuthScreen.kt`
- `feature/AdminOrdersAndDashboardScreens.kt`
- `feature/AdminCatalogAndTablesScreens.kt`
- `feature/AdminGovernanceScreens.kt`
- `feature/AdminAppShell.kt`
- `MainActivity.kt`

## Previewable Host (`:app` — `com.aistudio.rajveercafe.rvcxzk`)
- `app/build.gradle.kts` — Preserves template signing configs; includes `:core:*` and shares Customer/Admin feature source dirs.
- `app/src/main/AndroidManifest.xml` — Permissions (`CAMERA`, `POST_NOTIFICATIONS`) & `CafeMessagingService`.
- `app/src/main/java/com/example/MainActivity.kt` — Live Customer / Admin preview mode switcher.
- `app/src/main/res/` — Adaptive icons, `ic_rajveer_logo.jpg`, `strings.xml`, `firebase_applet_config.xml`.

## Documentation
- `docs/FIREBASE_SETUP.md`
- `docs/GITHUB_AND_TESTING.md`
- `docs/FILE_MANIFEST.md`
