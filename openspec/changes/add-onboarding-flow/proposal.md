# Proposal

## Why

ctracker will calculate a user's Basal Metabolic Rate (BMR) and Total Daily Energy Expenditure (TDEE) with the Mifflin–St Jeor equation. That calculation needs the user's sex, age, height, weight and activity level, and today the app has no way to collect any of them. This change adds a first onboarding flow that asks for those values one question at a time and shows them on a summary page. Later changes add persistence, the calculation and navigation.

## What Changes

- Add an onboarding screen in `nl.jaysh.ctracker.features.onboarding`, built on a Compose `HorizontalPager` with one question per page:
  1. Sex (Male / Female)
  2. Birthday (date picker, ages 18 to 100)
  3. Height in whole centimeters (100 to 250 cm)
  4. Weight in kilograms with at most one decimal (30.0 to 300.0 kg, accepting `,` or `.` as the decimal separator)
  5. Activity level (five levels, from sedentary to extremely active, each with a description)
  6. Summary of all answers
- The ViewModel owns the current step. The user can't swipe between pages. "Next" is enabled only when the current answer is valid, and system back returns to the previous step.
- Each question page shows a "Step x of 5" progress indicator.
- The summary page lists every answer. Tapping an answer returns to that question. It also shows a Finish button that has no behavior yet.
- Answers are held only in the ViewModel state.
- `MainActivity` shows the onboarding screen in place of the placeholder greeting.

### Out of scope

- Persisting the answers (no Room entity, DAO, repository or `UserProfile`)
- Calculating BMR or TDEE, including activity multipliers
- Navigation after Finish, Navigation 3 setup, and deciding the start destination
- Weight history
- Keeping answers across process death

## Capabilities

### New Capabilities
- `onboarding`: the first-run flow that collects the personal data needed for energy expenditure calculations, one question at a time, ending in a summary of the answers.

### Modified Capabilities

None.

## Impact

- New package `nl.jaysh.ctracker.features.onboarding`, laid out per the `android-project-architecture` skill: `presentation` (screen, pages, ViewModel, input validation), `domain.model` (`Sex`, `ActivityLevel`, `Height`, `Weight`) and `di` (`onboardingModule`).
- `MainActivity` is changed to host `OnboardingScreen`.
- Requires `setup-koin-di` to be merged first. That change provides `CtrackerApplication`, the root `appModule` and `KoinModulesTest`. This change adds `onboardingModule` (the ViewModel) and `coreModule` (a `Clock`) to `appModule` and keeps `KoinModulesTest` green.
- The version catalog may gain `kotlinx-collections-immutable` and `androidx-lifecycle-viewmodel-compose`/`lifecycle-runtime-compose` if they aren't already available.
- No database, network or manifest changes.
