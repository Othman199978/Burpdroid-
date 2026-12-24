# Architecture Overview

## Layering (Unidirectional Dependency Flow)
Within the Android app module (`:app`), code is strictly organized into unidirectional packages mirroring the requested `:app ← :engine ← :data ← :common` boundary:

- **`com.example.common`**: Pure Kotlin domain models, `ScopeEngine`, `DecoderEngine`, `JwtInspector`, `ComparerEngine`, `SequencerEngine`, `HttpFormatters`, `OpenApiParser`, `ReportGenerator`, `BurpDroidPlugin`.
- **`com.example.data`**: Room database (`BurpDroidDatabase`), entities, DAOs (`Flow<T>`), `AppPreferences` (`EncryptedSharedPreferences` with safe fallback), `BurpDroidRepository` (with project JSON export/import).
- **`com.example.engine`**: `CertificateAuthority` (BouncyCastle 1.78.1), `ProxyServer` (HTTP/1.1 + CONNECT TLS + chunked/GZIP/Brotli + upstream HTTP/SOCKS5 + Keep-Alive + WebSocket 101 frame logging), `InterceptManager`, `MatchReplaceEngine`, `PluginManager`, `PassiveAnalyzer`, `HttpReplayEngine` (OkHttp 4.12 + Brotli + strict scope check), `IntruderEngine`.
- **`com.example.service`**: Android 14 compliant `ProxyForegroundService` (`foregroundServiceType="specialUse"`).
- **`com.example.di`**: Manual `AppContainer` (no Hilt).
- **`com.example.ui`**: Material 3 Dark Jetpack Compose UI, adaptive `NavigationBar` / `NavigationRail`, `MainViewModel`.

## Honest Note on Multi-Module & Toolchain Versions
This workspace runs inside an AI Studio Android container pinned to **AGP 9.1.1, Kotlin 2.4.21, Compose BOM 2026.06.01, Room 2.7.0, KSP 2.3.14, compileSdk/targetSdk 37, minSdk 24**. Per container stability guidelines, those compatible toolchain versions were preserved instead of downgrading to AGP 8.5.2 / Kotlin 1.9.24 / Compose BOM 2024.06.00. The package boundaries keep `:common` / `:data` / `:engine` / `:ui` strictly separated so extracting Gradle subprojects later requires zero business-logic rewrites.
