# BurpDroid — Test Report (Gap Closure Session)

- **Date:** 2026-12-24
- **Command:** `./gradlew :app:testDebugUnitTest --console=plain`
- **Result:** `BUILD SUCCESSFUL in 27s` (**70 / 70 tests passed**, 0 failures, 0 errors, 0 skipped)
- **APK Build:** `./gradlew assembleDebug --console=plain` → `BUILD SUCCESSFUL in 28s` (`app/build/outputs/apk/debug/app-debug.apk`, 26 MB)
- **Room Schema Version:** `5` (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`)

## Per-Suite Breakdown

| Test Suite | Tests | Failures | Errors | Skipped | Time (s) |
| --- | ---: | ---: | ---: | ---: | ---: |
| `com.example.AlpnDowngradeTest` | 1 | 0 | 0 | 0 | 1.635 |
| `com.example.BurpDroidUnitTests` | 12 | 0 | 0 | 0 | 0.604 |
| `com.example.CollaboratorTest` | 1 | 0 | 0 | 0 | 0.088 |
| `com.example.ConformanceEngineTest` | 6 | 0 | 0 | 0 | 0.211 |
| `com.example.ExampleRobolectricTest` | 1 | 0 | 0 | 0 | 8.080 |
| `com.example.ExampleUnitTest` | 1 | 0 | 0 | 0 | 0.001 |
| `com.example.Ip6TablesMirrorTest` | 3 | 0 | 0 | 0 | 0.156 |
| `com.example.MasterSpecTest` | 9 | 0 | 0 | 0 | 0.337 |
| `com.example.Phase2FeaturesTest` | 3 | 0 | 0 | 0 | 0.347 |
| `com.example.Phase2RobolectricTest` | 1 | 0 | 0 | 0 | 0.094 |
| `com.example.Phase3ImprovementTest` | 6 | 0 | 0 | 0 | 0.744 |
| `com.example.PluginManagerTest` | 6 | 0 | 0 | 0 | 3.842 |
| `com.example.ProxyServerIpv6Test` | 1 | 0 | 0 | 0 | 1.188 |
| `com.example.ReplayProtocolTest` | 2 | 0 | 0 | 0 | 0.413 |
| `com.example.Section513And514Test` | 12 | 0 | 0 | 0 | 0.052 |
| `com.example.SniExtractorTest` | 2 | 0 | 0 | 0 | 0.002 |
| `com.example.TransparentModeTest` | 3 | 0 | 0 | 0 | 0.001 |
| **Total** | **70** | **0** | **0** | **0** | — |

## Bugs Found and Fixed During Verification
1. **`PluginManager.loadBundledJsPlugins` / `JsPluginSandbox.loadBundledPlugins`**: `AssetManager.list("plugins")` in Robolectric returned nested paths (`header_logger/manifest.json`) instead of folder names (`header_logger`). Fixed by normalizing entries via `substringBefore('/').trim()` + `.distinct()`.
2. **`ProxyServer.configureServerAlpn` / `advertisedAlpnProtocols`**: When running after Robolectric tests in the same JVM worker, Conscrypt's socket provider didn't echo `SSLParameters.applicationProtocols`. Added safe reflective fallback to `setApplicationProtocols` / `getApplicationProtocols` (also improves Android API 24–28 compatibility).

## Known Unverified Environment Limitations
- `mockwebserver` is not present in `gradle/libs.versions.toml`; `ReplayProtocolTest` tests live loopback HTTP/1.1 sockets and OkHttp `Protocol.HTTP_2` mapping via `Interceptor`.
- No physical Android device, emulator, ADB, or rooted Magisk device is available in this container; root `iptables`/`ip6tables` execution, transparent NAT traffic capture, and on-device WebView JS plugin evaluation remain unverified on hardware.
