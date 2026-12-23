# Coroutines, Flows, fakes and Koin

Every snippet here was compiled and run against the project's versions (kotlinx-coroutines-test 1.11, Turbine 1.2, JUnit 5.14, Koin 4.2). Adapt the names to the real types.

## MainDispatcherExtension

Create `app/src/test/java/nl/jaysh/ctracker/testing/MainDispatcherExtension.kt` the first time a test needs `Dispatchers.Main` (any ViewModel that uses `viewModelScope`):

```kotlin
package nl.jaysh.ctracker.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.extension.AfterEachCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext

class MainDispatcherExtension(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : BeforeEachCallback, AfterEachCallback {
    override fun beforeEach(context: ExtensionContext) = Dispatchers.setMain(dispatcher)
    override fun afterEach(context: ExtensionContext) = Dispatchers.resetMain()
}
```

Register it on the test class. `runTest { }` picks up the scheduler of the test `Main` dispatcher, so virtual time is shared:

```kotlin
@JvmField
@RegisterExtension
val mainDispatcher = MainDispatcherExtension()
```

### Unconfined vs Standard

With `UnconfinedTestDispatcher`, `stateIn` starts collecting immediately, so the **first item Turbine sees is already the loaded state**. `Loading` is never observed. That's fine for most assertions about the final state, and wrong whenever intermediate states or ordering are the thing under attack.

Put those tests in a separate test class with a `StandardTestDispatcher`. Don't use a `@Nested` class, because an outer extension also runs for nested tests:

```kotlin
class MealsViewModelOrderingTest {

    @JvmField
    @RegisterExtension
    val mainDispatcher = MainDispatcherExtension(StandardTestDispatcher())

    @Test
    fun `given meals, when state is collected, then loading is emitted before content`() = runTest {
        val repository = FakeMealRepository(listOf(breakfast))

        MealsViewModel(repository, savedStateOf(today)).state.test {

            awaitItem() shouldBe MealsScreenState.Loading
            awaitItem() shouldBe MealsScreenState.Content(listOf(breakfast))
            expectNoEvents()
        }
    }
}
```

With `StandardTestDispatcher`, nothing launched runs until the test yields, through `awaitItem()`, `runCurrent()` or `advanceUntilIdle()`. Use `runCurrent()` to make one step happen at a time, and `advanceTimeBy(ms)` for debounce and timeouts.

## Fake repository template

The fake behaves like the real repository's **contract** (it filters by day and hides soft-deleted rows), and it can be scripted to misbehave. Its state is private, and what it recorded is exposed read-only.

```kotlin
package nl.jaysh.ctracker.core.data.repositories.fake

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import nl.jaysh.ctracker.core.data.repositories.MealRepository
import nl.jaysh.ctracker.core.shared.domain.Meal

class FakeMealRepository(initial: List<Meal> = emptyList()) : MealRepository {
    private val meals = MutableStateFlow(initial)
    private val observeFailure = MutableStateFlow<Throwable?>(null)
    private val deleteFailure = MutableStateFlow<Throwable?>(null)
    private val silent = MutableStateFlow(false)
    private val deleteCalls = MutableStateFlow<List<String>>(emptyList())

    val deletedIds: List<String> get() = deleteCalls.value

    fun emit(newMeals: List<Meal>) = meals.update { newMeals }
    fun failObserveWith(error: Throwable) = observeFailure.update { error }
    fun failDeleteWith(error: Throwable) = deleteFailure.update { error }
    fun neverEmit() = silent.update { true }

    override fun observeMeals(epochDay: Long): Flow<List<Meal>> =
        if (silent.value) flow { awaitCancellation() }
        else meals
            .onStart { observeFailure.value?.let { throw it } }
            .map { all -> all.filter { it.epochDay == epochDay && it.deletedAt == null } }

    override suspend fun deleteMeal(id: String) {
        deleteFailure.value?.let { throw it }
        deleteCalls.update { it + id }
        meals.update { all -> all.map { if (it.id == id) it.copy(deletedAt = 1L) else it } }
    }
}
```

When the unit under test must itself guard against a bad collaborator (for example, a ViewModel that must never count soft-deleted meals even if the repository leaks them), add a script method that breaks the contract on purpose, such as `leakDeletedRows()`, and attack with it.

## ViewModel test template

```kotlin
class MealsViewModelTest {

    @JvmField
    @RegisterExtension
    val mainDispatcher = MainDispatcherExtension()

    private val today = 20_000L
    private val breakfast = Meal(id = "a", name = "Oats", calories = 350, epochDay = today)

    private fun viewModel(
        repository: MealRepository,
        handle: SavedStateHandle = SavedStateHandle(mapOf("epochDay" to today)),
    ) = MealsViewModel(repository, handle)

    @Test
    fun `given the repository fails, when state is collected, then an error state is shown`() = runTest {
        val repository = FakeMealRepository().apply { failObserveWith(IOException("disk")) }

        viewModel(repository).state.test {

            awaitItem() shouldBe MealsScreenState.Error
            expectNoEvents()
        }
    }

    @Test
    fun `given the repository never emits, when state is collected, then it stays loading`() = runTest {
        val repository = FakeMealRepository().apply { neverEmit() }

        viewModel(repository).state.test {

            awaitItem() shouldBe MealsScreenState.Loading
            expectNoEvents()
        }
    }

    @Test
    fun `given no epochDay in the saved state, when the view model is created, then it fails fast`() {
        val handle = SavedStateHandle()

        shouldThrow<IllegalStateException> { viewModel(FakeMealRepository(), handle) }
    }

    @Test
    fun `given delete fails, when delete is clicked, then the meal stays and an error is flagged`() = runTest {
        val repository = FakeMealRepository(listOf(breakfast)).apply { failDeleteWith(IOException("disk")) }
        val viewModel = viewModel(repository)

        viewModel.state.test {
            awaitItem() shouldBe MealsScreenState.Content(listOf(breakfast))
            viewModel.onEvent(MealsScreenEvent.OnDeleteMealClick(breakfast.id))

            expectNoEvents()
        }
        viewModel.deleteError.value shouldBe true
    }
}
```

### SavedStateHandle attacks

- The key is missing: `SavedStateHandle()`.
- The type is wrong: `SavedStateHandle(mapOf("epochDay" to 20_000))`, an `Int` where a `Long` is read. Generics are erased, so this doesn't reliably throw where it's read. Assert what the ViewModel actually does: crash, fall back, or silently carry a wrong value.
- Restored after process death: a handle holding what the ViewModel wrote earlier must give the same screen, even if the injected clock has moved past midnight.

### Turbine rules

- `awaitItem()` for every expected emission, in order. Then `expectNoEvents()`, or `awaitComplete()`/`awaitError()` for finite flows.
- For one-time effects (`Channel` + `receiveAsFlow()`), test `viewModel.effects` with Turbine as well, and check that an effect is emitted **once**, not once per collector or per recomposition.
- `cancelAndIgnoreRemainingEvents()` is allowed only when more emissions are expected by design and are irrelevant to the test. Say why in the test name, for example `then the first emission is content`.
- Collect several flows at once with `turbineScope { val s = state.testIn(this); val e = effects.testIn(this) … }`.

## KoinModulesTest template

Create it together with the first Koin module, at `app/src/test/java/nl/jaysh/ctracker/di/KoinModulesTest.kt`:

```kotlin
package nl.jaysh.ctracker.di

import android.app.Application
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import org.junit.jupiter.api.Test
import org.koin.test.verify.verify

class KoinModulesTest {

    @Test
    fun `given the app module, when its graph is verified, then every constructor dependency has a definition`() {
        appModule.verify(extraTypes = listOf(Context::class, Application::class, SavedStateHandle::class))
    }
}
```

`verify()` throws `MissingKoinDefinitionException` (or `CircularInjectionException`) and names the definition and the missing parameter. It walks `includes(...)`, so verifying `appModule` covers every feature module.

### What `verify()` can and can't see

It checks the **public constructors of each definition's primary type**, the type the definition is declared as, not the object the lambda builds. Checked against Koin 4.2.2:

| ✅ Seen by `verify()` | ❌ Passes even though a dependency is missing |
|---|---|
| `singleOf(::MealRepositoryImpl) { bind<MealRepository>() }` | `single<MealRepository> { MealRepositoryImpl(get()) }`: the primary type is the interface, which has no constructors |
| `viewModelOf(::MealsViewModel)` | `factory<BaseFormatter> { CalorieFormatter(get()) }`: the primary type is the supertype, so its constructor is checked instead |

A lambda typed as the concrete class (`viewModel { MealsViewModel(get(), get()) }`) does get checked. The constructor DSL is still the rule, because it can't be typed as the wrong thing by accident.

It can't see:
- A ViewModel that was **never declared**. Nothing depends on it, so only `koinViewModel()` at runtime fails. The `android-screen-ui` skill registers every ViewModel with `viewModelOf` in its feature module. Check that this happened when reviewing.
- Qualifier mismatches (`named("x")`), because it matches on type only.
- A lambda definition's internals, which is why a lambda is allowed only for third-party-built objects: `single { Room.databaseBuilder(…).build() }`, `single { get<AppDatabase>().mealDao() }`.
