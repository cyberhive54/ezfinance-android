# Open-source scope and licenses

## What is open source

Everything in this repository is licensed under the **Apache License 2.0** (see
[`LICENSE`](LICENSE) and [`NOTICE`](NOTICE)). That includes:

- `app-shared/` - shared Compose shell, navigation, theme, local finance engine and UI
- `app-oss/` - the strictly offline **EZfinance Open** app (`com.ezfinance.oss`)
- `premium/api/` - public entitlement/tier contracts and upgrade-link contracts
- `premium/oss/` - the OSS premium backend (always Free, no billing, upgrade links only)
- `core/ocr-api/` - OCR contract
- `core/ocr-oss/` - open-source Tesseract OCR implementation (`tess-two` + `tessdata_fast`)

## What is not in this repository

The paid **EZfinance Pro** sources live in a separate private repository and are not
distributed here:

- Online/cloud sync, accounts, online groups and support
- Firebase Cloud Messaging / push notifications
- Payments Worker integration, manual UPI orders, license keys, promo/donation flows
- Admin web and Cloudflare Workers control plane
- Play Store billing (deferred)

The private repository consumes this repository as a pinned git submodule. Private builds
add paid capabilities behind the contracts in `premium/api/`; the OSS implementations in
`premium/oss/` never unlock paid features or perform network I/O.

## Offline and dependency policy

The OSS build must not:

- request `android.permission.INTERNET`
- depend on Firebase, Google Play Services, ML Kit, Play Billing, Supabase clients, Ktor,
  OkHttp or similar network/proprietary SDKs
- include secrets, signing material, `.env` files or `google-services.json`

CI checks both the built APK manifest and the resolved `debugRuntimeClasspath` dependency
graph. See [`BUILDING.md`](BUILDING.md) for the exact commands.

## Third-party components

See [`NOTICE`](NOTICE) for the full list and copyright notices. Main components:

- AndroidX / Jetpack Compose - Apache-2.0
- Kyant Backdrop / Kyant Shapes - Apache-2.0
- Kotlin, kotlinx.coroutines, kotlinx.serialization - Apache-2.0
- tess-two (Tesseract OCR for Android) - Apache-2.0
- Tesseract `tessdata_fast` English model - Apache-2.0
- llama.cpp (fetched at a pinned commit for optional on-device AI) - MIT

Full license texts are also available in the app under **Settings > About > Open-source
licences**.

## Security

Please do not open public issues for security vulnerabilities. Follow
[`SECURITY.md`](SECURITY.md) for private reporting.
