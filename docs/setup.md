# ResumeCraft AI — Setup Guide

## 1. Prerequisites
- Android Studio Ladybug / Meerkat or newer
- JDK 17
- Android SDK API 36 (minSdk 24)
- Firebase project configured with Authentication (Google Sign-In), Cloud Firestore, App Check, and Firebase AI Logic

## 2. Firebase Configuration
- `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` are provisioned for the configured `applicationId`.
- Before publishing a signed release APK with a production upload keystore:
  1. Register your release keystore SHA-1 and SHA-256 fingerprints in Firebase Console -> Project Settings -> Android App.
  2. Download the updated `google-services.json`.
  3. Deploy `firestore.rules` to your Firestore database.
  4. Ensure reCAPTCHA Enterprise (`recaptcha_site_key`) is configured for release Firebase App Check.

## 3. GitHub Releases Configuration
Update `GITHUB_OWNER` and `GITHUB_REPO` in `app/build.gradle.kts` (`defaultConfig`) and in `website/script.js` to point to your public GitHub repository. Never commit GitHub Personal Access Tokens into the APK.

## 4. Google AdMob Configuration
- Development builds use Google's official test App ID and test Ad Unit IDs.
- Before switching to production AdMob unit IDs:
  1. Review AdMob policies for apps distributed outside Google Play (direct APK distribution may require additional verification or limit ad serving).
  2. Replace `com.google.android.gms.ads.APPLICATION_ID` in `AndroidManifest.xml` and `ADMOB_*_UNIT_ID` in `app/build.gradle.kts`.

## 5. External Payment & Premium Verification
- Google Play Billing is intentionally not integrated.
- Configure `PREMIUM_VERIFY_ENDPOINT` in `app/build.gradle.kts` to connect your external payment provider webhook backend, which updates `students/{uid}.subscriptionStatus` via Firebase Admin SDK.
- Client devices can never self-grant `PREMIUM` due to `firestore.rules`.
