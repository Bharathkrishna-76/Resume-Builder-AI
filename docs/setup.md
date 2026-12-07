# ResumeCraft AI — Auto-Configuration & Setup Guide

ResumeCraft AI is pre-wired to **auto-configure** its GitHub repository, GitHub Pages landing site, GitHub Releases APK updater, and AdMob SDK with zero manual source edits.

---

## 1. Zero-Touch GitHub Connect

When you push this project to your GitHub repository (via AI Studio GitHub Push or `git push`):

1. **Android Build (`app/build.gradle.kts`)** automatically detects `GITHUB_OWNER` and `GITHUB_REPO` in priority order:
   - Gradle properties (`-PGITHUB_OWNER=...`)
   - Environment variables (`GITHUB_OWNER`, `GITHUB_REPO`)
   - GitHub Actions built-in `GITHUB_REPOSITORY` (`owner/repo`)
   - Local `.git/config` remote URL (`https://github.com/owner/repo.git` or SSH)
2. **GitHub Pages Website (`/website/`)** automatically detects your repository both from CI-generated `website/config.js` (`.github/workflows/pages-deploy.yml`) and from `*.github.io` hostnames at runtime.
3. **In-App GitHub Connect (`Profile & Settings → GitHub Connect & Updates`)** also lets you connect or switch to any public GitHub repository URL or `owner/repo` slug on the fly without a Personal Access Token, verifying it live against the GitHub API.

---

## 2. Full AdMob Auto-Configuration

- **Debug builds** always force Google's official AdMob Test App ID and Test Ad Unit IDs (`ca-app-pub-3940256099942544~3347511713`) so testing never violates AdMob policy.
- **Release builds** automatically inject your production AdMob IDs into BOTH `AndroidManifest.xml` (`${admobAppId}`) and `BuildConfig` from GitHub Repository Variables (or Secrets / `.env`).
- **Format validation & fallback**: `app/build.gradle.kts` and `AdMobConfigValidator` validate every App ID (`~`) and Ad Unit ID (`/`) and fall back safely to Google's test IDs if an ID is blank or malformed.
- **Non-intrusive placements**: Adaptive Banner ads render only on `Dashboard` and `Templates` (never during resume editing, PDF preview, or sign-in), and optional Rewarded ads grant `+3` bonus AI credits. Active Premium accounts automatically disable all ads.

---

## 3. GitHub Repository Variables & Secrets

Configure these under **GitHub Repo → Settings → Secrets and variables → Actions**:

### Repository Variables (Public Config — `vars.*`)
| Variable | Purpose | Example |
|---|---|---|
| `ADMOB_APP_ID` | Production AdMob App ID (injected into `AndroidManifest.xml`) | `ca-app-pub-1234567890123456~1234567890` |
| `ADMOB_BANNER_UNIT_ID` | Adaptive banner unit ID | `ca-app-pub-1234567890123456/1111111111` |
| `ADMOB_NATIVE_UNIT_ID` | Native ad unit ID | `ca-app-pub-1234567890123456/2222222222` |
| `ADMOB_REWARDED_UNIT_ID` | Rewarded ad unit ID (+3 AI credits) | `ca-app-pub-1234567890123456/3333333333` |
| `ADMOB_ENABLED` | Master toggle (`true` / `false`) | `true` |
| `PREMIUM_VERIFY_ENDPOINT` | Optional external subscription webhook URL | `https://api.example.com/entitlements` |

### Repository Secrets (`secrets.*`)
| Secret | Purpose |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded release `.jks` upload keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Release keystore store password |
| `ANDROID_KEY_PASSWORD` | Release keystore `upload` key password |
| `GOOGLE_SERVICES_JSON_BASE64` | Optional base64-encoded `app/google-services.json` containing your release SHA-1/SHA-256 |

---

## 4. Firebase & AI Logic

- Firebase Authentication (Google Sign-In via Credential Manager), Cloud Firestore (`students/{uid}` & `students/{uid}/resumes/{resumeId}`), and Firebase AI Logic (`Firebase.ai` with App Check) are already provisioned—no `GEMINI_API_KEY` is needed.
- Register your release keystore's SHA-1 and SHA-256 in the Firebase Console before distributing signed release APKs.
