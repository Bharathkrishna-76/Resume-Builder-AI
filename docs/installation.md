# Installing My Resume (Direct APK)

1. Download the single signed `MyResume-vX.Y.Z.apk` file from the project's public **GitHub Releases** page (or the GitHub Pages download page).
2. Verify integrity (recommended) by comparing `sha256sum MyResume-vX.Y.Z.apk` against the `SHA-256` hash listed in the release notes.
3. Transfer or open the `.apk` on an Android 7.0+ (API 24+) device.
4. When Android prompts for unknown sources permission, allow installation for your browser or file manager.
5. Tap **Install** and sign in with your Google account.

## Updating the App
Inside the app, open **Profile & Settings -> GitHub Connection & App Updates -> Check Updates**. My Resume fetches the latest public GitHub Release, downloads the APK, verifies the SHA-256 checksum, package ID, and signing certificate against the installed build, and hands off to Android's package installer for your approval.
