# Quetta Extension (`burpdroid.crx`) & Magisk Root Setup

## 1. Installing `burpdroid.crx` in Quetta Browser (Android)
1. Use the pre-built file at `extension/burpdroid.crx` (or generate a fresh one inside **BurpDroid → Tools → Quetta Extension**).
2. Open **Quetta Browser** → Menu → **Extensions**.
3. Enable **Developer Mode**.
4. Tap **Install from .crx / .zip** and select `burpdroid.crx` (fallback: `burpdroid-extension-unpacked.zip`).
5. Start the local proxy inside **BurpDroid** (`127.0.0.1:8080`).
6. Open the **BurpDroid** extension popup in Quetta, confirm host/port (`127.0.0.1:8080`), tap **Save & Connect**, and enable capture.
7. Real browser requests appear inside **BurpDroid → Traffic → History** (`source = QUETTA_EXT`, deduplicated against proxy captures inside a 1.5s window).

> **API Note:** Chromium MV3 `chrome.webRequest` exposes URLs, methods, request/response headers, status codes, and request bodies directly. Full decoded response bodies (GZIP/Brotli) are captured when proxy routing + trusted BurpDroid CA are active. `chrome.proxy.settings` is feature-checked on Quetta builds.

## 2. Magisk Root, Per-App Interception & Network Safety (Authorized Devices Only)
Open **BurpDroid → Tools → Per-App Interception** or **Magisk Root**:
- **Isolated `BURPDROID_NAT` Chain:** Per-app TCP 80/443 redirection runs inside a dedicated `BURPDROID_NAT` chain (with BurpDroid's own UID returned early to avoid loops). Cleanup NEVER runs `iptables -F OUTPUT` and never touches unrelated firewall or VPN rules.
- **Global Proxy Backup & Restore:** Before applying `settings put global http_proxy`, BurpDroid persists the previous system value and restores/deletes it cleanly when stopped or restored.
- **Automatic Shutdown Cleanup:** Stopping the proxy (`ACTION_STOP`), swiping the app away (`onTaskRemoved`), or service teardown (`onDestroy`) forwards paused intercepts, stops `ProxyServer`, and cleans up active BurpDroid network modifications.
- **Emergency Network Restoration:** Available in the persistent top workbench bar and inside both **Settings** and **Magisk Root** — removes `BURPDROID_NAT`, restores/deletes `http_proxy`, unmounts temp CA, and releases paused requests with a live status report.
- **System CA (Android 14+ Conscrypt Aware):**
  - **Mount Temp CA:** `tmpfs` overlay + APEX bind-mount (reverted automatically on reboot or **Unmount Temp CA**).
  - **Export Magisk CA Module (`.zip`, `v1.1.0`):** Flashable systemless module including `service.sh` boot cleanup guard that removes any dead `BURPDROID_NAT` chain on reboot.

> **Important Android OS Limitation:** Android does not allow an app's code to execute while the package is being uninstalled. Always stop/disable interception (or run **Emergency Network Restoration**) **before** uninstalling BurpDroid. If forcibly uninstalled while root proxy/NAT was active, rebooting clears `BURPDROID_NAT` (if the Magisk module is installed) and `adb shell settings delete global http_proxy` restores global proxy settings.

## التثبيت والاستخدام بالعربية
### تثبيت إضافة `burpdroid.crx` في متصفح Quetta
1. استخدم الملف الجاهز `extension/burpdroid.crx` أو أنشئ نسخة جديدة من: **الأدوات ← إضافة Quetta ← توليد burpdroid.crx**.
2. افتح **Quetta** ← القائمة ← **الإضافات (Extensions)** ← فعّل **وضع المطوّر**.
3. اختر التثبيت من `.crx` أو `.zip` وحدد `burpdroid.crx`.
4. شغّل الوكيل داخل **BurpDroid** (`127.0.0.1:8080`) ثم اضغط **Save & Connect** من داخل الإضافة.

### اعتراض التطبيقات وميزات Magisk واستعادة الشبكة
- افتح **الأدوات ← اعتراض التطبيقات** لاختيار التطبيقات بالاسم والأيقونة الفعلية وتطبيق قواعد `BURPDROID_NAT` المعزولة (يتطلب Root للتطبيقات الخارجية؛ المتصفح المدمج وإضافة Quetta يعملان بدون Root).
- لا يقوم التطبيق أبداً بمسح قواعد `OUTPUT` الأخرى في جدار الحماية.
- عند إيقاف الوكيل أو استخدام زر **استعادة الشبكة الطارئة** يتم إزالة `BURPDROID_NAT` واستعادة أو حذف `http_proxy` السابق وتمرير الطلبات الموقوفة.
- **تنبيه مهم:** لا يسمح نظام Android بتشغيل شيفرة التطبيق أثناء إزالته، لذلك أوقف الاعتراض دائماً أو استخدم **استعادة الشبكة الطارئة** قبل حذف التطبيق.
