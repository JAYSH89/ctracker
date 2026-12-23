---
name: android-screen-ui
description: Use when creating, scaffolding, or restructuring a Jetpack Compose screen and its ViewModel. Builds the public <Name>Screen and private <Name>ScreenContent split, plus <Name>ScreenState, <Name>ScreenEvent, <Name>ScreenEffect and a <Name>ViewModel whose single public entry point is onEvent.
---

# Android Screen UI

This skill does one thing: it creates the **structure** of a Compose screen (files, names, wiring between the UI and the ViewModel). Visual design, theming and business logic are out of scope. Leave TODOs for those parts or follow other instructions.

It covers the presentation layer only. Which package the screen goes in, and what the ViewModel may depend on, is defined by the `android-project-architecture` skill. Invoke that first.

The UI layer stays as dumb as possible. It renders one state and reports what the user did. Deciding what that means is the ViewModel's job.

## Files per screen (example: `Counter`)

Both files live in `features/counter/presentation/`. For an overview → detail feature, each screen gets its own package: `features/<feature>/presentation/overview/` and `features/<feature>/presentation/detail/`.

| File | Contains |
|---|---|
| `CounterScreen.kt` | public `CounterScreen`, private `CounterScreenContent`, private preview state provider, private `@PreviewLightDark` preview |
| `CounterViewModel.kt` | `CounterViewModel`, `CounterScreenState`, `CounterScreenEvent`, `CounterScreenEffect` |

State, Event and Effect **always** go in the ViewModel file. Never split them into separate files.

### Order inside `CounterViewModel.kt`

Declarations always appear in this order, top to bottom:

1. `CounterViewModel`, the class itself, always first
2. `CounterScreenState`
3. `CounterScreenEvent`
4. `CounterScreenEffect`

The ViewModel, State and Event are always present. **Only add the Effect when the feature needs it.** Many screens have no one-time effects, so leave out `CounterScreenEffect`, the `_effects` channel and the effect collection in `CounterScreen`. Don't add an empty sealed interface as a placeholder.

## Rules

### 1. Public screen composable: `CounterScreen`
- Takes `viewModel: CounterViewModel = koinViewModel()` and navigation lambdas (e.g. `onNavigateBack: () -> Unit`).
- Collects state with `collectAsStateWithLifecycle()`.
- Collects `viewModel.effects` while the lifecycle is at least STARTED and maps each effect to a navigation lambda or UI action.
- Delegates to `CounterScreenContent(state = state, onEvent = viewModel::onEvent)`. It contains no UI of its own.

### 2. Private content composable: `CounterScreenContent`
- Signature: `(state: CounterScreenState, onEvent: (CounterScreenEvent) -> Unit, modifier: Modifier = Modifier)`.
- Exactly **one** state and **one** `onEvent` lambda. It never receives the ViewModel, flows or several callbacks.
- Holds the actual screen UI. Every user interaction becomes `onEvent(CounterScreenEvent.OnXxx)`.

### 3. Events: `sealed interface CounterScreenEvent`
- Each event describes **what the user did in the UI**, not what should happen next.
- Every event name **starts with `On`**: `On` + UI element/gesture + action.
- `data object` for events without a payload, `data class` for events with one.

| ✅ Correct | ❌ Wrong | Why it's wrong |
|---|---|---|
| `OnSubmitButtonClick` | `Submit` | Assumes what the ViewModel does |
| `OnSwipeToRefresh` | `Refresh`, `LoadData` | Describes the outcome, not the gesture |
| `OnEmailTextChange(value)` | `UpdateEmail(value)` | The UI doesn't know about "updating" |
| `OnBackButtonClick` | `NavigateBack` | Navigation is the ViewModel's decision |

### 4. State: `CounterScreenState`
- A `data class` with defaults, or a `sealed interface` when the screen has clearly distinct modes (e.g. Loading / Content / Error).
- Use immutable properties only (`val`, read-only `List`/`Map`, ideally `kotlinx.collections.immutable`).
- Inside the ViewModel:
  ```kotlin
  private val _state = MutableStateFlow(CounterScreenState())
  val state: StateFlow<CounterScreenState> = _state.asStateFlow()
  ```
  Only the read-only `StateFlow` is public. The private `MutableStateFlow` is changed only through `_state.update { it.copy(...) }`.

### 5. Effects: `sealed interface CounterScreenEffect` (only if needed)
- Leave this out entirely unless the screen actually has one-time effects.
- For one-time things that aren't state: navigation, snackbars, toasts.
  ```kotlin
  private val _effects = Channel<CounterScreenEffect>()
  val effects: Flow<CounterScreenEffect> = _effects.receiveAsFlow()
  ```
- Name effects after the action the UI should perform (`NavigateBack`, `ShowSnackbar(message)`). These are ViewModel → UI commands, so they don't use the `On` prefix.

### 6. ViewModel `onEvent` dispatch
- `onEvent(event: CounterScreenEvent)` is the **only** public function.
- It is an expression-bodied, exhaustive `when`. Each branch calls exactly **one private function**, one per event.
- Never put state changes or other logic directly in a `when` branch.
  ```kotlin
  fun onEvent(event: CounterScreenEvent) = when (event) {
      CounterScreenEvent.OnIncrementButtonClick -> onIncrementButtonClick()
      is CounterScreenEvent.OnStepChange -> onStepChange(event.step)
  }
  ```
- Name the private handler after the event, without the type prefix, in lowerCamelCase (`OnIncrementButtonClick` → `onIncrementButtonClick()`).

### 7. ViewModel dependencies
- The ViewModel receives its dependencies through its constructor, and Koin injects them.
- Data comes from repository **interfaces** in `core.data.repositories`, never from a DAO, the database, a Room entity or a `*Impl`:
  ```kotlin
  class FoodOverviewViewModel(private val foodRepository: FoodRepository) : ViewModel()
  ```
- A composable that another feature also needs is not imported from this feature. Move it to `core.shared.composables` (see `android-project-architecture`).

### 8. Code style
- Use **expression bodies** (`fun x() = ...`) for functions and composables whose body is a single expression. A block body is fine only when multiple statements are needed (e.g. the public screen, which collects state and effects).
- Prefer a **functional** style: `copy`, `map`, `filter`, `fold`, `let`, immutable data, and no `var` or mutable collections. Use imperative code only when it is clearly easier to read.

### 9. Previews of `CounterScreenContent`
- The private Content composable **always** gets previews. Preview `CounterScreenContent`, never the public `CounterScreen` (it needs a ViewModel and Koin).
- Add **one preview per state** the screen can be in:
  - `sealed interface` state: at least one instance of every subtype (e.g. `Loading`, `Content`, `Error`).
  - `data class` state: one instance per meaningfully different UI situation (e.g. default/empty, filled with data, error message shown, loading flag on, edge values such as a negative count).
- Any state that needs data uses **dummy data**: hard-coded, realistic-looking sample values (names, amounts, lists of a few items). Never use real repositories, use cases, Koin or network/database calls in previews. When dummy data is more than a line or two, put it in private `val`s in the screen file (e.g. `private val previewTransactions = persistentListOf(...)`) and reuse them.
- Every state is rendered in **both light and dark mode**. Use `@PreviewLightDark` (from `androidx.compose.ui.tooling.preview`) instead of `@Preview`. It produces a light and a dark variant, and the project theme follows `isSystemInDarkTheme()`.
- Supply the states with a private `PreviewParameterProvider<CounterScreenState>` named `CounterScreenStatePreviewProvider` and one preview function that takes `@PreviewParameter(...) state`. This gives *states × {light, dark}* previews from a single function. Every new state variant is added to the provider.
- Always wrap the preview in the project theme (`CtrackerTheme { ... }`) and pass `onEvent = {}`.

## Canonical template

`CounterViewModel.kt`
```kotlin
package nl.jaysh.ctracker.features.counter.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CounterViewModel : ViewModel() {

    private val _state = MutableStateFlow(CounterScreenState())
    val state: StateFlow<CounterScreenState> = _state.asStateFlow()

    private val _effects = Channel<CounterScreenEffect>()
    val effects: Flow<CounterScreenEffect> = _effects.receiveAsFlow()

    fun onEvent(event: CounterScreenEvent) = when (event) {
        CounterScreenEvent.OnIncrementButtonClick -> onIncrementButtonClick()
        CounterScreenEvent.OnDecrementButtonClick -> onDecrementButtonClick()
        CounterScreenEvent.OnResetButtonClick -> onResetButtonClick()
        CounterScreenEvent.OnBackButtonClick -> onBackButtonClick()
    }

    private fun onIncrementButtonClick() = _state.update { it.copy(count = it.count + 1) }

    private fun onDecrementButtonClick() = _state.update { it.copy(count = it.count - 1) }

    private fun onResetButtonClick() = _state.update { CounterScreenState() }

    private fun onBackButtonClick() {
        viewModelScope.launch { _effects.send(CounterScreenEffect.NavigateBack) }
    }
}

data class CounterScreenState(
    val count: Int = 0,
)

sealed interface CounterScreenEvent {
    data object OnIncrementButtonClick : CounterScreenEvent
    data object OnDecrementButtonClick : CounterScreenEvent
    data object OnResetButtonClick : CounterScreenEvent
    data object OnBackButtonClick : CounterScreenEvent
}

sealed interface CounterScreenEffect {
    data object NavigateBack : CounterScreenEffect
}
```

This example needs all four declarations because the back button triggers navigation. Without that, `CounterScreenEffect`, `_effects`/`effects`, `onBackButtonClick` and the `LaunchedEffect` in `CounterScreen` would all be left out.

`CounterScreen.kt`
```kotlin
package nl.jaysh.ctracker.features.counter.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import nl.jaysh.ctracker.core.ui.theme.CtrackerTheme
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CounterScreen(
    onNavigateBack: () -> Unit,
    viewModel: CounterViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(viewModel.effects, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.effects.collect { effect ->
                when (effect) {
                    CounterScreenEffect.NavigateBack -> onNavigateBack()
                }
            }
        }
    }

    CounterScreenContent(
        state = state,
        onEvent = viewModel::onEvent,
    )
}

@Composable
private fun CounterScreenContent(
    state: CounterScreenState,
    onEvent: (CounterScreenEvent) -> Unit,
    modifier: Modifier = Modifier,
) = Scaffold(modifier = modifier) { innerPadding ->
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = state.count.toString())
        Button(onClick = { onEvent(CounterScreenEvent.OnIncrementButtonClick) }) { Text("+") }
        Button(onClick = { onEvent(CounterScreenEvent.OnDecrementButtonClick) }) { Text("-") }
        Button(onClick = { onEvent(CounterScreenEvent.OnResetButtonClick) }) { Text("Reset") }
    }
}

private class CounterScreenStatePreviewProvider : PreviewParameterProvider<CounterScreenState> {
    override val values = sequenceOf(
        CounterScreenState(),
        CounterScreenState(count = 42),
        CounterScreenState(count = -7),
    )
}

@PreviewLightDark
@Composable
private fun CounterScreenContentPreview(
    @PreviewParameter(CounterScreenStatePreviewProvider::class) state: CounterScreenState,
) = CtrackerTheme {
    CounterScreenContent(
        state = state,
        onEvent = {},
    )
}
```

For a `sealed interface` state, the provider lists every subtype with dummy data, for example:
```kotlin
private class TransactionsScreenStatePreviewProvider : PreviewParameterProvider<TransactionsScreenState> {
    override val values = sequenceOf(
        TransactionsScreenState.Loading,
        TransactionsScreenState.Content(transactions = previewTransactions),
        TransactionsScreenState.Content(transactions = persistentListOf()),
        TransactionsScreenState.Error(message = "Could not load transactions"),
    )
}
```

Register the ViewModel in the feature's Koin module, `features/counter/di/CounterModule.kt`:
```kotlin
package nl.jaysh.ctracker.features.counter.di

val counterModule = module { viewModelOf(::CounterViewModel) }
```

## Before generating code

1. Check `gradle/libs.versions.toml` and `app/build.gradle.kts` for these dependencies, and add any that are missing (use the latest stable versions):
   - `androidx.lifecycle:lifecycle-viewmodel-compose`
   - `androidx.lifecycle:lifecycle-runtime-compose`
   - `io.insert-koin:koin-androidx-compose` (plus `koin-bom` if the project uses BOMs)
2. Register the new ViewModel with `viewModelOf(::XxxViewModel)` in the feature's module in `features/<feature>/di/`. That module must be included in the root `nl.jaysh.ctracker.di.appModule`, which is the only module loaded by `startKoin`, and must be covered by `KoinModulesTest` (see the `android-unit-test` skill).
3. Put the screen in `features/<feature>/presentation/`, or in `presentation/overview/` and `presentation/detail/` for an overview → detail feature (see `android-project-architecture`). Use the project's own theme in the preview.

## Final checklist

- [ ] Two files: `XxxScreen.kt` and `XxxViewModel.kt` in the feature's `presentation` package (or its `overview`/`detail` sub-package). State, Event and Effect are all in the ViewModel file.
- [ ] The ViewModel's data dependencies are repository interfaces passed to its constructor. It has no DAO, database, entity or `*Impl`, and nothing is imported from another feature.
- [ ] The ViewModel is registered in `features/<feature>/di/`, and that module is included in `nl.jaysh.ctracker.di.appModule`.
- [ ] The ViewModel file is ordered: ViewModel class → State → Event → Effect.
- [ ] State and Event are always present. Effect exists only if the feature needs it, with no empty placeholder.
- [ ] The public `XxxScreen` only collects state and effects and delegates to the private `XxxScreenContent`.
- [ ] `XxxScreenContent` takes exactly `state`, `onEvent` and `modifier`.
- [ ] Every event starts with `On` and describes a user interaction, never an outcome in the ViewModel.
- [ ] Only the `StateFlow` is public. The private `MutableStateFlow` changes only through `update { copy(...) }`.
- [ ] `onEvent` is the only public ViewModel function. It is an expression-bodied `when` with one private function per event and no inline logic.
- [ ] Code uses expression bodies where possible and a functional style with no `var`s.
- [ ] `XxxScreenContent` has a private `@PreviewLightDark` preview fed by a private `XxxScreenStatePreviewProvider`.
- [ ] The provider covers every state (every sealed subtype, or every meaningfully different data-class situation), using dummy data wherever data is needed.
- [ ] Every state renders in both light and dark mode, wrapped in the project theme, with `onEvent = {}`.
