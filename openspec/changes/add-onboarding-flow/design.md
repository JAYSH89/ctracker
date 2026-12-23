# Design

## Context

See proposal.md for motivation and scope, and specs/onboarding/spec.md for the behavior.

The app is a fresh template. `MainActivity` renders a placeholder `Greeting`. The empty package `features/onboarding` already exists, and there's no navigation. This change builds on `setup-koin-di`, which must be merged first: it provides `CtrackerApplication`, an empty root `appModule` and `KoinModulesTest`. Koin and its Compose ViewModel artifacts are in the catalog, but `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose` and `kotlinx-collections-immutable` are not.

This is the first screen built with the `android-screen-ui` skill and the first change to add Koin definitions.

## Goals / Non-Goals

**Goals:**
- A single onboarding screen whose ViewModel state is the only source of truth for answers and the current step.
- Input parsing and validation in pure, Android-free functions that unit tests can cover exhaustively, including boundary and hostile input.
- Value types for the collected answers that a later persistence and BMR/TDEE change can reuse without reshaping them.

**Non-Goals:**
- Surviving process death (no `SavedStateHandle`). This comes with persistence.
- Compose UI or screenshot tests. Coverage in this change is local unit tests plus previews.
- Localized strings beyond what string resources give for free. All user-facing text goes in `strings.xml`, with no translations added.

## Decisions

### Package layout

The layout follows the `android-project-architecture` skill.

```
nl.jaysh.ctracker
  di/AppModule.kt                  (from setup-koin-di) now includes(coreModule, onboardingModule)
  di/CoreModule.kt                 coreModule = module { single { Clock.systemDefaultZone() } }
  features/onboarding/
    di/OnboardingModule.kt         onboardingModule = module { viewModelOf(::OnboardingViewModel) }
    domain/model/                  Sex, ActivityLevel, Height, Weight
    presentation/
      OnboardingScreen.kt          OnboardingScreen + private OnboardingScreenContent + previews
      OnboardingViewModel.kt       ViewModel, OnboardingScreenState, OnboardingScreenEvent
      OnboardingStep.kt            enum of the six steps
      input/                       height/weight text filters and parsers, birthday validation
      pages/                       one stateless composable per step
```

The answer models live in the feature's `domain` package because only onboarding uses them for now. When the persistence or BMR/TDEE change starts using them from a repository or another feature, they move to `core.shared.domain`.

Each page composable receives only the slice of state it shows and an `onEvent` lambda, so `OnboardingScreenContent` keeps the skill's single-state, single-`onEvent` signature.

There's no Effect type, because nothing in this change navigates or shows a one-time message. Per the skill, no empty placeholder is added.

### The ViewModel owns the step, and the pager follows it

`OnboardingScreenState.currentStep: OnboardingStep` is the source of truth. The `HorizontalPager` uses `userScrollEnabled = false`, and a `LaunchedEffect(state.currentStep)` calls `pagerState.animateScrollToPage(step.ordinal)`. The pager never writes back.

Alternative considered: let the pager own the page and mirror `pagerState.currentPage` into the ViewModel. Rejected, because swiping could skip validation, and two sources of truth have to be kept in sync.

`BackHandler(enabled = state.currentStep != OnboardingStep.Sex)` sends `OnBackPress`. On the first step it's disabled, so the system default applies (the spec's "back on the first step" scenario).

### Validity is derived, not stored

The state stores raw inputs (`sex: Sex?`, `birthDate: LocalDate?`, `heightText: String`, `weightText: String`, `activityLevel: ActivityLevel?`). Whether Next is enabled is a computed property on the state (`isCurrentStepValid`), derived from those inputs and `today`. Storing a separate `isValid` flag would let it drift from the inputs.

`today: LocalDate` lives in the state. The ViewModel fills it from an injected `java.time.Clock`, and it's used for both the age check and the picker's selectable range. Tests pass a fixed clock, because the `android-unit-test` skill forbids `LocalDate.now()` in tests. The `Clock` is provided as `single { Clock.systemDefaultZone() }` in a small `coreModule`, so the Koin graph test covers it. A lambda definition is allowed here because the JDK factory builds the object, which is the exception the `android-unit-test` skill allows.

### Text inputs: reject an edit, don't sanitize it

Height and weight changes go through a pure filter: `(previous: String, proposed: String) -> String`. It returns `proposed` when it matches the allowed shape, and `previous` otherwise.

```
height: ^\d{0,3}$
weight: ^\d{0,3}([.,]\d?)?$     ("72," is allowed while typing, but not valid yet)
```

Rejecting the whole edit is more predictable than stripping characters. Stripping turns a pasted `1.80` into `180`, which silently changes the meaning. The digit caps also rule out integer overflow on pasted input.

Parsing to a value is a separate pure step: `parseHeight(text): Height?` and `parseWeight(text): Weight?`. Each returns `null` when the text is empty, incomplete or out of range. Parsing uses explicit digit handling (normalize `,` to `.` and then do integer arithmetic), never `toDouble()` or locale-dependent `NumberFormat`.

Alternative considered: Arrow `Either<InputError, Weight>` for parsing. Not needed yet, because the UI only distinguishes valid from invalid and shows no per-error messages. Switching from nullable to `Either` is cheap if error messages are added later.

### Value types for answers

```kotlin
@JvmInline value class Height(val centimeters: Int)   // 100..250
@JvmInline value class Weight(val grams: Int)         // 30_000..300_000, 72.5 kg -> 72_500
enum class Sex { Male, Female }
enum class ActivityLevel { Sedentary, LightlyActive, ModeratelyActive, VeryActive, ExtremelyActive }
```

Weight is stored as whole grams rather than a `Double`, which avoids rounding drift and leaves room for other units later. The summary formats grams back to one decimal (`72_500 -> "72.5"`) without floating point.

The enums carry no multipliers or storage codes. Those belong to the later calculation and persistence changes. Labels and descriptions are string resources, mapped in the UI layer.

### Birthday picker

The Material 3 `DatePicker` (in a `DatePickerDialog`) reports the selection as UTC-midnight epoch millis. The conversion is `Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()`, and the reverse uses UTC as well. Using the device zone would shift the date by one day west of UTC.

- `initialDisplayedMonthMillis` is set to `today - 30 years` when nothing is picked, and to the picked date otherwise.
- `selectableDates` limits the picker to the 18..100 age window computed from `today`, so it agrees with the validation function.
- The age check uses `Period.between(birthDate, today).years in 18..100`, as one pure function shared by validation and `selectableDates`.

### Summary editing

`OnSummaryItemClick(step: OnboardingStep)` sets `currentStep` to that step. After an edit, Next continues through the following steps back to the summary. Every answer is still filled in, so this only costs a few taps, and it avoids a separate "return to summary" mode.

### Finish

`OnFinishClick` is dispatched by the button and handled by `private fun onFinishClick() = Unit`. The UI stays as dumb as the skill requires, and the later persistence change only fills in this handler.

### Collections in state

The only collections in state are the ordered list of activity levels and the summary rows. They use `kotlinx.collections.immutable` (`ImmutableList`), which is added to the version catalog, as CLAUDE.md requires.

## Risks / Trade-offs

- [Answers are lost on process death] → Accepted for this change. `SavedStateHandle` or persistence comes later, and the proposal lists this as out of scope.
- [The Finish button looks broken to a tester] → Expected and specified. The later change wires it up.
- [`72,` is shown but Next is disabled, which can feel surprising] → It's the natural intermediate state while typing. The user either types a digit or deletes the separator.
- [The age window uses the device's local "today", so near midnight it can be off by a day in another zone] → Negligible for an 18..100 window, and consistent with how the user perceives their own date.
- [An unconditional `OnboardingScreen` in `MainActivity` shows onboarding on every launch] → Intended until the navigation/start-destination change.
- [This change can't merge before `setup-koin-di`] → Branch off `develop` only after that PR is merged, rather than stacking branches.

## Migration Plan

None. No data is stored, so there's nothing to migrate or roll back beyond reverting the change.
