# BurpDroid Test & Build Report (Phase 3 — Critical Improvement Release)

All results below were **actually executed** inside the build container on 2026-12-23.

## 1. Unit Tests & Build Verification

Commands executed:
```bash
./gradlew :app:testDebugUnitTest --console=plain
./gradlew assembleDebug --console=plain
```
(Plus platform `compile_applet` verification.)

Outcomes:
- `:app:testDebugUnitTest`: **`BUILD SUCCESSFUL` (1m 36s)** — **24/24 tests passed, 0 failed, 0 skipped**
- `assembleDebug`: **`BUILD SUCCESSFUL` (20s)** — generated `app/build/outputs/apk/debug/app-debug.apk`
- `compile_applet`: **`Build succeeded - the applet is compiled`**

| Test Suite | Tests | Passed | Failed | Skipped |
|---|---:|---:|---:|---:|
| `com.example.BurpDroidUnitTests` | 12 | 12 | 0 | 0 |
| `com.example.ExampleRobolectricTest` | 1 | 1 | 0 | 0 |
| `com.example.ExampleUnitTest` | 1 | 1 | 0 | 0 |
| `com.example.Phase2FeaturesTest` | 3 | 3 | 0 | 0 |
| `com.example.Phase2RobolectricTest` | 1 | 1 | 0 | 0 |
| `com.example.Phase3ImprovementTest` | 6 | 6 | 0 | 0 |
| **Total** | **24** | **24** | **0** | **0** |

## 2. Critical Bug Caught & Fixed During Testing
- **`java.lang.ClassFormatError` in `AppStrings`:** Expanding `data class AppStrings(...)` past 255 constructor parameters exceeded the JVM method parameter limit. Converted `AppStrings` into a zero-argument Kotlin `interface` with `EN` and `AR` object implementations, preserving every screen call site and eliminating the crash on JVM and Android ART.
- **Test Single-Thread Deadlock Fix:** Updated `Phase3ImprovementTest` `InterceptManager` test to use `CoroutineStart.UNDISPATCHED` + `withTimeout(8_000)` so `SharedFlow` collectors attach before emission inside `runBlocking`.

## 3. Pre-Built Quetta Extension Artifact
- `extension/burpdroid.crx` (8,121 bytes, CRX3 `Cr24` v3, RSA-2048 `SHA256withRSA`)
- `extension/burpdroid-extension-unpacked.zip` (7,528 bytes)
- Extension ID: `mlnkkocbomoedbfkpjhlebgomhanhabk`

## 4. Not Executed in Offline Container
- Live Android 14 device / emulator UI testing (no emulator or ADB available).
- Live Magisk `su` execution, `BURPDROID_NAT` iptables rules, and Conscrypt APEX bind-mounts (no rooted device available).
- Quetta Browser `.crx` sideloading and live WebView SSL prompt walkthrough (manual device step).
- Git push to GitHub (no `.git` remote/credentials in container).
- Non-fatal Gradle warning: `processDebugGoogleServices` warns `google-services.json is missing` (`MissingGoogleServicesStrategy.WARN`, Firebase unused).
