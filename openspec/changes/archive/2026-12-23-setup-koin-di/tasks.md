# Tasks

## 1. Koin wiring

- [x] 1.1 Invoke `android-project-architecture`, then create `nl.jaysh.ctracker.di.appModule` in `di/AppModule.kt` as an empty root `module { }`, ready for `includes(...)`; verify it compiles
- [x] 1.2 Add `CtrackerApplication` calling `startKoin { androidContext(this@CtrackerApplication); modules(appModule) }` and set `android:name=".CtrackerApplication"` in `AndroidManifest.xml`; verify `./gradlew :app:assembleDebug` succeeds
- [x] 1.3 Invoke `android-unit-test` and add `app/src/test/java/nl/jaysh/ctracker/di/KoinModulesTest.kt` from the skill's template, verifying `appModule` with only platform `extraTypes`; verify it passes with `./gradlew testDebugUnitTest`

## 2. Verification

- [x] 2.1 Use `android-cli` to install and launch the debug build on an emulator; verify the app starts without a crash, the placeholder greeting is shown, and logcat has no Koin errors
- [x] 2.2 Run `./gradlew build` from the repository root and verify it passes (compile, unit tests, lint) with no new warnings

## Workflow follow-up

- Work on GitHub issue #9 "Set up Koin dependency injection" following CLAUDE.md §6, and open its PR into `develop`.
- Archive the change with `openspec-archive-change` as the last commit of that PR, before opening it.
