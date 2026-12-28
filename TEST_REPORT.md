# NOIR Test & Verification Report

## Environment Status
| Check | Status | Notes |
| --- | --- | --- |
| React Web App (`compile_applet` + `lint_applet`) | Verified after Android additions | Web source untouched; see final tool verification output |
| React Unit Tests (`npx tsx --test`) | Previously passed (17/17) | Not modified during Android generation |
| Android Gradle Build (`./gradlew assembleDebug`) | Not executed | Container has no JDK, Gradle, or Android SDK installed |
| Android Unit Tests (`./gradlew testDebugUnitTest`) | Written, not executed | 6 JUnit 4 suites ready under `android/app/src/test/java/com/company/noir/` |
| Android Instrumentation / Device UI Tests | Not executed | Requires local Android emulator or physical device |
| Git Branch Creation & Remote Push | Not executed | Container workspace has no `.git` directory |

## Written Android Unit Test Suites
1. `AudioSyncControllerTest.kt` — Offset mapping, duration clamping, mismatch detection, drift actions, and stale seek generation cancellation.
2. `TamilLanguageDetectorTest.kt` — Explicit markers, Tamil Unicode script, original language verification, and negative-only exclusion.
3. `UrlValidatorTest.kt` — Public HTTP/HTTPS allowance, private/loopback/metadata blocking, LAN opt-in, and `.cs3` detection.
4. `SyncHelpersTest.kt` — Firestore doc ID sanitization, sensitive stream field stripping, 50-item backup chunking, and playback conflict resolution.
5. `SmartSourceRankerTest.kt` — Verified Tamil direct-stream ranking and resolution sort mode.
6. `LiveTvParsersTest.kt` — M3U `#EXTINF` / `#EXTVLCOPT` header extraction and XMLTV EPG programme parsing.

## Recommended Local Verification Steps
```bash
cd android
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```
Test dual-source ExoPlayer playback, Picture-in-Picture, MediaCodec decoding, and Firebase Auth/Firestore sync on a physical Android device or API 34/35 emulator after placing `google-services.json` into `android/app/`.
