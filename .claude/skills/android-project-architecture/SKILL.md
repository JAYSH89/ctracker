---
name: android-project-architecture
description: Use when creating a feature, or adding, moving or renaming a package, Room entity, DAO, database, repository, Koin module, domain model or composable in app/src/main, when one feature needs something that lives in another feature, when deciding what a ViewModel may depend on, and when reviewing imports across packages.
---

# Android Project Architecture

This skill decides **where code lives and what it may import**. How a screen and its ViewModel are built is decided by `android-screen-ui`, and how they are tested by `android-unit-test`.

Core principle: **features are islands.** A feature depends only on itself and on `core`. `core` never depends on a feature. The root package is the only place that knows about everything, and it only wires things together.

## 1. Package tree

```
nl.jaysh.ctracker
├── CtrackerApplication.kt        startKoin { modules(appModule) }
├── MainActivity.kt               hosts the screens (later the nav host)
├── di/
│   └── AppModule.kt              appModule = module { includes(dataModule, onboardingModule, foodModule, ...) }
├── core/
│   ├── data/
│   │   ├── di/DataModule.kt      Room database, DAOs, repository bindings
│   │   ├── local/                RoomDatabase, @Entity classes, @Dao interfaces, TypeConverters
│   │   └── repositories/         FoodRepository (interface) and FoodRepositoryImpl
│   ├── shared/
│   │   ├── composables/          composables used by two or more features
│   │   └── domain/               domain models used by two or more features, or taken/returned by a repository
│   └── ui/theme/                 CtrackerTheme
└── features/
    └── <feature>/
        ├── di/<Feature>Module.kt this feature's ViewModels and other definitions, nothing else
        ├── domain/               optional: models and logic only this feature uses
        └── presentation/         Screen + ViewModel (see android-screen-ui)
```

### Presentation: one screen or overview → detail

| The feature has | Presentation package |
|---|---|
| One screen | `features.<feature>.presentation` holds `<Name>Screen.kt` and `<Name>ViewModel.kt` |
| A list and a detail screen | `features.<feature>.presentation.overview` and `features.<feature>.presentation.detail`, each with its own Screen and ViewModel |

Supporting UI for a screen (pages, rows, input filters) goes in sub-packages of that screen's package, e.g. `presentation/pages/`.

### Domain is optional

Create `features.<feature>.domain` only when the feature has models or pure logic that **no other feature and no repository** uses. Don't add an empty package.

## 2. Dependency rules

| From | May import | Never imports |
|---|---|---|
| Root (`CtrackerApplication`, `MainActivity`, `di`) | everything: `core.*`, every feature's `di` module and public `<Name>Screen` | |
| `features.X.presentation` | `features.X.*`, `core.shared.*`, `core.ui.*`, repository **interfaces** in `core.data.repositories` | any other feature, `core.data.local`, any `*Impl`, the root `di` package |
| `features.X.domain` | `features.X.domain`, `core.shared.domain` | presentation, data, Android UI, any other feature |
| `features.X.di` | `features.X.*` | any other feature, any `*Impl` |
| `core.data.*` | `core.data.*`, `core.shared.domain` | `features.*`, the root `di` package |
| `core.shared.*`, `core.ui.*` | `core.shared.*`, `core.ui.*` | `features.*`, `core.data.*`, the root `di` package |

The rules behind the table:

1. **No feature references another feature.** A composable, ViewModel, domain model or DI module of feature A is never used from feature B. When B needs it, **move** it: a composable to `core.shared.composables`, a model to `core.shared.domain`. Don't copy it, and don't import across.
2. **`core` never imports `features`.** This has no exceptions. Wiring feature modules together is the root `di` package's job.
3. **Repositories expose their interface.** `FoodRepository` is the interface and `FoodRepositoryImpl` implements it. Both live in `core.data.repositories`. `FoodRepositoryImpl` is named only in `core.data.di`.
4. **ViewModels never touch data directly.** A ViewModel gets the repository *interface* through its constructor. Koin decides which implementation is injected. A ViewModel never receives a DAO, the database, an entity or a `*Impl`.
5. **Models that cross the data boundary live in `core.shared.domain`.** A repository takes and returns domain models, never Room entities. `core.data` can't depend on a feature, so those models can't live in `features.X.domain`. Entities stay in `core.data.local` and are mapped inside the repository implementation.
6. **Cross-feature navigation goes through the root.** A feature exposes its public `<Name>Screen` with navigation lambdas (`onFoodClick: (String) -> Unit`). Only `MainActivity` (later the nav host in the root package) composes screens from more than one feature and connects their lambdas.

## 3. Dependency injection chain

```
features.onboarding.di.onboardingModule ─┐
features.food.di.foodModule ─────────────┼─> di.appModule ─> startKoin { modules(appModule) }
core.data.di.dataModule ─────────────────┘
```

- `appModule` in `nl.jaysh.ctracker.di` is the **only** module passed to `startKoin`. It `includes(...)` `dataModule` and every feature module. It holds app-wide platform bindings (such as a `Clock`), or includes a small root module that does, and nothing feature-specific.
- `dataModule` provides the database, the DAOs and every repository binding:
  ```kotlin
  val dataModule = module {
      single { Room.databaseBuilder(androidContext(), CtrackerDatabase::class.java, "ctracker.db").build() }
      single { get<CtrackerDatabase>().foodDao() }
      singleOf(::FoodRepositoryImpl) { bind<FoodRepository>() }
  }
  ```
- A feature module only declares that feature's own classes, and never binds a repository:
  ```kotlin
  val foodModule = module {
      viewModelOf(::FoodOverviewViewModel)
      viewModelOf(::FoodDetailViewModel)
  }
  ```
- Every module must be reachable from `appModule` and keep `KoinModulesTest` green (see `android-unit-test`).

## 4. Example: food (overview → detail, no domain package)

```
core/shared/domain/Food.kt                       data class Food(...), returned by FoodRepository
core/data/local/FoodEntity.kt, FoodDao.kt
core/data/repositories/FoodRepository.kt         interface FoodRepository { fun observeFoods(): Flow<List<Food>> ... }
core/data/repositories/FoodRepositoryImpl.kt     class FoodRepositoryImpl(private val dao: FoodDao) : FoodRepository
core/data/di/DataModule.kt                       singleOf(::FoodRepositoryImpl) { bind<FoodRepository>() }
features/food/presentation/overview/FoodOverviewScreen.kt, FoodOverviewViewModel.kt
features/food/presentation/detail/FoodDetailScreen.kt, FoodDetailViewModel.kt
features/food/di/FoodModule.kt                   viewModelOf(::FoodOverviewViewModel), viewModelOf(::FoodDetailViewModel)
di/AppModule.kt                                  includes(dataModule, foodModule)
```

```kotlin
package nl.jaysh.ctracker.features.food.presentation.overview

import nl.jaysh.ctracker.core.data.repositories.FoodRepository

class FoodOverviewViewModel(private val foodRepository: FoodRepository) : ViewModel()
```

## 5. Example: moving something to shared

The intake feature needs the `CalorieBadge` composable that lives in `features.food.presentation.overview`.

1. Move `CalorieBadge` to `core.shared.composables` and make it public there.
2. Update the imports in `features.food`.
3. Use it from `features.intake`.

The same applies to a domain model: once a second feature, or a repository, uses `features.onboarding.domain.model.Sex`, move it to `core.shared.domain`. Moving is part of the task that creates the second use, not a follow-up.

## 6. Self-review

Run these from the repository root before you finish. Every command must give the stated result.

```bash
SRC=app/src/main/java/nl/jaysh/ctracker

# For each feature X: only imports from its own feature.
grep -rn "import nl.jaysh.ctracker.features\." $SRC/features/X | grep -v "features\.X\."   # empty

# Features never touch Room or implementations.
grep -rnE "import nl.jaysh.ctracker.core.data.local|RepositoryImpl" $SRC/features             # empty

# core never knows about features or the root di package.
grep -rnE "import nl.jaysh.ctracker.(features|di)\." $SRC/core                                 # empty

# An implementation is named only in core.data.di (and in its own file).
grep -rln "RepositoryImpl" $SRC | grep -vE "core/data/(di|repositories)/"                      # empty
```

Checklist:
- [ ] The new code sits in the package the tree in §1 gives it, and no empty packages were added.
- [ ] Overview → detail features use `presentation.overview` and `presentation.detail`.
- [ ] Nothing in one feature references another feature. Shared composables and models were moved to `core.shared.*`.
- [ ] Every repository is an interface plus `*Impl` in `core.data.repositories`, bound in `core.data.di`.
- [ ] ViewModels take repository interfaces, never DAOs, the database, entities or `*Impl`.
- [ ] Repositories take and return models from `core.shared.domain`, never entities.
- [ ] Every new Koin module is included in `nl.jaysh.ctracker.di.appModule`.

## 7. Red flags

| Thought | Reality |
|---|---|
| "It's one small composable, I'll just import it from the other feature." | That couples the features. Move it to `core.shared.composables`. |
| "I'll copy the model into my feature to avoid moving it." | Two copies drift. Move it to `core.shared.domain`. |
| "There's only one implementation, the ViewModel can take `FoodRepositoryImpl`." | The ViewModel depends on the interface. That's what lets tests pass a fake. |
| "The ViewModel just needs one query, I'll inject the DAO." | Data goes through a repository. Add the function to the repository interface. |
| "The repository can return the entity, it has the same fields." | Entities stay in `core.data.local`. Map them to a `core.shared.domain` model. |
| "I'll put the feature's Koin module in `core`." | `core` never imports features. Feature modules live in `features.X.di` and are included by the root `di.appModule`. |
| "This feature has no domain logic, but I'll add an empty `domain` package for symmetry." | `domain` is optional. Add it only when there's something to put in it. |
