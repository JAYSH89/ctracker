# Tasks

## 1. Dependencies and core module

- [ ] 1.1 Confirm `setup-koin-di` is merged into `develop` (`CtrackerApplication`, `appModule` and `KoinModulesTest` exist on the branch); verify by locating those files
- [ ] 1.2 Add `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose` and `kotlinx-collections-immutable` to `gradle/libs.versions.toml` and reference them via `libs.*` in `app/build.gradle.kts`; verify `./gradlew :app:compileDebugKotlin` succeeds
- [ ] 1.3 Add `di/CoreModule.kt` with `coreModule` providing `single { Clock.systemDefaultZone() }` and include it in `appModule`; verify `KoinModulesTest` passes

## 2. Answer models and input handling

- [ ] 2.1 Invoke `android-project-architecture`, then add `Sex`, `ActivityLevel`, `Height` (cm) and `Weight` (grams) in `features/onboarding/domain/model`, plus `OnboardingStep` (Sex, Birthday, Height, Weight, ActivityLevel, Summary) in `features/onboarding/presentation`; verify the code compiles warning-free
- [ ] 2.2 In `features/onboarding/presentation/input`, implement the height text filter (`^\d{0,3}$`, rejects the edit otherwise) and `parseHeight` (100..250 or null), with unit tests covering `99`/`100`/`250`/`251`, empty, `0`, leading zeros, `18.`, `-18`, whitespace, letters, emoji and a pasted `99999999999`; verify the tests pass
- [ ] 2.3 Implement the weight text filter (`^\d{0,3}([.,]\d?)?$`) and `parseWeight` to grams without floating point (30_000..300_000 or null), with unit tests covering `72.5` and `72,5`, `72`, `72,`, `29.9`/`30.0`/`300.0`/`300.1`, a second decimal, `72..`, `.72`, `-72`, whitespace, emoji and a pasted `99999999999`, plus a property test that every accepted value of the form `d{1,3}[.,]d` round-trips to the expected grams; verify the tests pass
- [ ] 2.4 Implement grams-to-display formatting (`72_500 -> "72.5"`, `30_000 -> "30.0"`) with unit tests at both range boundaries; verify the tests pass
- [ ] 2.5 Implement the birthday age check `(birthDate, today) -> Boolean` for ages 18..100 and the UTC millis <-> `LocalDate` conversion, with unit tests using today = 2026-12-23 for `2008-12-23` valid, `2008-12-24` invalid, `1925-12-24` valid, `1925-12-23` invalid, a 29 February birthday in a non-leap year, and a round-trip of UTC-midnight millis for a date such as 1990-06-15; verify the tests pass

## 3. Onboarding ViewModel

- [ ] 3.1 Invoke `android-project-architecture` and `android-screen-ui`, then create `features/onboarding/presentation/OnboardingViewModel.kt` (ViewModel, `OnboardingScreenState`, `OnboardingScreenEvent`, no Effect) with an injected `Clock`, raw answer fields, `currentStep`, derived `isCurrentStepValid`, and one private handler per event (`OnSexSelect`, `OnBirthDateSelect`, `OnHeightTextChange`, `OnWeightTextChange`, `OnActivityLevelSelect`, `OnNextClick`, `OnBackPress`, `OnSummaryItemClick`, `OnFinishClick`); verify it compiles
- [ ] 3.2 Register `viewModelOf(::OnboardingViewModel)` in `onboardingModule` in `features/onboarding/di/OnboardingModule.kt` and include it in `appModule`; verify `KoinModulesTest` passes
- [ ] 3.3 Invoke `android-unit-test` and write ViewModel tests with a fixed `Clock` and Turbine covering: start at Sex with no answers; Next disabled without a valid answer and ignored if dispatched anyway; step order through to Summary; back keeps answers; back on the first step is a no-op; rejected height/weight edits keep the previous text; summary item click jumps to that step with answers intact; Finish changes nothing; verify `./gradlew testDebugUnitTest` passes

## 4. Onboarding UI

- [ ] 4.1 Create stateless page composables in `features/onboarding/presentation/pages` for sex, birthday (DatePickerDialog with UTC conversion, `initialDisplayedMonthMillis` 30 years back, `selectableDates` from the age check), height (`KeyboardType.Number`), weight (`KeyboardType.Decimal`), activity level (five options with descriptions) and summary (tappable answer rows plus Finish); all text in `strings.xml`; verify with `@PreviewLightDark` previews of each page
- [ ] 4.2 Create `features/onboarding/presentation/OnboardingScreen.kt` with the public `OnboardingScreen` (collects state) and private `OnboardingScreenContent` hosting a `HorizontalPager` (`userScrollEnabled = false`, `LaunchedEffect(currentStep)` scrolling), the "Step x of 5" indicator on question steps, Next, and `BackHandler` disabled on the first step; add a `OnboardingScreenStatePreviewProvider` with one state per step plus invalid-input and fully-filled-summary states; verify the previews render in light and dark mode
- [ ] 4.3 Replace the `Greeting` in `MainActivity` with `OnboardingScreen`, handling insets per `android-skills:edge-to-edge`; verify on an emulator with `android-cli` that every step from the spec works, including rotation on the weight step and back on the first step

## 5. Verification

- [ ] 5.1 Run `./gradlew build` from the repository root and verify it passes (compile, unit tests, lint) with no new warnings

## Workflow follow-up

- Work on GitHub issue #10 "Add onboarding flow" following CLAUDE.md §6, branching off `develop` only after the `setup-koin-di` PR (#9) is merged, and open its PR into `develop`.
- Archive the change with `openspec-archive-change` as the last commit of that PR, before opening it.
