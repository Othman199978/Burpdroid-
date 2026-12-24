# BurpDroid Test & Build Report (Master Spec + Sections 5.13 & 5.14)

All results below were **actually executed** inside the build container on 2026-12-24.

## 1. Unit Tests & Build Verification

Commands executed:
```bash
./gradlew :app:testDebugUnitTest --console=plain
./gradlew assembleDebug --console=plain
```
(Plus platform `compile_applet` verification.)

Outcomes:
- `:app:testDebugUnitTest`: **`BUILD SUCCESSFUL` (17s)** — **44/44 tests passed, 0 failed, 0 skipped**
- `assembleDebug`: **`BUILD SUCCESSFUL` (22s)** — generated `app/build/outputs/apk/debug/app-debug.apk` (`26,338,111` bytes)
- `compile_applet`: verified separately before final response

| Test Suite | Tests | Passed | Failed | Skipped |
|---|---:|---:|---:|---:|
| `com.example.BurpDroidUnitTests` | 12 | 12 | 0 | 0 |
| `com.example.ExampleRobolectricTest` | 1 | 1 | 0 | 0 |
| `com.example.ExampleUnitTest` | 1 | 1 | 0 | 0 |
| `com.example.MasterSpecTest` | 9 | 9 | 0 | 0 |
| `com.example.Phase2FeaturesTest` | 3 | 3 | 0 | 0 |
| `com.example.Phase2RobolectricTest` | 1 | 1 | 0 | 0 |
| `com.example.Phase3ImprovementTest` | 6 | 6 | 0 | 0 |
| `com.example.Section513And514Test` | 11 | 11 | 0 | 0 |
| **Total** | **44** | **44** | **0** | **0** |

## 2. `Section513And514Test` Coverage (11 Tests)
1. `classifyStaticAssetsAndNoiseEndpointsAsNoiseWithReason` (`.js`, `.css`, `.png`, `.woff2`, `/favicon.ico`, `/analytics`, `/beacon`, `/heartbeat`, `OPTIONS` preflight without body)
2. `classifyMeaningfulTrafficAndOverrides` (HTML, JSON, POST with body, `REPEATER`, starred, watch-list)
3. `disablingFilterRuleOrGlobalToggleRevealsAsset`
4. `explicitInterceptRuleTakesPrecedenceOverNoiseClassification`
5. `captureFilterConfigRoundTripsJson`
6. `roomMigration3To4MetadataIsValid` (`3 -> 4`)
7. `vpnRoutingPolicyIsolatesSelectedPackagesAndExcludesMissingAndSelf`
8. `vpnPacketParserDropsIpv4AndIpv6QuicAndForwardsDns` (IPv4/IPv6 UDP/443 drop + UDP/53 DNS QNAME parsing + IPv4 response packet IP/port swap)
9. `appSecurityInspectorResolvesStatusBadgesCorrectly` (`BLOCKED`, `DETECTED_VPN`, `PINNING_RISK`, `CAPTURED`, `NOT_SELECTED`)
10. `networkDiagnosticsBusTracksCountersAndExportsReport`
11. `magiskCleanupScriptCleansIsolatedChainsOnly` (`BURPDROID_NAT` & `BURPDROID_FILTER`, never flushes global `OUTPUT`)

## 3. `MasterSpecTest` Coverage (9 Tests)
1. `syntaxHighlighterDetectsAndHighlightsUrlEncoded`
2. `certificateAuthorityHealthAndLeafVerification`
3. `decoderSupportsBinaryJsonEscapeGzipDeflateAndChains`
4. `jwtVerifySignatureValidInvalidAndNone` (`alg: "none"` verified as `INVALID`)
5. `passiveAnalyzerDefensiveRulesIncludeOwaspCweAndMaskSecrets`
6. `payloadProcessingAndBenignGeneratorsWork`
7. `matchReplaceUrlTargetTracksHitCounts`
8. `comparerHttpSummaryAndSequencerExtractorsWork`
9. `reportGeneratorProducesHtmlJsonAndCsv` (also verifies `MIGRATION_2_3` version bounds `2 -> 3`)

## 4. Issues Caught & Resolved During Sections 5.13 & 5.14 Verification
- **`CaptureFilterEngine` JSON serialization:** Replaced `@Serializable` / `serializer()` with explicit `JsonObject` / `buildJsonObject` helpers matching project convention (no Kotlin serialization compiler plugin).
- **`AppInterceptionScreen` dialog button string:** Replaced unresolved `s.confirm` with existing `s.apply`.
- **`Section513And514Test` `shouldIntercept` call:** Added required `inScope = true` argument.
- *(Pre-existing warnings only)*: 2 unnecessary safe-call warnings in `MagiskRootManager.kt` lines 599 and 602; non-fatal Gradle warning for missing optional `google-services.json`.

## 5. Pre-Built Quetta Extension Artifacts (Preserved)
- `extension/burpdroid.crx` (`8,121` bytes, CRX3 `Cr24` v3, RSA-2048 `SHA256withRSA`)
- `extension/burpdroid-extension-unpacked.zip` (`7,528` bytes)
- Extension ID: `mlnkkocbomoedbfkpjhlebgomhanhabk`

## 6. Not Executed in Offline Container (Requires Physical Device)
- Live Android 14 device / emulator UI testing (no emulator or ADB available).
- Live `BurpDroidVpnService` tunnel lifecycle, `setHttpProxy` with 1DM / Chrome / Firefox, UDP/53 DNS forwarding, UDP/443 QUIC fallback, and Private DNS (DoT TCP/853) interaction.
- Persistent WebView scrolling/DOM state across real navigation, SSL prompt walkthrough, Photo Picker attachment flow, and PDF export share sheet UI.
- Live Room v2 → v3 → v4 SQLite upgrade on persisted device data.
- Live Magisk `su` execution, `BURPDROID_NAT` / `BURPDROID_FILTER` iptables rules, and Conscrypt APEX bind-mounts (no rooted device available).
- Quetta Browser `.crx` sideloading.
- Git push to GitHub (no `.git` remote/credentials in container).
