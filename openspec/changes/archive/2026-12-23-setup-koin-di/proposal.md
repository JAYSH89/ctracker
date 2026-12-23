# Proposal

## Why

Koin is declared in the version catalog but never started, so no class can be injected yet. The onboarding flow (`add-onboarding-flow`) is the first feature that needs a ViewModel from Koin. Landing the DI wiring first, as its own small PR, keeps the onboarding PR about onboarding, and gives every later feature one root module and one graph test to plug into.

## What Changes

- Add `CtrackerApplication` that starts Koin with the Android context and loads only the root `appModule`, and register it in `AndroidManifest.xml`.
- Add `nl.jaysh.ctracker.di.appModule` as the single root Koin module. It has no definitions yet. Later changes add `core.data.di.dataModule` and each feature's `features.<feature>.di` module to its `includes(...)`. It lives in the root `di` package next to `CtrackerApplication`, not in `core`, because `core` never imports a feature (`android-project-architecture`).
- Add `KoinModulesTest`, which verifies the `appModule` graph, so a missing binding in any future module fails the unit tests instead of crashing at runtime.
- The app still launches and shows the existing placeholder greeting. There's no user-visible change.

### Out of scope

- Any feature module, ViewModel or definition, including the `Clock` the onboarding change provides
- Koin annotations/KSP code generation
- Compose or lifecycle dependencies that only the first screen needs

## Capabilities

### New Capabilities

None. This is infrastructure with no behavior to specify, so the change sets `skip_specs: true`.

### Modified Capabilities

None.

## Impact

- New: `app/src/main/java/nl/jaysh/ctracker/CtrackerApplication.kt`, `app/src/main/java/nl/jaysh/ctracker/di/AppModule.kt`, `app/src/test/java/nl/jaysh/ctracker/di/KoinModulesTest.kt`.
- Changed: `app/src/main/AndroidManifest.xml` (`android:name` on `<application>`).
- No new dependencies: `koin-android`, `koin-test` and `koin-test-junit5` are already declared.
- Prerequisite for `add-onboarding-flow`.
