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
