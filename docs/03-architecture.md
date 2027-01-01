# ROOT//TO//REAL — Architecture

**Version:** 0.1 (Phase 0 draft) · Related: [02 SRS](02-srs.md) · [04 Database](04-database.md) · [05 Engine flows](05-engine-flows.md)

---

## 1. Architectural drivers

| Driver | Consequence |
|---|---|
| **Determinism** (same input → same result) | All rules live in pure Kotlin engine modules with an injected clock. No logic depends on when background jobs happen to run. |
| **Progress must never be lost** | Definitions (imported, immutable) are strictly separated from progress (user-owned, keyed by stable ids). Ledgers are append-only. Writes that belong together share one transaction. The database is backed up before migrations and roadmap updates. |
| **Offline, local-first** | Room is the single source of truth. No network layer at all in v1. |
| **Android background limits** | Nothing important *requires* a background job. Day closing catches up when the app next runs. Alarms only make reminders and the widget timely. |
| **Subject-agnostic** | The app's vocabulary is RTR's vocabulary: tracks, tasks, cards, conditions. Subject words exist only in data. |
| **Solo maintainability** | A modest number of modules with enforced boundaries, minimal dependencies, and engines testable on the JVM in seconds. |

## 2. High-level architecture

```mermaid
flowchart TB
    subgraph UI["Presentation (Compose, MVVM, unidirectional data flow)"]
        T["Today"]
        R["Recite"]
        C["Championship"]
        RM["Roadmap + Import/Export"]
        P["Progress"]
        F["Focus / F*CK//DISTRACTIONS"]
        J["Journal"]
        S["Settings"]
    end

    subgraph DOM["Domain (pure Kotlin)"]
        UC["Use cases"]
        RI["Repository interfaces"]
    end

    subgraph ENG["Engines (pure Kotlin, deterministic)"]
        E1["RTR format: parse, validate, merge, diff, export"]
        E2["Schedule: day resolution, mission, closing, carry-forward, milestones"]
        E3["Quiz: evaluation, selection, spaced repetition, mastery"]
        E4["Scoring: XP rules, levels, streaks, scores, achievements"]
    end

    subgraph DATA["Data (Android)"]
        REPO["Repositories + transaction runner"]
        DB[("Room database")]
        DS[("DataStore preferences")]
        FS[("Private files: attachments, source files, backups")]
    end

    subgraph PLAT["Platform adapters (Android)"]
        N["Notifications: planner + AlarmScheduler + receivers"]
        W["Widget: Glance"]
        B["Blocking providers: Accessibility, UsageStats"]
        WM["WorkManager: maintenance jobs"]
    end

    UI --> UC
    UC --> RI
    UC --> ENG
    REPO -.->|implements| RI
    REPO --> DB
    REPO --> DS
    REPO --> FS
    PLAT --> UC
    UC -.->|after-commit signals| PLAT

    OS["Android OS: AlarmManager, NotificationManager, AppWidgetManager, AccessibilityService, SAF, Backup"]
    PLAT <--> OS
```

**Reading the diagram.** Screens call use cases. Use cases load data through repository interfaces, ask engines to compute decisions, and persist results through repositories in a transaction. After a commit, a use case signals the platform adapters: re-plan notifications, refresh the widget, update blocking state. Those adapters only *read* current state and recompute, so a lost signal is harmless.

## 3. Modules

### 3.1 Module map

| Module | Kind | Contents |
|---|---|---|
| `:app` | Android app | `Application`, `MainActivity`, root `NavHost`, Hilt root, manifest wiring |
| `:core:model` | Kotlin/JVM | Domain models and value types (`RoadmapId`, `LogicalDate`, `TaskInstanceKey`, `CardKey`…) |
| `:core:common` | Kotlin/JVM | `TimeSource`, `Outcome`/error types, dispatcher abstraction, small utilities |
| `:engine:rtr` | Kotlin/JVM | RTR parser (streaming, limit-enforcing), validator, merger, canonical hasher, differ, exporter |
| `:engine:schedule` | Kotlin/JVM | Day resolver, mission builder, day closer, carry-forward, dependency graph, condition evaluator, milestones |
| `:engine:quiz` | Kotlin/JVM | Normalizer, evaluators per type, session builder (seeded), SR scheduler, mastery classifier |
| `:engine:scoring` | Kotlin/JVM | XP rule engine, level curve, streaks, daily/weekly/monthly scores, achievements |
| `:domain` | Kotlin/JVM | Use cases, repository interfaces, domain events |
| `:core:database` | Android lib | Room database, entities, DAOs, migrations, schema JSON |
| `:core:datastore` | Android lib | Preferences DataStore wrapper (settings, active enrollment, onboarding flags) |
| `:data` | Android lib | Repository implementations, mappers, `TransactionRunner`, backup service, archive export/restore |
| `:core:designsystem` | Android lib | Theme, typography, color tokens, components (`DayCounter`, `TaskRow`, `ProgressBar`…) |
| `:core:ui` | Android lib | Shared UI helpers: RTR Text renderer, empty/error states, formatting |
| `:feature:today`, `:feature:recite`, `:feature:championship`, `:feature:roadmap`, `:feature:progress`, `:feature:focus`, `:feature:journal`, `:feature:settings`, `:feature:onboarding` | Android lib | Screen, ViewModel and navigation entry for one feature |
| `:platform:notifications` | Android lib | Channels, `NotificationPlanner` adapter, `AlarmScheduler`, boot/time receivers |
| `:platform:widget` | Android lib | Glance widgets, receivers, `WidgetRefresher` |
| `:platform:blocking` | Android lib | `BlockingProvider` implementations, accessibility service, block overlay |
| `:tools:rtr-cli` | Kotlin/JVM app | `rtr validate | merge | stats | diff` for authors and CI, reusing `:engine:rtr` |
| `:build-logic` | Gradle included build | Convention plugins: Android library, Compose, Kotlin JVM, Hilt, Room, testing, lint |

Modules are created when their phase starts. About 9 exist after Phase 1.

### 3.2 Dependency diagram

```mermaid
flowchart LR
    app[":app"] --> features[":feature:*"]
    app --> plat[":platform:*"]
    app --> data[":data"]

    features --> domain[":domain"]
    features --> ui[":core:ui"]
    ui --> ds[":core:designsystem"]

    plat --> domain
    data --> domain
    data --> db[":core:database"]
    data --> store[":core:datastore"]
    data --> rtr[":engine:rtr"]

    domain --> rtr
    domain --> sched[":engine:schedule"]
    domain --> quiz[":engine:quiz"]
    domain --> score[":engine:scoring"]

    rtr --> model[":core:model"]
    sched --> model
    quiz --> model
    score --> model
    rtr --> common[":core:common"]
    sched --> common
    quiz --> common
    score --> common
    domain --> model

    cli[":tools:rtr-cli"] --> rtr
```

### 3.3 Dependency rules (enforced)

1. `:engine:*`, `:domain` and `:core:model`/`:core:common` are **pure Kotlin/JVM**: no Android SDK, no Room, no Hilt annotations. This keeps engines fast to test, reusable by the CLI, and deterministic.
2. Features never depend on other features. Cross-feature navigation goes through route contracts registered in `:app`.
3. Features and platform adapters depend on `:domain`, never on `:data` or `:core:database`. Only `:data` touches Room.
4. Engines don't depend on each other, except that `:engine:schedule` and `:engine:scoring` share condition types from `:core:model`.
5. `:engine:rtr` is the only module that knows the JSON format. Everything else uses domain models.

The build enforces these rules in two ways. Module boundaries reject illegal imports. In addition, a small Gradle check fails if a pure module declares an Android dependency.

## 4. Components

### 4.1 Roadmap engine (`:engine:rtr` + import use cases)

| Component | Responsibility |
|---|---|
| `RtrReader` | Streaming JSON tokenizer with limits (size, depth, string length, duplicate members) → `JsonTree`. |
| `StructureValidator` | Stage 2 rules. Strict or lenient mode. Path-precise findings with "did you mean". |
| `PackageAssembler` | Stage 3: groups main + fragments, checks completeness, merges. |
| `SemanticValidator` | Stage 4 rules: ids, references, schedule, cycles, questions, conditions, text. |
| `RtrDecoder` | Validated tree → immutable `RoadmapDefinition` (domain model). |
| `CanonicalHasher` | Content hash per roadmap and per item (used by diff and migration). |
| `RoadmapDiffer` | Old vs. new `RoadmapDefinition` → `RoadmapDiff` with significance classification (COMPATIBILITY.md §5). |
| `RtrWriter` | Exports a definition (or the stored original) as a single merged file. |

### 4.2 Schedule engine (`:engine:schedule`)

| Component | Responsibility |
|---|---|
| `LogicalClock` | Instant + zone + day start → logical date (RTR §16.1). |
| `DayResolver` | Enrollment state + logical date → roadmap day / pause / maintenance / not started (RTR §16.2). |
| `OccurrenceExpander` | Routine schedules → occurrences for a day, including maintenance. |
| `MissionBuilder` | Definition + progress snapshot + day → ordered `DailyMission` (RTR §16.3). |
| `DependencyGraph` | DAG built at import. Lock state of a task instance from completion facts. |
| `DayCloser` | Closes one logical date: day record, carry/backlog/missed decisions, streak inputs. Pure: returns a `ClosingResult` to persist. |
| `ConditionEvaluator` | Evaluates milestone/achievement conditions against a `ProgressFacts` snapshot. |

### 4.3 Quiz engine (`:engine:quiz`)

| Component | Responsibility |
|---|---|
| `AnswerNormalizer` | RTR §11.3 pipeline. Numeric parser (VALIDATION.md §5.2). |
| `Evaluator` | One implementation per question type. Pure: `(definition, response) → Evaluation`. |
| `SessionBuilder` | Builds Daily Recite and mode sessions from card states and unlock state, with a seeded PRNG. |
| `SrScheduler` | `(cardState, grade, context) → cardState'` per [06-spaced-repetition.md](06-spaced-repetition.md). |
| `MasteryClassifier` | Card and topic mastery levels with coverage. |

### 4.4 Scoring engine (`:engine:scoring`)

| Component | Responsibility |
|---|---|
| `XpRuleEngine` | Event → zero or more `XpAward(sourceKey, amount, reason)`, with caps and clamps. Pure and idempotent by source key. |
| `LevelCurve` | Total XP ↔ level ([07-championship-scoring.md](07-championship-scoring.md) §3). |
| `StreakCalculator` | Day records + freezes + pauses → current and longest streak. |
| `ScoreCalculator` | Daily score and weekly/monthly aggregates. |
| `AchievementEvaluator` | Built-in + roadmap achievements via `ConditionEvaluator` semantics. |

### 4.5 Platform adapters

| Component | Responsibility |
|---|---|
| `NotificationPlanner` (domain) + `AlarmScheduler` (platform) | Compute the next due notifications from state; schedule a minimal set of alarms; post via channels; dedupe via log ([09](09-notifications-and-widget.md)). |
| `WidgetRefresher` | Debounced `updateAll` after commits; day-start refresh. |
| `BlockingController` + `BlockingProvider`s | Capability detection, session enforcement, overlay ([08](08-block-it.md)). |
| `MaintenanceWorker` (WorkManager, daily) | Safety net: runs catch-up closing, re-plans alarms, cleans orphan attachment files, rotates backups. |

## 5. Cross-cutting design

### 5.1 Definition vs. progress

```mermaid
flowchart LR
    subgraph DEF["Definition: immutable per version"]
        V1["Version 1.0.0"]
        V2["Version 1.1.0"]
    end
    subgraph PROG["Progress: user-owned"]
        EN["Enrollment"]
        TP["Task progress by task id / routine@day"]
        CS["Card state by question id"]
        XP["XP ledger by source key"]
    end
    EN -->|active version| V2
    TP -.->|keyed by stable ids, not row ids| V2
    CS -.->|keyed by stable ids| V2
```

Progress rows reference **stable author ids** (`d042-net-tcp-flags`, `daily-recite@42`, `q-net-ssh-port`) plus the enrollment, never a definition row id. Switching an enrollment to a new version only changes `enrollment.active_version_id` and applies the migration plan. No progress row is rewritten unless the user chose to.

### 5.2 The write path: one transaction, then idempotent signals

Example: completing a task.

```mermaid
sequenceDiagram
    participant UI as TodayViewModel
    participant UC as CompleteTaskUseCase
    participant ENG as Engines
    participant TX as TransactionRunner
    participant DB as Room
    participant SIG as Platform signals

    UI->>UC: complete(instanceKey)
    UC->>DB: load task progress + facts snapshot
    UC->>ENG: validate transition, compute XP awards, milestones, achievements
    ENG-->>UC: decisions (pure)
    UC->>TX: run {
    TX->>DB: update task_progress, insert task_event
    TX->>DB: insert xp_transaction (unique source_key)
    TX->>DB: insert milestone/achievement unlocks
    TX-->>UC: committed }
    UC-->>UI: Outcome.Success
    UC--)SIG: replanNotifications(), refreshWidget()
    Note over SIG: Signals recompute from current state, so duplicates or losses are harmless
```

A double tap or a race produces at most one XP row, because the database's unique `source_key` rejects the second insert. The use case treats that rejection as "already awarded", not as an error.

### 5.3 Time

- One `TimeSource` interface (`now(): Instant`, `zone(): ZoneId`) is injected everywhere. Tests use a controllable fake.
- Logical dates are computed once, at the moment of an action, and stored (RTR §16.1).
- `java.time` is used throughout (native on minSdk 26; available to pure JVM modules).
- Clock tampering: if the device time moves backwards past the latest recorded action, new actions are still accepted. However, day closing never re-opens closed dates, and the anomaly is written to the diagnostic log.

### 5.4 State and UI

- ViewModels expose one `StateFlow<UiState>` per screen and accept `UiAction`s (unidirectional data flow).
- Repositories expose `Flow`s from Room, so the UI updates automatically after any write, including writes made by the widget or notification actions.
- Long operations (import, export, update) run as use cases with progress callbacks and cancellation. Their results stay in the ViewModel across configuration changes.

### 5.5 Errors

- Expected failures are values: `Outcome<T, DomainError>` with typed errors (`ValidationFailed(findings)`, `TransitionNotAllowed`, `AlreadyAwarded`, `StorageFull`…). UI maps them to messages.
- Unexpected exceptions are caught at use-case boundaries, logged to a local rotating diagnostic log (no personal content), and shown as a generic error with "Copy diagnostic report".

### 5.6 Navigation and entry points

- Navigation Compose with type-safe routes. Five top-level destinations, plus secondary routes.
- Widgets and notifications open the app with **explicit intents** carrying a typed destination. No custom URI scheme is exported, so no other app can inject navigation.

### 5.7 Dependency injection

Hilt in Android modules. Engine classes are plain constructors (no annotations) and are provided to Hilt by `@Provides` functions in `:data`/`:app`, which keeps the pure modules free of DI.

## 6. Technology stack and deviations from the brief

| Brief | Decision | Note |
|---|---|---|
| Kotlin, Compose, Material 3, MVVM, UDF, Room, DataStore, Glance, Navigation Compose, kotlinx.serialization, Hilt, JUnit, Compose UI tests, instrumentation tests | **Adopted** | Exact versions are pinned at the start of Phase 1, using the latest *stable* releases, verified against official release notes. |
| WorkManager for scheduling | **Adopted for deferrable work only** | User-visible reminders at a local time use **AlarmManager**. WorkManager can't target a wall-clock time and is deferred under Doze and App Standby. Alarms are inexact by default and exact only if the user grants "Alarms & reminders" ([09](09-notifications-and-widget.md) §2). |
| Focus timer (implied service) | **No foreground service for the timer** | The session is a stored start/end instant plus an end alarm and a chronometer notification. A foreground service is only needed for the optional UsageStats provider ([08](08-block-it.md) §4.2). |
| JSON Schema validation at runtime | **Hand-written Kotlin validator**, with the JSON Schema as the public contract | Schema libraries produce messages non-programmers can't act on, and add weight. A conformance suite keeps both in agreement ([VALIDATION.md](../spec/VALIDATION.md) §9). |
| kotlinx.serialization for parsing | **Adopted, behind a limit-enforcing reader** | Size and depth limits plus duplicate-member detection run first, then decoding into the typed model. |
| — | **Additions:** Robolectric (JVM tests of Room/ViewModels), Turbine (Flow tests), kotlinx-coroutines-test, detekt/ktlint (static analysis) | All test- or build-only. Nothing added to the app at runtime. |
| Navigation Compose | **Adopted** | Navigation 3 (Google's newer Compose-first library) will be evaluated at Phase 1. It is switched to only if stable and clearly simpler. |

Runtime dependencies are limited to AndroidX/Jetpack, Kotlin stdlib/coroutines/serialization and Hilt. No analytics, no networking, no image-loading library (attachments are decoded with platform APIs and down-sampled).

## 7. Concurrency

- Room writes go through `TransactionRunner` (`withTransaction`) on a single writer dispatcher, so writes are serialized.
- Engines are synchronous pure functions, invoked on `Dispatchers.Default` for heavy work (import, diff, simulation).
- The accessibility service reads a compact `ActiveSessionSnapshot` (blocked packages + end instant), cached in memory and refreshed via a `Flow`. It never queries the database per event.

## 8. Observability (local only)

- Rotating diagnostic log in private storage (warnings and errors, no user content, max 1 MiB).
- "Copy diagnostic report" includes the app version, Android version, device model, enforcement capability flags and the recent log.
- Debug builds include a developer screen: simulated clock offset, day-closing replay, SR replay check.
