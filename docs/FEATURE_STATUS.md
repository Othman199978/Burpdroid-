# BurpDroid Feature Status (Honest Contract)

Every status below reflects what is **actually implemented and compiled** in this repository.

| # | Priority | Feature | Status | Notes |
|---|----------|---------|--------|-------|
| 1 | P0 | Local HTTP/HTTPS Proxy (`127.0.0.1:8080`) | **DONE** | HTTP/1.1 + CONNECT dynamic TLS via BouncyCastle Root CA & per-host SAN leaf certs, Keep-Alive, chunked/GZIP/Deflate/Brotli inspection decoding, upstream HTTP/SOCKS5 proxy chaining. Preserves original wire bytes unless edited. |
| 2 | P0 | Request/Response Intercept | **DONE** | `InterceptManager` pauses in-flight messages via `CompletableDeferred`. Optional URL regex, method, content-type, and in-scope filters. Header/body edit + Forward / Drop / Forward All / Drop All. |
| 3 | P0 | History Log (Room) | **DONE** | Full request/response persisted per project namespace. Search, method/scope filter, Raw / Pretty / Hex views, cross-tool send to Repeater/Intruder/Comparer. |
| 4 | P0 | Request Replay (Repeater) | **DONE** | Multi-tab immutable copy editor. Method, URL, headers, query params, body, Session preset applicator. Real OkHttp 4.12 + Brotli. Strict Target Scope enforcement. |
| 5 | P0 | Decoder (Offline) | **DONE** | URL, Base64, Base64URL, Hex, HTML, Unicode encode/decode + JWT decode + Smart Decode suggestions. Fixed hex regex bug verified by unit tests. |
| 6 | P0 | Target Scope | **DONE** | Wildcard include/exclude patterns (`*`, `?`, `*.domain`, `host:port`, `re:` regex). Default-deny. Exclude wins. Persisted in Room + live URL tester + `audit_logs` on refusals. |
| 7 | P0 | Dashboard + Settings + FGS | **DONE** | Live proxy hero card, KPI metrics, CA PEM export/regenerate, `POST_NOTIFICATIONS` request, Android 14 `foregroundServiceType="specialUse"` service, upstream proxy & timeout settings. |
| 8 | P1 | Integrated WebView Browser | **DONE** | Uses `androidx.webkit.ProxyController` (`PROXY_OVERRIDE`) routed to local proxy. Loopback-only SSL bypass note; quick add-host-to-scope button. |
| 9 | P1 | Site Map | **DONE** | Auto-discovered host/scheme/path tree view with methods, status badge, and count derived reactively from Room history. |
| 10 | P1 | Match & Replace | **DONE** | Ordered literal/regex rules for request/response header/body with URL/method/content-type conditions, priority reorder, live preview, hit log, JSON export/import. |
| 11 | P1 | Cookie Editor | **DONE** | Per-domain cookie CRUD persisted in Room with `Secure`, `HttpOnly`, and `SameSite` flags display. |
| 12 | P1 | Session Manager | **DONE** | Named header + cookie presets persisted in Room and one-tap apply to active Repeater tab. |
| 13 | P1 | JWT Inspector | **DONE** | Offline header/payload pretty JSON, known claim docs, expiry status/countdown, `alg: none` & missing `exp` warnings. |
| 14 | P1 | Comparer | **DONE** | LCS line diff + inline minimal character diff with added/removed/modified counts and color coding. |
| 15 | P1 | Passive Header & Cookie Analyzer | **DONE** | Zero new requests. Detects missing HSTS/CSP/XCTO/XFO/Referrer/Permissions headers, missing cookie flags, version banners, CORS wildcard (+ creds), verbose error traces. |
| 16 | P1 | Wordlist Replay (Intruder) | **DONE** | User-supplied payload wordlist(s), `§...§` markers, 4 modes (Single, Same All, Parallel, Cartesian), concurrency, rate limit, Stop, filterable results table, CSV export, strict scope check. |
| 17 | P1 | Export / Import JSON | **DONE** | Full project JSON export/import (scope, rules, sessions, findings, history) + Match & Replace rules JSON export/import. |
| 18 | P2 | Sequencer | **DONE** | Shannon entropy (bits/char & total bits), duplicate detection, bit balance ratio, charset flags, Canvas character frequency bar chart. |
| 19 | P2 | API Request Builder | **PARTIAL** | Integrated into Repeater via Method dropdown, URL, Headers, Body, and Query Params editor + Pretty JSON response viewer. Dedicated standalone API Builder screen not split out separately. |
| 20 | P2 | OpenAPI / Postman Import | **DONE** | Parses OpenAPI 3.x / Swagger 2.x and Postman v2.1 JSON into pre-filled Repeater tabs (accessible from Repeater import button). |
| 21 | P2 | WebSocket Tunnel Logging | **DONE** | RFC 6455 frame relay parser inside `ProxyServer` logs opcode, direction (`CLIENT→SERVER` / `SERVER→CLIENT`), size, and payload preview to the WS tab. |
| 22 | P2 | Report Generator | **DONE** | Generates Markdown QA report from passive findings + selected history items and shares via `FileProvider`. |
| 23 | P2 | Project Manager | **DONE** | Named Room project namespaces: create, switch, and delete inside Settings. |
| 24 | P2 | Plugin Interface | **DONE** | In-process `BurpDroidPlugin` interface (`onRequest` / `onResponse`) with 2 built-in toggleable plugins and hook log. No external dynamic code loading (`.dex`/`.jar`/`.so`) per Android Play policy. |

## Architecture / Toolchain Deviations (Honest Disclosure)
- **Single `:app` module with strict unidirectional packages**: Kept inside `:app` (`com.example.{common,data,engine,service,di,ui}`) rather than 4 separate Gradle subprojects, to remain 100% compatible with the AI Studio container's AGP 9.1.1 built-in Kotlin build system.
- **Pinned container versions**: Preserved AGP 9.1.1, Kotlin 2.4.21, Compose BOM 2026.06.01, Room 2.7.0, KSP 2.3.14, `compileSdk`/`targetSdk` 37, `minSdk` 24 rather than downgrading to AGP 8.5.2 / Kotlin 1.9.24 / Compose BOM 2024.06.00. Requested libraries `okhttp 4.12.0`, `okhttp-brotli 4.12.0`, `bcpkix-jdk18on 1.78.1`, `androidx.webkit 1.11.0`, `kotlinx-serialization-json 1.6.3`, and `security-crypto 1.1.0-alpha06` are all integrated at the exact requested versions.
- **CI Workflows**: `.github/workflows/ci.yml` and `.github/workflows/release.yml` are included and follow the exact specification. They have not been executed on GitHub Actions from inside this offline build container.
- **On-Device / Emulator Runtime**: No Android Emulator or ADB is available inside this agent environment. Live end-to-end TLS MITM browsing, WebSocket tunneling, and `ProxyForegroundService` notification behavior should be smoke-tested on a physical device or emulator.
