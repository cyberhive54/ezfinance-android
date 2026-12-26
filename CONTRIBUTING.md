# Contributing to EZfinance Open

Thanks for helping improve EZfinance Open.

## Ground rules

- Shared UI/core code lives in this repository and must not depend on paid-only features,
  network services, accounts, Firebase, Google Play Services, ML Kit, Play Billing or other
  proprietary libraries.
- Feature access goes through the public contracts in `:premium:api`; the OSS
  implementations live in `:premium:oss`.
- Never commit secrets, `.env` values, keystores, `google-services.json`, signed APKs or
  local machine configuration.
- Keep changes focused and include tests for behavior changes.

## Development workflow

1. Fork or branch from `main`.
2. Make the change in the shared modules (UI changes should be made once here).
3. Run the shared tests and OSS build (`./gradlew :app-shared:testDebugUnitTest
   :app-oss:assembleDebug`) and the offline checks from [`BUILDING.md`](BUILDING.md).
4. Open a pull request describing the change and any UI screenshots for visual changes.

By contributing, you agree that your contributions are licensed under the Apache License,
Version 2.0.
