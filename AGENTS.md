# Agent instructions — Seero mobile app

Kotlin Multiplatform + Compose Multiplatform. Android and iOS from one codebase.
Client of the Seero backend at `../seero-be` — booking day trips in Egypt.
Currency EGP, locales `ar` (default, RTL) and `en`. Package root `eg.seero`.

Read before changing anything:
- `../docs/PLAN.md` — the approved plan (§5b modules, §6 mobile architecture).
  Work on exactly one step at a time.
- `../seero-be/AGENTS.md` — the backend's rules.
- `../seero-be/docs/api/openapi.yaml` — the API contract and its source of truth.
  `../docs/api/openapi.yaml` is a symlink to it; never edit a copy.
- `../.claude/skills/seero-modularization/SKILL.md` — module boundaries: the
  allowed dependency graph and the layout inside a feature.

The Java backend in `../be/` is a superseded, read-only reference.

## Build and test

- `./gradlew build` — everything, both platforms.
- `./gradlew :androidApp:assembleLocalDebug` — Android against a locally running
  backend. Set `LOCAL_BASE_URL` in `local.properties` first (see
  `local.properties.example`); it defaults to `http://10.0.2.2:8084/api/v1/`,
  which is the host machine as seen from the emulator. Lint: `./gradlew :androidApp:lintLocalDebug`.
- `./gradlew spotlessApply` before every commit. `./gradlew installGitHooks`
  once after cloning enables the versioned pre-commit hook (`.githooks/`): `spotlessCheck`
  and `detekt` on the staged modules.
- `./gradlew detekt` — detekt + Compose rules on every module and source set
  (`config/detekt/detekt.yml`); `./gradlew lint` — Android Lint, warnings as errors
  (`lint.xml`). Both are part of `check`. Fix a finding rather than suppress it; a
  suppression or baseline entry needs a comment saying why (README → Testing → Static checks).
- `./gradlew allTests` — common tests on both targets.
- `./gradlew :architecture-tests:test` — `ModuleGraphTest` (Konsist): the module
  graph from the `seero-modularization` skill, read from the real Gradle
  dependencies (`implementation` only, never `api`), plus no feature→feature or
  core→feature imports, no screens in `:composeApp`, no composables in `:androidApp`, no design literals in
  `feature/*`, the feature package layout, and `internal` outside a feature's
  `navigation/` and `di/`. Part of `build`.
- `./gradlew verifyRoborazziAndroidHostTest` — screenshot diffs against the committed
  goldens; `./gradlew recordRoborazziAndroidHostTest` re-records them after an intended UI
  change (tests and goldens live in each module's `src/androidHostTest/`, AGP 9's name for
  Android unit tests; not `verifyRoborazzi`, which also runs the iOS variant). `./gradlew koverHtmlReportMobile` — coverage. See README → Testing.

Running the backend locally (in `../seero-be`, see its `AGENTS.md`):

```bash
make infra-up    # Postgres 17 on localhost:5433
SECURITY_JWT_SECRET='local-dev-signing-key-at-least-32-bytes!!' ./gradlew :api:bootRun   # api on :8084
```

## The rules that matter most

1. **One API contract, and this app does not get its own endpoints.** The
   backend serves `/api/v1/**` to this app *and* to the web client, and no route
   is ever added for one client only. If a screen needs a shape the web does not
   have, ask for a field or a query parameter on the existing endpoint. See
   `../seero-be/AGENTS.md` rule 1.

2. **Arabic is the default locale, and RTL is the default layout direction.**
   Never `left`/`right` — always `start`/`end`. Every string goes through
   `core:localization`; a literal in a composable is a bug. `Accept-Language` is
   set from the stored language on every request, and it is what decides which
   translation of a trip comes back.

3. **Seat counts from the server are display hints, never decisions.**
   `seatsRemaining` is stale the moment it is read. The authoritative check is
   the conditional update the backend runs when placing a hold, so a hold can
   fail against a departure that looked bookable. Handle `NO_SEATS_AVAILABLE`.

4. **The hold countdown runs against the server's `holdExpiresAt`.** Never a
   client-side duration: a backgrounded app, a slow network and a wrong device
   clock all make one lie. When it hits zero, re-read — do not assume.

5. **Branch on the error `code`, never the message.** `ApiErrorCodes`
   (`core:network`) mirrors the `ApiError.code` enum in `openapi.yaml`. An unmapped code shows the generic
   string, never a raw server message.

6. **Money is `{ amount, currency }`, never a bare number, and the client never
   does money arithmetic.** Totals come from the server, which computes them
   against a ledger. `SeeroFormat.money` only formats.

7. **No design literals in feature modules.** Colours, spacing, radii and type
   come from `core:designsystem`. See `docs/design-language.md`.

## Conventions

- Modules: `core:*` is shared infrastructure, `feature:*` is one area of the
  contract. **A core module never depends on a feature module, and a feature
  never depends on another feature** — cross-feature navigation goes through
  lambdas wired in `:composeApp`, which holds no screens. `:androidApp` is the
  Android application around `:composeApp` (AGP 9, M3-M13): manifest, flavors,
  BuildConfig and the `Application`/`Activity`/`Service`/`BroadcastReceiver` shells only, depending on
  `:composeApp` alone. The full graph is in
  the `seero-modularization` skill; a new edge is a plan change.
- **Build files are a few lines.** Shared setup lives in the `build-logic`
  convention plugins: `seero.kmp.library` (every `core:*`), `seero.kmp.feature`
  (adds the standard `core:*` edges and libraries), `seero.kmp.app`
  (`:composeApp`), `seero.android.app` (`:androidApp`), `seero.kmp.compose`,
  `seero.kmp.screenshots` (Roborazzi), `seero.root`. A module's own build file declares only what is specific to it.
  Convention plugins never add a `feature:*` edge.
- Inside a feature: `model/` (wire DTOs), `data/` (api service + repository),
  `presentation/` (screen + view model, `components/` for parts), `navigation/`
  (type-safe routes, `NavGraphBuilder.xScreen(callbacks)`,
  `NavController.navigateToX()`), `di/` (one Koin module; plus, in a feature's `iosMain`, any
  interface Swift implements for it and the plain value types it passes, e.g. feature:map's
  `TripMapNativeViews` for the Google Maps SDK. Those must be public for Swift, and `:composeApp`'s
  `MainViewController` names them in its signature, which puts them in the framework header without
  exporting the feature (no `api` edge). M4-M2).
  **Everything outside `navigation/` and `di/` is `internal`**: `:composeApp`
  wires destinations with `xScreen(...)` and never imports a screen.
- DTOs are `@Serializable` data classes, field-for-field with the schemas in
  `openapi.yaml`. New fields are added nullable with a default — the parser
  ignores unknown keys, so an old app keeps working, and a non-nullable addition
  breaks it instead.
- Repositories return `AppResult<T>`. `callApi` is the only place that catches
  transport failures; `CancellationException` is always rethrown.
- View models expose one `StateFlow<…UiState>` and no other public state, except that a view model
  with a paged list also exposes that list as one `Flow<PagingData<T>>`, already
  `cachedIn(viewModelScope)` (AndroidX Paging; `PagingData` cannot live in a
  `StateFlow` UI state). The screen collects it with `collectAsLazyPagingItems()`.
- **Numbers on screen go through `SeeroFormat`** (Western digits, EGP, 24 h).
  Never `String.format`, `NumberFormat` or `java.text.*` for user-visible
  numbers. As a backstop, Android's process locale is the app language with
  `-u-nu-latn` (`ar-u-nu-latn`), so a stray platform formatter still prints
  `1234`, not `١٢٣٤`; iOS has no such backstop.
  Android puts that locale back on every configuration change, to the one of the Application's resources:
  `SeeroApplication` (`:composeApp`) keeps those in the app language, so the Application must extend it.
- **A day on screen is `SeeroFormat.date`**, never the contract's `dayLabel` or `returnLabel`: the server
  spells the Arabic weekdays differently.
- ktlint via Spotless, 4-space indent, trailing commas. Comments explain *why*.
- Do not commit; leave changes staged for the human to review.
