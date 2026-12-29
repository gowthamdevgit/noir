# NOIR Native Android Setup Guide

This directory (`android/`) contains the native Kotlin + Jetpack Compose + Material 3 implementation of **NOIR** (`applicationId = "com.company.noir"`), sitting side-by-side with the existing React web application at the repository root without modifying it.

## Prerequisites
- **Android Studio**: Ladybug (2024.2+) or newer
- **JDK**: Java 17
- **Android SDK**: `compileSdk 35`, `targetSdk 35`, `minSdk 26`
- **Gradle**: 9.3.1 (configured in `android/gradle/wrapper/gradle-wrapper.properties`)

## 1. Open and Build Locally
1. Open the `android/` folder in Android Studio.
2. Let Gradle sync all dependencies defined in `android/gradle/libs.versions.toml`.
3. Run unit tests:
   ```bash
   cd android
   ./gradlew testDebugUnitTest
   ```
4. Build a debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
   Output: `android/app/build/outputs/apk/debug/app-debug.apk`.

*(Note: This AI Studio environment does not have JDK, Gradle, or the Android SDK installed, so Gradle builds and APK generation must be run on your local machine or CI.)*

## 2. Firebase Configuration (`google-services.json`)
Both the Android app (`com.company.noir`) and React web app (`firebase-applet-config.json`) are aligned to Firebase project **`noir-614f2`** (`(default)` Firestore database). For security, `google-services.json` is excluded via `android/.gitignore`.

1. Place your downloaded `google-services.json` into:
   ```text
   android/app/google-services.json
   ```
2. `android/app/build.gradle.kts` automatically detects `google-services.json` and applies the Google Services and Crashlytics Gradle plugins when present. Without it, the app still runs cleanly in local guest mode.
3. For Google Sign-In, ensure your debug (and release, when publishing) SHA-1 / SHA-256 fingerprints and Google Sign-In provider are enabled in Firebase Console (`noir-614f2`), and `default_web_client_id` in `android/app/src/main/res/values/strings.xml` matches the Web client ID (`client_type: 3`) in `google-services.json`.
4. Deploy `firestore.rules` and `firestore.indexes.json` to `noir-614f2` via Firebase Console or CLI (`firebase deploy --only firestore:rules,firestore:indexes --project noir-614f2`).

## 3. Git Branch & Push Commands
This container does not contain a `.git` repository, so no branch creation or remote push could be performed here. Run these commands from your local clone of `https://github.com/gowthamdevgit/noir.git`:

```bash
git status
git fetch origin
git checkout -b feature/noir-native-android
git add android/ plan.md FEATURE_COMPARISON.md ANDROID_SETUP.md API_INTEGRATION.md TEST_REPORT.md
git commit -m "Add native Kotlin Jetpack Compose Android app for NOIR"
git push -u origin feature/noir-native-android
```
*(Do not commit `android/app/google-services.json`, `local.properties`, or signing keystores.)*
