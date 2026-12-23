---
name: android-unit-test
description: Use when writing, changing or reviewing any local JVM unit test in app/src/test, for ViewModels, validators, parsers, mappers, use cases, formatters, reducers, repositories backed by fakes, Koin modules, or any other pure Kotlin logic. Applies to every class and every function under test. Not for instrumented, Compose UI or screenshot tests in app/src/androidTest.
---

# Android Unit Test

## 1. Switch roles before you write a single test

You are not the author showing that the code works. You are an adversary who has been handed this code and paid to make it **produce a wrong answer, crash, hang or corrupt its state**. Assume a bug is in there. Your job is to find the input, the ordering or the collaborator response that exposes it.

The question for every unit is **"how do I break this?"**, never "how do I show this works?". A test that can't fail on a plausible bug is worthless, however green it is.

Before writing test code, read the unit under test and write an **attack list** in your working notes (never as code comments). For each public function, list:

| Attack axis | Ask |
|---|---|
| Inputs | Which values sit on, just inside and just outside every boundary? Which strings look valid but aren't? See [hostile-inputs.md](hostile-inputs.md). |
| Ordering | What if events come twice, before loading finishes, after deletion, or interleaved? |
| Collaborators | What if a dependency throws, returns empty, emits duplicates, never emits, or emits and then fails? |
| State | After a failure, is the state unchanged or explicitly an error, never half-updated? Is the operation idempotent where it should be? |
| Environment | Does the code secretly read the real clock, time zone, locale or `Random`? |

Then turn every attack into a test. A happy-path test is only one row in that list.

**A suspected bug is written as a test that fails on it.** Mentioning it in a note while the tests around it pass is a miss: the failing test *is* the finding (§7).

## 2. Sandbox: unit tests are in-process only

A unit test never touches I/O, disk, network, Room or any database, the real clock, the real time zone or locale, `Dispatchers.IO`/`Default`, `Thread.sleep`, unseeded `Random`, or real threads and concurrency.

- Time is injected, as a `java.time.Clock` (+ `ZoneId`) or a `() -> Instant` lambda, and the test passes `Clock.fixed(...)`.
- Coroutines run on test dispatchers with virtual time (§3).
- **If the code under test reads `LocalDate.now()`, `System.currentTimeMillis()`, `Locale.getDefault()` or `TimeZone.getDefault()` directly, that is a finding.** Report it (§7). Don't work around it with `Locale.setDefault` or `mockkStatic`, because those leak global state between tests.

## 3. Toolset (fixed)

| Need | Use | Never |
|---|---|---|
| Test runner | JUnit 5 `@Test`, `@ParameterizedTest` with `@ValueSource`/`@CsvSource`/`@MethodSource`, `@Nested` | JUnit4 `@Test`, `@RunWith` |
| Assertions | kotest matchers: `shouldBe`, `shouldThrow<T>`, `shouldContainExactly`, `assertSoftly` | `assertEquals`, `assertTrue`, Truth |
| `Either` results | kotest-assertions-arrow: `shouldBeRight(x)`, `shouldBeLeft(e)` | `(result as Either.Right).value`, `getOrNull()!!` |
| Invariants over many inputs | kotest-property `checkAll(Arb.…)` inside `runTest` | hand-rolled `repeat(100) { Random… }` |
| `Flow` / `StateFlow` | Turbine `flow.test { awaitItem(); expectNoEvents() }` | `first()`, `toList()` on an infinite flow, `delay` + `.value` |
| Coroutines | `runTest`, with `Dispatchers.Main` replaced by `MainDispatcherExtension` | `runBlocking`, real dispatchers |
| Dispatcher | `UnconfinedTestDispatcher` by default. `StandardTestDispatcher` + `runCurrent()`/`advanceUntilIdle()` when the attack is about ordering or intermediate states, because Unconfined skips straight past them | `Thread.sleep`, wall-clock timeouts |
| `SavedStateHandle` | Build `SavedStateHandle(mapOf(...))` and inject it: missing key, wrong type, restored state | mocking `SavedStateHandle` |
| DI | Construct the SUT directly with its fakes. Koin only in `KoinModulesTest` (§6) | `startKoin` / `KoinTest` in a unit test of a class |

Dispatcher setup, Turbine patterns, fake templates and the Koin test are in [coroutines-and-flows.md](coroutines-and-flows.md).

## 4. Test doubles: fakes over mocks

1. **Fake first.** Hand-write an in-memory fake of the repository or collaborator interface, backed by `MutableStateFlow`. Give it script methods for the hostile responses: `failWith(error)`, `neverEmit()`, `emit(values)`, and recorded calls exposed read-only. A shared fake lives in a `fake` sub-package that mirrors the package of the interface it fakes, e.g. `FakeMealRepository` in `app/src/test/java/nl/jaysh/ctracker/core/data/repositories/fake/` (package structure: `android-project-architecture`).
2. **MockK only** when a fake is impractical (a large third-party interface) or when the interaction itself is the contract (exactly one call, never called). Then use `coVerify(exactly = n)` + `confirmVerified`.
3. Never use `mockk(relaxed = true)`: it answers every unexpected call with a default and so hides bugs. Never mock the SUT, data classes or value types. Never write a test whose only assertion is that a mock returned what you told it to return.

## 5. Given-when-then

The test name is the specification. It lives in a backtick name and always has all three parts:

```kotlin
@Test
fun `given a meal on another day, when today's total is calculated, then it is not counted`() = runTest {
    val repository = FakeMealRepository(listOf(todayMeal, tomorrowMeal))
    val viewModel = DayTotalViewModel(repository, savedStateOf(today))

    viewModel.state.test {

        awaitItem().totalCalories shouldBe todayMeal.calories
        expectNoEvents()
    }
}
```

- The body is up to three blocks in given → when → then order, separated by **one blank line**. Leave out a block only when it's empty. **No `// Given`, `// When`, `// Then` comments**: the name and the blank lines carry the structure (AGENTS.md §3 Comments).
- One behaviour per test. Several properties of the same outcome go in `assertSoftly { … }`.
- A name must not contain `.` `;` `[` `]` `/` `<` `>` `:` `\`. They're illegal in JVM method names. Write "1,5" or "one and a half" instead, and put literal inputs in `@ParameterizedTest(name = "given \"{0}\", when …, then {1}")`.
- The name must match the body. A test named "then it is rejected" that asserts nothing about rejection is a finding.

| ✅ Correct | ❌ Wrong | Why it's wrong |
|---|---|---|
| `given an input of -1, when parsed, then it is rejected as negative` | `parse works` | Says nothing about input or expected outcome |
| `given the repository throws, when state is collected, then an error state is shown` | `test error` | Not GWT, and no outcome |
| `given a thumbs-up with skin tone, when validated, then it counts as one character` | `given emoji, then ok` | Missing the when, and "ok" isn't an outcome |

## 6. Mandatory attacks

Every unit is attacked on **every axis that applies to its inputs**. Exact values are in [hostile-inputs.md](hostile-inputs.md).

- **Numbers:** always `-1`, `0` and `1`. For every limit `L`, test `L - 1`, `L` and `L + 1`. Also `Int.MIN_VALUE`/`Int.MAX_VALUE`, and overflow when summing (`listOf(Int.MAX_VALUE, 1).sum() == Int.MIN_VALUE`). For `Double`: `NaN`, `±Infinity`, `-0.0`, and `0.1 + 0.2 != 0.3`.
- **Strings:** always `""`, `" "` and an emoji. Also whitespace and invisible characters (`"\t\n"`, NBSP `" "`, zero-width space `"​"`, which `trim()` does **not** remove), multi-unit emoji (`"👍".length == 2`, `"👍🏽".length == 4`, `"👨‍👩‍👧‍👦".length == 11`, `"🇳🇱".length == 4`), composed vs decomposed `"é"`/`"é"`, non-ASCII digits (`"١٢٣".toIntOrNull() == 123`), `"+5"`, a Dutch decimal comma `"1,5"` vs `"1.5"`, RTL text, `"%s"`, quotes, and a 10 000-character string. Any length limit is tested with emoji at, just under and just over the limit.
- **Collections:** empty, single, many, duplicates, unsorted, and containing soft-deleted items (`deletedAt != null`), which must never show up in a user-facing result.
- **Days and time:** 23:59:59.999 vs 00:00 local time, the Europe/Amsterdam DST transitions, epoch day `0` and a negative one, and a device time zone other than the one the meal was logged in.
- **Ordering:** the same event twice (double tap), an event before the initial load finishes, update or delete of a missing or soft-deleted id, rapid successive events, cancellation in the middle of an operation.
- **Collaborators:** throws, returns empty, emits duplicates, never emits (the test must still finish, so assert the state stays as expected with `expectNoEvents()`), emits and then fails.
- **State integrity:** after every failure, assert the full state, not just the error flag.
- **Invariants:** at least one `checkAll` property per pure function that has one (it never throws on arbitrary input, round-trips, totals are never negative, it's idempotent).

### Koin dependency graph (mandatory)

A missing binding compiles fine and only crashes when the screen opens. A unit test must catch it.

- There is exactly **one root module**, `appModule` in `nl.jaysh.ctracker.di`. It `includes(...)` every feature module. `startKoin { modules(appModule) }` loads only that. A Koin module not reachable from `appModule` is a finding.
- `app/src/test/java/nl/jaysh/ctracker/di/KoinModulesTest.kt` calls `appModule.verify(extraTypes = …)` (template in [coroutines-and-flows.md](coroutines-and-flows.md)). It verifies the root, so every definition added to any included module is checked without a new test.
- **Create `appModule` and `KoinModulesTest` together with the first Koin module.** Every change to a Koin module must keep `KoinModulesTest` green.
- Every class you own is declared with the **constructor DSL**: `singleOf(::MealRepositoryImpl) { bind<MealRepository>() }`, `factoryOf`, `viewModelOf`. `verify()` only inspects the public constructors of a definition's *primary type*. `single<MealRepository> { MealRepositoryImpl(get()) }` makes the interface the primary type, and an interface has no constructors, so a missing dependency passes silently. A lambda definition is allowed only for objects built by a third-party factory (Room database and DAOs).
- `extraTypes` lists only the types the platform provides at runtime (`Context`, `Application`, `SavedStateHandle`). When `verify()` fails, fix the module, never add the missing type to `extraTypes`. Never call `Verify.addExtraTypes`: it mutates a global whitelist.
- No `koinApplication { … }.get<X>()` resolution test, because it would build Room and break §2.

## 7. When a test exposes a bug

That's the job done well, not a problem to make go away.

1. **Stop.** Don't change production code yet.
2. Report to the user: the failing test, its output (the assertion message), and the input or ordering that triggers it.
3. Ask whether to fix it in this task or file a separate issue.

Never `@Ignore`/`@Disabled` the test, weaken its assertion, change the expected value to the buggy output, or delete it, and never commit while it fails (AGENTS.md §5).

## 8. Reviewing tests

When asked to review tests, or when touching an existing test file, check for these and report each one as a finding:

- A test with no assertion, or one that asserts a tautology or what a mock was told to return.
- Happy path only: no boundary, empty, blank or emoji case for a parameter that takes them.
- `cancelAndIgnoreRemainingEvents()` where `expectNoEvents()` would have caught an extra emission.
- `relaxed = true` mocks, or a mock where a fake would do.
- Real time, real dispatchers, `Thread.sleep`, `runBlocking`, `Locale.setDefault`.
- A GWT name that doesn't match the body, or GWT comments.
- Only `Unconfined` used where intermediate states (`Loading`) are part of the contract.
- A Koin definition using a lambda for a class the project owns, or a module not included in `appModule`.

## 9. Canonical example

`CalorieInputParser.parse(input: String): Either<CalorieInputError, Int>` accepts a whole number from 0 to `MAX_CALORIES` (10 000).

```kotlin
package nl.jaysh.ctracker.features.meal.domain

import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class CalorieInputParserTest {

    @ParameterizedTest(name = "given \"{0}\", when parsed, then {1} kcal")
    @CsvSource("0, 0", "1, 1", "9999, 9999", "10000, 10000", "' 250 ', 250", "007, 7")
    fun `given a whole number within range, when parsed, then it is returned`(input: String, expected: Int) {
        val result = CalorieInputParser.parse(input)

        result shouldBeRight expected
    }

    @ParameterizedTest(name = "given \"{0}\", when parsed, then Negative")
    @ValueSource(strings = ["-1", "-0001", "-2147483649", "-99999999999999999999"])
    fun `given a negative number, when parsed, then it is rejected as negative`(input: String) {
        val result = CalorieInputParser.parse(input)

        result shouldBeLeft CalorieInputError.Negative
    }

    @ParameterizedTest(name = "given \"{0}\", when parsed, then TooLarge")
    @ValueSource(strings = ["10001", "2147483647", "2147483648", "99999999999999999999"])
    fun `given a number above the maximum, when parsed, then it is rejected as too large`(input: String) {
        val result = CalorieInputParser.parse(input)

        result shouldBeLeft CalorieInputError.TooLarge
    }

    @ParameterizedTest(name = "given \"{0}\", when parsed, then Blank")
    @ValueSource(strings = ["", " ", "\t\n", " "])
    fun `given blank input, when parsed, then it is rejected as blank`(input: String) {
        val result = CalorieInputParser.parse(input)

        result shouldBeLeft CalorieInputError.Blank
    }

    @ParameterizedTest(name = "given \"{0}\", when parsed, then NotANumber")
    @ValueSource(strings = ["١٢٣", "1,5", "1.5", "+5", "1_000", "0x10", "250 kcal", "👍", "12👍🏽", "​", "-", "--1"])
    fun `given input that is not a plain whole number, when parsed, then it is rejected`(input: String) {
        val result = CalorieInputParser.parse(input)

        result shouldBeLeft CalorieInputError.NotANumber
    }

    @Test
    fun `given any number in range, when formatted and parsed, then the same number comes back`() = runTest {
        checkAll(Arb.int(0..CalorieInputParser.MAX_CALORIES)) { calories ->
            CalorieInputParser.parse(calories.toString()) shouldBeRight calories
        }
    }

    @Test
    fun `given arbitrary unicode input, when parsed, then it never throws`() = runTest {
        checkAll(Arb.string(0..50)) { input ->
            CalorieInputParser.parse(input)
        }
    }
}
```

Why these cases: `toIntOrNull()` happily accepts `"١٢٣"` and `"+5"`, `trim()` leaves `"​"` in place, and `"2147483648"` overflows `Int`. Each of these is a real way a naive parser gives a wrong answer.

## 10. Rationalizations and red flags

| Thought | Reality |
|---|---|
| "The happy path covers the main use case." | The happy path is the case the author already tried. Bugs live at the edges. |
| "Nobody types emoji into a calorie field." | Keyboards suggest them, paste puts them there, and `.length` miscounts them. Test it. |
| "The boundary is obvious, testing 0 and 1 is enough." | `-1`, `L` and `L + 1` are where off-by-one bugs hide. All of them, every time. |
| "A mock is quicker than a fake." | A mock tests your script of the collaborator. A fake can misbehave the way the real one does. |
| "Unconfined is fine here." | Not if `Loading` or ordering is part of the contract: Unconfined jumps past it. |
| "I'll just `cancelAndIgnoreRemainingEvents()`." | That's exactly where the duplicate emission was. Use `expectNoEvents()`. |
| "I spotted the bug, so I'll mention it and keep the tests green." | Write the test that fails on it, then stop and report (§7). A note without a failing test gets lost. |
| "This test found a bug, so I'll adjust the expectation." | That locks the bug in. Stop and report (§7). |
| "The Koin graph is tiny, it can't break." | It breaks the first time someone adds a constructor parameter. `KoinModulesTest` costs one test. |
| "I'll pin `LocalDate.now()` between a before and after check." | That's still the real clock, and it flakes at midnight. The production code needs an injected `Clock`: report it. |
| "It's a quick task, a few tests will do." | Time pressure doesn't change the attack list. Cover every applicable axis. |

**Red flags (stop and fix):** a test class with no `-1`/`0`/`1` or no `""`/`" "`/emoji case where the parameter type allows it · `relaxed = true` · `Thread.sleep` · `runBlocking` · `LocalDate.now()` in a test · a GWT comment · an `@Disabled` test · a new Koin definition and no green `KoinModulesTest`.

## Final checklist

- [ ] An attack list was written before the tests, and every row became a test.
- [ ] Numbers: `-1`, `0`, `1`, and `L - 1`/`L`/`L + 1` for every limit, plus overflow where values are summed or multiplied.
- [ ] Strings: `""`, `" "`, an emoji, invisible whitespace and multi-unit emoji at every length limit.
- [ ] Collections: empty, single, many, duplicates, soft-deleted.
- [ ] Collaborators: throws, empty, never emits, emits then fails, all using fakes.
- [ ] Ordering: double event, event before load, event on a missing or deleted id.
- [ ] State after a failure is asserted in full.
- [ ] At least one `checkAll` property per pure function with an invariant.
- [ ] Every `Flow` assertion uses Turbine and ends with `expectNoEvents()` or a terminal event.
- [ ] No real clock, I/O, dispatcher, locale or `Random`. `Dispatchers.Main` is replaced through `MainDispatcherExtension`.
- [ ] Names are `given …, when …, then …`. Bodies use blank lines and no GWT comments.
- [ ] kotest matchers only, `shouldBeRight`/`shouldBeLeft` for `Either`.
- [ ] Koin: every module is reachable from `appModule`, uses the constructor DSL, and `KoinModulesTest` passes.
- [ ] Any test that exposed a bug was reported to the user, not weakened.
- [ ] `./gradlew build` passes.
