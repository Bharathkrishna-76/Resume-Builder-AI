# Installing My Resume (Direct APK)

1. Download the latest signed `.apk` and `.apk.sha256` file from the project's public **GitHub Releases** page.
2. Verify integrity (recommended):
   ```bash
   sha256sum -c MyResume-v1.0.0.apk.sha256
   ```
3. Transfer or open the `.apk` on an Android 7.0+ (API 24+) device.
4. When Android prompts for unknown sources permission, allow installation for your browser or file manager.
5. Tap **Install** and sign in with your Google account.

## Updating the App
Inside the app, open **Profile & Settings -> GitHub Connection & App Updates -> Check Updates**. My Resume fetches the latest public GitHub Release, downloads the APK, verifies the SHA-256 checksum, package ID, and signing certificate against the installed build, and hands off to Android's package installer for your approval.
