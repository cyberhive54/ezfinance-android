# EZfinance Open

[![OSS CI](https://github.com/cyberhive54/ezfinance-android/actions/workflows/ci.yml/badge.svg)](https://github.com/cyberhive54/ezfinance-android/actions/workflows/ci.yml)

EZfinance Open is the open-source, strictly offline edition of EZfinance - a local-first
personal finance app for Android.

- **License:** Apache License 2.0 - see [`LICENSE`](LICENSE) and [`NOTICE`](NOTICE)
- **Copyright:** 2026 EZfinance
- **Package:** `com.ezfinance.oss`
- **Version:** 0.3.0 (versionCode 16)
- **Status:** Phase 3 - OSS CI, offline guards, docs and submodule dispatch

## What this repository is

This public repository is the single home of the **shared Android UI/core modules** used by
all EZfinance builds, plus the **EZfinance Open** app.

- All common UI, screens, local finance features, local database and design system live here
  and are compiled into both the open-source app and the paid apps.
- Paid-only features (online/cloud sync, accounts, online groups, support, push
  notifications, remote config, paywalls, billing, license keys) live in the separate
  private `ezfinance-android-pro` repository and are not part of this repository.
- The private paid repo consumes this repo as a pinned git submodule so common UI changes
  flow into every build.

## EZfinance Open build principles

- **Strictly offline:** no `INTERNET` permission, no Supabase/Firebase/FCM/Play Billing/
  Google Play Services/Workers calls, and no network transport code in the app.
- **No proprietary libraries:** ML Kit OCR is replaced by the open-source Tesseract engine
  (`tess-two` + `tessdata_fast` English model).
- **No billing:** Free-tier limits stay, and hitting a limit shows a "Get EZfinance Pro"
  prompt with external links to Google Play and GitHub releases.
- **No admin/control data:** admin credentials, license keys, configs and server metadata
  live in the private repo's Cloudflare Workers D1 control plane.

## Where to get EZfinance Pro

- **Google Play:** https://play.google.com/store/apps/details?id=com.ezfinance.app
- **Direct APK releases:** https://github.com/cyberhive54/Ezfinance-android-releases

EZfinance Pro includes everything in EZfinance Open plus online/cloud features and Pro
functionality. Its source is not part of this repository.

## Module layout

```
app-oss/          # EZfinance Open app (com.ezfinance.oss, no INTERNET permission)
app-shared/       # shared Compose shell, navigation, theme, local finance engine and UI
premium/api/      # public entitlement/tier contracts and PremiumRuntime/UpgradeLinks
premium/oss/      # OSS premium backend (always Free, no billing, upgrade links only)
core/ocr-api/     # OcrEngine contract and provider
core/ocr-oss/     # open-source Tesseract OCR implementation + bundled eng.traineddata
```

## Building and testing

Prerequisites and full instructions are in [`BUILDING.md`](BUILDING.md).

```bash
./gradlew :app-shared:testDebugUnitTest
./gradlew :app-oss:assembleDebug
```

The debug APK is written to `app-oss/build/outputs/apk/debug/app-oss-debug.apk`.

## Verifying the offline guarantee

CI runs the offline manifest and dependency guards on every push and pull request. The
exact commands are in [`BUILDING.md`](BUILDING.md); they verify that the APK has no
`INTERNET` permission and that `debugRuntimeClasspath` contains no
Firebase/Play Services/ML Kit/Billing/Supabase/Ktor/OkHttp artifacts.

## Project docs

- [`BUILDING.md`](BUILDING.md) - build, test, offline checks and CI/submodule dispatch
- [`OPEN-SOURCE.md`](OPEN-SOURCE.md) - open-source scope, third-party licenses and policy
- [`CONTRIBUTING.md`](CONTRIBUTING.md) - contribution workflow
- [`SECURITY.md`](SECURITY.md) - private vulnerability reporting

## License

Licensed under the Apache License, Version 2.0. See [`LICENSE`](LICENSE) and
[`NOTICE`](NOTICE).
