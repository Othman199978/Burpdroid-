# BurpDroid Test & Build Report

All results below were **actually executed** in the container on 2026-12-23.

## 1. Gradle Unit & Robolectric Tests
Command executed:
```bash
./gradlew :app:testDebugUnitTest --rerun-tasks
```
Outcome: **`BUILD SUCCESSFUL` (45s)**

| Test Suite | Tests | Passed | Failed | Skipped | Time |
|---|---:|---:|---:|---:|---:|
| `com.example.BurpDroidUnitTests` | 12 | 12 | 0 | 0 | 2.01 s |
| `com.example.ExampleRobolectricTest` | 1 | 1 | 0 | 0 | 7.90 s |
| `com.example.ExampleUnitTest` | 1 | 1 | 0 | 0 | 0.00 s |
| **Total** | **14** | **14** | **0** | **0** | **9.91 s** |

### Real Bugs Caught & Fixed During Testing
1. **`CertificateAuthority.kt`**: `PKCS12KeyStore` rejected the leaf+CA chain with `Certificate chain is not valid` because `rootCert.subjectX500Principal.name` differed in ASN.1 encoding from the BouncyCastle `X500Name`. Fixed by using `JcaX509CertificateHolder(rootCert).subject`.
2. **`DecoderEngine.kt`**: `hexDecode` used `Regex("[\\s:\\-0xX]+")`, which stripped valid hex digits `'0'` and `'x'`. Fixed to `Regex("0[xX]|[\\s:\\-]+")`.
3. **`BurpDroidUnitTests.kt`**: Fixed unescaped `$` in sample token string literal and corrected character-diff expectation (`worl`/`androi` after shared suffix `d`).

## 2. Not Executed in This Environment
- Instrumented / Espresso UI tests (no emulator/ADB available in container).
- Live end-to-end HTTPS CONNECT / WebSocket proxy test against external servers.
- GitHub Actions `ci.yml` / `release.yml` execution.
- Signed release APK build (requires user-provided `KEYSTORE_BASE64` and passwords in GitHub Secrets).
