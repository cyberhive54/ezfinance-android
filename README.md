# EZfinance Open

EZfinance Open is the open-source, strictly offline edition of EZfinance — a local-first
personal finance app for Android.

- **License:** Apache License 2.0 — see [`LICENSE`](LICENSE) and [`NOTICE`](NOTICE)
- **Copyright:** 2026 EZfinance
- **Package:** `com.ezfinance.oss`
- **Status:** Phase 0 scaffold (shared modules and `:app-oss` source land in Phase 1)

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
  Google Play Services/Workers calls.
- **No proprietary libraries:** ML Kit OCR is replaced by an open-source OCR engine.
- **No paywalls or billing:** Free-tier limits stay, and hitting a limit shows a
  “Get EZfinance Pro” prompt with external links.
- **No admin/control data:** admin credentials, license keys, configs and server metadata
  live in the private repo's Cloudflare Workers D1 control plane.

## Where to get EZfinance Pro

- **Google Play:** https://play.google.com/store/apps/details?id=com.ezfinance.app
- **Direct APK releases:** https://github.com/cyberhive54/Ezfinance-android-releases

EZfinance Pro includes everything in EZfinance Open plus online/cloud features and Pro
functionality. Its source is not part of this repository.

## Planned module layout (Phase 1+)

```
app-oss/          # EZfinance Open app (com.ezfinance.oss, no INTERNET permission)
core/             # shared models, local database/datastore, designsystem, common, OCR API
feature/          # shared UI + local domain features
premium-api/      # public capability/entitlement/upgrade contracts
premium-oss/      # OSS implementations (Free caps, Get Pro prompt, no network)
app-shared/       # shared Compose shell, navigation slots, theme
```

## Building

Prerequisites: JDK 17+ (JDK 21 recommended), Android SDK platform 37.1, compatible
build-tools/NDK as declared by the modules (added in Phase 1).

```bash
./gradlew :app-oss:assembleDebug
./gradlew :app-oss:testDebugUnitTest
```

*(Build tasks become available once the Phase 1 modules are added.)*

## License

Licensed under the Apache License, Version 2.0. See [`LICENSE`](LICENSE) and
[`NOTICE`](NOTICE). Third-party notices will be added as dependencies are introduced.
