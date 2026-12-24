# CI/CD & Signed Release Build Guide

## Workflows
1. **`.github/workflows/ci.yml`**
   - Triggers: `push` (`main`/`master`), `pull_request`, `workflow_dispatch`.
   - Steps: JDK 17 (Temurin) → `android-actions/setup-android@v4` (`packages: 'platform-tools'`, no deprecated `tools` package) → Gradle cache → `./gradlew test --stacktrace` → `./gradlew assembleDebug --stacktrace` → verify APK & signature via `apksigner` → upload `burpdroid-debug-apk`.
2. **`.github/workflows/release.yml`**
   - Triggers: tags matching `v*` or `workflow_dispatch`.
   - Steps: JDK 17 (Temurin) → `android-actions/setup-android@v4` (`packages: 'platform-tools'`) → validate all 4 GitHub Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) → decode keystore → `./gradlew test --stacktrace` → `./gradlew assembleRelease --stacktrace` → `apksigner verify` → upload artifact → publish GitHub Release → remove temp keystore (`if: always()`).

## Required GitHub Secrets (for Release)
- `KEYSTORE_BASE64` — Base64-encoded JKS upload keystore (`base64 -w0 release.jks`).
- `KEYSTORE_PASSWORD` — Keystore store password.
- `KEY_ALIAS` — Signing key alias (read via `System.getenv("KEY_ALIAS")` in `app/build.gradle.kts`).
- `KEY_PASSWORD` — Signing key password.

## Local Verification
```bash
chmod +x gradlew
./gradlew clean
./gradlew test
./gradlew assembleDebug
```
