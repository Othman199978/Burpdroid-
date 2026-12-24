# BurpDroid Test & Build Report (Phase 2)

All results below were **actually executed** inside the build container on 2026-12-23.

## 1. Unit Tests & Debug APK Build
Commands executed:
```bash
./gradlew test --console=plain
./gradlew assembleDebug --console=plain
```
Outcomes:
- `./gradlew test`: **`BUILD SUCCESSFUL` (33s)** — **18/18 tests passed**
- `./gradlew assembleDebug`: **`BUILD SUCCESSFUL` (17s)** — generated `app/build/outputs/apk/debug/app-debug.apk`

| Test Suite | Tests | Passed | Failed | Skipped | Time |
|---|---:|---:|---:|---:|---:|
| `com.example.BurpDroidUnitTests` | 12 | 12 | 0 | 0 | 1.920 s |
| `com.example.ExampleRobolectricTest` | 1 | 1 | 0 | 0 | 7.728 s |
| `com.example.ExampleUnitTest` | 1 | 1 | 0 | 0 | 0.000 s |
| `com.example.Phase2FeaturesTest` | 3 | 3 | 0 | 0 | 0.379 s |
| `com.example.Phase2RobolectricTest` | 1 | 1 | 0 | 0 | 0.084 s |
| **Total** | **18** | **18** | **0** | **0** | **10.111 s** |

## 2. Generated Extension Artifact
Generated directly via `QuettaExtensionGenerator.generate(File("extension"), "127.0.0.1", 8080)`:
- `extension/burpdroid.crx`: **8,121 bytes** (CRX3 `Cr24` v3, RSA-2048 `SHA256withRSA` verified in unit test)
- `extension/burpdroid-extension-unpacked.zip`: **7,528 bytes**
- Extension ID: `mlnkkocbomoedbfkpjhlebgomhanhabk`
- Unpacked sources extracted in `extension/src/`.

## 3. Not Executed in Offline Container
- On-device / emulator runtime tests (no Android Emulator or ADB available).
- Live Magisk `su` execution, `iptables`, and Android 14 Conscrypt bind-mounts (no rooted device in container).
- Quetta Browser extension sideloading test (manual device step).
- Git push to GitHub (no `.git` remote/credentials in container).
- Non-fatal warning: `processDebugGoogleServices` warns `google-services.json is missing` (Firebase unused, `WARN` strategy).
