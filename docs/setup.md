# Setup & Configuration Guide — My Resume

## 1. Firebase Authentication & Firestore
- `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` connect My Resume to Firebase Authentication (Google Sign-In) and Cloud Firestore (`students/{uid}/resumes`).
- Firestore Security Rules (`firestore.rules`) enforce strict per-account ownership.

## 2. Google AdMob Configuration (100% Free Ad-Supported Model)
My Resume has **zero payments or subscriptions**. All features are ad-supported:
- Banner ads on Dashboard & Templates screens.
- Interstitial/Rewarded ads before every Resume Preview/View and every PDF Download/Share/Print.
- Rewarded ads to unlock Pro templates per use.

Debug builds automatically force Google's official test ad unit IDs. For production releases, set these GitHub Actions Variables or Secrets:
- `ADMOB_ENABLED` (`true`)
- `ADMOB_APP_ID` (`ca-app-pub-XXXXXXXXXXXXXXXX~XXXXXXXXXX`)
- `ADMOB_BANNER_UNIT_ID` (`ca-app-pub-XXXXXXXXXXXXXXXX/XXXXXXXXXX`)
- `ADMOB_INTERSTITIAL_UNIT_ID` (`ca-app-pub-XXXXXXXXXXXXXXXX/XXXXXXXXXX`)
- `ADMOB_REWARDED_UNIT_ID` (`ca-app-pub-XXXXXXXXXXXXXXXX/XXXXXXXXXX`)
- `ADMOB_NATIVE_UNIT_ID` (optional)

## 3. Running Local Tests
```bash
gradle :app:testDebugUnitTest
```
