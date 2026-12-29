# NOIR Firebase Setup Guide (`FIREBASE_SETUP.md`)

> **Important**: No credentials or private keys are fabricated or hardcoded. Paid billing is **not** enabled automatically.

## 1. Current Web & Android Project Status
- **Firebase Project ID**: `noir-614f2`
- **Firestore Database ID**: `(default)`
- **Web Config File**: `/firebase-applet-config.json`
- **Android Config File**: `/android/app/google-services.json` (git-ignored)
- **Security Rules**: Deploy from `/firestore.rules` (`firebase deploy --only firestore:rules,firestore:indexes --project noir-614f2`).
- **Google Sign-In**: Enabled in Firebase Console (`noir-614f2`) with Web Client ID shared across Web and Android (`default_web_client_id` in `strings.xml`).

---

## 2. Optional Console Toggles (Web & Shared Project)

### Enable Email/Password Sign-In
1. Open [Firebase Console](https://console.firebase.google.com/project/noir-614f2/authentication/providers).
2. Go to **Authentication → Sign-in method**.
3. Click **Email/Password**, toggle **Enable**, and click **Save**.
4. Users who register via Email/Password must verify their email before cloud writes succeed (`request.auth.token.email_verified == true` is enforced by `firestore.rules`).

### Enable Firebase Remote Config (Optional)
1. Go to **Remote Config** in the Firebase Console and add parameters:
   - `maintenance_enabled` (boolean, default `false`)
   - `maintenance_message` (string)
   - `minimum_app_version` (string, default `1.0.0`)
   - `latest_app_version` (string, default `1.0.0`)
   - `force_update_enabled` (boolean, default `false`)
   - `update_url` (string, HTTPS only)
   - `anime_enabled`, `live_tv_enabled`, `sports_enabled`, `external_audio_enabled`, `cloud_sync_enabled` (booleans, default `true`)
   - `announcement_enabled` (boolean, default `false`)
   - `announcement_message` (string)
   - `provider_timeout_seconds` (number, `5`–`60`, default `12`)
2. Publish changes.
3. For the web app, set `VITE_ENABLE_REMOTE_CONFIG=1` once enabled (without it, the app reads Firestore `appConfig/{general,maintenance,version}` + safe local defaults with zero console errors).

### Grant Admin Access for `publicAddons` & `appConfig`
Admins are validated strictly by document existence at `/admins/{uid}` (never client claims):
1. In **Firestore Database → Data**, create collection `admins`.
2. Add a document whose ID is the admin user's Firebase Auth **UID** (e.g., `{ "enabled": true }`).
3. Client SDKs cannot write to `/admins/{uid}`.

### App Check (Optional)
- **Web**: Register a reCAPTCHA v3 site key under **App Check → Apps**, then set `recaptchaSiteKey` in your web config.
- **Android**: Enable **Play Integrity** for release builds and **Debug Provider** for local debug builds.

---

## 3. Android Project Setup (`D:\noir\android` Kotlin / Jetpack Compose)

To connect the native Android app to the **same** Firebase project (`noir-614f2`):

1. **Register Android App**:
   - Firebase Console → **Project settings → Add app → Android**.
   - Enter your existing `applicationId` verbatim (do **not** rename package/namespace).
2. **Add SHA-1 & SHA-256 Fingerprints**:
   - Debug SHA-1/SHA-256:
     ```bash
     cd D:\NOIR
     .\gradlew signingReport
     ```
   - Copy `SHA1` and `SHA-256` from the `debug` variant and paste them into Firebase Console.
   - For Google Play release builds, also copy the **App signing key certificate** SHA-1/SHA-256 from **Google Play Console → Setup → App integrity → App signing**.
3. **Download & Place `google-services.json`**:
   - Download `google-services.json` and place it at:
     ```
     D:\NOIR\app\google-services.json
     ```
   - Add `app/google-services.json` to `.gitignore` if your repository is public.
4. **Gradle Configuration (latest stable Firebase BoM, no KTX deps)**:
   ```kotlin
   // Root build.gradle.kts
   plugins {
       id("com.google.gms.google-services") version "4.4.2" apply false
       id("com.google.firebase.crashlytics") version "3.0.3" apply false
   }

   // app/build.gradle.kts
   plugins {
       id("com.google.gms.google-services")
       id("com.google.firebase.crashlytics")
   }

   dependencies {
       implementation(platform("com.google.firebase:firebase-bom:33.12.0"))
       implementation("com.google.firebase:firebase-auth")
       implementation("com.google.firebase:firebase-firestore")
       implementation("com.google.firebase:firebase-config")
       implementation("com.google.firebase:firebase-appcheck-playintegrity")
       implementation("com.google.firebase:firebase-crashlytics")
       // Google Sign-In via Credential Manager
       implementation("androidx.credentials:credentials:1.5.0")
       implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
       implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
       // Background sync
       implementation("androidx.work:work-runtime-ktx:2.10.0")
   }
   ```
5. **Deploy Security Rules & Indexes**:
   ```bash
   npm install -g firebase-tools
   firebase login
   firebase deploy --only firestore:rules,firestore:indexes
   ```

---

## 4. Testing with Firebase Emulator Suite
```bash
firebase emulators:start --only auth,firestore
```
- Auth Emulator: `http://localhost:9099`
- Firestore Emulator: `http://localhost:8080`
- Emulator UI: `http://localhost:4000`
Verify all 12 attack cases in `security_spec.md` return `PERMISSION_DENIED`.

---

## 5. Common Errors & Fixes
| Symptom | Cause | Fix |
|---|---|---|
| `auth/operation-not-allowed` | Email/Password disabled in Console | Enable under **Authentication → Sign-in method** |
| `auth/popup-blocked` | Browser blocked popup window | Allow popups for the app origin |
| `PERMISSION_DENIED` on write | Unverified email or missing parent doc | Click verification email; ensure `users/{uid}` and `profiles/{profileId}` exist |
| `10: Developer Error` (Android Google Sign-In) | Missing SHA-1 fingerprint | Add debug + Play App Signing SHA-1/SHA-256 and re-download `google-services.json` |
| `Quota exceeded` | Daily Spark free-tier limit hit | Resets daily at midnight Pacific; pause sync or check Console usage |
| `403` on `firebaseremoteconfig` | Remote Config API not enabled yet | Leave `VITE_ENABLE_REMOTE_CONFIG` unset or enable Remote Config in Console |
