# ctracker — Agent Instructions

These instructions apply to every agent working in this repository. `CLAUDE.md` is a symlink to this file.

## 1. Project overview

ctracker is an Android calorie tracker written in Kotlin with Jetpack Compose. Users track their daily caloric intake by logging the meals they eat throughout the day, and the app shows a running total per day.

Users own their data. They **create, update and delete** their own meals, and every one of those operations must work completely without a network connection.

## 2. Offline-first rules (non-negotiable)

The app is **local-first**. The on-device database is the source of truth. A backend sync is planned but **not built yet**.

- **Room is the single source of truth.** The UI observes `Flow`s exposed by repositories, which read from Room. The UI never waits on the network.
- **Every create, update and delete works offline** and is written to Room straight away. A user action never fails, and never shows a loading state, because there is no connection.
- **Design the schema to be sync-ready** so that adding sync later needs no breaking migration:
  - Primary keys are UUID strings generated on the device, never auto-increment integers.
  - Every syncable entity has `createdAt` and `updatedAt` timestamps (UTC epoch millis), set by the repository.
  - Deletes are **soft deletes**: set a `deletedAt` timestamp. Every user-facing query filters out soft-deleted rows.
  - Store calendar days in a timezone-safe way (e.g. `LocalDate` as epoch day through a Room `TypeConverter`), so a meal stays on the day the user logged it.
- **No networking yet.** Don't add HTTP clients, the `INTERNET` permission, sync workers or remote data sources unless a task explicitly asks for them.
- **Schema changes always need a Room migration.** Never use `fallbackToDestructiveMigration`, because it deletes user data. Keep `exportSchema = true` and commit the exported schema JSON files.

## 3. Tech stack and project facts

- Single Gradle module: `:app`. Package and namespace: `nl.jaysh.ctracker`.
- UI: Jetpack Compose and Material 3. The theme is `CtrackerTheme` in `nl.jaysh.ctracker.core.ui.theme`.
- DI: Koin (`koin-android`, `koin-compose`, `koin-compose-viewmodel`, `koin-annotations`).
- Persistence: Room, with its annotation processing done by KSP.
- Tests: local unit tests use JUnit 5 (Jupiter) with kotest assertions (`kotest-assertions-core`, `kotest-assertions-arrow`), property-based tests with `kotest-property`, MockK for mocking, Turbine for testing `Flow`s, `kotlinx-coroutines-test` and `koin-test-junit5`. Instrumented tests stay on JUnit4, because Compose UI test and Espresso need it.
- Tooling: AGP 9.5, Kotlin 2.5, Java 25, minSdk 30, compile/target SDK 37.
- Dependencies are declared **only** in the version catalog `gradle/libs.versions.toml` and referenced through `libs.*`. Never hard-code coordinates in `build.gradle.kts`.

### Architecture

- Layering: Compose screen → ViewModel → repository interface → Room DAO.
- Package structure and the rules for what may import what are defined in the `android-project-architecture` skill: each feature lives in `features.<feature>` (`presentation`, optional `domain`, `di`), data in `core.data`, shared code in `core.shared`, and the app-wide Koin wiring in the root `di` package. Features never reference each other.
- ViewModels never touch DAOs directly. They depend on repository interfaces, which Koin injects.
- All database work happens off the main thread, through `suspend` DAO functions or `Flow` queries.

### Code style

- Use idiomatic, functional Kotlin: expression bodies where possible, immutable `val` data, no `var`, and no mutable collections in public APIs.
- For collections in UI state, prefer `kotlinx.collections.immutable`. If it isn't in the catalog yet, add it there.
- Keep code warning-free. Lint runs as part of the build gate (see §5).

### Comments

- Don't add comments that restate what the code, its file or its surroundings already make clear. This applies to every file you touch: Kotlin, Gradle scripts, the version catalog, CI workflows, XML and other config.
- Never add comments that explain a choice you made, describe what a step does when its name or command already says so, or point to work planned elsewhere. For example, don't put this above a CI step that runs `./gradlew testDebugUnitTest`:
  ```yaml
  # Fast feedback for PRs into develop: compile the debug variant and run
  # its unit tests. The full ./gradlew build (release, R8, lint) belongs
  # in the master/release workflow.
  ```
  Put that kind of reasoning in the commit message or PR description instead.
- Only comment on what a reader can't work out from the code and its context, such as a non-obvious workaround or a link to the bug it works around.

## 4. Skills — when to invoke them

Skills contain the project's binding conventions. Invoke the matching skill **before** writing code for that kind of work, and follow it exactly.

| Skill | Invoke when |
|---|---|
| `android-project-architecture` | Whenever you create a feature, or add, move or rename a package, Room entity, DAO, repository, Koin module, or a composable or domain model that another feature might need. It defines the package tree, which packages may import which, and the DI chain. |
| `android-screen-ui` | Whenever you create, scaffold or restructure a Compose screen or its ViewModel. It defines the `Screen`/`ScreenContent` split, the State/Event/Effect types, `onEvent` dispatch and previews. |
| `android-unit-test` | Whenever you write, change or review a local unit test (`app/src/test`), for any class or function, and whenever you add or change a Koin module. It defines the adversarial approach, the mandatory boundary and hostile inputs, fakes over mocks, given-when-then naming and the Koin graph test. |
| `android-cli` | When you need to run the app on an emulator or device, take screenshots, inspect the UI layout, render Compose previews, manage SDK components or look up official Android documentation. |
| `git-commit` | Every time you commit. Use it after each logical unit of work, and only once all acceptance criteria in §5 are met. |
| `android-skills:navigation-3` | When adding or changing navigation between screens, destinations, the back stack or deep links. |
| `android-skills:edge-to-edge` | When a screen deals with system bar insets, or content is drawn under, or hidden by, the status or navigation bar. |
| `android-skills:testing-setup` | When adding test infrastructure or introducing a new kind of test (unit, Compose UI, screenshot, end-to-end) that the project doesn't have yet. |
| `android-skills:jetpack-compose-performance` | When diagnosing jank, dropped frames or excess recomposition, or optimizing list-heavy screens such as the daily meal list. |
| `android-skills:anr-audit-and-fix` | When auditing code for main-thread blocking (e.g. database access on the UI thread) or triaging an ANR stack dump. |
| `android-skills:r8-analyzer` | When changing keep rules (`app/src/main/keepRules/`) or release optimization settings, or investigating a crash that only happens in release builds. |
| `android-skills:agp-9-upgrade` | When bumping the Android Gradle Plugin version or migrating Gradle build configuration to new AGP APIs. |
| `android-skills:adaptive` | When a screen needs to work on tablets, foldables, in landscape, or in multi-window mode. |

## 5. Acceptance criteria (Definition of Done)

No work is complete until **all** of the following are true:

1. **The Gradle build passes for all modules.** Run this from the repository root:
   ```bash
   ./gradlew build
   ```
   It compiles every module and variant and runs unit tests and Android lint. This applies to **every change, however small**, including Gradle, resource and documentation changes. If the build fails, the work is **not complete**. Fix the cause, don't stop there, and never report success.
2. **All tests pass.** This covers the tests the task adds or touches and every existing test. Never delete, skip (`@Ignore`), or weaken a test or its assertions to get a green build.
3. **The task's own acceptance criteria are met.** Requirements from the prompt or the GitHub work item come **on top of** these project-level criteria, never instead of them.
4. **`CHANGELOG.md` has an entry for the issue**, written as §7 describes.

Report results honestly. If something can't be made to pass, say so and quote the failing output rather than claiming the work is done.

## 6. Git and project board workflow

All work is tracked as GitHub issues in repo `JAYSH89/ctracker`, and **every issue you work on or create must be on the project board** [ctracker (project 20)](https://github.com/users/JAYSH89/projects/20), in the column that matches the state of the work. Use the GitHub CLI (`gh`) for every GitHub operation. Board commands need the `project` token scope. If `gh` reports it missing, ask the user to run `gh auth refresh -s project`.

### Project board

The board does **not** add issues automatically, so you always add them yourself. These are the IDs to use:

| What | ID |
|---|---|
| Project (number 20, owner `JAYSH89`) | `PVT_kwHOAJGYcM4Bwxr4` |
| `Status` field | `PVTSSF_lAHOAJGYcM4Bwxr4zhusnqw` |
| `Todo` option | `f75ad846` |
| `In Progress` option | `47fc9ee4` |
| `In Review` option | `fb46f0d9` |
| `Done` option | `98236657` |

The card's column must follow the state of the work:

| State of the work | Column | Who sets it |
|---|---|---|
| The issue exists, but work hasn't started | `Todo` | You, when you create the issue or find one that isn't on the board |
| The branch exists and work is ongoing, including while you address review feedback on an open PR | `In Progress` | You, as soon as you create or check out the issue's branch, and again when you start on review feedback |
| The PR is open and waiting for review, with nothing left for you to do | `In Review` | You, right after opening the PR, and again after pushing fixes for review feedback |
| The PR is merged or the issue is closed | `Done` | GitHub's built-in project workflows. **Never set `Done` yourself.** It would auto-close the issue before the work is merged. |

To add an issue to the board and set its column, run the two commands below. `item-add` is idempotent and returns the existing item when the issue is already on the board, so it's safe to run every time.
```bash
ITEM_ID=$(gh project item-add 20 --owner JAYSH89 --url https://github.com/JAYSH89/ctracker/issues/<n> --format json -q .id)
gh project item-edit --project-id PVT_kwHOAJGYcM4Bwxr4 --id "$ITEM_ID" \
  --field-id PVTSSF_lAHOAJGYcM4Bwxr4zhusnqw --single-select-option-id <option-id>
```
If these IDs stop working (because the board or field was recreated), look them up again with `gh project field-list 20 --owner JAYSH89 --format json`, and tell the user that this section is out of date.

### OpenSpec changes take two pull requests

Work planned with OpenSpec lands in two separate PRs, each with its own issue:

1. **Planning PR:** exploring and proposing the change. It contains only the change's artifacts under `openspec/changes/<name>/` (proposal, specs, design, tasks), and no implementation code.
2. **Implementation PR:** applying the change. It contains the code, the checked-off `tasks.md` and, as its **last commit**, the archived change (`openspec-archive-change`), which moves the change to `openspec/changes/archive/` and syncs its delta specs into `openspec/specs/`. The specs then merge together with the code they describe. If review feedback changes the plan, update the archived artifacts in the same PR.

Never archive a change in a separate PR after its implementation is merged.

### Steps

1. **Find the GitHub issue.** The prompt gives an issue number or URL. Otherwise, find the matching issue with `gh issue list` and `gh issue view <n>`. If no matching issue exists, **stop and ask the user**. Never invent an issue number, and only create an issue when the user asks you to. Whenever you create an issue, add it to the board **right away** in `Todo`.
2. **Create a branch linked to the issue**, off `develop`, with this name:
   ```
   feature/<issue-number>-<issue-title-slug>
   ```
   To make the slug, lowercase the issue title, replace every run of non-alphanumeric characters with a single `-`, and trim leading and trailing `-`. For example, issue #1 "create system prompt markdown file" becomes `feature/1-create-system-prompt-markdown-file`.

   Create the branch with `gh issue develop`, not plain `git checkout -b`, so it shows up in the issue's *Development* section:
   ```bash
   git fetch origin
   gh issue develop <n> --base develop --name feature/<n>-<issue-title-slug> --checkout
   ```
   Before creating a branch, check for an existing one with `gh issue develop <n> --list`. If the issue already has a linked branch, check that one out and continue on it.

   Then **move the issue's card to `In Progress`**, adding it to the board first if it isn't there yet.
3. **Commit after each logical unit of work** with the `git-commit` skill, making one or more commits. Commit **only** when every criterion in §5 is met. Never commit while the build is failing or tests for the task are failing, and never bypass hooks (`--no-verify`).
4. **When the task is complete**, the issue's entry is in `CHANGELOG.md` (§7) and, for an OpenSpec implementation, the change is archived as the last commit, push the branch and open a pull request into `develop`. The PR title is the issue title, and the body summarizes the change and contains `Closes #<n>`. That line links the PR to the issue, and on merge GitHub closes the issue and moves its card to `Done`.
   ```bash
   git push -u origin HEAD
   gh pr create --base develop --title "<issue title>" --body "<summary>

   Closes #<n>"
   ```
   Then **move the issue's card to `In Review`**. The issue's card is the only card for the work, so don't add the PR to the board separately. GitHub shows the PR in the card's *Linked pull requests* field.

   Opening a PR can trigger GitHub's *Pull request linked to issue* workflow, which may move the card back to `In Progress` a few seconds later. So before you finish, confirm the card is in `In Review`, and set it again if it isn't:
   ```bash
   gh project item-list 20 --owner JAYSH89 --format json -q '.items[] | select(.content.number == <n>) | .status'
   ```
5. **Never** merge a pull request, push directly to `develop` or `master`, or force-push a branch other people may be using.

## 7. Changelog

`CHANGELOG.md` in the repository root lists every change, issue by issue, in words a non-technical business reader understands. Every issue's PR adds its own entry under `# Develop`, in that same PR. When review feedback changes what the PR does, update the entry too.

### Format

Each issue has exactly one entry: an impact tag, the issue number and a single line. New entries go at the top of `# Develop`.
```markdown
# Develop
- [minor] #21: You can now log a meal and see it in today's list straight away
- [none] #20: Automatic checks now catch problems before a change is accepted
```
A large change may use a title line with sub-bullets instead:
```markdown
# Develop
- [minor] #22: Daily calorie overview
  - See the total calories you have eaten today
  - Browse back to earlier days to see what you ate then
```

### Impact tags

| Tag | Use it for |
|---|---|
| `[none]` | Work users don't notice: tooling, refactors, tests, CI, documentation, agent skills and OpenSpec planning PRs |
| `[patch]` | A fix for something users notice, without adding anything new |
| `[minor]` | Something new or improved that users notice, which keeps working with what they already have |
| `[major]` | A change users notice that breaks what they had before, such as removing a feature or changing how existing data behaves |

### Tone of voice

- Write for a business reader: say what changed for the user or the team, and why it matters.
- Leave out class names, libraries, file paths and technical jargon.
- Good: `- [none] #20: Automatic checks now catch problems before a change is accepted`
- Bad: `- [none] #20: Add pr-checks.yml running testDebugUnitTest on PRs into develop`

### Preparing a release

When the user asks to prepare a release, treat it as a task under §6, with its own issue. Ask the user for the issue if there is none.

1. **Work out the version.** The highest tag in `# Develop` sets the bump: `[major]` raises the major version, `[minor]` the minor version and `[patch]` the patch version. If every entry is `[none]`, bump the patch version. Start from the latest `# x.y.z` section, or propose `1.0.0` if there is none yet. Propose the version to the user and **wait for them to confirm it**.
2. **Move the entries.** Move every entry under `# Develop`, tags included, into a new `# x.y.z` section placed directly below an empty `# Develop` and above the earlier releases. The release's own issue gets a `[none]` entry in that section as well.
   ```markdown
   # Develop

   # 1.1.0
   - [none] #30: Prepared release 1.1.0
   - [minor] #22: Daily calorie overview

   # 1.0.0
   - [minor] #21: You can now log a meal and see it in today's list straight away
   ```
3. **Bump the app version.** Set `versionName` to `"x.y.z"` and increase `versionCode` by 1 in `app/build.gradle.kts`.
4. **Open the PR into `develop`** as §6 describes. Merging `develop` into `master` is the user's job.
