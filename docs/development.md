# Development

Contributor setup and verification commands. For library usage, see the [README](../README.md).

## Browser runtime and locator tests

Edit the JavaScript sources in `kmpwright-core/src/browserRuntime`. Gradle embeds them in common Kotlin code through `embedBrowserRuntime`. No runtime resources need to be copied into an app. CI checks the JavaScript syntax with Node.

Add portable regression cases to `tests/browserContracts/LocatorContract.kt`. The same function runs in Chrome with both input modes, in Android instrumentation, and in the iOS app host. The test method is named `sharedLocatorContract` on each platform.

## Verify changes

```bash
# Build core/examples, run JVM tests and lint; also link iOS frameworks on macOS.
./scripts/ci-build.sh

# Android instrumentation: reuse each class's activity, fresh WebViews, visible test/count progress.
./scripts/run-android-tests.sh DEVICE_SERIAL

# iOS backend contracts and shared example framework (macOS only).
./gradlew :kmpwright-core:iosSimTest :kmpwright-example-shared:linkReleaseFrameworkIosSim
# Run the complete suite in an app host, including actual WKWebView documents.
./scripts/run-ios-webkit-tests.sh

# Website and compiled Kotlin browser contracts (desktop and mobile).
cd website
pnpm install --frozen-lockfile
pnpm build
pnpm exec playwright install chromium
pnpm test:e2e
cd ..

# Documentation and upstream comparison metadata.
./scripts/verify-documentation.sh
./scripts/verify-agent-browser-compatibility.sh
```

Real Chromium tests require `KMPWRIGHT_TEST_CHROME` to point to the browser executable
and FFmpeg on `PATH`. To include the React fixture:

```bash
./scripts/build-react-fixture.sh
export KMPWRIGHT_TEST_CHROME="/path/to/chrome"
export KMPWRIGHT_TEST_REACT_BUNDLE="$PWD/.upstream/react-fixture/app.bundle.js"
./gradlew :kmpwright-core:jvmTest
```

[Dependency versions](dependencies.md) and [release verification](releasing.md) describe the tested toolchain and
artifact checks.


## Example apps

Android requires JDK 17 and the Android SDK. iOS requires macOS and Xcode.

```bash
./gradlew :example-android:installDebug
./gradlew :kmpwright-example-shared:linkDebugFrameworkIosSim
open example-ios/KmpwrightExampleApp.xcodeproj
```

See the [iOS host guide](../example-ios/README.md) and [website development guide](../website/README.md).
