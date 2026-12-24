package com.example.engine

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class QuettaExtensionArtifact(
    val crxFile: File,
    val zipFile: File,
    val crxBytes: ByteArray,
    val zipBytes: ByteArray,
    val extensionId: String,
    val publicKeyDer: ByteArray,
    val host: String,
    val port: Int,
    val version: String = "1.0.0"
)

/**
 * Generates a real Chromium Manifest V3 extension packaged as both:
 * 1. An unpacked-compatible ZIP archive (`burpdroid-extension-unpacked.zip`)
 * 2. A spec-compliant signed CRX3 binary (`burpdroid.crx`) with RSA-2048 signature
 *
 * The extension uses real Chromium MV3 APIs compatible with Quetta Android Browser:
 * - `chrome.webRequest` for capturing actual HTTP request/response metadata & bodies
 * - Feature-checked `chrome.proxy.settings` for routing browser traffic through BurpDroid
 * - Loopback-only HTTP bridge (`http://127.0.0.1:<port>/__burpdroid/status`, `/ingest`, `/intercept/toggle`)
 *   streaming real captured traffic into BurpDroid's Room HTTP History & toggling live interception.
 */
object QuettaExtensionGenerator {

    private const val CRX_MAGIC = "Cr24"
    private const val CRX_VERSION = 3
    private val CRX_SIGNED_DATA_PREFIX = "CRX3 SignedData\u0000".toByteArray(StandardCharsets.US_ASCII)

    fun generate(
        outputDir: File,
        host: String = "127.0.0.1",
        port: Int = 8080,
        keyPair: KeyPair = generateRsaKeyPair(),
        version: String = "1.0.0"
    ): QuettaExtensionArtifact {
        val cleanHost = host.trim().ifBlank { "127.0.0.1" }
        val cleanPort = port.coerceIn(1024, 65535)
        if (!outputDir.exists()) outputDir.mkdirs()

        val files = buildExtensionFiles(cleanHost, cleanPort, version)
        val zipBytes = buildZip(files)
        val crxBytes = buildCrx3(zipBytes, keyPair.public.encoded, keyPair.private)
        val crxIdBytes = computeCrxId(keyPair.public.encoded)
        val extensionId = toChromeExtensionId(crxIdBytes)

        val crxFile = File(outputDir, "burpdroid.crx")
        val zipFile = File(outputDir, "burpdroid-extension-unpacked.zip")
        crxFile.writeBytes(crxBytes)
        zipFile.writeBytes(zipBytes)

        return QuettaExtensionArtifact(
            crxFile = crxFile,
            zipFile = zipFile,
            crxBytes = crxBytes,
            zipBytes = zipBytes,
            extensionId = extensionId,
            publicKeyDer = keyPair.public.encoded,
            host = cleanHost,
            port = cleanPort,
            version = version
        )
    }

    fun generateRsaKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        return kpg.generateKeyPair()
    }

    fun computeCrxId(publicKeyDer: ByteArray): ByteArray {
        val sha256 = MessageDigest.getInstance("SHA-256").digest(publicKeyDer)
        return sha256.copyOf(16)
    }

    /**
     * Converts the 16-byte CRX ID into Chrome/Quetta's 32-char 'a'-'p' extension ID alphabet.
     */
    fun toChromeExtensionId(crxId16: ByteArray): String {
        val sb = StringBuilder(crxId16.size * 2)
        for (b in crxId16) {
            val v = b.toInt() and 0xFF
            sb.append(('a'.code + (v ushr 4)).toChar())
            sb.append(('a'.code + (v and 0x0F)).toChar())
        }
        return sb.toString()
    }

    fun buildExtensionFiles(host: String, port: Int, version: String = "1.0.0"): Map<String, ByteArray> {
        val manifestJson = """
{
  "manifest_version": 3,
  "name": "BurpDroid Interceptor",
  "version": "$version",
  "description": "Real HTTP traffic bridge for BurpDroid local proxy and Room history inspector (authorized QA testing).",
  "permissions": [
    "webRequest",
    "storage",
    "proxy",
    "tabs"
  ],
  "host_permissions": [
    "<all_urls>"
  ],
  "background": {
    "service_worker": "background.js"
  },
  "action": {
    "default_popup": "popup.html",
    "default_title": "BurpDroid Interceptor",
    "default_icon": {
      "16": "icons/icon16.png",
      "48": "icons/icon48.png",
      "128": "icons/icon128.png"
    }
  },
  "icons": {
    "16": "icons/icon16.png",
    "48": "icons/icon48.png",
    "128": "icons/icon128.png"
  }
}
""".trimIndent() + "\n"

        val backgroundJs = """
// BurpDroid MV3 Background Service Worker
// Real integration with BurpDroid's loopback companion bridge (no mock data).

const DEFAULT_CONFIG = {
  host: "$host",
  port: $port,
  captureEnabled: true,
  proxyRoutingEnabled: false
};

const pendingRequests = new Map();
const MAX_PENDING = 250;
let runtimeState = {
  connected: false,
  proxyRunning: false,
  interceptEnabled: false,
  bridgeIngestCount: 0,
  localCapturedCount: 0,
  localDroppedCount: 0,
  proxyApiSupported: Boolean(typeof chrome !== "undefined" && chrome.proxy && chrome.proxy.settings),
  lastError: "",
  lastSyncAt: 0
};

async function getConfig() {
  const stored = await chrome.storage.local.get(["burpdroidConfig", "localCapturedCount"]);
  if (typeof stored.localCapturedCount === "number") {
    runtimeState.localCapturedCount = stored.localCapturedCount;
  }
  return { ...DEFAULT_CONFIG, ...(stored.burpdroidConfig || {}) };
}

async function saveConfig(partial) {
  const current = await getConfig();
  const next = { ...current, ...partial };
  await chrome.storage.local.set({ burpdroidConfig: next });
  return next;
}

function bridgeBaseUrl(cfg) {
  return `http://${'$'}{cfg.host}:${'$'}{cfg.port}/__burpdroid`;
}

function isInternalBridgeUrl(url) {
  return typeof url === "string" && (url.includes("/__burpdroid/") || url.startsWith("chrome://") || url.startsWith("chrome-extension://"));
}

function headersArrayToText(headers) {
  if (!Array.isArray(headers)) return "";
  return headers.map((h) => `${'$'}{h.name}: ${'$'}{h.value ?? ""}`).join("\n");
}

function extractRequestBody(details) {
  if (!details || !details.requestBody) return "";
  const rb = details.requestBody;
  if (rb.formData) {
    const pairs = [];
    for (const [k, vals] of Object.entries(rb.formData)) {
      if (Array.isArray(vals)) {
        for (const v of vals) pairs.push(`${'$'}{encodeURIComponent(k)}=${'$'}{encodeURIComponent(v)}`);
      }
    }
    return pairs.join("&").slice(0, 32768);
  }
  if (Array.isArray(rb.raw) && rb.raw.length > 0) {
    try {
      const chunks = rb.raw
        .filter((part) => part && part.bytes)
        .map((part) => new TextDecoder("utf-8", { fatal: false }).decode(new Uint8Array(part.bytes)));
      return chunks.join("").slice(0, 32768);
    } catch (_e) {
      return "[binary request body]";
    }
  }
  return "";
}

async function updateBadge(cfg) {
  if (!cfg.captureEnabled) {
    await chrome.action.setBadgeText({ text: "OFF" });
    await chrome.action.setBadgeBackgroundColor({ color: "#64748B" });
  } else if (runtimeState.connected) {
    const label = runtimeState.localCapturedCount > 999 ? "999+" : String(runtimeState.localCapturedCount);
    await chrome.action.setBadgeText({ text: label });
    await chrome.action.setBadgeBackgroundColor({ color: "#10B981" });
  } else {
    await chrome.action.setBadgeText({ text: "!" });
    await chrome.action.setBadgeBackgroundColor({ color: "#F59E0B" });
  }
}

async function syncProxyRouting(cfg) {
  if (!runtimeState.proxyApiSupported) {
    return { ok: false, reason: "chrome.proxy.settings is unavailable in this Quetta build" };
  }
  try {
    if (cfg.proxyRoutingEnabled && cfg.captureEnabled) {
      await chrome.proxy.settings.set({
        value: {
          mode: "fixed_servers",
          rules: {
            singleProxy: {
              scheme: "http",
              host: cfg.host,
              port: Number(cfg.port)
            },
            bypassList: ["<local>"]
          }
        },
        scope: "regular"
      });
      return { ok: true, mode: "fixed_servers" };
    } else {
      await chrome.proxy.settings.clear({ scope: "regular" });
      return { ok: true, mode: "direct" };
    }
  } catch (err) {
    return { ok: false, reason: String(err && err.message ? err.message : err) };
  }
}

async function checkBridgeStatus() {
  const cfg = await getConfig();
  try {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 2500);
    const resp = await fetch(`${'$'}{bridgeBaseUrl(cfg)}/status`, {
      method: "GET",
      signal: controller.signal
    });
    clearTimeout(timeout);
    if (!resp.ok) throw new Error(`HTTP ${'$'}{resp.status}`);
    const data = await resp.json();
    runtimeState.connected = true;
    runtimeState.proxyRunning = Boolean(data.running);
    runtimeState.interceptEnabled = Boolean(data.interceptEnabled);
    runtimeState.bridgeIngestCount = Number(data.extensionIngestCount || 0);
    runtimeState.lastError = "";
    runtimeState.lastSyncAt = Date.now();
  } catch (err) {
    runtimeState.connected = false;
    runtimeState.proxyRunning = false;
    runtimeState.lastError = String(err && err.message ? err.message : err);
    runtimeState.lastSyncAt = Date.now();
  }
  await updateBadge(cfg);
  return { state: runtimeState, config: cfg };
}

async function sendIngestPayload(payload) {
  const cfg = await getConfig();
  if (!cfg.captureEnabled) return;
  try {
    const resp = await fetch(`${'$'}{bridgeBaseUrl(cfg)}/ingest`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });
    if (resp.ok) {
      runtimeState.connected = true;
      runtimeState.localCapturedCount += 1;
      runtimeState.lastError = "";
      await chrome.storage.local.set({ localCapturedCount: runtimeState.localCapturedCount });
      const data = await resp.json().catch(() => null);
      if (data && typeof data.extensionIngestCount === "number") {
        runtimeState.bridgeIngestCount = data.extensionIngestCount;
      }
    } else {
      runtimeState.localDroppedCount += 1;
      runtimeState.lastError = `Ingest HTTP ${'$'}{resp.status}`;
    }
  } catch (err) {
    runtimeState.connected = false;
    runtimeState.localDroppedCount += 1;
    runtimeState.lastError = String(err && err.message ? err.message : err);
  }
  await updateBadge(cfg);
}

function trimPending() {
  if (pendingRequests.size <= MAX_PENDING) return;
  const oldestKey = pendingRequests.keys().next().value;
  if (oldestKey !== undefined) pendingRequests.delete(oldestKey);
}

function attachWebRequestListeners() {
  const filter = { urls: ["http://*/*", "https://*/*"] };

  try {
    chrome.webRequest.onBeforeRequest.addListener(
      (details) => {
        if (isInternalBridgeUrl(details.url)) return;
        pendingRequests.set(details.requestId, {
          url: details.url,
          method: details.method || "GET",
          startedAt: details.timeStamp || Date.now(),
          requestHeaders: "",
          requestBody: extractRequestBody(details),
          responseHeaders: "",
          statusCode: 0,
          contentType: ""
        });
        trimPending();
      },
      filter,
      ["requestBody"]
    );
  } catch (_e) {
    chrome.webRequest.onBeforeRequest.addListener(
      (details) => {
        if (isInternalBridgeUrl(details.url)) return;
        pendingRequests.set(details.requestId, {
          url: details.url,
          method: details.method || "GET",
          startedAt: details.timeStamp || Date.now(),
          requestHeaders: "",
          requestBody: "",
          responseHeaders: "",
          statusCode: 0,
          contentType: ""
        });
        trimPending();
      },
      filter
    );
  }

  try {
    chrome.webRequest.onSendHeaders.addListener(
      (details) => {
        const rec = pendingRequests.get(details.requestId);
        if (rec) rec.requestHeaders = headersArrayToText(details.requestHeaders);
      },
      filter,
      ["requestHeaders", "extraHeaders"]
    );
  } catch (_e) {
    chrome.webRequest.onSendHeaders.addListener(
      (details) => {
        const rec = pendingRequests.get(details.requestId);
        if (rec) rec.requestHeaders = headersArrayToText(details.requestHeaders);
      },
      filter,
      ["requestHeaders"]
    );
  }

  try {
    chrome.webRequest.onHeadersReceived.addListener(
      (details) => {
        const rec = pendingRequests.get(details.requestId);
        if (!rec) return;
        rec.statusCode = details.statusCode || 0;
        rec.responseHeaders = headersArrayToText(details.responseHeaders);
        if (Array.isArray(details.responseHeaders)) {
          const ct = details.responseHeaders.find((h) => h.name && h.name.toLowerCase() === "content-type");
          if (ct && ct.value) rec.contentType = ct.value;
        }
      },
      filter,
      ["responseHeaders", "extraHeaders"]
    );
  } catch (_e) {
    chrome.webRequest.onHeadersReceived.addListener(
      (details) => {
        const rec = pendingRequests.get(details.requestId);
        if (!rec) return;
        rec.statusCode = details.statusCode || 0;
        rec.responseHeaders = headersArrayToText(details.responseHeaders);
        if (Array.isArray(details.responseHeaders)) {
          const ct = details.responseHeaders.find((h) => h.name && h.name.toLowerCase() === "content-type");
          if (ct && ct.value) rec.contentType = ct.value;
        }
      },
      filter,
      ["responseHeaders"]
    );
  }

  chrome.webRequest.onCompleted.addListener((details) => {
    const rec = pendingRequests.get(details.requestId);
    if (!rec) return;
    pendingRequests.delete(details.requestId);
    const durationMs = Math.max(0, Math.round((details.timeStamp || Date.now()) - rec.startedAt));
    sendIngestPayload({
      url: rec.url,
      method: rec.method,
      requestHeaders: rec.requestHeaders,
      requestBody: rec.requestBody,
      statusCode: details.statusCode || rec.statusCode || 0,
      reasonPhrase: details.statusLine || "",
      responseHeaders: rec.responseHeaders,
      responseBody: "",
      contentType: rec.contentType,
      durationMs,
      source: "QUETTA_EXT"
    });
  }, filter);

  chrome.webRequest.onErrorOccurred.addListener((details) => {
    const rec = pendingRequests.get(details.requestId);
    if (!rec) return;
    pendingRequests.delete(details.requestId);
    const durationMs = Math.max(0, Math.round((details.timeStamp || Date.now()) - rec.startedAt));
    sendIngestPayload({
      url: rec.url,
      method: rec.method,
      requestHeaders: rec.requestHeaders,
      requestBody: rec.requestBody,
      statusCode: 0,
      reasonPhrase: details.error || "Network error",
      responseHeaders: rec.responseHeaders,
      responseBody: "",
      contentType: rec.contentType,
      durationMs,
      source: "QUETTA_EXT"
    });
  }, filter);
}

chrome.runtime.onInstalled.addListener(async () => {
  const cfg = await getConfig();
  await saveConfig(cfg);
  await syncProxyRouting(cfg);
  await checkBridgeStatus();
});

chrome.runtime.onStartup.addListener(async () => {
  const cfg = await getConfig();
  await syncProxyRouting(cfg);
  await checkBridgeStatus();
});

chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  (async () => {
    if (msg.type === "GET_STATE") {
      const res = await checkBridgeStatus();
      sendResponse(res);
    } else if (msg.type === "SAVE_CONFIG") {
      const cfg = await saveConfig(msg.payload || {});
      const proxyResult = await syncProxyRouting(cfg);
      const status = await checkBridgeStatus();
      sendResponse({ ...status, proxyResult });
    } else if (msg.type === "TOGGLE_INTERCEPT") {
      const cfg = await getConfig();
      try {
        const resp = await fetch(`${'$'}{bridgeBaseUrl(cfg)}/intercept/toggle`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ enabled: Boolean(msg.enabled) })
        });
        if (resp.ok) {
          const data = await resp.json();
          runtimeState.interceptEnabled = Boolean(data.interceptEnabled);
          runtimeState.connected = true;
          runtimeState.lastError = "";
        }
      } catch (err) {
        runtimeState.connected = false;
        runtimeState.lastError = String(err && err.message ? err.message : err);
      }
      sendResponse({ state: runtimeState, config: cfg });
    } else if (msg.type === "RESET_COUNTERS") {
      runtimeState.localCapturedCount = 0;
      runtimeState.localDroppedCount = 0;
      await chrome.storage.local.set({ localCapturedCount: 0 });
      const cfg = await getConfig();
      await updateBadge(cfg);
      sendResponse({ state: runtimeState, config: cfg });
    }
  })();
  return true;
});

attachWebRequestListeners();
checkBridgeStatus();
""".trimIndent() + "\n"

        val popupHtml = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>BurpDroid</title>
  <link rel="stylesheet" href="popup.css" />
</head>
<body>
  <header>
    <div class="brand">
      <div class="dot" id="statusDot"></div>
      <div>
        <h1>BurpDroid</h1>
        <p id="statusText">Checking loopback bridge…</p>
      </div>
    </div>
  </header>

  <section class="stats">
    <div class="stat">
      <span class="label">Captured</span>
      <strong id="capturedCount">0</strong>
    </div>
    <div class="stat">
      <span class="label">In History</span>
      <strong id="bridgeCount">0</strong>
    </div>
    <div class="stat">
      <span class="label">Dropped</span>
      <strong id="droppedCount">0</strong>
    </div>
  </section>

  <section class="card">
    <label class="switch-row">
      <span>Capture to BurpDroid History</span>
      <input type="checkbox" id="captureToggle" />
    </label>
    <label class="switch-row">
      <span>Pause Traffic (Engine Intercept)</span>
      <input type="checkbox" id="interceptToggle" />
    </label>
    <label class="switch-row">
      <span>Route Browser via Proxy*</span>
      <input type="checkbox" id="proxyRoutingToggle" />
    </label>
    <p class="hint" id="proxyNote">*Requires chrome.proxy support + BurpDroid CA for HTTPS bodies.</p>
  </section>

  <section class="card">
    <div class="field-row">
      <input type="text" id="hostInput" placeholder="127.0.0.1" />
      <input type="number" id="portInput" placeholder="8080" min="1024" max="65535" />
    </div>
    <div class="btn-row">
      <button id="saveBtn" class="primary">Save &amp; Connect</button>
      <button id="resetBtn">Reset</button>
    </div>
    <p class="error" id="errorBox"></p>
  </section>

  <script src="popup.js"></script>
</body>
</html>
""".trimIndent() + "\n"

        val popupCss = """
* { box-sizing: border-box; margin: 0; padding: 0; }
body {
  width: 300px;
  background: #0D111A;
  color: #E2E8F0;
  font-family: system-ui, -apple-system, sans-serif;
  padding: 12px;
}
header { margin-bottom: 10px; }
.brand { display: flex; align-items: center; gap: 10px; }
.dot {
  width: 11px; height: 11px; border-radius: 50%;
  background: #F59E0B; box-shadow: 0 0 8px rgba(245,158,11,.6);
}
.dot.online { background: #10B981; box-shadow: 0 0 8px rgba(16,185,129,.7); }
h1 { font-size: 16px; color: #F97316; letter-spacing: 0.3px; }
header p { font-size: 11px; color: #94A3B8; }
.stats {
  display: grid; grid-template-columns: repeat(3, 1fr); gap: 6px; margin-bottom: 10px;
}
.stat {
  background: #151B28; border: 1px solid #263147; border-radius: 8px;
  padding: 8px; text-align: center;
}
.stat .label { display: block; font-size: 10px; color: #94A3B8; }
.stat strong { font-size: 16px; font-family: ui-monospace, monospace; color: #22D3EE; }
.card {
  background: #151B28; border: 1px solid #263147; border-radius: 10px;
  padding: 10px; margin-bottom: 8px;
}
.switch-row {
  display: flex; justify-content: space-between; align-items: center;
  font-size: 12px; padding: 5px 0; cursor: pointer;
}
.switch-row input { width: 16px; height: 16px; accent-color: #F97316; }
.hint { font-size: 10px; color: #64748B; margin-top: 6px; line-height: 1.3; }
.field-row { display: grid; grid-template-columns: 1.6fr 1fr; gap: 6px; margin-bottom: 8px; }
input[type="text"], input[type="number"] {
  background: #0D111A; color: #E2E8F0; border: 1px solid #334155;
  border-radius: 6px; padding: 6px 8px; font-family: ui-monospace, monospace; font-size: 12px;
}
.btn-row { display: flex; gap: 6px; }
button {
  flex: 1; padding: 7px 10px; border-radius: 6px; border: 1px solid #334155;
  background: #1E293B; color: #E2E8F0; font-size: 12px; font-weight: 600; cursor: pointer;
}
button.primary { background: #F97316; color: #1A0900; border-color: #F97316; }
.error { font-size: 10px; color: #FB7185; margin-top: 6px; min-height: 12px; word-break: break-word; }
""".trimIndent() + "\n"

        val popupJs = """
const statusDot = document.getElementById("statusDot");
const statusText = document.getElementById("statusText");
const capturedCount = document.getElementById("capturedCount");
const bridgeCount = document.getElementById("bridgeCount");
const droppedCount = document.getElementById("droppedCount");
const captureToggle = document.getElementById("captureToggle");
const interceptToggle = document.getElementById("interceptToggle");
const proxyRoutingToggle = document.getElementById("proxyRoutingToggle");
const proxyNote = document.getElementById("proxyNote");
const hostInput = document.getElementById("hostInput");
const portInput = document.getElementById("portInput");
const saveBtn = document.getElementById("saveBtn");
const resetBtn = document.getElementById("resetBtn");
const errorBox = document.getElementById("errorBox");

function render(res) {
  if (!res) return;
  const st = res.state || {};
  const cfg = res.config || {};
  statusDot.classList.toggle("online", Boolean(st.connected));
  if (st.connected) {
    statusText.textContent = st.proxyRunning
      ? "Connected · BurpDroid Proxy Active"
      : "Connected · Bridge Ready";
  } else {
    statusText.textContent = "Disconnected · Start BurpDroid Proxy";
  }
  capturedCount.textContent = String(st.localCapturedCount || 0);
  bridgeCount.textContent = String(st.bridgeIngestCount || 0);
  droppedCount.textContent = String(st.localDroppedCount || 0);
  captureToggle.checked = Boolean(cfg.captureEnabled);
  interceptToggle.checked = Boolean(st.interceptEnabled);
  proxyRoutingToggle.checked = Boolean(cfg.proxyRoutingEnabled);
  if (!st.proxyApiSupported) {
    proxyNote.textContent = "chrome.proxy API unavailable in this browser build; using webRequest capture only.";
  } else if (res.proxyResult && !res.proxyResult.ok) {
    proxyNote.textContent = "Proxy routing note: " + res.proxyResult.reason;
  }
  hostInput.value = cfg.host || "127.0.0.1";
  portInput.value = String(cfg.port || 8080);
  errorBox.textContent = st.lastError || "";
}

function send(msg) {
  return new Promise((resolve) => chrome.runtime.sendMessage(msg, resolve));
}

async function refresh() {
  render(await send({ type: "GET_STATE" }));
}

captureToggle.addEventListener("change", async () => {
  render(await send({ type: "SAVE_CONFIG", payload: { captureEnabled: captureToggle.checked } }));
});

proxyRoutingToggle.addEventListener("change", async () => {
  render(await send({ type: "SAVE_CONFIG", payload: { proxyRoutingEnabled: proxyRoutingToggle.checked } }));
});

interceptToggle.addEventListener("change", async () => {
  render(await send({ type: "TOGGLE_INTERCEPT", enabled: interceptToggle.checked }));
});

saveBtn.addEventListener("click", async () => {
  const host = hostInput.value.trim() || "127.0.0.1";
  const port = Math.min(65535, Math.max(1024, parseInt(portInput.value, 10) || 8080));
  render(await send({ type: "SAVE_CONFIG", payload: { host, port } }));
});

resetBtn.addEventListener("click", async () => {
  render(await send({ type: "RESET_COUNTERS" }));
});

refresh();
setInterval(refresh, 2500);
""".trimIndent() + "\n"

        return linkedMapOf(
            "manifest.json" to manifestJson.toByteArray(StandardCharsets.UTF_8),
            "background.js" to backgroundJs.toByteArray(StandardCharsets.UTF_8),
            "popup.html" to popupHtml.toByteArray(StandardCharsets.UTF_8),
            "popup.css" to popupCss.toByteArray(StandardCharsets.UTF_8),
            "popup.js" to popupJs.toByteArray(StandardCharsets.UTF_8),
            "icons/icon16.png" to generateIconPng(16),
            "icons/icon48.png" to generateIconPng(48),
            "icons/icon128.png" to generateIconPng(128)
        )
    }

    private fun buildZip(files: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            files.forEach { (name, bytes) ->
                val entry = ZipEntry(name)
                zos.putNextEntry(entry)
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    /**
     * Packages and signs a Chromium CRX3 file:
     *   magic: "Cr24" (4 bytes)
     *   version: 3 (uint32 LE)
     *   header_length: uint32 LE
     *   header: protobuf2 CrxFileHeader
     *   payload: ZIP bytes
     */
    fun buildCrx3(zipBytes: ByteArray, publicKeyDer: ByteArray, privateKey: PrivateKey): ByteArray {
        val crxId = computeCrxId(publicKeyDer)

        // SignedData { bytes crx_id = 1; }
        val signedHeaderData = protoBytesField(1, crxId)

        // Signature input: "CRX3 SignedData\0" + uint32le(len(signedHeaderData)) + signedHeaderData + zipBytes
        val signedDataLenLe = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(signedHeaderData.size).array()
        val sig = Signature.getInstance("SHA256withRSA")
        sig.initSign(privateKey)
        sig.update(CRX_SIGNED_DATA_PREFIX)
        sig.update(signedDataLenLe)
        sig.update(signedHeaderData)
        sig.update(zipBytes)
        val signatureBytes = sig.sign()

        // AsymmetricKeyProof { bytes public_key = 1; bytes signature = 2; }
        val keyProof = ByteArrayOutputStream().apply {
            write(protoBytesField(1, publicKeyDer))
            write(protoBytesField(2, signatureBytes))
        }.toByteArray()

        // CrxFileHeader { repeated AsymmetricKeyProof sha256_with_rsa = 2; optional bytes signed_header_data = 10000; }
        val crxHeader = ByteArrayOutputStream().apply {
            write(protoBytesField(2, keyProof))
            write(protoBytesField(10000, signedHeaderData))
        }.toByteArray()

        val out = ByteArrayOutputStream()
        out.write(CRX_MAGIC.toByteArray(StandardCharsets.US_ASCII))
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(CRX_VERSION).array())
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(crxHeader.size).array())
        out.write(crxHeader)
        out.write(zipBytes)
        return out.toByteArray()
    }

    private fun protoBytesField(fieldNumber: Int, data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        writeVarint(out, (fieldNumber shl 3) or 2)
        writeVarint(out, data.size)
        out.write(data)
        return out.toByteArray()
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while ((v and 0x7F.inv()) != 0) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v)
    }

    /**
     * Generates a crisp RGB PNG icon purely in JVM Kotlin (no Android Bitmap dependency).
     */
    private fun generateIconPng(size: Int): ByteArray {
        val raw = ByteArrayOutputStream()
        val cx = size / 2.0
        val cy = size / 2.0
        val radius = size * 0.34
        for (y in 0 until size) {
            raw.write(0) // PNG filter type: None
            for (x in 0 until size) {
                val dx = x + 0.5 - cx
                val dy = y + 0.5 - cy
                val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                val border = x < 1 || y < 1 || x >= size - 1 || y >= size - 1
                val isShield = kotlin.math.abs(dx) <= radius * (1.0 - (dy / (size * 0.9)).coerceAtLeast(0.0) * 0.5) &&
                    dy >= -radius * 0.85 && dy <= radius * 0.95
                val isRing = dist >= radius * 0.42 && dist <= radius * 0.62
                when {
                    border -> {
                        raw.write(0x26); raw.write(0x31); raw.write(0x47)
                    }
                    isShield && !isRing -> {
                        raw.write(0xF9); raw.write(0x73); raw.write(0x16) // BurpOrange
                    }
                    isRing && isShield -> {
                        raw.write(0x0D); raw.write(0x11); raw.write(0x1A) // Obsidian cutout
                    }
                    else -> {
                        raw.write(0x0D); raw.write(0x11); raw.write(0x1A) // BgObsidian
                    }
                }
            }
        }
        val rawBytes = raw.toByteArray()
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(rawBytes)
        deflater.finish()
        val compressed = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            compressed.write(buf, 0, n)
        }
        deflater.end()

        val ihdr = ByteBuffer.allocate(13).apply {
            putInt(size)
            putInt(size)
            put(8) // bit depth
            put(2) // color type: RGB
            put(0) // compression
            put(0) // filter
            put(0) // interlace
        }.array()

        val png = ByteArrayOutputStream()
        png.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        writePngChunk(png, "IHDR", ihdr)
        writePngChunk(png, "IDAT", compressed.toByteArray())
        writePngChunk(png, "IEND", ByteArray(0))
        return png.toByteArray()
    }

    private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(StandardCharsets.US_ASCII)
        out.write(ByteBuffer.allocate(4).putInt(data.size).array())
        out.write(typeBytes)
        out.write(data)
        val crc = CRC32()
        crc.update(typeBytes)
        crc.update(data)
        out.write(ByteBuffer.allocate(4).putInt(crc.value.toInt()).array())
    }
}
