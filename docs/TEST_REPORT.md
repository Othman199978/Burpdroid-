# BurpDroid Test & Build Report

All results below were **actually executed** in the container on 2026-12-23.

## 1. Clean, Unit Tests & Debug APK Build
Commands executed:
```bash
./gradlew clean
./gradlew test
./gradlew assembleDebug
```
Outcomes:
- `./gradlew clean`: **`BUILD SUCCESSFUL` (2s)**
- `./gradlew test`: **`BUILD SUCCESSFUL` (28s)**
- `./gradlew assembleDebug`: **`BUILD SUCCESSFUL` (7s)** — generated `app/build/outputs/apk/debug/app-debug.apk` (**25 MB**)
- `./gradlew :app:compileDebugKotlin --no-build-cache --rerun-tasks`: **`BUILD SUCCESSFUL` (37s)** — zero Kotlin warnings/errors.

| Test Suite | Tests | Passed | Failed | Skipped | Time |
|---|---:|---:|---:|---:|---:|
| `com.example.BurpDroidUnitTests` | 12 | 12 | 0 | 0 | 1.766 s |
| `com.example.ExampleRobolectricTest` | 1 | 1 | 0 | 0 | 8.903 s |
| `com.example.ExampleUnitTest` | 1 | 1 | 0 | 0 | 0.000 s |
| **Total** | **14** | **14** | **0** | **0** | **10.669 s** |

### Real Fixes Verified
1. **`.github/workflows/ci.yml` & `.github/workflows/release.yml`**: Upgraded `android-actions/setup-android@v3` → `android-actions/setup-android@v4` with `packages: 'platform-tools'` (eliminating deprecated SDK `tools` package failure), added `${ANDROID_HOME:-$ANDROID_SDK_ROOT}` fallback and strict `apksigner` presence check, switched to `./gradlew test` / `./gradlew assembleDebug`, and validated all 4 required signing secrets in `release.yml`.
2. **`app/build.gradle.kts`**: Updated release signing `keyAlias` from hardcoded `"upload"` to `System.getenv("KEY_ALIAS") ?: "upload"`.
3. **Kotlin/Room warnings cleared**:
   - `BurpDroidDatabase.kt`: `fallbackToDestructiveMigration(dropAllTables = true)`
   - `ProxyServer.kt`: removed unnecessary `!!` on `parsedUri`
   - `RepeaterScreen.kt`, `ToolsBrowserIntruder.kt`, `ToolsHubScreen.kt`, `TrafficScreen.kt`: migrated to `Icons.AutoMirrored.Outlined.*`

## 2. Informational Note / Not Executed Here
- `processDebugGoogleServices` emits a non-fatal warning (`google-services.json is missing`) because Firebase is unused and `missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN` is configured.
- GitHub Actions (`ci.yml` / `release.yml`) and signed Release APK builds have **not** been executed inside this container (no Git remote credentials or release keystore present).
- Instrumented / emulator UI tests were not run (no emulator/ADB available).
