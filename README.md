# BurpDroid — Local HTTP Traffic Inspector & QA Replay Tool

**BurpDroid** is a mobile-native local HTTP/HTTPS debugging proxy, traffic inspector, request replay workbench, and defensive passive security analysis platform built with Kotlin, Jetpack Compose, Material 3 (Dark & Light themes), Room (v5), OkHttp 4.12 + Brotli, and BouncyCastle.

> **Authorized Testing Only:** BurpDroid is designed strictly for QA engineers and security professionals testing their own applications and labs (e.g., OWASP WebGoat, DVWA, local staging servers). Every active tool enforces a **default-deny Target Scope** check before sending any network request. Active exploit/injection probe templates and exploit wordlists are intentionally omitted.

## Highlights (EN)
- **Local HTTP/HTTPS Proxy (`127.0.0.1:8080`)**: HTTP/1.1 + CONNECT TLS termination via dynamic BouncyCastle Root CA (`CaHealthReport` with serial, SHA-1, validity, pinning notes, and per-host leaf certificate verification), Keep-Alive, chunked/GZIP/Deflate/Brotli decoding, optional upstream HTTP/SOCKS5 proxy, and Android 14 `specialUse` foreground service.
- **Smart Capture Filtering & Noise Classification (Section 5.13)**: Deterministic rule-based classifier (`MEANINGFUL`, `NOISE`, `UNKNOWN`) with explainable rule reasons stored in Room v4 (`MIGRATION_3_4`). Main Captures vs **All Captures** tabs and single-tap toggle on History, Intercept, and Logger; explicit Intercept rules always override noise hiding; distinct colors for all 8 HTTP method verbs; editable rules + reset-to-defaults in Settings. Nothing is ever dropped from storage.
- **Robust Per-App Interception & Network Diagnostics (Section 5.14)**: Real Android `VpnService` (`BurpDroidVpnService`) with atomic rebuild, conflict detection, API 29+ `setHttpProxy("127.0.0.1", port)` (avoiding raw-TCP blackholing for download managers like 1DM), UDP/53 DNS forwarding via `protect()`ed socket, UDP/443 QUIC dropping, optional experimental Strict QUIC Drop Route, isolated Magisk `BURPDROID_FILTER` UDP/443 reject chain, non-root `AppSecurityInspector` trust badges, and `NetworkDiagnosticsScreen` with Private DNS warning and text report export.
- **Persistent Embedded Browser & Dual Modes**: WebView persists across screen switches (`BrowserSessionHolder`), preserves cookies/JS/DOM/downloads, uses explicit SSL error dialogs (never silent bypass), and toggles between **Browser View** and **Raw Response**.
- **Global Intercept ON/OFF & Safe Network Restoration**: Persistent workbench bar with Intercept ON/OFF switch, queued count, and **Emergency Network Restoration**. Isolated `BURPDROID_NAT` / `BURPDROID_FILTER` UID chains, persisted proxy backups, service cleanup hooks, and Magisk `service.sh` boot cleanup guard.
- **Enhanced Repeater, Payload Substitution Engine, Decoder & Comparer**:
  - **Repeater**: Multi-tab immutable editor, duplicate tab, `followRedirects` toggle, `Content-Length` hint, per-tab request history (last 20), cross-tool handoffs, and strict Target Scope gating.
  - **Intruder (Payload Substitution Engine)**: Benign generators (`Gen 1..20`, `Gen Dates`, `Gen UUIDs`), processing rules (prefix, suffix, URL/Base64 encode), Pause/Stop/Resume, JSON + CSV export, and strict Scope enforcement (no bundled exploit wordlists).
  - **Decoder**: URL, Base64, Base64URL, Hex, HTML, Unicode, Binary, JSON Escape, GZIP, Deflate (2 MB cap), transform chains, byte delta, and share.
  - **Comparer**: Unified & Side-by-Side diffs, HTTP comparison summary (status, length delta, changed headers), and `Send to Repeater`.
- **Advanced Defensive Analysis**:
  - **Passive Analyzer**: Zero-extra-request defensive rules across 10 groups with OWASP/CWE references, confidence levels, and masked secrets.
  - **JWT Inspector**: Real offline `HS256/384/512` and `RS256/384/512` signature verification using user-supplied secrets/PEM keys (`alg: "none"` rejected as `INVALID`).
  - **Sequencer**: Entropy analysis with Cookie/Header/JSON/Regex extractors, sample-size disclaimer, and export.
  - **Workspaces & Logs**: API Analysis Workspace, Session & Auth Inspector, Logger, WebSocket search/direction filter/export, and richer Target/Site Map metadata (`contentTypes`, `sourceApps`).
- **Platform Features (Room v4 `MIGRATION_3_4`)**: Project Manager (rename, delete confirm, notes in JSON archive), Global Search, Notes & Evidence (Markdown + zero-permission Android Photo Picker URI), Local Workflow Automation sequences, Reporting (**PDF via `PdfDocument`, HTML, JSON, CSV, Markdown**), Match & Replace (`URL` target + hit counts), Extensions Manager metadata/API docs (preserving `extension/burpdroid.crx`), and Dark + Light App Theme.
- **Complete Arabic (RTL) & English (LTR) Localization**: Instant live switching, persistent preference, proper RTL layouts with LTR technical blocks.
- **Multi-Language Syntax Highlighting**: `AUTO`, `HTTP`, `HTML`, `XML`, `JSON`, `JAVASCRIPT`, `CSS`, `URL_ENCODED`, and `PLAIN` in Dark & Light palettes.
- **Gap Closure Capabilities (Room v5 `MIGRATION_4_5`)**:
  - **IPv4 + IPv6 Dual Bind & Diagnostics**: `ProxyServer` binds `127.0.0.1` and `::1` on the same port with graceful IPv4-only fallback, displayed via `boundAddresses()` in Network Diagnostics.
  - **ip6tables Mirror & Transparent Mode NAT**: Dual-family `BURPDROID_NAT` / `BURPDROID_FILTER` scripts, Magisk boot cleanup, bounds-checked TLS ClientHello `SniExtractor`, and API 24+ `SequenceInputStream` transparent TLS peek.
  - **HTTP/2 Protocol Indicator & ALPN Downgrade Strategy**: Repeater/Intruder display negotiated protocol badges (`HTTP/2`, `HTTP/1.1`, `QUIC`) and `Protocol:` info lines. Proxy client-side ALPN defaults to `http/1.1` (toggleable in Settings) while OkHttp supports HTTP/2 upstream; full HTTP/2 server-side MITM (HPACK/multiplexing) is deferred.
  - **Defensive HTTP Conformance Engine (`observations` table, Room v5)**: 8 non-destructive checks (passive headers/cookies, reflected canary, path-normalization canary, redirect validation, CORS origin reflection, `OPTIONS` allow-list, optional 3-GET rate-limit observation) behind mandatory Scope gate, confirmation dialog, 2 req/s rate limit, and 30 s per-URL cooldown.
  - **WebView JS Plugin Sandbox**: Isolated WebView (file/content/network disabled, 500 ms timeout, `@JavascriptInterface` `brp` bridge, disabled by default) with bundled `assets/plugins/header_logger/` manifest and in-app JS plugin import.
  - **Local Collaborator (OOB Listener)**: Local HTTP callback listener on `127.0.0.1:<port>` (optional LAN `0.0.0.0`), `/c/<token>/` capture, unknown-path separation, and JSON export. For external targets, expose the port via your own authorized tunnel (reverse SSH / lab VPN).

## نبذة مختصرة (AR)
**BurpDroid** هو وكيل تصحيح أخطاء HTTP/HTTPS محلي ومنصة تحليل أمان سلبية لتطبيقات أندرويد، مصمم لمهندسي الجودة (QA) واختبار الأمان المصرّح به على الأنظمة والمختبرات المملوكة.

- واجهة احترافية تدعم **الوضع الداكن والفاتح** مع دعم كامل للغتين **العربية (RTL)** و**الإنجليزية (LTR)** وإبقاء الروابط والترويسات والشيفرة البرمجية باتجاهها التقني `LTR`.
- **تصفية الالتقاط الذكية وتصنيف الضوضاء** (`MEANINGFUL` / `NOISE` / `UNKNOWN`) مع سبب واضح لكل قاعدة، وتبويبات «الالتقاطات الرئيسية» و«كل الالتقاطات»، وإعدادات قابلة للتعديل دون حذف أي سجل من قاعدة البيانات.
- **اعتراض التطبيقات عبر VPN و Magisk وتشخيص الشبكة**: نفق `BurpDroidVpnService` يضبط `setHttpProxy` على API 29+ ويعترض UDP/53 ويسقط UDP/443 (QUIC)، مع سلسلة `BURPDROID_FILTER` المعزولة في Magisk وشاشة تشخيص الشبكة مع تصدير التقرير.
- متصفح مدمج مستمر عبر التنقل بين الشاشات مع التبديل بين عرض الصفحة الطبيعي و**الاستجابة الخام**، واعتراض حي للطلبات مع زر **استعادة الشبكة الطارئة**.
- أدوات تحليل متقدمة بدون إرسال طلبات استغلالية: مكرر الطلبات (Repeater)، محرك استبدال الحمولات الحميدة (Intruder)، فك/ترميز السلاسل (Decoder)، المقارنة الجانبية والموحدة (Comparer)، فحص توقيع JWT دون اتصال، المحلل السلبي بمرجع OWASP/CWE، ومساحة API وفاحص الجلسات.
- قاعدة بيانات Room v4 مع الملاحظات والأدلة (منتقي الصور بدون أذونات)، البحث الشامل، أتمتة سير العمل المحلي، وتصدير التقارير بصيغ **PDF و HTML و JSON و CSV و Markdown**.

## Documentation
- [`SECURITY.md`](SECURITY.md) — Responsible use, scope safety guarantee, and no-DCL policy.
- [`docs/USAGE_AR.md`](docs/USAGE_AR.md) — دليل الاستخدام السريع بالعربية.
- [`docs/CA_SETUP.md`](docs/CA_SETUP.md) — Installing the dynamic local Root CA certificate.
- [`docs/QUETTA_AND_MAGISK_SETUP.md`](docs/QUETTA_AND_MAGISK_SETUP.md) — Quetta `burpdroid.crx`, Magisk Root, `BURPDROID_NAT` safety & Emergency Restore (EN + AR).
- [`docs/SCOPE.md`](docs/SCOPE.md) — How Target Scope wildcard & exclude enforcement works.
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Package layering, DI, Room schema, and version notes.
- [`docs/CI_BUILD.md`](docs/CI_BUILD.md) — GitHub Actions CI & signed Release workflows.
- [`docs/FEATURE_STATUS.md`](docs/FEATURE_STATUS.md) — Honest DONE / PARTIAL / EXCLUDED matrix & unit-tested vs device-unverified status.
- [`docs/TEST_REPORT.md`](docs/TEST_REPORT.md) — Verified build & unit/Robolectric test results (70/70 passed).
