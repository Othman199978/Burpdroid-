# CI/CD & Signed Release Build Guide

## Workflows
1. **`.github/workflows/ci.yml`**
   - Triggers: `push` (`main`/`master`), `pull_request`, `workflow_dispatch`.
   - Steps: JDK 17 (Temurin) → Android SDK → Gradle cache → `./gradlew :app:testDebugUnitTest` (mandatory) → `./gradlew :app:assembleDebug` → verify APK & signature via `apksigner` → upload `burpdroid-debug-apk`.
2. **`.github/workflows/release.yml`**
   - Triggers: tags matching `v*` or `workflow_dispatch`.
   - Steps: Decode `KEYSTORE_BASE64` → mandatory unit tests → `./gradlew :app:assembleRelease` → `apksigner verify` → upload artifact → publish GitHub Release → remove temp keystore (`if: always()`).

## Required GitHub Secrets (for Release)
- `KEYSTORE_BASE64` — Base64-encoded JKS upload keystore (`base64 -w0 release.jks`).
- `KEYSTORE_PASSWORD` — Keystore store password.
- `KEY_ALIAS` — Signing key alias.
- `KEY_PASSWORD` — Signing key password.

## Local Verification
```bash
chmod +x gradlew
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
