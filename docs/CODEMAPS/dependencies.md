# Dependencies

## Key Libraries

| Concern | Library |
|---------|---------|
| UI and navigation | Jetpack Compose, Material 3, Navigation Compose |
| DI and lifecycle | Hilt, AndroidX Lifecycle, Kotlin Coroutines |
| Local storage | Room, Preferences DataStore |
| HTTP | Ktor, with CIO for most tools and OkHttp for Speed Test |
| DNS | dnsjava for DNS Lookup; Android's resolver for Connection Diagnosis |
| Widget and scheduled work | Glance, WorkManager |
| Serialization | kotlinx.serialization |
| Billing | billing-ktx (gplay only) |

## Build Toolchain

Use the [version catalog](../../gradle/libs.versions.toml) for dependency and plugin pins, the
[wrapper properties](../../gradle/wrapper/gradle-wrapper.properties) for Gradle, and the
[convention plugins](../../build-logic/convention/src/main/kotlin/) for SDK/JVM targets.

## Test Dependencies

| Library | Purpose |
|---------|---------|
| JUnit 5 | Test framework |
| Turbine | Flow/StateFlow testing |
| kotlinx-coroutines-test | TestDispatcher, runTest |
| Ktor MockEngine | HTTP client mocking |
| Robolectric | JVM tests for real SQLite, widget lifecycle, and Compose interaction and restoration |
| work-testing | WorkManager enqueue assertions (`widget`) |
| Paparazzi | Composition smoke tests, no golden images |

## Convention Plugins (build-logic/)

| ID | What it configures |
|----|-------------------|
| `netlens.android.application` | AGP app, Kotlin, SDK/JVM targets |
| `netlens.android.library` | AGP library, same SDK/Java targets |
| `netlens.android.compose` | Compose compiler plugin + BOM + Material3 + icons + tooling |
| `netlens.hilt` | Hilt plugin + KSP + hilt-android + hilt-compiler |
| `netlens.android.feature` | library + compose + hilt + lifecycle + nav + core:billing + core:ui |
| `netlens.android.screenshot` | Paparazzi + JUnit4 vintage engine — composition smoke tests, no golden images |
| `netlens.android.robolectric` | Robolectric + JUnit4 vintage engine — opt-in for framework-bound tests |

## CI

GitHub Actions: `.github/workflows/ci.yml`
- Builds `foss` flavor (`assembleFossDebug`)
- Tests: `testFossDebugUnitTest testGplayDebugUnitTest testDebugUnitTest` — all three; they cover disjoint source sets, and only the gplay task reaches `src/testGplay` (the billing tests). Between them, every module with a `src/test` tree.

Release: `.github/workflows/release.yml` — decodes keystore from `RELEASE_KEYSTORE_BASE64` secret, verifies tag matches `gradle.properties` version, signs `assembleRelease`/`bundleRelease`.
