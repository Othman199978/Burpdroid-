# BurpDroid Feature Status (Honest Contract)

Every status below reflects what is **actually implemented, compiled, and unit-tested** in this repository.

## Phase 3 Critical Improvement & Bug Fix Release (Issues 1–10)

| Issue | Improvement | Status | Root Cause / Technical Details |
|---|---|---|---|
| **1** | Complete Arabic (RTL) & English (LTR) Localization | **DONE** | Converted `AppStrings` to a zero-arg Kotlin `interface` with `EN`/`AR` objects (fixing a real JVM `ClassFormatError` caused by >255 constructor parameters in the earlier `data class`). Audited and localized all screens, dialogs, toolbars, notifications, filters, and empty states. Technical identifiers (methods, URLs, headers, code) are explicitly wrapped in `LayoutDirection.Ltr`. |
| **2** | Professional Burp Suite-Inspired Dark UI | **DONE** | Added persistent `GlobalWorkbenchBar` with proxy status dot, endpoint, global Intercept ON/OFF toggle, queue count shortcut, and Emergency Restore button. Consistent borders, badges, spacing, 48.dp touch targets, upgraded editors/history views. |
| **3** | Real Burp Suite-Style Interception Engine | **DONE** | Intercept ON pauses matching requests for editing **method, URL, path, query, headers, and body**, with **Forward**, **Drop**, and **Send to Repeater** actions (`InterceptManager.repeaterHandoffs`). Intercept OFF releases paused items and passes traffic through while keeping proxy & history active. |
| **4** | CRITICAL Network Restoration Bug | **DONE** | **Root causes found:** `applySystemProxy()` overwrote `settings put global http_proxy` without backing up the previous value; `iptables` rules used loose `OUTPUT` appends tracked only in memory; `ProxyForegroundService` did not clean up on stop/task-remove/destroy. **Fix:** Persisted previous/applied proxy & active rule markers in `AppPreferences` (`.commit()`), isolated UID rules inside `BURPDROID_NAT` (never running `iptables -F OUTPUT`), wired safe cleanup into `ACTION_STOP`/`onTaskRemoved()`/`onDestroy()`, added one-tap **Emergency Network Restoration** reporting per-step errors, and added `service.sh` boot cleanup guard to Magisk module `v1.1.0`. *(OS limit disclosed: Android never runs app code during package uninstall.)* |
| **5** | Correct HTTP History & Resource Categories | **DONE** | Added `ResourceClassifier` (`DOCUMENT`, `API_XHR`, `SCRIPT`, `STYLESHEET`, `IMAGE`, `FAVICON`, `FONT`, `MEDIA`, `OTHER`), Room v2 `MIGRATION_1_2` (`resourceCategory`, `mimeType`, `sourceApp`), 1.5s duplicate suppression on `/__burpdroid/ingest`, and filters for search, method, status class, category, MIME, **Hide Static**, and **Show All**. |
| **6** | Navigation Back Stack & Responsive Toolbars | **DONE** | Full `NavEntry` back stack in `MainViewModel` (`popBack()` returns to the immediately previous screen/tool), `BackHandler` integration, `SaveableStateHolder`, preserved scroll positions/tabs/filters/selected history item, and `horizontalScroll` on toolbars/chip rows so controls never compress or clip. |
| **7** | Multi-Language Syntax Highlighting | **DONE** | Pure-Compose `SyntaxHighlighter` & `SyntaxHighlightVisualTransformation` (`OffsetMapping.Identity`) supporting `AUTO`, `HTTP`, `HTML`, `XML`, `JSON`, `JAVASCRIPT`, `CSS`, `PLAIN` with **Dark & Light** palettes, strings (single/double/backtick), comments, tags, attributes, keywords, numbers, HTTP verbs/status/headers, line numbers, wrap, and copy. |
| **8** | Integrated Browser: Mode A & Mode B | **DONE** | Prominent top toggle between **Browser View** (rendered WebView) and **Raw Response** (syntax-highlighted proxy-captured HTTP headers/body, or honestly labeled DOM HTML snapshot fallback). `AndroidView(WebView)` remains mounted so switching modes preserves scroll position, JS state, cookies, and DOM. |
| **9** | Per-App Interception (Names + Real Icons) | **DONE** | New `AppInterceptionScreen` loads launchable apps with real `Drawable` icons rendered as bitmaps, sorts browsers first, supports search & Browsers filter, persists toggles across restarts, applies UID rules inside `BURPDROID_NAT` (root required; non-root fallback clearly explained), and resolves `sourceApp` via `/proc/net/tcp{,6}`. |
| **10** | Unified Proxy & Interception Architecture | **DONE** | One shared `ProxyServer` + `InterceptManager` + `BurpDroidRepository` pipeline handling embedded WebView, selected external apps (via root `BURPDROID_NAT`), and Quetta extension ingest with dedup, correlation, and `sourceApp` tagging. |

## Core P0 / P1 / P2 Matrix

| # | Priority | Feature | Status | Notes |
|---|----------|---------|--------|-------|
| 1 | P0 | Local HTTP/HTTPS Proxy (`127.0.0.1:8080`) | **DONE** | HTTP/1.1 + CONNECT dynamic TLS via BouncyCastle Root CA & per-host SAN leaf certs, Keep-Alive, chunked/GZIP/Deflate/Brotli decoding, upstream HTTP/SOCKS5 proxy chaining. |
| 2 | P0 | Request/Response Intercept | **DONE** | Global ON/OFF toggle, URL/method/content-type/scope filters, edit method/URL/headers/body, Forward/Drop/Send to Repeater. |
| 3 | P0 | History Log (Room v2) | **DONE** | Non-destructive `MIGRATION_1_2`, `resourceCategory`/`mimeType`/`sourceApp`, dedup window, Hide Static & Show All filters. |
| 4 | P0 | Request Replay (Repeater) | **DONE** | Multi-tab immutable editor with live syntax highlighting, Query Params, Session presets, OkHttp 4.12 + Brotli, strict Target Scope check. |
| 5 | P0 | Decoder (Offline) | **DONE** | URL, Base64, Base64URL, Hex, HTML, Unicode, JWT + Smart Decode + Chain button. |
| 6 | P0 | Target Scope | **DONE** | Default-deny wildcard/exclude/regex rules persisted in Room + live tester + audit log. |
| 7 | P0 | Dashboard + Settings + FGS | **DONE** | Global workbench bar, CA export/regenerate, syntax theme switcher, language selector, Emergency Restore, Android 14 `specialUse` FGS. |
| 8 | P1 | Integrated WebView Browser | **DONE** | Mode A (rendered) + Mode B (Raw Response overlay keeping WebView mounted), ProxyController, JS/cookies/DOM/downloads, explicit SSL error dialog. |
| 9 | P1 | Per-App Interception | **DONE** | Installed apps with real icons, browser filter, persistent selection, isolated `BURPDROID_NAT` UID rules. |
| 10 | P1 | Site Map & WebSocket Log | **DONE** | Reactive host/path tree + RFC 6455 WS frame logger. |
| 11 | P1 | Match & Replace, Cookies, Sessions | **DONE** | Ordered literal/regex rules with preview, per-domain cookie flags, named session presets. |
| 12 | P1 | JWT Inspector, Comparer, Passive Findings | **DONE** | Highlighted JWT JSON + expiry/alg audit, LCS/char diff, zero-request passive findings analyzer. |
| 13 | P1 | Wordlist Replay (Intruder) | **DONE** | 4 modes, concurrency, rate limit, CSV export, strict scope enforcement. |
| 14 | P1 | Export / Import JSON & Reports | **DONE** | Project & rules JSON including v2 history columns, Markdown QA reports. |
| 15 | P1 | Arabic & English i18n + RTL | **DONE** | Zero blank strings verified by automated reflection test across EN & AR. |
| 16 | P1 | Quetta Extension (`burpdroid.crx`) | **DONE** | Spec-compliant signed CRX3 (RSA-2048) + unpacked MV3 `.zip` + loopback ingest bridge. |
| 17 | P1 | Magisk Root Integration | **DONE** | Safe `BURPDROID_NAT` chain, proxy backup/restore, Conscrypt APEX temp CA mount, Magisk module `.zip` `v1.1.0` with `service.sh` boot cleanup guard. |
| 18 | P2 | Sequencer, OpenAPI/Postman Import, Projects, Plugins | **DONE** | Shannon entropy chart, OpenAPI/Swagger/Postman parser, Room project namespaces, in-process Kotlin hooks (no external DCL). |
| 19 | P2 | Standalone API Request Builder | **PARTIAL** | Integrated into Repeater rather than split into a separate standalone screen. |

## Honest Limitations & Disclosures
- **Android Uninstall OS Limitation:** Android never invokes an uninstalled app's own code during uninstall. Users must stop/disable interception before uninstalling (or use Emergency Network Restoration beforehand). If forcibly uninstalled while root global proxy or NAT rules were active, rebooting clears tmpfs CA and triggers Magisk `service.sh` boot cleanup for `BURPDROID_NAT`, or clear Wi-Fi/global proxy via ADB (`settings delete global http_proxy`).
- **Non-Root Per-App Interception:** Without Magisk root, Android restricts redirecting other apps' TCP traffic without a `VpnService` tunnel; the integrated browser and Quetta extension work without root.
- **Container Verification Boundary:** No Android Emulator, ADB, rooted Magisk device, or `.git` remote is available inside this offline build container. On-device rendering, root shell execution, `iptables`, Conscrypt CA mount, and Quetta sideloading require manual verification on a physical Android 14 device.
- **Single `:app` Module & Container Toolchain:** Preserved AGP 9.1.1, Kotlin 2.4.21, Gradle 9.3.1, Compose BOM 2026.06.01, Room 2.7.0, KSP 2.3.14, `compileSdk`/`targetSdk` 37, `minSdk` 24, and all signing configs/CI workflows.
