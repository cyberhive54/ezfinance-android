# Building EZfinance Open

## Prerequisites

- JDK 21 (Temurin recommended; Java 17+ works for the Gradle toolchain, but CI uses 21)
- Android SDK command-line tools
- Android SDK packages:
  - `platform-tools`
  - `platforms;android-37.1`
  - `build-tools;37.0.0` (and `build-tools;36.0.0` for AGP compatibility)
  - `ndk;28.2.13676358`
  - `cmake;3.22.1`
- Environment: `ANDROID_HOME` (or `ANDROID_SDK_ROOT`) pointing at the SDK

Example SDK install:

```bash
sdkmanager --licenses
sdkmanager --install \
  "platform-tools" \
  "platforms;android-37.1" \
  "build-tools;37.0.0" \
  "build-tools;36.0.0" \
  "ndk;28.2.13676358" \
  "cmake;3.22.1"
```

## Build and test

```bash
./gradlew :app-shared:testDebugUnitTest
./gradlew :app-oss:assembleDebug
```

The debug APK is written to:

```
app-oss/build/outputs/apk/debug/app-oss-debug.apk
```

The shared module compiles the optional local Munim AI runtime (`llama.cpp`, MIT) from a
pinned source archive during the first build, so the first native build can take several
minutes. The CMake job pool is capped at 4 compile jobs by default; override with
`-DEZ_NATIVE_JOBS=N` if your machine has more headroom.

## Offline guarantee checks

EZfinance Open must remain strictly offline and free of proprietary SDKs. CI enforces both
checks on every push and pull request:

```bash
# 1. No INTERNET permission in the built APK
"$ANDROID_HOME/build-tools/37.0.0/aapt2" dump permissions \
  app-oss/build/outputs/apk/debug/app-oss-debug.apk

# 2. No Firebase / Play Services / ML Kit / Play Billing / Supabase / Ktor / OkHttp
./gradlew :app-oss:dependencies --configuration debugRuntimeClasspath
```

CI fails if `android.permission.INTERNET` appears in the APK or if the runtime dependency
graph contains any forbidden proprietary/network artifact. The package must remain
`com.ezfinance.oss`.

## CI and private-repo dispatch

`.github/workflows/ci.yml` runs on pushes to `main`, pull requests and manual dispatch:

1. Installs JDK 21 and the Android SDK/NDK/CMake packages above.
2. Runs `:app-shared:testDebugUnitTest` and `:app-oss:assembleDebug`.
3. Runs the offline manifest and dependency guards.
4. Uploads the OSS debug APK as the `ezfinance-open-debug-apk` workflow artifact.
5. On pushes to `main`, dispatches `public-repo-updated` to the private
   `cyberhive54/ezfinance-android-pro` repository (when the
   `PRIVATE_REPO_DISPATCH_TOKEN` repository secret is configured).

`PRIVATE_REPO_DISPATCH_TOKEN` should be a fine-grained GitHub PAT with access to
`cyberhive54/ezfinance-android-pro` and `Contents: write` (or Actions/repository dispatch)
permission. Never commit tokens or signing material.

## Signing and releases

This repository does not publish signed EZfinance Open APKs. Local debug builds use the
standard Android debug keystore. Do not commit `*.jks`, `*.keystore`, `.env`,
`google-services.json` or APKs.
