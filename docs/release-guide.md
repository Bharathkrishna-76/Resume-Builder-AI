# Release & APK Signing Guide

## GitHub Actions Secrets Required
Configure the following repository secrets in **Settings -> Secrets and variables -> Actions**:
- `ANDROID_KEYSTORE_BASE64`: Base64-encoded release `.jks` keystore (`base64 -w0 my-upload-key.jks`)
- `ANDROID_KEYSTORE_PASSWORD`: Keystore password
- `ANDROID_KEY_PASSWORD`: Key password for alias `upload`

Never commit `.jks` or `.keystore` files to Git.

## Cutting a Release
1. Increment `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Ensure all CI tests (`gradle :app:testDebugUnitTest`) and Firestore rules tests pass.
3. Tag and push an approved semantic version:
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
4. The `My Resume Signed Release` workflow builds the signed APK, embeds the SHA-256 checksum in the release notes, cleans up any stale/old assets on the tag, and publishes only the single main `MyResume-vX.Y.Z.apk` asset to GitHub Releases.
