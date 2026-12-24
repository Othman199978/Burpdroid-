# BurpDroid — Local HTTP Traffic Inspector & QA Replay Tool

**BurpDroid** is a mobile-native local HTTP/HTTPS debugging proxy, traffic inspector, request replay workbench, and passive QA security analyzer built with Kotlin, Jetpack Compose, Material 3 Dark (Burp Suite-inspired), Room, OkHttp 4.12 + Brotli, and BouncyCastle.

> **Authorized Testing Only:** BurpDroid is designed strictly for QA engineers and security professionals testing their own applications and labs (e.g., OWASP WebGoat, DVWA, local staging servers). Every active tool enforces a **default-deny Target Scope** check before sending any network request.

## Highlights (EN)
- **Local HTTP/HTTPS Proxy (`127.0.0.1:8080`)**: HTTP/1.1 + CONNECT TLS termination via dynamic BouncyCastle Root CA and per-host leaf certs, Keep-Alive, chunked/GZIP/Brotli decoding, optional upstream HTTP/SOCKS5 proxy, Android 14 `specialUse` foreground service.
- **Global Intercept ON/OFF & Live Editing**: Persistent global workbench bar with Intercept ON/OFF switch, queued count, and Emergency Network Restoration. Pause in-flight traffic, edit method, URL, headers, and body, then Forward, Drop, or send to Repeater. Turning Intercept OFF keeps the proxy and history recording cleanly.
- **Network Restoration Safety (Issue 4 Fix)**: Backs up previous `settings get global http_proxy` before changing it, isolates UID-based redirection inside `BURPDROID_NAT` (never flushing unrelated firewall rules), cleans up on service stop / task removal / destroy, provides one-tap **Emergency Network Restoration**, and includes a Magisk `service.sh` boot cleanup guard.
- **Unified HTTP History, Resource Categories & Filters**: Persisted in Room (v2 with `MIGRATION_1_2`) including `resourceCategory`, `mimeType`, and `sourceApp`, with 1.5s duplicate suppression on extension ingest. Filter by domain/URL, method, status class, MIME type, resource category (`Document`, `API / XHR`, `JS`, `CSS`, `Image`, `Favicon`, `Font`, `Media`, `Other`), **Hide Static**, or **Show All**.
- **Integrated Browser (Mode A & Mode B)**: Normal rendered WebView view with JS/DOM storage/cookies/downloads, explicit SSL error prompt (never silent bypass), and a prominent **Raw Response** toggle displaying syntax-highlighted proxy-captured HTTP headers/body (or DOM snapshot fallback) while keeping the WebView mounted to preserve page state.
- **Per-App Interception**: Dedicated screen listing installed apps with **names and real app icons**, browser filtering, persistent enable/disable toggles, and root UID-based `BURPDROID_NAT` routing.
- **Multi-Language Syntax Highlighting (Dark & Light)**: Pure-Compose highlighter for HTTP, HTML, XML, JSON, JavaScript, CSS, and plain text in both read-only viewers (line numbers, wrap, copy, theme toggle) and live code editors.
- **Complete Arabic (RTL) & English (LTR) Localization**: Instant live language switching, persistent preference, proper RTL layouts with LTR technical blocks for URLs, methods, headers, and code.
- **Quetta Extension (`burpdroid.crx`) & Magisk Root**: Pre-built signed CRX3 extension (`extension/burpdroid.crx`), Conscrypt APEX-aware temp CA mount, and flashable Magisk module `.zip` (`v1.1.0`) with boot cleanup guard.
- **Multi-Tab Repeater, Intruder, Offline Analyzers & QA Suite**: Decoder, JWT Inspector, Comparer, Sequencer, Passive Findings, Match & Replace, Cookie Editor, Sessions, OpenAPI/Postman Import, Markdown Reports, JSON Export/Import, and in-process Kotlin plugins.

## نبذة مختصرة (AR)
**BurpDroid** هو وكيل تصحيح أخطاء HTTP/HTTPS محلي لتطبيقات أندرويد، مصمم لمهندسي الجودة (QA) واختبار الأمان المصرّح به على الأنظمة والمختبرات المملوكة.

- واجهة داكنة احترافية مستوحاة من Burp Suite مع دعم كامل للغتين **العربية (RTL)** و**الإنجليزية (LTR)** مع إبقاء الروابط والترويسات والشيفرة البرمجية باتجاهها التقني `LTR`.
- شريط تحكم عام دائم للتبديل بين **الاعتراض مُفعَّل / متوقف** مع زر **استعادة الشبكة الطارئة** وسلسلة `BURPDROID_NAT` معزولة لا تمس قواعد جدار الحماية الأخرى.
- **متصفح مدمج بوضعين**: عرض الصفحة الطبيعي وعرض **الاستجابة الخام** بتلوين الشيفرة مع الحفاظ على حالة المتصفح.
- شاشة مستقلة لاختيار **اعتراض التطبيقات** مع عرض أسماء التطبيقات وأيقوناتها الفعلية.
- تلوين شيفرة احترافي (داكن/فاتح) لـ HTTP و HTML و XML و JSON و JavaScript و CSS.

## Documentation
- [`SECURITY.md`](SECURITY.md) — Responsible use, scope safety guarantee, and no-DCL policy.
- [`docs/USAGE_AR.md`](USAGE_AR.md) — دليل الاستخدام السريع بالعربية.
- [`docs/CA_SETUP.md`](docs/CA_SETUP.md) — Installing the dynamic local Root CA certificate.
- [`docs/QUETTA_AND_MAGISK_SETUP.md`](docs/QUETTA_AND_MAGISK_SETUP.md) — Quetta `burpdroid.crx`, Magisk Root, `BURPDROID_NAT` safety & Emergency Restore (EN + AR).
- [`docs/SCOPE.md`](docs/SCOPE.md) — How Target Scope wildcard & exclude enforcement works.
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Package layering, DI, Room schema, and version notes.
- [`docs/CI_BUILD.md`](docs/CI_BUILD.md) — GitHub Actions CI & signed Release workflows.
- [`docs/FEATURE_STATUS.md`](docs/FEATURE_STATUS.md) — Honest DONE / PARTIAL / TODO matrix & Issues 1–10 release notes.
- [`docs/TEST_REPORT.md`](docs/TEST_REPORT.md) — Verified build & unit/Robolectric test results.
