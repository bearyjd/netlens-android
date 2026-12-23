# Contributing to NetLens

<!-- AUTO-GENERATED from gradle.properties, build-logic/, and CLAUDE.md — regenerate with /update-docs. Hand-edit only the sections marked MANUAL. -->

## Prerequisites

- JDK 17
- Android SDK with compileSdk 35 (minSdk 29), plus NDK 27.1.12297006 and CMake 3.22.1 for `core:iperf`
- Android Studio Ladybug or later (recommended)

No `local.properties` setup is needed beyond `sdk.dir` — release signing is only required for release builds (see [RELEASING.md](RELEASING.md)).

## Build & Test Commands

| Command | Purpose |
|---------|---------|
| `./gradlew assembleFossDebug` | FOSS debug APK (no billing, Pro always on) |
| `./gradlew assembleGplayDebug` | Google Play debug APK (with billing) |
| `./gradlew testFossDebugUnitTest testGplayDebugUnitTest testDebugUnitTest` | All unit tests (what CI runs) |
| `./gradlew :feature:ping:testDebugUnitTest` | Tests for one feature/core module (unflavored) |
| `./gradlew :app:testFossDebugUnitTest` | Tests for `:app` (flavored — only `:app` has flavors) |

**All three test tasks, every time.** They cover disjoint source sets and dropping one silently skips tests rather than failing: `testFossDebugUnitTest` reaches `src/test` + `src/testFoss`, `testDebugUnitTest` reaches the unflavored library modules, and `testGplayDebugUnitTest` is the *only* one that reaches `src/testGplay` — where the billing tests live (`ITEM_ALREADY_OWNED`, purchase acknowledgement). Those were once written but never executed. the test step in `.github/workflows/ci.yml` carries the same warning; a two-task run looks green while proving nothing about gplay.

Test failures print the full exception and stack trace (`testLogging` in `AndroidLibraryConventionPlugin` and `app/build.gradle.kts`). If you only see a test name, you are on an older revision — nothing else in the build prints the cause, and reconstructing it means hand-parsing `build/test-results/**/TEST-*.xml`.

## Project Layout

Multi-module Gradle project: `app`, `feature:*`, `core:*`, `widget` and `baselineprofile`, with
convention plugins in `build-logic/`. **Feature modules must not depend on each other** —
shared code belongs in `core:*`. Consume the test-only core modules with `testImplementation`;
they never appear on a runtime classpath. See the [feature index](CODEMAPS/features.md),
[architecture maps](CODEMAPS/architecture.md), and [agent guide](../CLAUDE.md) for module and UI patterns.

## Testing Conventions

- JUnit 5 + Turbine + kotlinx-coroutines-test; test sources in `src/test/` per module.
- Prefer hand-written fakes over mocking frameworks.
- A ViewModel that wraps a final network or Android class takes plain functions or flows in an `internal` primary constructor, with an `@Inject` secondary constructor that builds the real ones, so tests pass lambdas and fakes instead (`PingSuggestionsViewModel` and its test, `DiagnosisViewModel`).
- CI rejects literal control and bidi characters in `.kt`, `.kts`, `.java`, `.xml` and `.yml` files (`.github/workflows/ci.yml`). Write them as `\uXXXX` escapes in test fixtures, for example `"Tel\u202E\nco"`.
- **Do not copy a fake into your own module.** Shared doubles live in `core:scan-testing` and `core:data-testing`; depend on them with `testImplementation(project(":core:scan-testing"))`. Every copy made so far drifted *weaker* than the original — `FakeOuiLookup` matched a whole MAC where the real database matches an OUI prefix, `FakeNetworkEventDao` accepted its filter arguments and ignored them, and two private `PortScanner` copies hardcoded `emptyFlow()` so they could not emit a result or raise an error. A double looser than production turns a red test green. The shared fakes have their own tests pinning that behaviour (`FakeOuiLookupTest`, `FakePortScannerTest`) — add one if you add a fake.
- HTTP-touching code uses Ktor `MockEngine` (see `HttpRequesterImplTest.kt`). To assert the SSRF guard use `SsrfRedirectProbe` from `core:network-testing` rather than hand-rolling a redirect engine — get the scheme wrong and Ktor's own https→http protection makes the test pass whether or not the guard exists.
- Composition smoke tests (Paparazzi, via `netlens.android.screenshot`) render a screen on the JVM and fail if it cannot compose — catching duplicate `LazyColumn` keys and measure/layout crashes. No golden images are recorded or committed. Only state-driven composables work, which is why screen-level `Content` functions are `internal` rather than `private`.
- CI picks up tests in any module with a `src/test` tree automatically — no workflow edits needed.
- Robolectric is **opt-in and deliberately scoped**: use it for real Room SQL and migrations
  (`core:data`), widget lifecycle, and Compose interactions that need Android windows or
  saved-instance state (for example `core:ui`, `app`, `feature:diagnosis`, `feature:lanscan`, `feature:wifi`). Keep pure logic behind
  testable seams and use Paparazzi for render-only smoke tests. Known shadow limits are recorded in
  [the roadmap archive](archive/agent-roadmap-2026-09-13.md).
- No instrumentation (`androidTest`) tests exist; anything needing a real device (live `WifiInfo` via `transportInfo`, `SignalStrength` dbm extraction) is flagged in the roadmap rather than faked.

## Code Style

- User-facing strings go in each module's `res/values/strings.xml`, never hardcoded in composables.
- UI state updates via `MutableStateFlow.update { it.copy(...) }` — no mutation.
- Typography: Inter for UI text, JetBrains Mono for technical data (IPs, ports, MACs).

## Submitting Changes

<!-- MANUAL -->
1. Branch from `master`, keep commits atomic with conventional-commit messages (`feat:`, `fix:`, `refactor:`, `docs:`, `test:`, `chore:`).
2. Run the full test task above and make sure `assembleFossDebug` builds.
3. Update `CHANGELOG.md` under an Unreleased/next-version heading for user-visible changes.
4. Open a PR against `master`; CI must be green before review.
