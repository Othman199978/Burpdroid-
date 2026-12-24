# BurpDroid — Local HTTP Traffic Inspector & QA Replay Tool

**BurpDroid** is a mobile-native local HTTP/HTTPS debugging proxy, traffic inspector, request replay workbench, and passive QA security analyzer built with Kotlin, Jetpack Compose, Material 3 Dark, Room, OkHttp 4.12 + Brotli, and BouncyCastle.

> **Authorized Testing Only:** BurpDroid is designed strictly for QA engineers and security professionals testing their own applications and labs (e.g., OWASP WebGoat, DVWA, local staging servers). Every active tool enforces a **default-deny Target Scope** check before sending any network request.

## Highlights (EN)
- **Local HTTP/HTTPS Proxy (`127.0.0.1:8080`)**: HTTP/1.1 + CONNECT TLS termination via dynamic BouncyCastle Root CA and per-host leaf certs, Keep-Alive, chunked/GZIP/Brotli decoding, optional upstream HTTP/SOCKS5 proxy, Android 14 `specialUse` foreground service.
- **Request/Response Intercept**: Pause in-flight messages with optional URL regex, method, content-type, and in-scope filters. Edit headers/body and Forward or Drop.
- **History, Site Map & WebSocket Log**: Persisted in Room per project namespace. Search/filter, Raw/Pretty/Hex viewers, auto-discovered host/path tree, WebSocket 101 frame opcode/direction/payload logger.
- **Multi-Tab Repeater & API Builder**: Modify method, URL, headers, query params, and body without mutating history. Apply saved Session presets, import OpenAPI/Swagger/Postman specs, strict scope refusal banner.
- **Wordlist Replay (Intruder)**: User-provided payload lists replacing `§marker§` positions (Single, Same All, Parallel, Cartesian) with concurrency, rate limit, stop, CSV export, and strict scope enforcement.
- **Offline QA Analyzers**: Decoder (URL/Base64/Base64URL/Hex/HTML/Unicode/JWT), JWT Inspector, Comparer (line + char diff), Sequencer (Shannon entropy + frequency chart), Passive Header/Cookie/CORS/Banner/Error Analyzer.
- **Match & Replace, Cookie Editor, Sessions, Report Generator (Markdown), JSON Export/Import, In-Process Plugin Hooks**.

## نبذة مختصرة (AR)
**BurpDroid** هو وكيل تصحيح أخطاء HTTP/HTTPS محلي لتطبيقات أندرويد، مخصص لمهندسي الجودة (QA) واختبار الأمان المصرح به على الأنظمة والمختبرات المملوكة (مثل OWASP WebGoat و DVWA).

- يلتزم التطبيق بمبدأ **فرض النطاق (Target Scope)** الافتراضي بالمنع؛ لن تعمل أدوات إعادة الإرسال النشطة (`Repeater`, `Intruder`) على أي نطاق غير مضاف صراحةً.
- يدعم اعتراض وتعديل الطلبات والاستجابات، تحليل الترويسات والكوكيز سلبياً دون إرسال طلبات إضافية، فك الترميز، فحص JWT، مقارنة النصوص، تحليل العشوائية (Sequencer)، وتصدير تقارير Markdown و JSON.
- راجع ملف [`docs/USAGE_AR.md`](docs/USAGE_AR.md) لدليل الاستخدام بالعربية.

## Documentation
- [`SECURITY.md`](SECURITY.md) — Responsible use, scope safety guarantee, and no-DCL policy.
- [`docs/USAGE_AR.md`](docs/USAGE_AR.md) — دليل الاستخدام السريع بالعربية.
- [`docs/CA_SETUP.md`](docs/CA_SETUP.md) — Installing the dynamic local Root CA certificate.
- [`docs/QUETTA_AND_MAGISK_SETUP.md`](docs/QUETTA_AND_MAGISK_SETUP.md) — Installing `burpdroid.crx` in Quetta Browser & Magisk Root features (EN + AR).
- [`docs/SCOPE.md`](docs/SCOPE.md) — How Target Scope wildcard & exclude enforcement works.
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Package layering, DI, Room schema, and version notes.
- [`docs/CI_BUILD.md`](docs/CI_BUILD.md) — GitHub Actions CI & signed Release workflows.
- [`docs/FEATURE_STATUS.md`](docs/FEATURE_STATUS.md) — Honest DONE / PARTIAL / TODO matrix.
- [`docs/TEST_REPORT.md`](docs/TEST_REPORT.md) — Verified build & unit test results.
