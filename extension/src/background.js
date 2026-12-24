// BurpDroid MV3 Background Service Worker
// Real integration with BurpDroid's loopback companion bridge (no mock data).

const DEFAULT_CONFIG = {
  host: "127.0.0.1",
  port: 8080,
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
  return `http://${cfg.host}:${cfg.port}/__burpdroid`;
}

function isInternalBridgeUrl(url) {
  return typeof url === "string" && (url.includes("/__burpdroid/") || url.startsWith("chrome://") || url.startsWith("chrome-extension://"));
}

function headersArrayToText(headers) {
  if (!Array.isArray(headers)) return "";
  return headers.map((h) => `${h.name}: ${h.value ?? ""}`).join("\n");
}

function extractRequestBody(details) {
  if (!details || !details.requestBody) return "";
  const rb = details.requestBody;
  if (rb.formData) {
    const pairs = [];
    for (const [k, vals] of Object.entries(rb.formData)) {
      if (Array.isArray(vals)) {
        for (const v of vals) pairs.push(`${encodeURIComponent(k)}=${encodeURIComponent(v)}`);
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
    const resp = await fetch(`${bridgeBaseUrl(cfg)}/status`, {
      method: "GET",
      signal: controller.signal
    });
    clearTimeout(timeout);
    if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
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
    const resp = await fetch(`${bridgeBaseUrl(cfg)}/ingest`, {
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
      runtimeState.lastError = `Ingest HTTP ${resp.status}`;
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
        const resp = await fetch(`${bridgeBaseUrl(cfg)}/intercept/toggle`, {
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
