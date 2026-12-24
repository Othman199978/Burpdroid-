# Quetta Extension (`burpdroid.crx`) & Magisk Root Setup

## 1. Installing `burpdroid.crx` in Quetta Browser (Android)
1. Use the pre-built file at `extension/burpdroid.crx` (or generate a fresh one inside **BurpDroid → Tools → Quetta Extension**).
2. Open **Quetta Browser** → Menu → **Extensions**.
3. Enable **Developer Mode**.
4. Tap **Install from .crx / .zip** and select `burpdroid.crx` (fallback: `burpdroid-extension-unpacked.zip`).
5. Start the local proxy inside **BurpDroid** (`127.0.0.1:8080`).
6. Open the **BurpDroid** extension popup in Quetta, confirm host/port (`127.0.0.1:8080`), tap **Save & Connect**, and enable capture.
7. Real browser requests appear inside **BurpDroid → Traffic → History** (`source = QUETTA_EXT`).

> **API Note:** Chromium MV3 `chrome.webRequest` exposes URLs, methods, request/response headers, status codes, and request bodies directly. Full decoded response bodies (GZIP/Brotli) are captured when proxy routing + trusted BurpDroid CA are active. `chrome.proxy.settings` is feature-checked on Quetta builds.

## 2. Magisk Root Features (Authorized Devices Only)
Open **BurpDroid → Tools → Magisk Root**:
- **Detect / Request Root:** Checks `su`/Magisk binaries and requests permission through Magisk explicitly.
- **System Global Proxy:** Applies/clears `settings put global http_proxy <host>:<port>`.
- **Per-App `iptables` Redirection:** Redirects TCP ports 80/443 for selected app UIDs to BurpDroid's local proxy port (tracked rules only).
- **System CA (Android 14+ Conscrypt Aware):**
  - **Mount Temp CA:** tmpfs overlay + APEX bind-mount (reverted automatically on reboot or **Unmount Temp CA**).
  - **Export Magisk CA Module (`.zip`):** Flashable systemless Magisk module installer (`burpdroid-magisk-ca.zip`) — works even without granting root inside the app.
- **Restore All System Changes:** Deterministic one-tap cleanup for proxy, tracked `iptables` rules, and temp CA mount.

## التثبيت والاستخدام بالعربية
### تثبيت إضافة `burpdroid.crx` في متصفح Quetta
1. استخدم الملف الجاهز `extension/burpdroid.crx` أو أنشئ نسخة جديدة من داخل التطبيق: **الأدوات ← إضافة Quetta ← توليد burpdroid.crx**.
2. افتح متصفح **Quetta** ← القائمة ← **الإضافات (Extensions)**.
3. فعّل **وضع المطوّر (Developer Mode)**.
4. اختر التثبيت من ملف `.crx` أو `.zip` وحدد `burpdroid.crx`.
5. شغّل الوكيل داخل **BurpDroid** (`127.0.0.1:8080`) ثم اضغط **Save & Connect** من داخل نافذة الإضافة.
6. ستظهر الطلبات الفعلية في **الحركة ← السجل** بمصدر `QUETTA_EXT`.

### ميزات Magisk Root
- افتح **الأدوات ← صلاحيات Magisk**.
- اضغط **طلب صلاحية Root** للموافقة عبر Magisk.
- يمكنك تطبيق/إزالة وكيل النظام، أو توجيه تطبيقات مختارة عبر `iptables`، أو تركيب شهادة CA مؤقتاً (متوافق مع Android 14+ Conscrypt)، أو تصدير وحدة Magisk (`.zip`).
- اضغط **استعادة كافة إعدادات النظام** لإزالة جميع التعديلات فوراً.
