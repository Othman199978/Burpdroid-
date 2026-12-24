# BurpDroid — Local HTTP Traffic Inspector & QA Replay Tool

**BurpDroid** is a mobile-native local HTTP/HTTPS debugging proxy, traffic inspector, request replay workbench, and defensive passive security analysis platform built with Kotlin, Jetpack Compose, Material 3 (Dark & Light themes), Room (v3), OkHttp 4.12 + Brotli, and BouncyCastle.

> **Authorized Testing Only:** BurpDroid is designed strictly for QA engineers and security professionals testing their own applications and labs (e.g., OWASP WebGoat, DVWA, local staging servers). Every active tool enforces a **default-deny Target Scope** check before sending any network request. Active exploit/injection probe templates and exploit wordlists are intentionally omitted.

## Highlights (EN)
- **Local HTTP/HTTPS Proxy (`127.0.0.1:8080`)**: HTTP/1.1 + CONNECT TLS termination via dynamic BouncyCastle Root CA (`CaHealthReport` with serial, SHA-1, validity, pinning notes, and per-host leaf certificate verification), Keep-Alive, chunked/GZIP/Deflate/Brotli decoding, optional upstream HTTP/SOCKS5 proxy, and Android 14 `specialUse` foreground service.
- **Persistent Embedded Browser & Dual Modes**: WebView persists across screen switches (`BrowserSessionHolder`), preserves cookies/JS/DOM/downloads, uses explicit SSL error dialogs (never silent bypass), and toggles between **Browser View** and **Raw Response**.
- **Global Intercept ON/OFF & Safe Network Restoration**: Persistent workbench bar with Intercept ON/OFF switch, queued count, and **Emergency Network Restoration**. Isolated `BURPDROID_NAT` UID chain, persisted proxy backups, service cleanup hooks, and Magisk `service.sh` boot cleanup guard.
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
- **Platform Features (Room v3 `MIGRATION_2_3`)**: Project Manager (rename, delete confirm, notes in JSON archive), Global Search, Notes & Evidence (Markdown + zero-permission Android Photo Picker URI), Local Workflow Automation sequences, Reporting (**PDF via `PdfDocument`, HTML, JSON, CSV, Markdown**), Match & Replace (`URL` target + hit counts), Extensions Manager metadata/API docs (preserving `extension/burpdroid.crx`), and Dark + Light App Theme.
- **Complete Arabic (RTL) & English (LTR) Localization**: Instant live switching, persistent preference, proper RTL layouts with LTR technical blocks.
- **Multi-Language Syntax Highlighting**: `AUTO`, `HTTP`, `HTML`, `XML`, `JSON`, `JAVASCRIPT`, `CSS`, `URL_ENCODED`, and `PLAIN` in Dark & Light palettes.

## نبذة مختصرة (AR)
**BurpDroid** هو وكيل تصحيح أخطاء HTTP/HTTPS محلي ومنصة تحليل أمان سلبية لتطبيقات أندرويد، مصمم لمهندسي الجودة (QA) واختبار الأمان المصرّح به على الأنظمة والمختبرات المملوكة.

- واجهة احترافية تدعم **الوضع الداكن والفاتح** مع دعم كامل للغتين **العربية (RTL)** و**الإنجليزية (LTR)** وإبقاء الروابط والترويسات والشيفرة البرمجية باتجاهها التقني `LTR`.
- متصفح مدمج مستمر عبر التنقل بين الشاشات مع التبديل بين عرض الصفحة الطبيعي و**الاستجابة الخام**، واعتراض حي للطلبات مع زر **استعادة الشبكة الطارئة**.
- أدوات تحليل متقدمة بدون إرسال طلبات استغلالية: مكرر الطلبات (Repeater)، محرك استبدال الحمولات الحميدة (Intruder)، فك/ترميز السلاسل (Decoder)، المقارنة الجانبية والموحدة (Comparer)، فحص توقيع JWT دون اتصال، المحلل السلبي بمرجع OWASP/CWE، ومساحة API وفاحص الجلسات.
- قاعدة بيانات Room v3 مع الملاحظات والأدلة (منتقي الصور بدون أذونات)، البحث الشامل، أتمتة سير العمل المحلي، وتصدير التقارير بصيغ **PDF و HTML و JSON و CSV و Markdown**.

## Documentation
- [`SECURITY.md`](SECURITY.md) — Responsible use, scope safety guarantee, and no-DCL policy.
- [`docs/USAGE_AR.md`](docs/USAGE_AR.md) — دليل الاستخدام السريع بالعربية.
- [`docs/CA_SETUP.md`](docs/CA_SETUP.md) — Installing the dynamic local Root CA certificate.
- [`docs/QUETTA_AND_MAGISK_SETUP.md`](docs/QUETTA_AND_MAGISK_SETUP.md) — Quetta `burpdroid.crx`, Magisk Root, `BURPDROID_NAT` safety & Emergency Restore (EN + AR).
- [`docs/SCOPE.md`](docs/SCOPE.md) — How Target Scope wildcard & exclude enforcement works.
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Package layering, DI, Room schema, and version notes.
- [`docs/CI_BUILD.md`](docs/CI_BUILD.md) — GitHub Actions CI & signed Release workflows.
- [`docs/FEATURE_STATUS.md`](docs/FEATURE_STATUS.md) — Honest DONE / PARTIAL / EXCLUDED matrix & unit-tested vs device-unverified status.
- [`docs/TEST_REPORT.md`](docs/TEST_REPORT.md) — Verified build & unit/Robolectric test results (33/33 passed).
