# AGENTS.md - EZfinance Open (public repo)

Read first:
- [`BUILDING.md`](BUILDING.md)
- [`OPEN-SOURCE.md`](OPEN-SOURCE.md)
- [`SECURITY.md`](SECURITY.md)
- [`CONTRIBUTING.md`](CONTRIBUTING.md)

## What this repo is

- Public, Apache-2.0 home of the shared Android UI/core modules and the strictly offline **EZfinance Open** app.
- Package: `com.ezfinance.oss`; app label: `EZfinance Open`; module `:app-oss`.
- Modules: `:app-shared`, `:premium:api`, `:premium:oss`, `:core:ocr-api`, `:core:ocr-oss`.
- Private paid repo `cyberhive54/ezfinance-android-pro` consumes this repo as the `android-open` submodule. Paid code/control plane/admin web are **not** here.

## Hard rules

- This repo is the **single source of truth** for all shared/local/free Android UI and logic (`:app-shared`, `:premium:api`, `:core:ocr-api`). Private paid builds consume it as `android-open`; never fork shared screens into private modules.
- Paid/online behavior is injected only through `com.ezfinance.app.platform.PlatformRuntime` and `premium:api` `PremiumRuntime` contracts; OSS installs no online backend and stays offline/Free.
- Keep `:app-oss` strictly offline: **no `android.permission.INTERNET`**.
- No Firebase/FCM, Google Play Services, ML Kit, Play Billing, Supabase, Ktor, OkHttp or other network/proprietary SDKs in OSS runtime dependencies.
- Open OCR uses `tess-two` + bundled Tesseract `eng.traineddata`; do not reintroduce ML Kit.
- Free caps stay; upgrade prompts only link to Play (`https://play.google.com/store/apps/details?id=com.ezfinance.app`) and GitHub releases (`https://github.com/cyberhive54/Ezfinance-android-releases`); no billing/paywall screens.
- Feature access goes through `:premium:api` contracts; OSS backend in `:premium:oss` always resolves Free.
- Never commit secrets, `.env`, keystores, `google-services.json`, tokens, APKs or generated build dirs.
- Do not run Gradle/Android builds on the local Windows PC unless the user explicitly changes that rule; CI (`.github/workflows/ci.yml`) or a cloud Linux VPS/Studio is used.

## Build/test/CI

- CI triggers on push to `main`, PRs and manual dispatch.
- Commands: `./gradlew :app-shared:testDebugUnitTest :app-oss:assembleDebug`.
- CI enforces package `com.ezfinance.oss`, no `INTERNET` permission (AAPT2 manifest check), and forbidden runtime dependencies.
- On `main` pushes, CI dispatches `public-repo-updated` to the private repo when `PRIVATE_REPO_DISPATCH_TOKEN` is configured.
- When changing shared modules, remember the private repo pins this repo via `android-open`; a public push should dispatch the submodule bump.

## Docs / status

- `README.md`, `BUILDING.md`, `OPEN-SOURCE.md`, `CONTRIBUTING.md`, `SECURITY.md`, `NOTICE`.
- Keep README status/version and offline-guard docs in sync with behavior.
