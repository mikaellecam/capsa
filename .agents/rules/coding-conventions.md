---
trigger: always_on
---

# Capsa Coding Conventions & Engineering Guidelines

All code written in this repository (by humans or agents) MUST follow these rules.

## 1. Architecture & Unidirectional Data Flow (UDF)

- **Thin UI, Stateful ViewModels:** `@Composable` screens must stay thin and declarative. Move business logic, I/O, repository calls, and derived screen state into a `ViewModel` (or dedicated state holder) exposing a single immutable `StateFlow<UiState>` and explicit intent/event methods.
- **No Raw Side Effects in Composables:** Avoid calling repository mutations or network/file I/O directly inside UI click lambdas when a `ViewModel` owns the screen.
- **Pure Domain Models:** `:core:model` and `:core:security` MUST remain pure JVM Kotlin modules (`org.jetbrains.kotlin.jvm`) with zero `android.*` imports so core logic and security checks run as fast JVM unit tests.
- **Strict Module Boundaries:**
  - Dependency direction: `:app` -> `:feature:*` -> `:source:*` / `:core:*`.
  - `:feature:*` modules MUST NEVER depend on other `:feature:*` modules; cross-feature navigation is wired exclusively in `:app`.
  - `:core:model` depends on nothing else in the project.

## 2. File & Function Decomposition

- **Keep Files Focused:** Target **<= 400 lines per file** (hard ceiling ~500 lines for complex screens). Never dump screens, dialogs, bottom sheets, parsers, and helpers into a single 1,000+ line file.
- **Standard Feature Package Layout:**
  - `<Feature>Screen.kt` — top-level route composable & layout structure
  - `<Feature>ViewModel.kt` + `<Feature>UiState.kt` — state & intents
  - `components/` — reusable feature-local UI components
  - `sheets/` or `dialogs/` — modal bottom sheets & dialogs
- **Small, Single-Purpose Composables:** Keep individual `@Composable` functions readable (prefer <= 80–120 lines); extract repeated cards, rows, and toolbars into private or package-internal composables.

## 3. Jetpack Compose & Theme Discipline

- **Single Source of Visual Tokens:** Always read colors from `LocalCapsaColors.current` (from `:core:designsystem`). Never hardcode random hex colors in `:feature:*` screens (exceptions: explicit reader paper presets like Light/Sepia/AMOLED in `:feature:reader-book` and color swatches in the theme studio).
- **Modifier Convention:** Every public reusable `@Composable` accepts `modifier: Modifier = Modifier` as its first optional parameter and applies it only to its root layout.
- **No Deprecated APIs or Warnings:** Use `Icons.AutoMirrored.Rounded.*` instead of deprecated `Icons.Rounded.*` directional icons; avoid deprecated WebView/Android APIs unless guarded with a clear comment.
- **Explicit Compose Scopes:** When calling `AnimatedVisibility` inside a `Box` nested in a `Column`/`Row`, qualify it explicitly (`androidx.compose.animation.AnimatedVisibility`) to avoid implicit `ColumnScope`/`RowScope` resolution errors.
- **Performance:** Provide stable `key` lambdas on `LazyColumn`/`LazyRow`/`LazyVerticalGrid` items; wrap derived list filtering/sorting in `remember(...)` or compute it in the `ViewModel`.

## 4. Kotlin Style & Formatting

- Follow official Kotlin style (`.editorconfig`) enforced via **Detekt + detekt-formatting (ktlint)**:
  - 4-space indentation, LF line endings, 120-character max line length.
  - Trailing commas on multiline parameter lists, call arguments, and enums.
  - No wildcard imports (`import foo.*`).
  - Explicit visibility and concise, expressive naming (`PascalCase` for `@Composable` functions returning `Unit`, `camelCase` for functions returning values).
- Never swallow exceptions silently (`catch (_: Exception) {}`) without a documented fallback or logged/surfaced error state.

## 5. Capsa Product, Security & FOSS Invariants

- **100% FOSS Dependencies Only:** Never add Google Play Services (`com.google.android.gms:*`), Firebase, Crashlytics, proprietary analytics, or non-free fonts/SDKs. Preserve `dependenciesInfo { includeInApk = false; includeInBundle = false }` for F-Droid reproducible builds.
- **100% Clean Core (Bring-Your-Own-Source):** Never hardcode scan/pirate sites, third-party scrapers, or preinstalled scraper plugin indexes. Only user-configured sources, local SAF files, and open legal metadata catalogs (Open Library, AniList, Hardcover, Standard Ebooks) belong in core.
- **Pre-Import Security Gate Mandatory:** Every imported or downloaded file (local SAF, Smart Browser, OPDS, or plugin) MUST pass through `PreImportSecurityGate` before indexing or rendering.
- **Zero Fake/Simulated Initial Data:** Fresh installs must start cleanly empty — never seed fake library items, fake reading streaks, or simulated sessions into production app startup.
- **Sync-Ready Persistence:** Every Room entity must preserve `UUIDv7` IDs, `updatedAt` timestamps, and soft-delete (`deletedAt`) compatibility per `SPEC.md`.

## 6. Verification Before Wrapping Up

- Run `./gradlew detekt` to verify formatting and static analysis rules pass with zero new violations.
- Run relevant JVM unit tests (at minimum `./gradlew :core:security:test`) and `./gradlew :app:assembleDebug` after code changes.
