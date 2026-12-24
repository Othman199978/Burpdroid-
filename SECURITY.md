# Security Policy & Responsible Use

## Authorized Scope Only
BurpDroid is built exclusively for **authorized QA engineering and defensive security testing** on systems, APIs, and labs you own or have explicit written permission to test (such as OWASP WebGoat, DVWA, or localhost staging services).

## Built-In Safety Guarantees
1. **Default-Deny Target Scope (`ScopeEngine`)**:
   - Active request tools (**Repeater**, **Intruder / Wordlist Replay**) call `ScopeEngine.evaluate(url)` before issuing any socket/HTTP call.
   - If no enabled `Include` rule matches, or if any `Exclude` rule matches, the request is **refused**, a clear error banner is displayed, and a `BLOCKED` entry is written to the `audit_logs` Room table.
2. **Loopback-First Binding**:
   - The local proxy defaults to `127.0.0.1:8080` so traffic is not exposed on public Wi-Fi by default.
3. **No Dynamic Code Loading (DCL)**:
   - `BurpDroidPlugin` is strictly **in-process Kotlin interfaces only**. No external `.dex`, `.jar`, `.apk`, or `.so` files are downloaded or loaded at runtime.
4. **No Hardcoded Secrets**:
   - No API keys, credentials, or keystores are hardcoded in source code. Release signing uses GitHub Actions Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
5. **No Bundled Offensive Payloads**:
   - Intruder requires the user to supply their own payload wordlist and never ships exploit or credential-stuffing lists.
6. **Passive Analyzer Makes Zero Requests**:
   - `PassiveAnalyzer` inspects only already-recorded responses stored locally in Room.
7. **CA Private Key Hygiene**:
   - The generated Root CA private key is stored privately inside the app's internal `filesDir/certs/` with `android:allowBackup="false"`. Only the public PEM certificate (`burpdroid_ca.pem`) is exported via `FileProvider`.
