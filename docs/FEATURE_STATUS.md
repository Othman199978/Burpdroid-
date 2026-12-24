# BurpDroid Feature Status (Honest Contract)

Every status below reflects what is **actually implemented, compiled, and unit-tested** in this repository. Features that require a live Android 14 device, ADB, rooted Magisk shell, or external browser are explicitly marked as **unit-tested / device-unverified** where applicable.

## Master Advanced Development Specification (Priorities 1–4)

| Priority | Feature / Module | Status | Verification | Notes |
|---|---|---|---|---|
| **P1** | Persistent Embedded `WebView` (`BrowserSessionHolder`) | **DONE** | Build verified (device-unverified) | WebView instance retained across screen navigation; keeps JS, cookies, DOM state, downloads, and explicit SSL error dialog (never silent bypass). |
| **P1** | Rendered vs Raw HTTP Response Toggle | **DONE** | Build verified (device-unverified) | Switches between rendered page and syntax-highlighted proxy response (or labeled DOM snapshot) without unmounting WebView. |
| **P1** | Burp-Style Request Interception & Emergency Restore | **DONE** | Unit-tested (`Phase3ImprovementTest`) | Global Intercept ON/OFF, edit method/URL/headers/body, Forward/Drop/Send to Repeater, isolated `BURPDROID_NAT` chain, backup/restore proxy prefs, Magisk `service.sh` guard. |
| **P1** | TLS Certificate Management (`CaHealthReport`, leaf verify) | **DONE** | Unit-tested (`MasterSpecTest`) | Displays CA serial, SHA-1 fingerprint, validity, basic constraints, pinning notes, and per-host leaf certificate verification dialog. |
| **P1** | Syntax Highlighting (`URL_ENCODED` added) | **DONE** | Unit-tested (`MasterSpecTest`, `Phase3ImprovementTest`) | `AUTO`, `HTTP`, `HTML`, `XML`, `JSON`, `JAVASCRIPT`, `CSS`, `URL_ENCODED`, `PLAIN` with Dark & Light palettes. |
| **P1** | Dark + Light App Theme | **DONE** | Build verified (device-unverified) | Persisted `darkAppTheme` preference in `AppPreferences`; `BurpDroidLightColorScheme` + `BurpDroidTheme(darkTheme)`; theme selector in Settings. |
| **P2** | Repeater Enhancements | **DONE** | Build verified (device-unverified) | Duplicate tab, `followRedirects` toggle, `Content-Length` hint, per-tab request history (last 20), `Send to Intruder`, cross-tool handoffs, strict Scope gate. |
| **P2** | Payload Substitution Engine (`IntruderEngine`) | **DONE** | Unit-tested (`MasterSpecTest`, `BurpDroidUnitTests`) | Benign generators (`Gen 1..20`, `Gen Dates`, `Gen UUIDs`), processing rules (prefix, suffix, URL/Base64 encode), Pause/Stop/Resume, JSON + CSV export, strict Scope gate. **No exploit wordlists bundled.** |
| **P2** | Decoder Enhancements | **DONE** | Unit-tested (`MasterSpecTest`, `BurpDroidUnitTests`) | Added `BINARY`, `JSON_ESCAPE`, `GZIP`, `DEFLATE` (2 MB decompression cap), transform chains, byte delta, and share. |
| **P2** | Comparer Enhancements | **DONE** | Unit-tested (`MasterSpecTest`, `BurpDroidUnitTests`) | Unified + Side-by-Side view, `HttpComparisonSummary` (status change, length delta, changed headers), and `L → Repeater`. |
| **P2** | Target / Site Map Metadata | **DONE** | Build verified (device-unverified) | Displays richer per-path metadata (`contentTypes`, `sourceApps`). |
| **P2** | Match & Replace (`URL` target + hit counts) | **DONE** | Unit-tested (`MasterSpecTest`) | Added `MatchReplaceTarget.URL`, propagated rewritten URL in `ProxyServer`, and displays per-rule hit count badges (`×n`). |
| **P2** | Logger Tool | **DONE** | Build verified (device-unverified) | Dedicated `LoggerToolScreen` registered in Tools Hub. |
| **P3** | Expanded Defensive `PassiveAnalyzer` | **DONE** | Unit-tested (`MasterSpecTest`, `BurpDroidUnitTests`) | 10 zero-extra-request defensive rule groups with OWASP category, CWE ID, confidence, explanation, and masked secrets. |
| **P3** | `JwtInspector` Offline Signature Verification | **DONE** | Unit-tested (`MasterSpecTest`, `BurpDroidUnitTests`) | Real offline `HS256/384/512` & `RS256/384/512` verification using user-supplied secret or PEM key; `alg: "none"` returns `INVALID`. |
| **P3** | `SequencerEngine` Extractors & Disclaimer | **DONE** | Unit-tested (`MasterSpecTest`, `BurpDroidUnitTests`) | Cookie, Header, JSON, and Regex extractors from history, explicit sample-size disclaimer, and export. |
| **P3** | API Analysis Workspace | **DONE** | Build verified (device-unverified) | Dedicated `ApiWorkspaceToolScreen` registered in Tools Hub. |
| **P3** | Session & Auth Inspector | **DONE** | Build verified (device-unverified) | Dedicated `SessionInspectorToolScreen` registered in Tools Hub. |
| **P3** | WebSocket Filter & Export | **DONE** | Build verified (device-unverified) | Search, direction filter, and export inside the WebSocket tab. |
| **P3** | **Section 5.7 Active Exploit / Injection Probes** | **EXCLUDED** | Safety policy | **Intentionally omitted for safety.** Active exploit/injection probe templates (SQLi, XXE, SSRF, path traversal, open redirect, HTTP request smuggling, file-upload bypass probes) are not implemented and no attack/exploit wordlists are bundled. `PassiveAnalyzer` remains strictly defensive. |
| **P4** | Room v3 `MIGRATION_2_3` | **DONE** | Unit-tested (`MasterSpecTest` checks versions 2→3) | Added `notes` table, extended `FindingEntity` metadata, and added 4 indices. Live SQLite upgrade on device remains unverified in container. |
| **P4** | Project Manager | **DONE** | Build verified (device-unverified) | Rename dialog, delete confirmation dialog, and notes included in `burpdroid-export-v2` JSON archive. |
| **P4** | Global Search | **DONE** | Build verified (device-unverified) | Dedicated `GlobalSearchToolScreen` registered in Tools Hub. |
| **P4** | Notes & Evidence | **DONE** | Build verified (device-unverified) | Markdown notes + zero-permission Android Photo Picker (`ActivityResultContracts.PickVisualMedia`) URI attachment; no broad storage permissions requested. |
| **P4** | Workflow Automation | **DONE** | Build verified (device-unverified) | Local sequential workflow tool (`WorkflowsToolScreen`) registered in Tools Hub. |
| **P4** | Multi-Format Reporting | **DONE** | Unit-tested (`MasterSpecTest` MD/HTML/JSON/CSV; PDF build verified) | Generates **Markdown**, **HTML**, **JSON**, **CSV**, and **PDF** (via `android.graphics.pdf.PdfDocument` + `ShareHelper.shareBinaryFile`), including methodology & limitations. |
| **P4** | Extensions Manager | **DONE** | Build verified (device-unverified) | Displays plugin `author`, `apiVersion`, `declaredPermissions`, and API documentation card; preserves `extension/burpdroid.crx` and `extension/burpdroid-extension-unpacked.zip`. No arbitrary external DCL. |
| **P4** | EN + AR Localization & RTL | **DONE** | Unit-tested (`Phase3ImprovementTest`) | Zero blank strings across EN and AR `AppStrings` interface implementations; added 57 EN/AR keys across Master Spec + Sections 5.13 & 5.14. |
| **P1 (5.13)** | Smart Capture Filtering & Noise Classification | **DONE** | Unit-tested (`Section513And514Test`) | Deterministic `MEANINGFUL`/`NOISE`/`UNKNOWN` classification + explainable reason stored in Room v4 (`MIGRATION_3_4`). Main Captures vs All Captures tabs + toggle on History, Intercept, and Logger; star/pin override; explicit Intercept rule override; 8 distinct HTTP method badge colors; editable Settings rules + reset to defaults. Nothing dropped from DB. |
| **P1 (5.14)** | Robust Per-App Interception (`BurpDroidVpnService` + Magisk) | **DONE** | Unit-tested (`Section513And514Test`; device-unverified) | Android `VpnService` with atomic rebuild, conflict detection, API 29+ `setHttpProxy("127.0.0.1", port)`, UDP/53 DNS forwarding via `protect()`ed socket, UDP/443 QUIC drop, optional Strict QUIC Drop Route toggle (with 1DM warning), Capture-All toggle, Magisk isolated `BURPDROID_FILTER` UDP/443 reject chain, `AppSecurityInspector` trust badges (`CAPTURED`/`NOT_SELECTED`/`BLOCKED`/`PINNING_RISK`/`DETECTED_VPN`), and `NetworkDiagnosticsScreen` with Private DNS warning + export. |
| **P1 (5.14)** | Room v4 `MIGRATION_3_4` | **DONE** | Unit-tested (`Section513And514Test` checks `3 -> 4`) | Added `captureClass`, `captureReason`, `starred` columns and `idx_history_project_class` index to `http_history`. Live device SQLite upgrade unverified in container. |

## Core P0 / P1 / P2 Foundation (Preserved)

| # | Priority | Feature | Status | Notes |
|---|---|---|---|---|
| 1 | P0 | Local HTTP/HTTPS Proxy (`127.0.0.1:8080`) | **DONE** | HTTP/1.1 + CONNECT dynamic TLS, BouncyCastle Root CA, Keep-Alive, chunked/GZIP/Deflate/Brotli, upstream HTTP/SOCKS5. |
| 2 | P0 | Request/Response Intercept | **DONE** | Global ON/OFF, filters, live editing, Forward/Drop/Send to Repeater. |
| 3 | P0 | History Log (Room v4) | **DONE** | `MIGRATION_1_2` + `MIGRATION_2_3` + `MIGRATION_3_4`, `resourceCategory`/`mimeType`/`sourceApp`/`captureClass`/`captureReason`/`starred`, 1.5s ingest dedup. |
| 4 | P0 | Target Scope | **DONE** | Default-deny wildcard/exclude/regex rules persisted in Room + live tester + audit log. |
| 5 | P0 | Dashboard + Settings + FGS | **DONE** | Global workbench bar, CA export/regenerate, theme/language switchers, Smart Capture Filtering settings, VPN DNS resolver, Emergency Restore, Android 14 `specialUse` FGS. |
| 6 | P1 | Per-App Interception | **DONE** | Real app icons, browser filter, system apps toggle, persistent toggles, non-root `BurpDroidVpnService` + isolated Magisk `BURPDROID_NAT` & `BURPDROID_FILTER` UID rules. |
| 7 | P1 | Quetta Extension (`burpdroid.crx`) | **DONE** | Signed CRX3 (`8,121` bytes, RSA-2048) + unpacked MV3 `.zip` (`7,528` bytes) preserved untouched. |
| 8 | P1 | Magisk Root Integration | **DONE** | `BURPDROID_NAT` + `BURPDROID_FILTER` chains, proxy backup/restore, Conscrypt APEX temp CA mount (with confirm dialog), Magisk module `v1.1.0` with `service.sh`. |
| 9 | P2 | Standalone API Request Builder | **PARTIAL** | Integrated into Repeater + API Analysis Workspace rather than duplicating a full separate HTTP composer. |

## Honest Limitations & Disclosures
- **Safety Exclusion (Section 5.7):** Active exploit/injection probe templates and exploit wordlists are intentionally excluded to keep the tool strictly defensive and QA-focused.
- **Non-Root `VpnService` Raw-TCP & OS Boundaries:** BurpDroid does not embed a native user-space `tun2socks` TCP stack. Default VPN mode uses API 29+ `setHttpProxy("127.0.0.1", port)` plus a narrow `10.77.0.2/32` DNS route so non-HTTP raw TCP apps (such as 1DM) are not blackholed; enabling **Strict QUIC Drop Route** adds `0.0.0.0/0` experimentally with an explicit warning. Android Private DNS (DoT TCP/853) can bypass UDP/53 interception, only one Android VPN can run at a time, and apps with certificate pinning or `targetSdk >= 24` reject user CAs unless root tooling / Magisk system CA is used.
- **Container Verification Boundary:** No Android Emulator, ADB, rooted Magisk device, or `.git` remote is available inside this offline build container. All 44 automated tests run on JVM / Robolectric; live WebView rendering, `VpnService` packet routing & DNS forwarding, Private DNS behavior, PDF share intent UI, Photo Picker UI, Room v2→v3→v4 live device migration, root shell execution, `iptables` (`BURPDROID_NAT` / `BURPDROID_FILTER`), Conscrypt CA mount, and Quetta sideloading require manual verification on a physical Android 14 device.
- **Android Uninstall OS Limitation:** Android never invokes an uninstalled app's own code during uninstall; stop/disable interception before uninstalling or rely on reboot + Magisk `service.sh` boot cleanup.
- **Toolchain Preserved:** Single `:app` module, AGP `9.1.1`, Kotlin `2.4.21`, Gradle `9.3.1`, Room `2.7.0`, `compileSdk`/`targetSdk` `37`, `minSdk` `24`, signing configs, and `.github/workflows/{ci,release}.yml` untouched.
